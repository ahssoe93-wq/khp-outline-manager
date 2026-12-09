package com.khp.outline.manager.domain

import android.content.Context
import android.content.SharedPreferences

/**
 * v1.0.11: "recently used" status dot on each key card (16dp, green =
 * usage grew since the last refresh, grey = unchanged). The Outline
 * Management API has NO "currently connected" endpoint — only
 * cumulative bytes per key (GET /metrics/transfer) — so a
 * connected-but-idle key shows grey; that is accepted behaviour.
 *
 * Pure merge logic + a tiny per-key store (SharedPreferences, so the
 * baselines survive app updates). Keys are "serverId/keyId", the same
 * composite key the usage-alert snapshots use.
 */

/** One key's last-seen traffic + the dot state from the last refresh. */
data class RecentUseEntry(val trafficBytes: Long, val recentlyUsed: Boolean)

/** Store for last-seen traffic per key. */
interface RecentUseStore {
    fun get(key: String): RecentUseEntry?
    fun put(key: String, entry: RecentUseEntry)
    fun remove(key: String)
}

/** Composite store key for one key. */
fun recentUseKey(serverId: String, keyId: String): String = "$serverId/$keyId"

/** Result of one merge: dot states + the baselines to persist. */
data class RecentUseMerge(
    /** Dot state for every key present in the fresh transfer map. */
    val recentlyUsed: Map<String, Boolean>,
    /** Baselines to persist — one entry per key present in the fresh map. */
    val updatedBaselines: Map<String, RecentUseEntry>,
)

/**
 * Pure merge of fresh transfer bytes against stored baselines.
 * Only keys present in [current] are touched — a key missing from the
 * transfer map (metrics call failed, or the server reports no bytes
 * for it) keeps its previous dot state and baseline: it appears in
 * neither result map.
 * - current > stored -> green, baseline := current
 * - current == stored -> grey, baseline unchanged
 * - no baseline yet -> grey, baseline := current (a 0 B key is grey —
 *   never used)
 * - current < stored (counter reset on the server) -> grey, baseline
 *   := current, so later use is measured from the reset value
 */
fun mergeRecentUse(
    current: Map<String, Long>,
    stored: Map<String, RecentUseEntry>,
): RecentUseMerge {
    val recent = mutableMapOf<String, Boolean>()
    val next = mutableMapOf<String, RecentUseEntry>()
    for ((key, bytes) in current) {
        val prev = stored[key]
        val used = prev != null && bytes > prev.trafficBytes
        recent[key] = used
        next[key] = RecentUseEntry(bytes, used)
    }
    return RecentUseMerge(recent, next)
}

/**
 * Merge + persist in one step: loads the stored baselines for the keys
 * in [current], merges, writes the new baselines back, and returns the
 * dot states. On a failed refresh [current] is empty (getTransfer
 * returns an empty map by design) so nothing is touched.
 */
fun recordRecentUse(
    current: Map<String, Long>,
    store: RecentUseStore,
): Map<String, Boolean> {
    val stored = current.keys.mapNotNull { key ->
        store.get(key)?.let { key to it }
    }.toMap()
    val merged = mergeRecentUse(current, stored)
    for ((key, entry) in merged.updatedBaselines) store.put(key, entry)
    return merged.recentlyUsed
}

/** SharedPreferences-backed store (one string value per key). */
class SharedPrefsRecentUseStore(context: Context) : RecentUseStore {
    private val prefs: SharedPreferences =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun get(key: String): RecentUseEntry? {
        val raw = prefs.getString(key, null) ?: return null
        val parts = raw.split("|")
        if (parts.size != 2) return null
        val bytes = parts[0].toLongOrNull() ?: return null
        return RecentUseEntry(bytes, parts[1] == "1")
    }

    override fun put(key: String, entry: RecentUseEntry) {
        prefs.edit()
            .putString(key, "${entry.trafficBytes}|${if (entry.recentlyUsed) 1 else 0}")
            .apply()
    }

    override fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    companion object {
        const val PREFS_NAME = "khp_recent_use"
    }
}

/** In-memory store (unit tests, previews, and the repository default). */
class InMemoryRecentUseStore : RecentUseStore {
    private val map = mutableMapOf<String, RecentUseEntry>()
    override fun get(key: String): RecentUseEntry? = map[key]
    override fun put(key: String, entry: RecentUseEntry) {
        map[key] = entry
    }

    override fun remove(key: String) {
        map.remove(key)
    }

    fun entries(): Map<String, RecentUseEntry> = map.toMap()
}
