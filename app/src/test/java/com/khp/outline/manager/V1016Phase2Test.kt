package com.khp.outline.manager

import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.domain.BiometricState
import com.khp.outline.manager.domain.LockMethod
import com.khp.outline.manager.domain.buildSalesCsv
import com.khp.outline.manager.domain.csvEscape
import com.khp.outline.manager.domain.decideLockMethod
import com.khp.outline.manager.domain.fingerprintCanBeOffered
import com.khp.outline.manager.domain.parseBulkNames
import com.khp.outline.manager.domain.planBulkCreate
import com.khp.outline.manager.worker.DEFAULT_BACKUP_HOUR
import com.khp.outline.manager.worker.millisUntilNextBackupHour
import java.io.File
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.16 (Phase 2): sales CSV export, auto-backup hour picker,
 * fingerprint unlock, bulk create. Pure-function tests + source
 * wiring checks (V1015 style — the ViewModel / Activity need Android,
 * so the wiring is pinned by reading their source).
 */
class V1016Phase2Test {

    // ------------------------------------------------------------ CSV ---

    private fun epoch(day: Int, hour: Int = 10, minute: Int = 30): Long =
        Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    private fun sale(
        keyName: String,
        day: Int,
        serverName: String = "SG-FREE",
        termMonths: Int? = 1,
        termDays: Int? = null,
        priceKs: Long? = 4_000L,
        dontCount: Boolean = false,
        id: Long = 0,
    ) = SaleRecord(
        id = id,
        serverId = "s1",
        serverName = serverName,
        keyId = "k-$keyName",
        keyName = keyName,
        createdAtEpochMs = epoch(day),
        termMonths = termMonths,
        termDays = termDays,
        priceKs = priceKs,
        dontCount = dontCount,
    )

    @Test
    fun `CSV header is date server key term price_ks`() {
        assertEquals("date,server,key,term,price_ks\n", buildSalesCsv(emptyList()))
    }

    @Test
    fun `CSV one row has plain name term and grouped Ks`() {
        assertEquals(
            "date,server,key,term,price_ks\n" +
                "2026-12-09,SG-FREE,Alice,1 M,\"4,000\"\n",
            buildSalesCsv(listOf(sale("Alice", 9))),
        )
    }

    @Test
    fun `CSV strips the _Exp_ suffix from the key name`() {
        val csv = buildSalesCsv(listOf(sale("FOK-SG_Exp_9_3_2027", 9)))
        assertTrue(csv.contains(",FOK-SG,"))
        assertFalse(csv.contains("_Exp_"))
    }

    @Test
    fun `CSV day-based term and empty price`() {
        val csv = buildSalesCsv(
            listOf(sale("Bob", 9, termMonths = null, termDays = 95, priceKs = null)),
        )
        assertEquals(
            "date,server,key,term,price_ks\n2026-12-09,SG-FREE,Bob,95 D,\n",
            csv,
        )
    }

    @Test
    fun `CSV is newest first and skips dontCount sales`() {
        val csv = buildSalesCsv(
            listOf(
                sale("Old", 8, id = 1),
                sale("New", 9, id = 2),
                sale("Hidden", 9, dontCount = true, id = 3),
            ),
        )
        val lines = csv.trim().split("\n")
        assertEquals(3, lines.size) // header + 2 rows
        assertTrue(lines[1].contains(",New,"))
        assertTrue(lines[2].contains(",Old,"))
        assertFalse(csv.contains("Hidden"))
    }

    @Test
    fun `CSV quotes fields with commas or quotes`() {
        assertEquals("\"SG, FREE\"", csvEscape("SG, FREE"))
        assertEquals("\"say \"\"hi\"\"\"", csvEscape("say \"hi\""))
        assertEquals("plain", csvEscape("plain"))
        val csv = buildSalesCsv(listOf(sale("Alice", 9, serverName = "SG, FREE")))
        assertTrue(csv.contains("\"SG, FREE\""))
    }

    // ------------------------------------------- backup hour: delay ---

