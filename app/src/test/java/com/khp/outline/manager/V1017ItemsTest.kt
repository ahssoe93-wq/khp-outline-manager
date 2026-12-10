package com.khp.outline.manager

import com.khp.outline.manager.api.ApiError
import com.khp.outline.manager.api.WrongSecretException
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.domain.AlertKind
import com.khp.outline.manager.domain.ExpiringKey
import com.khp.outline.manager.domain.UnpaidCreditKey
import com.khp.outline.manager.domain.alertDedupKey
import com.khp.outline.manager.domain.classifyRefreshError
import com.khp.outline.manager.domain.creditAgeText
import com.khp.outline.manager.domain.creditSaleRows
import com.khp.outline.manager.domain.expiringAlerts
import com.khp.outline.manager.domain.formatShortDay
import com.khp.outline.manager.worker.backupHours
import java.io.File
import java.io.IOException
import java.util.Calendar
import javax.net.ssl.SSLException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.17: two backup times, expiring-soon notifications, backup
 * health warning, exact refresh errors, credit age, app shortcuts,
 * Daily Sales wide layout, one-line all-servers stats. Pure-function
 * tests + source wiring checks (V1015/V1016 style).
 */
class V1017ItemsTest {

    private fun epoch(year: Int, month: Int, day: Int, hour: Int = 10): Long =
        Calendar.getInstance().apply {
            set(year, month, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /** Midnight starting the day [daysFromToday] days from today. */
    private fun midnightPlusDays(daysFromToday: Int): Long =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, daysFromToday)
        }.timeInMillis

    // ------------------------------------------------ item 1: daily sales ---

    @Test
    fun `day label has no year - Dec 10`() {
        assertEquals("Dec 10", formatShortDay(epoch(2026, Calendar.DECEMBER, 10)))
        assertEquals("Dec 9", formatShortDay(epoch(2026, Calendar.DECEMBER, 9)))
    }

