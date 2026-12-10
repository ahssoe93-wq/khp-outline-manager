package com.khp.outline.manager

import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.khp.outline.manager.api.ApiError
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.ApkSignature
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.BackupSecrets
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.data.SharedPrefsAlertLastSentStore
import com.khp.outline.manager.data.UpdateChecker
import com.khp.outline.manager.data.UsageSampleEntity
import com.khp.outline.manager.data.decryptBackupSecrets
import com.khp.outline.manager.data.encryptedBackupSecretsFor
import com.khp.outline.manager.data.loadAutoBackupSettings
import com.khp.outline.manager.data.postKeyAlertNotification
import com.khp.outline.manager.data.saveAutoBackupSettings
import com.khp.outline.manager.domain.AlertKind
import com.khp.outline.manager.domain.AppUpdate
import com.khp.outline.manager.domain.BulkCreateResult
import com.khp.outline.manager.domain.ExpiringKey
import com.khp.outline.manager.domain.GB_PREDICTION_MAX_AGE_MS
import com.khp.outline.manager.domain.PendingAlert
import com.khp.outline.manager.domain.UsageAlertReason
import com.khp.outline.manager.domain.UsageFormat
import com.khp.outline.manager.domain.UsageSamplePoint
import com.khp.outline.manager.domain.UsageSnapshot
import com.khp.outline.manager.domain.daysBetween
import com.khp.outline.manager.domain.checkLeaks
import com.khp.outline.manager.domain.classifyRefreshError
import com.khp.outline.manager.domain.dayStartMs
import com.khp.outline.manager.domain.expiringAlerts
import com.khp.outline.manager.domain.filterAlertsDue
import com.khp.outline.manager.domain.isGbOutWarning
import com.khp.outline.manager.domain.planBulkCreate
import com.khp.outline.manager.domain.predictDaysLeft
import com.khp.outline.manager.domain.recordLeakBaselines
import com.khp.outline.manager.domain.usageSnapshotKey
import com.khp.outline.manager.domain.ExpiryInput
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.KeyPresets
import com.khp.outline.manager.domain.SharedPrefsUsageSnapshotStore
import com.khp.outline.manager.domain.SsLink
import com.khp.outline.manager.domain.UsageAlert
import com.khp.outline.manager.domain.UsageRow
import com.khp.outline.manager.domain.checkAndRecordAlerts
import com.khp.outline.manager.domain.salesForDay
import com.khp.outline.manager.repository.AddServerResult
import com.khp.outline.manager.repository.KeyRow
import com.khp.outline.manager.repository.OutlineRepository
import com.khp.outline.manager.repository.OutlineRepository.MoveResult
import com.khp.outline.manager.widget.refreshKhpWidget
import com.khp.outline.manager.worker.COMBINED_BACKUP_SERVER_NAME
import com.khp.outline.manager.worker.PREFS_LAST_AUTO_BACKUP_FAILED_AT_MS
import com.khp.outline.manager.worker.cancelServerHealth
import com.khp.outline.manager.worker.requestKeyChangeBackup
import com.khp.outline.manager.worker.scheduleServerHealth
import com.khp.outline.manager.worker.sendAllServerBackups
import com.khp.outline.manager.worker.updateWidgetReachability
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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

/** v1.0.12: bulk-select toggle — pure, unit-tested. */
fun toggleSelection(selected: Set<String>, keyId: String): Set<String> =
    if (selected.contains(keyId)) selected - keyId else selected + keyId

/** v1.0.12: the rows a bulk delete removes — exactly the selected ids, in list order. */
fun keysToDelete(selected: Set<String>, rows: List<KeyRow>): List<KeyRow> =
    rows.filter { selected.contains(it.keyId) }

/** v1.0.13: the update banner shows while a downloadable update is
 *  known and the user has not dismissed it this launch. Dismissal is
 *  in-memory only — a fresh launch re-checks and shows it again. */
fun isUpdateBannerVisible(release: AppUpdate.ReleaseInfo?, dismissed: Boolean): Boolean =
    release != null && !dismissed

/**
 * v1.0.14: the visible pills on a key card, in FIXED slot order —
 * slot 1 TG/VB, slot 2 Credit (unpaid only), slot 3 'FROM …',
 * slot 4 Disabled, slot 5 Never used. v1.0.16: the card renders ONLY
 * the pills that are present, packed close together — the old
 * invisible placeholder pills left a big empty gap between two
 * visible pills (TG in slot 1 and OFF in slot 4, with two invisible
 * pills between them). The group is right-aligned, so a pill's
 * position against the card's right edge never moves — a Credit-only
 * card still shows Credit in its usual place.
 */
enum class KeyCardPill { TG, VB, CREDIT, MOVED_FROM, DISABLED, NEVER_USED }

/** v1.0.14: pure slot order for [keyCardPills] — the card renders this list. */
fun keyCardPills(
    isTelegram: Boolean,
    isViber: Boolean,
    isUnpaidCredit: Boolean,
    movedFromServer: String?,
    isDisabled: Boolean,
    /** v1.0.18 (item 9): the key is never used (see [isNeverUsed]). */
    isNeverUsed: Boolean = false,
): List<KeyCardPill> = buildList {
    if (isTelegram) add(KeyCardPill.TG)
    else if (isViber) add(KeyCardPill.VB)
    if (isUnpaidCredit) add(KeyCardPill.CREDIT)
    if (movedFromServer != null) add(KeyCardPill.MOVED_FROM)
    if (isDisabled) add(KeyCardPill.DISABLED)
    if (isNeverUsed) add(KeyCardPill.NEVER_USED)
}

/**
 * v1.0.18 (item 9): the "Never used" age — a key counts as never used
 * once it is 7+ days old with 0 usage.
 */
const val NEVER_USED_MIN_DAYS = 7

/**
 * v1.0.18 (item 9): true when the key was created 7+ days ago and has
 * used 0 bytes. Null creation time = no pill (the age is unknown);
 * null usage = no pill (the server reported nothing — unknown, not 0).
 */
fun isNeverUsed(
    createdAtEpochMs: Long?,
    trafficBytes: Long?,
    nowMs: Long = System.currentTimeMillis(),
): Boolean {
    val created = createdAtEpochMs ?: return false
    val used = trafficBytes ?: return false
    if (used != 0L) return false
    return daysBetween(created, nowMs) >= NEVER_USED_MIN_DAYS
}

/**
 * v1.0.18 (item 9): the usage-line suffix for a never-used key —
 * "7 days, no use" — null when the key is not never-used.
 */
fun neverUsedAgeText(
    createdAtEpochMs: Long?,
    trafficBytes: Long?,
    nowMs: Long = System.currentTimeMillis(),
): String? {
    if (!isNeverUsed(createdAtEpochMs, trafficBytes, nowMs)) return null
    val days = daysBetween(createdAtEpochMs!!, nowMs)
    return "$days days, no use"
}

/** v1.0.18 (item 9): how many rows of a server are never used — the server header count. */
fun neverUsedCount(rows: List<KeyRow>, nowMs: Long = System.currentTimeMillis()): Int =
    rows.count { isNeverUsed(it.createdAtEpochMs, it.trafficBytes, nowMs) }

/**
 * v1.0.14: what a MANUAL update check does with its result — shared
 * by Settings' 'Check for update' button and the About dialog's pill,
 * so both behave identically: a newer release with an APK opens the
 * Update dialog, a newer release with no APK opens the plain
 * no-asset message, up-to-date / offline / failed speak with a toast.
 */
sealed interface ManualUpdateAction {
    data class ShowUpdate(val release: AppUpdate.ReleaseInfo) : ManualUpdateAction
    data class ShowNoAsset(val release: AppUpdate.ReleaseInfo) : ManualUpdateAction
    /** Toast string resource id. */
    data class ShowToast(val resId: Int) : ManualUpdateAction
    data object Silent : ManualUpdateAction
}

/** v1.0.14: pure mapping for [ManualUpdateAction] — unit-tested. */
fun manualUpdateCheckAction(result: UpdateCheckResult): ManualUpdateAction = when (result) {
    is UpdateCheckResult.Available -> ManualUpdateAction.ShowUpdate(result.release)
    is UpdateCheckResult.NoAsset -> ManualUpdateAction.ShowNoAsset(result.release)
    UpdateCheckResult.UpToDate -> ManualUpdateAction.ShowToast(R.string.update_latest)
    UpdateCheckResult.Offline -> ManualUpdateAction.ShowToast(R.string.update_offline)
    UpdateCheckResult.Failed -> ManualUpdateAction.ShowToast(R.string.update_check_failed)
}

