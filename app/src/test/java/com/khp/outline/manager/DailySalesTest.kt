package com.khp.outline.manager

import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.SaleTerm
import com.khp.outline.manager.domain.SalesTotals
import com.khp.outline.manager.domain.closedDays
import com.khp.outline.manager.domain.creditSaleRows
import com.khp.outline.manager.domain.deriveTerm
import com.khp.outline.manager.domain.formatDayLabel
import com.khp.outline.manager.domain.formatMonthLabel
import com.khp.outline.manager.domain.groupUnpaidCredit
import com.khp.outline.manager.domain.paidMarkerNote
import com.khp.outline.manager.domain.plainKeyName
import com.khp.outline.manager.domain.saleRows
import com.khp.outline.manager.domain.salesForDay
import com.khp.outline.manager.domain.salesForMonth
import com.khp.outline.manager.domain.salesToday
import com.khp.outline.manager.domain.summarizeCredit
import com.khp.outline.manager.domain.summarizeSales
import com.khp.outline.manager.domain.totalsHeaderText
import com.khp.outline.manager.domain.UnpaidCreditKey
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.7 daily sales: per-key rows, header totals, day-close, term derivation. */
class DailySalesTest {

    private val presets = listOf(
        KeyPreset(1, 400, 4_000),
        KeyPreset(2, 1_000, 7_000),
        KeyPreset(3, 1_500, 10_000),
    )

    /** Epoch ms for a day/time in the test JVM's default timezone. */
    private fun at(day: Int, monthZeroBased: Int, year: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.YEAR, year)
            set(Calendar.MONTH, monthZeroBased)
            set(Calendar.DAY_OF_MONTH, day)
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun sale(
        name: String,
        atMs: Long,
        months: Int? = null,
        days: Int? = null,
        price: Long? = null,
        serverId: String = "sg",
        isCredit: Boolean = false,
        paidAt: Long? = null,
    ) = SaleRecord(
        serverId = serverId,
        serverName = "SG-FREE",
        keyId = "k-$name",
        keyName = name,
        createdAtEpochMs = atMs,
        termMonths = months,
        termDays = days,
        priceKs = price,
        isCredit = isCredit,
        paidAtEpochMs = paidAt,
    )

    private fun creditKey(
        name: String,
        createdAt: Long?,
        price: Long? = null,
        gbBytes: Long? = null,
        expiresAt: Long? = null,
    ) = UnpaidCreditKey(
        serverId = "sg",
        keyId = "k-$name",
        name = name,
        createdAtEpochMs = createdAt,
        dataLimitBytes = gbBytes,
        expiresAtEpochMs = expiresAt,
        priceKs = price,
    )

    /** The v107 sample day (Dec 9, 2026): 5 keys, 7 M + 95D, 43,000 ks. */
    private fun sampleDay(): List<SaleRecord> = listOf(
        sale("KoKo", at(9, Calendar.DECEMBER, 2026, 8, 3), days = 95, price = 12_000),
        sale("KoHein", at(9, Calendar.DECEMBER, 2026, 19, 0), months = 1, price = 7_000),
        sale("MinWaiTiun", at(9, Calendar.DECEMBER, 2026, 19, 5), months = 2, price = 10_000),
        sale("Aung", at(9, Calendar.DECEMBER, 2026, 19, 12), months = 1, price = 4_000),
        sale("SinSin", at(9, Calendar.DECEMBER, 2026, 20, 20), months = 3, price = 10_000),
    )

    @Test
    fun rowsAreInCreationOrderNumberedFromOne() {
        val rows = saleRows(sampleDay())
        assertEquals(listOf(1, 2, 3, 4, 5), rows.map { it.number })
        assertEquals(listOf("KoKo", "KoHein", "MinWaiTiun", "Aung", "SinSin"), rows.map { it.name })
    }

    @Test
    fun rowTimeIs12HourAmPm() {
        val rows = saleRows(sampleDay())
        assertEquals("08:03 AM", rows[0].createdTimeText)
        assertEquals("07:00 PM", rows[1].createdTimeText)
        assertEquals("07:05 PM", rows[2].createdTimeText)
        assertEquals("08:20 PM", rows[4].createdTimeText)
    }

    @Test
    fun rowTermTextNeverSaysCustom() {
        val rows = saleRows(sampleDay())
        assertEquals("95 D", rows[0].termText)
        assertEquals("1 M", rows[1].termText)
        assertEquals("2 M", rows[2].termText)
        assertEquals("3 M", rows[4].termText)
        assertTrue(rows.none { it.termText.contains("Custom", ignoreCase = true) })
    }

