package com.khp.outline.manager.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Database
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** v1.0.3: credit / price / paid columns on keys. Additive only. */
val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE keys ADD COLUMN isCredit INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE keys ADD COLUMN priceKs INTEGER")
        db.execSQL("ALTER TABLE keys ADD COLUMN paidAtEpochMs INTEGER")
    }
}

/**
 * v1.0.7: version 2 -> 3. Additive only.
 *
 * - keys: createdAtEpochMs (creation time, set on create, never changed by
 *   edits), dontCount (never a sale), isTelegram / isViber (TG/VB badges).
 * - servers: pinned (pinned servers stay at the top of the drawer).
 * - new table `sales`: one row per recorded sale (creation, renewal, or a
 *   credit key marked Paid — the row lands on the PAYMENT day). Sales are
 *   accounting history: deleting a key does NOT delete its sale rows.
 *   (v1.0.14: that changed — deleting a key now undoes its sale rows so
 *   every total drops at once; see [OutlineRepository.deleteKey]. A MOVE
 *   still never touches the sale rows.)
 *
 * The CREATE TABLE text must match Room's expected schema for [SaleRecord]
 * exactly (column types, NOT NULL, defaults) or Room refuses to open the
 * migrated database — see MigrationTest. It is byte-identical to the
 * CREATE TABLE Room itself generates for the entity (verified against the
 * generated AppDatabase_Impl). The ALTER TABLE columns keep
 * `DEFAULT 0` — SQLite requires a default when adding a NOT NULL column
 * to a populated table, and MIGRATION_1_2 proved Room accepts that
 * (isCredit has shipped that way since v1.0.3).
 */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE keys ADD COLUMN createdAtEpochMs INTEGER")
        db.execSQL("ALTER TABLE keys ADD COLUMN dontCount INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE keys ADD COLUMN isTelegram INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE keys ADD COLUMN isViber INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE servers ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `sales` (" +
                "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`serverId` TEXT NOT NULL, " +
                "`serverName` TEXT NOT NULL, " +
                "`keyId` TEXT NOT NULL, " +
                "`keyName` TEXT NOT NULL, " +
                "`createdAtEpochMs` INTEGER NOT NULL, " +
                "`termMonths` INTEGER, " +
                "`termDays` INTEGER, " +
                "`priceKs` INTEGER, " +
                "`isCredit` INTEGER NOT NULL, " +
                "`paidAtEpochMs` INTEGER, " +
                "`dontCount` INTEGER NOT NULL)",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_sales_serverId_createdAtEpochMs` " +
                "ON `sales` (`serverId`, `createdAtEpochMs`)",
        )
    }
}

/**
 * v1.0.8: version 3 -> 4. Additive only.
 *
 * - keys: movedFromServer (the full display name of the source server,
 *   e.g. "SG-FREE", for the 'Moved from SG' badge — the server knows
 *   nothing about it, so it is app-side only like createdAtEpochMs).
 *   Nullable TEXT, so no default is needed when adding the column.
 */
val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE keys ADD COLUMN movedFromServer TEXT")
    }
}

/**
 * v1.0.13: version 4 -> 5. Additive only.
 *
 * - keys: isDisabled (the key is switched off — implemented server-side
 *   as a 0-byte data limit, since the Outline API has no enable/disable
 *   endpoint) + previousLimitBytes (the limit to restore on enable;
 *   null = the key had NO limit, so enable removes the limit).
 *   A key with limit 0 on the server and isDisabled=0 is NOT disabled —
 *   only this flag decides; the flag is what the card/menu read.
 */
val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE keys ADD COLUMN isDisabled INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE keys ADD COLUMN previousLimitBytes INTEGER")
    }
}

/**
 * v1.0.16 (Phase 3, item 2): version 5 -> 6. Additive only.
 *
 * - new table `usage_samples`: one row per key per refresh
 *   (serverId, keyId, timestampMs, trafficBytes) — the raw history
 *   the GB-out prediction computes its daily rate from. DERIVED data:
 *   it is deliberately NOT in the backup format (it rebuilds from
 *   refreshes) and samples older than 14 days are pruned on write.
 *
 * The CREATE TABLE text must match Room's expected schema for
 * [UsageSampleEntity] exactly (see MigrationTest — same tripwire as
 * the `sales` table in MIGRATION_2_3).
 */
val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `usage_samples` (" +
                "`serverId` TEXT NOT NULL, " +
                "`keyId` TEXT NOT NULL, " +
                "`timestampMs` INTEGER NOT NULL, " +
                "`trafficBytes` INTEGER NOT NULL, " +
                "PRIMARY KEY(`serverId`, `keyId`, `timestampMs`))",
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_usage_samples_serverId_keyId_timestampMs` " +
                "ON `usage_samples` (`serverId`, `keyId`, `timestampMs`)",
        )
    }
}

/**
 * A server the user manages. The Management API URL itself is the admin
 * credential, so it is NOT stored here — it lives in EncryptedSharedPreferences
 * (see SecureStore), keyed by this row's [id]. Only non-secret metadata is here.
 */
