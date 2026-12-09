package com.khp.outline.manager.domain

import android.content.Context
import android.content.SharedPreferences

/**
 * v1.0.7: usage alerts — automates the manual 3-hour free-key watch.
 * Pure logic + a tiny snapshot store; NO notifications yet — the UI wave
 * shows alerts in-app (drawer badge / list).
 *
 * An alert fires when a key's usage is >= 80% of its GB limit, OR when
 * usage jumped >= 5 GB within the last 3 hours (fast use = possible
 * sharing / leak). Slow use never alerts.
 */

/** 80% of the data limit. */
const val USAGE_ALERT_NEAR_LIMIT_RATIO = 0.8

/** 5 GB (decimal GB, like the rest of the app) jumped within the window. */
const val USAGE_ALERT_FAST_JUMP_BYTES = 5_000_000_000L

/** 3 hours — the manual free-key watch interval. */
const val USAGE_ALERT_FAST_JUMP_WINDOW_MS = 3L * 60 * 60 * 1000

/** One key's current usage, as read from the server refresh. */
data class UsageRow(
    val serverId: String,
    val keyId: String,
    val keyName: String,
    val trafficBytes: Long?,
    val dataLimitBytes: Long?,
)

/** Last-seen traffic for one key (the baseline the jump is measured from). */
data class UsageSnapshot(val trafficBytes: Long, val timestampMs: Long)

enum class UsageAlertReason { NearLimit, FastUse, Leak }

data class UsageAlert(
    val serverId: String,
    val keyId: String,
    val keyName: String,
    val reason: UsageAlertReason,
)

/** Snapshot-store key for one key. */
fun usageSnapshotKey(serverId: String, keyId: String): String = "$serverId/$keyId"

/**
 * Pure alert check over current rows + stored baselines.
 * - NearLimit: usage >= 80% of the limit (no baseline needed).
 * - FastUse: baseline exists, is younger than 3h, and usage jumped
 *   >= 5 GB since it. A baseline older than 3h never alerts (its window
 *   closed without a jump); a missing baseline never alerts.
 * A key can carry both reasons at once (two alerts).
 */
fun checkAlerts(
    rows: List<UsageRow>,
    snapshots: Map<String, UsageSnapshot>,
    nowMs: Long = System.currentTimeMillis(),
): List<UsageAlert> {
    val out = mutableListOf<UsageAlert>()
    for (row in rows) {
        val traffic = row.trafficBytes ?: continue
        val limit = row.dataLimitBytes
        if (limit != null && limit > 0 && traffic.toDouble() / limit >= USAGE_ALERT_NEAR_LIMIT_RATIO) {
            out += UsageAlert(row.serverId, row.keyId, row.keyName, UsageAlertReason.NearLimit)
        }
        val prev = snapshots[usageSnapshotKey(row.serverId, row.keyId)]
        if (prev != null) {
            val ageMs = nowMs - prev.timestampMs
            if (ageMs in 0 until USAGE_ALERT_FAST_JUMP_WINDOW_MS) {
                if (traffic - prev.trafficBytes >= USAGE_ALERT_FAST_JUMP_BYTES) {
                    out += UsageAlert(row.serverId, row.keyId, row.keyName, UsageAlertReason.FastUse)
                }
            }
        }
    }
    return out
}

/** Alert counts per server, for the drawer badge. */
fun alertCountsByServer(alerts: List<UsageAlert>): Map<String, Int> =
    alerts.groupingBy { it.serverId }.eachCount()

/** Snapshot storage, keyed by serverId + keyId. */
interface UsageSnapshotStore {
    fun get(serverId: String, keyId: String): UsageSnapshot?
    fun put(serverId: String, keyId: String, snapshot: UsageSnapshot)
    fun remove(serverId: String, keyId: String)
}

