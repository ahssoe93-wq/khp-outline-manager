package com.khp.outline.manager.repository

import com.khp.outline.manager.api.ApiError
import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.api.TrustMode
import com.khp.outline.manager.data.AppDatabase
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.SecureStore
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.domain.AutoName
import com.khp.outline.manager.domain.SsLink
import com.khp.outline.manager.domain.UsageFormat
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject
import java.io.IOException
import java.util.UUID

/** A key row for the UI: cached key + server display info + share-ready link. */
data class KeyRow(
    val serverId: String,
    val serverName: String,
    val keyId: String,
    val name: String,
    val displayName: String,
    val accessUrl: String, // server-issued, verbatim
    val shareUrl: String, // with the server's share domain applied, if set
    val trafficBytes: Long?,
    val dataLimitBytes: Long?,
    val expiresAtEpochMs: Long?,
) {
    val isExpired: Boolean get() = expiresAtEpochMs != null && expiresAtEpochMs < System.currentTimeMillis()
}

data class ServerRow(
    val entity: ServerEntity,
    val keyCount: Int,
    val totalTrafficBytes: Long,
)

sealed class AddServerResult {
    data class Added(val serverId: String) : AddServerResult()
    data class Failed(val error: ApiError) : AddServerResult()
}

/**
 * Coordinates the Outline API, the encrypted URL store and the Room cache.
 * The Room cache is the UI's source of truth: lists render instantly from it
 * and a failed refresh never blanks the screen.
 */
