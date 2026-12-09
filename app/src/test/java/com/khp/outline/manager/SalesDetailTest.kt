package com.khp.outline.manager

import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.repository.KeyRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.6 term derivation + sales grouping (pure functions in MainViewModel). */
class SalesDetailTest {

    private val presets = listOf(
        KeyPreset(1, 400, 4_000),
        KeyPreset(2, 1_000, 7_000),
        KeyPreset(3, 1_500, 10_000),
    )

    private fun row(id: String, price: Long?, gbBytes: Long?): KeyRow = KeyRow(
        serverId = "s1",
        serverName = "Test",
        keyId = id,
        name = "n$id",
        displayName = "n$id",
        accessUrl = "ss://x",
        shareUrl = "ss://x",
        trafficBytes = 0,
        dataLimitBytes = gbBytes,
        expiresAtEpochMs = null,
        isCredit = false,
        priceKs = price,
        paidAtEpochMs = null,
    )

    @Test
    fun termFromPrice() {
        assertEquals(1, termMonthsFor(row("1", 4_000, null), presets))
        assertEquals(2, termMonthsFor(row("2", 7_000, null), presets))
        assertEquals(3, termMonthsFor(row("3", 10_000, null), presets))
    }

    @Test
    fun termFromGbWhenPriceIsCustom() {
        assertEquals(1, termMonthsFor(row("1", 5_000, 400_000_000_000L), presets))
        assertEquals(3, termMonthsFor(row("2", 25_000, 1_500_000_000_000L), presets))
    }

    @Test
    fun termNullWhenFullyCustom() {
        assertNull(termMonthsFor(row("1", 5_000, 750_000_000_000L), presets))
        assertNull(termMonthsFor(row("2", null, null), presets))
    }

    @Test
    fun groupsByTermAscendingWithTotals() {
        val rows = listOf(
            row("1", 4_000, 400_000_000_000L),
            row("2", 4_000, 400_000_000_000L),
            row("3", 7_000, 1_000_000_000_000L),
        )
        val groups = groupSalesByTerm(rows, presets)
        assertEquals(listOf(1, 2), groups.map { it.months })
        assertEquals(listOf(2, 1), groups.map { it.count })
        assertEquals(listOf(8_000L, 7_000L), groups.map { it.totalKs })
        assertEquals(listOf(2, 2), groups.map { it.totalMonths })
    }

    @Test
    fun customGroupComesLast() {
        val rows = listOf(
            row("1", 5_000, 750_000_000_000L),
            row("2", 4_000, 400_000_000_000L),
        )
        val groups = groupSalesByTerm(rows, presets)
        assertEquals(listOf(1, null), groups.map { it.months })
        assertNull(groups[1].totalMonths)
    }

    // ------------------------------------------------------------ v1.0.9 ---

    @Test
    fun gbRequiredForAddKey() {
        val preset = presets[0]
        assertTrue(hasGbForCreate(preset, ""))
        assertTrue(hasGbForCreate(null, "400"))
        assertTrue(hasGbForCreate(null, " 400 "))
        assertEquals(false, hasGbForCreate(null, ""))
        assertEquals(false, hasGbForCreate(null, "   "))
        assertEquals(false, hasGbForCreate(null, "0"))
        assertEquals(false, hasGbForCreate(null, "abc"))
    }
}