/** v1.0.15 (item 8): last-selected server id, in SharedPreferences "khp_prefs". */
const val PREFS_LAST_SELECTED_SERVER_ID = "last_selected_server_id"

/** v1.0.15 (item 13): last successful backup-send time, in "khp_prefs". */
const val PREFS_LAST_BACKUP_SENT_AT_MS = "last_backup_sent_at_ms"

/** v1.0.16 (item 9): Exp suffix in key names, in "khp_prefs" — true = show. */
const val PREFS_SHOW_EXP_SUFFIX = "show_exp_suffix"

/**
 * v1.0.16 (item 10): server tabs split the full width equally when
 * 2–4 servers are pinned; 1 pinned shows no tabs at all, 5+ keep the
 * fixed-size sideways-scrolling tabs. Pure, unit-tested.
 */
fun tabsUseEqualWidth(pinnedCount: Int): Boolean = pinnedCount in 2..4

/**
 * v1.0.18 (item 2): phone-style 12-hour time text — "11:30 AM",
 * "12:00 AM", "1:05 PM". Hour 0-23 + minute 0-59 in, clamped;
 * the hour shows without a leading zero (like the phone clock),
 * the minute zero-padded. Pure, unit-tested.
 */
fun formatBackupTime12Hour(hour: Int, minute: Int): String {
    val h = hour.coerceIn(0, 23)
    val m = minute.coerceIn(0, 59)
    val hour12 = when (val v = h % 12) {
        0 -> 12
        else -> v
    }
    val amPm = if (h < 12) "AM" else "PM"
    return String.format(java.util.Locale.US, "%d:%02d %s", hour12, m, amPm)
}

/**
 * v1.0.15 (item 8): restore the last-selected server ONLY if that
 * server still exists — a deleted server's id is forgotten (null), so
 * the app opens on All servers instead of a dead id. Pure, unit-tested.
 */
fun restoreSelectedServerId(storedId: String?, serverIds: Collection<String>): String? =
    if (storedId != null && serverIds.contains(storedId)) storedId else null

/**
 * v1.0.15 (item 13): 0 / absent in prefs means "never sent". Any
 * stored value <= 0 is treated the same. Pure, unit-tested.
 */
fun lastBackupSentAtFromStored(storedMs: Long): Long? =
    if (storedMs > 0L) storedMs else null

/** v1.0.9: GB is provided for Add key — a preset is selected (its GB
 *  counts) or a Custom GB over 0 was typed. Name-only + no GB must not
 *  create a key. */
fun hasGbForCreate(selectedPreset: KeyPreset?, customGbText: String): Boolean =
    selectedPreset != null || (customGbText.trim().toLongOrNull() ?: 0L) > 0L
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

/** v1.0.8: the outcome of one update check. */
sealed interface UpdateCheckResult {
    data class Available(val release: AppUpdate.ReleaseInfo) : UpdateCheckResult
    /** v1.0.13: a newer release exists, but its APK asset is not attached yet. */
    data class NoAsset(val release: AppUpdate.ReleaseInfo) : UpdateCheckResult
    data object UpToDate : UpdateCheckResult
    data object Offline : UpdateCheckResult
    data object Failed : UpdateCheckResult
}

/** v1.0.8: APK download state for the update dialog. Progress is 0..1, or null when the total is unknown. */
sealed interface UpdateDownloadState {
    data object Idle : UpdateDownloadState
    data class Downloading(val progress: Float?) : UpdateDownloadState
    data class Downloaded(val file: java.io.File) : UpdateDownloadState
    data object Failed : UpdateDownloadState
}

class MainViewModel(app: Application) : AndroidViewModel(app) {

    private val repo: OutlineRepository = (app as App).repository

    val servers: StateFlow<List<ServerEntity>> = repo.observeServers()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** All cached keys (for server badges and global search). */
    val allKeys: StateFlow<List<KeyEntity>> = repo.observeAllKeys()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _selectedServerId = MutableStateFlow<String?>(null)
    val selectedServerId: StateFlow<String?> = _selectedServerId.asStateFlow()

    /**
     * v1.0.15 (item 13): when the last backup was successfully SENT
     * (backupNow / the daily worker path through [backupNow] only —
     * a failed send never stamps it). Null = never sent. Persisted in
     * SharedPreferences "khp_prefs" under
     * [PREFS_LAST_BACKUP_SENT_AT_MS]; restored in [init].
     */
    private val _lastBackupSentAt = MutableStateFlow<Long?>(null)
    val lastBackupSentAt: StateFlow<Long?> = _lastBackupSentAt.asStateFlow()

    /**
     * v1.0.17 (item 4): when the last daily auto-backup run FAILED
     * (ms epoch; null = never failed). The Settings warning shows
     * when this is newer than [_lastBackupSentAt]. Written by the
     * worker and by [backupNow]; restored in [init].
     */
    private val _lastAutoBackupFailedAt = MutableStateFlow<Long?>(null)
    val lastAutoBackupFailedAt: StateFlow<Long?> = _lastAutoBackupFailedAt.asStateFlow()

    /**
     * v1.0.17 (item 4): re-read both backup-health stamps from
     * "khp_prefs" (the worker writes them while the app is open, so
     * Settings refreshes them on entry instead of trusting launch
     * time alone).
     */
    fun refreshBackupStatus() {
        val prefs = getApplication<Application>()
            .getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
        _lastBackupSentAt.value =
            lastBackupSentAtFromStored(prefs.getLong(PREFS_LAST_BACKUP_SENT_AT_MS, 0L))
        _lastAutoBackupFailedAt.value =
            lastBackupSentAtFromStored(prefs.getLong(PREFS_LAST_AUTO_BACKUP_FAILED_AT_MS, 0L))
    }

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

    /**
     * v1.0.16 (item 9): Exp dates in key names — ON (default) shows the
     * full `_Exp_D_M_YYYY` suffix, OFF plain names only. ONE toggle for
     * ALL servers, saved in SharedPreferences "khp_prefs". The
     * per-card "Exp dd/mm/yyyy" line is NOT affected — it stays visible
     * in both states.
     */
    private val _showExpSuffix = MutableStateFlow(true)
    val showExpSuffix: StateFlow<Boolean> = _showExpSuffix.asStateFlow()

    fun setShowExpSuffix(show: Boolean) {
        _showExpSuffix.value = show
        getApplication<Application>().getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
            .edit().putBoolean(PREFS_SHOW_EXP_SUFFIX, show).apply()
    }

    /** v1.0.3: whether the last refresh of the selected server reached it. */
    private val _serverReachable = MutableStateFlow<Boolean?>(null)
    val serverReachable: StateFlow<Boolean?> = _serverReachable.asStateFlow()

    /** v1.0.15 (item 11): reachability per server id — the single
     *  [serverReachable] above is the selected server only, but the
     *  All-servers list needs a dot per server. Updated by
     *  [refreshServer] / [refreshAll]; a server never checked yet is
     *  absent from the map and shows a grey dot. */
    private val _serverReachableById = MutableStateFlow<Map<String, Boolean>>(emptyMap())
    val serverReachableById: StateFlow<Map<String, Boolean>> = _serverReachableById.asStateFlow()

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

    /** v1.0.8: one move at a time (same guard shape as [_isCreatingKey]). */
    private val _isMovingKey = MutableStateFlow(false)
    val isMovingKey: StateFlow<Boolean> = _isMovingKey.asStateFlow()

    private val _lastCreatedKeyId = MutableStateFlow<String?>(null)
    val lastCreatedKeyId: StateFlow<String?> = _lastCreatedKeyId.asStateFlow()

    private val _toast = MutableSharedFlow<ToastMsg>()
    val toast: SharedFlow<ToastMsg> = _toast.asSharedFlow()

    /** Keys of the selected server, sorted per the chosen mode. */
    private val _keysForSelected = MutableStateFlow<List<KeyRow>>(emptyList())
    val keysForSelected: StateFlow<List<KeyRow>> = _keysForSelected.asStateFlow()

