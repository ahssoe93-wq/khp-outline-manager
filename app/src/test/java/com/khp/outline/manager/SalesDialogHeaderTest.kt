package com.khp.outline.manager

import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.domain.BigHeaderLine
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.SalesTotals
import com.khp.outline.manager.domain.bigDialogHeader
import com.khp.outline.manager.domain.creditSaleRows
import com.khp.outline.manager.domain.formatBigDay
import com.khp.outline.manager.domain.saleRows
import com.khp.outline.manager.domain.summarizeSales
import com.khp.outline.manager.domain.UnpaidCreditKey
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.10 big dialog headers (approved sample v109-sales-big-sample.png). */
class SalesDialogHeaderTest {

    private val presets = listOf(
        KeyPreset(1, 400, 4_000),
        KeyPreset(2, 1_000, 7_000),
        KeyPreset(3, 1_500, 10_000),
    )

    /** Epoch ms for a day/time in the test JVM's default timezone. */
    private fun at(day: Int, monthZeroBased: Int, year: Int, hour: Int = 0, minute: Int = 0): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun sale(name: String, atMs: Long, months: Int? = null, days: Int? = null, price: Long? = null) =
        SaleRecord(
            serverId = "sg", serverName = "SG-FREE", keyId = "k-$name", keyName = name,
            createdAtEpochMs = atMs, termMonths = months, termDays = days,
            priceKs = price, isCredit = false, paidAtEpochMs = null,
        )

    /**
     * One line joined the way TotalsHeaderRow renders it (white + two
     * spaces + lime — v1.0.14 wide gaps).
     */
    private fun joined(line: BigHeaderLine): String = "${line.white}  ${line.lime}".trim()

    @Test
    fun salesHeaderMatchesApprovedSample() {
        // His exact example: Saw-SG + SeinToe-SG, 3M each, 10000ks each.
        val sales = listOf(
            sale("Saw-SG", at(9, Calendar.DECEMBER, 2026, 11, 12), months = 3, price = 10_000),
            sale("SeinToe-SG", at(9, Calendar.DECEMBER, 2026, 11, 12), months = 3, price = 10_000),
        )
        val totals = summarizeSales(sales)
        assertEquals(6, totals.totalMonths)
        val header = bigDialogHeader("Sales", at(9, Calendar.DECEMBER, 2026), totals)
        assertEquals(1, header.lines.size)
        // v1.0.14: the wide gaps make this 37 chars, so it renders one
        // line at 14sp (the approved fallback size) instead of 17sp.
        assertEquals(14, header.fontSizeSp)
        assertEquals("DEC9  -  SALES  2 KEYS  6 M  20000 KS", joined(header.lines[0]))
        // v1.0.14: only the label is white — ALL values are lime.
        assertEquals("DEC9  -  SALES", header.lines[0].white)
        assertEquals("2 KEYS  6 M  20000 KS", header.lines[0].lime)
    }

    @Test
    fun creditHeaderMatchesSample() {
        val totals = SalesTotals(keys = 1, totalMonths = 3, totalDays = 0, totalKs = 10_000)
        val header = bigDialogHeader("Credit", at(9, Calendar.DECEMBER, 2026), totals)
        assertEquals(1, header.lines.size)
        assertEquals(14, header.fontSizeSp)
        assertEquals("DEC9  -  CREDIT  1 KEY  3 M  10000 KS", joined(header.lines[0]))
    }

    @Test
    fun dayDetailHeaderUsesSamePatternWithItsDay() {
        val totals = SalesTotals(keys = 2, totalMonths = 4, totalDays = 0, totalKs = 14_000)
        val header = bigDialogHeader("Sales", at(9, Calendar.DECEMBER, 2026), totals)
        assertEquals(14, header.fontSizeSp)
        assertEquals("DEC9  -  SALES  2 KEYS  4 M  14000 KS", joined(header.lines[0]))
    }

    @Test
    fun twoThreeMonthSalesTotalSixMonths() {
        val sales = listOf(
            sale("A", at(9, Calendar.DECEMBER, 2026, 9, 0), months = 3, price = 10_000),
            sale("B", at(9, Calendar.DECEMBER, 2026, 10, 0), months = 3, price = 10_000),
        )
        val totals = summarizeSales(sales)
        assertEquals(6, totals.totalMonths)
        assertEquals("6 M", totals.termText())
        val header = bigDialogHeader("Sales", at(9, Calendar.DECEMBER, 2026), totals)
        assertTrue(joined(header.lines[0]).contains("6 M"))
    }

