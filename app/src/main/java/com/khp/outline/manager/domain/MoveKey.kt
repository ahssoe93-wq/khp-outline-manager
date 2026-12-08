package com.khp.outline.manager.domain

import java.util.Calendar

/**
 * Change server / Move key (v1.0.8, user 2026-12-09 ~03:12–03:17).
 *
 * A move creates a fresh key on the target server with the SAME name,
 * SAME password and SAME expiry date (remaining days preserved), but
 * only the REMAINING GB (limit minus used) — otherwise a server-changer
 * would never run out. The moved key NEVER counts as a sale.
 *
 * Pure functions only, so the rules are unit-testable without a server.
 */
object MoveKey {

    /**
     * Short server code for the 'Moved from <code>' badge: the first
     * token before '-' or ' ', uppercased. "SG-FREE" -> "SG",
     * "JP-FREE" -> "JP", "SG FREE" -> "SG".
     */
    fun shortServerCode(displayName: String): String {
        val trimmed = displayName.trim()
        if (trimmed.isEmpty()) return ""
        return trimmed.split('-', ' ').firstOrNull().orEmpty().uppercase()
    }

    /**
     * Remaining GB allowance in bytes: limit minus used (used null = 0),
     * clamped at 0, never negative. Null limit = no limit -> null.
     * Decimal bytes throughout (1 GB = 1,000,000,000 bytes).
     */
    fun remainingLimitBytes(dataLimitBytes: Long?, trafficBytes: Long?): Long? {
        val limit = dataLimitBytes ?: return null
        val used = trafficBytes ?: 0L
        return (limit - used).coerceAtLeast(0L)
    }

    /**
     * Expiry as D/M/YYYY without zero-padding ("9/1/2027"), per the
     * v1.0.7 display rule: the stored expiry is night 12:00 of the last
     * valid day, so the LAST valid day is shown (see [lastValidDayMs]).
     */
    fun formatExpiryDMY(expiresAtEpochMs: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = lastValidDayMs(expiresAtEpochMs) }
        val day = cal.get(Calendar.DAY_OF_MONTH)
        val month = cal.get(Calendar.MONTH) + 1
        val year = cal.get(Calendar.YEAR)
        return "$day/$month/$year"
    }
}
