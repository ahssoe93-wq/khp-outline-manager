package com.khp.outline.manager

import com.khp.outline.manager.data.AutoBackupEntry
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.BackupSecrets
import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.domain.AppUpdate
import com.khp.outline.manager.domain.dailySalesReportText
import com.khp.outline.manager.repository.KeyRow
import com.khp.outline.manager.repository.OutlineRepository
import com.khp.outline.manager.worker.KEY_CHANGE_BACKUP_DELAY_MINUTES
import com.khp.outline.manager.worker.autoBackupCaption
import com.khp.outline.manager.worker.backupTimes
import com.khp.outline.manager.worker.millisUntilNextBackupTime
import com.khp.outline.manager.worker.millisUntilNextMidnight
import java.io.File
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.18: all-servers rack icon, AM/PM backup time picker with
 * minutes, password-locked bot entries in the backup file,
 * update-migration warning, notifications-off reminder, backup on key
 * change, bulk move all keys, daily sales report at 00:00, Never used
 * flag, renew from notification. Pure-function tests + source wiring
 * checks (V1015/V1016/V1017 style).
 */
class V1018ItemsTest {

    private fun at(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long =
        Calendar.getInstance().apply {
            set(year, month, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    /**
     * Midnight [days] days before [nowMs] (device-local) — the
     * never-used tests anchor creation times to the FIXED [nowMs] of
     * the test, never to the real today, so they pass in any timezone
     * on any day.
     */
    private fun daysAgo(days: Int, nowMs: Long): Long =
        Calendar.getInstance().apply {
            timeInMillis = nowMs
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_MONTH, -days)
        }.timeInMillis

    private fun keyRow(trafficBytes: Long?, createdAtEpochMs: Long?): KeyRow =
        KeyRow(
            serverId = "s1", serverName = "SG-FREE", keyId = "k1",
            name = "AungAung__11_3_2027", displayName = "AungAung__11_3_2027",
            accessUrl = "ss://x", shareUrl = "ss://x",
            trafficBytes = trafficBytes, dataLimitBytes = 400_000_000_000L,
            expiresAtEpochMs = null, createdAtEpochMs = createdAtEpochMs,
        )

    private fun sale(serverId: String, dayStartMs: Long, priceKs: Long): SaleRecord =
        SaleRecord(
            serverId = serverId, serverName = serverId, keyId = "k-$serverId-$priceKs",
            keyName = "Key", createdAtEpochMs = dayStartMs + 10 * 60 * 60 * 1000,
            termMonths = 1, termDays = null, priceKs = priceKs,
        )

    // ------------------------------------------------ item 1: rack icon ---

    @Test
    fun `wiring - All servers drawer row uses the server-rack icon`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("Icons.Filled.Dns"))
    }

    // --------------------------------- item 2: AM/PM time picker ---

    @Test
    fun `backup time - 12-hour labels`() {
        assertEquals("11:30 AM", formatBackupTime12Hour(11, 30))
        assertEquals("12:00 AM", formatBackupTime12Hour(0, 0))
        assertEquals("12:00 PM", formatBackupTime12Hour(12, 0))
        assertEquals("1:05 PM", formatBackupTime12Hour(13, 5))
        assertEquals("11:59 PM", formatBackupTime12Hour(23, 59))
        assertEquals("9:00 AM", formatBackupTime12Hour(9, 0))
    }

    @Test
    fun `backup time - millis until next time is strictly in the future`() {
        val now = at(2026, Calendar.DECEMBER, 11, 9, 0)
        // 09:30 today is 30 minutes away.
        assertEquals(30L * 60 * 1000, millisUntilNextBackupTime(9, 30, now))
        // 09:00 already passed (now IS 09:00) — tomorrow, a full day.
        assertEquals(24L * 60 * 60 * 1000, millisUntilNextBackupTime(9, 0, now))
        // 08:00 passed — tomorrow 08:00, 23 hours away.
        assertEquals(23L * 60 * 60 * 1000, millisUntilNextBackupTime(8, 0, now))
        // Out-of-range inputs are clamped, not crashed (75 -> 59).
        assertEquals(59L * 60 * 1000, millisUntilNextBackupTime(9, 75, now))
    }

