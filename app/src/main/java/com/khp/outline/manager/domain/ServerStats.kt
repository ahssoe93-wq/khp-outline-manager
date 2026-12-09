package com.khp.outline.manager.domain

import com.khp.outline.manager.data.KeyEntity

/**
 * v1.0.15 (item 11): per-server key stats, computed from the cached keys
 * only — no network, no repository. The UI (server drawer row / server
 * screen header) formats [totalTrafficBytes] with UsageFormat.
 */
data class ServerStats(
    val active: Int,
    val expired: Int,
    val totalTrafficBytes: Long,
)

/**
 * v1.0.15 (item 11): pure stats for one server's keys.
 *
 * A key is expired when its app-side expiry has passed, OR when it has
 * hit its data limit (traffic >= limit). A key with no expiry and no
 * limit is never expired. [totalTrafficBytes] sums every key's traffic
 * (null traffic counts as 0).
 */
fun computeServerStats(keys: List<KeyEntity>, nowMs: Long = System.currentTimeMillis()): ServerStats {
    var expired = 0
    var traffic = 0L
    for (key in keys) {
        val used = key.trafficBytes ?: 0L
        traffic += used
        val limit = key.dataLimitBytes
        val timeExpired = key.expiresAtEpochMs != null && key.expiresAtEpochMs < nowMs
        val limitExpired = limit != null && used >= limit
        if (timeExpired || limitExpired) expired++
    }
    return ServerStats(
        active = keys.size - expired,
        expired = expired,
        totalTrafficBytes = traffic,
    )
}
