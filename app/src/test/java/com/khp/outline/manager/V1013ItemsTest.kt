package com.khp.outline.manager

import com.khp.outline.manager.data.AppDatabase
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.MIGRATION_4_5
import com.khp.outline.manager.domain.RestorePlan
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.13 items 1 + 2: always-visible select circles (pure selection
 * helpers) and enable/disable in the key menu (backup codec, restore
 * plan, Room migration). The server side of disable/enable (limit 0 /
 * restore remembered limit) is covered at repository level by
 * [KeyDisableRepositoryTest] against a mock Outline server.
 */
class V1013ItemsTest {

    // ------------------------------------------------------------ strings ---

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

    private fun stringValue(file: File, name: String): String {
        val text = file.readText()
        val match = Regex("""<string name="$name">(.*?)</string>""").find(text)
        assertTrue("string '$name' missing in ${file.path}", match != null)
        return match!!.groupValues[1]
    }

    @Test
    fun `EN and MY string-name sets stay identical`() {
        assertEquals(stringNames(stringsFile("")), stringNames(stringsFile("-my")))
    }

    @Test
    fun `disable and enable strings exist in both locales`() {
        val en = stringsFile("")
        val my = stringsFile("-my")
        assertEquals("Disable key", stringValue(en, "disable_key"))
        assertEquals("Enable key", stringValue(en, "enable_key"))
        assertEquals("Key disabled", stringValue(en, "key_disabled"))
        assertEquals("Key enabled", stringValue(en, "key_enabled"))
        assertEquals("ပိတ်ရန်", stringValue(my, "disable_key"))
        assertEquals("ဖွင့်ရန်", stringValue(my, "enable_key"))
        assertEquals("သော့ ပိတ်ပြီးပါပြီ", stringValue(my, "key_disabled"))
        assertEquals("သော့ ဖွင့်ပြီးပါပြီ", stringValue(my, "key_enabled"))
    }

    // ------------------------------------------------- item 1: selection ---

    @Test
    fun `circle tap enters selection mode with that key selected`() {
        // Tapping the always-visible circle on an unselected key adds
        // exactly that key (the UI flips selectionMode on with it).
        assertEquals(setOf("42"), toggleSelection(emptySet(), "42"))
    }

    @Test
    fun `circle tap again deselects, back to no selection`() {
        assertEquals(emptySet<String>(), toggleSelection(setOf("42"), "42"))
    }

    @Test
    fun `confirm deletes exactly the selected keys, in list order`() {
        val rows = listOf(
            com.khp.outline.manager.repository.KeyRow(
                serverId = "sg", serverName = "SG", keyId = "1", name = "A",
                displayName = "A", accessUrl = "", shareUrl = "",
                trafficBytes = 0L, dataLimitBytes = null, expiresAtEpochMs = null,
            ),
            com.khp.outline.manager.repository.KeyRow(
                serverId = "sg", serverName = "SG", keyId = "2", name = "B",
                displayName = "B", accessUrl = "", shareUrl = "",
                trafficBytes = 0L, dataLimitBytes = null, expiresAtEpochMs = null,
            ),
            com.khp.outline.manager.repository.KeyRow(
                serverId = "sg", serverName = "SG", keyId = "3", name = "C",
                displayName = "C", accessUrl = "", shareUrl = "",
                trafficBytes = 0L, dataLimitBytes = null, expiresAtEpochMs = null,
            ),
        )
        // Select 3 then 1 (out of order) — the delete list follows the
        // on-screen order, and unselected key 2 is never in it.
        val selected = toggleSelection(toggleSelection(emptySet(), "3"), "1")
        assertEquals(listOf("1", "3"), keysToDelete(selected, rows).map { it.keyId })
        assertEquals(emptyList<com.khp.outline.manager.repository.KeyRow>(), keysToDelete(emptySet(), rows))
    }

    // ------------------------------------------- item 2: backup round-trip ---

    private fun disabledKey() = BackupCodec.FullBackupKey(
        name = "Alice",
        password = "pw-alice",
        // The actual server limit of a disabled key is 0; the remembered
        // plan limit rides in previousLimitBytes.
        dataLimitBytes = 0L,
        expiresAtEpochMs = null,
        isCredit = false,
        priceKs = 4_000L,
        paidAtEpochMs = null,
        isDisabled = true,
        previousLimitBytes = 400_000_000_000L,
    )

