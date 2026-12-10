package com.khp.outline.manager.repository

import com.khp.outline.manager.api.ApiError
import com.khp.outline.manager.api.OutlineApi
import com.khp.outline.manager.api.TrustMode
import com.khp.outline.manager.data.AppDatabase
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.BackupSecrets
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.data.SecureStore
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.domain.AutoName
import com.khp.outline.manager.domain.InMemoryRecentUseStore
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.MoveKey
import com.khp.outline.manager.domain.RecentUseStore
import com.khp.outline.manager.domain.RestorePlan
import com.khp.outline.manager.domain.SsLink
import com.khp.outline.manager.domain.UsageFormat
import com.khp.outline.manager.domain.closedDays
import com.khp.outline.manager.domain.dayEndMs
import com.khp.outline.manager.domain.dayStartMs
import com.khp.outline.manager.domain.deriveTerm
import com.khp.outline.manager.domain.recordRecentUse
import com.khp.outline.manager.domain.recentUseKey
import com.khp.outline.manager.domain.salesForDay
import com.khp.outline.manager.domain.salesToday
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
    /**
     * v1.0.18 (item 9): the key's creation time (null = unknown —
     * pre-v1.0.7 / restored without it). Drives the "Never used" pill:
     * created 7+ days ago with 0 usage. Carried from [KeyEntity],
     * which already stores it.
     */
    val createdAtEpochMs: Long? = null,
    /** v1.0.8: source server display name when this key was moved here (null = never moved). */
    val movedFromServer: String? = null,
    /** v1.0.13: switched off (server limit 0, remembered limit kept locally). */
    val isDisabled: Boolean = false,
    /** v1.0.11: usage grew since the last refresh (status dot: green = recently used). */
    val recentlyUsed: Boolean = false,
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
    /** v1.0.11: last-seen traffic baselines for the recently-used dot. */
    private val recentUseStore: RecentUseStore = InMemoryRecentUseStore(),
) {

    fun observeServers(): Flow<List<ServerEntity>> = db.serverDao().observeAll()

    fun observeAllKeys(): Flow<List<KeyEntity>> = db.keyDao().observeAll()

    fun observeKeys(serverId: String): Flow<List<KeyEntity>> = db.keyDao().observeForServer(serverId)

    /**
     * v1.0.14: LIVE sales — the sales ledger as a Flow. Room re-emits
     * on every ledger change (create / pay / delete / Don't-count
     * toggle), so the ViewModel's totals StateFlow stays current with
     * no manual reload. The UI reads sales ONLY through this flow
     * (never the one-shot [getAllSales]).
     */
    fun observeAllSales(): Flow<List<SaleRecord>> = db.saleDao().observeAll()

    suspend fun getServerEntity(serverId: String): ServerEntity? = db.serverDao().getById(serverId)

    suspend fun getAllKeys(): List<KeyEntity> = db.keyDao().getAll()

    /** v1.0.7: all servers (the auto-backup worker iterates them). */
    suspend fun getAllServers(): List<ServerEntity> = db.serverDao().getAll()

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
        // v1.0.13: a disabled key's server limit is 0 by design — the
        // card shows the REMEMBERED plan limit instead ("0 B / 400.0
        // GB"), so the usage bar, the Edit GB field and the sales term
        // match all keep seeing the real plan. Null remembered limit =
        // the key had no limit ("0 B / No GB limit").
        dataLimitBytes = if (key.isDisabled) key.previousLimitBytes else key.dataLimitBytes,
        expiresAtEpochMs = key.expiresAtEpochMs,
        isCredit = key.isCredit,
        priceKs = key.priceKs,
        paidAtEpochMs = key.paidAtEpochMs,
        createdAtEpochMs = key.createdAtEpochMs,
        movedFromServer = key.movedFromServer,
        isDisabled = key.isDisabled,
        // v1.0.11: green dot = usage grew since the last refresh.
        // v1.0.13: a disabled key NEVER shows green — its usage cannot
        // grow while the limit is 0, so the dot is forced grey.
        recentlyUsed = !key.isDisabled &&
            (recentUseStore.get(recentUseKey(entity.id, key.keyId))?.recentlyUsed ?: false),
    )

    /** The display row for one key (for Create & Copy after a create). */
    suspend fun getKeyRow(serverId: String, keyId: String): KeyRow? {
        val entity = db.serverDao().getById(serverId) ?: return null
        val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId } ?: return null
        return toKeyRow(entity, key)
    }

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
            // v1.0.11: recently-used dot — compare the fresh transfer
            // bytes against the stored baselines. Keys missing from the
            // transfer map (metrics failed, or the server reports no
            // bytes for them) are not touched: their dot and baseline
            // stay as they were. An empty map touches nothing, so a
            // failed refresh keeps every previous dot state.
            recordRecentUse(
                transfer.mapKeys { (id, _) -> recentUseKey(serverId, id) },
                recentUseStore,
            )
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
                    // v1.0.7: creation time, sale flags and move origin survive
                    // refresh — a refresh rebuilds the row from the server,
                    // which knows none of these. Losing createdAtEpochMs
                    // would silently drop the key from every day's sales.
                    createdAtEpochMs = prev?.createdAtEpochMs,
                    dontCount = prev?.dontCount ?: false,
                    isTelegram = prev?.isTelegram ?: false,
                    isViber = prev?.isViber ?: false,
                    // v1.0.8: move origin survives refresh — the server
                    // knows nothing about it, like the other app-side meta.
                    movedFromServer = prev?.movedFromServer,
                    // v1.0.13: disabled state + remembered limit survive
                    // refresh — the server only knows the 0 limit, not
                    // why it is 0. Without this a refresh would silently
                    // re-enable every disabled key in the local cache.
                    isDisabled = prev?.isDisabled ?: false,
                    previousLimitBytes = prev?.previousLimitBytes,
                    updatedAt = now,
                )
            }
            db.keyDao().upsertAll(fresh)
            val keepIds = fresh.map { it.keyId }
            if (keepIds.isNotEmpty()) db.keyDao().deleteNotIn(serverId, keepIds)
            else db.keyDao().deleteForServer(serverId)
            // v1.0.11: drop baselines for keys that no longer exist.
            for ((keyId, _) in previous) {
                if (keyId !in keepIds) recentUseStore.remove(recentUseKey(serverId, keyId))
            }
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
     * v1.0.16 (Phase 3, item 3): ONE cheap probe for the server-health
     * worker — GET /server only, no keys, no transfer, no cache writes.
     * True = the server answered. False covers every failure (no URL,
     * unreachable, wrong secret, bad cert) — the worker counts
     * consecutive failures, never one probe alone.
     */
    suspend fun probeServer(serverId: String): Boolean = withContext(Dispatchers.IO) {
        val entity = db.serverDao().getById(serverId) ?: return@withContext false
        val apiUrl = secureStore.getApiUrl(serverId) ?: return@withContext false
        runCatching { api.getServer(apiUrl, trustModeFor(entity)) }.isSuccess
    }

    /**
     * Create a key with options (v1.0.3). Preset/custom create: optional GB
     * limit, app-side expiry, credit flag and price. Returns the new key id,
     * or null on failure. A failed data-limit step does not fail the create —
     * the key exists and the limit can be set later from Edit.
     *
     * v1.0.4: [customName] is the name the user typed in Add key; blank
     * falls back to the auto name ("Key N").
     *
     * v1.0.7: sets [KeyEntity.createdAtEpochMs] (creation time, never
     * changed by edits) and stores the Don't-count / TG / VIBER flags.
     * A SALE is recorded automatically when the key is a paid, counted
     * sale — price set, not dontCount, not credit. Credit keys record
     * their sale later, on Paid ([markKeyPaidAndRecordSale]); free keys
     * (no price) record nothing. A renewal must NOT use this path — it
     * edits the key in place and records via [recordRenewal] instead.
     */
    suspend fun createKey(
        serverId: String,
        gb: Long? = null,
        expiresAtEpochMs: Long? = null,
        isCredit: Boolean = false,
        priceKs: Long? = null,
        customName: String? = null,
        termMonths: Int? = null,
        dontCount: Boolean = false,
        isTelegram: Boolean = false,
        isViber: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        val entity = db.serverDao().getById(serverId) ?: return@withContext null
        val apiUrl = secureStore.getApiUrl(serverId) ?: return@withContext null
        val cached = db.keyDao().getForServer(serverId)
        val name = customName?.takeIf { it.isNotBlank() }
            ?: AutoName.nextKeyName(cached.map { it.name }, cached.map { it.keyId })
        try {
            val created = api.createKey(apiUrl, trustModeFor(entity), name)
            // v1.0.16 (refresh audit): NO full-server refresh after a
            // create — the created key comes back from the API, so it
            // goes straight into the cache (traffic 0, the limit just
            // set, all app-side meta in one upsert). The old
            // refreshServer() here re-downloaded the server name, every
            // key and every transfer figure on EVERY single create.
            // Only when the limit-set fails do we fall back to a
            // refresh, so the cached limit stays the server's truth
            // instead of a guess (a failed limit never fails the
            // create itself, as before).
            val now = System.currentTimeMillis()
            var limitBytes: Long? = created.dataLimitBytes
            var limitKnown = true
            if (gb != null) {
                val setOk = runCatching {
                    api.setDataLimit(apiUrl, trustModeFor(entity), created.id, UsageFormat.gbToBytes(gb))
                }.isSuccess
                if (setOk) limitBytes = UsageFormat.gbToBytes(gb)
                else limitKnown = false
            }
            if (!limitKnown) {
                refreshServer(serverId)
                val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == created.id }
                if (key != null) {
                    db.keyDao().upsert(
                        key.copy(
                            expiresAtEpochMs = expiresAtEpochMs,
                            isCredit = isCredit,
                            priceKs = priceKs,
                            paidAtEpochMs = null,
                            createdAtEpochMs = now,
                            dontCount = dontCount,
                            isTelegram = isTelegram,
                            isViber = isViber,
                        ),
                    )
                    if (priceKs != null && !dontCount && !isCredit) {
                        recordSaleForKey(
                            serverId = serverId,
                            keyId = created.id,
                            termMonths = termMonths,
                            priceKs = priceKs,
                            saleTimeMs = now,
                        )
                    }
                }
                return@withContext created.id
            }
            db.keyDao().upsert(
                KeyEntity(
                    serverId = serverId,
                    keyId = created.id,
                    name = created.name,
                    accessUrl = created.accessUrl,
                    trafficBytes = 0L,
                    dataLimitBytes = limitBytes,
                    expiresAtEpochMs = expiresAtEpochMs,
                    isCredit = isCredit,
                    priceKs = priceKs,
                    paidAtEpochMs = null,
                    updatedAt = now,
                    createdAtEpochMs = now,
                    dontCount = dontCount,
                    isTelegram = isTelegram,
                    isViber = isViber,
                ),
            )
            if (priceKs != null && !dontCount && !isCredit) {
                recordSaleForKey(
                    serverId = serverId,
                    keyId = created.id,
                    termMonths = termMonths,
                    priceKs = priceKs,
                    saleTimeMs = now,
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

    // ---------- v1.0.7: sales recording ----------

    /**
     * Record a sale for a key. Returns the inserted sale id, or null when
     * no sale is recorded: the key is missing, or it is flagged dontCount
     * (never a sale, no matter what — overrides renewal-as-sale too).
     *
     * The term is [termMonths] / [termDays] when given; otherwise it is
     * derived from the key (preset price match first, then GB-limit match,
     * else days = expiry minus creation date — see [deriveTerm]).
     * [presets] is the user's preset list (price/GB matching needs it);
     * pass it when the sale is a preset sale, or pass [termMonths]
     * directly. [priceKs] defaults to the key's stored price.
     */
    suspend fun recordSaleForKey(
        serverId: String,
        keyId: String,
        termMonths: Int? = null,
        termDays: Int? = null,
        priceKs: Long? = null,
        isCredit: Boolean? = null,
        paidAtEpochMs: Long? = null,
        presets: List<KeyPreset> = emptyList(),
        saleTimeMs: Long = System.currentTimeMillis(),
    ): Long? {
        val server = db.serverDao().getById(serverId) ?: return null
        val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId } ?: return null
        if (key.dontCount) return null
        val term = if (termMonths != null || termDays != null) {
            termMonths to termDays
        } else {
            val derived = deriveTerm(
                priceKs = priceKs ?: key.priceKs,
                dataLimitBytes = key.dataLimitBytes,
                expiresAtEpochMs = key.expiresAtEpochMs,
                createdAtEpochMs = key.createdAtEpochMs,
                presets = presets,
            )
            derived.months to derived.days
        }
        val sale = SaleRecord(
            serverId = serverId,
            serverName = server.displayName.ifBlank { server.serverName },
            keyId = keyId,
            keyName = key.name,
            createdAtEpochMs = saleTimeMs,
            termMonths = term.first,
            termDays = term.second,
            priceKs = priceKs ?: key.priceKs,
            isCredit = isCredit ?: key.isCredit,
            paidAtEpochMs = paidAtEpochMs ?: key.paidAtEpochMs,
            dontCount = key.dontCount,
        )
        return db.saleDao().insert(sale)
    }

    /**
     * Record a RENEWAL as a sale. The key is extended in place (same
     * name/password/link — the UI wave does the Edit + limit reset first);
     * only the sale record is new, landing on the renewal day with the
     * renewal term/price. GB limit is FRESH on renewal — never added to
     * the remaining GB (user decision); the UI wave sets the fresh limit
     * via [setDataLimit] before calling this. Returns the sale id, or
     * null when the key is dontCount / moved / missing.
     */
    suspend fun recordRenewal(
        serverId: String,
        keyId: String,
        termMonths: Int? = null,
        termDays: Int? = null,
        priceKs: Long? = null,
        presets: List<KeyPreset> = emptyList(),
        saleTimeMs: Long = System.currentTimeMillis(),
    ): Long? = recordSaleForKey(
        serverId = serverId,
        keyId = keyId,
        termMonths = termMonths,
        termDays = termDays,
        priceKs = priceKs,
        isCredit = false,
        paidAtEpochMs = null,
        presets = presets,
        saleTimeMs = saleTimeMs,
    )

    /**
     * Mark an unpaid credit key as paid AND record its sale on the PAYMENT
     * day (same as the Family Panel rule). Returns the sale id, or null
     * when the key is missing / already paid / dontCount. Prefer this over
     * calling [markKeyPaid] + [recordSaleForKey] separately — the two
     * writes belong together.
     *
     * v1.0.10: [presets] is the user's preset list — the sale term is
     * derived from it (price match first, then GB match), so a paid
     * credit key carries its "3 M" even when the key was restored from
     * a pre-v1.0.9 backup with a null creation time (the old
     * expiry-minus-createdAt fallback could not derive a term then).
     */
    suspend fun markKeyPaidAndRecordSale(
        serverId: String,
        keyId: String,
        presets: List<KeyPreset> = emptyList(),
    ): Long? {
        val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId } ?: return null
        if (key.paidAtEpochMs != null) return null
        val paidAt = System.currentTimeMillis()
        db.keyDao().upsert(key.copy(paidAtEpochMs = paidAt))
        return recordSaleForKey(
            serverId = serverId,
            keyId = keyId,
            isCredit = true,
            paidAtEpochMs = paidAt,
            presets = presets,
            saleTimeMs = paidAt,
        )
    }

    // ---------- v1.0.7: sales reads ----------
    // The UI wave reads sales through these (never raw SaleDao queries),
    // so the read path stays in one place.

    /** One day's sales for one server, creation order. */
    suspend fun getSalesForDay(serverId: String, dayStartMs: Long, dayEndMs: Long): List<SaleRecord> =
        db.saleDao().getForDay(serverId, dayStartMs, dayEndMs)

    /** Today's sales for one server (the today-only summary). */
    suspend fun getSalesToday(
        serverId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): List<SaleRecord> =
        db.saleDao().getForDay(serverId, dayStartMs(nowMs), dayEndMs(nowMs))

    /**
     * Past days with sales for one server, newest first — the Daily Sales
     * history. Today is never in it (it lives in the today-only summary
     * until it closes).
     */
    suspend fun getSaleDays(
        serverId: String,
        nowMs: Long = System.currentTimeMillis(),
    ): List<Long> {
        val all = db.saleDao().getAll().filter { it.serverId == serverId }
        return closedDays(all, nowMs)
    }

    /** All sales (every server). */
    suspend fun getAllSales(): List<SaleRecord> = db.saleDao().getAll()

    /** All sales for one day across servers (Daily Sales day detail). */
    suspend fun getSalesForDayAllServers(dayStartMs: Long): List<SaleRecord> =
        salesForDay(db.saleDao().getAll(), dayStartMs)

    /** Today's sales across all servers. */
    suspend fun getSalesTodayAllServers(nowMs: Long = System.currentTimeMillis()): List<SaleRecord> =
        salesToday(db.saleDao().getAll(), nowMs)

    /** Store the Edit dialog's local fields (expiry/credit/price/paid) for a key. */
    suspend fun updateKeyMeta(
        serverId: String,
        keyId: String,
        isCredit: Boolean,
        priceKs: Long?,
        paidAtEpochMs: Long?,
        expiresAtEpochMs: Long?,
        /** v1.0.8: applied only when non-null — an old backup file with no
         *  value must not wipe a badge the key already has. */
        movedFromServer: String? = null,
        /**
         * v1.0.9: creation time, applied only when non-null — an old backup
         * file with no value must not wipe the creation time the key
         * already has (it is what puts the key in a day's sales).
         */
        createdAtEpochMs: Long? = null,
        /**
         * v1.0.9: applied only when true — the codec writes these flags
         * only when true, so false means "absent in the file", and an old
         * file must not clear a badge the key already has.
         */
        dontCount: Boolean = false,
        isTelegram: Boolean = false,
        isViber: Boolean = false,
    ) {
        val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId } ?: return
        db.keyDao().upsert(
            key.copy(
                isCredit = isCredit,
                priceKs = priceKs,
                paidAtEpochMs = paidAtEpochMs,
                expiresAtEpochMs = expiresAtEpochMs,
                movedFromServer = movedFromServer ?: key.movedFromServer,
                createdAtEpochMs = createdAtEpochMs ?: key.createdAtEpochMs,
                dontCount = dontCount || key.dontCount,
                isTelegram = isTelegram || key.isTelegram,
                isViber = isViber || key.isViber,
            ),
        )
    }

    /**
     * v1.0.14: persist the Edit dialog's Don't-count / TG / VIBER flags
     * on a key — and keep the sales ledger in step. Toggling
     * Don't-count flips the flag on the key's sale rows too (the rows
     * stay — only the flag flips), so the sale drops out of every
     * total at once, and untoggling brings it straight back. The live
     * sales flow re-emits on the ledger write, so no reload is needed.
     * (The ViewModel used to do the key upsert itself; the ledger
     * update belongs with it, so it lives here now.)
     */
    suspend fun updateKeyFlags(
        serverId: String,
        keyId: String,
        dontCount: Boolean,
        isTelegram: Boolean,
        isViber: Boolean,
    ) {
        val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId } ?: return
        db.keyDao().upsert(
            key.copy(dontCount = dontCount, isTelegram = isTelegram, isViber = isViber),
        )
        db.saleDao().updateDontCountForKey(serverId, keyId, dontCount)
    }

    // ---------- v1.0.8: Change server / Move key ----------

    /** Why a move failed before anything was created on the target. */
    enum class MoveFailure {
        KeyNotFound,
        PasswordUnparsable,
        NameExists,
        CreateError,
        PasswordMismatch,
        /** v1.0.18 (item 7): created on the target, source delete failed — key is on BOTH servers. */
        DeleteFailed,
    }

    sealed class MoveResult {
        /** The key now lives on the target (old key deleted). */
        data class Success(val newKeyId: String) : MoveResult()
        /** Nothing was created on the target; the source key is untouched. */
        data class CreateFailed(val reason: MoveFailure) : MoveResult()
        /** The key was created on the target but the source key could not
         *  be deleted — it now exists on BOTH servers. */
        data class DeleteFailed(val newKeyId: String) : MoveResult()
    }

    /**
     * Move a key to another server (v1.0.8, user 2026-12-09 ~03:12–03:17).
     *
     * The new key keeps the SAME name, SAME password and SAME expiry date
     * (remaining days preserved), but only the REMAINING GB (limit minus
     * used). Its meta (credit / price / paid / original creation time /
     * Don't-count / TG / VIBER) is copied, and movedFromServer records the
     * source server's display name for the 'Moved from SG' badge.
     *
     * A move is NEVER a sale: [recordSaleForKey] / [recordRenewal] are
     * never called on this path.
     *
     * Order matters for safety: the source key is deleted ONLY after the
     * target key exists with the right password. A failed create leaves
     * the original untouched; a failed delete returns [MoveResult.DeleteFailed]
     * so the UI can say the key is on both servers.
     */
    suspend fun moveKey(
        sourceServerId: String,
        keyId: String,
        targetServerId: String,
    ): MoveResult = withContext(Dispatchers.IO) {
        val sourceEntity = db.serverDao().getById(sourceServerId)
            ?: return@withContext MoveResult.CreateFailed(MoveFailure.KeyNotFound)
        val targetEntity = db.serverDao().getById(targetServerId)
            ?: return@withContext MoveResult.CreateFailed(MoveFailure.KeyNotFound)
        val sourceApiUrl = secureStore.getApiUrl(sourceServerId)
            ?: return@withContext MoveResult.CreateFailed(MoveFailure.KeyNotFound)
        val targetApiUrl = secureStore.getApiUrl(targetServerId)
            ?: return@withContext MoveResult.CreateFailed(MoveFailure.KeyNotFound)
        val sourceDisplayName = sourceEntity.displayName.ifBlank { sourceEntity.serverName }
        // Fresh usage for the remaining-GB calculation; a failed refresh
        // falls back to the cache (the move can still proceed).
        runCatching { refreshServer(sourceServerId) }
        runCatching { refreshServer(targetServerId) }
        val source = db.keyDao().getForServer(sourceServerId)
            .firstOrNull { it.keyId == keyId }
            ?: return@withContext MoveResult.CreateFailed(MoveFailure.KeyNotFound)
        moveOneKeyNoRefresh(
            source, sourceServerId, targetServerId,
            targetEntity, targetApiUrl, sourceDisplayName,
        )
    }

    /**
     * v1.0.18 (item 7): the per-key move, WITHOUT any server refresh —
     * shared by [moveKey] (which refreshes around it) and [moveAllKeys]
     * (which refreshes once per server for the whole run, so a 23-key
     * move does not hammer the servers with 46 refreshes). The target
     * row is built straight from the create response — the same values
     * the old refresh-and-read-back path produced for a fresh key
     * (0 usage, the remaining limit); the caller refreshes at the end
     * to reconcile.
     */
    private suspend fun moveOneKeyNoRefresh(
        source: KeyEntity,
        sourceServerId: String,
        targetServerId: String,
        targetEntity: ServerEntity,
        targetApiUrl: String,
        sourceDisplayName: String,
    ): MoveResult {
        val password = SsLink.parse(source.accessUrl)?.password?.takeIf { it.isNotBlank() }
            ?: return MoveResult.CreateFailed(MoveFailure.PasswordUnparsable)
        // Guard: the target must not already have a key with this name —
        // failing here leaves the source key untouched. (Same-server moves
        // are caught by this too: the source key itself is the clash.)
        if (db.keyDao().getForServer(targetServerId).any { it.name == source.name }) {
            return MoveResult.CreateFailed(MoveFailure.NameExists)
        }
        val targetMode = trustModeFor(targetEntity)
        val created = try {
            api.createKey(targetApiUrl, targetMode, source.name, password)
        } catch (e: Exception) {
            return MoveResult.CreateFailed(MoveFailure.CreateError)
        }
        // Verify the server honoured the password (same pattern as
        // restoreFullBackup): a wrong-password key would break the link.
        val returnedPassword = SsLink.parse(created.accessUrl)?.password ?: created.password
        if (returnedPassword != password) {
            runCatching { api.deleteKey(targetApiUrl, targetMode, created.id) }
            return MoveResult.CreateFailed(MoveFailure.PasswordMismatch)
        }
        // Remaining GB only; no limit on the source means no limit here.
        // A failed limit step does NOT fail the move (same as createKey).
        // v1.0.13: a DISABLED key moves disabled — its target limit is 0
        // and the REMAINING plan limit (remembered limit minus used)
        // travels as the remembered limit, so enabling it on the target
        // restores the remaining GB, not the full plan.
        val planLimit = if (source.isDisabled) source.previousLimitBytes else source.dataLimitBytes
        val remaining = if (source.isDisabled) 0L
        else MoveKey.remainingLimitBytes(source.dataLimitBytes, source.trafficBytes)
        val targetPreviousLimit = if (source.isDisabled) {
            MoveKey.remainingLimitBytes(planLimit, source.trafficBytes)
        } else {
            null
        }
        if (remaining != null) {
            runCatching { api.setDataLimit(targetApiUrl, targetMode, created.id, remaining) }
        }
        val now = System.currentTimeMillis()
        db.keyDao().upsert(
            KeyEntity(
                serverId = targetServerId,
                keyId = created.id,
                name = created.name,
                accessUrl = created.accessUrl,
                trafficBytes = null,
                dataLimitBytes = remaining ?: created.dataLimitBytes,
                expiresAtEpochMs = source.expiresAtEpochMs,
                isCredit = source.isCredit,
                priceKs = source.priceKs,
                paidAtEpochMs = source.paidAtEpochMs,
                // ORIGINAL creation time — the moved key keeps its date
                // for sales history (it is not a new sale).
                createdAtEpochMs = source.createdAtEpochMs,
                dontCount = source.dontCount,
                isTelegram = source.isTelegram,
                isViber = source.isViber,
                movedFromServer = sourceDisplayName,
                // v1.0.13: a disabled key stays disabled on the target,
                // with the remaining plan limit remembered for enable.
                isDisabled = source.isDisabled,
                previousLimitBytes = targetPreviousLimit,
                updatedAt = now,
            ),
        )
        // Only now, with the target key in place, delete the source.
        // v1.0.14: undoSale = false — a move is never a sale change, so
        // the moved key's sale row stays (on its original server).
        if (!deleteKey(sourceServerId, source.keyId, undoSale = false)) {
            return MoveResult.DeleteFailed(created.id)
        }
        return MoveResult.Success(created.id)
    }

    /** Outcome of a bulk move: how many moved, and where it stopped. */
    data class MoveAllOutcome(
        val moved: Int,
        val total: Int,
        /** Null = every key moved; else the name of the key it stopped on. */
        val failedKeyName: String?,
        val failure: MoveFailure?,
    ) {
        val allMoved: Boolean get() = failedKeyName == null && moved == total
    }

    /**
     * v1.0.18 (item 7): move ALL keys from one server to another, one
     * by one, in list order. [onProgress] fires after each successful
     * move (and once at the start with 0/total) so the UI can show
     * "12/23 moved".
     *
     * A failure STOPS the run and names the failed key — the keys
     * already moved stay moved (no rollback). The sales ledger is
     * untouched: every move passes undoSale = false, so sales stay on
     * the original server and no new sale is ever created. ONE refresh
     * of each server at the end reconciles the cache (only when at
     * least one key moved).
     */
    suspend fun moveAllKeys(
        sourceServerId: String,
        targetServerId: String,
        onProgress: (moved: Int, total: Int) -> Unit = { _, _ -> },
    ): MoveAllOutcome = withContext(Dispatchers.IO) {
        val sourceEntity = db.serverDao().getById(sourceServerId)
            ?: return@withContext MoveAllOutcome(0, 0, null, MoveFailure.KeyNotFound)
        val targetEntity = db.serverDao().getById(targetServerId)
            ?: return@withContext MoveAllOutcome(0, 0, null, MoveFailure.KeyNotFound)
        val targetApiUrl = secureStore.getApiUrl(targetServerId)
            ?: return@withContext MoveAllOutcome(0, 0, null, MoveFailure.KeyNotFound)
        val sourceDisplayName = sourceEntity.displayName.ifBlank { sourceEntity.serverName }
        // Fresh usage (remaining GB) + fresh target names (clash guard);
        // a failed refresh falls back to the cache, as in moveKey.
        runCatching { refreshServer(sourceServerId) }
        runCatching { refreshServer(targetServerId) }
        val sourceKeys = db.keyDao().getForServer(sourceServerId)
        val total = sourceKeys.size
        if (total == 0) return@withContext MoveAllOutcome(0, 0, null, null)
        onProgress(0, total)
        var moved = 0
        var stopped: MoveAllOutcome? = null
        for (source in sourceKeys) {
            when (val result = moveOneKeyNoRefresh(
                source, sourceServerId, targetServerId,
                targetEntity, targetApiUrl, sourceDisplayName,
            )) {
                is MoveResult.Success -> {
                    moved++
                    onProgress(moved, total)
                }
                is MoveResult.CreateFailed -> {
                    stopped = MoveAllOutcome(moved, total, source.name, result.reason)
                    break
                }
                is MoveResult.DeleteFailed -> {
                    // Created on the target but the source delete
                    // failed — the key is on BOTH servers; stop here.
                    stopped = MoveAllOutcome(moved, total, source.name, MoveFailure.DeleteFailed)
                    break
                }
            }
        }
        // ONE refresh of each server at the end — reconciles usage and
        // limits after all moves (the per-key path refreshes nothing).
        if (moved > 0) {
            runCatching { refreshServer(sourceServerId) }
            runCatching { refreshServer(targetServerId) }
        }
        stopped ?: MoveAllOutcome(moved, total, null, null)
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

    /**
     * Delete a key from the server AND the local cache.
     *
     * v1.0.14: deleting a key also undoes its sale rows ([undoSale] —
     * the sale is removed from every total at once, user order
     * 2026-12-09). A MOVE passes undoSale = false: a move is never a
     * sale change, so the moved key's sale stays on its original
     * server (where the sale happened).
     */
    suspend fun deleteKey(serverId: String, keyId: String, undoSale: Boolean = true): Boolean =
        withContext(Dispatchers.IO) {
            val entity = db.serverDao().getById(serverId) ?: return@withContext false
            val apiUrl = secureStore.getApiUrl(serverId) ?: return@withContext false
            try {
                api.deleteKey(apiUrl, trustModeFor(entity), keyId)
                db.keyDao().deleteKey(serverId, keyId)
                if (undoSale) db.saleDao().deleteForKey(serverId, keyId)
                true
            } catch (e: Exception) {
                false
            }
        }

    /**
     * v1.0.13: enable / disable a key. The Outline Management API has
     * NO enable/disable endpoint, so disable is implemented as a 0-byte
     * server data limit (a 0-byte limit blocks the key) and enable
     * restores the limit remembered at disable time — or DELETEs the
     * limit when the key had none. The disabled state + remembered
     * limit live in the local DB and travel in the v2 backup, so a
     * restore keeps disabled keys disabled. Disabling is NOT a sale
     * change: no sale row is touched. Returns false when the server
     * call fails (local state is then untouched); a no-op flip (already
     * in the requested state) returns true.
     */
    suspend fun setKeyDisabled(serverId: String, keyId: String, disabled: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val entity = db.serverDao().getById(serverId) ?: return@withContext false
            val apiUrl = secureStore.getApiUrl(serverId) ?: return@withContext false
            val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId }
                ?: return@withContext false
            if (key.isDisabled == disabled) return@withContext true
            val mode = trustModeFor(entity)
            try {
                if (disabled) {
                    api.setDataLimit(apiUrl, mode, keyId, 0L)
                    db.keyDao().upsert(
                        key.copy(
                            isDisabled = true,
                            previousLimitBytes = key.dataLimitBytes,
                            dataLimitBytes = 0L,
                        ),
                    )
                } else {
                    val previous = key.previousLimitBytes
                    if (previous != null) api.setDataLimit(apiUrl, mode, keyId, previous)
                    else api.removeDataLimit(apiUrl, mode, keyId)
                    db.keyDao().upsert(
                        key.copy(
                            isDisabled = false,
                            previousLimitBytes = null,
                            dataLimitBytes = previous,
                        ),
                    )
                }
                // One refresh after, so traffic + the server limit are
                // re-read; refresh preserves the disabled state (above).
                refreshServer(serverId)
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
            // v1.0.13: a disabled key's server limit stays 0 — an Edit
            // (or a renewal) only changes the REMEMBERED limit, so
            // enabling later restores the edited plan instead of
            // silently switching the key back on.
            val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId }
            if (key?.isDisabled == true) {
                db.keyDao().upsert(
                    key.copy(previousLimitBytes = gb?.let { UsageFormat.gbToBytes(it) }),
                )
                return@withContext true
            }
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
                val (built, skippedHere) = buildServerBackup(server)
                if (built != null) out += built
                skipped += skippedHere
            }
            out to skipped
        }

    /**
     * Build one server's backup payload (v2): the server + its keys with
     * passwords, limits and local meta. Returns (server, skippedKeys), or
     * (null, 0) when the server has no stored API URL. Shared by
     * [buildFullBackup] and [exportSingleServerBackup] so the two paths
     * can never drift apart.
     */
    private suspend fun buildServerBackup(
        server: ServerEntity,
    ): Pair<BackupCodec.FullBackupServer?, Int> {
        val apiUrl = secureStore.getApiUrl(server.id) ?: return null to 0
        runCatching { refreshServer(server.id) }
        val keys = mutableListOf<BackupCodec.FullBackupKey>()
        var skipped = 0
        for (key in db.keyDao().getForServer(server.id)) {
            val password = SsLink.parse(key.accessUrl)?.password
            if (password.isNullOrBlank()) {
                skipped++
                continue
            }
            keys += BackupCodec.FullBackupKey(
                name = key.name,
                password = password,
                // v1.0.13: a disabled key's dataLimitBytes IS 0 here (the
                // actual server limit) — the remembered plan limit rides
                // in previousLimitBytes, and isDisabled says why the
                // limit is 0. Restore recreates it with limit 0.
                dataLimitBytes = key.dataLimitBytes,
                expiresAtEpochMs = key.expiresAtEpochMs,
                isCredit = key.isCredit,
                priceKs = key.priceKs,
                paidAtEpochMs = key.paidAtEpochMs,
                movedFromServer = key.movedFromServer,
                // v1.0.9: creation time + sale flags travel with the key,
                // so a restore keeps the key in its day's sales + badges.
                createdAtEpochMs = key.createdAtEpochMs,
                dontCount = key.dontCount,
                isTelegram = key.isTelegram,
                isViber = key.isViber,
                isDisabled = key.isDisabled,
                previousLimitBytes = key.previousLimitBytes,
            )
        }
        // v1.0.9: this server's sales ledger travels inside its own
        // server object (per-server auto-backup files stay self-contained).
        val sales = db.saleDao().getAll()
            .filter { it.serverId == server.id }
            .map { sale ->
                BackupCodec.FullBackupSale(
                    keyId = sale.keyId,
                    keyName = sale.keyName,
                    createdAtEpochMs = sale.createdAtEpochMs,
                    termMonths = sale.termMonths,
                    termDays = sale.termDays,
                    priceKs = sale.priceKs,
                    isCredit = sale.isCredit,
                    paidAtEpochMs = sale.paidAtEpochMs,
                    dontCount = sale.dontCount,
                )
            }
        return BackupCodec.FullBackupServer(
            name = server.displayName,
            apiUrl = apiUrl,
            trustSelfSigned = server.trustSelfSigned,
            certSha256 = server.certSha256,
            shareDomain = server.shareDomain,
            keys = keys,
            sales = sales,
        ) to skipped
    }

    /**
     * v1.0.7: export ONE server's backup as a v2 JSON string (one-server
     * file — same format as the full export, one-element server list).
     * Used by the daily auto-backup worker AND the manual per-server
     * Export. Returns null when the server is unknown / has no API URL.
     * Keys whose password cannot be parsed are skipped, like the full
     * export.
     */
    suspend fun exportSingleServerBackup(
        serverId: String,
        backupSecrets: BackupSecrets.Encrypted? = null,
    ): String? =
        withContext(Dispatchers.IO) {
            val server = db.serverDao().getById(serverId) ?: return@withContext null
            val (built, _) = buildServerBackup(server)
            built?.let { BackupCodec.exportSingleServer(it, backupSecrets) }
        }

    /**
     * v1.0.7: import a one-server backup file INTO a chosen server
     * ("Import to this server"). The file must be a v2 file with exactly
     * one server; anything else returns null. The restore is forced into
     * [targetServerId] (the file's own apiUrl is ignored for matching) so
     * the keys land on the server the user picked — e.g. after a server
     * reinstall changed its URL.
     * Returns the [RestoreReport], or null for an invalid file.
     */
    suspend fun importSingleServerBackup(json: String, targetServerId: String): RestoreReport? =
        withContext(Dispatchers.IO) {
            val file = BackupCodec.import(json) as? BackupCodec.BackupFile.V2 ?: return@withContext null
            if (file.servers.size != 1) return@withContext null
            restoreFullBackup(file.servers, targetServerId = targetServerId)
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
     * v1.0.13: apply a backup key's disabled state after its server-side
     * limit is in place (called on all three restore paths). The server
     * limit already carries the disabled state (0 when disabled), but
     * the local flag + remembered limit are what let the key be enabled
     * again later. Unconditional: an old backup without the fields
     * restores as enabled (isDisabled=false, no remembered limit).
     */
    private suspend fun applyRestoredDisabledState(
        serverId: String,
        keyId: String,
        isDisabled: Boolean,
        previousLimitBytes: Long?,
    ) {
        val key = db.keyDao().getForServer(serverId).firstOrNull { it.keyId == keyId } ?: return
        if (key.isDisabled != isDisabled || key.previousLimitBytes != previousLimitBytes) {
            db.keyDao().upsert(
                key.copy(isDisabled = isDisabled, previousLimitBytes = previousLimitBytes),
            )
        }
    }

    /**
     * Restore a FULL (v2) backup (v1.0.3). For each backup server: reuse the
     * matching server if it is already in the app (by API URL), otherwise add
     * it. Then, per the RestorePlan, create missing keys WITH the backup's
     * password (old links keep working), rename/re-limit keys that already
     * exist under the same password, and sync local meta (expiry/credit/price)
     * in all cases.
     *
     * v1.0.7: [targetServerId] forces a one-server restore into that server
     * (used by [importSingleServerBackup] — "Import to this server"); the
     * file's apiUrl is then ignored for matching, and its shareDomain is
     * applied to the target. Null = the original by-apiUrl behaviour.
     *
     * Safety: after the first create on a server, the returned accessUrl's
     * password is verified against the requested one. If the server ignored
     * the password, the just-created key is deleted and the rest of that
     * server's keys are counted failed (creating them with new passwords
     * would silently break the old links).
     *
     * v1.0.9: also restores each key's creation time + dontCount / TG /
     * VIBER flags, and the server's sales ledger (duplicate-protected,
     * existing sales never deleted) — see [restoreSales].
     */
    suspend fun restoreFullBackup(
        servers: List<BackupCodec.FullBackupServer>,
        targetServerId: String? = null,
    ): RestoreReport =
        withContext(Dispatchers.IO) {
            var serversRestored = 0
            var keysCreated = 0
            var keysUpdated = 0
            var keysSkipped = 0
            var failedServers = 0
            var failedKeys = 0
            for (s in servers) {
                val serverId = if (targetServerId != null) {
                    if (db.serverDao().getById(targetServerId) == null) {
                        failedServers++
                        null
                    } else {
                        if (s.shareDomain != null) {
                            updateServerSettings(targetServerId, shareDomain = s.shareDomain)
                        }
                        targetServerId
                    }
                } else {
                    findServerIdByApiUrl(s.apiUrl) ?: run {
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
                                            movedFromServer = action.backup.movedFromServer
                                                ?: key.movedFromServer,
                                            // v1.0.9: a freshly recreated key
                                            // has no local state yet, so the
                                            // backup's values apply as-is.
                                            createdAtEpochMs = action.backup.createdAtEpochMs,
                                            dontCount = action.backup.dontCount,
                                            isTelegram = action.backup.isTelegram,
                                            isViber = action.backup.isViber,
                                        ),
                                    )
                                }
                                // v1.0.13: a disabled backup key is
                                // recreated with server limit 0 (above) —
                                // keep it disabled with its remembered
                                // limit so it can be enabled later.
                                applyRestoredDisabledState(
                                    serverId, created.id,
                                    action.backup.isDisabled,
                                    action.backup.previousLimitBytes,
                                )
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
                                    movedFromServer = action.backup.movedFromServer,
                                    // v1.0.9: creation time + flags (applied
                                    // only when the backup carries them).
                                    createdAtEpochMs = action.backup.createdAtEpochMs,
                                    dontCount = action.backup.dontCount,
                                    isTelegram = action.backup.isTelegram,
                                    isViber = action.backup.isViber,
                                )
                                // v1.0.13: the limit above is already 0
                                // for a disabled backup key (or restored
                                // for an enabled one) — sync the flag.
                                applyRestoredDisabledState(
                                    serverId, action.keyId,
                                    action.backup.isDisabled,
                                    action.backup.previousLimitBytes,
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
                                movedFromServer = action.backup.movedFromServer,
                                // v1.0.9: creation time + flags (applied
                                // only when the backup carries them).
                                createdAtEpochMs = action.backup.createdAtEpochMs,
                                dontCount = action.backup.dontCount,
                                isTelegram = action.backup.isTelegram,
                                isViber = action.backup.isViber,
                            )
                            // v1.0.13: name + limit already match — the
                            // disabled flag is the only thing left to sync
                            // (e.g. a disabled backup key whose server
                            // copy is already at limit 0).
                            applyRestoredDisabledState(
                                serverId, action.keyId,
                                action.backup.isDisabled,
                                action.backup.previousLimitBytes,
                            )
                            keysSkipped++
                        }
                    }
                }
                // v1.0.9: restore this server's sales ledger. Duplicate-
                // protected (see restoreSales), and existing sales are
                // never deleted. Runs even when some keys failed — sales
                // are history, independent of the keys' fate.
                restoreSales(
                    serverId,
                    entity.displayName.ifBlank { entity.serverName },
                    s.sales,
                )
                serversRestored++
            }
            RestoreReport(serversRestored, keysCreated, keysUpdated, keysSkipped, failedServers, failedKeys)
        }

    /**
     * v1.0.9: write one server's backed-up sales back into the ledger.
     * Duplicate-protected on (keyId, sale time, price): a sale already
     * present for this server is skipped, so restoring the same file
     * twice never double-counts. Existing rows are never deleted — a
     * restore only ADDS rows that are missing.
     */
    private suspend fun restoreSales(
        serverId: String,
        serverName: String,
        sales: List<BackupCodec.FullBackupSale>,
    ) {
        if (sales.isEmpty()) return
        val seen = db.saleDao().getAll()
            .filter { it.serverId == serverId }
            .map { Triple(it.keyId, it.createdAtEpochMs, it.priceKs) }
            .toHashSet()
        for (sale in sales) {
            val identity = Triple(sale.keyId, sale.createdAtEpochMs, sale.priceKs)
            if (identity in seen) continue
            db.saleDao().insert(
                SaleRecord(
                    serverId = serverId,
                    serverName = serverName,
                    keyId = sale.keyId,
                    keyName = sale.keyName,
                    createdAtEpochMs = sale.createdAtEpochMs,
                    termMonths = sale.termMonths,
                    termDays = sale.termDays,
                    priceKs = sale.priceKs,
                    isCredit = sale.isCredit,
                    paidAtEpochMs = sale.paidAtEpochMs,
                    dontCount = sale.dontCount,
                ),
            )
            seen += identity
        }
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