@Entity(tableName = "servers")
data class ServerEntity(
    @PrimaryKey val id: String, // locally generated UUID
    val displayName: String,
    val trustSelfSigned: Boolean,
    val certSha256: String?,
    val shareDomain: String?,
    val serverName: String, // last-known name from GET /server (may be empty)
    val createdAt: Long,
    /** v1.0.7: pinned servers stay at the top of the drawer. */
    val pinned: Boolean = false,
)

/** One cached key row for one server. The accessUrl is stored verbatim. */
@Entity(tableName = "keys", primaryKeys = ["serverId", "keyId"])
data class KeyEntity(
    val serverId: String,
    val keyId: String,
    val name: String,
    val accessUrl: String,
    val trafficBytes: Long?,
    val dataLimitBytes: Long?,
    /** App-side expiry (the Outline API has no expiry concept). Null = none. */
    val expiresAtEpochMs: Long?,
    /** v1.0.3: credit sale — true until the customer pays. */
    val isCredit: Boolean = false,
    /** v1.0.3: agreed price in Ks (null = no price recorded). */
    val priceKs: Long? = null,
    /** v1.0.3: when a credit key was paid (null = unpaid). */
    val paidAtEpochMs: Long? = null,
    val updatedAt: Long,
    /**
     * v1.0.7: creation time, set on create, NEVER changed by edits or
     * refresh. Null for keys made before v1.0.7 / outside the app — those
     * cannot join a day's sales count.
     */
    val createdAtEpochMs: Long? = null,
    /** v1.0.7: ticked "Don't count this key as a sale" — never a sale. */
    val dontCount: Boolean = false,
    /** v1.0.7: TG checkbox — small TG badge beside the name on the key card. */
    val isTelegram: Boolean = false,
    /** v1.0.7: VIBER checkbox — small VB badge beside the name on the key card. */
    val isViber: Boolean = false,
    /**
     * v1.0.8: full display name of the server this key was moved FROM
     * (e.g. "SG-FREE") — shown as the 'Moved from SG' badge. Null for
     * keys that were never moved. App-side only; refresh preserves it.
     */
    val movedFromServer: String? = null,
    /**
     * v1.0.13: the key is switched off (server data limit set to 0 —
     * the Outline API has no enable/disable endpoint). False for every
     * key made before v1.0.13 (migration default 0). Refresh preserves
     * it; only the menu toggle flips it.
     */
    val isDisabled: Boolean = false,
    /**
     * v1.0.13: the data limit (bytes) the key had BEFORE it was
     * disabled — restored on enable. Null = the key had NO limit, so
     * enable removes the limit instead of setting one. Meaningless
     * (null) while the key is enabled.
     */
    val previousLimitBytes: Long? = null,
)

/**
 * v1.0.7: one recorded sale. A row is written when a key is created (unless
 * dontCount), when a renewal happens, and when a credit key is marked Paid
 * (the row lands on the PAYMENT day, with [paidAtEpochMs] set).
 * [createdAtEpochMs] is the SALE time (creation / renewal / payment time),
 * not the key's creation time.
 */
@Entity(
    tableName = "sales",
    indices = [Index(value = ["serverId", "createdAtEpochMs"])],
)
data class SaleRecord(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val serverId: String,
    val serverName: String,
    val keyId: String,
    val keyName: String,
    /** Sale time (creation / renewal / payment). Device-local days use this. */
    val createdAtEpochMs: Long,
    /** Sold term in months (preset match), null when the sale is day-based. */
    val termMonths: Int?,
    /** Sold term in days (custom keys: expiry minus creation date). */
    val termDays: Int?,
    val priceKs: Long?,
    /** True when this sale is a credit key that was paid. */
    val isCredit: Boolean = false,
    /** When a credit key was paid (null for ordinary sales). */
    val paidAtEpochMs: Long? = null,
    val dontCount: Boolean = false,
)

/**
 * v1.0.16 (Phase 3, item 2): one usage sample — a key's traffic at
 * one refresh. The GB-out prediction computes its daily rate from
 * these. DERIVED data: never in backups, pruned past 14 days.
 * One row per key per refresh; a repeated refresh in the same
 * millisecond replaces the row (REPLACE insert).
 */
@Entity(
    tableName = "usage_samples",
    primaryKeys = ["serverId", "keyId", "timestampMs"],
    indices = [Index(value = ["serverId", "keyId", "timestampMs"])],
)
data class UsageSampleEntity(
    val serverId: String,
    val keyId: String,
    val timestampMs: Long,
    val trafficBytes: Long,
)

@Dao
interface UsageSampleDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(samples: List<UsageSampleEntity>)

    /** All recent samples (one query for the whole prediction pass). */
    @Query("SELECT * FROM usage_samples WHERE timestampMs >= :sinceMs ORDER BY timestampMs ASC")
    suspend fun getSince(sinceMs: Long): List<UsageSampleEntity>

    /** Prune samples older than the 14-day window (runs on every refresh). */
    @Query("DELETE FROM usage_samples WHERE timestampMs < :cutoffMs")
    suspend fun deleteOlderThan(cutoffMs: Long)

    @Query("DELETE FROM usage_samples WHERE serverId = :serverId AND keyId = :keyId")
    suspend fun deleteForKey(serverId: String, keyId: String)

    @Query("DELETE FROM usage_samples WHERE serverId = :serverId")
    suspend fun deleteForServer(serverId: String)
}

