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
 *   `Sales  5 keys  7 M + 95 D  43000 ks`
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

/** "Dec 9" — short day label, as in the Paid marker note. */
fun formatShortDay(epochMs: Long): String =
    SimpleDateFormat("MMM d", Locale.US).format(epochMs)

/**
 * v1.0.9: the PLAIN key name — the key LIST shows `Name_Exp_D_M_YYYY`
 * but Sales / Credit / day-detail rows show the name WITHOUT the
 * `_Exp_...` date suffix ("FOK-SG", not "FOK-SG_Exp_9_3_2027").
 */
fun plainKeyName(name: String): String {
    val idx = name.indexOf("_Exp_")
    return if (idx >= 0) name.substring(0, idx) else name
}

/**
 * v1.0.9: the two-line marker under a paid-credit sale row, e.g.
 * "Dec 9 --> Dec 11 ( Paid )" (buy date --> paid date). Null when there
 * is no marker: an ordinary sale, a same-day payment, or the key is gone
 * (deleted) so the buy day is unknown — never a wrong date.
 * [keyCreatedAtEpochMs] is the KEY's creation time; [sale] is the sale
 * record, whose [SaleRecord.createdAtEpochMs] is the payment time.
 */
fun paidMarkerNote(keyCreatedAtEpochMs: Long?, sale: SaleRecord): String? {
    if (!sale.isCredit) return null
    if (sale.paidAtEpochMs == null) return null
    val bought = keyCreatedAtEpochMs ?: return null
    if (dayStartMs(bought) == dayStartMs(sale.createdAtEpochMs)) return null
    return "${formatShortDay(bought)} --> ${formatShortDay(sale.createdAtEpochMs)} ( Paid )"
}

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
    /** "1 M" / "95 D" / "" (empty = no term, price only). */
    val termText: String,
    val priceKs: Long?,
    /** v1.0.9: server/key of the row (for the Paid action on credit rows). */
    val serverId: String = "",
    val keyId: String = "",
    /** v1.0.9: second-line note, e.g. "Dec 9 --> Dec 11 ( Paid )" — null = none. */
    val paidNote: String? = null,
    /**
     * v1.0.17: how long this credit key has been unpaid, e.g.
     * "unpaid 5 days" — null for non-credit rows (sales rows never
     * carry it).
     */
    val creditAgeText: String? = null,
)

/**
 * Per-key rows for a day's sales, creation order, numbered from 1.
 * Names are PLAIN ([plainKeyName] — no `_Exp_` suffix). [keyCreatedAt]
 * supplies each sale's key creation time for the Paid marker; when it
 * returns null the row simply has no marker.
 */
fun saleRows(
    sales: List<SaleRecord>,
    keyCreatedAt: (SaleRecord) -> Long? = { null },
): List<SaleRow> =
    sales.sortedWith(compareBy<SaleRecord> { it.createdAtEpochMs }.thenBy { it.id })
        .mapIndexed { index, sale ->
            SaleRow(
                number = index + 1,
                name = plainKeyName(sale.keyName),
                createdTimeText = formatTime12h(sale.createdAtEpochMs),
                termText = when {
                    sale.termMonths != null -> "${sale.termMonths} M"
                    sale.termDays != null -> "${sale.termDays} D"
                    else -> ""
                },
                priceKs = sale.priceKs,
                serverId = sale.serverId,
                keyId = sale.keyId,
                paidNote = paidMarkerNote(keyCreatedAt(sale), sale),
            )
        }