    @Test
    fun rowWithNoTermShowsPriceOnly() {
        val rows = saleRows(listOf(sale("NoTerm", at(9, Calendar.DECEMBER, 2026, 10, 0), price = 5_000)))
        assertEquals("", rows[0].termText)
        assertEquals(5_000L, rows[0].priceKs)
    }

    @Test
    fun headerTotalsMatchSample() {
        val totals = summarizeSales(sampleDay())
        assertEquals("Sales 5 keys 7 M + 95 D 43000 ks", totals.headerText())
        assertEquals("5 keys", totals.keysText())
        assertEquals("7 M + 95 D", totals.termText())
        assertEquals("43,000 ks", totals.amountText())
    }

    @Test
    fun headerOmitsZeroTermParts() {
        val monthsOnly = summarizeSales(
            listOf(
                sale("A", at(9, Calendar.DECEMBER, 2026, 9, 0), months = 1, price = 4_000),
                sale("B", at(9, Calendar.DECEMBER, 2026, 10, 0), months = 2, price = 7_000),
            ),
        )
        assertEquals("Sales 2 keys 3 M 11000 ks", monthsOnly.headerText())

        val daysOnly = summarizeSales(
            listOf(sale("C", at(9, Calendar.DECEMBER, 2026, 9, 0), days = 95, price = 12_000)),
        )
        assertEquals("Sales 1 key 95 D 12000 ks", daysOnly.headerText())

        val noTerm = summarizeSales(
            listOf(sale("D", at(9, Calendar.DECEMBER, 2026, 9, 0), price = 5_000)),
        )
        assertEquals("Sales 1 key 5000 ks", noTerm.headerText())
    }

    @Test
    fun todayOnlyFilter() {
        val all = sampleDay() +
            sale("Yesterday", at(8, Calendar.DECEMBER, 2026, 19, 0), months = 1, price = 4_000) +
            sale("Tomorrow", at(10, Calendar.DECEMBER, 2026, 9, 0), months = 1, price = 4_000)
        val today = salesToday(all, at(9, Calendar.DECEMBER, 2026, 12, 0))
        assertEquals(5, today.size)
        assertTrue(today.all { it.keyName != "Yesterday" && it.keyName != "Tomorrow" })
    }

    @Test
    fun dayCloseHistoryIsPastDaysOnlyNewestFirst() {
        val all = sampleDay() +
            sale("Dec8", at(8, Calendar.DECEMBER, 2026, 19, 0), months = 1, price = 4_000) +
            sale("Dec7", at(7, Calendar.DECEMBER, 2026, 19, 0), months = 2, price = 7_000)
        val days = closedDays(all, at(9, Calendar.DECEMBER, 2026, 12, 0))
        // Dec 9 (today) is NOT in the history; Dec 8 then Dec 7, newest first.
        assertEquals(2, days.size)
        assertEquals(at(8, Calendar.DECEMBER, 2026, 0, 0), days[0])
        assertEquals(at(7, Calendar.DECEMBER, 2026, 0, 0), days[1])
    }

    @Test
    fun salesForDayAndMonth() {
        val all = sampleDay() +
            sale("Dec8", at(8, Calendar.DECEMBER, 2026, 19, 0), months = 1, price = 4_000)
        assertEquals(5, salesForDay(all, at(9, Calendar.DECEMBER, 2026, 0, 0)).size)
        assertEquals(1, salesForDay(all, at(8, Calendar.DECEMBER, 2026, 0, 0)).size)
        assertEquals(6, salesForMonth(all, 2026, Calendar.DECEMBER).size)
        assertEquals(0, salesForMonth(all, 2026, Calendar.NOVEMBER).size)
    }

    @Test
    fun dayAndMonthLabels() {
        assertEquals("Dec 9, 2026", formatDayLabel(at(9, Calendar.DECEMBER, 2026, 0, 0)))
        assertEquals("December 2026", formatMonthLabel(2026, Calendar.DECEMBER))
    }

    // ------------------------------------------------------------ v1.0.9 ---

    @Test
    fun plainNameStripsExpSuffix() {
        assertEquals("FOK-SG", plainKeyName("FOK-SG_Exp_9_3_2027"))
        assertEquals("aaa-JP", plainKeyName("aaa-JP"))
        assertEquals("KoKo", plainKeyName("KoKo"))
    }

    @Test
    fun totalsHeaderTextUsesBullets() {
        val one = summarizeSales(
            listOf(sale("A", at(9, Calendar.DECEMBER, 2026, 6, 24), months = 3, price = 10_000)),
        )
        // v1.0.14: wide gaps around the bullets — the parts must not bunch.
        assertEquals("Sales   •   1 key   •   3 M   •   10000 ks", totalsHeaderText("Sales", one))
        assertEquals("Credit   •   1 key   •   3 M   •   10000 ks", totalsHeaderText("Credit", one))
        val noTerm = summarizeSales(
            listOf(sale("D", at(9, Calendar.DECEMBER, 2026, 9, 0), price = 5_000)),
        )
        assertEquals("Sales   •   1 key   •   5000 ks", totalsHeaderText("Sales", noTerm))
    }

