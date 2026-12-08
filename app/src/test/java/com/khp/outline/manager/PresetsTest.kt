package com.khp.outline.manager

import com.khp.outline.manager.domain.ExpiryInput
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.KeyPresets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.3 presets: defaults, JSON round-trip, invalid input falls back. */
class PresetsTest {

    @Test
    fun defaultsAreHisKHPpresets() {
        assertEquals(
            listOf(
                KeyPreset(1, 400, 4_000),
                KeyPreset(2, 1_000, 7_000),
                KeyPreset(3, 1_500, 10_000),
            ),
            KeyPresets.DEFAULTS,
        )
    }

    @Test
    fun jsonRoundTrip() {
        val presets = listOf(KeyPreset(1, 400, 4_000), KeyPreset(6, 2_300, 30_000))
        val parsed = KeyPresets.fromJson(KeyPresets.toJson(presets))
        assertEquals(presets, parsed)
    }

    @Test
    fun invalidJsonReturnsNull() {
        assertNull(KeyPresets.fromJson("not json"))
        assertNull(KeyPresets.fromJson("[]"))
        assertNull(KeyPresets.fromJson("""[{"months":0,"gb":400,"priceKs":4000}]"""))
        assertNull(KeyPresets.fromJson("""[{"months":1,"gb":0,"priceKs":4000}]"""))
        assertNull(KeyPresets.fromJson("""[{"months":1,"gb":400,"priceKs":-1}]"""))
    }

    @Test
    fun presetExpiryKeepsIssueTime() {
        val now = 1_770_000_000_000L // 2026-02-02-ish
        val expiry = KeyPreset(1, 400, 4_000).expiryEpochMs(now)
        assertTrue(expiry > now)
        // v1.0.4: the time of day is the issue time, not 23:59.
        assertEquals(ExpiryInput.formatTimeHhMm(now), ExpiryInput.formatTimeHhMm(expiry))
        // Expiry is one month later (within a day of +1mo).
        val oneMonthMs = 31L * 24 * 60 * 60 * 1000
        assertTrue(expiry - now < oneMonthMs)
        assertTrue(expiry - now > 27L * 24 * 60 * 60 * 1000)
    }
}