/** Totals for a list of sales (one day, one server, or one month). */
data class SalesTotals(
    val keys: Int,
    val totalMonths: Int,
    val totalDays: Int,
    val totalKs: Long,
) {
    /** "7 M + 95 D" / "7 M" / "95 D" / "" — a part is omitted when zero. */
    fun termText(): String = when {
        totalMonths > 0 && totalDays > 0 -> "$totalMonths M + ${totalDays} D"
        totalMonths > 0 -> "$totalMonths M"
        totalDays > 0 -> "${totalDays} D"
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

/**
 * v1.0.9 dialog header with "•" separators — one line, uniform size in
 * the UI: `Sales   •   1 key   •   3 M   •   10000 ks` (term part omitted
 * when zero; the amount stays PLAIN, never comma-grouped, as before).
 * v1.0.14: the gaps around "•" are wide (three spaces each side — the
 * user asked the parts not to bunch together).
 */
fun totalsHeaderText(kind: String, totals: SalesTotals): String {
    val term = totals.termText()
    return buildString {
        append(kind)
        append("   •   ")
        append(totals.keysText())
        if (term.isNotEmpty()) {
            append("   •   ")
            append(term)
        }
        append("   •   ")
        append("${totals.totalKs} ks")
    }
}

// ---------------------------------------------------- v1.0.10 big headers ---

/**
 * v1.0.10: "DEC9" — the big dialog header date: English month
 * abbreviation + day, uppercased, no year, no space.
 */
fun formatBigDay(dayStartMs: Long): String =
    SimpleDateFormat("MMM d", Locale.US).format(dayStartMs)
        .uppercase(Locale.US).replace(" ", "")

/** One line of a v1.0.10 big dialog header: white label + lime values.
 * v1.0.14: the LIME part is ALL the values (key count, term, amount) —
 * only the date + kind label ("DEC9  -  SALES") stays white. */
data class BigHeaderLine(val white: String, val lime: String)

/**
 * v1.0.10 big dialog header: one or two lines at [fontSizeSp].
 * The label is white, the values are lime (rendered by TotalsHeaderRow).
 */
data class BigDialogHeader(val lines: List<BigHeaderLine>, val fontSizeSp: Int)

/**
 * v1.0.10: the BIG dialog header — one line, bold, ALL CAPS, date first,
 * hyphen-separated, spaced-out parts:
 *   "DEC9  -  SALES  2 KEYS  6 M  20000 KS"
 * (date, kind, key count, total months/days, total amount; a zero term
 * part is omitted, as before). Built from the same sale records the
 * dialog lists; the day-detail dialog uses kind "SALES" with its day.
 *
 * v1.0.14: the gaps between parts are WIDE (two spaces — the user asked
 * the parts not to bunch together; "DEC9 - SALES" became "DEC9  -  SALES"),
 * and ALL values are lime — only the "DEC9  -  SALES" label stays white
 * (the lime part carries keys + term + amount). Auto-fit, calibrated to
 * the approved sample: at 17sp the sample header (32 chars) measures
 * 339px on a 390px screen with 16px side padding (342px content), so
 * one line at 17sp fits up to 32 chars; at 14sp it fits up to 38 chars
 * (14/17 of the width). The lengths below are measured on the WIDE
 * string (including the two-space gap before the values, which
 * TotalsHeaderRow renders) — so the real Dec 9 header
 * ("DEC9  -  SALES  5 KEYS  12 M  41000 KS", 38 chars) now renders one
 * line at 14sp instead of 17sp: the wider gaps cost one size step, and
 * that is the approved fallback size. Longer than 38 chars, the header
 * splits into two lines at 17sp ("DEC9  -  SALES" / "2 KEYS  6 M  20000 KS")
 * instead of clipping or wrapping mid-part.
 */
fun bigDialogHeader(kind: String, dayStartMs: Long, totals: SalesTotals): BigDialogHeader {
    val date = formatBigDay(dayStartMs)
    val keys = totals.keysText().uppercase(Locale.US)
    val term = totals.termText().uppercase(Locale.US)
    val amount = "${totals.totalKs} KS"
    val prefix = "$date  -  ${kind.uppercase(Locale.US)}"
    val values = if (term.isEmpty()) "$keys  $amount" else "$keys  $term  $amount"
    val fullLength = prefix.length + 2 + values.length
    return when {
        fullLength <= 32 -> BigDialogHeader(listOf(BigHeaderLine(prefix, values)), 17)
        fullLength <= 38 -> BigDialogHeader(listOf(BigHeaderLine(prefix, values)), 14)
        else -> BigDialogHeader(
            listOf(BigHeaderLine(prefix, ""), BigHeaderLine("", values)),
            17,
        )
    }
}

/**
 * Totals for a list of sales (one day, one server, or one month).
 *
 * v1.0.14: a sale flagged dontCount NEVER counts — it is left out of
 * every total (keys, months/days, ks). The row itself stays in the
 * ledger (only its flag flips when the key's Don't-count box is
 * toggled), so untoggling brings the sale back into the totals. This
 * is the single "what counts" point: every totals surface reads
 * through here, so a toggle drops the sale from the drawer, the
 * Daily Sales screen + dialog, the Credit dialog and the day detail
 * at once, with no per-screen filter.
 */
fun summarizeSales(sales: List<SaleRecord>): SalesTotals {
    val counted = sales.filter { !it.dontCount }
    return SalesTotals(
        keys = counted.size,
        totalMonths = counted.sumOf { it.termMonths ?: 0 },
        totalDays = counted.sumOf { it.termDays ?: 0 },
        totalKs = counted.sumOf { it.priceKs ?: 0L },
    )
}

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

// ------------------------------------------------------- v1.0.9 credit ---

/**
 * v1.0.9: one unpaid credit key, as the drawer section and the Credit
 * dialog see it. [createdAtEpochMs] is the KEY's creation (issue) time —
 * null for pre-v1.0.7 keys / old restores, which land in "Unknown date".
 */
data class UnpaidCreditKey(
    val serverId: String,
    val keyId: String,
    val name: String,
    val createdAtEpochMs: Long?,
    val dataLimitBytes: Long?,
    val expiresAtEpochMs: Long?,
    val priceKs: Long?,
)

/** One day-group of unpaid credit keys; [dayStartMs] null = "Unknown date". */
data class CreditDayGroup(
    val dayStartMs: Long?,
    val keys: List<UnpaidCreditKey>,
)

/**
 * v1.0.9: unpaid credit keys GROUPED BY ISSUE DAY, newest day first,
 * keys inside a day in issue order. Keys with no creation time go in an
 * "Unknown date" group (dayStartMs null) at the END.
 */
fun groupUnpaidCredit(keys: List<UnpaidCreditKey>): List<CreditDayGroup> {
    val dated = keys.filter { it.createdAtEpochMs != null }
        .groupBy { dayStartMs(it.createdAtEpochMs!!) }
        .entries.sortedByDescending { it.key }
        .map { (day, dayKeys) ->
            CreditDayGroup(
                day,
                dayKeys.sortedWith(
                    compareBy<UnpaidCreditKey> { it.createdAtEpochMs }.thenBy { it.keyId },
                ),
            )
        }
    val unknown = keys.filter { it.createdAtEpochMs == null }
        .sortedBy { it.keyId }
    return if (unknown.isEmpty()) dated else dated + CreditDayGroup(null, unknown)
}

/** Term text for one unpaid credit key — "3 M" / "95 D" / "" (never "( 3M )"). */
private fun creditTermText(key: UnpaidCreditKey, presets: List<KeyPreset>): String {
    val term = deriveTerm(key.priceKs, key.dataLimitBytes, key.expiresAtEpochMs, key.createdAtEpochMs, presets)
    return when {
        term.months != null -> "${term.months} M"
        term.days != null -> "${term.days} D"
        else -> ""
    }
}

/**
 * v1.0.17: how long a credit key has been unpaid — whole days since
 * the key was created ([createdAtEpochMs]). Null when the creation
 * time is unknown (the row simply shows no age). "unpaid today" for
 * a key issued today, "unpaid 1 day", else "unpaid N days".
 */
fun creditAgeText(createdAtEpochMs: Long?, nowMs: Long = System.currentTimeMillis()): String? {
    val created = createdAtEpochMs ?: return null
    val days = daysBetween(created, nowMs)
    return when {
        days <= 0 -> "unpaid today"
        days == 1 -> "unpaid 1 day"
        else -> "unpaid $days days"
    }
}

/**
 * v1.0.9: Credit dialog rows — EXACTLY like Sales rows (name, created
 * time, term, price), numbered from 1 in issue order. Names are plain
 * (no `_Exp_` suffix); the term has NO parentheses.
 * v1.0.17: each row also carries its unpaid age ([creditAgeText]).
 */
fun creditSaleRows(
    keys: List<UnpaidCreditKey>,
    presets: List<KeyPreset>,
    nowMs: Long = System.currentTimeMillis(),
): List<SaleRow> =
    keys.sortedWith(
        compareBy<UnpaidCreditKey> { it.createdAtEpochMs ?: Long.MAX_VALUE }.thenBy { it.keyId },
    ).mapIndexed { index, key ->
        SaleRow(
            number = index + 1,
            name = plainKeyName(key.name),
            createdTimeText = key.createdAtEpochMs?.let { formatTime12h(it) } ?: "",
            termText = creditTermText(key, presets),
            priceKs = key.priceKs,
            serverId = key.serverId,
            keyId = key.keyId,
            creditAgeText = creditAgeText(key.createdAtEpochMs, nowMs),
        )
    }

// ------------------------------------------------- v1.0.18 daily report ---

/**
 * v1.0.18 (item 8): the daily sales report text, sent at 00:00 for the
 * just-closed day. Null on a zero-sale day — nothing is sent then.
 * [serverNames] maps serverId -> display name (for the short code);
 * [unpaidCreditCount]/[unpaidCreditKs] are the CURRENT unpaid credits
 * across all servers (not just the day's).
 *
 *   Dec 11 sales
 *   5 keys • 32,000 Ks
 *   SG: 2 keys • JP: 2 keys • TH: 1 key
 *   Credit unpaid: 1 key • 10,000 Ks
 *
 * The credit line is omitted when nothing is unpaid; the per-server
 * line lists servers by sales count, most first.
 */
fun dailySalesReportText(
    dayStartMs: Long,
    sales: List<SaleRecord>,
    serverNames: Map<String, String>,
    unpaidCreditCount: Int,
    unpaidCreditKs: Long,
): String? {
    val totals = summarizeSales(sales)
    if (totals.keys == 0) return null
    val lines = mutableListOf<String>()
    lines += "${formatShortDay(dayStartMs)} sales"
    lines += "${totals.keysText()} • ${UsageFormat.formatKs(totals.totalKs)} Ks"
    val perServer = sales.filter { !it.dontCount }
        .groupBy { it.serverId }
        .map { (serverId, rows) ->
            val code = MoveKey.shortServerCode(serverNames[serverId].orEmpty())
                .ifEmpty { "?" }
            code to rows.size
        }
        // Most sales first; ties keep first-sale order (the sort is
        // stable and groupBy preserves encounter order) — the sample
        // reads "SG: 2 keys • JP: 2 keys • TH: 1 key".
        .sortedWith(compareByDescending<Pair<String, Int>> { it.second })
    if (perServer.isNotEmpty()) {
        lines += perServer.joinToString(" • ") { (code, n) ->
            "$code: ${if (n == 1) "1 key" else "$n keys"}"
        }
    }
    if (unpaidCreditCount > 0) {
        val keysText = if (unpaidCreditCount == 1) "1 key" else "$unpaidCreditCount keys"
        lines += "Credit unpaid: $keysText • ${UsageFormat.formatKs(unpaidCreditKs)} Ks"
    }
    return lines.joinToString("\n")
}

/** v1.0.9: Credit dialog header totals — same shape as Sales totals. */
fun summarizeCredit(keys: List<UnpaidCreditKey>, presets: List<KeyPreset>): SalesTotals {
    var months = 0
    var days = 0
    for (key in keys) {
        val term = deriveTerm(key.priceKs, key.dataLimitBytes, key.expiresAtEpochMs, key.createdAtEpochMs, presets)
        months += term.months ?: 0
        days += term.days ?: 0
    }
    return SalesTotals(
        keys = keys.size,
        totalMonths = months,
        totalDays = days,
        totalKs = keys.sumOf { it.priceKs ?: 0L },
    )
}