    private fun nowMs(day: Int, hour: Int, minute: Int): Long =
        Calendar.getInstance().apply {
            set(2026, Calendar.DECEMBER, day, hour, minute, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis

    @Test
    fun `delay to a later hour today is the gap`() {
        assertEquals(30L * 60 * 1000, millisUntilNextBackupHour(9, nowMs(9, 8, 30)))
    }

    @Test
    fun `delay to the current hour is tomorrow - never zero`() {
        assertEquals(24L * 60 * 60 * 1000, millisUntilNextBackupHour(9, nowMs(9, 9, 0)))
    }

    @Test
    fun `delay to a past hour today is tomorrow`() {
        assertEquals(23L * 60 * 60 * 1000, millisUntilNextBackupHour(9, nowMs(9, 10, 0)))
    }

    @Test
    fun `midnight hour from late evening is thirty minutes`() {
        assertEquals(30L * 60 * 1000, millisUntilNextBackupHour(0, nowMs(9, 23, 30)))
    }

    @Test
    fun `out-of-range hours are clamped to 0-23`() {
        // 25 clamps to 23: 22:00 -> 1h. -5 clamps to 0: 23:30 -> 30min.
        assertEquals(60L * 60 * 1000, millisUntilNextBackupHour(25, nowMs(9, 22, 0)))
        assertEquals(30L * 60 * 1000, millisUntilNextBackupHour(-5, nowMs(9, 23, 30)))
    }

    // ------------------------------------------- backup hour: settings ---

    @Test
    fun `default backup hour is 09-00`() {
        assertEquals(9, DEFAULT_BACKUP_HOUR)
        assertEquals(9, AutoBackupSettings.DEFAULT_BACKUP_HOUR)
        assertEquals(9, AutoBackupSettings().backupHour)
    }

    @Test
    fun `backup hour survives a copy and the legacy constructor keeps the default`() {
        val settings = AutoBackupSettings(enabled = true, backupHour = 21)
        assertEquals(21, settings.copy(enabled = false).backupHour)
        assertEquals(9, AutoBackupSettings(true, "TOKEN", "111", "").backupHour)
    }

    // ------------------------------------------- bulk: parsing ---

    @Test
    fun `parseBulkNames trims drops blanks and dedupes case-insensitively`() {
        assertEquals(
            listOf("Alice", "Bob", "Carol"),
            parseBulkNames("  Alice \n\nBob\nalice\n  Carol  \nBOB\n"),
        )
    }

    @Test
    fun `parseBulkNames of blank text is empty`() {
        assertEquals(emptyList<String>(), parseBulkNames("\n  \n"))
    }

    // ------------------------------------------- bulk: plan ---

    @Test
    fun `planBulkCreate skips names already on the server`() {
        val plan = planBulkCreate(
            listOf("Alice", "Bob", "Carol"),
            listOf("alice", "Dave"),
        )
        assertEquals(listOf("Bob", "Carol"), plan.toCreate)
        assertEquals(listOf("Alice"), plan.skipped)
    }

    @Test
    fun `planBulkCreate matches plain names against _Exp_ suffixed keys`() {
        val plan = planBulkCreate(
            listOf("FOK-SG"),
            listOf("FOK-SG_Exp_9_3_2027"),
        )
        assertEquals(emptyList<String>(), plan.toCreate)
        assertEquals(listOf("FOK-SG"), plan.skipped)
    }

    @Test
    fun `planBulkCreate skips a repeat inside the same list`() {
        val plan = planBulkCreate(listOf("Alice", "alice", "Bob"), emptyList())
        assertEquals(listOf("Alice", "Bob"), plan.toCreate)
        assertEquals(listOf("alice"), plan.skipped)
    }

    @Test
    fun `planBulkCreate with no duplicates creates everything`() {
        val plan = planBulkCreate(listOf("A", "B"), listOf("C"))
        assertEquals(listOf("A", "B"), plan.toCreate)
        assertEquals(emptyList<String>(), plan.skipped)
    }

    // ------------------------------------------- biometric: decision ---

    @Test
    fun `fingerprint first only when enabled pinned enrolled and API 28 plus`() {
        assertEquals(
            LockMethod.FINGERPRINT_FIRST,
            decideLockMethod(true, true, BiometricState.AVAILABLE, 28),
        )
        assertEquals(
            LockMethod.FINGERPRINT_FIRST,
            decideLockMethod(true, true, BiometricState.AVAILABLE, 34),
        )
    }

    @Test
    fun `fingerprint off no PIN no biometrics or old API is PIN only`() {
        assertEquals(
            LockMethod.PIN_ONLY,
            decideLockMethod(false, true, BiometricState.AVAILABLE, 34),
        )
        // Fingerprint never stands alone without a PIN to fall back to.
        assertEquals(
            LockMethod.PIN_ONLY,
            decideLockMethod(true, false, BiometricState.AVAILABLE, 34),
        )
        assertEquals(
            LockMethod.PIN_ONLY,
            decideLockMethod(true, true, BiometricState.NONE_ENROLLED, 34),
        )
        assertEquals(
            LockMethod.PIN_ONLY,
            decideLockMethod(true, true, BiometricState.NO_HARDWARE, 34),
        )
        assertEquals(
            LockMethod.PIN_ONLY,
            decideLockMethod(true, true, BiometricState.UNAVAILABLE, 34),
        )
        assertEquals(
            LockMethod.PIN_ONLY,
            decideLockMethod(true, true, BiometricState.AVAILABLE, 27),
        )
    }

    @Test
    fun `fingerprint switch is offered only when usable`() {
        assertTrue(fingerprintCanBeOffered(BiometricState.AVAILABLE, 28))
        assertFalse(fingerprintCanBeOffered(BiometricState.NONE_ENROLLED, 34))
        assertFalse(fingerprintCanBeOffered(BiometricState.AVAILABLE, 27))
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

    /** Source of one function, from its declaration to the next same-level fun. */
    private fun functionSource(source: String, startMarker: String): String {
        val start = source.indexOf(startMarker)
        assertTrue("'$startMarker' not found", start >= 0)
        val end = source.indexOf("\n    fun ", start + startMarker.length)
        return if (end > start) source.substring(start, end) else source.substring(start)
    }

    @Test
    fun `backup hour is persisted under its own key`() {
        val source = sourceFile("data/AutoBackupSettings.kt")
        assertTrue(source.contains("KEY_BACKUP_HOUR"))
        assertTrue(source.contains("getInt("))
        assertTrue(source.contains("putInt(AutoBackupSettings.KEY_BACKUP_HOUR"))
    }

    @Test
    fun `Daily Sales exports CSV through the FileProvider share sheet`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("buildSalesCsv(allSales)"))
        assertTrue(source.contains("FileProvider.getUriForFile"))
        assertTrue(source.contains("R.string.export_csv"))
        assertTrue(source.contains("cacheDir, \"sales\""))
        assertTrue(source.contains("text/csv"))
    }

    @Test
    fun `Settings offers the backup hour picker and reschedules on change`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("BackupHourPickerDialog"))
        // v1.0.18 (item 2): the picker now returns hour AND minute
        // (phone-style AM/PM), so the reschedule carries both.
        assertTrue(source.contains("rescheduleAutoBackup(context, hour, minute = minute)"))
        // v1.0.17: enabling schedules BOTH backup times (Time 2 only
        // when set), so the toggle calls the plural scheduler.
        assertTrue(source.contains("scheduleAutoBackups(context, settings)"))
        // v1.0.18 (item 2): the clock-dial TimePicker is gone — the
        // picker is hour/minute boxes + AM/PM pills.
        assertFalse(source.contains("rememberTimePickerState"))
    }

    @Test
    fun `lock screen offers framework BiometricPrompt first with PIN fallback`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("BiometricPrompt.Builder"))
        assertTrue(source.contains("decideLockMethod"))
        assertTrue(source.contains("R.string.use_fingerprint"))
        // The fingerprint path never writes the PIN hash: slice the
        // top-level LockScreen function (ends at the next top-level
        // private fun) and check it touches no PIN-hash write.
        val start = source.indexOf("private fun LockScreen")
        assertTrue(start >= 0)
        val end = source.indexOf("\nprivate fun biometricState", start)
        assertTrue(end > start)
        val lockSource = source.substring(start, end)
        assertFalse(lockSource.contains("putPinHash"))
        assertFalse(lockSource.contains("removePinHash"))
    }

    @Test
    fun `Add Key dialog has a Bulk mode that calls the bulk create path`() {
        val source = sourceFile("MainActivity.kt")
        assertTrue(source.contains("bulkMode"))
        assertTrue(source.contains("parseBulkNames(bulkNamesText)"))
        assertTrue(source.contains("createKeysBulk("))
        assertTrue(source.contains("R.string.bulk_create"))
    }

    @Test
    fun `bulk create refreshes exactly once at the end - never per key`() {
        val source = sourceFile("MainViewModel.kt")
        val fn = functionSource(source, "fun createKeysBulk(")
        assertTrue(fn.contains("repo.createKey("))
        // One refresh call in the whole function (after the loop).
        // (Literal count — a regex would need the parens escaped.)
        assertEquals(1, fn.split("repo.refreshServer(serverId)").size - 1)
        assertTrue(fn.contains("planBulkCreate(names, cachedNames)"))
        // The single-key create path is untouched by the bulk function.
        assertFalse(fn.contains("fun createKey("))
    }
}
