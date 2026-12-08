package com.khp.outline.manager

import com.khp.outline.manager.domain.MoveKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Calendar

/** v1.0.8: Change server / Move key — pure move rules. */
class MoveKeyTest {

    @Test
    fun shortServerCodeTakesFirstToken() {
        assertEquals("SG", MoveKey.shortServerCode("SG-FREE"))
        assertEquals("JP", MoveKey.shortServerCode("JP-FREE"))
        assertEquals("SG", MoveKey.shortServerCode("SG FREE"))
        assertEquals("KHP", MoveKey.shortServerCode("KHP-PRE1S"))
    }

    @Test
    fun shortServerCodeUppercasesAndTrims() {
        assertEquals("SG", MoveKey.shortServerCode("sg-free"))
        assertEquals("SG", MoveKey.shortServerCode("  SG-FREE  "))
    }

    @Test
    fun shortServerCodeWithoutSeparator() {
        assertEquals("SG", MoveKey.shortServerCode("SG"))
        assertEquals("", MoveKey.shortServerCode(""))
        assertEquals("", MoveKey.shortServerCode("   "))
    }

    @Test
    fun remainingIsLimitMinusUsed() {
        // 400 GB limit, 100 GB used -> 300 GB left (decimal bytes).
        assertEquals(300_000_000_000L, MoveKey.remainingLimitBytes(400_000_000_000L, 100_000_000_000L))
    }

    @Test
    fun remainingWithNoTrafficIsFullLimit() {
        assertEquals(400_000_000_000L, MoveKey.remainingLimitBytes(400_000_000_000L, null))
        assertEquals(400_000_000_000L, MoveKey.remainingLimitBytes(400_000_000_000L, 0L))
    }

    @Test
    fun remainingNeverGoesNegative() {
        // Used more than the limit -> 0, not a negative limit.
        assertEquals(0L, MoveKey.remainingLimitBytes(400_000_000_000L, 500_000_000_000L))
        assertEquals(0L, MoveKey.remainingLimitBytes(400_000_000_000L, 400_000_000_000L))
    }

    @Test
    fun remainingWithNoLimitIsNull() {
        assertNull(MoveKey.remainingLimitBytes(null, 100_000_000_000L))
        assertNull(MoveKey.remainingLimitBytes(null, null))
    }

    @Test
    fun formatExpiryDMYShowsLastValidDayWithoutPadding() {
        // Night-12:00 expiry: 10 Jan 2027 00:00 is the midnight ENDING
        // 9 Jan, so the picker shows 9/1/2027 (never 09/01/2027).
        val night12 = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2027)
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("9/1/2027", MoveKey.formatExpiryDMY(night12))
    }

    @Test
    fun formatExpiryDMYNonMidnightShowsOwnDate() {
        val midday = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2027)
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 9)
            set(Calendar.HOUR_OF_DAY, 12)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals("9/1/2027", MoveKey.formatExpiryDMY(midday))
    }
}