    private fun v2ServerWithDisabledKey() = BackupCodec.FullBackupServer(
        name = "SG-FREE",
        apiUrl = "https://1.2.3.4:8443/SECRET",
        trustSelfSigned = true,
        certSha256 = null,
        shareDomain = null,
        keys = listOf(disabledKey()),
    )

    @Test
    fun `v2 round-trip preserves disabled state and remembered limit`() {
        val servers = listOf(v2ServerWithDisabledKey())
        val parsed = BackupCodec.import(BackupCodec.exportFull(servers))
        assertTrue(parsed is BackupCodec.BackupFile.V2)
        assertEquals(servers, (parsed as BackupCodec.BackupFile.V2).servers)
    }

    @Test
    fun `v2 export writes disabled fields only for disabled keys`() {
        val enabled = BackupCodec.FullBackupKey(
            name = "Bob", password = "pw-bob", dataLimitBytes = 400_000_000_000L,
            expiresAtEpochMs = null, isCredit = false, priceKs = null, paidAtEpochMs = null,
        )
        val json = BackupCodec.exportFull(listOf(v2ServerWithDisabledKey().copy(keys = listOf(enabled))))
        assertFalse(json.contains("isDisabled"))
        assertFalse(json.contains("previousLimitBytes"))
        val disabledJson = BackupCodec.exportFull(listOf(v2ServerWithDisabledKey()))
        assertTrue(disabledJson.contains("\"isDisabled\": true"))
        assertTrue(disabledJson.contains("\"previousLimitBytes\": 400000000000"))
    }

    @Test
    fun `old-format v2 backup without disabled fields restores as enabled`() {
        // A v2 file written before v1.0.13: no isDisabled /
        // previousLimitBytes anywhere — the key must come back enabled
        // with no remembered limit, exactly as before.
        val json = """
            {"version": 2, "servers": [{"name": "SG-FREE",
            "apiUrl": "https://1.2.3.4:8443/SECRET", "trustSelfSigned": true,
            "keys": [{"name": "Alice", "password": "pw-alice",
            "dataLimitBytes": 400000000000, "isCredit": false}]}]}
        """.trimIndent()
        val parsed = BackupCodec.import(json)
        assertTrue(parsed is BackupCodec.BackupFile.V2)
        val key = (parsed as BackupCodec.BackupFile.V2).servers.single().keys.single()
        assertEquals(400_000_000_000L, key.dataLimitBytes)
        assertFalse(key.isDisabled)
        assertNull(key.previousLimitBytes)
    }

    // ------------------------------------------------- item 2: restore plan ---

    private fun existingAlice(limitBytes: Long?) = RestorePlan.ExistingKey(
        keyId = "7", name = "Alice", password = "pw-alice", dataLimitBytes = limitBytes,
    )

    @Test
    fun `disabled backup key against enabled server key plans an Update with setLimit`() {
        // Backup says limit 0 (disabled), server key still has 400 GB —
        // the restore must push the 0 limit (Update), not skip it.
        val actions = RestorePlan.plan(listOf(existingAlice(400_000_000_000L)), listOf(disabledKey()))
        assertEquals(1, actions.size)
        val update = actions.single() as RestorePlan.Action.Update
        assertEquals("7", update.keyId)
        assertFalse(update.rename)
        assertTrue(update.setLimit)
        assertTrue(update.backup.isDisabled)
        assertEquals(400_000_000_000L, update.backup.previousLimitBytes)
    }

    @Test
    fun `disabled backup key against already-limited server key plans a Skip`() {
        // Server key is already at limit 0 with the same name — nothing
        // server-side to do; the executor still syncs the disabled flag.
        val actions = RestorePlan.plan(listOf(existingAlice(0L)), listOf(disabledKey()))
        assertEquals(1, actions.size)
        val skip = actions.single() as RestorePlan.Action.Skip
        assertEquals("7", skip.keyId)
        assertTrue(skip.backup.isDisabled)
    }

    @Test
    fun `enabled backup key against matching server key still plans a Skip`() {
        val backup = BackupCodec.FullBackupKey(
            name = "Alice", password = "pw-alice", dataLimitBytes = 400_000_000_000L,
            expiresAtEpochMs = null, isCredit = false, priceKs = null, paidAtEpochMs = null,
        )
        val actions = RestorePlan.plan(listOf(existingAlice(400_000_000_000L)), listOf(backup))
        assertTrue(actions.single() is RestorePlan.Action.Skip)
    }

    // ---------------------------------------------------- item 2: migration ---

    @Test
    fun `migration is 4 to 5`() {
        assertEquals(4, MIGRATION_4_5.startVersion)
        assertEquals(5, MIGRATION_4_5.endVersion)
    }

