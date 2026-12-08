package com.khp.outline.manager.domain

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Parsing for the Custom expiry date/time fields (v1.0.3).
 * Date format is dd/mm/yyyy; time is HH:mm (24-hour dropdown values).
 * Strict parsing — invalid input returns null so the dialog can show an error.
 */
object ExpiryInput {
    private val DATE_FORMAT = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply { isLenient = false }
    private val TIME_REGEX = Regex("^([01]\\d|2[0-3]):([0-5]\\d)$")

    /** "31/12/2026" -> epoch ms at 00:00 that day (device timezone), or null. */
    fun parseDateDdMmYyyy(text: String): Long? {
        val trimmed = text.trim()
        if (!Regex("^\\d{1,2}/\\d{1,2}/\\d{4}$").matches(trimmed)) return null
        return try {
            val d = DATE_FORMAT.parse(trimmed) ?: return null
            Calendar.getInstance().apply {
                time = d
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } catch (e: Exception) {
            null
        }
    }

    /** "23:59" -> (23, 59), or null. */
    fun parseTimeHhMm(text: String): Pair<Int, Int>? {
        val m = TIME_REGEX.matchEntire(text.trim()) ?: return null
        return m.groupValues[1].toInt() to m.groupValues[2].toInt()
    }

    /**
     * v1.0.7: expiry is the chosen date's NIGHT 12:00 — the midnight ENDING
     * that date, so the key works the full day. E.g. 9 Jan 2027 -> 10 Jan
     * 2027 00:00 device time; 31 Dec -> 1 Jan next year 00:00.
     * [dateEpochMs] is the chosen date at 00:00 (see [parseDateDdMmYyyy]).
     */
    fun night12(dateEpochMs: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = dateEpochMs
            add(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /**
     * v1.0.7: preset expiry — [months] months from [now], at night 12:00 of
     * the expiry date. Replaces the v1.0.4 issue-time rule
     * (KeyPreset.expiryEpochMs): a 1M key issued 9 Dec expires at night
     * 12:00 of 9 Jan, i.e. 10 Jan 00:00.
     */
    fun presetExpiryEpochMs(months: Int, nowMs: Long = System.currentTimeMillis()): Long {
        val expiryDateMs = Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.MONTH, months)
        }.timeInMillis
        return night12(expiryDateMs)
    }

    /**
     * v1.0.7: renewal expiry. Extends from the OLD expiry (an early renewer
     * keeps the remaining days); if the old expiry already passed (or there
     * is none), starts from TODAY — never less than the paid period.
     * The result is night 12:00 of the new expiry date.
     *
     * The old expiry is itself a night-12 epoch (midnight ending its last
     * valid day), so one day is stepped back first to recover that day.
     * At most one of [termMonths] / [termDays] is used; months win when
     * both are given.
     */
    fun renewalExpiryEpochMs(
        oldExpiresAtEpochMs: Long?,
        termMonths: Int?,
        termDays: Int?,
        nowMs: Long = System.currentTimeMillis(),
    ): Long {
        val baseDateMs: Long = if (oldExpiresAtEpochMs != null && oldExpiresAtEpochMs > nowMs) {
            Calendar.getInstance().apply {
                timeInMillis = oldExpiresAtEpochMs
                add(Calendar.DAY_OF_MONTH, -1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        } else {
            Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        }
        val targetDateMs = Calendar.getInstance().apply {
            timeInMillis = baseDateMs
            if (termMonths != null) add(Calendar.MONTH, termMonths)
            else if (termDays != null) add(Calendar.DAY_OF_MONTH, termDays)
        }.timeInMillis
        return night12(targetDateMs)
    }

    /** Combine a date epoch (midnight) with a time into one expiry epoch. */
    fun combine(dateEpochMs: Long, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            timeInMillis = dateEpochMs
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** Display helper: epoch ms -> "dd/MM/yyyy". */
    fun formatDateDdMmYyyy(epochMs: Long): String = DATE_FORMAT.format(epochMs)

    /** Display helper: epoch ms -> "HH:mm". */
    fun formatTimeHhMm(epochMs: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = epochMs }
        return "%02d:%02d".format(cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE))
    }

    /** v1.0.4: the current time as "HH:mm" (the issue-time default). */
    fun currentTimeHhMm(): String = formatTimeHhMm(System.currentTimeMillis())

    /** v1.0.4: the current time as an (hour, minute) pair. */
    fun currentTimeHhMmPair(): Pair<Int, Int> {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) to cal.get(Calendar.MINUTE)
    }
}