    @Test
    fun totalsHeaderTextMatchesRealDec9ServerLines() {
        // His real Dec 9 server sub-headers, from the screenshots.
        val jp = summarizeSales(
            listOf(
                sale("AungZin", at(9, Calendar.DECEMBER, 2026, 12, 45), months = 2, price = 7_000, serverId = "jp"),
                sale("MOE", at(9, Calendar.DECEMBER, 2026, 16, 52), months = 3, price = 10_000, serverId = "jp"),
                sale("Goe", at(9, Calendar.DECEMBER, 2026, 17, 2), months = 2, price = 7_000, serverId = "jp"),
            ),
        )
        assertEquals("JP-FREE   •   3 keys   •   7 M   •   24000 ks", totalsHeaderText("JP-FREE", jp))
        val sg = summarizeSales(
            listOf(
                sale("HlaYe", at(9, Calendar.DECEMBER, 2026, 14, 18), months = 2, price = 7_000, serverId = "sg"),
                sale("HeinThuAung", at(9, Calendar.DECEMBER, 2026, 17, 58), months = 3, price = 10_000, serverId = "sg"),
            ),
        )
        assertEquals("SG-FREE   •   2 keys   •   5 M   •   17000 ks", totalsHeaderText("SG-FREE", sg))
    }

    @Test
    fun summarizeSalesIgnoresDontCountSales() {
        // v1.0.14: a sale flagged dontCount never counts — the row stays
        // in the ledger, only its flag flips, so untoggling restores it.
        val counted = sale("A", at(9, Calendar.DECEMBER, 2026, 6, 24), months = 2, price = 7_000)
        val skipped = sale("B", at(9, Calendar.DECEMBER, 2026, 7, 24), months = 3, price = 10_000)
            .copy(dontCount = true)
        val totals = summarizeSales(listOf(counted, skipped))
        assertEquals(1, totals.keys)
        assertEquals(2, totals.totalMonths)
        assertEquals(7_000L, totals.totalKs)
        // Untoggled, the same row counts again.
        assertEquals(2, summarizeSales(listOf(counted, skipped.copy(dontCount = false))).keys)
    }

    @Test
    fun paidMarkerNextDayPayment() {
        val bought = at(9, Calendar.DECEMBER, 2026, 6, 24)
        val paid = at(11, Calendar.DECEMBER, 2026, 10, 0)
        val sale = sale("FOK-SG", paid, months = 3, price = 10_000, isCredit = true, paidAt = paid)
        assertEquals("Dec 9 --> Dec 11 ( Paid )", paidMarkerNote(bought, sale))
    }

    @Test
    fun paidMarkerSameDayPaymentIsNone() {
        val bought = at(9, Calendar.DECEMBER, 2026, 6, 24)
        val paid = at(9, Calendar.DECEMBER, 2026, 23, 0)
        val sale = sale("FOK-SG", paid, months = 3, price = 10_000, isCredit = true, paidAt = paid)
        assertNull(paidMarkerNote(bought, sale))
    }

    @Test
    fun paidMarkerNoMarkerWhenKeyGoneOrNotCredit() {
        val paid = at(11, Calendar.DECEMBER, 2026, 10, 0)
        val creditSale = sale("FOK-SG", paid, months = 3, price = 10_000, isCredit = true, paidAt = paid)
        // Key deleted: buy day unknown — no marker rather than a wrong one.
        assertNull(paidMarkerNote(null, creditSale))
        // Ordinary (non-credit) sale: never a marker.
        val plainSale = sale("KoKo", paid, months = 1, price = 4_000)
        assertNull(paidMarkerNote(at(9, Calendar.DECEMBER, 2026, 6, 24), plainSale))
        // Unpaid credit sale: no payment yet, no marker.
        val unpaid = sale("aaa-JP", paid, months = 3, price = 10_000, isCredit = true, paidAt = null)
        assertNull(paidMarkerNote(at(9, Calendar.DECEMBER, 2026, 6, 24), unpaid))
    }