/** SharedPreferences-backed store (one string value per key). */
class SharedPrefsUsageSnapshotStore(
    context: Context,
    /** v1.0.16 Phase 3: the leak detective keeps its own baselines
     *  (last refresh, 30-minute window) apart from the 3-hour
     *  fast-use baselines — same shape, separate file. */
    prefsName: String = PREFS_NAME,
) : UsageSnapshotStore {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)

    override fun get(serverId: String, keyId: String): UsageSnapshot? {
        val raw = prefs.getString(usageSnapshotKey(serverId, keyId), null) ?: return null
        val parts = raw.split("|")
        if (parts.size != 2) return null
        val bytes = parts[0].toLongOrNull() ?: return null
        val ts = parts[1].toLongOrNull() ?: return null
        return UsageSnapshot(bytes, ts)
    }

    override fun put(serverId: String, keyId: String, snapshot: UsageSnapshot) {
        prefs.edit()
            .putString(usageSnapshotKey(serverId, keyId), "${snapshot.trafficBytes}|${snapshot.timestampMs}")
            .apply()
    }

    override fun remove(serverId: String, keyId: String) {
        prefs.edit().remove(usageSnapshotKey(serverId, keyId)).apply()
    }

    companion object {
        const val PREFS_NAME = "khp_usage_snapshots"

        /** v1.0.16 (Phase 3, item 1): leak baselines (last refresh). */
        const val LEAK_PREFS_NAME = "khp_leak_snapshots"
    }
}

/** In-memory store (unit tests, previews). */
class InMemoryUsageSnapshotStore : UsageSnapshotStore {
    private val map = mutableMapOf<String, UsageSnapshot>()
    override fun get(serverId: String, keyId: String): UsageSnapshot? =
        map[usageSnapshotKey(serverId, keyId)]

    override fun put(serverId: String, keyId: String, snapshot: UsageSnapshot) {
        map[usageSnapshotKey(serverId, keyId)] = snapshot
    }

    override fun remove(serverId: String, keyId: String) {
        map.remove(usageSnapshotKey(serverId, keyId))
    }

    fun snapshotMap(): Map<String, UsageSnapshot> = map.toMap()
}

/**
 * Check alerts AND maintain the baselines, with the 3-hour window policy:
 * - No baseline yet -> store the current traffic as the baseline, no
 *   FastUse alert (nothing to compare against).
 * - Baseline older than 3h -> its window closed without a jump: replace
 *   it with the current traffic (slow use never alerts), no FastUse alert.
 * - Baseline within 3h and a >= 5 GB jump -> alert, and replace the
 *   baseline so the next alert needs ANOTHER 5 GB (no alert spam).
 * - Traffic went backwards (counter reset) -> replace the baseline.
 *
 * The UI wave calls this once per refresh with the fresh [UsageRow]s.
 * NearLimit alerts need no baseline and fire on every check while true.
 */
fun checkAndRecordAlerts(
    rows: List<UsageRow>,
    store: UsageSnapshotStore,
    nowMs: Long = System.currentTimeMillis(),
): List<UsageAlert> {
    val snapshots = rows.mapNotNull { row ->
        store.get(row.serverId, row.keyId)?.let { usageSnapshotKey(row.serverId, row.keyId) to it }
    }.toMap()
    val alerts = checkAlerts(rows, snapshots, nowMs)
    val alertedFastUse = alerts
        .filter { it.reason == UsageAlertReason.FastUse }
        .map { usageSnapshotKey(it.serverId, it.keyId) }
        .toSet()
    for (row in rows) {
        val traffic = row.trafficBytes ?: continue
        val key = usageSnapshotKey(row.serverId, row.keyId)
        val prev = snapshots[key]
        val replace = when {
            prev == null -> true
            key in alertedFastUse -> true
            nowMs - prev.timestampMs >= USAGE_ALERT_FAST_JUMP_WINDOW_MS -> true
            traffic < prev.trafficBytes -> true
            else -> false
        }
        if (replace) store.put(row.serverId, row.keyId, UsageSnapshot(traffic, nowMs))
    }
    return alerts
}
