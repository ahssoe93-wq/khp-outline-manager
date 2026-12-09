package com.khp.outline.manager

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteTransactionListener
import android.os.CancellationSignal
import android.util.Pair
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteQuery
import androidx.sqlite.db.SupportSQLiteStatement
import com.khp.outline.manager.data.AppDatabase
import com.khp.outline.manager.data.MIGRATION_2_3
import com.khp.outline.manager.data.MIGRATION_3_4
import com.khp.outline.manager.data.MIGRATION_5_6
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.0.7 migration 2 -> 3. No room-testing dependency is available, so the
 * migration is verified two ways: (1) the exact SQL it issues, recorded by
 * a fake [SupportSQLiteDatabase], checked against the entity definitions;
 * (2) the [AppDatabase] annotation (version 3, SaleRecord registered).
 * The CREATE TABLE text must match Room's expected schema for
 * [SaleRecord] exactly or Room refuses to open the migrated database.
 */
class MigrationTest {

    /** Records execSQL; every other call is an error (the migration must not need it). */
    private class RecordingDb : SupportSQLiteDatabase {
        val sql = mutableListOf<String>()
        override fun execSQL(sql: String) {
            this.sql += sql
        }

        override fun execSQL(sql: String, bindArgs: Array<out Any?>) {
            this.sql += sql
        }

        private fun fail(): Nothing = throw UnsupportedOperationException("not used by migrations")

        override fun compileStatement(sql: String): SupportSQLiteStatement = fail()
        override fun beginTransaction() = fail()
        override fun beginTransactionNonExclusive() = fail()
        override fun beginTransactionWithListener(listener: SQLiteTransactionListener) = fail()
        override fun beginTransactionWithListenerNonExclusive(listener: SQLiteTransactionListener) = fail()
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
        override fun query(query: String): Cursor = fail()
        override fun query(query: String, bindArgs: Array<out Any?>): Cursor = fail()
        override fun query(query: SupportSQLiteQuery): Cursor = fail()
        override fun query(query: SupportSQLiteQuery, cancellationSignal: CancellationSignal?): Cursor = fail()
        override fun insert(table: String, conflictAlgorithm: Int, values: ContentValues): Long = fail()
        override fun delete(table: String, whereClause: String?, whereArgs: Array<out Any?>?): Int = fail()
        override fun update(table: String, conflictAlgorithm: Int, values: ContentValues, whereClause: String?, whereArgs: Array<out Any?>?): Int = fail()
        override val isReadOnly: Boolean get() = fail()
        override val isOpen: Boolean get() = fail()
        override fun needUpgrade(newVersion: Int): Boolean = fail()
        override val path: String? get() = fail()
        override fun setLocale(locale: Locale) = fail()
        override fun setMaxSqlCacheSize(cacheSize: Int) = fail()
        override fun setForeignKeyConstraintsEnabled(enable: Boolean) = fail()
        override fun enableWriteAheadLogging(): Boolean = fail()
        override fun disableWriteAheadLogging() = fail()
        override val isWriteAheadLoggingEnabled: Boolean get() = fail()
        override val attachedDbs: List<Pair<String, String>>? get() = fail()
        override val isDatabaseIntegrityOk: Boolean get() = fail()
        override fun close() = fail()
    }

    @Test
    fun migrationIs2To3() {
        assertEquals(2, MIGRATION_2_3.startVersion)
        assertEquals(3, MIGRATION_2_3.endVersion)
    }

    @Test
    fun databaseExposesSaleDao() {
        // @Database has CLASS retention, so the annotation is not readable
        // at runtime — instead prove the v3 schema is wired in: the
        // abstract saleDao() accessor exists on AppDatabase, and the
        // migration below lands on version 3.
        assertTrue(AppDatabase::class.java.methods.any { it.name == "saleDao" })
        assertEquals(3, MIGRATION_2_3.endVersion)
    }

    @Test
    fun migrationIssuesExpectedSql() {
        val recording = RecordingDb()
        MIGRATION_2_3.migrate(recording)
        assertEquals(7, recording.sql.size)
        assertEquals("ALTER TABLE keys ADD COLUMN createdAtEpochMs INTEGER", recording.sql[0])
        assertEquals("ALTER TABLE keys ADD COLUMN dontCount INTEGER NOT NULL DEFAULT 0", recording.sql[1])
        assertEquals("ALTER TABLE keys ADD COLUMN isTelegram INTEGER NOT NULL DEFAULT 0", recording.sql[2])
        assertEquals("ALTER TABLE keys ADD COLUMN isViber INTEGER NOT NULL DEFAULT 0", recording.sql[3])
        assertEquals("ALTER TABLE servers ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0", recording.sql[4])
        assertTrue(recording.sql[5].startsWith("CREATE TABLE IF NOT EXISTS `sales`"))
        assertTrue(recording.sql[6].startsWith("CREATE INDEX IF NOT EXISTS `index_sales_serverId_createdAtEpochMs`"))
    }