    @Test
    fun saleRowsCarryPlainNameAndPaidNote() {
        val bought = at(9, Calendar.DECEMBER, 2026, 6, 24)
        val paid = at(11, Calendar.DECEMBER, 2026, 10, 0)
        val sales = listOf(
            sale("FOK-SG_Exp_9_3_2027", paid, months = 3, price = 10_000, isCredit = true, paidAt = paid),
        )
        val rows = saleRows(sales) { bought }
        assertEquals("FOK-SG", rows[0].name)
        assertEquals("Dec 9 --> Dec 11 ( Paid )", rows[0].paidNote)
        assertEquals("10:00 AM", rows[0].createdTimeText)
        // Without a key lookup there is no marker.
        assertNull(saleRows(sales)[0].paidNote)
    }

    @Test
    fun creditGroupsByIssueDayWithUnknownLast() {
        val keys = listOf(
            creditKey("B", at(9, Calendar.DECEMBER, 2026, 8, 0), price = 4_000),
            creditKey("Old", null, price = 5_000),
            creditKey("A", at(9, Calendar.DECEMBER, 2026, 6, 24), price = 10_000),
            creditKey("C", at(8, Calendar.DECEMBER, 2026, 19, 0), price = 7_000),
        )
        val groups = groupUnpaidCredit(keys)
        assertEquals(3, groups.size)
        // Newest day first, keys inside a day in issue order.
        assertEquals(at(9, Calendar.DECEMBER, 2026, 0, 0), groups[0].dayStartMs)
        assertEquals(listOf("A", "B"), groups[0].keys.map { it.name })
        assertEquals(at(8, Calendar.DECEMBER, 2026, 0, 0), groups[1].dayStartMs)
        assertEquals(listOf("C"), groups[1].keys.map { it.name })
        // Unknown date is last.
        assertNull(groups[2].dayStartMs)
        assertEquals(listOf("Old"), groups[2].keys.map { it.name })
    }

    @Test
    fun creditRowsLookLikeSalesRowsWithoutParens() {
        val keys = listOf(
            creditKey(
                "aaa-JP_Exp_9_3_2027",
                at(9, Calendar.DECEMBER, 2026, 6, 24),
                price = 10_000, gbBytes = 1_500_000_000_000L,
            ),
            creditKey("NoDate", null, price = 5_000),
        )
        val rows = creditSaleRows(keys, presets)
        assertEquals(listOf(1, 2), rows.map { it.number })
        assertEquals("aaa-JP", rows[0].name)
        assertEquals("06:24 AM", rows[0].createdTimeText)
        assertEquals("3 M", rows[0].termText)
        assertTrue(rows.none { it.termText.contains("(") || it.termText.contains(")") })
        assertEquals(10_000L, rows[0].priceKs)
        // A key with no creation time has no time and sorts last.
        assertEquals("", rows[1].createdTimeText)
        assertEquals("NoDate", rows[1].name)
    }

    @Test
    fun creditTotalsMatchSalesTotalsShape() {
        val keys = listOf(
            creditKey("A", at(9, Calendar.DECEMBER, 2026, 6, 24), price = 10_000, gbBytes = 1_500_000_000_000L),
            creditKey("B", at(9, Calendar.DECEMBER, 2026, 8, 0), price = 4_000, gbBytes = 400_000_000_000L),
        )
        val totals = summarizeCredit(keys, presets)
        assertEquals(SalesTotals(keys = 2, totalMonths = 4, totalDays = 0, totalKs = 14_000), totals)
        assertEquals("Credit   •   2 keys   •   4 M   •   14000 ks", totalsHeaderText("Credit", totals))
    }

    @Test
    fun deriveTermPriceFirstThenGbThenDays() {
        val created = at(9, Calendar.DECEMBER, 2026, 19, 0)
        // Price match wins even when the GB limit would say otherwise.
        assertEquals(SaleTerm(1, null), deriveTerm(4_000, 1_000_000_000_000L, null, created, presets))
        // GB match when the price is custom.
        assertEquals(SaleTerm(3, null), deriveTerm(25_000, 1_500_000_000_000L, null, created, presets))
        // Days fallback: expiry minus creation date.
        val expiry = com.khp.outline.manager.domain.ExpiryInput
            .night12(at(9, Calendar.JANUARY, 2027, 0, 0))
        assertEquals(SaleTerm(null, 31), deriveTerm(5_000, null, expiry, created, presets))
        // 95-day custom key (the user's example).
        val createdDec9 = at(9, Calendar.DECEMBER, 2026, 8, 3)
        val expiry95 = com.khp.outline.manager.domain.ExpiryInput
            .night12(at(14, Calendar.MARCH, 2027, 0, 0))
        assertEquals(SaleTerm(null, 95), deriveTerm(12_000, null, expiry95, createdDec9, presets))
        // No term at all: no price/GB match, no expiry.
        assertEquals(SaleTerm(null, null), deriveTerm(null, null, null, created, presets))
    }
}
