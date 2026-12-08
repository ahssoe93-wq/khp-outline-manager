package com.khp.outline.manager.domain

import com.khp.outline.manager.data.SaleRecord
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * v1.0.7 daily-sales domain — pure functions over [SaleRecord] lists.
 *
 * The Sales detail dialog shows PER-KEY rows in CREATION order, numbered
 * from 1 (first-issued = 1), with a header totals line:
 *   `Sales  5 keys  7 M + 95D  43000 ks`
 * (total keys, total months + total days, total ks — the bottom Total row
 * is gone). The word 'Custom' is NEVER shown: a key shows its preset
 * months when it matches (1M/2M/3M), else its assigned days (`95 D`).
 *
 * DAY-CLOSE RULE: a day enters Daily Sales at 23:59 when it closes. During
 * the day, today's numbers live ONLY in the today-only summary. If the app
 * was closed at 23:59, the entry appears on the next open — i.e. the
 * history is simply "past days with sales"; today is never in it.
 */

private const val DAY_MS = 24L * 60 * 60 * 1000

/** A sold term: months for preset keys, days for custom-day keys. */
data class SaleTerm(val months: Int?, val days: Int?)

/**
 * Term derivation for a sale, from the key's own data — price match first,
 * then GB-limit match, else days = expiry minus creation date. Never
 * returns the word 'Custom'; null/null means "no term, just price".
 * [createdAtEpochMs] is the KEY's creation time (for the days fallback).
 */
fun deriveTerm(
    priceKs: Long?,
    dataLimitBytes: Long?,
    expiresAtEpochMs: Long?,
    createdAtEpochMs: Long?,
    presets: List<KeyPreset>,
): SaleTerm {
    priceKs?.let { price ->
        presets.firstOrNull { it.priceKs == price }?.let { return SaleTerm(it.months, null) }
    }
    dataLimitBytes?.let { bytes ->
        val gb = bytes / 1_000_000_000L
        presets.firstOrNull { it.gb == gb }?.let { return SaleTerm(it.months, null) }
    }
    if (expiresAtEpochMs != null && createdAtEpochMs != null) {
        val days = daysBetween(createdAtEpochMs, lastValidDayMs(expiresAtEpochMs))
        if (days > 0) return SaleTerm(null, days)
    }
    return SaleTerm(null, null)
}

/** Whole days from the date of [fromMs] to the date of [toMs]. */
fun daysBetween(fromMs: Long, toMs: Long): Int {
    val from = startOfDayMs(fromMs)
    val to = startOfDayMs(toMs)
    return Math.round((to - from).toDouble() / DAY_MS).toInt()
}

/**
 * The last valid day of an expiry epoch. A v1.0.7 expiry is night 12:00
 * (midnight ending its last valid day), so a 00:00 epoch steps back one
 * day; a non-midnight epoch (pre-v1.0.7, issue-time rule) is its own date.
 */
fun lastValidDayMs(expiresAtEpochMs: Long): Long {
    val cal = Calendar.getInstance().apply { timeInMillis = expiresAtEpochMs }
    val isMidnight = cal.get(Calendar.HOUR_OF_DAY) == 0 &&
        cal.get(Calendar.MINUTE) == 0 &&
        cal.get(Calendar.SECOND) == 0 &&
        cal.get(Calendar.MILLISECOND) == 0
    if (isMidnight) cal.add(Calendar.DAY_OF_MONTH, -1)
    cal.set(Calendar.HOUR_OF_DAY, 0)
    cal.set(Calendar.MINUTE, 0)
    cal.set(Calendar.SECOND, 0)
    cal.set(Calendar.MILLISECOND, 0)
    return cal.timeInMillis
}

/** Device-local midnight starting the day that contains [epochMs]. */
fun dayStartMs(epochMs: Long): Long = startOfDayMs(epochMs)