    @Test
    fun `backup time - backupTimes lists one or two times`() {
        val one = AutoBackupSettings(backupHour = 9, backupMinute = 30, backupHour2 = null)
        assertEquals(listOf(9 to 30), backupTimes(one))
        val two = AutoBackupSettings(backupHour = 9, backupMinute = 30, backupHour2 = 1, backupMinute2 = 5)
        assertEquals(listOf(9 to 30, 1 to 5), backupTimes(two))
        val twoUnsetMinute = AutoBackupSettings(backupHour = 0, backupMinute = 0, backupHour2 = 1, backupMinute2 = null)
        assertEquals(listOf(0 to 0, 1 to 0), backupTimes(twoUnsetMinute))
    }

    @Test
    fun `wiring - picker is hour-minute boxes plus AM-PM pills, no clock dial`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("TimeNumberBox"))
        assertTrue(source.contains("AmPmPill"))
        assertTrue(source.contains("backup_time_minutes_note"))
        assertFalse(source.contains("rememberTimePickerState"))
    }

    // ------------------------------ item 3: locked bot entries ---

    @Test
    fun `backup secrets - round-trip with the right password`() {
        val plaintext = "bot123:AAE|5405888258;bot456:BBF|6281197849"
        val encrypted = BackupSecrets.encrypt("s3cret", plaintext)
        assertEquals(plaintext, BackupSecrets.decrypt("s3cret", encrypted))
        // JSON round-trip (what the backup file stores).
        val restored = BackupSecrets.Encrypted.fromJson(encrypted.toJson())
        assertEquals(plaintext, restored?.let { BackupSecrets.decrypt("s3cret", it) })
    }

    @Test
    fun `backup secrets - wrong password and damaged data give null`() {
        val encrypted = BackupSecrets.encrypt("s3cret", "bot123:AAE|5405888258")
        assertNull(BackupSecrets.decrypt("wrong", encrypted))
        assertNull(BackupSecrets.Encrypted.fromJson("not json"))
        // A well-formed blob with garbage hex parses (fromJson is
        // lenient) but never decrypts — the GCM/hex check fails.
        val garbage = BackupSecrets.Encrypted.fromJson("""{"v":1,"salt":"zz","iv":"zz","data":"zz"}""")
        assertEquals(1, garbage?.version)
        assertNull(garbage?.let { BackupSecrets.decrypt("s3cret", it) })
    }

    @Test
    fun `backup secrets - no complete bot entry means no secrets in the file`() {
        val empty = AutoBackupSettings(backupPassword = "s3cret")
        assertNull(com.khp.outline.manager.data.encryptedBackupSecretsFor(empty))
        val noPassword = AutoBackupSettings(
            backupPassword = "",
            entries = listOf(AutoBackupEntry("tok", "123")),
        )
        assertNull(com.khp.outline.manager.data.encryptedBackupSecretsFor(noPassword))
    }

    @Test
    fun `wiring - backup file carries the locked secrets and restore asks for the password`() {
        val codec = sourceFile("data/BackupCodec.kt")
        assertTrue(codec.contains("backupSecrets"))
        val vm = sourceFile("MainViewModel.kt")
        assertTrue(vm.contains("pendingBackupSecrets"))
        assertTrue(vm.contains("unlockBackupSecrets"))
        val activity = sourceFile("MainActivity.kt")
        assertTrue(activity.contains("BackupPasswordDialog"))
        assertTrue(activity.contains("backup_password"))
    }

    // ------------------------- item 4: migration warning ---

    @Test
    fun `migration warning - only a different certificate warns`() {
        assertFalse(AppUpdate.needsMigrationWarning(null))
        assertFalse(AppUpdate.needsMigrationWarning(AppUpdate.EXPECTED_RELEASE_CERT_SHA256))
        assertFalse(
            AppUpdate.needsMigrationWarning(
                AppUpdate.EXPECTED_RELEASE_CERT_SHA256.uppercase(),
            ),
        )
        assertTrue(AppUpdate.needsMigrationWarning("44c2c04d297a12691c1881c2a8e94eb124335426ccc1d908db352cf5e69b6e47"))
    }

    @Test
    fun `migration warning - sameCertificate is case-insensitive`() {
        assertTrue(AppUpdate.sameCertificate("aabb", "AABB"))
        assertFalse(AppUpdate.sameCertificate("aabb", "aacc"))
        assertFalse(AppUpdate.sameCertificate(null, "aabb"))
    }

    @Test
    fun `wiring - update dialog warns before download with a Backup now button`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("update_migration_warning"))
        assertTrue(source.contains("needsMigration"))
        assertTrue(source.contains("onBackupNow"))
        assertTrue(source.contains("updateNeedsMigrationWarning"))
    }

    // ---------------------- item 5: notifications-off reminder ---

    @Test
    fun `wiring - Settings shows the one-time notifications-off notice`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("alerts_notif_off"))
        assertTrue(source.contains("areAlertNotificationsEnabled"))
        assertTrue(source.contains("PREFS_NOTIF_OFF_REMINDER_SHOWN"))
        val alerts = sourceFile("data/AlertNotifications.kt")
        assertTrue(alerts.contains("fun areAlertNotificationsEnabled"))
    }

    // ------------------------- item 6: backup on key change ---

    @Test
    fun `change backup - filenames carry _CHANGE and never match daily names`() {
        val ts = at(2026, Calendar.DECEMBER, 11, 1, 15)
        assertEquals(
            "outline_SG-FREE_CHANGE_2026-12-11_01-15.json",
            BackupCodec.backupChangeFileName("SG-FREE", ts),
        )
        assertEquals(
            "outline_SG-FREE_2026-12-11_01-15.json",
            BackupCodec.backupFileName("SG-FREE", ts),
        )
        assertEquals(
            "outline_My_Server_CHANGE_2026-12-11_01-15.json",
            BackupCodec.backupChangeFileName("My Server!", ts),
        )
        assertEquals(
            "🤎SG-FREE_CHANGE_2026-12-11_01-15",
            autoBackupCaption("SG-FREE", ts, changeBackup = true),
        )
        assertEquals(
            "🤎SG-FREE_2026-12-11_01-15",
            autoBackupCaption("SG-FREE", ts, changeBackup = false),
        )
    }

    @Test
    fun `change backup - batching wait is 2 minutes`() {
        assertEquals(2L, KEY_CHANGE_BACKUP_DELAY_MINUTES)
    }

    @Test
    fun `wiring - every key mutation queues the batched backup`() {
        val vm = sourceFile("MainViewModel.kt")
        assertTrue(vm.contains("notifyKeyChanged()"))
        assertTrue(vm.contains("requestKeyChangeBackup"))
        val worker = sourceFile("worker/KeyChangeBackupWorker.kt")
        assertTrue(worker.contains("ExistingWorkPolicy.REPLACE"))
        assertTrue(worker.contains("changeBackup = true"))
        val settings = sourceFile("data/AutoBackupSettings.kt")
        assertTrue(settings.contains("KEY_BACKUP_ON_KEY_CHANGE"))
        assertTrue(settings.contains("backupOnKeyChange: Boolean = true"))
    }

    // ---------------------------- item 7: bulk move all keys ---

    @Test
    fun `bulk move - outcome knows when the run finished cleanly`() {
        assertTrue(OutlineRepository.MoveAllOutcome(23, 23, null, null).allMoved)
        assertTrue(OutlineRepository.MoveAllOutcome(0, 0, null, null).allMoved)
        assertFalse(
            OutlineRepository.MoveAllOutcome(
                12, 23, "AungAung", OutlineRepository.MoveFailure.NameExists,
            ).allMoved,
        )
    }

    @Test
    fun `wiring - server menu offers Move all keys with confirm and progress`() {
        val activity = sourceFile("MainActivity.kt")
        assertTrue(activity.contains("move_all_keys"))
        assertTrue(activity.contains("MoveAllPickDialog"))
        assertTrue(activity.contains("MoveAllConfirmDialog"))
        assertTrue(activity.contains("MoveAllProgressDialog"))
        assertTrue(activity.contains("move_all_moved"))
        assertTrue(activity.contains("move_all_sales_stay"))
        val vm = sourceFile("MainViewModel.kt")
        assertTrue(vm.contains("startMoveAllKeys"))
        assertTrue(vm.contains("MoveAllState"))
        val repo = sourceFile("repository/OutlineRepository.kt")
        assertTrue(repo.contains("fun moveAllKeys"))
        assertTrue(repo.contains("MoveAllOutcome"))
        assertTrue(repo.contains("moveOneKeyNoRefresh"))
    }

    // ------------------------ item 8: daily sales report ---

    @Test
    fun `daily report - sample message matches the approved format`() {
        val day = at(2026, Calendar.DECEMBER, 11, 0, 0)
        val sales = listOf(
            sale("s1", day, 4000), sale("s1", day, 4000),
            sale("s2", day, 7000), sale("s2", day, 7000),
            sale("s3", day, 10000),
        )
        val names = mapOf("s1" to "SG-FREE", "s2" to "JP-FREE", "s3" to "TH-FREE")
        assertEquals(
            "Dec 11 sales\n" +
                "5 keys • 32,000 Ks\n" +
                "SG: 2 keys • JP: 2 keys • TH: 1 key\n" +
                "Credit unpaid: 1 key • 10,000 Ks",
            dailySalesReportText(day, sales, names, 1, 10000L),
        )
    }

    @Test
    fun `daily report - zero-sale day sends nothing, no credit means no credit line`() {
        val day = at(2026, Calendar.DECEMBER, 11, 0, 0)
        assertNull(dailySalesReportText(day, emptyList(), emptyMap(), 0, 0L))
        assertNull(dailySalesReportText(day, emptyList(), emptyMap(), 2, 15000L))
        val one = listOf(sale("s1", day, 4000))
        assertEquals(
            "Dec 11 sales\n1 key • 4,000 Ks\nSG: 1 key",
            dailySalesReportText(day, one, mapOf("s1" to "SG-FREE"), 0, 0L),
        )
    }

    @Test
    fun `daily report - millis until next midnight is strictly in the future`() {
        assertEquals(14L * 60 * 60 * 1000, millisUntilNextMidnight(at(2026, Calendar.DECEMBER, 11, 10, 0)))
        assertEquals(24L * 60 * 60 * 1000, millisUntilNextMidnight(at(2026, Calendar.DECEMBER, 11, 0, 0)))
        assertEquals(60L * 1000, millisUntilNextMidnight(at(2026, Calendar.DECEMBER, 11, 23, 59)))
    }

    @Test
    fun `wiring - midnight report worker, text sender and toggle`() {
        val worker = sourceFile("worker/DailySalesReportWorker.kt")
        assertTrue(worker.contains("PeriodicWorkRequestBuilder"))
        assertTrue(worker.contains("dailySalesReportText"))
        assertTrue(worker.contains("sendMessage"))
        val sender = sourceFile("data/TelegramSender.kt")
        assertTrue(sender.contains("fun sendMessage"))
        assertTrue(sender.contains("sendMessage"))
        val settings = sourceFile("data/AutoBackupSettings.kt")
        assertTrue(settings.contains("KEY_DAILY_SALES_REPORT"))
        assertTrue(settings.contains("dailySalesReport: Boolean = false"))
        val activity = sourceFile("MainActivity.kt")
        assertTrue(activity.contains("scheduleDailySalesReport"))
        assertTrue(activity.contains("cancelDailySalesReport"))
    }

    // ------------------------------ item 9: Never used flag ---

    @Test
    fun `never used - 7-plus days with 0 usage, and nothing else`() {
        val now = at(2026, Calendar.DECEMBER, 11, 10, 0)
        assertTrue(isNeverUsed(daysAgo(8, now), 0L, now))
        assertTrue(isNeverUsed(daysAgo(7, now), 0L, now))
        assertFalse(isNeverUsed(daysAgo(6, now), 0L, now))
        assertFalse(isNeverUsed(daysAgo(30, now), 100L, now))
        assertFalse(isNeverUsed(daysAgo(30, now), null, now))
        assertFalse(isNeverUsed(null, 0L, now))
    }

    @Test
    fun `never used - age text and header count`() {
        val now = at(2026, Calendar.DECEMBER, 11, 10, 0)
        assertEquals("8 days, no use", neverUsedAgeText(daysAgo(8, now), 0L, now))
        assertNull(neverUsedAgeText(daysAgo(6, now), 0L, now))
        val rows = listOf(
            keyRow(0L, daysAgo(8, now)),
            keyRow(0L, daysAgo(9, now)),
            keyRow(0L, daysAgo(3, now)),
            keyRow(500L, daysAgo(30, now)),
            keyRow(null, daysAgo(30, now)),
        )
        assertEquals(2, neverUsedCount(rows, now))
    }

    @Test
    fun `never used - pill slot is last and off by default`() {
        val withPill = keyCardPills(false, false, false, null, false, isNeverUsed = true)
        assertTrue(withPill.contains(KeyCardPill.NEVER_USED))
        assertEquals(KeyCardPill.NEVER_USED, withPill.last())
        val withoutPill = keyCardPills(false, false, false, null, false)
        assertFalse(withoutPill.contains(KeyCardPill.NEVER_USED))
    }

    @Test
    fun `wiring - card shows the grey pill and the header shows the count`() {
        val activity = sourceFile("MainActivity.kt")
        assertTrue(activity.contains("never_used"))
        assertTrue(activity.contains("neverUsedAgeText"))
        assertTrue(activity.contains("neverUsedCount"))
        assertTrue(activity.contains("R.plurals.never_used_count"))
        assertTrue(activity.contains("KeyCardPill.NEVER_USED"))
    }

    // --------------------- item 10: renew from notification ---

    @Test
    fun `wiring - expiring notifications carry Renew 1M and Open app`() {
        val alerts = sourceFile("data/AlertNotifications.kt")
        assertTrue(alerts.contains("notif_renew_action"))
        assertTrue(alerts.contains("notif_open_app"))
        assertTrue(alerts.contains("addAction"))
        assertTrue(alerts.contains("postRenewalConfirmation"))
        val receiver = sourceFile("worker/RenewKeyReceiver.kt")
        assertTrue(receiver.contains("ACTION_RENEW_KEY"))
        assertTrue(receiver.contains("ExistingWorkPolicy.KEEP"))
        val worker = sourceFile("worker/RenewKeyWorker.kt")
        assertTrue(worker.contains("setDataLimit"))
        assertTrue(worker.contains("recordRenewal"))
        assertTrue(worker.contains("renewalExpiryEpochMs"))
        assertTrue(worker.contains("requestKeyChangeBackup"))
        assertTrue(manifestText().contains("RenewKeyReceiver"))
    }

    // --------------------------------------- strings stay in sync ---

    @Test
    fun `strings - EN and MY sets match, including the v1-0-18 keys`() {
        val en = stringNames(stringsFile(""))
        val my = stringNames(stringsFile("-my"))
        assertEquals(en, my)
        for (key in listOf(
            "backup_on_key_change", "daily_sales_report",
            "backup_password", "update_migration_warning", "alerts_notif_off",
            "move_all_keys", "move_all_same", "move_all_sales_stay",
            "move_all_pick_destination", "move_all_stopped_at", "move_all_moved",
            "move_all_count", "move_all_done", "move_all_done_one", "move_all_done_many",
            "never_used", "never_used_count",
            "notif_renew_action", "notif_open_app",
            "notif_renewed_title", "notif_renewed_body",
            "notif_renew_failed_title", "notif_renew_failed_body",
        )) {
            assertTrue("missing string: $key", en.contains(key))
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