    /**
     * v1.0.14: LIVE sales — the ledger as a Room flow, so every total
     * derived from it (drawer subtitles, Daily Sales screen + dialog,
     * Credit dialog, day detail, main summary) updates the moment the
     * ledger changes — key created, credit paid, key deleted,
     * Don't-count toggled, key moved — on any open screen, with no
     * manual reload. [repo.observeAllSales] re-emits on every ledger
     * write; the screens' `remember(allSales)` derivations recompute
     * from each emission.
     *
     * This is the COUNTED view of the ledger: a sale flagged dontCount
     * is left out here (its row stays in Room — only the flag flips —
     * so untoggling restores it). [summarizeSales] applies the same
     * filter, so totals and rows can never disagree.
     */
    val allSales: StateFlow<List<SaleRecord>> = repo.observeAllSales()
        .map { sales -> sales.filter { !it.dontCount } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /**
     * v1.0.7: today's sales for the selected server (the today-only
     * summary) — live, derived from [allSales], so it follows the
     * selected server and every ledger change with no load call.
     */
    val salesToday: StateFlow<List<SaleRecord>> =
        combine(allSales, _selectedServerId) { sales, serverId ->
            if (serverId == null) emptyList()
            else salesForDay(
                sales.filter { it.serverId == serverId },
                dayStartMs(System.currentTimeMillis()),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    /** v1.0.7: live usage alerts (near limit / fast use), all servers. */
    private val _usageAlerts = MutableStateFlow<List<UsageAlert>>(emptyList())
    val usageAlerts: StateFlow<List<UsageAlert>> = _usageAlerts.asStateFlow()

    private val usageSnapshotStore by lazy { SharedPrefsUsageSnapshotStore(getApplication()) }

    /**
     * v1.0.16 (Phase 3, item 1): the leak detective's own baselines
     * (last refresh, 30-minute window) — a separate prefs file from
     * the 3-hour fast-use baselines above.
     */
    private val leakSnapshotStore by lazy {
        SharedPrefsUsageSnapshotStore(
            getApplication(),
            SharedPrefsUsageSnapshotStore.LEAK_PREFS_NAME,
        )
    }

    /** v1.0.16 (Phase 3): last-notified day per key + condition. */
    private val alertLastSentStore by lazy { SharedPrefsAlertLastSentStore(getApplication()) }

    /**
     * v1.0.16 (Phase 3, item 2): days of GB left per key
     * ("serverId/keyId" -> days) — ONLY keys at <= 7 days. The card
     * shows the red badge when its key is in this map.
     */
    private val _gbOutDaysByKey = MutableStateFlow<Map<String, Int>>(emptyMap())
    val gbOutDaysByKey: StateFlow<Map<String, Int>> = _gbOutDaysByKey.asStateFlow()

    /**
     * v1.0.16 (Phase 3, Settings): the three alert toggles — each
     * independent. Leak covers the usage-alert notifications as a
     * group (leak + near-limit + fast-use); GB-out covers the
     * prediction badges + their notifications; server-down covers
     * the 30-minute health worker.
     */
    private val _leakAlertsEnabled = MutableStateFlow(App.isLeakAlertsEnabled(app))
    val leakAlertsEnabled: StateFlow<Boolean> = _leakAlertsEnabled.asStateFlow()

    private val _gbPredictionEnabled = MutableStateFlow(App.isGbPredictionEnabled(app))
    val gbPredictionEnabled: StateFlow<Boolean> = _gbPredictionEnabled.asStateFlow()

    private val _serverDownAlertsEnabled = MutableStateFlow(App.isServerDownAlertsEnabled(app))
    val serverDownAlertsEnabled: StateFlow<Boolean> = _serverDownAlertsEnabled.asStateFlow()

    fun setLeakAlertsEnabled(enabled: Boolean) {
        _leakAlertsEnabled.value = enabled
        App.setLeakAlertsEnabled(getApplication(), enabled)
    }

    fun setGbPredictionEnabled(enabled: Boolean) {
        _gbPredictionEnabled.value = enabled
        App.setGbPredictionEnabled(getApplication(), enabled)
        if (!enabled) _gbOutDaysByKey.value = emptyMap()
    }

    fun setServerDownAlertsEnabled(enabled: Boolean) {
        _serverDownAlertsEnabled.value = enabled
        val application = getApplication<Application>()
        App.setServerDownAlertsEnabled(application, enabled)
        if (enabled) scheduleServerHealth(application) else cancelServerHealth(application)
    }

    /**
     * v1.0.14: no-op now — [salesToday] is derived live from the ledger
     * flow, so there is nothing to load. Kept so existing call sites
     * need no change.
     */
    fun loadSalesToday(serverId: String) {
        // Live: salesToday derives from repo.observeAllSales().
    }

    /**
     * v1.0.14: no-op now — [allSales] is the live ledger flow, so there
     * is nothing to load. Kept so existing call sites need no change.
     */
    fun loadAllSales() {
        // Live: allSales is repo.observeAllSales(), stateIn'd.
    }

    /**
     * v1.0.7: usage alerts, once per refresh. Reads the cached keys so it
     * also works when the refresh itself failed (offline).
     *
     * v1.0.16 (Phase 3): the leak detective + GB-out prediction ride
     * on the same refresh — no new polling loop, no new network call:
     * - Near-limit + 5 GB / 3 h fast-use: [checkAndRecordAlerts]
     *   (existing, reused).
     * - Leak (5 GB in 30 min): [checkLeaks] reads the previous
     *   refresh's baselines FIRST, then they are re-recorded — the
     *   leak delta is always "since the last refresh".
     * - GB-out: one usage sample per key per refresh (pruned past 14
     *   days); the daily rate over the samples gives days left, and
     *   <= 7 days lands in [_gbOutDaysByKey] for the card badge.
     * - Notifications: each firing condition notifies at most once
     *   per key per day ([notifyKeyAlerts]); the in-app warning row
     *   itself is NOT throttled.
     * All of it runs on Dispatchers.IO.
     */
    fun checkUsageAlerts(serverId: String? = null) {
        viewModelScope.launch {
            val app = getApplication<Application>() as App
            val servers = if (serverId != null) {
                listOfNotNull(app.db.serverDao().getById(serverId))
            } else {
                app.db.serverDao().getAll()
            }
            val rows = mutableListOf<UsageRow>()
            // v1.0.17 (item 3): expiring-soon alerts ride the same
            // refresh — the expiry is app-side, so no new network call.
            val expiringKeys = mutableListOf<ExpiringKey>()
            for (server in servers) {
                for (key in app.db.keyDao().getForServer(server.id)) {
                    rows += UsageRow(server.id, key.keyId, key.name, key.trafficBytes, key.dataLimitBytes)
                    expiringKeys += ExpiringKey(server.id, key.keyId, key.name, key.expiresAtEpochMs)
                }
            }
            val now = System.currentTimeMillis()
            val leakEnabled = _leakAlertsEnabled.value
            val gbEnabled = _gbPredictionEnabled.value
            withContext(Dispatchers.IO) {
                // Leak check FIRST — it reads the previous refresh's
                // baselines; re-recording happens right after.
                val leakSnapshots = rows.mapNotNull { row ->
                    leakSnapshotStore.get(row.serverId, row.keyId)
                        ?.let { usageSnapshotKey(row.serverId, row.keyId) to it }
                }.toMap()
                val leakAlerts = if (leakEnabled) checkLeaks(rows, leakSnapshots, now) else emptyList()
                recordLeakBaselines(rows, leakSnapshotStore, now)
                // The 3-hour fast-use baselines, for the jump sizes in
                // the notification bodies — read before the check below
                // replaces them.
                val usageSnapshots = rows.mapNotNull { row ->
                    usageSnapshotStore.get(row.serverId, row.keyId)
                        ?.let { usageSnapshotKey(row.serverId, row.keyId) to it }
                }.toMap()
                val alerts = checkAndRecordAlerts(rows, usageSnapshotStore, now) + leakAlerts
                _usageAlerts.value = alerts

                // GB-out prediction: record one sample per key, prune
                // old ones, then rate -> days left for every key with
                // a limit (one query for all recent samples).
                var predictions = emptyMap<String, Int>()
                if (gbEnabled) {
                    val samples = rows.mapNotNull { row ->
                        row.trafficBytes?.let {
                            UsageSampleEntity(row.serverId, row.keyId, now, it)
                        }
                    }
                    if (samples.isNotEmpty()) app.db.usageSampleDao().insertAll(samples)
                    app.db.usageSampleDao().deleteOlderThan(now - GB_PREDICTION_MAX_AGE_MS)
                    val recent = app.db.usageSampleDao()
                        .getSince(now - GB_PREDICTION_MAX_AGE_MS)
                        .groupBy { "${it.serverId}/${it.keyId}" }
                    val byKey = mutableMapOf<String, Int>()
                    for (row in rows) {
                        val limit = row.dataLimitBytes ?: continue
                        val traffic = row.trafficBytes ?: continue
                        val points = recent["${row.serverId}/${row.keyId}"]
                            ?.map { UsageSamplePoint(it.timestampMs, it.trafficBytes) }
                            ?: emptyList()
                        val days = predictDaysLeft(limit, traffic, points, now) ?: continue
                        if (isGbOutWarning(days)) byKey["${row.serverId}/${row.keyId}"] = days
                    }
                    predictions = byKey
                }
                _gbOutDaysByKey.value = predictions

                // Notifications, once per key per day per condition.
                notifyKeyAlerts(app, rows, alerts, leakSnapshots, usageSnapshots, predictions, leakEnabled, now, expiringKeys)
            }
        }
    }

    /**
     * v1.0.16 (Phase 3, item 1 + 2): build the notification list for
     * this refresh's firing conditions, keep only the ones not already
     * notified today, post them, and record today for them. The leak
     * toggle covers the usage-alert notifications as a group (leak +
     * near-limit + fast-use); GB-out notifications follow the
     * prediction toggle. Runs on Dispatchers.IO (caller).
     */
    private fun notifyKeyAlerts(
        app: App,
        rows: List<UsageRow>,
        alerts: List<UsageAlert>,
        leakSnapshots: Map<String, UsageSnapshot>,
        usageSnapshots: Map<String, UsageSnapshot>,
        predictions: Map<String, Int>,
        leakEnabled: Boolean,
        nowMs: Long,
        expiringKeys: List<ExpiringKey> = emptyList(),
    ) {
        val pending = mutableListOf<PendingAlert>()
        val rowsByKey = rows.associateBy { "${it.serverId}/${it.keyId}" }
        for (alert in alerts) {
            // The leak toggle covers the usage-alert notifications as
            // a group (leak + near-limit + fast-use); the in-app
            // warning row above is NOT gated — it always shows.
            if (!leakEnabled) continue
            val key = "${alert.serverId}/${alert.keyId}"
            when (alert.reason) {
                UsageAlertReason.NearLimit -> {
                    // Usage + limit come from the cached rows — the
                    // alert itself carries only ids + name.
                    val row = rowsByKey[key]
                    pending += PendingAlert(
                        alert.serverId, alert.keyId, alert.keyName, AlertKind.NearLimit,
                        arg1 = row?.trafficBytes?.let { UsageFormat.formatBytes(it) },
                        arg2 = row?.dataLimitBytes?.let { UsageFormat.formatBytes(it) },
                    )
                }
                UsageAlertReason.FastUse -> {
                    val prev = usageSnapshots[key]
                    val row = rowsByKey[key]
                    val jump = if (prev != null && row?.trafficBytes != null) {
                        row.trafficBytes!! - prev.trafficBytes
                    } else null
                    pending += PendingAlert(
                        alert.serverId, alert.keyId, alert.keyName, AlertKind.FastUse,
                        arg1 = jump?.let { UsageFormat.formatBytes(it) },
                    )
                }
                UsageAlertReason.Leak -> {
                    val prev = leakSnapshots[key]
                    val row = rowsByKey[key]
                    val jump = if (prev != null && row?.trafficBytes != null) {
                        row.trafficBytes!! - prev.trafficBytes
                    } else null
                    val minutes = if (prev != null) {
                        ((nowMs - prev.timestampMs) / 60_000L).toString()
                    } else null
                    pending += PendingAlert(
                        alert.serverId, alert.keyId, alert.keyName, AlertKind.Leak,
                        arg1 = jump?.let { UsageFormat.formatBytes(it) },
                        arg2 = minutes,
                    )
                }
            }
        }
        for ((key, days) in predictions) {
            val parts = key.split("/")
            if (parts.size != 2) continue
            val row = rowsByKey[key]
            pending += PendingAlert(
                parts[0], parts[1],
                row?.keyName ?: key,
                AlertKind.GbOut, arg1 = days.toString(),
            )
        }
        // v1.0.17 (item 3): expiring-soon — 3 days out, and again on
        // the expiry day. No toggle: the notification permission is
        // the only gate, and the once-per-key-per-day dedup below
        // keeps each event to a single notification.
        pending += expiringAlerts(expiringKeys, nowMs)
        if (pending.isEmpty()) return
        val todayStart = dayStartMs(nowMs)
        val due = filterAlertsDue(pending, alertLastSentStore.getAll(), todayStart)
        for (alert in due) postKeyAlertNotification(app, alert)
        if (due.isNotEmpty()) alertLastSentStore.recordAlerted(due, todayStart)
    }

    /** v1.0.16 (Phase 3, item 4): nudge the home-screen widget after a refresh or a sale. */
    private fun notifyWidgetChanged() {
        refreshKhpWidget(getApplication())
    }

    /**
     * v1.0.18 (item 6): a key was created / deleted / renewed / moved —
     * queue the batched backup-on-key-change send (2 minutes after the
     * last change). The worker re-checks the toggle; this is a no-op
     * when the feature is off. Runs on IO (encrypted-prefs load).
     */
    private fun notifyKeyChanged() {
        val app = getApplication<Application>()
        viewModelScope.launch {
            withContext(Dispatchers.IO) { requestKeyChangeBackup(app) }
        }
    }

    private var keysJob: kotlinx.coroutines.Job? = null

    init {
        // v1.0.15 (item 13): restore the last backup-send time (0/absent
        // = never sent).
        val prefs = app.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
        _lastBackupSentAt.value =
            lastBackupSentAtFromStored(prefs.getLong(PREFS_LAST_BACKUP_SENT_AT_MS, 0L))
        // v1.0.17 (item 4): restore the last auto-backup failure too.
        _lastAutoBackupFailedAt.value =
            lastBackupSentAtFromStored(prefs.getLong(PREFS_LAST_AUTO_BACKUP_FAILED_AT_MS, 0L))
        // v1.0.16 (item 9): restore the Exp toggle — absent = ON.
        _showExpSuffix.value = prefs.getBoolean(PREFS_SHOW_EXP_SUFFIX, true)
        // v1.0.15 (item 8): restore the last-selected server — but only
        // once the server list has loaded, and only if that server
        // still exists; an unknown id leaves All servers (null). The
        // first non-empty list is enough: a later server delete is
        // handled by deleteServer clearing the selection.
        viewModelScope.launch {
            val storedId = prefs.getString(PREFS_LAST_SELECTED_SERVER_ID, null)
            if (storedId != null) {
                val serverIds = servers.first { it.isNotEmpty() }.map { it.id }
                if (_selectedServerId.value == null) {
                    _selectedServerId.value = restoreSelectedServerId(storedId, serverIds)
                }
            }
        }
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
        // v1.0.15 (item 8): remember the last server so the app
        // re-opens on its key list; null (All servers) clears it.
        getApplication<Application>().getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
            .edit().apply {
                if (serverId == null) remove(PREFS_LAST_SELECTED_SERVER_ID)
                else putString(PREFS_LAST_SELECTED_SERVER_ID, serverId)
            }.apply()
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
            _serverReachableById.value = _serverReachableById.value + (serverId to result.isSuccess)
            // v1.0.16 (Phase 3, item 4): the widget reads this cached
            // reachability — never a live probe of its own.
            updateWidgetReachability(getApplication(), serverId, result.isSuccess)
            notifyWidgetChanged()
            if (result.isFailure) {
                // v1.0.17 (item 5): the exact reason, not a generic
                // failure — no internet / unreachable / wrong secret.
                _toast.emit(ToastMsg(refreshErrorRes(result.exceptionOrNull())))
            }
            checkUsageAlerts(serverId)
        }
    }

    /**
     * v1.0.17 (item 5): the refresh toast for a failure — the exact
     * cause mapped to its user-visible message ([classifyRefreshError]
     * + the shared [errorRes] table).
     */
    private fun refreshErrorRes(error: Throwable?): Int {
        val app = getApplication<Application>()
        return errorRes(classifyRefreshError(isOnline(app), error))
    }

    fun refreshAll() {
        viewModelScope.launch {
            _isRefreshing.value = true
            // v1.0.15 (item 11): refresh server-by-server (not
            // repo.refreshAll()) so each server's reachability lands
            // in the per-server map for the All-servers dots. Same
            // per-server refresh the repo does, same failure count.
            var failed = 0
            var firstFailure: Throwable? = null
            val reached = mutableMapOf<String, Boolean>()
            for (server in servers.value) {
                val result = repo.refreshServer(server.id)
                reached[server.id] = result.isSuccess
                updateWidgetReachability(getApplication(), server.id, result.isSuccess)
                if (result.isFailure) {
                    failed++
                    if (firstFailure == null) firstFailure = result.exceptionOrNull()
                }
            }
            _serverReachableById.value = reached
            _isRefreshing.value = false
            notifyWidgetChanged()
            // v1.0.17 (item 5): the first failure's exact reason.
            if (failed > 0) _toast.emit(ToastMsg(refreshErrorRes(firstFailure)))
            checkUsageAlerts()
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
        ApiError.NoInternet -> R.string.error_no_internet
        ApiError.Generic -> R.string.error_generic
    }

    /**
     * Create a key (v1.0.3). Plain create when all options are null; preset
     * and custom creates pass gb / expiry / credit / price. One tap at a
     * time — avoids duplicate names.
     *
     * v1.0.4: [name] is the name typed in Add key; blank falls back to the
     * auto name.
     *
     * v1.0.7: [termMonths] is the sold preset term (recorded on the sale);
     * [dontCount]/[isTelegram]/[isViber] are the Add-key boxes. [onCreated]
     * receives the new key's row (for Create &amp; Copy); [toastOnCreate]
     * lets the caller show its own feedback instead of the default toast.
     */
    fun createKey(
        gb: Long? = null,
        expiresAtEpochMs: Long? = null,
        isCredit: Boolean = false,
        priceKs: Long? = null,
        name: String? = null,
        termMonths: Int? = null,
        dontCount: Boolean = false,
        isTelegram: Boolean = false,
        isViber: Boolean = false,
        toastOnCreate: Boolean = true,
        onCreated: ((KeyRow?) -> Unit)? = null,
    ) {
        val serverId = _selectedServerId.value ?: return
        if (_isCreatingKey.value) return
        viewModelScope.launch {
            _isCreatingKey.value = true
            val newId = repo.createKey(
                serverId, gb, expiresAtEpochMs, isCredit, priceKs, name,
                termMonths = termMonths, dontCount = dontCount,
                isTelegram = isTelegram, isViber = isViber,
            )
            _isCreatingKey.value = false
            if (newId != null) {
                _lastCreatedKeyId.value = newId
                val app = getApplication<Application>() as App
                val entity = repo.getServerEntity(serverId)
                val key = app.db.keyDao().getForServer(serverId)
                    .firstOrNull { it.keyId == newId }
                val row = if (entity != null && key != null) repo.toKeyRow(entity, key)
                else _keysForSelected.value.firstOrNull { it.keyId == newId }
                if (toastOnCreate) {
                    val display = row?.let { SsLink.displayName(it.displayName, it.expiresAtEpochMs) }
                        ?: "Key $newId"
                    _toast.emit(ToastMsg(R.string.key_created, listOf(display)))
                }
                loadSalesToday(serverId)
                notifyWidgetChanged()
                // v1.0.18 (item 6): a key was created — queue the
                // batched backup send.
                notifyKeyChanged()
                onCreated?.invoke(row)
            } else {
                _toast.emit(ToastMsg(R.string.error_create_key))
            }
        }
    }

    /**
     * Tap a preset: v1.0.7 — the tap only SELECTS in the dialog; the
     * Create &amp; Copy button calls this. Expiry is night 12:00 of the
     * expiry date (see [ExpiryInput.presetExpiryEpochMs]), NOT the
     * v1.0.4 issue-time rule.
     */
    fun createKeyWithPreset(
        preset: KeyPreset,
        isCredit: Boolean = false,
        name: String? = null,
        dontCount: Boolean = false,
        isTelegram: Boolean = false,
        isViber: Boolean = false,
        toastOnCreate: Boolean = true,
        onCreated: ((KeyRow?) -> Unit)? = null,
    ) {
        createKey(
            gb = preset.gb,
            expiresAtEpochMs = ExpiryInput.presetExpiryEpochMs(preset.months),
            isCredit = isCredit,
            priceKs = preset.priceKs,
            name = name,
            termMonths = preset.months,
            dontCount = dontCount,
            isTelegram = isTelegram,
            isViber = isViber,
            toastOnCreate = toastOnCreate,
            onCreated = onCreated,
        )
    }

    /** v1.0.8: the display row for a key just created (or already existing) — for Create & Copy. */
    suspend fun keyRowFor(serverId: String, keyId: String): KeyRow? = repo.getKeyRow(serverId, keyId)

    /**
     * v1.0.16 (Phase 2, item 4): create many keys at once from a list
     * of names, one preset for all of them. [names] is the parsed list
     * ([parseBulkNames] — one name per line, blanks dropped); the
     * duplicate check runs here against the cached keys, so names
     * that already exist on this server are skipped and reported, not
     * created twice. Each name goes through the same single-key
     * [repo.createKey] path (cache insert, no reload per key); ONE
     * refresh of this server runs at the end, never one per key and
     * never an all-server reload. [onDone] gets the counts for the
     * end-of-run summary. The single-key [createKey] flow is
     * untouched; while a bulk run is in flight the single-create
     * guard ([_isCreatingKey]) blocks a concurrent single create.
     */
    fun createKeysBulk(
        preset: KeyPreset,
        names: List<String>,
        isCredit: Boolean = false,
        dontCount: Boolean = false,
        isTelegram: Boolean = false,
        isViber: Boolean = false,
        onDone: ((BulkCreateResult) -> Unit)? = null,
    ) {
        val serverId = _selectedServerId.value ?: return
        if (_isCreatingKey.value) return
        viewModelScope.launch {
            _isCreatingKey.value = true
            val app = getApplication<Application>() as App
            val cachedNames = app.db.keyDao().getForServer(serverId).map { it.name }
            val plan = planBulkCreate(names, cachedNames)
            var created = 0
            val failed = mutableListOf<String>()
            for (name in plan.toCreate) {
                val newId = repo.createKey(
                    serverId = serverId,
                    gb = preset.gb,
                    expiresAtEpochMs = ExpiryInput.presetExpiryEpochMs(preset.months),
                    isCredit = isCredit,
                    priceKs = preset.priceKs,
                    customName = name,
                    termMonths = preset.months,
                    dontCount = dontCount,
                    isTelegram = isTelegram,
                    isViber = isViber,
                )
                if (newId != null) created++ else failed += name
            }
            // ONE refresh at the end — reconciles the cache with the
            // server truth after all creates (the per-key creates
            // already inserted into the cache; this is the only reload).
            repo.refreshServer(serverId)
            _isCreatingKey.value = false
            // v1.0.18 (item 6): keys were created — one batched
            // backup send for the whole run, not one per key.
            if (created > 0) notifyKeyChanged()
            onDone?.invoke(BulkCreateResult(created, plan.skipped, failed))
        }
    }

    fun renameKey(serverId: String, keyId: String, name: String) {
        viewModelScope.launch {
            if (!repo.renameKey(serverId, keyId, name)) _toast.emit(ToastMsg(R.string.error_rename))
        }
    }

    /**
     * The Edit dialog's save: rename + limit on the server, meta locally.
     *
     * v1.0.7: [renewalPreset] != null means the user changed the plan —
     * a RENEWAL, not a plain edit: the key is extended IN PLACE (same
     * name/password/link), the GB limit is set FRESH (never added to the
     * remaining GB), expiry extends from the OLD expiry (or from today
     * when it already passed) via [ExpiryInput.renewalExpiryEpochMs],
     * and the renewal is recorded as a sale on today — unless it is an
     * unpaid credit renewal (then the sale lands on Paid, like any
     * credit key). A plain edit never records a sale.
     *
     * Mark-as-paid records the sale on the PAYMENT day (same as the
     * Family Panel rule) via [OutlineRepository.markKeyPaidAndRecordSale].
     */
    fun saveKeyEdit(
        serverId: String,
        row: KeyRow,
        name: String,
        gb: Long?,
        expiresAtEpochMs: Long?,
        priceKs: Long?,
        isCredit: Boolean,
        markPaid: Boolean,
        dontCount: Boolean = false,
        isTelegram: Boolean = false,
        isViber: Boolean = false,
        renewalPreset: KeyPreset? = null,
    ) {
        viewModelScope.launch {
            var ok = true
            if (name != row.name && !repo.renameKey(serverId, row.keyId, name)) ok = false
            // v1.0.7: the Don't-count / TG / VIBER flags live on the key row.
            updateKeyFlags(serverId, row.keyId, dontCount, isTelegram, isViber)
            if (renewalPreset != null) {
                // Fresh GB limit for the new term.
                if (!repo.setDataLimit(serverId, row.keyId, renewalPreset.gb)) ok = false
                val newExpiry = ExpiryInput.renewalExpiryEpochMs(
                    row.expiresAtEpochMs, renewalPreset.months, null,
                    System.currentTimeMillis(),
                )
                repo.updateKeyMeta(
                    serverId, row.keyId,
                    isCredit = isCredit,
                    priceKs = renewalPreset.priceKs,
                    paidAtEpochMs = if (markPaid) System.currentTimeMillis() else row.paidAtEpochMs,
                    expiresAtEpochMs = newExpiry,
                )
                // Unpaid credit renewal: no sale yet — it lands on Paid.
                if (!(isCredit && !markPaid)) {
                    repo.recordRenewal(
                        serverId, row.keyId,
                        termMonths = renewalPreset.months,
                        priceKs = renewalPreset.priceKs,
                    )
                }
            } else {
                val currentGb = row.dataLimitBytes?.let { it / 1_000_000_000L }
                if (gb != currentGb && !repo.setDataLimit(serverId, row.keyId, gb)) ok = false
                repo.updateKeyMeta(
                    serverId, row.keyId,
                    isCredit = isCredit,
                    priceKs = priceKs,
                    paidAtEpochMs = row.paidAtEpochMs,
                    expiresAtEpochMs = expiresAtEpochMs,
                )
                if (markPaid && row.paidAtEpochMs == null) {
                    // v1.0.10: pass the presets so the paid sale carries
                    // its term (price match) even for a key restored from
                    // a pre-v1.0.9 backup with no creation time.
                    repo.markKeyPaidAndRecordSale(serverId, row.keyId, _presets.value)
                }
            }
            loadSalesToday(serverId)
            // v1.0.18 (item 6): a renewal is a key change — queue the
            // batched backup send.
            if (ok && renewalPreset != null) notifyKeyChanged()
            if (!ok) {
                _toast.emit(ToastMsg(R.string.error_generic))
            } else if (renewalPreset != null) {
                _toast.emit(
                    ToastMsg(
                        R.string.key_renewed,
                        listOf(SsLink.displayName(name, row.expiresAtEpochMs)),
                    ),
                )
            }
            // v1.0.16 (Phase 3, item 4): a renewal / paid sale changes
            // today's widget totals.
            notifyWidgetChanged()
        }
    }

    /**
     * Persist the v1.0.7 Don't-count / TG / VIBER flags on a key row.
     * v1.0.14: the repository flips the flag on the key's sale rows too,
     * so the live totals drop (or return on untoggle) at once.
     */
    private suspend fun updateKeyFlags(
        serverId: String,
        keyId: String,
        dontCount: Boolean,
        isTelegram: Boolean,
        isViber: Boolean,
    ) {
        repo.updateKeyFlags(serverId, keyId, dontCount, isTelegram, isViber)
    }

    /**
     * Mark an unpaid credit key as paid — it counts as a sale on the
     * PAYMENT day from now on (v1.0.7, same as the Family Panel rule).
     */
    fun markKeyPaid(serverId: String, keyId: String) {
        viewModelScope.launch {
            // v1.0.10: pass the presets so the paid sale carries its term
            // (price match) even for a key restored from a pre-v1.0.9
            // backup with no creation time.
            repo.markKeyPaidAndRecordSale(serverId, keyId, _presets.value)
            loadSalesToday(serverId)
            // v1.0.9: the drawer totals line + unpaid-credit section read
            // all sales, so they refresh too when a credit is paid.
            loadAllSales()
            // v1.0.16 (Phase 3, item 4): a paid sale changes today's
            // widget totals.
            notifyWidgetChanged()
        }
    }

    /**
     * v1.0.13: flip a key on/off from the key menu. Disable = server
     * data limit 0 (the Outline API has no enable/disable endpoint);
     * enable = restore the remembered limit, or remove the limit when
     * the key had none. Local state + the limit live in
     * [OutlineRepository.setKeyDisabled]. Disabling is not a sale
     * change — no sales reload. The usage alerts refresh because a
     * disabled key's 0 limit would otherwise keep a stale near-limit
     * alert (the alert check itself skips limit-0 keys).
     */
    fun toggleKeyDisabled(row: KeyRow) {
        viewModelScope.launch {
            val disabling = !row.isDisabled
            if (repo.setKeyDisabled(row.serverId, row.keyId, disabling)) {
                _toast.emit(ToastMsg(if (disabling) R.string.key_disabled else R.string.key_enabled))
            } else {
                _toast.emit(ToastMsg(R.string.error_generic))
            }
            checkUsageAlerts(row.serverId)
        }
    }

    fun deleteKey(serverId: String, keyId: String) {
        viewModelScope.launch {
            val deleted = repo.deleteKey(serverId, keyId)
            if (deleted) {
                _toast.emit(ToastMsg(R.string.key_deleted))
                // v1.0.18 (item 6): a key was deleted — queue the
                // batched backup send.
                notifyKeyChanged()
            } else _toast.emit(ToastMsg(R.string.error_delete))
            // v1.0.16 (Phase 3, item 4): deleting a key undoes its sale
            // rows, so today's widget totals change.
            notifyWidgetChanged()
        }
    }

    /**
     * v1.0.12: delete several keys together — server delete + local
     * removal per key, ONE refresh after, no per-key reloads. The toast
     * reports how many were actually deleted.
     */
    fun deleteKeys(serverId: String, keyIds: List<String>) {
        if (keyIds.isEmpty()) return
        viewModelScope.launch {
            var deleted = 0
            for (keyId in keyIds) {
                if (repo.deleteKey(serverId, keyId)) deleted++
            }
            refreshServer(serverId)
            if (deleted > 0) {
                // v1.0.18 (item 6): keys were deleted — one batched
                // backup send for the whole run.
                notifyKeyChanged()
                _toast.emit(ToastMsg(R.string.selected_deleted, listOf(deleted)))
            }
            else _toast.emit(ToastMsg(R.string.error_delete))
        }
    }

    /**
     * v1.0.8: move a key to another server. One move at a time. On
     * success the list switches to the TARGET server (the key lives there
     * now). A failed create leaves the original untouched; a failed delete
     * means the key is on BOTH servers — the toast says so, and the user
     * can delete the old copy by hand. [onDone] runs for every outcome so
     * the picker can close.
     */
    fun moveKey(
        serverId: String,
        keyId: String,
        targetServerId: String,
        onDone: (MoveResult) -> Unit,
    ) {
        if (_isMovingKey.value) return
        viewModelScope.launch {
            _isMovingKey.value = true
            val result = repo.moveKey(serverId, keyId, targetServerId)
            _isMovingKey.value = false
            when (result) {
                is MoveResult.Success -> {
                    val target = repo.getServerEntity(targetServerId)
                    refreshServer(targetServerId)
                    refreshServer(serverId)
                    _selectedServerId.value = targetServerId
                    loadSalesToday(targetServerId)
                    // v1.0.18 (item 6): a key was moved — queue the
                    // batched backup send.
                    notifyKeyChanged()
                    _toast.emit(
                        ToastMsg(
                            R.string.key_moved,
                            listOf(target?.displayName?.ifBlank { target.serverName } ?: ""),
                        ),
                    )
                }
                is MoveResult.CreateFailed -> {
                    val res = when (result.reason) {
                        OutlineRepository.MoveFailure.NameExists -> R.string.error_move_exists
                        else -> R.string.error_move_failed
                    }
                    _toast.emit(ToastMsg(res))
                }
                is MoveResult.DeleteFailed -> {
                    _toast.emit(ToastMsg(R.string.error_move_both_servers))
                }
            }
            onDone(result)
        }
    }

    /**
     * v1.0.18 (item 7): the bulk-move run — null = no run in progress.
     * [failedKeyName] non-null = the run stopped on that key (the keys
     * already moved stay moved); [finished] = the run is over, success
     * or stop. The dialog reads this flow for the "12/23 moved"
     * progress.
     */
    data class MoveAllState(
        val moved: Int,
        val total: Int,
        val finished: Boolean,
        val failedKeyName: String? = null,
    )

    private val _moveAllState = MutableStateFlow<MoveAllState?>(null)
    val moveAllState: StateFlow<MoveAllState?> = _moveAllState.asStateFlow()

    /** v1.0.18 (item 7): move ALL keys of one server to another. One run at a time. */
    fun startMoveAllKeys(sourceServerId: String, targetServerId: String) {
        if (_moveAllState.value?.finished == false) return
        viewModelScope.launch {
            _moveAllState.value = MoveAllState(moved = 0, total = 0, finished = false)
            val outcome = repo.moveAllKeys(sourceServerId, targetServerId) { moved, total ->
                _moveAllState.value = MoveAllState(moved = moved, total = total, finished = false)
            }
            refreshServer(sourceServerId)
            refreshServer(targetServerId)
            // v1.0.18 (item 6): keys were moved — queue the batched
            // backup send.
            if (outcome.moved > 0) notifyKeyChanged()
            _moveAllState.value = MoveAllState(
                moved = outcome.moved, total = outcome.total,
                finished = true, failedKeyName = outcome.failedKeyName,
            )
            if (outcome.failedKeyName != null) {
                _toast.emit(ToastMsg(R.string.move_all_stopped_at, listOf(outcome.failedKeyName)))
            } else if (outcome.moved > 0) {
                _toast.emit(
                    ToastMsg(
                        if (outcome.moved == 1) R.string.move_all_done_one
                        else R.string.move_all_done_many,
                        listOf(outcome.moved),
                    ),
                )
            }
        }
    }

    /** v1.0.18 (item 7): clear the bulk-move state (dialog dismissed). */
    fun clearMoveAllState() {
        _moveAllState.value = null
    }

    /** v1.0.7: delete ONLY the expired keys of one server. Returns the count. */
    fun deleteExpiredKeys(serverId: String) {
        viewModelScope.launch {
            val app = getApplication<Application>() as App
            val now = System.currentTimeMillis()
            val expired = app.db.keyDao().getForServer(serverId)
                .filter { it.expiresAtEpochMs != null && it.expiresAtEpochMs < now }
            var deleted = 0
            for (key in expired) {
                if (repo.deleteKey(serverId, key.keyId)) deleted++
            }
            refreshServer(serverId)
            if (deleted > 0) {
                // v1.0.18 (item 6): expired keys were deleted — one
                // batched backup send for the whole run.
                notifyKeyChanged()
                _toast.emit(ToastMsg(R.string.expired_deleted, listOf(deleted)))
            }
            else _toast.emit(ToastMsg(R.string.no_expired_keys))
        }
    }

    /** v1.0.7: pin / unpin a server (pinned servers stay at the top). */
    fun togglePin(serverId: String) {
        viewModelScope.launch {
            val app = getApplication<Application>() as App
            val entity = app.db.serverDao().getById(serverId) ?: return@launch
            app.db.serverDao().upsert(entity.copy(pinned = !entity.pinned))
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
                val app = getApplication<Application>()
                val (servers, skipped) = repo.buildFullBackup()
                // v1.0.18 (item 3): lock the bot entries into the file
                // with the backup password (null = no password set).
                val secrets = runCatching {
                    encryptedBackupSecretsFor(loadAutoBackupSettings(app))
                }.getOrNull()
                val json = BackupCodec.exportFull(servers, secrets)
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
                        // v1.0.18 (item 3): the file may carry locked
                        // bot entries. Try the stored backup password
                        // first (same-device restore); when it does not
                        // unlock, the UI asks the user for the password.
                        file.backupSecrets?.let { encrypted ->
                            val app = getApplication<Application>()
                            val settings = runCatching {
                                loadAutoBackupSettings(app)
                            }.getOrNull()
                            val recovered = settings?.let {
                                decryptBackupSecrets(it.backupPassword, encrypted)
                            }
                            if (recovered != null) {
                                if (settings.sendTargets().isEmpty()) {
                                    saveAutoBackupSettings(app, settings.copy(entries = recovered))
                                }
                                _toast.emit(ToastMsg(R.string.backup_bots_restored))
                            } else {
                                _pendingBackupSecrets.value = encrypted
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                _toast.emit(ToastMsg(R.string.backup_import_failed))
            }
        }
    }

    /** v1.0.7: export ONE server's backup (per-server file, v2 JSON). */
    fun exportSingleServer(uri: Uri, serverId: String) {
        viewModelScope.launch {
            try {
                val app = getApplication<Application>()
                // v1.0.18 (item 3): lock the bot entries into the file
                // with the backup password (null = no password set).
                val secrets = runCatching {
                    encryptedBackupSecretsFor(loadAutoBackupSettings(app))
                }.getOrNull()
                val json = repo.exportSingleServerBackup(serverId, secrets)
                if (json == null) {
                    _toast.emit(ToastMsg(R.string.backup_import_failed))
                    return@launch
                }
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                _toast.emit(ToastMsg(R.string.backup_exported))
            } catch (e: Exception) {
                _toast.emit(ToastMsg(R.string.backup_import_failed))
            }
        }
    }

    /** v1.0.7: import a one-server backup file INTO the chosen server. */
    fun importSingleServer(uri: Uri, serverId: String) {
        viewModelScope.launch {
            try {
                val text = getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                    input.readBytes().toString(Charsets.UTF_8)
                } ?: run {
                    _toast.emit(ToastMsg(R.string.backup_import_failed))
                    return@launch
                }
                val report = repo.importSingleServerBackup(text, serverId)
                if (report == null) {
                    _toast.emit(ToastMsg(R.string.backup_import_failed))
                    return@launch
                }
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
                refreshServer(serverId)
            } catch (e: Exception) {
                _toast.emit(ToastMsg(R.string.backup_import_failed))
            }
        }
    }

    /**
     * v1.0.18 (item 3): a restored file's locked bot entries that the
     * stored backup password could not unlock — the UI shows the
     * password dialog while this is non-null. Null = nothing pending.
     */
    private val _pendingBackupSecrets = MutableStateFlow<BackupSecrets.Encrypted?>(null)
    val pendingBackupSecrets: StateFlow<BackupSecrets.Encrypted?> = _pendingBackupSecrets.asStateFlow()

    /** v1.0.18 (item 3): dismiss the backup-password dialog without unlocking. */
    fun clearPendingBackupSecrets() {
        _pendingBackupSecrets.value = null
    }

    /**
     * v1.0.18 (item 3): unlock the pending backup secrets with the
     * password the user typed. On success the bot entries are saved
     * (only when nothing complete is configured yet — never clobber
     * existing bots) and the password is stored for future exports;
     * [onResult] gets true. A wrong password gets false (the dialog
     * shows the error and stays open). PBKDF2 runs off the main thread.
     */
    fun unlockBackupSecrets(password: String, onResult: (Boolean) -> Unit) {
        val encrypted = _pendingBackupSecrets.value ?: run {
            onResult(false)
            return
        }
        viewModelScope.launch {
            val entries = withContext(Dispatchers.Default) {
                decryptBackupSecrets(password, encrypted)
            }
            if (entries == null) {
                onResult(false)
                return@launch
            }
            val app = getApplication<Application>()
            val settings = runCatching { loadAutoBackupSettings(app) }.getOrNull()
            if (settings != null) {
                val next = if (settings.sendTargets().isEmpty()) {
                    settings.copy(entries = entries, backupPassword = password)
                } else {
                    settings.copy(backupPassword = password)
                }
                saveAutoBackupSettings(app, next)
            }
            _pendingBackupSecrets.value = null
            _toast.emit(ToastMsg(R.string.backup_bots_restored))
            onResult(true)
        }
    }

    /**
     * v1.0.7: 'Backup now' — send every server's backup file to Telegram
     * immediately, using the same per-server export + send core as the
     * daily worker. v1.0.12: one combined all-servers file is sent last,
     * same as the daily worker. The bot token / chat IDs come from the
     * user's own Settings entries — never hardcoded, never prefilled.
     */
    fun backupNow() {
        viewModelScope.launch {
            val app = getApplication<Application>()
            val settings: AutoBackupSettings = try {
                loadAutoBackupSettings(app)
            } catch (e: Exception) {
                _toast.emit(ToastMsg(R.string.auto_backup_failed))
                return@launch
            }
            if (settings.botToken.isBlank() || settings.targetChats().isEmpty()) {
                _toast.emit(ToastMsg(R.string.auto_backup_no_config))
                return@launch
            }
            // v1.0.12: one build for the whole run (per-server files +
            // combined all-servers file last), sharing one run timestamp
            // — same core as the daily worker ([sendAllServerBackups]).
            // The toast still counts SERVERS sent, not files.
            val sentServers = try {
                withContext(Dispatchers.IO) {
                    val fullServers = repo.buildFullBackup().first
                    val runTimestamp = System.currentTimeMillis()
                    val outcomes = sendAllServerBackups(
                        fullServers, settings, runTimestamp,
                        backupSecrets = encryptedBackupSecretsFor(settings),
                    )
                    outcomes.count {
                        it.serverName != COMBINED_BACKUP_SERVER_NAME && it.sentToChats > 0
                    }
                }
            } catch (e: Exception) {
                0
            }
            if (sentServers > 0) {
                // v1.0.15 (item 13): a successful send stamps the time —
                // a failed send (0 servers) never does.
                val now = System.currentTimeMillis()
                _lastBackupSentAt.value = now
                _lastAutoBackupFailedAt.value = null
                app.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
                    .edit()
                    .putLong(PREFS_LAST_BACKUP_SENT_AT_MS, now)
                    .remove(PREFS_LAST_AUTO_BACKUP_FAILED_AT_MS)
                    .apply()
                _toast.emit(ToastMsg(R.string.auto_backup_sent, listOf(sentServers)))
            } else {
                // v1.0.17 (item 4): a failed manual send counts as a
                // failed send for the Settings health warning too.
                val now = System.currentTimeMillis()
                _lastAutoBackupFailedAt.value = now
                app.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
                    .edit().putLong(PREFS_LAST_AUTO_BACKUP_FAILED_AT_MS, now).apply()
                _toast.emit(ToastMsg(R.string.auto_backup_failed))
            }
        }
    }

    // ------------------------------------------------------- in-app update ---

    /** v1.0.8: APK download state, observed by the update dialog. */
    private val _updateDownloadState = MutableStateFlow<UpdateDownloadState>(UpdateDownloadState.Idle)
    val updateDownloadState: StateFlow<UpdateDownloadState> = _updateDownloadState.asStateFlow()

    /**
     * v1.0.13: the newest downloadable release, for the persistent update
     * banner on the key screen. Set by [checkForUpdate] whenever it finds
     * one; cleared never — a newer check replaces it, and a fresh launch
     * re-checks anyway.
     */
    private val _availableUpdate = MutableStateFlow<AppUpdate.ReleaseInfo?>(null)
    val availableUpdate: StateFlow<AppUpdate.ReleaseInfo?> = _availableUpdate.asStateFlow()

    /**
     * v1.0.13: the banner's ✕ dismiss — in-memory only, so it hides the
     * banner until the next launch (the every-launch check then shows it
     * again if the update is still pending).
     */
    private val _updateBannerDismissed = MutableStateFlow(false)
    val updateBannerDismissed: StateFlow<Boolean> = _updateBannerDismissed.asStateFlow()

    /** v1.0.13: record a downloadable update and re-show its banner. */
    fun setAvailableUpdate(release: AppUpdate.ReleaseInfo) {
        _availableUpdate.value = release
        _updateBannerDismissed.value = false
    }

    /** v1.0.13: hide the banner until the next launch. */
    fun dismissUpdateBanner() {
        _updateBannerDismissed.value = true
    }

    /**
     * v1.0.18 (item 4): the installed app's signing-certificate
     * SHA-256, read once from PackageManager and cached — the update
     * dialog compares it against the release certificate. Null when
     * unreadable (never warns on unknown).
     */
    val installedCertSha256: String? by lazy {
        ApkSignature.installedCertSha256(getApplication())
    }

    /**
     * v1.0.18 (item 4): TRUE when the installed app was signed with a
     * different certificate than the releases — the update cannot
     * install over it, so the dialog must warn BEFORE downloading.
     */
    fun updateNeedsMigrationWarning(): Boolean =
        AppUpdate.needsMigrationWarning(installedCertSha256)

    /**
     * v1.0.8, throttle REMOVED v1.0.13: check GitHub for a newer release
     * on EVERY launch — the old once-a-day gate (last-check epoch in
     * SharedPreferences) is gone, so a release published after the last
     * check is seen at the very next launch. A manual check behaves the
     * same, except it may speak (Offline / Failed / UpToDate); automatic
     * checks stay silent unless a newer version exists. A newer release
     * with no APK asset is [UpdateCheckResult.NoAsset], never Failed.
     * Offline: no-op — silent for automatic checks, [UpdateCheckResult.Offline]
     * for manual ones (manual checks may speak; automatic ones never do).
     * [onResult] runs on the main thread. The installed version comes from
     * PackageManager, never BuildConfig.
     */
    fun checkForUpdate(manual: Boolean, onResult: (UpdateCheckResult) -> Unit) {
        viewModelScope.launch {
            val app = getApplication<Application>()
            if (!isOnline(app)) {
                if (manual) onResult(UpdateCheckResult.Offline)
                return@launch
            }
            val release = withContext(Dispatchers.IO) { UpdateChecker().fetchLatest() }
            if (release == null) {
                if (manual) onResult(UpdateCheckResult.Failed)
                return@launch
            }
            val installed = installedVersion(app)
            if (installed == null) {
                if (manual) onResult(UpdateCheckResult.Failed)
                return@launch
            }
            when (val decision = AppUpdate.decideUpdate(installed.first, installed.second, release)) {
                is AppUpdate.UpdateDecision.Available -> {
                    setAvailableUpdate(decision.release)
                    onResult(UpdateCheckResult.Available(decision.release))
                }
                is AppUpdate.UpdateDecision.NoAsset ->
                    onResult(UpdateCheckResult.NoAsset(decision.release))
                AppUpdate.UpdateDecision.UpToDate ->
                    if (manual) onResult(UpdateCheckResult.UpToDate)
            }
        }
    }

    /**
     * v1.0.8: download the release APK to cacheDir/update/. The Activity
     * observes [updateDownloadState] and fires the system install prompt
     * when it becomes [UpdateDownloadState.Downloaded] — the ViewModel
     * never starts an activity itself. v1.0.13: a release with no APK
     * asset ([AppUpdate.ReleaseInfo.apkUrl] null) cannot download — the
     * call is a no-op; the NoAsset dialog has no Update button, so this
     * is only a safety net.
     */
    fun downloadUpdate(release: AppUpdate.ReleaseInfo) {
        val apkUrl = release.apkUrl ?: return
        if (_updateDownloadState.value is UpdateDownloadState.Downloading) return
        viewModelScope.launch {
            val app = getApplication<Application>()
            _updateDownloadState.value = UpdateDownloadState.Downloading(null)
            val destDir = java.io.File(app.cacheDir, "update")
            val file = withContext(Dispatchers.IO) {
                UpdateChecker().downloadApk(apkUrl, destDir, release.tag) { downloaded, total ->
                    val progress = if (total > 0) {
                        (downloaded.toFloat() / total).coerceIn(0f, 1f)
                    } else {
                        null
                    }
                    _updateDownloadState.value = UpdateDownloadState.Downloading(progress)
                }
            }
            _updateDownloadState.value = if (file != null) {
                UpdateDownloadState.Downloaded(file)
            } else {
                UpdateDownloadState.Failed
            }
        }
    }

    /** v1.0.8: back to idle after the install prompt fired or the dialog closed. */
    fun resetUpdateDownload() {
        _updateDownloadState.value = UpdateDownloadState.Idle
    }

    private fun isOnline(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    /** Installed (versionCode, versionName) from PackageManager. */
    private fun installedVersion(context: Context): Pair<Int, String>? {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0),
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            PackageInfoCompat.getLongVersionCode(info).toInt() to (info.versionName ?: "")
        } catch (e: Exception) {
            null
        }
    }
}
