package com.khp.outline.manager.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Database
import kotlinx.coroutines.flow.Flow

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
    val updatedAt: Long,
)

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

@Database(entities = [ServerEntity::class, KeyEntity::class], version = 1, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun serverDao(): ServerDao
    abstract fun keyDao(): KeyDao
}
