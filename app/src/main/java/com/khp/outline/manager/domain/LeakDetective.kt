package com.khp.outline.manager.domain

/**
 * v1.0.16 (Phase 3, item 1): LEAK DETECTIVE — the app watches each
 * key's usage itself and alerts on a fast jump or a key nearing its
 * GB cap. No new polling loop: the check runs on every refresh, on
 * the usage delta since the last refresh.
 *
 * - Near-cap and the 5 GB / 3 h fast-use rule live in
 *   [UsageAlerts.checkAndRecordAlerts] — reused, not duplicated.
 * - LEAK (this file) is the tighter window: >= 5 GB jumped within
 *   30 minutes between two refreshes. A 5 GB jump spread over hours
 *   is fast use, not a leak; a small trickle never alerts.
 * - Notifications are deduped: at most ONE notification per key per
 *   day per condition ([filterAlertsDue]). The in-app warning row
 *   keeps showing while the condition holds — only the system
 *   notification is throttled.
 */

/** Leak jump: 5 GB (same bytes as [USAGE_ALERT_FAST_JUMP_BYTES]). */
const val LEAK_JUMP_BYTES = USAGE_ALERT_FAST_JUMP_BYTES

/** Leak window: 30 minutes between two refreshes. */
const val LEAK_JUMP_WINDOW_MS = 30L * 60 * 1000

/** The alert conditions that can raise a system notification. */
enum class AlertKind {
    NearLimit, FastUse, Leak, GbOut,
    /** v1.0.17 (item 3): a key expires in 3 days. */
    Expiring3Days,
    /** v1.0.17 (item 3): a key expires today (its last valid day). */
    ExpiringToday,
}

/** One alert that wants a system notification. */
data class PendingAlert(
    val serverId: String,
    val keyId: String,
    val keyName: String,
    val kind: AlertKind,
    /** Body argument 1: used bytes / jump bytes / days-left, pre-formatted. */
    val arg1: String? = null,
    /** Body argument 2: limit bytes / minutes, pre-formatted. */
    val arg2: String? = null,
)

/** Dedup-store key for one key + one condition. */
fun alertDedupKey(serverId: String, keyId: String, kind: AlertKind): String =
    "$serverId/$keyId/${kind.name}"

/**
 * Pure leak check over current rows + the last-refresh baselines.
 * Fires only when the baseline is younger than 30 minutes AND the
 * jump since it is >= 5 GB. A missing baseline never alerts (nothing
 * to compare against); a baseline older than 30 minutes never alerts
 * (the jump, if any, was spread over longer than the window); a
 * backwards counter (traffic < baseline) never alerts.
 */
fun checkLeaks(
    rows: List<UsageRow>,
    snapshots: Map<String, UsageSnapshot>,
    nowMs: Long = System.currentTimeMillis(),
): List<UsageAlert> {
    val out = mutableListOf<UsageAlert>()
    for (row in rows) {
        val traffic = row.trafficBytes ?: continue
        val prev = snapshots[usageSnapshotKey(row.serverId, row.keyId)] ?: continue
        val elapsedMs = nowMs - prev.timestampMs
        if (elapsedMs < 0 || elapsedMs > LEAK_JUMP_WINDOW_MS) continue
        if (traffic - prev.trafficBytes >= LEAK_JUMP_BYTES) {
            out += UsageAlert(row.serverId, row.keyId, row.keyName, UsageAlertReason.Leak)
        }
    }
    return out
}

/**
 * Record the current traffic as the next leak baseline, for every row
 * — the leak delta is always "since the last refresh". Call AFTER
 * [checkLeaks] read the old baselines. A backwards counter also
 * re-bases (measured from the reset value next time).
 */
fun recordLeakBaselines(
    rows: List<UsageRow>,
    store: UsageSnapshotStore,
    nowMs: Long = System.currentTimeMillis(),
) {
    for (row in rows) {
        val traffic = row.trafficBytes ?: continue
        store.put(row.serverId, row.keyId, UsageSnapshot(traffic, nowMs))
    }
}

/**
 * Once-per-day rule: an alert is due only when the key + condition
 * was NOT already notified today. [lastAlertDayStartMs] maps a dedup
 * key ([alertDedupKey]) to the device-local day start (see
 * [dayStartMs]) of its last notification; absent = never notified.
 */
fun shouldAlertToday(lastAlertDayStartMs: Long?, todayStartMs: Long): Boolean =
    lastAlertDayStartMs != todayStartMs

/**
 * Pure dedup: keep only the alerts that have not been notified today.
 * The caller records the returned alerts' dedup keys with
 * [todayStartMs] after posting them.
 */
fun filterAlertsDue(
    alerts: List<PendingAlert>,
    lastAlertDayStartMs: Map<String, Long>,
    todayStartMs: Long,
): List<PendingAlert> =
    alerts.filter { alert ->
        shouldAlertToday(
            lastAlertDayStartMs[alertDedupKey(alert.serverId, alert.keyId, alert.kind)],
            todayStartMs,
        )
    }