private fun startOfDayMs(epochMs: Long): Long =
    Calendar.getInstance().apply {
        timeInMillis = epochMs
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

/** Device-local midnight ending the day that contains [epochMs]. */
fun dayEndMs(epochMs: Long): Long =
    Calendar.getInstance().apply {
        timeInMillis = dayStartMs(epochMs)
        add(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis

/** Stable key for a day: its device-local midnight. */
fun dayKey(epochMs: Long): Long = dayStartMs(epochMs)

fun isToday(dayStart: Long, nowMs: Long = System.currentTimeMillis()): Boolean =
    dayStart == dayStartMs(nowMs)

/** "07:00 PM" — 12-hour clock, as in the Sales detail rows. */
fun formatTime12h(epochMs: Long): String =
    SimpleDateFormat("hh:mm a", Locale.US).format(epochMs)

/** "Dec 9, 2026" — the Daily Sales day-card date. */
fun formatDayLabel(dayStartMs: Long): String =
    SimpleDateFormat("MMM d, yyyy", Locale.US).format(dayStartMs)

/** "December 2026" — the monthly-total card title. */
fun formatMonthLabel(year: Int, monthZeroBased: Int): String {
    val cal = Calendar.getInstance().apply {
        set(Calendar.YEAR, year)
        set(Calendar.MONTH, monthZeroBased)
        set(Calendar.DAY_OF_MONTH, 1)
    }
    return SimpleDateFormat("MMMM yyyy", Locale.US).format(cal.time)
}

/** One per-key row of the Sales detail dialog, in creation order. */
data class SaleRow(
    val number: Int,
    val name: String,
    /** "07:00 PM" — the sale (creation / renewal / payment) time. */
    val createdTimeText: String,
    /** "1M" / "95 D" / "" (empty = no term, price only). */
    val termText: String,
    val priceKs: Long?,
)

/** Per-key rows for a day's sales, creation order, numbered from 1. */
fun saleRows(sales: List<SaleRecord>): List<SaleRow> =
    sales.sortedWith(compareBy<SaleRecord> { it.createdAtEpochMs }.thenBy { it.id })
        .mapIndexed { index, sale ->
            SaleRow(
                number = index + 1,
                name = sale.keyName,
                createdTimeText = formatTime12h(sale.createdAtEpochMs),
                termText = when {
                    sale.termMonths != null -> "${sale.termMonths}M"
                    sale.termDays != null -> "${sale.termDays} D"
                    else -> ""
                },
                priceKs = sale.priceKs,
            )
        }

/** Totals for a list of sales (one day, one server, or one month). */
data class SalesTotals(
    val keys: Int,
    val totalMonths: Int,
    val totalDays: Int,
    val totalKs: Long,
) {
    /** "7 M + 95D" / "7 M" / "95D" / "" — a part is omitted when zero. */
    fun termText(): String = when {
        totalMonths > 0 && totalDays > 0 -> "$totalMonths M + ${totalDays}D"
        totalMonths > 0 -> "$totalMonths M"
        totalDays > 0 -> "${totalDays}D"
        else -> ""
    }

    /** "5 keys" / "1 key". */
    fun keysText(): String = if (keys == 1) "1 key" else "$keys keys"

    /**
     * Dialog header: `Sales  5 keys  7 M + 95D  43000 ks` — plain (ungrouped)
     * amount, term part omitted when zero.
     */
    fun headerText(): String {
        val term = termText()
        return if (term.isEmpty()) "Sales ${keysText()} $totalKs ks"
        else "Sales ${keysText()} $term $totalKs ks"
    }

    /** Day-card amount: "43,000 ks" (grouped). */
    fun amountText(): String = "%,d ks".format(totalKs)
}

fun summarizeSales(sales: List<SaleRecord>): SalesTotals = SalesTotals(
    keys = sales.size,
    totalMonths = sales.sumOf { it.termMonths ?: 0 },
    totalDays = sales.sumOf { it.termDays ?: 0 },
    totalKs = sales.sumOf { it.priceKs ?: 0L },
)

/** Sales of the current device day (the today-only summary). */
fun salesToday(sales: List<SaleRecord>, nowMs: Long = System.currentTimeMillis()): List<SaleRecord> {
    val start = dayStartMs(nowMs)
    val end = dayEndMs(nowMs)
    return sales.filter { it.createdAtEpochMs in start until end }
}

/** Sales of one day (given by its [dayStartMs]). */
fun salesForDay(sales: List<SaleRecord>, dayStartMs: Long): List<SaleRecord> {
    val end = Calendar.getInstance().apply {
        timeInMillis = dayStartMs
        add(Calendar.DAY_OF_MONTH, 1)
    }.timeInMillis
    return sales.filter { it.createdAtEpochMs in dayStartMs until end }
}

/**
 * Past days with sales, newest first. Today is NOT included — it lives in
 * the today-only summary until it closes (see the day-close rule above).
 */
fun closedDays(sales: List<SaleRecord>, nowMs: Long = System.currentTimeMillis()): List<Long> {
    val todayStart = dayStartMs(nowMs)
    return sales.map { dayStartMs(it.createdAtEpochMs) }
        .filter { it < todayStart }
        .distinct()
        .sortedDescending()
}

/** Sales of one calendar month ([monthZeroBased]: Calendar.JANUARY = 0). */
fun salesForMonth(sales: List<SaleRecord>, year: Int, monthZeroBased: Int): List<SaleRecord> =
    sales.filter { sale ->
        val cal = Calendar.getInstance().apply { timeInMillis = sale.createdAtEpochMs }
        cal.get(Calendar.YEAR) == year && cal.get(Calendar.MONTH) == monthZeroBased
    }
