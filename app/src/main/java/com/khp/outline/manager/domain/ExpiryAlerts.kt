package com.khp.outline.manager.domain

/**
 * v1.0.17 (item 3): expiring-soon notifications — a key notifies once
 * when it expires in 3 days, and once again on its expiry day (its
 * last valid day). The two events are DIFFERENT [AlertKind]s, so the
 * once-per-key-per-day dedup ([filterAlertsDue]) lets both fire: the
 * 3-day notice on the day the key first becomes 3 days away, and the
 * expiry-day notice on the day itself. A key that is already expired
 * (days < 0) never notifies — it belongs to the expired list, not to
 * a warning. Pure / unit-testable; the caller posts via
 * [com.khp.outline.manager.data.postKeyAlertNotification] and records
 * the posted alerts with the shared last-sent store, so the refresh
 * path and the periodic health worker can never double-post.
 */

/** One key's expiry, as the alert check sees it. */
data class ExpiringKey(
    val serverId: String,
    val keyId: String,
    val keyName: String,
    val expiresAtEpochMs: Long?,
)

/**
 * Pending expiring-soon alerts for [keys] at [nowMs]. The key name in
 * the notification is PLAIN ([plainKeyName] — no `_Exp_` suffix).
 * Keys with no expiry never alert.
 */
fun expiringAlerts(
    keys: List<ExpiringKey>,
    nowMs: Long = System.currentTimeMillis(),
): List<PendingAlert> {
    val todayStart = dayStartMs(nowMs)
    val out = mutableListOf<PendingAlert>()
    for (key in keys) {
        val expiry = key.expiresAtEpochMs ?: continue
        val days = daysBetween(todayStart, lastValidDayMs(expiry))
        val kind = when (days) {
            3 -> AlertKind.Expiring3Days
            0 -> AlertKind.ExpiringToday
            else -> continue
        }
        out += PendingAlert(
            serverId = key.serverId,
            keyId = key.keyId,
            keyName = plainKeyName(key.keyName),
            kind = kind,
        )
    }
    return out
}
