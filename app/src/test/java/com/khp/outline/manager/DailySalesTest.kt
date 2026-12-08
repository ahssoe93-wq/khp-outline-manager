package com.khp.outline.manager

import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.SaleTerm
import com.khp.outline.manager.domain.closedDays
import com.khp.outline.manager.domain.deriveTerm
import com.khp.outline.manager.domain.formatDayLabel
import com.khp.outline.manager.domain.formatMonthLabel
import com.khp.outline.manager.domain.saleRows
import com.khp.outline.manager.domain.salesForDay
import com.khp.outline.manager.domain.salesForMonth
import com.khp.outline.manager.domain.salesToday
import com.khp.outline.manager.domain.summarizeSales
import java.util.Calendar
import org.junit.Assert.assertEquals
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
    ) = SaleRecord(
        serverId = serverId,
        serverName = "SG-FREE",
        keyId = "k-$name",
        keyName = name,
        createdAtEpochMs = atMs,
        termMonths = months,
        termDays = days,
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
        assertEquals("1M", rows[1].termText)
        assertEquals("2M", rows[2].termText)
        assertEquals("3M", rows[4].termText)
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
        assertEquals("Sales 5 keys 7 M + 95D 43000 ks", totals.headerText())
        assertEquals("5 keys", totals.keysText())
        assertEquals("7 M + 95D", totals.termText())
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
        assertEquals("Sales 1 key 95D 12000 ks", daysOnly.headerText())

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