    @Test
    fun `wiring - daily sales rows use the short day label and the wide columns`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("formatShortDay(day)"))
        assertTrue(source.contains("Modifier.weight(33f)"))
        assertTrue(source.contains("Modifier.weight(25f)"))
        assertTrue(source.contains("Modifier.weight(18f)"))
        assertTrue(source.contains("Modifier.weight(24f)"))
        assertTrue(source.contains("Modifier.weight(37f)"))
    }

    // ------------------------------------------------ item 2: two backup times ---

    @Test
    fun `second backup time is unset by default`() {
        val settings = AutoBackupSettings()
        assertEquals(9, settings.backupHour)
        assertNull(settings.backupHour2)
        assertEquals(listOf(9), backupHours(settings))
    }

    @Test
    fun `two backup times schedule two hours`() {
        val settings = AutoBackupSettings(backupHour = 9, backupHour2 = 21)
        assertEquals(listOf(9, 21), backupHours(settings))
    }

    @Test
    fun `wiring - settings has a second time picker and schedules both slots`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("R.string.backup_time_2"))
        assertTrue(source.contains("R.string.backup_time_not_set"))
        assertTrue(source.contains("scheduleAutoBackups(context, settings)"))
        assertTrue(source.contains("cancelAutoBackupSecond(context)"))
        assertTrue(source.contains("AUTO_BACKUP_UNIQUE_WORK_NAME_2"))
        val worker = sourceFile("worker/AutoBackupWorker.kt")
        assertTrue(worker.contains("AUTO_BACKUP_UNIQUE_WORK_NAME_2 = \"khp-auto-backup-2\""))
    }

    // -------------------------------------------- item 3: expiring alerts ---

    @Test
    fun `expiring in 3 days notifies once as Expiring3Days`() {
        // Expiry at midnight starting day +4: last valid day is +3.
        val key = ExpiringKey("s1", "k1", "FOK-SG_Exp_14_12_2026", midnightPlusDays(4))
        val alerts = expiringAlerts(listOf(key))
        assertEquals(1, alerts.size)
        assertEquals(AlertKind.Expiring3Days, alerts[0].kind)
        assertEquals("FOK-SG", alerts[0].keyName)
    }

    @Test
    fun `expiring today notifies once as ExpiringToday`() {
        // Expiry at midnight starting tomorrow: last valid day is today.
        val key = ExpiringKey("s1", "k1", "FOK-SG", midnightPlusDays(1))
        val alerts = expiringAlerts(listOf(key))
        assertEquals(1, alerts.size)
        assertEquals(AlertKind.ExpiringToday, alerts[0].kind)
    }

    @Test
    fun `other expiry distances and missing expiry never notify`() {
        val keys = listOf(
            ExpiringKey("s1", "k1", "A", midnightPlusDays(6)), // 5 days out
            ExpiringKey("s1", "k2", "B", midnightPlusDays(3)), // 2 days out
            ExpiringKey("s1", "k3", "C", midnightPlusDays(0)), // expired yesterday
            ExpiringKey("s1", "k4", "D", null), // no expiry
        )
        assertTrue(expiringAlerts(keys).isEmpty())
    }

    @Test
    fun `the 3-day and expiry-day events dedup separately`() {
        // Different kinds -> different dedup keys -> both events fire.
        assertTrue(
            alertDedupKey("s1", "k1", AlertKind.Expiring3Days) !=
                alertDedupKey("s1", "k1", AlertKind.ExpiringToday),
        )
    }

    @Test
    fun `wiring - expiring alerts ride the refresh and the health worker`() {
        val vm = sourceFile("MainViewModel.kt")
        assertTrue(vm.contains("expiringAlerts(expiringKeys, nowMs)"))
        val worker = sourceFile("worker/ServerHealthWorker.kt")
        assertTrue(worker.contains("expiringAlerts(keys, now)"))
    }

    // ------------------------------------------- item 4: backup warning ---

    @Test
    fun `wiring - settings shows a red warning when the backup is not working`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("R.string.backup_warning_no_bot"))
        assertTrue(source.contains("R.string.backup_warning_last_failed"))
        assertTrue(source.contains("lastAutoBackupFailedAt"))
        val worker = sourceFile("worker/AutoBackupWorker.kt")
        assertTrue(worker.contains("recordAutoBackupOutcome"))
        assertTrue(worker.contains("PREFS_LAST_AUTO_BACKUP_FAILED_AT_MS"))
    }

    // ------------------------------------------- item 5: refresh errors ---

    @Test
    fun `offline phone reports NoInternet whatever the exception says`() {
        assertEquals(ApiError.NoInternet, classifyRefreshError(false, IOException("boom")))
        assertEquals(ApiError.NoInternet, classifyRefreshError(false, null))
        assertEquals(ApiError.NoInternet, classifyRefreshError(false, WrongSecretException()))
    }

    @Test
    fun `online refresh maps each cause to its own error`() {
        assertEquals(ApiError.WrongSecret, classifyRefreshError(true, WrongSecretException()))
        assertEquals(ApiError.Certificate, classifyRefreshError(true, SSLException("cert")))
        assertEquals(ApiError.Unreachable, classifyRefreshError(true, IOException("refused")))
        assertEquals(ApiError.Generic, classifyRefreshError(true, RuntimeException("weird")))
        assertEquals(ApiError.Generic, classifyRefreshError(true, null))
    }

    @Test
    fun `wiring - refresh toasts use the classified reason`() {
        val source = sourceFile("MainViewModel.kt")
        assertTrue(source.contains("refreshErrorRes(result.exceptionOrNull())"))
        assertTrue(source.contains("refreshErrorRes(firstFailure)"))
        assertTrue(source.contains("ApiError.NoInternet -> R.string.error_no_internet"))
    }

    // ------------------------------------------------- item 6: credit age ---

    @Test
    fun `credit age counts whole days since creation`() {
        val now = epoch(2026, Calendar.DECEMBER, 10)
        assertEquals("unpaid 5 days", creditAgeText(epoch(2026, Calendar.DECEMBER, 5), now))
        assertEquals("unpaid 1 day", creditAgeText(epoch(2026, Calendar.DECEMBER, 9), now))
        assertEquals("unpaid today", creditAgeText(epoch(2026, Calendar.DECEMBER, 10), now))
        assertNull(creditAgeText(null, now))
    }

    @Test
    fun `credit rows carry their unpaid age`() {
        val now = epoch(2026, Calendar.DECEMBER, 10)
        val keys = listOf(
            UnpaidCreditKey("s1", "k1", "FOK-SG", epoch(2026, Calendar.DECEMBER, 5), null, null, 4000L),
        )
        val rows = creditSaleRows(keys, emptyList(), now)
        assertEquals(1, rows.size)
        assertEquals("unpaid 5 days", rows[0].creditAgeText)
    }

    @Test
    fun `wiring - credit rows render the unpaid age`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("row.creditAgeText"))
    }

    // ------------------------------------------------- item 7: shortcuts ---

    @Test
    fun `wiring - shortcuts file declares add key, backup now and daily sales`() {
        val file = listOf(
            File("src/main/res/xml/shortcuts.xml"),
            File("app/src/main/res/xml/shortcuts.xml"),
        ).firstOrNull { it.exists() }
        assertTrue("shortcuts.xml not found", file != null)
        val text = file!!.readText()
        assertTrue(text.contains("android:shortcutId=\"add_key\""))
        assertTrue(text.contains("android:shortcutId=\"backup_now\""))
        assertTrue(text.contains("android:shortcutId=\"daily_sales\""))
        assertTrue(text.contains("khp://add_key"))
        assertTrue(text.contains("khp://backup_now"))
        assertTrue(text.contains("khp://daily_sales"))
        val manifest = manifestText()
        assertTrue(manifest.contains("android.app.shortcuts"))
        assertTrue(manifest.contains("android:launchMode=\"singleTop\""))
        val activity = sourceFile("MainActivity.kt")
        assertTrue(activity.contains("onNewIntent"))
        assertTrue(activity.contains("\"daily_sales\""))
        assertTrue(activity.contains("\"backup_now\""))
        assertTrue(activity.contains("dialog = Dialog.AddKey"))
    }

    // ---------------------------------------------- item 8: server stats ---

    @Test
    fun `wiring - server card stats are one line of balls and bars`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("BarChartIcon()"))
        assertTrue(source.contains("Color(0xFF3B82F6)"))
        assertTrue(source.contains("Color(0xFFF44336)"))
        assertTrue(!source.contains("\"Active: \""))
    }

    // ------------------------------------------------- strings stay in sync ---

    @Test
    fun `EN and MY string sets stay in sync including the new v1017 strings`() {
        val en = stringNames(stringsFile(""))
        val my = stringNames(stringsFile("-my"))
        assertEquals(en, my)
        for (name in listOf(
            "backup_time_1", "backup_time_2", "backup_time_2_hint",
            "backup_time_not_set", "backup_warning_no_bot",
            "backup_warning_last_failed", "error_no_internet",
            "notif_expiring_3days_title", "notif_expiring_3days_body",
            "notif_expiring_today_title", "notif_expiring_today_body",
        )) {
            assertTrue("missing string '$name' in EN", en.contains(name))
            assertTrue("missing string '$name' in MY", my.contains(name))
        }
    }

    // ------------------------------------------------------------ helpers ---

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
}
