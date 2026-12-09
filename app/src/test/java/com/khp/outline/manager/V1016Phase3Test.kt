package com.khp.outline.manager

import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.domain.AlertKind
import com.khp.outline.manager.domain.GB_OUT_WARN_DAYS
import com.khp.outline.manager.domain.LEAK_JUMP_BYTES
import com.khp.outline.manager.domain.LEAK_JUMP_WINDOW_MS
import com.khp.outline.manager.domain.PendingAlert
import com.khp.outline.manager.domain.UsageAlertReason
import com.khp.outline.manager.domain.UsageRow
import com.khp.outline.manager.domain.UsageSamplePoint
import com.khp.outline.manager.domain.UsageSnapshot
import com.khp.outline.manager.domain.alertDedupKey
import com.khp.outline.manager.domain.checkLeaks
import com.khp.outline.manager.domain.dailyRateBytesPerDay
import com.khp.outline.manager.domain.dayStartMs
import com.khp.outline.manager.domain.filterAlertsDue
import com.khp.outline.manager.domain.isGbOutWarning
import com.khp.outline.manager.domain.nextServerHealth
import com.khp.outline.manager.domain.predictDaysLeft
import com.khp.outline.manager.domain.ServerHealthDecision
import com.khp.outline.manager.domain.ServerHealthState
import com.khp.outline.manager.domain.shouldAlertToday
import com.khp.outline.manager.domain.usageSnapshotKey
import com.khp.outline.manager.widget.WidgetServerRow
import com.khp.outline.manager.widget.WidgetSnapshot
import com.khp.outline.manager.widget.buildWidgetSnapshot
import com.khp.outline.manager.widget.decodeReachability
import com.khp.outline.manager.widget.encodeReachability
import java.io.File
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.16 (Phase 3): leak detective, GB-out prediction, server-down
 * counter, widget snapshot, once-per-day notification dedup.
 * Pure-function tests + source wiring checks (V1015/V1016 style —
 * the ViewModel / Activity / worker need Android, so the wiring is
 * pinned by reading their source).
 */
class V1016Phase3Test {

    private val now: Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 10, 10, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private val gb = 1_000_000_000L
    private val fiveGb = 5_000_000_000L

    private fun row(traffic: Long, limit: Long? = 400 * gb) =
        UsageRow("s1", "k1", "Key1", traffic, limit)

    private fun snapshot(traffic: Long, atMs: Long) = UsageSnapshot(traffic, atMs)

    // ------------------------------------------------------------ leak ---

    @Test
    fun `leak - 5 GB jump in 10 minutes triggers`() {
        val alerts = checkLeaks(
            listOf(row(fiveGb)),
            mapOf(usageSnapshotKey("s1", "k1") to snapshot(0L, now - 10 * 60_000L)),
            now,
        )
        assertEquals(1, alerts.size)
        assertEquals(UsageAlertReason.Leak, alerts[0].reason)
    }

