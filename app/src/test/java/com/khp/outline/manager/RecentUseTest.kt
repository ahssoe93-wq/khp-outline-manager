package com.khp.outline.manager

import com.khp.outline.manager.domain.InMemoryRecentUseStore
import com.khp.outline.manager.domain.RecentUseEntry
import com.khp.outline.manager.domain.mergeRecentUse
import com.khp.outline.manager.domain.recentUseKey
import com.khp.outline.manager.domain.recordRecentUse
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.11: status dot — green when usage grew since the last refresh. */
class RecentUseTest {

    private val keyA = recentUseKey("sg", "1")
    private val keyB = recentUseKey("sg", "2")

    @Test
    fun usageIncreasedIsGreenAndBaselineMoves() {
        val stored = mapOf(keyA to RecentUseEntry(1000L, false))
        val merged = mergeRecentUse(mapOf(keyA to 5000L), stored)
        assertTrue(merged.recentlyUsed.getValue(keyA))
        assertEquals(RecentUseEntry(5000L, true), merged.updatedBaselines.getValue(keyA))
    }

    @Test
    fun usageUnchangedIsGreyAndBaselineStays() {
        val stored = mapOf(keyA to RecentUseEntry(5000L, true))
        val merged = mergeRecentUse(mapOf(keyA to 5000L), stored)
        assertFalse(merged.recentlyUsed.getValue(keyA))
        assertEquals(RecentUseEntry(5000L, false), merged.updatedBaselines.getValue(keyA))
    }

    @Test
    fun noBaselineIsGreyAndBaselineIsSet() {
        val merged = mergeRecentUse(mapOf(keyA to 5000L), emptyMap())
        assertFalse(merged.recentlyUsed.getValue(keyA))
        assertEquals(RecentUseEntry(5000L, false), merged.updatedBaselines.getValue(keyA))
    }

    @Test
    fun zeroByteKeyFirstSeenIsGrey() {
        val merged = mergeRecentUse(mapOf(keyA to 0L), emptyMap())
        assertFalse(merged.recentlyUsed.getValue(keyA))
        assertEquals(RecentUseEntry(0L, false), merged.updatedBaselines.getValue(keyA))
    }

    @Test
    fun counterResetIsGreyAndBaselineResets() {
        // Server-side counter reset: traffic went backwards. Grey, and
        // the baseline moves down so later use is measured from here.
        val stored = mapOf(keyA to RecentUseEntry(5000L, true))
        val merged = mergeRecentUse(mapOf(keyA to 100L), stored)
        assertFalse(merged.recentlyUsed.getValue(keyA))
        assertEquals(RecentUseEntry(100L, false), merged.updatedBaselines.getValue(keyA))
    }

    @Test
    fun keyMissingFromTransferIsUntouched() {
        // Metrics failure (or no bytes reported): the key appears in
        // neither result map, so its dot and baseline stay as they were.
        val stored = mapOf(keyA to RecentUseEntry(5000L, true))
        val merged = mergeRecentUse(mapOf(keyB to 7000L), stored)
        assertFalse(keyA in merged.recentlyUsed)
        assertFalse(keyA in merged.updatedBaselines)
        assertFalse(merged.recentlyUsed.getValue(keyB))
    }

    @Test
    fun emptyTransferTouchesNothing() {
        val stored = mapOf(keyA to RecentUseEntry(5000L, true))
        val merged = mergeRecentUse(emptyMap(), stored)
        assertTrue(merged.recentlyUsed.isEmpty())
        assertTrue(merged.updatedBaselines.isEmpty())
    }

    @Test
    fun recordPersistsBaselinesAndReturnsDotStates() {
        val store = InMemoryRecentUseStore()
        // First refresh: no baselines -> grey, baselines recorded.
        val first = recordRecentUse(mapOf(keyA to 1000L, keyB to 0L), store)
        assertEquals(mapOf(keyA to false, keyB to false), first)
        assertEquals(RecentUseEntry(1000L, false), store.get(keyA))
        assertEquals(RecentUseEntry(0L, false), store.get(keyB))
        // Second refresh: A grew -> green, B unchanged -> grey.
        val second = recordRecentUse(mapOf(keyA to 9000L, keyB to 0L), store)
        assertEquals(mapOf(keyA to true, keyB to false), second)
        assertEquals(RecentUseEntry(9000L, true), store.get(keyA))
        // Third refresh: nothing moved -> both grey again.
        val third = recordRecentUse(mapOf(keyA to 9000L, keyB to 0L), store)
        assertEquals(mapOf(keyA to false, keyB to false), third)
    }

    @Test
    fun recordWithEmptyTransferKeepsPreviousState() {
        val store = InMemoryRecentUseStore()
        store.put(keyA, RecentUseEntry(5000L, true))
        val result = recordRecentUse(emptyMap(), store)
        assertTrue(result.isEmpty())
        assertEquals(RecentUseEntry(5000L, true), store.get(keyA))
    }
}