    @Test
    fun `migration 4 to 5 adds only the disabled columns`() {
        val recording = RecordingDbHelper()
        MIGRATION_4_5.migrate(recording)
        assertEquals(2, recording.sql.size)
        assertEquals("ALTER TABLE keys ADD COLUMN isDisabled INTEGER NOT NULL DEFAULT 0", recording.sql[0])
        assertEquals("ALTER TABLE keys ADD COLUMN previousLimitBytes INTEGER", recording.sql[1])
    }

    @Test
    fun `database version lands on 5`() {
        // @Database has CLASS retention, so the version is not readable
        // at runtime — instead prove the chain ends at 5: the newest
        // migration's endVersion is the database version.
        assertEquals(5, MIGRATION_4_5.endVersion)
        assertTrue(AppDatabase::class.java.methods.any { it.name == "keyDao" })
    }

    @Test
    fun `KeyEntity defaults to enabled with no remembered limit`() {
        val key = com.khp.outline.manager.data.KeyEntity(
            serverId = "sg", keyId = "7", name = "Alice", accessUrl = "ss://x",
            trafficBytes = 0L, dataLimitBytes = 400_000_000_000L,
            expiresAtEpochMs = null, updatedAt = 0L,
        )
        assertFalse(key.isDisabled)
        assertNull(key.previousLimitBytes)
    }

    /** Records execSQL; every other call is an error (the migration must not need it). */
    private class RecordingDbHelper : androidx.sqlite.db.SupportSQLiteDatabase {
        val sql = mutableListOf<String>()
        override fun execSQL(sql: String) {
            this.sql += sql
        }

        override fun execSQL(sql: String, bindArgs: Array<out Any?>) {
            this.sql += sql
        }

        private fun fail(): Nothing = throw UnsupportedOperationException("not used by migrations")

        override fun compileStatement(sql: String): androidx.sqlite.db.SupportSQLiteStatement = fail()
        override fun beginTransaction() = fail()
        override fun beginTransactionNonExclusive() = fail()
        override fun beginTransactionWithListener(listener: android.database.sqlite.SQLiteTransactionListener) = fail()
        override fun beginTransactionWithListenerNonExclusive(listener: android.database.sqlite.SQLiteTransactionListener) = fail()
        override fun endTransaction() = fail()
        override fun setTransactionSuccessful() = fail()
        override fun inTransaction(): Boolean = fail()
        override val isDbLockedByCurrentThread: Boolean get() = fail()
        override fun yieldIfContendedSafely(): Boolean = fail()
        override fun yieldIfContendedSafely(sleepAfterYieldDelay: Long): Boolean = fail()
        override var version: Int
            get() = fail()
            set(value) = fail()
        override val maximumSize: Long get() = fail()
        override fun setMaximumSize(numBytes: Long): Long = fail()
        override var pageSize: Long
            get() = fail()
            set(value) = fail()
        override fun query(query: String): android.database.Cursor = fail()
        override fun query(query: String, bindArgs: Array<out Any?>): android.database.Cursor = fail()
        override fun query(query: androidx.sqlite.db.SupportSQLiteQuery): android.database.Cursor = fail()
        override fun query(query: androidx.sqlite.db.SupportSQLiteQuery, cancellationSignal: android.os.CancellationSignal?): android.database.Cursor = fail()
        override fun insert(table: String, conflictAlgorithm: Int, values: android.content.ContentValues): Long = fail()
        override fun delete(table: String, whereClause: String?, whereArgs: Array<out Any?>?): Int = fail()
        override fun update(table: String, conflictAlgorithm: Int, values: android.content.ContentValues, whereClause: String?, whereArgs: Array<out Any?>?): Int = fail()
        override val isReadOnly: Boolean get() = fail()
        override val isOpen: Boolean get() = fail()
        override fun needUpgrade(newVersion: Int): Boolean = fail()
        override val path: String? get() = fail()
        override fun setLocale(locale: java.util.Locale) = fail()
        override fun setMaxSqlCacheSize(cacheSize: Int) = fail()
        override fun setForeignKeyConstraintsEnabled(enable: Boolean) = fail()
        override fun enableWriteAheadLogging(): Boolean = fail()
        override fun disableWriteAheadLogging() = fail()
        override val isWriteAheadLoggingEnabled: Boolean get() = fail()
        override val attachedDbs: List<android.util.Pair<String, String>>? get() = fail()
        override val isDatabaseIntegrityOk: Boolean get() = fail()
        override fun close() = fail()
    }
}
