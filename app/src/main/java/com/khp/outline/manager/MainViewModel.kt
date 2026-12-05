package com.khp.outline.manager

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.khp.outline.manager.api.ApiError
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.ServerEntity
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

enum class SortMode { Traffic, Name }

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

    private val _sortMode = MutableStateFlow(SortMode.Traffic)
    val sortMode: StateFlow<SortMode> = _sortMode.asStateFlow()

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
                    ) { keys, sort, query -> Triple(keys, sort, query) }.collect { (keys, sort, query) ->
                        val entity = repo.getServerEntity(serverId) ?: return@collect
                        var rows = keys.map { repo.toKeyRow(entity, it) }
                        if (query.isNotBlank()) {
                            val q = query.trim()
                            rows = rows.filter { row ->
                                if (q.startsWith("ss://")) {
                                    com.khp.outline.manager.domain.SsLink.matchesLink(q, row.accessUrl)
                                } else {
                                    row.displayName.contains(q, ignoreCase = true) ||
                                        row.keyId.equals(q, ignoreCase = true)
                                }
                            }
                        }
                        rows = when (sort) {
                            SortMode.Traffic -> rows.sortedWith(
                                compareByDescending<KeyRow> { it.trafficBytes ?: -1L }
                                    .thenBy { it.keyId.toLongOrNull() ?: Long.MAX_VALUE },
                            )
                            SortMode.Name -> rows.sortedWith(
                                compareBy<KeyRow> { it.displayName.lowercase() }
                                    .thenBy { it.keyId.toLongOrNull() ?: Long.MAX_VALUE },
                            )
                        }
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
        if (serverId != null) refreshServer(serverId)
    }

    fun setSearch(query: String) {
        _searchQuery.value = query
    }

    fun setSort(mode: SortMode) {
        _sortMode.value = mode
    }

    fun refreshServer(serverId: String) {
        viewModelScope.launch {
            _isRefreshing.value = true
            val result = repo.refreshServer(serverId)
            _isRefreshing.value = false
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

    fun createKey() {
        val serverId = _selectedServerId.value ?: return
        if (_isCreatingKey.value) return // one tap at a time — avoids duplicate names
        viewModelScope.launch {
            _isCreatingKey.value = true
            val newId = repo.createKey(serverId)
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

    fun renameKey(serverId: String, keyId: String, name: String) {
        viewModelScope.launch {
            if (!repo.renameKey(serverId, keyId, name)) _toast.emit(ToastMsg(R.string.error_rename))
        }
    }

    fun deleteKey(serverId: String, keyId: String) {
        viewModelScope.launch {
            if (repo.deleteKey(serverId, keyId)) _toast.emit(ToastMsg(R.string.key_deleted))
            else _toast.emit(ToastMsg(R.string.error_delete))
        }
    }

    fun setDataLimit(serverId: String, keyId: String, gb: Long?) {
        viewModelScope.launch {
            if (!repo.setDataLimit(serverId, keyId, gb)) _toast.emit(ToastMsg(R.string.error_limit))
        }
    }

    fun setExpiry(serverId: String, keyId: String, expiresAtEpochMs: Long?) {
        viewModelScope.launch { repo.setExpiry(serverId, keyId, expiresAtEpochMs) }
    }

    fun updateServerSettings(
        serverId: String,
        displayName: String? = null,
        shareDomain: String? = null,
        trustSelfSigned: Boolean? = null,
    ) {
        viewModelScope.launch { repo.updateServerSettings(serverId, displayName, shareDomain, trustSelfSigned) }
    }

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
                val json = BackupCodec.export(repo.buildBackup())
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                _toast.emit(ToastMsg(R.string.backup_exported))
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
                val servers = BackupCodec.import(text) ?: run {
                    _toast.emit(ToastMsg(R.string.backup_import_failed))
                    return@launch
                }
                val (added, failed) = repo.importBackup(servers)
                if (failed == 0) _toast.emit(ToastMsg(R.string.backup_imported, listOf(added)))
                else _toast.emit(ToastMsg(R.string.backup_import_partial, listOf(added, failed)))
            } catch (e: Exception) {
                _toast.emit(ToastMsg(R.string.backup_import_failed))
            }
        }
    }
}