class OutlineRepository(
    private val api: OutlineApi,
    private val db: AppDatabase,
    private val secureStore: SecureStore,
) {

    fun observeServers(): Flow<List<ServerEntity>> = db.serverDao().observeAll()

    fun observeAllKeys(): Flow<List<KeyEntity>> = db.keyDao().observeAll()

    fun observeKeys(serverId: String): Flow<List<KeyEntity>> = db.keyDao().observeForServer(serverId)

    suspend fun getServerEntity(serverId: String): ServerEntity? = db.serverDao().getById(serverId)

    suspend fun getAllKeys(): List<KeyEntity> = db.keyDao().getAll()

    fun trustModeFor(entity: ServerEntity): TrustMode = when {
        !entity.certSha256.isNullOrBlank() -> TrustMode.PinSha256(entity.certSha256)
        entity.trustSelfSigned -> TrustMode.TrustAll
        else -> TrustMode.SystemTrust
    }

    fun shareUrlFor(entity: ServerEntity, accessUrl: String): String =
        SsLink.rewriteHost(accessUrl, entity.shareDomain)

    fun toKeyRow(entity: ServerEntity, key: KeyEntity): KeyRow = KeyRow(
        serverId = entity.id,
        serverName = entity.displayName.ifBlank { entity.serverName },
        keyId = key.keyId,
        name = key.name,
        displayName = AutoName.displayName(key.name, key.keyId),
        accessUrl = key.accessUrl,
        shareUrl = shareUrlFor(entity, key.accessUrl),
        trafficBytes = key.trafficBytes,
        dataLimitBytes = key.dataLimitBytes,
        expiresAtEpochMs = key.expiresAtEpochMs,
    )

    /** Parse pasted input: bare Management API URL, or installer JSON. */
    data class ParsedServerInput(val apiUrl: String, val certSha256: String?)

    fun parseServerInput(rawInput: String): ParsedServerInput? {
        val input = rawInput.trim()
        if (input.isEmpty()) return null
        if (input.startsWith("ss://")) return null // a key link is not a server
        if (input.startsWith("{")) {
            return try {
                val json = JSONObject(input)
                val apiUrl = json.optString("apiUrl", "").trim()
                if (apiUrl.isEmpty()) null
                else ParsedServerInput(apiUrl, json.optString("certSha256", "").ifEmpty { null })
            } catch (e: Exception) {
                null
            }
        }
        return ParsedServerInput(input, null)
    }

    fun isPlausibleApiUrl(apiUrl: String): Boolean {
        if (!apiUrl.startsWith("https://")) return false
        val rest = apiUrl.removePrefix("https://")
        // host:port/secret — needs a port and a secret path segment
        val slash = rest.indexOf('/')
        if (slash <= 0) return false
        val hostPort = rest.substring(0, slash)
        val secret = rest.substring(slash + 1)
        if (secret.isBlank() || !hostPort.contains(':')) return false
        return true
    }

    /** Add + validate a server (GET /server). Returns the new server id or the error. */
    suspend fun addServer(rawInput: String, trustSelfSigned: Boolean): AddServerResult {
        if (rawInput.trim().startsWith("ss://")) return AddServerResult.Failed(ApiError.Generic)
        val parsed = parseServerInput(rawInput) ?: return AddServerResult.Failed(ApiError.Generic)
        if (!isPlausibleApiUrl(parsed.apiUrl)) return AddServerResult.Failed(ApiError.Generic)
        val mode: TrustMode = when {
            !parsed.certSha256.isNullOrBlank() -> TrustMode.PinSha256(parsed.certSha256)
            trustSelfSigned -> TrustMode.TrustAll
            else -> TrustMode.SystemTrust
        }
        val info = try {
            api.getServer(parsed.apiUrl, mode)
        } catch (e: Exception) {
            return AddServerResult.Failed(api.classifyError(e))
        }
        val id = UUID.randomUUID().toString()
        val host = parsed.apiUrl.removePrefix("https://").substringBefore('/').substringBefore(':')
        val entity = ServerEntity(
            id = id,
            displayName = info.name.ifBlank { host },
            trustSelfSigned = trustSelfSigned,
            certSha256 = parsed.certSha256,
            shareDomain = null,
            serverName = info.name,
            createdAt = System.currentTimeMillis(),
        )
        secureStore.putApiUrl(id, parsed.apiUrl)
        db.serverDao().upsert(entity)
        return AddServerResult.Added(id)
    }

    /** Refresh one server's keys + usage from the API into the cache. */
    suspend fun refreshServer(serverId: String): Result<Unit> {
        val entity = db.serverDao().getById(serverId) ?: return Result.failure(IllegalStateException("no server"))
        val apiUrl = secureStore.getApiUrl(serverId) ?: return Result.failure(IllegalStateException("no url"))
        val mode = trustModeFor(entity)
        return try {
            // Server name refresh is best-effort; keys are the point.
            runCatching { api.getServer(apiUrl, mode) }.onSuccess { info ->
                if (info.name.isNotBlank() && info.name != entity.serverName) {
                    db.serverDao().upsert(entity.copy(serverName = info.name))
                }
            }
            val remoteKeys = api.getKeys(apiUrl, mode)
            val transfer = api.getTransfer(apiUrl, mode) // empty map on failure, by design
            val now = System.currentTimeMillis()
            val previous = db.keyDao().getForServer(serverId).associateBy { it.keyId }
            val fresh = remoteKeys.map { rk ->
                val prev = previous[rk.id]
                KeyEntity(
                    serverId = serverId,
                    keyId = rk.id,
                    name = rk.name,
                    accessUrl = rk.accessUrl,
                    trafficBytes = transfer[rk.id],
                    dataLimitBytes = rk.dataLimitBytes,
                    expiresAtEpochMs = prev?.expiresAtEpochMs, // app-side expiry survives refresh
                    updatedAt = now,
                )
            }
            db.keyDao().upsertAll(fresh)
            val keepIds = fresh.map { it.keyId }
            if (keepIds.isNotEmpty()) db.keyDao().deleteNotIn(serverId, keepIds)
            else db.keyDao().deleteForServer(serverId)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /** Refresh every server; returns the number of servers that failed. */
    suspend fun refreshAll(): Int {
        var failed = 0
        for (server in db.serverDao().getAll()) {
            if (refreshServer(server.id).isFailure) failed++
        }
        return failed
    }

    /** One-tap create with auto-name "Key N". Returns the new key id, or null. */
    suspend fun createKey(serverId: String): String? {
        val entity = db.serverDao().getById(serverId) ?: return null
        val apiUrl = secureStore.getApiUrl(serverId) ?: return null
        val cached = db.keyDao().getForServer(serverId)
        val name = AutoName.nextKeyName(cached.map { it.name }, cached.map { it.keyId })
        return try {
            val created = api.createKey(apiUrl, trustModeFor(entity), name)
            refreshServer(serverId)
            created.id
        } catch (e: Exception) {
            null
        }
    }

    suspend fun renameKey(serverId: String, keyId: String, name: String): Boolean {
        val entity = db.serverDao().getById(serverId) ?: return false
        val apiUrl = secureStore.getApiUrl(serverId) ?: return false
        return try {
            api.renameKey(apiUrl, trustModeFor(entity), keyId, name)
            refreshServer(serverId)
            true
        } catch (e: Exception) {
            false
        }
    }

    suspend fun deleteKey(serverId: String, keyId: String): Boolean {
        val entity = db.serverDao().getById(serverId) ?: return false
        val apiUrl = secureStore.getApiUrl(serverId) ?: return false
        return try {
            api.deleteKey(apiUrl, trustModeFor(entity), keyId)
            db.keyDao().deleteKey(serverId, keyId)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Set a GB limit (decimal GB) on the server, or remove it when [gb] is null. */
    suspend fun setDataLimit(serverId: String, keyId: String, gb: Long?): Boolean {
        val entity = db.serverDao().getById(serverId) ?: return false
        val apiUrl = secureStore.getApiUrl(serverId) ?: return false
        return try {
            if (gb == null) api.removeDataLimit(apiUrl, trustModeFor(entity), keyId)
            else api.setDataLimit(apiUrl, trustModeFor(entity), keyId, UsageFormat.gbToBytes(gb))
            refreshServer(serverId)
            true
        } catch (e: Exception) {
            false
        }
    }

    /** Expiry is app-side only (the API has no expiry); stored locally. */
    suspend fun setExpiry(serverId: String, keyId: String, expiresAtEpochMs: Long?) {
        val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId } ?: return
        db.keyDao().upsert(key.copy(expiresAtEpochMs = expiresAtEpochMs))
    }

    suspend fun updateServerSettings(
        serverId: String,
        displayName: String? = null,
        shareDomain: String? = null,
        trustSelfSigned: Boolean? = null,
    ) {
        val entity = db.serverDao().getById(serverId) ?: return
        db.serverDao().upsert(
            entity.copy(
                displayName = displayName ?: entity.displayName,
                shareDomain = shareDomain ?: entity.shareDomain,
                trustSelfSigned = trustSelfSigned ?: entity.trustSelfSigned,
            ),
        )
    }

    suspend fun deleteServer(serverId: String) {
        db.keyDao().deleteForServer(serverId)
        db.serverDao().delete(serverId)
        secureStore.removeApiUrl(serverId)
    }

    /** Search cached keys by name substring, or by a pasted ss:// link. */
    fun searchKeys(allKeys: List<Pair<ServerEntity, KeyEntity>>, query: String): List<KeyRow> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val isLink = q.startsWith("ss://")
        return allKeys.filter { (server, key) ->
            if (isLink) SsLink.matchesLink(q, key.accessUrl)
            else {
                val name = AutoName.displayName(key.name, key.keyId)
                name.contains(q, ignoreCase = true) ||
                    key.keyId.equals(q, ignoreCase = true)
            }
        }.map { (server, key) -> toKeyRow(server, key) }
    }

    /** Build the backup payload from current state. */
    suspend fun buildBackup(): List<BackupCodec.BackupServer> {
        val out = mutableListOf<BackupCodec.BackupServer>()
        for (server in db.serverDao().getAll()) {
            val apiUrl = secureStore.getApiUrl(server.id) ?: continue
            val expiries = db.keyDao().getForServer(server.id)
                .associate { it.keyId to it.expiresAtEpochMs }
            out += BackupCodec.BackupServer(
                name = server.displayName,
                apiUrl = apiUrl,
                trustSelfSigned = server.trustSelfSigned,
                certSha256 = server.certSha256,
                shareDomain = server.shareDomain,
                keyExpiries = expiries,
            )
        }
        return out
    }

    /**
     * Import a backup: adds each server (validating with GET /server first),
     * restores per-key expiries after the first refresh.
     * Returns (added, failed).
     */
    suspend fun importBackup(servers: List<BackupCodec.BackupServer>): Pair<Int, Int> {
        var added = 0
        var failed = 0
        for (s in servers) {
            val result = addServer(
                rawInput = if (s.certSha256 != null) {
                    JSONObject().put("apiUrl", s.apiUrl).put("certSha256", s.certSha256).toString()
                } else {
                    s.apiUrl
                },
                trustSelfSigned = s.trustSelfSigned,
            )
            when (result) {
                is AddServerResult.Added -> {
                    added++
                    if (s.shareDomain != null) updateServerSettings(result.serverId, shareDomain = s.shareDomain)
                    refreshServer(result.serverId)
                    for ((keyId, expiry) in s.keyExpiries) {
                        if (expiry != null) setExpiry(result.serverId, keyId, expiry)
                    }
                }
                is AddServerResult.Failed -> failed++
            }
        }
        return added to failed
    }
}