    @Test
    fun salesCreateTableMatchesSaleRecordEntity() {
        val recording = RecordingDb()
        MIGRATION_2_3.migrate(recording)
        val create = recording.sql[5]
        // Every SaleRecord field, with Room's exact type / nullability.
        assertTrue(create.contains("`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL"))
        assertTrue(create.contains("`serverId` TEXT NOT NULL"))
        assertTrue(create.contains("`serverName` TEXT NOT NULL"))
        assertTrue(create.contains("`keyId` TEXT NOT NULL"))
        assertTrue(create.contains("`keyName` TEXT NOT NULL"))
        assertTrue(create.contains("`createdAtEpochMs` INTEGER NOT NULL"))
        assertTrue(create.contains("`termMonths` INTEGER"))
        assertTrue(create.contains("`termDays` INTEGER"))
        assertTrue(create.contains("`priceKs` INTEGER"))
        assertTrue(create.contains("`isCredit` INTEGER NOT NULL"))
        assertTrue(create.contains("`paidAtEpochMs` INTEGER"))
        assertTrue(create.contains("`dontCount` INTEGER NOT NULL"))
        // Index matches the @Index on (serverId, createdAtEpochMs).
        assertTrue(recording.sql[6].contains("ON `sales` (`serverId`, `createdAtEpochMs`)"))
    }

    @Test
    fun salesCreateTableIsByteIdenticalToRoomsOwn() {
        // Tripwire: the migration's CREATE TABLE must be exactly what Room
        // itself generates for SaleRecord (see the generated
        // AppDatabase_Impl.createAllTables). If Room changes its output,
        // update the migration to match.
        val recording = RecordingDb()
        MIGRATION_2_3.migrate(recording)
        assertEquals(
            "CREATE TABLE IF NOT EXISTS `sales` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`serverId` TEXT NOT NULL, `serverName` TEXT NOT NULL, `keyId` TEXT NOT NULL, " +
                "`keyName` TEXT NOT NULL, `createdAtEpochMs` INTEGER NOT NULL, `termMonths` INTEGER, " +
                "`termDays` INTEGER, `priceKs` INTEGER, `isCredit` INTEGER NOT NULL, " +
                "`paidAtEpochMs` INTEGER, `dontCount` INTEGER NOT NULL)",
            recording.sql[5],
        )
    }

    // ---------- v1.0.8: migration 3 -> 4 (movedFromServer) ----------

    @Test
    fun migrationIs3To4() {
        assertEquals(3, MIGRATION_3_4.startVersion)
        assertEquals(4, MIGRATION_3_4.endVersion)
    }

    @Test
    fun migration3To4AddsMovedFromServerOnly() {
        val recording = RecordingDb()
        MIGRATION_3_4.migrate(recording)
        assertEquals(1, recording.sql.size)
        assertEquals("ALTER TABLE keys ADD COLUMN movedFromServer TEXT", recording.sql[0])
    }

    // ---------- v1.0.16 Phase 3: migration 5 -> 6 (usage_samples) ----------

    @Test
    fun migrationIs5To6() {
        assertEquals(5, MIGRATION_5_6.startVersion)
        assertEquals(6, MIGRATION_5_6.endVersion)
    }

    @Test
    fun databaseExposesUsageSampleDao() {
        assertTrue(AppDatabase::class.java.methods.any { it.name == "usageSampleDao" })
        assertEquals(6, MIGRATION_5_6.endVersion)
    }

    @Test
    fun migration5To6CreatesUsageSamplesOnly() {
        val recording = RecordingDb()
        MIGRATION_5_6.migrate(recording)
        assertEquals(2, recording.sql.size)
        assertTrue(recording.sql[0].startsWith("CREATE TABLE IF NOT EXISTS `usage_samples`"))
        assertTrue(recording.sql[1].startsWith("CREATE INDEX IF NOT EXISTS `index_usage_samples_serverId_keyId_timestampMs`"))
    }

    @Test
    fun usageSamplesCreateTableMatchesEntity() {
        val recording = RecordingDb()
        MIGRATION_5_6.migrate(recording)
        val create = recording.sql[0]
        // Every UsageSampleEntity field, with Room's exact type /
        // nullability, plus the composite primary key.
        assertTrue(create.contains("`serverId` TEXT NOT NULL"))
        assertTrue(create.contains("`keyId` TEXT NOT NULL"))
        assertTrue(create.contains("`timestampMs` INTEGER NOT NULL"))
        assertTrue(create.contains("`trafficBytes` INTEGER NOT NULL"))
        assertTrue(create.contains("PRIMARY KEY(`serverId`, `keyId`, `timestampMs`)"))
        assertTrue(recording.sql[1].contains("ON `usage_samples` (`serverId`, `keyId`, `timestampMs`)"))
    }

    @Test
    fun usageSamplesCreateTableIsByteIdenticalToRoomsOwn() {
        // Tripwire: the migration's CREATE TABLE must be exactly what
        // Room itself generates for UsageSampleEntity (see the
        // generated AppDatabase_Impl.createAllTables).
        val recording = RecordingDb()
        MIGRATION_5_6.migrate(recording)
        assertEquals(
            "CREATE TABLE IF NOT EXISTS `usage_samples` (`serverId` TEXT NOT NULL, " +
                "`keyId` TEXT NOT NULL, `timestampMs` INTEGER NOT NULL, " +
                "`trafficBytes` INTEGER NOT NULL, " +
                "PRIMARY KEY(`serverId`, `keyId`, `timestampMs`))",
            recording.sql[0],
        )
    }
}