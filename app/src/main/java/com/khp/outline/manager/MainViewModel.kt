package com.khp.outline.manager

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.khp.outline.manager.api.ApiError
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.KeyPresets
import com.khp.outline.manager.repository.AddServerResult
import com.khp.outline.manager.repository.KeyRow
import com.khp.outline.manager.repository.OutlineRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class SortMode { Newest, Traffic, Name, Expiry }

/** Pure sort (v1.0.4, unit-tested): Expiry puts soonest-expiring first, keys without expiry last. */
fun sortKeyRows(rows: List<KeyRow>, mode: SortMode): List<KeyRow> = when (mode) {
    SortMode.Newest -> rows.sortedWith(
        compareByDescending<KeyRow> { it.keyId.toLongOrNull() ?: Long.MIN_VALUE }
            .thenBy { it.displayName.lowercase() },
    )
    SortMode.Traffic -> rows.sortedWith(
        compareByDescending<KeyRow> { it.trafficBytes ?: -1L }
            .thenBy { it.keyId.toLongOrNull() ?: Long.MAX_VALUE },
    )
    SortMode.Name -> rows.sortedWith(
        compareBy<KeyRow> { it.displayName.lowercase() }
            .thenBy { it.keyId.toLongOrNull() ?: Long.MAX_VALUE },
    )
    SortMode.Expiry -> rows.sortedWith(
        compareBy<KeyRow> { it.expiresAtEpochMs ?: Long.MAX_VALUE }
            .thenBy { it.keyId.toLongOrNull() ?: Long.MAX_VALUE },
    )
}

/** Pure hide-expired filter (v1.0.4, unit-tested). */
fun filterExpiredRows(rows: List<KeyRow>, hideExpired: Boolean): List<KeyRow> =
    if (hideExpired) rows.filter { !it.isExpired } else rows

/** v1.0.6: a key's sold term in months, from the user's own presets — price
 *  match first (4,000 Ks = 1M, 7,000 = 2M, 10,000 = 3M), then GB-limit
 *  match (400/1000/1500 GB). Null = custom (neither matches). No issue
 *  timestamp is stored on a key, so duration can't be used. */
fun termMonthsFor(row: KeyRow, presets: List<KeyPreset>): Int? {
    row.priceKs?.let { price ->
        presets.firstOrNull { it.priceKs == price }?.let { return it.months }
    }
    row.dataLimitBytes?.let { bytes ->
        val gb = bytes / 1_000_000_000L
        presets.firstOrNull { it.gb == gb }?.let { return it.months }
    }
    return null
}

data class SalesTermGroup(val months: Int?, val count: Int, val totalKs: Long) {
    /** Total months in the group (months x keys); null for custom keys. */
    val totalMonths: Int? get() = months?.let { it * count }
}

/** v1.0.6: paid keys grouped by sold term, months ascending, custom last. */
fun groupSalesByTerm(paidKeys: List<KeyRow>, presets: List<KeyPreset>): List<SalesTermGroup> =
    paidKeys.groupBy { termMonthsFor(it, presets) }
        .map { (months, rows) -> SalesTermGroup(months, rows.size, rows.sumOf { it.priceKs ?: 0L }) }
        .sortedWith(compareBy<SalesTermGroup> { it.months ?: Int.MAX_VALUE })

private data class KeysState(
    val keys: List<KeyEntity>,
    val sort: SortMode,
    val query: String,
    val hideExpired: Boolean,
    val creditOnly: Boolean,
)

