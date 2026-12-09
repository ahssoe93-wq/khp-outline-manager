package com.khp.outline.manager.domain

/**
 * v1.0.16 (Phase 3, item 2): GB-OUT PREDICTION — from the usage
 * samples recorded at every refresh, compute the key's daily usage
 * rate and divide the remaining GB by it to get days left.
 *
 * - Needs history: at least two samples spanning 24 hours. A
 *   brand-new key has no history, so the prediction is null — the
 *   card shows NOTHING, never an invented number.
 * - Zero use (rate 0) is also null: a key that never uses data has
 *   no GB-out date.
 * - Samples older than 14 days are pruned on write and ignored here.
 * - Pure math only — the Room table + sampling live in the
 *   repository / ViewModel; this file is unit-tested on its own.
 */

/** One usage sample: traffic at a moment in time. */
data class UsageSamplePoint(val timestampMs: Long, val trafficBytes: Long)

/** History must span at least 24 hours before a rate is trusted. */
const val GB_PREDICTION_MIN_SPAN_MS = 24L * 60 * 60 * 1000

/** Samples older than 14 days are pruned and ignored. */
const val GB_PREDICTION_MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000

/** Warn when this many days (or fewer) are left. */
const val GB_OUT_WARN_DAYS = 7

private const val DAY_MS = 24L * 60 * 60 * 1000

/**
 * Daily usage rate (bytes/day) from recent samples, or null when
 * there is not enough history to say. Uses the OLDEST and NEWEST
 * sample inside the 14-day window: the rate is the average over the
 * whole observed span, so one busy hour cannot fake a fast rate.
 * A counter reset (newest < oldest) or zero total use is null.
 */
fun dailyRateBytesPerDay(
    samples: List<UsageSamplePoint>,
    nowMs: Long = System.currentTimeMillis(),
): Long? {
    val recent = samples
        .filter { it.timestampMs in (nowMs - GB_PREDICTION_MAX_AGE_MS)..nowMs }
        .sortedBy { it.timestampMs }
    if (recent.size < 2) return null
    val first = recent.first()
    val last = recent.last()
    val spanMs = last.timestampMs - first.timestampMs
    if (spanMs < GB_PREDICTION_MIN_SPAN_MS) return null
    val deltaBytes = last.trafficBytes - first.trafficBytes
    if (deltaBytes <= 0) return null
    val rate = deltaBytes.toDouble() * DAY_MS / spanMs
    if (rate <= 0.0 || !rate.isFinite()) return null
    return rate.toLong().coerceAtLeast(1L)
}

/**
 * Whole days of GB left, or null when no prediction is possible
 * (no limit, no current traffic, no history, or zero use). A key
 * already at / over its limit is 0 days. The result is floored —
 * "2.9 days left" shows as 2, never rounded up.
 */
fun predictDaysLeft(
    dataLimitBytes: Long?,
    trafficBytes: Long?,
    samples: List<UsageSamplePoint>,
    nowMs: Long = System.currentTimeMillis(),
): Int? {
    if (dataLimitBytes == null || dataLimitBytes <= 0) return null
    if (trafficBytes == null) return null
    val remaining = dataLimitBytes - trafficBytes
    if (remaining <= 0) return 0
    val rate = dailyRateBytesPerDay(samples, nowMs) ?: return null
    return (remaining.toDouble() / rate).toInt()
}

/** True when the badge + notification should show (<= 7 days left). */
fun isGbOutWarning(daysLeft: Int?): Boolean =
    daysLeft != null && daysLeft <= GB_OUT_WARN_DAYS
