package com.khp.outline.manager.domain

import com.khp.outline.manager.data.SaleRecord
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * v1.0.16 (Phase 2, item 1): export the sales ledger as CSV.
 *
 * One row per sale, newest first, columns:
 *   date,server,key,term,price_ks
 * - date: yyyy-MM-dd, device-local day of the sale.
 * - server: the server display name recorded on the sale.
 * - key: the PLAIN key name ([plainKeyName] — no `_Exp_` suffix).
 * - term: "3 M" / "95 D" / "" (same text as the Sales rows).
 * - price_ks: thousands-separated Ks ([UsageFormat.formatKs]), "" when unknown.
 *
 * A sale flagged dontCount is left out — same rule as [summarizeSales],
 * so the CSV and the Daily Sales totals can never disagree. Pure /
 * unit-testable; the UI only writes the returned text to a file and
 * shares it (no Room / network work here).
 */
fun buildSalesCsv(sales: List<SaleRecord>): String {
    val rows = sales.filter { !it.dontCount }
        .sortedWith(
            compareByDescending<SaleRecord> { it.createdAtEpochMs }.thenByDescending { it.id },
        )
    val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.US)
    val sb = StringBuilder("date,server,key,term,price_ks\n")
    for (sale in rows) {
        val date = dateFormat.format(Date(sale.createdAtEpochMs))
        val term = when {
            sale.termMonths != null -> "${sale.termMonths} M"
            sale.termDays != null -> "${sale.termDays} D"
            else -> ""
        }
        val price = sale.priceKs?.let { UsageFormat.formatKs(it) } ?: ""
        val fields = listOf(date, sale.serverName, plainKeyName(sale.keyName), term, price)
        sb.append(fields.joinToString(",") { csvEscape(it) }).append('\n')
    }
    return sb.toString()
}

/** RFC 4180 field escaping: quote only when the value needs it. */
fun csvEscape(value: String): String {
    if (value.none { it == ',' || it == '"' || it == '\n' || it == '\r' }) return value
    return "\"" + value.replace("\"", "\"\"") + "\""
}
