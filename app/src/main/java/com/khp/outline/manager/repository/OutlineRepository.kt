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
import com.khp.outline.manager.domain.RestorePlan
import com.khp.outline.manager.domain.SsLink
import com.khp.outline.manager.domain.UsageFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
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
    /** v1.0.3: credit sale (excluded from sales totals until paid). */
    val isCredit: Boolean = false,
    /** v1.0.3: agreed price in Ks (null = no price recorded). */
    val priceKs: Long? = null,
    /** v1.0.3: when a credit key was paid (null = unpaid). */
    val paidAtEpochMs: Long? = null,
) {
    val isExpired: Boolean get() = expiresAtEpochMs != null && expiresAtEpochMs < System.currentTimeMillis()
    /** Counts as a paid sale: has a price and is not an unpaid credit key. */
    val isPaidSale: Boolean get() = priceKs != null && (!isCredit || paidAtEpochMs != null)
}

data class ServerRow(
    val entity: ServerEntity,
    val keyCount: Int,
    val totalTrafficBytes: Long,
)

sealed class AddServerResult {
    data class Added(val serverId: String) : AddServerResult()
    data class Failed(val error: ApiError, val details: String? = null) : AddServerResult()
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
        isCredit = key.isCredit,
        priceKs = key.priceKs,
        paidAtEpochMs = key.paidAtEpochMs,
    )

    /** Parse pasted input: bare Management API URL, or installer JSON. */
    fun parseServerInput(rawInput: String): ParsedServerInput? = ServerInput.parse(rawInput)

    fun isPlausibleApiUrl(apiUrl: String): Boolean = ServerInput.isPlausibleApiUrl(apiUrl)

    /** Short "Class: message" for the error-details line (never the URL/secret). */
    private fun detailOf(e: Exception): String =
        "${e.javaClass.simpleName}: ${e.message ?: ""}".trim().take(200)

    /**
     * Add + validate a server (GET /server). Returns the new server id or the error.
     *
     * v1.0.2: the whole body runs on Dispatchers.IO. The API call is blocking
     * I/O (see OutlineApi) and EncryptedSharedPreferences does blocking
     * Keystore/disk I/O on first use — neither may run on the caller's
     * thread (from the ViewModel that is Dispatchers.Main).
     */
    suspend fun addServer(rawInput: String, trustSelfSigned: Boolean): AddServerResult =
        withContext(Dispatchers.IO) {
            if (rawInput.trim().startsWith("ss://")) {
                return@withContext AddServerResult.Failed(ApiError.Generic)
            }
            val parsed = parseServerInput(rawInput)
                ?: return@withContext AddServerResult.Failed(ApiError.Generic)
            if (!isPlausibleApiUrl(parsed.apiUrl)) {
                return@withContext AddServerResult.Failed(ApiError.Generic)
            }
            val mode: TrustMode = when {
                !parsed.certSha256.isNullOrBlank() -> TrustMode.PinSha256(parsed.certSha256)
                trustSelfSigned -> TrustMode.TrustAll
                else -> TrustMode.SystemTrust
            }
            val info = try {
                api.getServer(parsed.apiUrl, mode)
            } catch (e: Exception) {
                android.util.Log.e("KHP-Outline", "addServer: getServer failed", e)
                return@withContext AddServerResult.Failed(api.classifyError(e), detailOf(e))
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
            try {
                secureStore.putApiUrl(id, parsed.apiUrl)
                db.serverDao().upsert(entity)
            } catch (e: Exception) {
                // The server answered OK but the phone could not save it. This used
                // to escape as an uncaught exception (app crash, no error shown).
                android.util.Log.e("KHP-Outline", "addServer: save failed", e)
                return@withContext AddServerResult.Failed(ApiError.Storage, detailOf(e))
            }
            AddServerResult.Added(id)
        }

    /** v1.0.4: replace a server's Management API URL (the server was
     *  reinstalled and its URL changed). The new URL is validated with
     *  GET /server first, exactly like addServer; the server's keys are
     *  untouched (they live on the server, not in the URL). */
    suspend fun updateServerApiUrl(
        serverId: String,
        rawInput: String,
        trustSelfSigned: Boolean,
    ): AddServerResult = withContext(Dispatchers.IO) {
        if (rawInput.trim().startsWith("ss://")) {
            return@withContext AddServerResult.Failed(ApiError.Generic)
        }
        val parsed = parseServerInput(rawInput)
            ?: return@withContext AddServerResult.Failed(ApiError.Generic)
        if (!isPlausibleApiUrl(parsed.apiUrl)) {
            return@withContext AddServerResult.Failed(ApiError.Generic)
        }
        val mode: TrustMode = when {
            !parsed.certSha256.isNullOrBlank() -> TrustMode.PinSha256(parsed.certSha256)
            trustSelfSigned -> TrustMode.TrustAll
            else -> TrustMode.SystemTrust
        }
        try {
            api.getServer(parsed.apiUrl, mode)
        } catch (e: Exception) {
            return@withContext AddServerResult.Failed(api.classifyError(e), detailOf(e))
        }
        val entity = db.serverDao().getById(serverId)
            ?: return@withContext AddServerResult.Failed(ApiError.Generic)
        try {
            secureStore.putApiUrl(serverId, parsed.apiUrl)
            db.serverDao().upsert(
                entity.copy(
                    certSha256 = parsed.certSha256,
                    trustSelfSigned = trustSelfSigned,
                ),
            )
        } catch (e: Exception) {
            return@withContext AddServerResult.Failed(ApiError.Storage, detailOf(e))
        }
        AddServerResult.Added(serverId)
    }

    /** v1.0.4: the stored Management API URL (for the Edit server dialog). */
    suspend fun getServerApiUrl(serverId: String): String? = withContext(Dispatchers.IO) {
        secureStore.getApiUrl(serverId)
    }

    /** Refresh one server's keys + usage from the API into the cache. */
    suspend fun refreshServer(serverId: String): Result<Unit> = withContext(Dispatchers.IO) {
        val entity = db.serverDao().getById(serverId)
            ?: return@withContext Result.failure(IllegalStateException("no server"))
        val apiUrl = secureStore.getApiUrl(serverId)
            ?: return@withContext Result.failure(IllegalStateException("no url"))
        val mode = trustModeFor(entity)
        try {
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
                    // v1.0.3: local sales meta survives refresh too.
                    isCredit = prev?.isCredit ?: false,
                    priceKs = prev?.priceKs,
                    paidAtEpochMs = prev?.paidAtEpochMs,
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

    /**
     * Create a key with options (v1.0.3). Preset/custom create: optional GB
     * limit, app-side expiry, credit flag and price. Returns the new key id,
     * or null on failure. A failed data-limit step does not fail the create —
     * the key exists and the limit can be set later from Edit.
     *
     * v1.0.4: [customName] is the name the user typed in Add key; blank
     * falls back to the auto name ("Key N").
     */
    suspend fun createKey(
        serverId: String,
        gb: Long? = null,
        expiresAtEpochMs: Long? = null,
        isCredit: Boolean = false,
        priceKs: Long? = null,
        customName: String? = null,
    ): String? = withContext(Dispatchers.IO) {
        val entity = db.serverDao().getById(serverId) ?: return@withContext null
        val apiUrl = secureStore.getApiUrl(serverId) ?: return@withContext null
        val cached = db.keyDao().getForServer(serverId)
        val name = customName?.takeIf { it.isNotBlank() }
            ?: AutoName.nextKeyName(cached.map { it.name }, cached.map { it.keyId })
        try {
            val created = api.createKey(apiUrl, trustModeFor(entity), name)
            if (gb != null) {
                runCatching {
                    api.setDataLimit(apiUrl, trustModeFor(entity), created.id, UsageFormat.gbToBytes(gb))
                }
            }
            refreshServer(serverId)
            val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == created.id }
            if (key != null) {
                db.keyDao().upsert(
                    key.copy(
                        expiresAtEpochMs = expiresAtEpochMs,
                        isCredit = isCredit,
                        priceKs = priceKs,
                        paidAtEpochMs = null,
                    ),
                )
            }
            created.id
        } catch (e: Exception) {
            null
        }
    }

    /** Mark a credit key as paid (sales totals count it from now on). */
    suspend fun markKeyPaid(serverId: String, keyId: String) {
        val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId } ?: return
        db.keyDao().upsert(key.copy(paidAtEpochMs = System.currentTimeMillis()))
    }

    /** Store the Edit dialog's local fields (expiry/credit/price/paid) for a key. */
    suspend fun updateKeyMeta(
        serverId: String,
        keyId: String,
        isCredit: Boolean,
        priceKs: Long?,
        paidAtEpochMs: Long?,
        expiresAtEpochMs: Long?,
    ) {
        val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId } ?: return
        db.keyDao().upsert(
            key.copy(
                isCredit = isCredit,
                priceKs = priceKs,
                paidAtEpochMs = paidAtEpochMs,
                expiresAtEpochMs = expiresAtEpochMs,
            ),
        )
    }

    suspend fun renameKey(serverId: String, keyId: String, name: String): Boolean =
        withContext(Dispatchers.IO) {
            val entity = db.serverDao().getById(serverId) ?: return@withContext false
            val apiUrl = secureStore.getApiUrl(serverId) ?: return@withContext false
            try {
                api.renameKey(apiUrl, trustModeFor(entity), keyId, name)
                refreshServer(serverId)
                true
            } catch (e: Exception) {
                false
            }
        }

    suspend fun deleteKey(serverId: String, keyId: String): Boolean =
        withContext(Dispatchers.IO) {
            val entity = db.serverDao().getById(serverId) ?: return@withContext false
            val apiUrl = secureStore.getApiUrl(serverId) ?: return@withContext false
            try {
                api.deleteKey(apiUrl, trustModeFor(entity), keyId)
                db.keyDao().deleteKey(serverId, keyId)
                true
            } catch (e: Exception) {
                false
            }
        }

    /** Set a GB limit (decimal GB) on the server, or remove it when [gb] is null. */
    suspend fun setDataLimit(serverId: String, keyId: String, gb: Long?): Boolean =
        withContext(Dispatchers.IO) {
            val entity = db.serverDao().getById(serverId) ?: return@withContext false
            val apiUrl = secureStore.getApiUrl(serverId) ?: return@withContext false
            try {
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
        withContext(Dispatchers.IO) {
            db.keyDao().deleteForServer(serverId)
            db.serverDao().delete(serverId)
            secureStore.removeApiUrl(serverId)
        }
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

    /**
     * Build the FULL backup payload (v2, v1.0.3): every server + every key
     * with its password (parsed from the cached accessUrl), data limit and
     * local meta. Keys whose password cannot be parsed are skipped and
     * counted. Refresh is best-effort first so the cache is fresh; a server
     * that cannot be reached still backs up from its cache.
     * Returns (servers, skippedKeys).
     */
    suspend fun buildFullBackup(): Pair<List<BackupCodec.FullBackupServer>, Int> =
        withContext(Dispatchers.IO) {
            val out = mutableListOf<BackupCodec.FullBackupServer>()
            var skipped = 0
            for (server in db.serverDao().getAll()) {
                val apiUrl = secureStore.getApiUrl(server.id) ?: continue
                runCatching { refreshServer(server.id) }
                val keys = mutableListOf<BackupCodec.FullBackupKey>()
                for (key in db.keyDao().getForServer(server.id)) {
                    val password = SsLink.parse(key.accessUrl)?.password
                    if (password.isNullOrBlank()) {
                        skipped++
                        continue
                    }
                    keys += BackupCodec.FullBackupKey(
                        name = key.name,
                        password = password,
                        dataLimitBytes = key.dataLimitBytes,
                        expiresAtEpochMs = key.expiresAtEpochMs,
                        isCredit = key.isCredit,
                        priceKs = key.priceKs,
                        paidAtEpochMs = key.paidAtEpochMs,
                    )
                }
                out += BackupCodec.FullBackupServer(
                    name = server.displayName,
                    apiUrl = apiUrl,
                    trustSelfSigned = server.trustSelfSigned,
                    certSha256 = server.certSha256,
                    shareDomain = server.shareDomain,
                    keys = keys,
                )
            }
            out to skipped
        }

    /** Find a server already in the app by its Management API URL, if any. */
    private suspend fun findServerIdByApiUrl(apiUrl: String): String? {
        for (server in db.serverDao().getAll()) {
            if (secureStore.getApiUrl(server.id) == apiUrl) return server.id
        }
        return null
    }

    data class RestoreReport(
        val serversRestored: Int,
        val keysCreated: Int,
        val keysUpdated: Int,
        val keysSkipped: Int,
        val failedServers: Int,
        val failedKeys: Int,
    )

    /**
     * Restore a FULL (v2) backup (v1.0.3). For each backup server: reuse the
     * matching server if it is already in the app (by API URL), otherwise add
     * it. Then, per the RestorePlan, create missing keys WITH the backup's
     * password (old links keep working), rename/re-limit keys that already
     * exist under the same password, and sync local meta (expiry/credit/price)
     * in all cases.
     *
     * Safety: after the first create on a server, the returned accessUrl's
     * password is verified against the requested one. If the server ignored
     * the password, the just-created key is deleted and the rest of that
     * server's keys are counted failed (creating them with new passwords
     * would silently break the old links).
     */
    suspend fun restoreFullBackup(servers: List<BackupCodec.FullBackupServer>): RestoreReport =
        withContext(Dispatchers.IO) {
            var serversRestored = 0
            var keysCreated = 0
            var keysUpdated = 0
            var keysSkipped = 0
            var failedServers = 0
            var failedKeys = 0
            for (s in servers) {
                val serverId = findServerIdByApiUrl(s.apiUrl) ?: run {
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
                            if (s.shareDomain != null) {
                                updateServerSettings(result.serverId, shareDomain = s.shareDomain)
                            }
                            result.serverId
                        }
                        is AddServerResult.Failed -> {
                            failedServers++
                            null
                        }
                    }
                } ?: continue
                val entity = db.serverDao().getById(serverId) ?: continue
                val apiUrl = secureStore.getApiUrl(serverId) ?: continue
                val mode = trustModeFor(entity)
                refreshServer(serverId)
                val existing = db.keyDao().getForServer(serverId).map { k ->
                    RestorePlan.ExistingKey(
                        keyId = k.keyId,
                        name = k.name,
                        password = SsLink.parse(k.accessUrl)?.password,
                        dataLimitBytes = k.dataLimitBytes,
                    )
                }
                val plan = RestorePlan.plan(existing, s.keys)
                var passwordHonored: Boolean? = null
                for (action in plan) {
                    when (action) {
                        is RestorePlan.Action.Create -> {
                            if (passwordHonored == false) {
                                failedKeys++
                                continue
                            }
                            try {
                                val created = api.createKey(apiUrl, mode, action.backup.name, action.backup.password)
                                val returnedPassword = SsLink.parse(created.accessUrl)?.password
                                    ?: created.password
                                if (passwordHonored == null) {
                                    passwordHonored = returnedPassword == action.backup.password
                                    if (!passwordHonored) {
                                        // Server ignored the password: remove the
                                        // wrong-password key and stop creating here.
                                        runCatching { api.deleteKey(apiUrl, mode, created.id) }
                                        failedKeys++
                                        continue
                                    }
                                }
                                if (action.backup.dataLimitBytes != null) {
                                    runCatching {
                                        api.setDataLimit(apiUrl, mode, created.id, action.backup.dataLimitBytes)
                                    }
                                }
                                refreshServer(serverId)
                                val key = db.keyDao().getForServer(serverId)
                                    .firstOrNull { it.keyId == created.id }
                                if (key != null) {
                                    db.keyDao().upsert(
                                        key.copy(
                                            expiresAtEpochMs = action.backup.expiresAtEpochMs,
                                            isCredit = action.backup.isCredit,
                                            priceKs = action.backup.priceKs,
                                            paidAtEpochMs = action.backup.paidAtEpochMs,
                                        ),
                                    )
                                }
                                keysCreated++
                            } catch (e: Exception) {
                                failedKeys++
                            }
                        }
                        is RestorePlan.Action.Update -> {
                            try {
                                if (action.rename) api.renameKey(apiUrl, mode, action.keyId, action.backup.name)
                                if (action.setLimit) {
                                    if (action.backup.dataLimitBytes != null) {
                                        api.setDataLimit(apiUrl, mode, action.keyId, action.backup.dataLimitBytes)
                                    } else {
                                        api.removeDataLimit(apiUrl, mode, action.keyId)
                                    }
                                }
                                refreshServer(serverId)
                                updateKeyMeta(
                                    serverId, action.keyId,
                                    isCredit = action.backup.isCredit,
                                    priceKs = action.backup.priceKs,
                                    paidAtEpochMs = action.backup.paidAtEpochMs,
                                    expiresAtEpochMs = action.backup.expiresAtEpochMs,
                                )
                                keysUpdated++
                            } catch (e: Exception) {
                                failedKeys++
                            }
                        }
                        is RestorePlan.Action.Skip -> {
                            updateKeyMeta(
                                serverId, action.keyId,
                                isCredit = action.backup.isCredit,
                                priceKs = action.backup.priceKs,
                                paidAtEpochMs = action.backup.paidAtEpochMs,
                                expiresAtEpochMs = action.backup.expiresAtEpochMs,
                            )
                            keysSkipped++
                        }
                    }
                }
                serversRestored++
            }
            RestoreReport(serversRestored, keysCreated, keysUpdated, keysSkipped, failedServers, failedKeys)
        }

    /** Build the legacy v1 backup payload (kept for the v1 export path). */
    suspend fun buildBackup(): List<BackupCodec.BackupServer> = withContext(Dispatchers.IO) {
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
        out
    }

    /**
     * Import a backup: adds each server (validating with GET /server first),
     * restores per-key expiries after the first refresh.
     * Returns (added, failed).
     */
    suspend fun importBackup(servers: List<BackupCodec.BackupServer>): Pair<Int, Int> =
        withContext(Dispatchers.IO) {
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
            added to failed
        }
}