@Dao
interface ServerDao {
    @Query("SELECT * FROM servers ORDER BY lower(displayName), id")
    fun observeAll(): Flow<List<ServerEntity>>

    @Query("SELECT * FROM servers WHERE id = :id")
    suspend fun getById(id: String): ServerEntity?

    @Query("SELECT * FROM servers ORDER BY lower(displayName), id")
    suspend fun getAll(): List<ServerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(server: ServerEntity)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
interface KeyDao {
    @Query("SELECT * FROM keys WHERE serverId = :serverId ORDER BY keyId")
    fun observeForServer(serverId: String): Flow<List<KeyEntity>>

    @Query("SELECT * FROM keys WHERE serverId = :serverId")
    suspend fun getForServer(serverId: String): List<KeyEntity>

    @Query("SELECT * FROM keys")
    fun observeAll(): Flow<List<KeyEntity>>

    @Query("SELECT * FROM keys")
    suspend fun getAll(): List<KeyEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(keys: List<KeyEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(key: KeyEntity)

    @Query("DELETE FROM keys WHERE serverId = :serverId AND keyId NOT IN (:keepIds)")
    suspend fun deleteNotIn(serverId: String, keepIds: List<String>)

    @Query("DELETE FROM keys WHERE serverId = :serverId")
    suspend fun deleteForServer(serverId: String)

    @Query("DELETE FROM keys WHERE serverId = :serverId AND keyId = :keyId")
    suspend fun deleteKey(serverId: String, keyId: String)
}

@Dao
interface SaleDao {
    @Insert
    suspend fun insert(sale: SaleRecord): Long

    /**
     * v1.0.14: LIVE sales — every sale, all servers, creation order.
     * Room re-emits on every insert / delete / update to the `sales`
     * table, so the ViewModel's [allSales] StateFlow — and every total
     * derived from it — stays current with no manual reload call.
     */
    @Query("SELECT * FROM sales ORDER BY createdAtEpochMs ASC, id ASC")
    fun observeAll(): Flow<List<SaleRecord>>

    /**
     * v1.0.14: flip the dontCount flag on a key's sale rows (the
     * Don't-count toggle in Edit). The rows stay in the ledger — only
     * the flag flips — so untoggling restores the sale in the totals.
     */
    @Query("UPDATE sales SET dontCount = :dontCount WHERE serverId = :serverId AND keyId = :keyId")
    suspend fun updateDontCountForKey(serverId: String, keyId: String, dontCount: Boolean)

    /** One day's sales for one server, in creation order (oldest first). */
    @Query(
        "SELECT * FROM sales WHERE serverId = :serverId " +
            "AND createdAtEpochMs >= :dayStartMs AND createdAtEpochMs < :dayEndMs " +
            "ORDER BY createdAtEpochMs ASC, id ASC",
    )
    suspend fun getForDay(serverId: String, dayStartMs: Long, dayEndMs: Long): List<SaleRecord>

    /**
     * Every day (device-local midnight) that has at least one sale, newest
     * first. Computed in SQLite with the 'localtime' modifier so the day
     * boundary matches the device timezone.
     */
    @Query(
        "SELECT DISTINCT CAST(strftime('%s', datetime(createdAtEpochMs / 1000, 'unixepoch', " +
            "'localtime', 'start of day')) AS INTEGER) * 1000 AS dayStartMs " +
            "FROM sales ORDER BY dayStartMs DESC",
    )
    suspend fun getDays(): List<Long>

    /** Days with sales for one server, newest first. */
    @Query(
        "SELECT DISTINCT CAST(strftime('%s', datetime(createdAtEpochMs / 1000, 'unixepoch', " +
            "'localtime', 'start of day')) AS INTEGER) * 1000 AS dayStartMs " +
            "FROM sales WHERE serverId = :serverId ORDER BY dayStartMs DESC",
    )
    suspend fun getDaysForServer(serverId: String): List<Long>

    /** Delete every sale row for one key (used when a sale must be undone). */
    @Query("DELETE FROM sales WHERE serverId = :serverId AND keyId = :keyId")
    suspend fun deleteForKey(serverId: String, keyId: String)

    @Query("SELECT * FROM sales ORDER BY createdAtEpochMs ASC, id ASC")
    suspend fun getAll(): List<SaleRecord>
}

@Database(
    entities = [ServerEntity::class, KeyEntity::class, SaleRecord::class, UsageSampleEntity::class],
    version = 6,
    exportSchema = false,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao
    abstract fun keyDao(): KeyDao
    abstract fun saleDao(): SaleDao
    abstract fun usageSampleDao(): UsageSampleDao
}
