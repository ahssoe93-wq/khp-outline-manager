package com.khp.outline.manager.domain

import java.util.Locale

/**
 * Byte counts formatted with decimal (1000-based) units, matching the sales
 * tiers (400 GB / 1000 GB / 1500 GB are decimal GB).
 */
object UsageFormat {

    /** One decimal for kB/MB/GB, plain integer for bytes. Null = unknown. */
    fun formatBytes(bytes: Long?): String {
        if (bytes == null) return "—"
        if (bytes < 0) return "—"
        return when {
            bytes < 1_000 -> "$bytes B"
            bytes < 1_000_000 -> String.format(Locale.US, "%.1f kB", bytes / 1_000.0)
            bytes < 1_000_000_000 -> String.format(Locale.US, "%.1f MB", bytes / 1_000_000.0)
            else -> String.format(Locale.US, "%.1f GB", bytes / 1_000_000_000.0)
        }
    }

    /** Whole GB as the API expects (bytes), decimal GB: 1 GB = 1_000_000_000 bytes. */
    fun gbToBytes(gb: Long): Long = gb * 1_000_000_000L

    fun bytesToGb(bytes: Long): Double = bytes / 1_000_000_000.0

    /** "4000" -> "4,000" (thousands separator, for Ks amounts). */
    fun formatKs(ks: Long): String = String.format(Locale.US, "%,d", ks)
}
