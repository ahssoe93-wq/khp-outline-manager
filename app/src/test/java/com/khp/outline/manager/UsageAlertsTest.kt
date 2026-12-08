package com.khp.outline.manager

import com.khp.outline.manager.domain.InMemoryUsageSnapshotStore
import com.khp.outline.manager.domain.UsageAlertReason
import com.khp.outline.manager.domain.UsageRow
import com.khp.outline.manager.domain.UsageSnapshot
import com.khp.outline.manager.domain.alertCountsByServer
import com.khp.outline.manager.domain.checkAlerts
import com.khp.outline.manager.domain.checkAndRecordAlerts
import com.khp.outline.manager.domain.usageSnapshotKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** v1.0.7: usage alerts — 80% of limit, or >= 5 GB jumped within 3 hours. */
class UsageAlertsTest {

    private val hourMs = 60L * 60 * 1000
    private val now = 1_800_000_000_000L

    private fun row(
        keyId: String = "1",
        traffic: Long?,
        limit: Long?,
        serverId: String = "sg",
    ) = UsageRow(serverId, keyId, "Key $keyId", traffic, limit)

    @Test
    fun nearLimitAtExactly80Percent() {
        val alerts = checkAlerts(listOf(row(traffic = 320_000_000_000L, limit = 400_000_000_000L)), emptyMap(), now)
        assertEquals(listOf(UsageAlertReason.NearLimit), alerts.map { it.reason })
    }

    @Test
    fun below80PercentNoAlert() {
        val alerts = checkAlerts(listOf(row(traffic = 319_000_000_000L, limit = 400_000_000_000L)), emptyMap(), now)
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun noLimitNeverNearLimit() {
        val alerts = checkAlerts(listOf(row(traffic = 9_000_000_000_000L, limit = null)), emptyMap(), now)
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun fastJumpWithin3HoursAlerts() {
        val snapshots = mapOf(usageSnapshotKey("sg", "1") to UsageSnapshot(100_000_000_000L, now - 2 * hourMs))
        val alerts = checkAlerts(listOf(row(traffic = 106_000_000_000L, limit = 400_000_000_000L)), snapshots, now)
        assertEquals(listOf(UsageAlertReason.FastUse), alerts.map { it.reason })
    }

    @Test
    fun jumpJustUnder5GbDoesNotAlert() {
        val snapshots = mapOf(usageSnapshotKey("sg", "1") to UsageSnapshot(100_000_000_000L, now - 2 * hourMs))
        val alerts = checkAlerts(listOf(row(traffic = 104_999_999_999L, limit = 400_000_000_000L)), snapshots, now)
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun oldBaselineNeverAlerts() {
        // +10 GB, but the baseline is 4 hours old: its window closed.
        val snapshots = mapOf(usageSnapshotKey("sg", "1") to UsageSnapshot(100_000_000_000L, now - 4 * hourMs))
        val alerts = checkAlerts(listOf(row(traffic = 110_000_000_000L, limit = 400_000_000_000L)), snapshots, now)
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun noBaselineNeverAlertsFastUse() {
        val alerts = checkAlerts(listOf(row(traffic = 100_000_000_000L, limit = 400_000_000_000L)), emptyMap(), now)
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun slowUseOver3HoursNeverAlerts() {
        // +1 GB in just under 3 hours: slow use, no alert.
        val snapshots = mapOf(usageSnapshotKey("sg", "1") to UsageSnapshot(100_000_000_000L, now - 2 * hourMs - 59 * 60 * 1000L))
        val alerts = checkAlerts(listOf(row(traffic = 101_000_000_000L, limit = 400_000_000_000L)), snapshots, now)
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun keyCanCarryBothReasons() {
        val snapshots = mapOf(usageSnapshotKey("sg", "1") to UsageSnapshot(310_000_000_000L, now - hourMs))
        val alerts = checkAlerts(listOf(row(traffic = 320_000_000_000L, limit = 400_000_000_000L)), snapshots, now)
        assertEquals(
            listOf(UsageAlertReason.FastUse, UsageAlertReason.NearLimit),
            alerts.map { it.reason }.sortedBy { it.name },
        )
    }

    @Test
    fun alertCountsByServer() {
        val snapshots = mapOf(usageSnapshotKey("sg", "1") to UsageSnapshot(0L, now - hourMs))
        val rows = listOf(
            row("1", 320_000_000_000L, 400_000_000_000L, "sg"),
            row("2", 6_000_000_000L, 400_000_000_000L, "sg"),
            row("3", 320_000_000_000L, 400_000_000_000L, "jp"),
        )
        val alerts = checkAlerts(rows, snapshots, now)
        assertEquals(mapOf("sg" to 2, "jp" to 1), alertCountsByServer(alerts))
    }

    @Test
    fun windowPolicyStoresBaselineThenAlertsThenResets() {
        val store = InMemoryUsageSnapshotStore()
        val key = row("1", 100_000_000_000L, 400_000_000_000L)
        // First sight: baseline stored, no alert.
        assertTrue(checkAndRecordAlerts(listOf(key), store, now).isEmpty())
        // +1 GB an hour later: slow, no alert, baseline kept.
        assertTrue(checkAndRecordAlerts(listOf(key.copy(trafficBytes = 101_000_000_000L)), store, now + hourMs).isEmpty())
        // +6 GB more within the window: alert, baseline replaced.
        val alerts = checkAndRecordAlerts(listOf(key.copy(trafficBytes = 107_000_000_000L)), store, now + 2 * hourMs)
        assertEquals(listOf(UsageAlertReason.FastUse), alerts.map { it.reason })
        // Same traffic right after: no repeat alert (needs ANOTHER 5 GB).
        assertTrue(checkAndRecordAlerts(listOf(key.copy(trafficBytes = 107_000_000_000L)), store, now + 2 * hourMs + 60_000L).isEmpty())
        // 3h after the alert baseline, +1 GB: window closed, baseline replaced, no alert.
        assertTrue(
            checkAndRecordAlerts(
                listOf(key.copy(trafficBytes = 108_000_000_000L)),
                store,
                now + 5 * hourMs + 60_000L,
            ).isEmpty(),
        )
        assertEquals(UsageSnapshot(108_000_000_000L, now + 5 * hourMs + 60_000L), store.get("sg", "1"))
    }
}