data class ToastMsg(val resId: Int, val args: List<Any> = emptyList())

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo: OutlineRepository = (app as App).repository

    val servers: StateFlow<List<ServerEntity>> = repo.observeServers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** All cached keys (for server badges and global search). */
    val allKeys: StateFlow<List<KeyEntity>> = repo.observeAllKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedServerId = MutableStateFlow<String?>(null)
    val selectedServerId: StateFlow<String?> = _selectedServerId.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _sortMode = MutableStateFlow(SortMode.Newest)
    val sortMode: StateFlow<SortMode> = _sortMode.asStateFlow()

    /** v1.0.6: Credit filter — the 4th sort box; shows unpaid credit keys only. */
    private val _creditOnly = MutableStateFlow(false)
    val creditOnly: StateFlow<Boolean> = _creditOnly.asStateFlow()

    /** v1.0.4: hide expired keys from the list (default off). */
    private val _hideExpired = MutableStateFlow(App.isHideExpired(getApplication()))
    val hideExpired: StateFlow<Boolean> = _hideExpired.asStateFlow()

    fun setHideExpired(hide: Boolean) {
        _hideExpired.value = hide
        App.setHideExpired(getApplication(), hide)
    }

    /** v1.0.3: whether the last refresh of the selected server reached it. */
    private val _serverReachable = MutableStateFlow<Boolean?>(null)
    val serverReachable: StateFlow<Boolean?> = _serverReachable.asStateFlow()

    /** v1.0.3: user-editable key presets (1M/2M/3M defaults). */
    private val _presets = MutableStateFlow(KeyPresets.load(app))
    val presets: StateFlow<List<KeyPreset>> = _presets.asStateFlow()

    fun updatePresets(presets: List<KeyPreset>) {
        val valid = presets.filter { it.months > 0 && it.gb > 0 && it.priceKs >= 0 }
        if (valid.isEmpty()) return
        _presets.value = valid
        KeyPresets.save(getApplication(), valid)
    }

    private val _isRefreshing = MutableStateFlow(false)
    val isRefreshing: StateFlow<Boolean> = _isRefreshing.asStateFlow()

    private val _isCreatingKey = MutableStateFlow(false)
    val isCreatingKey: StateFlow<Boolean> = _isCreatingKey.asStateFlow()

    private val _lastCreatedKeyId = MutableStateFlow<String?>(null)
    val lastCreatedKeyId: StateFlow<String?> = _lastCreatedKeyId.asStateFlow()

    private val _toast = MutableSharedFlow<ToastMsg>()
    val toast: SharedFlow<ToastMsg> = _toast.asSharedFlow()

    /** Keys of the selected server, sorted per the chosen mode. */
    private val _keysForSelected = MutableStateFlow<List<KeyRow>>(emptyList())
    val keysForSelected: StateFlow<List<KeyRow>> = _keysForSelected.asStateFlow()

    private var keysJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            _selectedServerId.collect { serverId ->
                keysJob?.cancel()
                if (serverId == null) {
                    _keysForSelected.value = emptyList()
                    return@collect
                }
                keysJob = viewModelScope.launch {
                    combine(
                        repo.observeKeys(serverId),
                        _sortMode,
                        _searchQuery,
                        _hideExpired,
                        _creditOnly,
                    ) { keys, sort, query, hide, creditOnly -> KeysState(keys, sort, query, hide, creditOnly) }
                        .collect { state ->
                            val entity = repo.getServerEntity(serverId) ?: return@collect
                            var rows = state.keys.map { repo.toKeyRow(entity, it) }
                            if (state.query.isNotBlank()) {
                                val q = state.query.trim()
                                rows = rows.filter { row ->
                                    if (q.startsWith("ss://")) {
                                        com.khp.outline.manager.domain.SsLink.matchesLink(q, row.accessUrl)
                                    } else {
                                        row.displayName.contains(q, ignoreCase = true) ||
                                            row.keyId.equals(q, ignoreCase = true)
                                    }
                                }
                            }
                            rows = filterExpiredRows(rows, state.hideExpired)
                            if (state.creditOnly) {
                                rows = rows.filter { it.isCredit && it.paidAtEpochMs == null }
                            }
                            rows = sortKeyRows(rows, state.sort)
                            _keysForSelected.value = rows
                        }
                }
            }
        }
    }

    fun selectServer(serverId: String?) {
        _selectedServerId.value = serverId
        _searchQuery.value = ""
        _lastCreatedKeyId.value = null
        _serverReachable.value = null
        if (serverId != null) refreshServer(serverId)
    }

    fun setSearch(query: String) {
        _searchQuery.value = query
    }

    fun setSort(mode: SortMode) {
        _sortMode.value = mode
    }

    fun setCreditOnly(only: Boolean) {
        _creditOnly.value = only
    }

    fun refreshServer(serverId: String) {
        viewModelScope.launch {
            _isRefreshing.value = true
            val result = repo.refreshServer(serverId)
            _isRefreshing.value = false
            _serverReachable.value = result.isSuccess
            if (result.isFailure) {
                _toast.emit(ToastMsg(R.string.error_refresh))
            }
        }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isRefreshing.value = true
            val failed = repo.refreshAll()
            _isRefreshing.value = false
            if (failed > 0) _toast.emit(ToastMsg(R.string.error_refresh))
        }
    }

    fun addServer(rawInput: String, trustSelfSigned: Boolean, onDone: (Boolean, Int?, String?) -> Unit) {
        viewModelScope.launch {
            val trimmed = rawInput.trim()
            if (trimmed.startsWith("ss://")) {
                onDone(false, R.string.error_ss_link, null)
                return@launch
            }
            if (repo.parseServerInput(trimmed) == null || !repo.isPlausibleApiUrl(
                    repo.parseServerInput(trimmed)?.apiUrl ?: "",
                )
            ) {
                onDone(false, R.string.error_invalid_url, null)
                return@launch
            }
            when (val result = repo.addServer(trimmed, trustSelfSigned)) {
                is AddServerResult.Added -> {
                    _toast.emit(ToastMsg(R.string.server_added))
                    onDone(true, null, null)
                    selectServer(result.serverId)
                }
                is AddServerResult.Failed -> onDone(false, errorRes(result.error), result.details)
            }
        }
    }

    private fun errorRes(error: ApiError): Int = when (error) {
        ApiError.WrongSecret -> R.string.error_wrong_secret
        ApiError.Certificate -> R.string.error_cert
        ApiError.Unreachable -> R.string.error_unreachable
        ApiError.ParseError -> R.string.error_parse
        ApiError.Storage -> R.string.error_storage
        ApiError.Generic -> R.string.error_generic
    }

    /**
     * Create a key (v1.0.3). Plain create when all options are null; preset
     * and custom creates pass gb / expiry / credit / price. One tap at a
     * time — avoids duplicate names.
     *
     * v1.0.4: [name] is the name typed in Add key; blank falls back to the
     * auto name.
     */
    fun createKey(
        gb: Long? = null,
        expiresAtEpochMs: Long? = null,
        isCredit: Boolean = false,
        priceKs: Long? = null,
        name: String? = null,
    ) {
        val serverId = _selectedServerId.value ?: return
        if (_isCreatingKey.value) return
        viewModelScope.launch {
            _isCreatingKey.value = true
            val newId = repo.createKey(serverId, gb, expiresAtEpochMs, isCredit, priceKs, name)
            _isCreatingKey.value = false
            if (newId != null) {
                _lastCreatedKeyId.value = newId
                val row = _keysForSelected.value.firstOrNull { it.keyId == newId }
                _toast.emit(ToastMsg(R.string.key_created, listOf(row?.displayName ?: "Key $newId")))
            } else {
                _toast.emit(ToastMsg(R.string.error_create_key))
            }
        }
    }

    /** Tap a preset: the key is issued immediately with that preset. */
    fun createKeyWithPreset(preset: KeyPreset, isCredit: Boolean = false, name: String? = null) {
        createKey(
            gb = preset.gb,
            expiresAtEpochMs = preset.expiryEpochMs(),
            isCredit = isCredit,
            priceKs = preset.priceKs,
            name = name,
        )
    }

    fun renameKey(serverId: String, keyId: String, name: String) {
        viewModelScope.launch {
            if (!repo.renameKey(serverId, keyId, name)) _toast.emit(ToastMsg(R.string.error_rename))
        }
    }

    /** The Edit dialog's save: rename + limit on the server, meta locally. */
    fun saveKeyEdit(
        serverId: String,
        row: KeyRow,
        name: String,
        gb: Long?,
        expiresAtEpochMs: Long?,
        priceKs: Long?,
        isCredit: Boolean,
        markPaid: Boolean,
    ) {
        viewModelScope.launch {
            var ok = true
            if (name != row.name && !repo.renameKey(serverId, row.keyId, name)) ok = false
            val currentGb = row.dataLimitBytes?.let { it / 1_000_000_000L }
            if (gb != currentGb && !repo.setDataLimit(serverId, row.keyId, gb)) ok = false
            repo.updateKeyMeta(
                serverId, row.keyId,
                isCredit = isCredit,
                priceKs = priceKs,
                paidAtEpochMs = if (markPaid) System.currentTimeMillis() else row.paidAtEpochMs,
                expiresAtEpochMs = expiresAtEpochMs,
            )
            if (!ok) _toast.emit(ToastMsg(R.string.error_generic))
        }
    }

    /** Mark an unpaid credit key as paid — it counts as a sale from now on. */
    fun markKeyPaid(serverId: String, keyId: String) {
        viewModelScope.launch { repo.markKeyPaid(serverId, keyId) }
    }

    fun deleteKey(serverId: String, keyId: String) {
        viewModelScope.launch {
            if (repo.deleteKey(serverId, keyId)) _toast.emit(ToastMsg(R.string.key_deleted))
            else _toast.emit(ToastMsg(R.string.error_delete))
        }
    }

    fun updateServerSettings(
        serverId: String,
        displayName: String? = null,
        shareDomain: String? = null,
        trustSelfSigned: Boolean? = null,
    ) {
        viewModelScope.launch { repo.updateServerSettings(serverId, displayName, shareDomain, trustSelfSigned) }
    }

    /** v1.0.4: rename + replace the Management API URL (server reinstalled). */
    fun updateServerApiUrl(
        serverId: String,
        displayName: String,
        rawInput: String,
        trustSelfSigned: Boolean,
        onDone: (Boolean, Int?, String?) -> Unit,
    ) {
        viewModelScope.launch {
            when (val result = repo.updateServerApiUrl(serverId, rawInput, trustSelfSigned)) {
                is AddServerResult.Added -> {
                    repo.updateServerSettings(serverId, displayName = displayName)
                    _toast.emit(ToastMsg(R.string.server_updated))
                    onDone(true, null, null)
                }
                is AddServerResult.Failed -> onDone(false, errorRes(result.error), result.details)
            }
        }
    }

    /** v1.0.4: the stored Management API URL (Edit server dialog). */
    suspend fun getServerApiUrl(serverId: String): String? = repo.getServerApiUrl(serverId)

    fun deleteServer(serverId: String) {
        viewModelScope.launch {
            repo.deleteServer(serverId)
            if (_selectedServerId.value == serverId) _selectedServerId.value = null
            _toast.emit(ToastMsg(R.string.server_deleted))
        }
    }

    /** Global search across all cached servers (home search). */
    suspend fun searchAll(query: String): List<KeyRow> {
        val all = mutableListOf<Pair<ServerEntity, KeyEntity>>()
        val app = getApplication<Application>() as App
        val serverList = app.db.serverDao().getAll()
        for (server in serverList) {
            val keys = app.db.keyDao().getForServer(server.id)
            for (key in keys) all += server to key
        }
        return repo.searchKeys(all, query)
    }

    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val (servers, skipped) = repo.buildFullBackup()
                val json = BackupCodec.exportFull(servers)
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                if (skipped > 0) {
                    _toast.emit(ToastMsg(R.string.backup_exported_skipped, listOf(skipped)))
                } else {
                    _toast.emit(ToastMsg(R.string.backup_exported))
                }
            } catch (e: Exception) {
                _toast.emit(ToastMsg(R.string.backup_import_failed))
            }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            try {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().toString(Charsets.UTF_8)
                } ?: run {
                    _toast.emit(ToastMsg(R.string.backup_import_failed))
                    return@launch
                }
                when (val file = BackupCodec.import(text)) {
                    null -> _toast.emit(ToastMsg(R.string.backup_import_failed))
                    is BackupCodec.BackupFile.V1 -> {
                        val (added, failed) = repo.importBackup(file.servers)
                        if (failed == 0) _toast.emit(ToastMsg(R.string.backup_imported, listOf(added)))
                        else _toast.emit(ToastMsg(R.string.backup_import_partial, listOf(added, failed)))
                    }
                    is BackupCodec.BackupFile.V2 -> {
                        val report = repo.restoreFullBackup(file.servers)
                        _toast.emit(
                            ToastMsg(
                                R.string.backup_restored,
                                listOf(report.keysCreated, report.keysUpdated, report.keysSkipped),
                            ),
                        )
                        if (report.failedServers > 0 || report.failedKeys > 0) {
                            _toast.emit(
                                ToastMsg(
                                    R.string.backup_restore_failed,
                                    listOf(report.failedServers + report.failedKeys),
                                ),
                            )
                        }
                    }
                }
            } catch (e: Exception) {
                _toast.emit(ToastMsg(R.string.backup_import_failed))
            }
        }
    }
}
