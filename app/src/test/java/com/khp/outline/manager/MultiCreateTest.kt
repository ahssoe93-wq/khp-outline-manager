package com.khp.outline.manager

import com.khp.outline.manager.domain.MultiCreate
import com.khp.outline.manager.domain.ServerCreateResult
import com.khp.outline.manager.domain.summarizeMultiCreate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

/** v1.0.8: create one key on SG+JP+TH at once — pure suffix / preview / aggregation rules. */
class MultiCreateTest {

    @Test
    fun suffixedNameAddsShortCodePerServer() {
        assertEquals("KHP-VPN2-SG", MultiCreate.suffixedKeyName("KHP-VPN2", "SG-FREE"))
        assertEquals("KHP-VPN2-JP", MultiCreate.suffixedKeyName("KHP-VPN2", "JP-FREE"))
        assertEquals("KHP-VPN2-TH", MultiCreate.suffixedKeyName("KHP-VPN2", "TH-XI"))
    }

    @Test
    fun suffixedNameUsesFirstTokenUppercased() {
        // A server whose display name has no '-' still gets a suffix.
        assertEquals("KHP-VPN2-TEST", MultiCreate.suffixedKeyName("KHP-VPN2", "Test"))
        assertEquals("KHP-VPN2-SG", MultiCreate.suffixedKeyName("KHP-VPN2", "sg-free"))
        assertEquals("KHP-VPN2-SG", MultiCreate.suffixedKeyName("KHP-VPN2", "SG FREE"))
        assertEquals("KHP-VPN2-KHP", MultiCreate.suffixedKeyName("KHP-VPN2", "KHP-PRE1S"))
    }

    @Test
    fun suffixedNameTrimsBaseAndKeepsItOtherwiseUnchanged() {
        assertEquals("KHP-VPN2-SG", MultiCreate.suffixedKeyName("  KHP-VPN2  ", "SG-FREE"))
        assertEquals("Ko Hein-SG", MultiCreate.suffixedKeyName("Ko Hein", "SG-FREE"))
    }

    @Test
    fun suffixedNameWithNoServerCodeKeepsBaseName() {
        assertEquals("KHP-VPN2", MultiCreate.suffixedKeyName("KHP-VPN2", ""))
        assertEquals("KHP-VPN2", MultiCreate.suffixedKeyName("KHP-VPN2", "   "))
    }

    @Test
    fun previewLineMatchesSampleFormat() {
        // Night 12:00 of 9 Jan 2027 (midnight ending that day).
        val expiresAt = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2027)
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(
            "KHP-VPN2-SG • 400 GB • Exp 9/1/2027",
            MultiCreate.formatPreviewLine("KHP-VPN2-SG", 400L, expiresAt),
        )
    }

    @Test
    fun previewLineOmitsMissingGbOrExpiry() {
        assertEquals("KHP-VPN2-SG • 400 GB", MultiCreate.formatPreviewLine("KHP-VPN2-SG", 400L, null))
        val expiresAt = Calendar.getInstance().apply {
            set(Calendar.YEAR, 2027)
            set(Calendar.MONTH, Calendar.JANUARY)
            set(Calendar.DAY_OF_MONTH, 10)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        assertEquals(
            "KHP-VPN2-SG • Exp 9/1/2027",
            MultiCreate.formatPreviewLine("KHP-VPN2-SG", null, expiresAt),
        )
        assertEquals("KHP-VPN2-SG", MultiCreate.formatPreviewLine("KHP-VPN2-SG", null, null))
    }

    @Test
    fun summaryAllSucceeded() {
        val summary = summarizeMultiCreate(
            listOf(
                ServerCreateResult.Created("sg", "1"),
                ServerCreateResult.Created("jp", "2"),
                ServerCreateResult.Created("th", "3"),
            ),
        )
        assertTrue(summary.allSucceeded)
        assertFalse(summary.hasFailure)
        assertEquals(3, summary.created.size)
        assertTrue(summary.failedServerIds.isEmpty())
    }

    @Test
    fun summaryAllSucceededWithAlreadyCreated() {
        // Every server has the key (one freshly made, one already there) —
        // still a full success, nothing to retry.
        val summary = summarizeMultiCreate(
            listOf(
                ServerCreateResult.Created("sg", "1"),
                ServerCreateResult.AlreadyCreated("jp", "9"),
            ),
        )
        assertTrue(summary.allSucceeded)
        assertFalse(summary.hasFailure)
        assertEquals(listOf("jp"), summary.alreadyCreated.map { it.serverId })
    }

    @Test
    fun summaryPartialFailureListsOnlyFailedServersForRetry() {
        val summary = summarizeMultiCreate(
            listOf(
                ServerCreateResult.Created("sg", "1"),
                ServerCreateResult.Failed("jp"),
                ServerCreateResult.AlreadyCreated("th", "7"),
            ),
        )
        assertFalse(summary.allSucceeded)
        assertTrue(summary.hasFailure)
        // Retry re-runs ONLY the failed server — created / already-created
        // servers are never re-created.
        assertEquals(listOf("jp"), summary.failedServerIds)
    }

    @Test
    fun summaryAllFailed() {
        val summary = summarizeMultiCreate(
            listOf(
                ServerCreateResult.Failed("sg"),
                ServerCreateResult.Failed("jp"),
                ServerCreateResult.Failed("th"),
            ),
        )
        assertFalse(summary.allSucceeded)
        assertTrue(summary.hasFailure)
        assertEquals(listOf("sg", "jp", "th"), summary.failedServerIds)
    }

    @Test
    fun summaryEmptyIsNotSuccess() {
        val summary = summarizeMultiCreate(emptyList())
        assertFalse(summary.allSucceeded)
        assertFalse(summary.hasFailure)
    }
}
