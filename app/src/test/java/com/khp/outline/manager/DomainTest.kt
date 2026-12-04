package com.khp.outline.manager

import com.khp.outline.manager.domain.AutoName
import com.khp.outline.manager.domain.UsageFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class UsageFormatTest {

    @Test
    fun bytes() {
        assertEquals("0 B", UsageFormat.formatBytes(0L))
        assertEquals("999 B", UsageFormat.formatBytes(999L))
        assertEquals("—", UsageFormat.formatBytes(null))
        assertEquals("—", UsageFormat.formatBytes(-5L))
    }

    @Test
    fun kilobytesAndMegabytes() {
        assertEquals("1.5 kB", UsageFormat.formatBytes(1_500L))
        assertEquals("2.5 MB", UsageFormat.formatBytes(2_500_000L))
        assertEquals("999.9 MB", UsageFormat.formatBytes(999_900_000L))
    }

    @Test
    fun gigabytesOneDecimal() {
        assertEquals("1.2 GB", UsageFormat.formatBytes(1_200_000_000L))
        assertEquals("400.0 GB", UsageFormat.formatBytes(400_000_000_000L))
        assertEquals("1.0 GB", UsageFormat.formatBytes(1_000_000_000L))
    }

    @Test
    fun gbToBytesIsDecimal() {
        // Sales tiers are decimal GB: 400 GB = 429496729600 bytes is GiB and
        // must NOT be used; 400 decimal GB = 400_000_000_000 bytes.
        assertEquals(400_000_000_000L, UsageFormat.gbToBytes(400L))
        assertEquals(1_000_000_000L, UsageFormat.gbToBytes(1L))
    }
}

class AutoNameTest {

    @Test
    fun emptyListStartsAtKey1() {
        assertEquals("Key 1", AutoName.nextKeyName(emptyList(), emptyList()))
    }

    @Test
    fun sequentialNames() {
        assertEquals("Key 3", AutoName.nextKeyName(listOf("Key 1", "Key 2"), listOf("0", "1")))
    }

    @Test
    fun gapInNamesUsesMaxSuffix() {
        assertEquals("Key 6", AutoName.nextKeyName(listOf("Key 1", "Key 5"), listOf("0", "1")))
    }

    @Test
    fun numericIdsBeyondNamesWin() {
        // Keys were deleted: names only go to Key 2 but ids run to 12.
        assertEquals("Key 13", AutoName.nextKeyName(listOf("Key 1", "Key 2"), listOf("0", "12")))
    }

    @Test
    fun customNamesIgnoredForNumbering() {
        assertEquals("Key 1", AutoName.nextKeyName(listOf("Alice", "Bob"), emptyList()))
        assertEquals("Key 4", AutoName.nextKeyName(listOf("Alice", "Key 3"), listOf("0", "1", "2")))
    }

    @Test
    fun displayNameFallback() {
        assertEquals("Key 7", AutoName.displayName("", "7"))
        assertEquals("Alice", AutoName.displayName("Alice", "7"))
    }
}
