package com.khp.outline.manager

import com.khp.outline.manager.repository.KeyRow
import org.junit.Assert.assertEquals
import org.junit.Test

/** v1.0.4 sort modes + hide-expired filter (pure functions in MainViewModel). */
class SortTest {

    private fun row(id: String, name: String, traffic: Long?, expiry: Long?): KeyRow = KeyRow(
        serverId = "s1",
        serverName = "Test",
        keyId = id,
        name = name,
        displayName = name,
        accessUrl = "ss://x",
        shareUrl = "ss://x",
        trafficBytes = traffic,
        dataLimitBytes = 400_000_000_000L,
        expiresAtEpochMs = expiry,
    )

    @Test
    fun newestSortsByKeyIdDescending() {
        val rows = listOf(row("1", "a", 10, null), row("3", "c", 30, null), row("2", "b", 20, null))
        assertEquals(listOf("3", "2", "1"), sortKeyRows(rows, SortMode.Newest).map { it.keyId })
    }

    @Test
    fun expirySortsSoonestFirstWithNoExpiryLast() {
        val now = System.currentTimeMillis()
        val rows = listOf(
            row("1", "a", 10, now + 30L * 24 * 60 * 60 * 1000),
            row("2", "b", 20, null),
            row("3", "c", 30, now + 5L * 24 * 60 * 60 * 1000),
        )
        assertEquals(listOf("3", "1", "2"), sortKeyRows(rows, SortMode.Expiry).map { it.keyId })
    }

    @Test
    fun trafficSortsMostUsedFirst() {
        val rows = listOf(row("1", "a", 10, null), row("2", "b", 30, null), row("3", "c", 20, null))
        assertEquals(listOf("2", "3", "1"), sortKeyRows(rows, SortMode.Traffic).map { it.keyId })
    }

    @Test
    fun nameSortsAlphabetically() {
        val rows = listOf(row("1", "che", 10, null), row("2", "ann", 20, null), row("3", "bob", 30, null))
        assertEquals(listOf("ann", "bob", "che"), sortKeyRows(rows, SortMode.Name).map { it.displayName })
    }

    @Test
    fun hideExpiredRemovesOnlyExpired() {
        val now = System.currentTimeMillis()
        val rows = listOf(
            row("1", "a", 10, now - 1000),
            row("2", "b", 20, now + 1000),
            row("3", "c", 30, null),
        )
        assertEquals(listOf("2", "3"), filterExpiredRows(rows, true).map { it.keyId })
        assertEquals(listOf("1", "2", "3"), filterExpiredRows(rows, false).map { it.keyId })
    }
}