    @Test
    fun longerHeaderShrinksTo14spInsteadOfClipping() {
        // His real Dec 9 numbers: 5 keys, 12 M, 41000 KS (38 chars with
        // the v1.0.14 wide gaps) — still one line, at 14sp.
        val totals = SalesTotals(keys = 5, totalMonths = 12, totalDays = 0, totalKs = 41_000)
        val header = bigDialogHeader("Sales", at(9, Calendar.DECEMBER, 2026), totals)
        assertEquals(1, header.lines.size)
        assertEquals(14, header.fontSizeSp)
        assertEquals("DEC9  -  SALES  5 KEYS  12 M  41000 KS", joined(header.lines[0]))
    }

    @Test
    fun headerJustOver38CharsSplits() {
        // 39 chars with the wide gaps — one over the 14sp budget, so it
        // splits into two lines at 17sp instead of shrinking further.
        val totals = SalesTotals(keys = 9, totalMonths = 18, totalDays = 0, totalKs = 90_000)
        val header = bigDialogHeader("Sales", at(10, Calendar.DECEMBER, 2026), totals)
        assertEquals(17, header.fontSizeSp)
        assertEquals(2, header.lines.size)
        assertEquals(BigHeaderLine("DEC10  -  SALES", ""), header.lines[0])
        assertEquals(BigHeaderLine("", "9 KEYS  18 M  90000 KS"), header.lines[1])
    }

    @Test
    fun veryLongHeaderSplitsIntoTwoLines() {
        val totals = SalesTotals(keys = 100, totalMonths = 200, totalDays = 0, totalKs = 1_000_000)
        val header = bigDialogHeader("Sales", at(10, Calendar.DECEMBER, 2026), totals)
        assertEquals(17, header.fontSizeSp)
        assertEquals(2, header.lines.size)
        assertEquals(BigHeaderLine("DEC10  -  SALES", ""), header.lines[0])
        assertEquals(BigHeaderLine("", "100 KEYS  200 M  1000000 KS"), header.lines[1])
    }

    @Test
    fun headerOmitsZeroTermPart() {
        val totals = SalesTotals(keys = 1, totalMonths = 0, totalDays = 0, totalKs = 5_000)
        val header = bigDialogHeader("Sales", at(9, Calendar.DECEMBER, 2026), totals)
        assertEquals("DEC9  -  SALES  1 KEY  5000 KS", joined(header.lines[0]))
    }

    @Test
    fun headerShowsDaysTermWithSpace() {
        val totals = SalesTotals(keys = 1, totalMonths = 0, totalDays = 95, totalKs = 12_000)
        val header = bigDialogHeader("Sales", at(9, Calendar.DECEMBER, 2026), totals)
        assertEquals("DEC9  -  SALES  1 KEY  95 D  12000 KS", joined(header.lines[0]))
    }

    @Test
    fun formatBigDayIsUppercaseMonthPlusDayNoYear() {
        assertEquals("DEC9", formatBigDay(at(9, Calendar.DECEMBER, 2026)))
        assertEquals("DEC10", formatBigDay(at(10, Calendar.DECEMBER, 2026)))
        assertEquals("JAN5", formatBigDay(at(5, Calendar.JANUARY, 2027)))
    }

    @Test
    fun rowTermsAlwaysHaveSpaceBetweenNumberAndM() {
        val rows = saleRows(
            listOf(sale("Saw-SG", at(9, Calendar.DECEMBER, 2026, 11, 12), months = 3, price = 10_000)),
        )
        assertEquals("3 M", rows[0].termText)
        val creditRows = creditSaleRows(
            listOf(
                UnpaidCreditKey(
                    serverId = "sg", keyId = "k-aaa", name = "aaa-JP",
                    createdAtEpochMs = at(9, Calendar.DECEMBER, 2026, 11, 12),
                    dataLimitBytes = 1_500_000_000_000L, expiresAtEpochMs = null, priceKs = 10_000,
                ),
            ),
            presets,
        )
        assertEquals("3 M", creditRows[0].termText)
    }
}