    @Test
    fun `leak - jump just under 5 GB does not trigger`() {
        val alerts = checkLeaks(
            listOf(row(fiveGb - 1)),
            mapOf(usageSnapshotKey("s1", "k1") to snapshot(0L, now - 10 * 60_000L)),
            now,
        )
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `leak - small trickle over 10 minutes does not trigger`() {
        val alerts = checkLeaks(
            listOf(row(500_000_000L)),
            mapOf(usageSnapshotKey("s1", "k1") to snapshot(0L, now - 10 * 60_000L)),
            now,
        )
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `leak - 5 GB jump spread over 31 minutes does not trigger`() {
        val alerts = checkLeaks(
            listOf(row(fiveGb)),
            mapOf(usageSnapshotKey("s1", "k1") to snapshot(0L, now - 31 * 60_000L)),
            now,
        )
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `leak - jump at exactly the 30 minute window edge triggers`() {
        val alerts = checkLeaks(
            listOf(row(fiveGb)),
            mapOf(usageSnapshotKey("s1", "k1") to snapshot(0L, now - LEAK_JUMP_WINDOW_MS)),
            now,
        )
        assertEquals(1, alerts.size)
    }

    @Test
    fun `leak - missing baseline never alerts`() {
        val alerts = checkLeaks(listOf(row(fiveGb)), emptyMap(), now)
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `leak - counter reset never alerts`() {
        val alerts = checkLeaks(
            listOf(row(100L)),
            mapOf(usageSnapshotKey("s1", "k1") to snapshot(fiveGb, now - 10 * 60_000L)),
            now,
        )
        assertTrue(alerts.isEmpty())
    }

    @Test
    fun `leak - threshold constants are 5 GB in 30 minutes`() {
        assertEquals(5_000_000_000L, LEAK_JUMP_BYTES)
        assertEquals(30L * 60 * 1000, LEAK_JUMP_WINDOW_MS)
    }

    // ------------------------------------------------------- prediction ---

    private fun sample(daysAgo: Double, trafficGb: Long): UsageSamplePoint {
        val msAgo = (daysAgo * 24 * 60 * 60 * 1000).toLong()
        return UsageSamplePoint(now - msAgo, trafficGb * gb)
    }

    @Test
    fun `prediction - steady use gives days left`() {
        // 10 GB/day over 3 days, 400 GB limit, 100 GB used -> 300 GB left -> 30 days.
        val samples = listOf(sample(3.0, 0), sample(0.0, 30))
        assertEquals(10 * gb, dailyRateBytesPerDay(samples, now))
        assertEquals(30, predictDaysLeft(400 * gb, 100 * gb, samples, now))
    }

    @Test
    fun `prediction - fast use gives few days left and warns`() {
        // 50 GB/day over 3 days, 400 GB limit, 100 GB used -> 300 GB left -> 6 days.
        val samples = listOf(sample(3.0, 0), sample(0.0, 150))
        assertEquals(6, predictDaysLeft(400 * gb, 100 * gb, samples, now))
        assertTrue(isGbOutWarning(predictDaysLeft(400 * gb, 100 * gb, samples, now)))
    }

    @Test
    fun `prediction - more than 7 days does not warn`() {
        val samples = listOf(sample(3.0, 0), sample(0.0, 30))
        assertEquals(30, predictDaysLeft(400 * gb, 100 * gb, samples, now))
        assertFalse(isGbOutWarning(predictDaysLeft(400 * gb, 100 * gb, samples, now)))
    }

    @Test
    fun `prediction - exactly 7 days warns`() {
        assertTrue(isGbOutWarning(GB_OUT_WARN_DAYS))
        assertFalse(isGbOutWarning(GB_OUT_WARN_DAYS + 1))
        assertTrue(isGbOutWarning(0))
    }

    @Test
    fun `prediction - no history returns null, never an invented number`() {
        assertNull(predictDaysLeft(400 * gb, 100 * gb, emptyList(), now))
        assertNull(predictDaysLeft(400 * gb, 100 * gb, listOf(sample(0.0, 100)), now))
        assertNull(dailyRateBytesPerDay(emptyList(), now))
    }

    @Test
    fun `prediction - history under 24 hours returns null`() {
        val samples = listOf(sample(0.5, 0), sample(0.0, 30))
        assertNull(predictDaysLeft(400 * gb, 100 * gb, samples, now))
        assertNull(dailyRateBytesPerDay(samples, now))
    }

    @Test
    fun `prediction - zero use returns null`() {
        val samples = listOf(sample(3.0, 50), sample(0.0, 50))
        assertNull(predictDaysLeft(400 * gb, 100 * gb, samples, now))
        assertNull(dailyRateBytesPerDay(samples, now))
    }

    @Test
    fun `prediction - counter reset returns null`() {
        val samples = listOf(sample(3.0, 200), sample(0.0, 10))
        assertNull(predictDaysLeft(400 * gb, 100 * gb, samples, now))
    }

    @Test
    fun `prediction - no limit or no traffic returns null`() {
        val samples = listOf(sample(3.0, 0), sample(0.0, 30))
        assertNull(predictDaysLeft(null, 100 * gb, samples, now))
        assertNull(predictDaysLeft(400 * gb, null, samples, now))
        assertNull(predictDaysLeft(0L, 100 * gb, samples, now))
    }

    @Test
    fun `prediction - already at the limit is 0 days`() {
        val samples = listOf(sample(3.0, 0), sample(0.0, 30))
        assertEquals(0, predictDaysLeft(400 * gb, 400 * gb, samples, now))
        assertEquals(0, predictDaysLeft(400 * gb, 401 * gb, samples, now))
    }

    @Test
    fun `prediction - samples older than 14 days are ignored`() {
        val samples = listOf(sample(20.0, 0), sample(15.0, 100), sample(3.0, 100), sample(0.0, 130))
        // Only the last 14 days count: 30 GB over 3 days = 10 GB/day.
        assertEquals(10 * gb, dailyRateBytesPerDay(samples, now))
    }

    // ------------------------------------------------------ server health ---

    @Test
    fun `server health - one failure only arms, never alerts`() {
        val (state, decision) = nextServerHealth(ServerHealthState(), probeOk = false)
        assertEquals(1, state.consecutiveFailures)
        assertFalse(state.downAlertSent)
        assertEquals(ServerHealthDecision.NoAction, decision)
    }

    @Test
    fun `server health - two failures still only arm`() {
        val (state, decision) = nextServerHealth(ServerHealthState(1, false), probeOk = false)
        assertEquals(2, state.consecutiveFailures)
        assertEquals(ServerHealthDecision.NoAction, decision)
    }

    @Test
    fun `server health - third consecutive failure alerts`() {
        val (state, decision) = nextServerHealth(ServerHealthState(2, false), probeOk = false)
        assertEquals(3, state.consecutiveFailures)
        assertTrue(state.downAlertSent)
        assertEquals(ServerHealthDecision.AlertDown, decision)
    }

    @Test
    fun `server health - no re-alert while already alerted`() {
        val (state, decision) = nextServerHealth(ServerHealthState(3, true), probeOk = false)
        assertEquals(4, state.consecutiveFailures)
        assertTrue(state.downAlertSent)
        assertEquals(ServerHealthDecision.NoAction, decision)
    }

    @Test
    fun `server health - success resets the counter`() {
        val (state, decision) = nextServerHealth(ServerHealthState(2, false), probeOk = true)
        assertEquals(0, state.consecutiveFailures)
        assertFalse(state.downAlertSent)
        assertEquals(ServerHealthDecision.NoAction, decision)
    }

    @Test
    fun `server health - success after an alert sends back-online only then`() {
        val (state, decision) = nextServerHealth(ServerHealthState(3, true), probeOk = true)
        assertEquals(0, state.consecutiveFailures)
        assertFalse(state.downAlertSent)
        assertEquals(ServerHealthDecision.AlertRecovered, decision)
    }

    @Test
    fun `server health - a single failure then success never alerts`() {
        val (armed, first) = nextServerHealth(ServerHealthState(), probeOk = false)
        assertEquals(ServerHealthDecision.NoAction, first)
        val (reset, second) = nextServerHealth(armed, probeOk = true)
        assertEquals(0, reset.consecutiveFailures)
        assertEquals(ServerHealthDecision.NoAction, second)
    }

    // ------------------------------------------------------------ dedup ---

    private fun pending(kind: AlertKind, keyId: String = "k1") =
        PendingAlert("s1", keyId, "Key1", kind)

    @Test
    fun `dedup - first alert of the day is due`() {
        val today = dayStartMs(now)
        assertTrue(shouldAlertToday(null, today))
        assertEquals(
            listOf(pending(AlertKind.Leak)),
            filterAlertsDue(listOf(pending(AlertKind.Leak)), emptyMap(), today),
        )
    }

    @Test
    fun `dedup - same key same condition twice in a day notifies once`() {
        val today = dayStartMs(now)
        val last = mapOf(alertDedupKey("s1", "k1", AlertKind.Leak) to today)
        assertFalse(shouldAlertToday(last[alertDedupKey("s1", "k1", AlertKind.Leak)], today))
        assertTrue(filterAlertsDue(listOf(pending(AlertKind.Leak)), last, today).isEmpty())
    }

    @Test
    fun `dedup - different conditions on the same key are independent`() {
        val today = dayStartMs(now)
        val last = mapOf(alertDedupKey("s1", "k1", AlertKind.Leak) to today)
        val due = filterAlertsDue(
            listOf(pending(AlertKind.Leak), pending(AlertKind.NearLimit), pending(AlertKind.GbOut)),
            last,
            today,
        )
        assertEquals(
            listOf(pending(AlertKind.NearLimit), pending(AlertKind.GbOut)),
            due,
        )
    }

    @Test
    fun `dedup - different keys are independent`() {
        val today = dayStartMs(now)
        val last = mapOf(alertDedupKey("s1", "k1", AlertKind.Leak) to today)
        val due = filterAlertsDue(
            listOf(pending(AlertKind.Leak, "k1"), pending(AlertKind.Leak, "k2")),
            last,
            today,
        )
        assertEquals(listOf(pending(AlertKind.Leak, "k2")), due)
    }

    @Test
    fun `dedup - next day the same alert is due again`() {
        val today = dayStartMs(now)
        val yesterday = today - 24L * 60 * 60 * 1000
        val last = mapOf(alertDedupKey("s1", "k1", AlertKind.Leak) to yesterday)
        assertTrue(shouldAlertToday(last[alertDedupKey("s1", "k1", AlertKind.Leak)], today))
        assertEquals(
            listOf(pending(AlertKind.Leak)),
            filterAlertsDue(listOf(pending(AlertKind.Leak)), last, today),
        )
    }

    // ------------------------------------------------------------ widget ---

    private fun sale(day: Int, priceKs: Long, dontCount: Boolean = false) = SaleRecord(
        serverId = "s1",
        serverName = "SG-FREE",
        keyId = "k$day",
        keyName = "Key$day",
        createdAtEpochMs = Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, day, 9, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis,
        termMonths = 1,
        termDays = null,
        priceKs = priceKs,
        dontCount = dontCount,
    )

    private fun server(id: String, name: String) = ServerEntity(
        id = id,
        displayName = name,
        trustSelfSigned = false,
        certSha256 = null,
        shareDomain = null,
        serverName = name,
        createdAt = now,
    )

    @Test
    fun `widget - today totals count today only, dontCount never counts`() {
        val sales = listOf(
            sale(10, 4_000),
            sale(10, 7_000),
            sale(9, 10_000), // yesterday — not today
            sale(10, 99_000, dontCount = true), // today but excluded
        )
        val snapshot = buildWidgetSnapshot(
            sales,
            listOf(server("s1", "SG-FREE")),
            mapOf("s1" to true),
            now,
        )
        assertEquals(2, snapshot.salesKeys)
        assertEquals(11_000L, snapshot.salesTotalKs)
        assertEquals(
            listOf(WidgetServerRow("s1", "SG-FREE", true)),
            snapshot.servers,
        )
    }

    @Test
    fun `widget - no sales today shows zero, dots from cached reachability`() {
        val snapshot = buildWidgetSnapshot(
            listOf(sale(9, 10_000)),
            listOf(server("s1", "SG-FREE"), server("s2", "JP-FREE")),
            mapOf("s1" to true, "s2" to false),
            now,
        )
        assertEquals(0, snapshot.salesKeys)
        assertEquals(0L, snapshot.salesTotalKs)
        assertEquals(
            listOf(
                WidgetServerRow("s2", "JP-FREE", false),
                WidgetServerRow("s1", "SG-FREE", true),
            ),
            snapshot.servers,
        )
    }

    @Test
    fun `widget - never-checked server shows an unknown dot`() {
        val snapshot = buildWidgetSnapshot(
            emptyList(),
            listOf(server("s1", "SG-FREE")),
            emptyMap(),
            now,
        )
        assertEquals(WidgetSnapshot(0, 0L, listOf(WidgetServerRow("s1", "SG-FREE", null))), snapshot)
    }

    @Test
    fun `widget - reachability round-trips and skips malformed entries`() {
        val map = mapOf("s1" to true, "s2" to false)
        assertEquals(map, decodeReachability(encodeReachability(map)))
        assertEquals(emptyMap<String, Boolean>(), decodeReachability(null))
        assertEquals(emptyMap<String, Boolean>(), decodeReachability(""))
        assertEquals(
            mapOf("s1" to true),
            decodeReachability("s1=1;broken;s2=x;s1=1"),
        )
    }

    // ------------------------------------------------------------ wiring ---

    private fun sourceFile(relative: String): String {
        val candidates = listOf(
            File("src/main/java/com/khp/outline/manager/$relative"),
            File("app/src/main/java/com/khp/outline/manager/$relative"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("$relative not found", found != null)
        return found!!.readText()
    }

    private fun stringsFile(locale: String): File {
        val candidates = listOf(
            File("src/main/res/values$locale/strings.xml"),
            File("app/src/main/res/values$locale/strings.xml"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("strings.xml not found for locale '$locale'", found != null)
        return found!!
    }

    private fun stringNames(file: File): Set<String> {
        val text = file.readText()
        val strings = Regex("""<string name="([^"]+)"""").findAll(text).map { it.groupValues[1] }
        val plurals = Regex("""<plurals name="([^"]+)"""").findAll(text).map { it.groupValues[1] }
        return (strings + plurals).toSet()
    }

    private fun manifestText(): String {
        val candidates = listOf(
            File("src/main/AndroidManifest.xml"),
            File("app/src/main/AndroidManifest.xml"),
        )
        val found = candidates.firstOrNull { it.exists() }
        assertTrue("AndroidManifest.xml not found", found != null)
        return found!!.readText()
    }

    @Test
    fun `wiring - refresh path runs the leak check and records samples and predictions`() {
        val source = sourceFile("MainViewModel.kt")
        assertTrue(source.contains("checkLeaks(rows, leakSnapshots, now)"))
        assertTrue(source.contains("recordLeakBaselines(rows, leakSnapshotStore, now)"))
        assertTrue(source.contains("usageSampleDao().insertAll(samples)"))
        assertTrue(source.contains("deleteOlderThan(now - GB_PREDICTION_MAX_AGE_MS)"))
        assertTrue(source.contains("predictDaysLeft(limit, traffic, points, now)"))
        assertTrue(source.contains("notifyKeyAlerts("))
        // No new polling loop and no new network call on create:
        // the alert check stays inside checkUsageAlerts (per refresh).
        assertTrue(source.contains("fun checkUsageAlerts(serverId: String? = null)"))
    }

    @Test
    fun `wiring - refresh and sales nudge the widget, never reload all servers`() {
        val source = sourceFile("MainViewModel.kt")
        assertTrue(source.contains("notifyWidgetChanged()"))
        assertTrue(source.contains("updateWidgetReachability(getApplication(), serverId, result.isSuccess)"))
        assertTrue(source.contains("refreshKhpWidget(getApplication())"))
    }

    @Test
    fun `wiring - App registers migration 5 to 6 and the alert channel`() {
        val source = sourceFile("App.kt")
        assertTrue(source.contains("MIGRATION_5_6"))
        assertTrue(source.contains("createAlertNotificationChannel(this)"))
        assertTrue(source.contains("scheduleServerHealth(this)"))
    }

    @Test
    fun `wiring - key card shows the leak line and the GB-out badge`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("UsageAlertReason.Leak"))
        assertTrue(source.contains("R.string.alert_leak"))
        assertTrue(source.contains("gbOutDays"))
        assertTrue(source.contains("R.string.gb_out_badge"))
        assertTrue(source.contains("R.string.gb_out_badge_today"))
    }

    @Test
    fun `wiring - Settings has the three independent alert toggles`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("R.string.alert_leak_toggle"))
        assertTrue(source.contains("R.string.alert_gb_prediction"))
        assertTrue(source.contains("R.string.alert_server_down"))
        assertTrue(source.contains("vm.setLeakAlertsEnabled(it)"))
        assertTrue(source.contains("vm.setGbPredictionEnabled(it)"))
        assertTrue(source.contains("vm.setServerDownAlertsEnabled(want)"))
        assertTrue(source.contains("onRequestNotificationPermission()"))
    }

    @Test
    fun `wiring - server health worker probes cheaply and re-checks before counting`() {
        val source = sourceFile("worker/ServerHealthWorker.kt")
        assertTrue(source.contains("probeServer(server.id)"))
        assertTrue(source.contains("delay(SERVER_HEALTH_RECHECK_DELAY_MS)"))
        assertTrue(source.contains("nextServerHealth(store.get(server.id), ok)"))
        assertTrue(source.contains("canPostNotifications(applicationContext)"))
        assertTrue(source.contains("ExistingPeriodicWorkPolicy.KEEP"))
    }

    @Test
    fun `wiring - widget provider reads cached data only`() {
        val source = sourceFile("widget/KhpWidgetProvider.kt")
        assertTrue(source.contains("buildWidgetSnapshot(sales, servers, reachability)"))
        assertTrue(source.contains("goAsync()"))
        assertTrue(source.contains("Dispatchers.IO"))
        // No network call in the widget: no api / probe / refresh.
        assertFalse(source.contains("probeServer"))
        assertFalse(source.contains("refreshServer"))
        assertFalse(source.contains("OutlineApi"))
    }

    @Test
    fun `wiring - manifest registers the widget and the notification permission`() {
        val manifest = manifestText()
        assertTrue(manifest.contains(".widget.KhpWidgetProvider"))
        assertTrue(manifest.contains("android.appwidget.provider"))
        assertTrue(manifest.contains("khp_widget_info"))
        assertTrue(manifest.contains("android.permission.POST_NOTIFICATIONS"))
    }

    @Test
    fun `wiring - Phase 3 strings exist in EN and MY alike`() {
        val en = stringNames(stringsFile(""))
        val my = stringNames(stringsFile("-my"))
        val phase3 = listOf(
            "alerts_title", "alert_leak", "alert_leak_toggle", "alert_leak_toggle_hint",
            "alert_gb_prediction", "alert_gb_prediction_hint",
            "alert_server_down", "alert_server_down_hint",
            "gb_out_badge", "gb_out_badge_today",
            "notif_channel_alerts",
            "notif_near_limit_title", "notif_near_limit_body",
            "notif_fast_use_title", "notif_fast_use_body",
            "notif_leak_title", "notif_leak_body",
            "notif_gb_out_title", "notif_gb_out_body",
            "notif_server_down_title", "notif_server_down_body",
            "notif_server_back_title", "notif_server_back_body",
            "widget_name", "widget_today_sales", "widget_no_sales", "widget_sales_summary",
        )
        for (name in phase3) {
            assertTrue("EN missing $name", en.contains(name))
            assertTrue("MY missing $name", my.contains(name))
        }
    }

    @Test
    fun `wiring - usage history stays out of the backup format`() {
        val source = sourceFile("data/BackupCodec.kt")
        assertFalse(source.contains("usage_samples"))
        assertFalse(source.contains("UsageSample"))
    }
}
