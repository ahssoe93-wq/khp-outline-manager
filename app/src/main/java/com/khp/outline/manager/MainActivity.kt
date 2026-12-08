package com.khp.outline.manager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.data.loadAutoBackupSettings
import com.khp.outline.manager.data.saveAutoBackupSettings
import com.khp.outline.manager.data.buildInstallIntent
import com.khp.outline.manager.domain.AppUpdate
import com.khp.outline.manager.domain.AutoName
import com.khp.outline.manager.domain.ExpiryInput
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.MoveKey
import com.khp.outline.manager.domain.MultiCreate
import com.khp.outline.manager.domain.PinLock
import com.khp.outline.manager.domain.ServerCreateResult
import com.khp.outline.manager.domain.SsLink
import com.khp.outline.manager.domain.UsageAlertReason
import com.khp.outline.manager.domain.UsageFormat
import com.khp.outline.manager.domain.closedDays
import com.khp.outline.manager.domain.dayStartMs
import com.khp.outline.manager.domain.daysBetween
import com.khp.outline.manager.domain.formatDayLabel
import com.khp.outline.manager.domain.formatMonthLabel
import com.khp.outline.manager.domain.isToday
import com.khp.outline.manager.domain.lastValidDayMs
import com.khp.outline.manager.domain.saleRows
import com.khp.outline.manager.domain.salesForDay
import com.khp.outline.manager.domain.salesForMonth
import com.khp.outline.manager.domain.summarizeMultiCreate
import com.khp.outline.manager.domain.summarizeSales
import com.khp.outline.manager.repository.KeyRow
import com.khp.outline.manager.ui.KhpColors
import com.khp.outline.manager.ui.KhpTheme
import com.khp.outline.manager.ui.QrCode
import com.khp.outline.manager.worker.cancelAutoBackup
import com.khp.outline.manager.worker.scheduleAutoBackup
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // v1.0.3: dark / light mode, persisted in khp_prefs (default dark).
            var dark by remember { mutableStateOf(App.isDarkMode(application)) }
            // v1.0.4: App Lock (PIN) — ask once per launch before showing keys.
            var unlocked by remember { mutableStateOf(!App.isAppLockEnabled(application)) }
            KhpTheme(dark = dark) {
                if (unlocked) {
                    AppNav(
                        vm = vm,
                        darkMode = dark,
                        onToggleDarkMode = {
                            dark = it
                            App.setDarkMode(application, it)
                        },
                    )
                } else {
                    LockScreen(onUnlock = { unlocked = true })
                }
            }
        }
    }
}

/** v1.0.4 App Lock: PIN gate shown on launch when the lock is enabled. */
@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = stringResource(R.string.unlock_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        OutlinedTextField(
            value = pin,
            onValueChange = {
                val digits = it.filter { c -> c.isDigit() }.take(4)
                pin = digits
                error = false
                if (digits.length == 4) {
                    val hash = app.secureStore.getPinHash()
                    if (hash != null && PinLock.verifyPin(digits, hash)) {
                        onUnlock()
                    } else {
                        error = true
                        pin = ""
                    }
                }
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.pin_label)) },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true,
            isError = error,
        )
        if (error) {
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.wrong_pin), color = KhpColors.Red, fontSize = 14.sp)
        }
    }
}

private sealed interface Dialog {
    data object None : Dialog
    data object AddServer : Dialog
    data object AddKey : Dialog
    /** v1.0.7: Edit carries the key's Don't-count / TG / VIBER flags. */
    data class EditKey(
        val row: KeyRow,
        val dontCount: Boolean = false,
        val isTelegram: Boolean = false,
        val isViber: Boolean = false,
    ) : Dialog
    data class DeleteKey(val row: KeyRow) : Dialog
    data class DeleteServer(val serverId: String) : Dialog
    data class EditServer(val serverId: String) : Dialog
    data object ServerSettings : Dialog
    data class RenameServer(val serverId: String) : Dialog
    data object PresetEditor : Dialog
    data object About : Dialog
    /** v1.0.7: centered server long-press menu (Copy API URL / Edit / …). */
    data class ServerMenu(val serverId: String) : Dialog
    /** v1.0.7: per-server Backup & restore dialog. */
    data class ServerBackup(val serverId: String) : Dialog
    /** v1.0.7: QR code dialog for one key. */
    data class QrKey(val row: KeyRow) : Dialog
    /** v1.0.8: Change server picker for one key. */
    data class ChangeServer(val row: KeyRow) : Dialog
    /** v1.0.8: in-app update prompt for a newer release. */
    data class UpdateAvailable(val release: AppUpdate.ReleaseInfo) : Dialog
    /** v1.0.7: bulk delete of expired keys (count shown first). */
    data class DeleteExpired(val serverId: String, val count: Int) : Dialog
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppNav(vm: MainViewModel, darkMode: Boolean, onToggleDarkMode: (Boolean) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val selectedServerId by vm.selectedServerId.collectAsState()
    val servers by vm.servers.collectAsState()
    val allKeys by vm.allKeys.collectAsState()
    val presets by vm.presets.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    // v1.0.7: Daily Sales + Expiring soon are top-level screens from the drawer.
    var showDailySales by remember { mutableStateOf(false) }
    var showExpiringSoon by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<Dialog>(Dialog.None) }
    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
    val closeDrawer: () -> Unit = { scope.launch { drawerState.close() } }

    // v1.0.4: the phone Back button navigates inside the app first — dialog,
    // drawer, daily sales / expiring, settings, then back to All servers.
    // It exits only at the root.
    val backBlocked = dialog != Dialog.None || drawerState.isOpen || showSettings ||
        showDailySales || showExpiringSoon || selectedServerId != null
    BackHandler(enabled = backBlocked) {
        when {
            dialog != Dialog.None -> dialog = Dialog.None
            drawerState.isOpen -> closeDrawer()
            showExpiringSoon -> showExpiringSoon = false
            showDailySales -> showDailySales = false
            showSettings -> showSettings = false
            selectedServerId != null -> vm.selectServer(null)
        }
    }

    // Toasts from the ViewModel (already-resolved string resource ids).
    LaunchedEffect(Unit) {
        vm.toast.collect { msg ->
            val text = if (msg.args.isEmpty()) context.getString(msg.resId)
            else context.getString(msg.resId, *msg.args.toTypedArray())
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    // v1.0.8: automatic update check — once per launch, throttled to once
    // a day by the ViewModel; silent unless a newer version is found, and
    // it never interrupts an open dialog.
    LaunchedEffect(Unit) {
        vm.checkForUpdate(manual = false) { result ->
            if (result is UpdateCheckResult.Available && dialog == Dialog.None) {
                dialog = Dialog.UpdateAvailable(result.release)
            }
        }
    }

    // v1.0.8: when the APK finishes downloading, fire the system install
    // prompt from the Activity (the ViewModel never starts activities)
    // and dismiss the update dialog.
    val downloadState by vm.updateDownloadState.collectAsState()
    LaunchedEffect(downloadState) {
        val state = downloadState
        if (state is UpdateDownloadState.Downloaded) {
            runCatching { context.startActivity(buildInstallIntent(context, state.file)) }
            vm.resetUpdateDownload()
            if (dialog is Dialog.UpdateAvailable) dialog = Dialog.None
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) vm.exportBackup(uri) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) vm.importBackup(uri) }
    // v1.0.7: per-server backup — the target server is remembered while the
    // system file picker is open.
    var pendingSingleExportServerId by remember { mutableStateOf<String?>(null) }
    var pendingSingleImportServerId by remember { mutableStateOf<String?>(null) }
    val singleExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        val serverId = pendingSingleExportServerId
        pendingSingleExportServerId = null
        if (uri != null && serverId != null) vm.exportSingleServer(uri, serverId)
    }
    val singleImportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val serverId = pendingSingleImportServerId
        pendingSingleImportServerId = null
        if (uri != null && serverId != null) vm.importSingleServer(uri, serverId)
    }

    // Shared key actions (used by the key list and the global search list).
    // v1.0.7: Copy copies the TAGGED link — #Name_Exp_D_M_YYYY.
    val onCopyKey: (KeyRow) -> Unit = { row ->
        copyText(context, SsLink.taggedShareUrl(row.shareUrl, row.displayName, row.expiresAtEpochMs))
        Toast.makeText(context, context.getString(R.string.copied_link), Toast.LENGTH_SHORT).show()
    }
    val onEditKey: (KeyRow) -> Unit = { row ->
        val entity = allKeys.firstOrNull { it.serverId == row.serverId && it.keyId == row.keyId }
        dialog = Dialog.EditKey(
            row,
            dontCount = entity?.dontCount ?: false,
            isTelegram = entity?.isTelegram ?: false,
            isViber = entity?.isViber ?: false,
        )
    }
    val onDeleteKey: (KeyRow) -> Unit = { row -> dialog = Dialog.DeleteKey(row) }
    val onQrKey: (KeyRow) -> Unit = { row -> dialog = Dialog.QrKey(row) }
    val onChangeServer: (KeyRow) -> Unit = { row -> dialog = Dialog.ChangeServer(row) }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            DrawerContent(
                servers = servers,
                allKeys = allKeys,
                selectedServerId = selectedServerId,
                onSelectServer = { vm.selectServer(it); closeDrawer() },
                onAddServer = { closeDrawer(); dialog = Dialog.AddServer },
                onAllServers = { vm.selectServer(null); closeDrawer() },
                onDailySales = { closeDrawer(); showDailySales = true },
                onExpiringSoon = { closeDrawer(); showExpiringSoon = true },
                onAbout = { closeDrawer(); dialog = Dialog.About },
                onServerMenu = { dialog = Dialog.ServerMenu(it) },
            )
        },
    ) {
        when {
            showSettings -> SettingsScreen(
                vm = vm,
                onBack = { showSettings = false },
                onExport = {
                    val name = "khp-outline-backup-" +
                        SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".json"
                    exportLauncher.launch(name)
                },
                onImport = { importLauncher.launch(arrayOf("application/json")) },
                darkMode = darkMode,
                onToggleDarkMode = onToggleDarkMode,
                presets = presets,
                onEditPresets = { dialog = Dialog.PresetEditor },
                hideExpired = vm.hideExpired.collectAsState().value,
                onToggleHideExpired = { vm.setHideExpired(it) },
                onUpdateAvailable = { release -> dialog = Dialog.UpdateAvailable(release) },
            )
            showDailySales -> DailySalesScreen(
                vm = vm,
                onBack = { showDailySales = false },
            )
            showExpiringSoon -> ExpiringSoonScreen(
                vm = vm,
                onBack = { showExpiringSoon = false },
            )
            selectedServerId == null -> ServersScreen(
                vm = vm,
                onOpenDrawer = openDrawer,
                onOpenServer = { vm.selectServer(it) },
                onOpenSettings = { showSettings = true },
                onAddServer = { dialog = Dialog.AddServer },
                onCopyKey = onCopyKey,
                onEditKey = onEditKey,
                onDeleteKey = onDeleteKey,
                onQrKey = onQrKey,
                onChangeServer = onChangeServer,
            )
            else -> {
                val serverId = selectedServerId!!
                KeysScreen(
                    vm = vm,
                    serverId = serverId,
                    onOpenDrawer = openDrawer,
                    onAddKey = { dialog = Dialog.AddKey },
                    onDeleteServer = { dialog = Dialog.DeleteServer(serverId) },
                    onServerSettings = { dialog = Dialog.ServerSettings },
                    onRenameServer = { dialog = Dialog.RenameServer(serverId) },
                    onCopyKey = onCopyKey,
                    onEditKey = onEditKey,
                    onDeleteKey = onDeleteKey,
                    onQrKey = onQrKey,
                    onChangeServer = onChangeServer,
                    onDeleteExpired = { count -> dialog = Dialog.DeleteExpired(serverId, count) },
                )
            }
        }
    }

    // ---- dialogs ----
    when (val d = dialog) {
        Dialog.AddServer -> AddServerDialog(
            vm = vm,
            onDismiss = { dialog = Dialog.None },
        )
        Dialog.AddKey -> AddKeyDialog(
            vm = vm,
            onDismiss = { dialog = Dialog.None },
            onEditPresets = { dialog = Dialog.PresetEditor },
        )
        is Dialog.EditKey -> EditKeyDialog(
            row = d.row,
            presets = presets,
            dontCount = d.dontCount,
            isTelegram = d.isTelegram,
            isViber = d.isViber,
            onDismiss = { dialog = Dialog.None },
            onSave = { name, gb, expiresAt, priceKs, isCredit, markPaid, dc, tg, vb, renewalPreset ->
                vm.saveKeyEdit(
                    d.row.serverId, d.row, name, gb, expiresAt, priceKs, isCredit, markPaid,
                    dontCount = dc, isTelegram = tg, isViber = vb, renewalPreset = renewalPreset,
                )
                dialog = Dialog.None
            },
        )
        is Dialog.DeleteKey -> ConfirmDialog(
            titleRes = R.string.delete_key,
            bodyRes = R.string.delete_key_confirm,
            confirmRes = R.string.delete,
            onDismiss = { dialog = Dialog.None },
            onConfirm = { vm.deleteKey(d.row.serverId, d.row.keyId); dialog = Dialog.None },
        )
        is Dialog.DeleteServer -> ConfirmDialog(
            titleRes = R.string.delete_server,
            bodyRes = R.string.delete_server_confirm,
            confirmRes = R.string.delete,
            onDismiss = { dialog = Dialog.None },
            onConfirm = { vm.deleteServer(d.serverId); dialog = Dialog.None },
        )
        is Dialog.EditServer -> EditServerDialog(
            vm = vm,
            serverId = d.serverId,
            onDismiss = { dialog = Dialog.None },
        )
        Dialog.ServerSettings -> {
            val serverId = selectedServerId
            if (serverId != null) ServerSettingsDialog(
                vm = vm,
                serverId = serverId,
                onDismiss = { dialog = Dialog.None },
            ) else dialog = Dialog.None
        }
        is Dialog.RenameServer -> RenameServerDialog(
            vm = vm,
            serverId = d.serverId,
            onDismiss = { dialog = Dialog.None },
        )
        Dialog.PresetEditor -> PresetEditorDialog(
            vm = vm,
            onDismiss = { dialog = Dialog.None },
        )
        Dialog.About -> AboutDialog(onDismiss = { dialog = Dialog.None })
        is Dialog.ServerMenu -> {
            val server = servers.firstOrNull { it.id == d.serverId }
            if (server != null) ServerMenuDialog(
                server = server,
                onDismiss = { dialog = Dialog.None },
                onCopyApiUrl = {
                    dialog = Dialog.None
                    scope.launch {
                        val url = vm.getServerApiUrl(d.serverId)
                        if (url != null) {
                            copyText(context, url)
                            Toast.makeText(context, context.getString(R.string.api_url_copied), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                onEditServer = { dialog = Dialog.EditServer(d.serverId) },
                onRenameServer = { dialog = Dialog.RenameServer(d.serverId) },
                onTogglePin = { vm.togglePin(d.serverId); dialog = Dialog.None },
                onServerBackup = { dialog = Dialog.ServerBackup(d.serverId) },
                onDeleteServer = { dialog = Dialog.DeleteServer(d.serverId) },
            ) else dialog = Dialog.None
        }
        is Dialog.ServerBackup -> {
            val server = servers.firstOrNull { it.id == d.serverId }
            if (server != null) ServerBackupDialog(
                server = server,
                onDismiss = { dialog = Dialog.None },
                onExport = {
                    dialog = Dialog.None
                    pendingSingleExportServerId = d.serverId
                    singleExportLauncher.launch(
                        BackupCodec.backupFileName(server.displayName, System.currentTimeMillis()),
                    )
                },
                onImport = {
                    dialog = Dialog.None
                    pendingSingleImportServerId = d.serverId
                    singleImportLauncher.launch(arrayOf("application/json"))
                },
            ) else dialog = Dialog.None
        }
        is Dialog.QrKey -> QrCodeDialog(row = d.row, onDismiss = { dialog = Dialog.None })
        is Dialog.ChangeServer -> {
            val isMoving by vm.isMovingKey.collectAsState()
            ChangeServerDialog(
                row = d.row,
                servers = servers,
                isMoving = isMoving,
                onDismiss = { dialog = Dialog.None },
                onMove = { targetServerId ->
                    vm.moveKey(d.row.serverId, d.row.keyId, targetServerId) { dialog = Dialog.None }
                },
            )
        }
        is Dialog.DeleteExpired -> ConfirmDialog(
            titleRes = R.string.delete_expired_keys,
            bodyText = context.getString(R.string.delete_expired_confirm, d.count),
            confirmRes = R.string.delete,
            onDismiss = { dialog = Dialog.None },
            onConfirm = { vm.deleteExpiredKeys(d.serverId); dialog = Dialog.None },
        )
        is Dialog.UpdateAvailable -> UpdateDialog(
            release = d.release,
            downloadState = downloadState,
            onDismiss = { dialog = Dialog.None },
            onUpdate = { vm.downloadUpdate(d.release) },
            onCloseAfterFailure = { vm.resetUpdateDownload(); dialog = Dialog.None },
        )
        Dialog.None -> Unit
    }
}

// ---------------------------------------------------------------- drawer ---

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DrawerContent(
    servers: List<ServerEntity>,
    allKeys: List<KeyEntity>,
    selectedServerId: String?,
    onSelectServer: (String) -> Unit,
    onAddServer: () -> Unit,
    onAllServers: () -> Unit,
    onDailySales: () -> Unit,
    onExpiringSoon: () -> Unit,
    onAbout: () -> Unit,
    onServerMenu: (String) -> Unit,
) {
    // v1.0.7: pinned servers stay at the TOP of the drawer list.
    val orderedServers = remember(servers) {
        servers.sortedWith(
            compareByDescending<ServerEntity> { it.pinned }
                .thenBy { it.displayName.lowercase() },
        )
    }
    ModalDrawerSheet(drawerContainerColor = KhpColors.Background) {
        Text(
            text = stringResource(R.string.app_name),
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
        )
        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
            items(orderedServers, key = { it.id }) { server ->
                val keys = allKeys.filter { it.serverId == server.id }
                val total = keys.sumOf { it.trafficBytes ?: 0L }
                val selected = server.id == selectedServerId
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .background(
                            if (selected) {
                                if (KhpColors.dark) Color(0xFF234A1F) else Color(0xFFDFF3C0)
                            } else Color.Transparent,
                            RoundedCornerShape(24.dp),
                        )
                        .combinedClickable(
                            onClick = { onSelectServer(server.id) },
                            // v1.0.7: long-press opens the CENTERED server card.
                            onLongClick = { onServerMenu(server.id) },
                        )
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (selected) {
                        Icon(Icons.Filled.Check, contentDescription = null, tint = KhpColors.Lime)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(
                        text = server.displayName.ifBlank { server.serverName },
                        fontSize = 16.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (server.pinned) {
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Filled.PushPin, contentDescription = null, tint = KhpColors.Lime, modifier = Modifier.size(16.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = UsageFormat.formatBytes(total),
                        color = KhpColors.OnSurfaceMuted,
                        fontSize = 13.sp,
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onAddServer)
                        .padding(horizontal = 28.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = KhpColors.Lime)
                    Spacer(Modifier.width(8.dp))
                    Text(text = stringResource(R.string.add_server), color = KhpColors.Lime, fontSize = 16.sp)
                }
            }
        }
        HorizontalDivider(color = KhpColors.SurfaceHigh)
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onAllServers).padding(horizontal = 28.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
            Spacer(Modifier.width(12.dp))
            Text(text = stringResource(R.string.all_servers), fontSize = 16.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onDailySales).padding(horizontal = 28.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.DateRange, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
            Spacer(Modifier.width(12.dp))
            Text(text = stringResource(R.string.daily_sales), fontSize = 16.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onExpiringSoon).padding(horizontal = 28.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.AccessTime, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
            Spacer(Modifier.width(12.dp))
            Text(text = stringResource(R.string.expiring_soon), fontSize = 16.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onAbout).padding(horizontal = 28.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Info, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
            Spacer(Modifier.width(12.dp))
            Text(text = stringResource(R.string.about), fontSize = 16.sp)
        }
        Spacer(Modifier.height(8.dp))
    }
}

// ---------------------------------------------------------------- servers ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServersScreen(
    vm: MainViewModel,
    onOpenDrawer: () -> Unit,
    onOpenServer: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onAddServer: () -> Unit,
    onCopyKey: (KeyRow) -> Unit,
    onEditKey: (KeyRow) -> Unit,
    onDeleteKey: (KeyRow) -> Unit,
    onQrKey: (KeyRow) -> Unit,
    onChangeServer: (KeyRow) -> Unit,
) {
    val servers by vm.servers.collectAsState()
    val allKeys by vm.allKeys.collectAsState()
    val alerts by vm.usageAlerts.collectAsState()
    val isRefreshing by vm.isRefreshing.collectAsState()
    val query by vm.searchQuery.collectAsState()
    var searchResults by remember { mutableStateOf<List<KeyRow>>(emptyList()) }

    // v1.0.7: TG/VB flags + usage alerts, looked up from the cached keys.
    val entityById = remember(allKeys) { allKeys.associateBy { it.serverId + "/" + it.keyId } }
    val alertsByKey = remember(alerts) { alerts.groupBy { it.serverId + "/" + it.keyId } }

    LaunchedEffect(query) {
        searchResults = if (query.isBlank()) emptyList() else vm.searchAll(query)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Filled.Menu, contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = KhpColors.Background),
                actions = {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp).padding(4.dp),
                            color = KhpColors.Lime, strokeWidth = 3.dp,
                        )
                    } else {
                        IconButton(onClick = { vm.refreshAll() }) {
                            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh), tint = KhpColors.Lime)
                        }
                    }
                    IconButton(onClick = onOpenSettings) {
                        Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.settings))
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddServer,
                containerColor = KhpColors.Lime,
                contentColor = Color.Black,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text(stringResource(R.string.add_server), fontWeight = FontWeight.Bold) },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            // v1.0.5: slim search field (plain Row + BasicTextField — the
            // Material3 OutlinedTextField clipped its text at 44dp).
            SlimSearchField(query = query, onQueryChange = { vm.setSearch(it) })
            Spacer(Modifier.height(8.dp))
            if (query.isNotBlank()) {
                if (searchResults.isEmpty()) {
                    EmptyState(R.string.no_keys_match, null)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(searchResults, key = { it.serverId + "/" + it.keyId }) { row ->
                            KeyRowCard(
                                row = row,
                                highlighted = false,
                                showServer = true,
                                onCopy = { onCopyKey(row) },
                                onQr = { onQrKey(row) },
                                onEdit = { onEditKey(row) },
                                onDelete = { onDeleteKey(row) },
                                onChangeServer = { onChangeServer(row) },
                                isTelegram = entityById[row.serverId + "/" + row.keyId]?.isTelegram ?: false,
                                isViber = entityById[row.serverId + "/" + row.keyId]?.isViber ?: false,
                                alerts = alertsByKey[row.serverId + "/" + row.keyId]
                                    ?.map { it.reason } ?: emptyList(),
                            )
                        }
                    }
                }
            } else if (servers.isEmpty()) {
                EmptyState(R.string.no_servers, R.string.no_servers_hint)
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(servers, key = { it.id }) { server ->
                        val keys = allKeys.filter { it.serverId == server.id }
                        val total = keys.sumOf { it.trafficBytes ?: 0L }
                        ServerCard(
                            server = server,
                            keyCount = keys.size,
                            totalTraffic = total,
                            onClick = { onOpenServer(server.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ServerCard(server: ServerEntity, keyCount: Int, totalTraffic: Long, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = server.displayName.ifBlank { server.serverName },
                fontSize = 18.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = pluralStringResource(R.plurals.keys_count, keyCount, keyCount) + "  •  " + UsageFormat.formatBytes(totalTraffic),
                color = KhpColors.OnSurfaceMuted,
            )
            if (!server.shareDomain.isNullOrBlank()) {
                Text(text = server.shareDomain!!, color = KhpColors.Lime, fontSize = 13.sp)
            }
        }
    }
}

// --------------------------------------------------------- daily sales ---

/**
 * v1.0.7 Daily Sales (samples v107-daily-sales-sample.png +
 * v107-daily-sales-v2-sample.png): monthly total card at the top
 * (current month, keys, months+days, ks), one row per day, newest first —
 * date + lime 'Today' badge on the current day when it has sales yet +
 * totals line + chevron. Tapping a day opens that day's per-server +
 * per-key detail in Sales-dialog format. Share sends the month text
 * through the Android share sheet.
 *
 * The history lists PAST days only (closedDays); today lives in the
 * today-only summary, so today's row appears at the top only once it
 * has sales — and it is never listed as a closed day.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailySalesScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val allSales by vm.allSales.collectAsState()
    var detailDay by remember { mutableStateOf<Long?>(null) }

    LaunchedEffect(Unit) { vm.loadAllSales() }

    val now = System.currentTimeMillis()
    val todayStart = dayStartMs(now)
    val todaySales = remember(allSales, todayStart) {
        salesForDay(allSales, todayStart)
    }
    val days = remember(allSales, todayStart, todaySales) {
        buildList {
            if (todaySales.isNotEmpty()) add(todayStart)
            addAll(closedDays(allSales, now))
        }
    }
    val monthCal = remember { Calendar.getInstance() }
    val monthYear = monthCal.get(Calendar.YEAR)
    val monthZeroBased = monthCal.get(Calendar.MONTH)
    val monthSales = remember(allSales) { salesForMonth(allSales, monthYear, monthZeroBased) }
    val monthTotals = remember(monthSales) { summarizeSales(monthSales) }

    fun shareText(): String {
        val sb = StringBuilder()
        sb.append(formatMonthLabel(monthYear, monthZeroBased)).append('\n')
        val term = monthTotals.termText()
        sb.append(monthTotals.keysText())
        if (term.isNotEmpty()) sb.append(" $term")
        sb.append(" ${monthTotals.amountText()}")
        for (day in days) {
            val daySales = salesForDay(allSales, day)
            val t = summarizeSales(daySales)
            val dayTerm = t.termText()
            sb.append("\n").append(formatDayLabel(day)).append(": ").append(t.keysText())
            if (dayTerm.isNotEmpty()) sb.append(" $dayTerm")
            sb.append(" ${t.totalKs} ks")
        }
        return sb.toString()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.daily_sales), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = null) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = KhpColors.Background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Spacer(Modifier.height(4.dp))
            // Monthly total card.
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
            ) {
                Column(Modifier.padding(16.dp)) {
                    Text(
                        text = formatMonthLabel(monthYear, monthZeroBased),
                        fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(4.dp))
                    val term = monthTotals.termText()
                    Text(
                        text = buildAnnotatedString {
                            append(monthTotals.keysText())
                            if (term.isNotEmpty()) append(" $term")
                            append(" ")
                            withStyle(SpanStyle(color = KhpColors.Lime, fontWeight = FontWeight.Bold)) {
                                append(monthTotals.amountText())
                            }
                        },
                        color = KhpColors.OnSurfaceMuted,
                        fontSize = 14.sp,
                    )
                }
            }
            if (days.isEmpty()) {
                EmptyState(R.string.no_sales_yet, null)
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(days, key = { it }) { day ->
                        val daySales = salesForDay(allSales, day)
                        val totals = summarizeSales(daySales)
                        val term = totals.termText()
                        Card(
                            modifier = Modifier.fillMaxWidth().clickable { detailDay = day },
                            colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
                        ) {
                            Column(Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = formatDayLabel(day),
                                        fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (isToday(day, now)) {
                                        Box(
                                            modifier = Modifier
                                                .background(KhpColors.Lime, RoundedCornerShape(12.dp))
                                                .padding(horizontal = 10.dp, vertical = 4.dp),
                                        ) {
                                            Text(
                                                text = stringResource(R.string.today_badge),
                                                fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                                color = Color.Black,
                                            )
                                        }
                                        Spacer(Modifier.width(8.dp))
                                    }
                                    Text("›", color = KhpColors.OnSurfaceMuted, fontSize = 18.sp)
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = buildAnnotatedString {
                                        append(totals.keysText())
                                        if (term.isNotEmpty()) append(" $term")
                                        append(" ")
                                        withStyle(SpanStyle(color = KhpColors.Lime, fontWeight = FontWeight.Bold)) {
                                            append(totals.amountText())
                                        }
                                    },
                                    color = KhpColors.OnSurfaceMuted,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                }
            }
            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, shareText())
                    }
                    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share)))
                },
                modifier = Modifier.fillMaxWidth().height(48.dp),
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.share), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            Spacer(Modifier.height(8.dp))
        }
    }
    detailDay?.let { day ->
        DayDetailDialog(
            dayStartMs = day,
            sales = salesForDay(allSales, day),
            onDismiss = { detailDay = null },
        )
    }
}

/**
 * v1.0.7 Expiring soon (sample v107-expiring-sample.png): keys expiring
 * in the next 3 days, soonest first — display name, server + Exp date,
 * and an amber 'Today' / 'Tomorrow' / 'N days left' on the right.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpiringSoonScreen(vm: MainViewModel, onBack: () -> Unit) {
    val servers by vm.servers.collectAsState()
    val allKeys by vm.allKeys.collectAsState()
    val now = System.currentTimeMillis()
    val todayStart = dayStartMs(now)
    val serverNameById = remember(servers) {
        servers.associate { it.id to it.displayName.ifBlank { it.serverName } }
    }
    val expiring = remember(allKeys, todayStart) {
        allKeys.mapNotNull { key ->
            val expiry = key.expiresAtEpochMs ?: return@mapNotNull null
            val lastDay = lastValidDayMs(expiry)
            val days = daysBetween(todayStart, lastDay)
            if (days in 0..3) Triple(key, lastDay, days) else null
        }.sortedBy { it.second }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.expiring_soon), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = null) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = KhpColors.Background),
            )
        },
    ) { padding ->
        if (expiring.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                EmptyState(R.string.no_expiring_soon, null)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                items(expiring, key = { (key, _, _) -> key.serverId + "/" + key.keyId }) { (key, lastDay, days) ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
                    ) {
                        Column(Modifier.padding(16.dp)) {
                            Text(
                                text = SsLink.displayName(
                                    AutoName.displayName(key.name, key.keyId),
                                    key.expiresAtEpochMs,
                                ),
                                fontSize = 16.sp, fontWeight = FontWeight.Bold,
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = (serverNameById[key.serverId] ?: "") +
                                        " • " + stringResource(
                                        R.string.exp_short,
                                        ExpiryInput.formatDateDdMmYyyy(lastDay),
                                    ),
                                    color = KhpColors.OnSurfaceMuted,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = when (days) {
                                        0 -> stringResource(R.string.today_badge)
                                        1 -> stringResource(R.string.tomorrow)
                                        else -> stringResource(R.string.days_left, days)
                                    },
                                    color = KhpColors.Amber,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

// ------------------------------------------------------------------ keys ----

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun KeysScreen(
    vm: MainViewModel,
    serverId: String,
    onOpenDrawer: () -> Unit,
    onAddKey: () -> Unit,
    onDeleteServer: () -> Unit,
    onServerSettings: () -> Unit,
    onRenameServer: () -> Unit,
    onCopyKey: (KeyRow) -> Unit,
    onEditKey: (KeyRow) -> Unit,
    onDeleteKey: (KeyRow) -> Unit,
    onQrKey: (KeyRow) -> Unit,
    onChangeServer: (KeyRow) -> Unit,
    onDeleteExpired: (Int) -> Unit,
) {
    val servers by vm.servers.collectAsState()
    val server = servers.firstOrNull { it.id == serverId }
    val keys by vm.keysForSelected.collectAsState()
    val allKeys by vm.allKeys.collectAsState()
    val alerts by vm.usageAlerts.collectAsState()
    val todaySales by vm.salesToday.collectAsState()
    val isRefreshing by vm.isRefreshing.collectAsState()
    val isCreating by vm.isCreatingKey.collectAsState()
    val lastCreated by vm.lastCreatedKeyId.collectAsState()
    val query by vm.searchQuery.collectAsState()
    val sortMode by vm.sortMode.collectAsState()
    val creditOnly by vm.creditOnly.collectAsState()
    val presets by vm.presets.collectAsState()
    var showSalesDialog by remember { mutableStateOf(false) }
    var showCreditDialog by remember { mutableStateOf(false) }
    val reachable by vm.serverReachable.collectAsState()
    var menuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // v1.0.7: load today's sales for the today-only summary.
    LaunchedEffect(serverId) { vm.loadSalesToday(serverId) }

    // v1.0.7: TG/VB flags + usage alerts, looked up from the cached keys.
    val entityById = remember(allKeys) { allKeys.associateBy { it.serverId + "/" + it.keyId } }
    val alertsByKey = remember(alerts) { alerts.groupBy { it.serverId + "/" + it.keyId } }
    // v1.0.7: expired keys on this server (bulk delete, count shown first).
    val expiredCount = remember(allKeys, serverId) {
        val now = System.currentTimeMillis()
        allKeys.count { it.serverId == serverId && it.expiresAtEpochMs != null && it.expiresAtEpochMs < now }
    }

    // After creating a key, scroll to it so the user sees it immediately.
    LaunchedEffect(lastCreated, keys) {
        val id = lastCreated ?: return@LaunchedEffect
        val idx = keys.indexOfFirst { it.keyId == id }
        if (idx >= 0) listState.animateScrollToItem(idx)
    }

    // Sales summary (v1.0.7): TODAY ONLY, per server — today's recorded
    // sales; the Credit box stays the unpaid-credit filter.
    val todayTotals = remember(todaySales) { summarizeSales(todaySales) }
    val pendingKeys = keys.filter { it.isCredit && it.paidAtEpochMs == null && it.priceKs != null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = server?.displayName?.ifBlank { server?.serverName } ?: "",
                            fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val dotColor = when (reachable) {
                                true -> KhpColors.Lime
                                false -> KhpColors.Red
                                null -> KhpColors.OnSurfaceMuted
                            }
                            val status = when (reachable) {
                                true -> stringResource(R.string.online)
                                false -> stringResource(R.string.offline)
                                null -> ""
                            }
                            Box(
                                modifier = Modifier.size(8.dp).background(dotColor, CircleShape),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = (if (status.isEmpty()) "" else "$status • ") +
                                    pluralStringResource(R.plurals.keys_count, keys.size, keys.size),
                                fontSize = 12.sp,
                                color = KhpColors.OnSurfaceMuted,
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onOpenDrawer) {
                        Icon(Icons.Filled.Menu, contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = KhpColors.Background),
                actions = {
                    if (isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp).padding(4.dp),
                            color = KhpColors.Lime, strokeWidth = 3.dp,
                        )
                    } else {
                        IconButton(onClick = { vm.refreshServer(serverId) }) {
                            Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.refresh), tint = KhpColors.Lime)
                        }
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = null)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.server_settings)) },
                            onClick = { menuOpen = false; onServerSettings() },
                        )
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.rename_server)) },
                            onClick = { menuOpen = false; onRenameServer() },
                        )
                        if (expiredCount > 0) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.delete_expired_keys)) },
                                onClick = { menuOpen = false; onDeleteExpired(expiredCount) },
                            )
                        }
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.delete_server), color = KhpColors.Red) },
                            onClick = { menuOpen = false; onDeleteServer() },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onAddKey,
                containerColor = KhpColors.Lime,
                contentColor = Color.Black,
                icon = {
                    if (isCreating) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.Black, strokeWidth = 3.dp)
                    else Icon(Icons.Filled.Add, contentDescription = null)
                },
                text = {
                    Text(
                        if (isCreating) stringResource(R.string.refreshing) else stringResource(R.string.add_key),
                        fontWeight = FontWeight.Bold,
                    )
                },
            )
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            if (isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = KhpColors.Lime,
                    trackColor = KhpColors.SurfaceHigh,
                )
            }
            Spacer(Modifier.height(8.dp))
            // v1.0.5: slim search field (plain Row + BasicTextField — the
            // Material3 OutlinedTextField clipped its text at 44dp).
            SlimSearchField(query = query, onQueryChange = { vm.setSearch(it) })
            Spacer(Modifier.height(8.dp))
            // v1.0.6: 4 EQUAL boxes — Newest / Expiry / Usage / Credit.
            // Credit is a filter (unpaid credit keys only), not a sort.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = stringResource(R.string.sort), color = KhpColors.OnSurfaceMuted, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    SortBox(
                        label = stringResource(R.string.sort_newest),
                        selected = sortMode == SortMode.Newest,
                        selectedColor = KhpColors.Lime,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setSort(SortMode.Newest) },
                    )
                    SortBox(
                        label = stringResource(R.string.sort_expiry),
                        selected = sortMode == SortMode.Expiry,
                        selectedColor = KhpColors.Lime,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setSort(SortMode.Expiry) },
                    )
                    SortBox(
                        label = stringResource(R.string.sort_usage),
                        selected = sortMode == SortMode.Traffic,
                        selectedColor = KhpColors.Lime,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setSort(SortMode.Traffic) },
                    )
                    SortBox(
                        label = stringResource(R.string.credit_badge),
                        selected = creditOnly,
                        selectedColor = KhpColors.Amber,
                        modifier = Modifier.weight(1f),
                        onClick = { vm.setCreditOnly(!creditOnly) },
                    )
                }
            }
            if (todaySales.isNotEmpty() || pendingKeys.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                // v1.0.7: '• Sales : 2 keys = 11,000 ks • Credit : 1 Key = 10,000 ks'
                // — Sales is TODAY ONLY; Credit is the unpaid-credit filter.
                // Sales / Credit are tappable (underlined) and open the detail.
                val countWord: (Int) -> String = { n -> if (n == 1) "1 Key" else "$n keys" }
                val summary = buildAnnotatedString {
                    if (todaySales.isNotEmpty()) {
                        append("• ")
                        pushStringAnnotation(tag = "SALES", annotation = "")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = KhpColors.OnBackground, textDecoration = TextDecoration.Underline)) { append("Sales") }
                        pop()
                        append(" : ${countWord(todaySales.size)} = ${UsageFormat.formatKs(todayTotals.totalKs)} ks")
                    }
                    if (pendingKeys.isNotEmpty()) {
                        if (length > 0) append(" ")
                        append("• ")
                        pushStringAnnotation(tag = "CREDIT", annotation = "")
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = KhpColors.OnBackground, textDecoration = TextDecoration.Underline)) { append("Credit") }
                        pop()
                        append(" : ${countWord(pendingKeys.size)} = ${UsageFormat.formatKs(pendingKeys.sumOf { it.priceKs ?: 0L })} ks")
                    }
                }
                ClickableText(
                    text = summary,
                    style = TextStyle(fontSize = 13.sp, color = KhpColors.OnSurfaceMuted),
                    onClick = { offset ->
                        summary.getStringAnnotations(offset, offset).firstOrNull()?.let {
                            when (it.tag) {
                                "SALES" -> showSalesDialog = true
                                "CREDIT" -> showCreditDialog = true
                            }
                        }
                    },
                )
            }
            Spacer(Modifier.height(8.dp))
            if (keys.isEmpty()) {
                EmptyState(
                    if (query.isNotBlank()) R.string.no_keys_match else R.string.no_keys,
                    if (query.isNotBlank()) null else R.string.no_keys_hint,
                )
            } else {
                LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(keys, key = { it.serverId + "/" + it.keyId }) { row ->
                        KeyRowCard(
                            row = row,
                            highlighted = row.keyId == lastCreated,
                            onCopy = { onCopyKey(row) },
                            onQr = { onQrKey(row) },
                            onEdit = { onEditKey(row) },
                            onDelete = { onDeleteKey(row) },
                            onChangeServer = { onChangeServer(row) },
                            isTelegram = entityById[row.serverId + "/" + row.keyId]?.isTelegram ?: false,
                            isViber = entityById[row.serverId + "/" + row.keyId]?.isViber ?: false,
                            alerts = alertsByKey[row.serverId + "/" + row.keyId]
                                ?.map { it.reason } ?: emptyList(),
                        )
                    }
                }
            }
        }
    }
    // v1.0.7: detail dialogs. The credit dialog closes itself when the last
    // credit key is marked paid (pendingKeys becomes empty).
    if (showSalesDialog) {
        SalesDetailDialog(
            sales = todaySales,
            onDismiss = { showSalesDialog = false },
        )
    }
    if (showCreditDialog && pendingKeys.isNotEmpty()) {
        CreditDetailDialog(
            rows = pendingKeys,
            presets = presets,
            onMarkPaid = { row -> vm.markKeyPaid(row.serverId, row.keyId) },
            onDismiss = { showCreditDialog = false },
        )
    }
}

/** Slim 44dp search field (v1.0.5): a plain Row + BasicTextField so the text
 *  stays vertically centred — Material3 OutlinedTextField with a fixed 44dp
 *  height clips its placeholder text (seen on the user's phone, 2026-12-08). */
@Composable
private fun SlimSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(44.dp)
            .border(1.dp, KhpColors.SurfaceHigh, RoundedCornerShape(12.dp))
            .background(KhpColors.Surface, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Search,
            contentDescription = null,
            tint = KhpColors.OnSurfaceMuted,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            textStyle = TextStyle(fontSize = 14.sp, color = KhpColors.OnBackground),
            cursorBrush = SolidColor(KhpColors.Lime),
            decorationBox = { innerTextField ->
                Box(Modifier.fillMaxWidth()) {
                    if (query.isEmpty()) {
                        Text(
                            stringResource(R.string.search_hint),
                            fontSize = 14.sp,
                            color = KhpColors.OnSurfaceMuted,
                            maxLines = 1,
                        )
                    }
                    innerTextField()
                }
            },
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) {
                Icon(Icons.Filled.Close, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
            }
        }
    }
}

/** One equal-width sort box (v1.0.6): selected = filled accent, else outline. */
@Composable
private fun SortBox(
    label: String,
    selected: Boolean,
    selectedColor: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .height(32.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(if (selected) selectedColor else KhpColors.Surface)
            .border(
                1.dp,
                if (selected) Color.Transparent else KhpColors.SurfaceHigh,
                RoundedCornerShape(9.dp),
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.Black else KhpColors.OnSurfaceMuted,
            maxLines = 1,
        )
    }
}

/**
 * v1.0.7: tap Sales -> per-key rows in CREATION order, numbered from 1
 * (first-issued = 1): '1. KoHein  07:00 PM  1M = 7000 ks'. The header
 * totals line ('Sales  5 keys  7 M + 95D  43000 ks', amount in lime)
 * replaces the old bottom Total row. Term column is right-aligned and the
 * amount digits are right-aligned with 'ks' fixed, so the M/D letters and
 * the 'ks' line up top-to-bottom. Custom-day keys show '95 D' — NEVER
 * the word 'Custom'. A no-expiry paid key shows no term, just price.
 */
@Composable
private fun SalesDetailDialog(sales: List<SaleRecord>, onDismiss: () -> Unit) {
    val rows = remember(sales) { saleRows(sales) }
    val totals = remember(sales) { summarizeSales(sales) }
    val term = totals.termText()
    val header = buildAnnotatedString {
        append("Sales ${totals.keysText()}")
        if (term.isNotEmpty()) append(" $term")
        append(" ")
        withStyle(SpanStyle(color = KhpColors.Lime, fontWeight = FontWeight.Bold)) {
            append("${totals.totalKs} ks")
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = header, fontWeight = FontWeight.Bold, fontSize = 17.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                rows.forEach { row ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${row.number}. ${row.name}",
                            fontSize = 14.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = row.createdTimeText,
                            fontSize = 14.sp,
                            color = KhpColors.OnSurfaceMuted,
                            modifier = Modifier.width(64.dp),
                            textAlign = TextAlign.End,
                        )
                        Text(
                            text = row.termText,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.width(52.dp),
                            textAlign = TextAlign.End,
                        )
                        Text(
                            text = if (row.priceKs != null) "= ${row.priceKs} ks" else "",
                            fontSize = 14.sp,
                            modifier = Modifier.width(92.dp),
                            textAlign = TextAlign.End,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

/**
 * v1.0.7: one day's detail in the Daily Sales screen — per-server
 * sections, each in the Sales-dialog format (per-key rows, numbered
 * from 1 within the server).
 */
@Composable
private fun DayDetailDialog(dayStartMs: Long, sales: List<SaleRecord>, onDismiss: () -> Unit) {
    val totals = remember(sales) { summarizeSales(sales) }
    val term = totals.termText()
    val header = buildAnnotatedString {
        append(formatDayLabel(dayStartMs))
        append("  •  ${totals.keysText()}")
        if (term.isNotEmpty()) append(" $term")
        append(" ")
        withStyle(SpanStyle(color = KhpColors.Lime, fontWeight = FontWeight.Bold)) {
            append("${totals.totalKs} ks")
        }
    }
    val byServer = remember(sales) {
        sales.groupBy { it.serverId }
            .map { (_, list) -> list.first().serverName to list }
            .sortedBy { (name, _) -> name.lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(text = header, fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                byServer.forEach { (serverName, serverSales) ->
                    val serverTotals = summarizeSales(serverSales)
                    val serverTerm = serverTotals.termText()
                    Text(
                        text = serverName + " — " + serverTotals.keysText() +
                            (if (serverTerm.isNotEmpty()) " $serverTerm" else "") +
                            " ${serverTotals.totalKs} ks",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = KhpColors.Lime,
                    )
                    saleRows(serverSales).forEach { row ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "${row.number}. ${row.name}",
                                fontSize = 14.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                text = row.createdTimeText,
                                fontSize = 14.sp,
                                color = KhpColors.OnSurfaceMuted,
                                modifier = Modifier.width(64.dp),
                                textAlign = TextAlign.End,
                            )
                            Text(
                                text = row.termText,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(52.dp),
                                textAlign = TextAlign.End,
                            )
                            Text(
                                text = if (row.priceKs != null) "= ${row.priceKs} ks" else "",
                                fontSize = 14.sp,
                                modifier = Modifier.width(92.dp),
                                textAlign = TextAlign.End,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

/** v1.0.6: tap Credit -> one row per person with a Paid button; tapping Paid
 *  marks the key paid and the row leaves the list. */
@Composable
private fun CreditDetailDialog(
    rows: List<KeyRow>,
    presets: List<KeyPreset>,
    onMarkPaid: (KeyRow) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.credit_badge), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEachIndexed { index, row ->
                    val months = termMonthsFor(row, presets)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (months != null) {
                                "${index + 1}. ${row.displayName} ( ${months}M ) = ${row.priceKs ?: 0L} ks"
                            } else {
                                "${index + 1}. ${row.displayName} = ${row.priceKs ?: 0L} ks"
                            },
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { onMarkPaid(row) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KhpColors.Lime,
                                contentColor = Color.Black,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        ) {
                            Text(stringResource(R.string.paid), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

/** Thin key card (v1.0.4, matches the approved sample): Name, usage bar,
 *  Usage/Limit line, Exp line — nothing else. Tap (or long-press) opens the
 *  centered Copy / QR / Edit / Delete menu (v1.0.7).
 *
 * v1.0.7: the name shows SsLink.displayName — `Name_Exp_D_M_YYYY`
 * (plain name when no expiry); the right-side Exp text keeps its
 * dd/MM/yyyy form but shows the LAST valid day (a night-12:00 expiry
 * displays its own day, not the next morning). Lime TG / VB pills sit
 * immediately right of the display name when set; a usage-alert warning
 * row appears under the usage line when the key is near its limit or
 * using suspiciously fast.
 *
 * v1.0.8: a lime 'Moved from SG' pill sits after the TG/VB pills when
 * the key was moved from another server. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyRowCard(
    row: KeyRow,
    highlighted: Boolean,
    showServer: Boolean = false,
    onCopy: () -> Unit,
    onQr: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onChangeServer: () -> Unit = {},
    isTelegram: Boolean = false,
    isViber: Boolean = false,
    alerts: List<UsageAlertReason> = emptyList(),
) {
    var menuOpen by remember { mutableStateOf(false) }
    // v1.0.7: display name carries the expiry tag.
    val displayName = remember(row.displayName, row.expiresAtEpochMs) {
        SsLink.displayName(row.displayName, row.expiresAtEpochMs)
    }
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = { menuOpen = true }, onLongClick = { menuOpen = true }),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, if (highlighted) KhpColors.Lime else KhpColors.SurfaceHigh),
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) {
                if (KhpColors.dark) Color(0xFF2E3B12) else Color(0xFFE9F7C9)
            } else {
                KhpColors.Surface
            },
        ),
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = displayName,
                    fontSize = 16.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (isTelegram) {
                    Spacer(Modifier.width(6.dp))
                    BadgePill(text = "TG", containerColor = KhpColors.Lime, textColor = Color.Black)
                }
                if (isViber) {
                    Spacer(Modifier.width(6.dp))
                    BadgePill(text = "VB", containerColor = KhpColors.Lime, textColor = Color.Black)
                }
                // v1.0.8: 'Moved from SG' — after the TG/VB pills.
                row.movedFromServer?.let { from ->
                    Spacer(Modifier.width(6.dp))
                    BadgePill(
                        text = stringResource(R.string.moved_from, MoveKey.shortServerCode(from)),
                        containerColor = KhpColors.Lime, textColor = Color.Black,
                    )
                }
                if (row.isCredit && row.paidAtEpochMs == null) {
                    Spacer(Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .background(KhpColors.Amber.copy(alpha = 0.2f), RoundedCornerShape(4.dp))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.credit_badge),
                            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = KhpColors.Amber,
                        )
                    }
                }
            }
            if (row.dataLimitBytes != null) {
                Spacer(Modifier.height(6.dp))
                val used = row.trafficBytes ?: 0L
                val limit = row.dataLimitBytes!!
                val ratio = (used.toDouble() / limit.toDouble()).coerceIn(0.0, 1.0).toFloat()
                val barColor = when {
                    used >= limit -> KhpColors.Red
                    used * 10 >= limit * 9 -> KhpColors.Amber
                    else -> KhpColors.Lime
                }
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth(),
                    color = barColor,
                    trackColor = KhpColors.SurfaceHigh,
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (row.dataLimitBytes != null) {
                        stringResource(
                            R.string.used_of_limit,
                            UsageFormat.formatBytes(row.trafficBytes ?: 0L),
                            UsageFormat.formatBytes(row.dataLimitBytes!!),
                        )
                    } else {
                        stringResource(R.string.used, UsageFormat.formatBytes(row.trafficBytes ?: 0L)) +
                            " • " + stringResource(R.string.no_gb_limit)
                    },
                    color = KhpColors.OnSurfaceMuted, fontSize = 13.sp,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = when {
                        row.expiresAtEpochMs == null -> stringResource(R.string.no_expiry)
                        row.isExpired -> stringResource(R.string.expired)
                        else -> stringResource(
                            R.string.exp_short,
                            ExpiryInput.formatDateDdMmYyyy(lastValidDayMs(row.expiresAtEpochMs!!)),
                        )
                    },
                    color = if (row.isExpired) KhpColors.Red else KhpColors.OnSurfaceMuted,
                    fontSize = 13.sp,
                )
            }
            if (alerts.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                if (alerts.contains(UsageAlertReason.NearLimit)) {
                    Text(
                        text = "⚠ " + stringResource(R.string.alert_near_limit),
                        color = KhpColors.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    )
                }
                if (alerts.contains(UsageAlertReason.FastUse)) {
                    Text(
                        text = "⚠ " + stringResource(R.string.alert_fast_use),
                        color = KhpColors.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (showServer) {
                Spacer(Modifier.height(2.dp))
                Text(text = row.serverName, color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
            }
        }
    }
    if (menuOpen) {
        KeyMenuDialog(
            displayName = displayName,
            onDismiss = { menuOpen = false },
            onCopy = { menuOpen = false; onCopy() },
            onQr = { menuOpen = false; onQr() },
            onEdit = { menuOpen = false; onEdit() },
            onChangeServer = { menuOpen = false; onChangeServer() },
            onDelete = { menuOpen = false; onDelete() },
        )
    }
}

/** Small lime TG / VB pill beside a key name. */
@Composable
private fun BadgePill(text: String, containerColor: Color, textColor: Color) {
    Box(
        modifier = Modifier
            .background(containerColor, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(text = text, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = textColor)
    }
}

/** v1.0.7: the key's centered menu card — Copy / QR / Edit / Delete.
 *  v1.0.8: 'Change server' sits between Edit and Delete. */
@Composable
private fun KeyMenuDialog(
    displayName: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onQr: () -> Unit,
    onEdit: () -> Unit,
    onChangeServer: () -> Unit,
    onDelete: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = displayName,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HorizontalDivider(color = KhpColors.SurfaceHigh, modifier = Modifier.padding(vertical = 12.dp))
                MenuRow(text = stringResource(R.string.copy), textColor = KhpColors.Lime, onClick = onCopy)
                MenuRow(text = "QR", textColor = KhpColors.OnBackground, onClick = onQr)
                MenuRow(text = stringResource(R.string.edit), textColor = KhpColors.OnBackground, onClick = onEdit)
                MenuRow(text = stringResource(R.string.change_server), textColor = KhpColors.Lime, onClick = onChangeServer)
                MenuRow(text = stringResource(R.string.delete), textColor = KhpColors.Red, onClick = onDelete)
            }
        }
    }
}

/**
 * v1.0.8: Change server picker (sample v107-changeserver-picker-sample.png).
 * Title + key name + a lime 'Remaining: <remaining GB> • Exp <D/M/YYYY>'
 * line, then one row per server in the app: the CURRENT server is dimmed
 * with 'Current' and not selectable; tapping another selects it (lime
 * fill). Move is disabled until a target is selected.
 */
@Composable
private fun ChangeServerDialog(
    row: KeyRow,
    servers: List<ServerEntity>,
    isMoving: Boolean,
    onDismiss: () -> Unit,
    onMove: (String) -> Unit,
) {
    var selectedId by remember { mutableStateOf<String?>(null) }
    val remaining = remember(row) { MoveKey.remainingLimitBytes(row.dataLimitBytes, row.trafficBytes) }
    val remainingText = if (remaining != null) UsageFormat.formatBytes(remaining)
    else stringResource(R.string.no_gb_limit)
    val remainingLine = if (row.expiresAtEpochMs != null) {
        stringResource(
            R.string.move_remaining_exp,
            remainingText,
            MoveKey.formatExpiryDMY(row.expiresAtEpochMs),
        )
    } else {
        stringResource(R.string.move_remaining, remainingText)
    }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.change_server),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = SsLink.displayName(row.displayName, row.expiresAtEpochMs),
                    color = KhpColors.OnSurfaceMuted,
                    fontSize = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = remainingLine,
                    color = KhpColors.Lime,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(12.dp))
                servers.forEachIndexed { index, server ->
                    if (index > 0) Spacer(Modifier.height(8.dp))
                    val isCurrent = server.id == row.serverId
                    val isSelected = server.id == selectedId
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(
                                if (isSelected) KhpColors.Lime else Color.Transparent,
                                RoundedCornerShape(10.dp),
                            )
                            .then(
                                if (isSelected) Modifier
                                else Modifier.border(
                                    1.dp, KhpColors.SurfaceHigh, RoundedCornerShape(10.dp),
                                ),
                            )
                            .then(
                                if (isCurrent) Modifier
                                else Modifier.clickable { selectedId = server.id },
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = server.displayName.ifBlank { server.serverName },
                            fontSize = 16.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = when {
                                isSelected -> Color.Black
                                isCurrent -> KhpColors.OnSurfaceMuted
                                else -> KhpColors.OnBackground
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isCurrent) {
                            Text(
                                text = stringResource(R.string.current),
                                color = KhpColors.OnSurfaceMuted,
                                fontSize = 13.sp,
                            )
                        } else if (isSelected) {
                            Text(
                                text = "✓",
                                color = Color.Black,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel), color = KhpColors.Lime)
                    }
                    TextButton(
                        onClick = { selectedId?.let { onMove(it) } },
                        enabled = selectedId != null && !isMoving,
                    ) {
                        Text(stringResource(R.string.move), color = KhpColors.Lime)
                    }
                }
            }
        }
    }
}

/** One left-aligned row of a centered menu card. */
@Composable
private fun MenuRow(text: String, textColor: Color, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = text, fontSize = 16.sp, color = textColor)
    }
}

/** v1.0.7: QR code dialog — the tagged share link as a scannable code. */
@Composable
private fun QrCodeDialog(row: KeyRow, onDismiss: () -> Unit) {
    val tagged = remember(row) {
        SsLink.taggedShareUrl(row.shareUrl, row.displayName, row.expiresAtEpochMs)
    }
    val bitmap = remember(tagged) { QrCode.encode(tagged, 512) }
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = SsLink.displayName(row.displayName, row.expiresAtEpochMs),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(16.dp))
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.qr_code),
                        modifier = Modifier.size(260.dp),
                    )
                } else {
                    Text(stringResource(R.string.error_generic), color = KhpColors.Red, fontSize = 14.sp)
                }
                Spacer(Modifier.height(16.dp))
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
            }
        }
    }
}

@Composable
private fun EmptyState(titleRes: Int, hintRes: Int?) {
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = stringResource(titleRes), fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (hintRes != null) {
            Spacer(Modifier.height(8.dp))
            Text(text = stringResource(hintRes), color = KhpColors.OnSurfaceMuted)
        }
    }
}

// --------------------------------------------------------------- dialogs ---

@Composable
private fun AddServerDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf("") }
    var trust by remember { mutableStateOf(true) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var errorDetails by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_server_title), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(stringResource(R.string.add_server_hint), color = KhpColors.OnSurfaceMuted, fontSize = 14.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it; errorRes = null; errorDetails = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.api_url_label)) },
                    singleLine = false,
                    minLines = 2,
                )
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = trust, onCheckedChange = { trust = it })
                    Text(stringResource(R.string.trust_self_signed), fontSize = 14.sp)
                }
                Text(stringResource(R.string.trust_self_signed_hint), color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
                if (errorRes != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(text = stringResource(errorRes!!), color = KhpColors.Red, fontSize = 14.sp)
                    if (errorDetails != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(text = errorDetails!!, color = KhpColors.Red, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    busy = true
                    vm.addServer(input, trust) { ok, err, details ->
                        busy = false
                        if (ok) onDismiss() else { errorRes = err; errorDetails = details }
                    }
                },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                else Text(stringResource(R.string.add), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
}

/** v1.0.7 Add key (samples v107-addkey-preset-sample.png +
 *  v107-addkey-calendar-sample.png):
 *  - Name is REQUIRED — empty name + Create &amp; Copy shows 'နာမည်ထည့်ပါ'.
 *  - Preset tap SELECTS only (lime highlight), never creates.
 *  - Preset and Custom are mutually exclusive: a selected preset disables
 *    the Custom boxes; tapping a Custom box dims/disables the presets;
 *    tap the selected preset again to deselect; clearing all Custom
 *    fields re-enables Presets.
 *  - Button is 'Create &amp; Copy' — creates the key AND auto-copies the
 *    tagged link (#Name_Exp_D_M_YYYY).
 *  - NO Custom time UI anywhere: expiry is night 12:00 of the chosen
 *    date (presets too). The date field opens a calendar DatePicker.
 *  - Don't-count + TG / VIBER boxes under Credit, no subtexts. */
@Composable
private fun AddKeyDialog(vm: MainViewModel, onDismiss: () -> Unit, onEditPresets: () -> Unit) {
    val context = LocalContext.current
    val presets by vm.presets.collectAsState()
    val servers by vm.servers.collectAsState()
    var name by remember { mutableStateOf("") }
    var selectedPreset by remember { mutableStateOf<KeyPreset?>(null) }
    var isCredit by remember { mutableStateOf(false) }
    var dontCount by remember { mutableStateOf(false) }
    var isTelegram by remember { mutableStateOf(false) }
    var isViber by remember { mutableStateOf(false) }
    var customGb by remember { mutableStateOf("") }
    var customDateMs by remember { mutableStateOf<Long?>(null) }
    var customPrice by remember { mutableStateOf("") }
    var gbFocused by remember { mutableStateOf(false) }
    var priceFocused by remember { mutableStateOf(false) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    // v1.0.8: multi-server create — the Servers section shows only when
    // the app has more than one server; with a single server the dialog
    // behaves exactly as before (no section, no suffix, same path).
    val multiServer = servers.size > 1
    var tickedIds by remember { mutableStateOf<Set<String>?>(null) }
    val ticked: Set<String> = tickedIds ?: servers.map { it.id }.toSet()
    var multiStatus by remember { mutableStateOf<List<ServerCreateResult>?>(null) }
    var createdRows by remember { mutableStateOf<List<KeyRow>>(emptyList()) }
    val multiScope = rememberCoroutineScope()

    val customActive = customGb.isNotBlank() || customDateMs != null ||
        customPrice.isNotBlank() || gbFocused || priceFocused
    val presetsDisabled = customActive
    val customDisabled = selectedPreset != null

    fun displayOf(server: ServerEntity): String =
        server.displayName.ifBlank { server.serverName }

    fun shortCodeOf(server: ServerEntity): String =
        MoveKey.shortServerCode(displayOf(server)).ifEmpty { displayOf(server) }

    fun copyCreatedLinks(rows: List<KeyRow>) {
        if (rows.isEmpty()) return
        copyText(
            context,
            rows.joinToString("\n") {
                SsLink.taggedShareUrl(it.shareUrl, it.displayName, it.expiresAtEpochMs)
            },
        )
        Toast.makeText(context, context.getString(R.string.copied_link), Toast.LENGTH_SHORT).show()
    }

    /**
     * v1.0.8: one multi-server attempt finished. Servers that have the
     * key now (created, or already there) contribute their link; when
     * every server is done the links are copied and the dialog closes,
     * otherwise the dialog stays open on the per-server status list so
     * the user can retry just the failed servers.
     */
    fun handleMultiResult(results: List<ServerCreateResult>) {
        multiScope.launch {
            val summary = summarizeMultiCreate(results)
            val newRows = results.mapNotNull { result ->
                val keyId = when (result) {
                    is ServerCreateResult.Created -> result.keyId
                    is ServerCreateResult.AlreadyCreated -> result.keyId
                    is ServerCreateResult.Failed -> null
                } ?: return@mapNotNull null
                vm.keyRowFor(result.serverId, keyId)
            }
            val allRows = (createdRows + newRows).distinctBy { it.serverId to it.keyId }
            createdRows = allRows
            if (summary.hasFailure) {
                val retriedIds = results.map { it.serverId }.toSet()
                multiStatus = (multiStatus ?: emptyList())
                    .filter { it.serverId !in retriedIds } + results
            } else {
                copyCreatedLinks(allRows)
                onDismiss()
            }
        }
    }

    /** v1.0.8: run the current form on the given servers (preset or custom path). */
    fun createMulti(serverIds: List<String>) {
        val onResult: (List<ServerCreateResult>) -> Unit = { results -> handleMultiResult(results) }
        val baseName = name.trim()
        if (selectedPreset != null) {
            vm.createKeyOnServersWithPreset(
                selectedPreset!!, serverIds, isCredit = isCredit, baseName = baseName,
                dontCount = dontCount, isTelegram = isTelegram, isViber = isViber,
                onResult = onResult,
            )
            return
        }
        val gb = customGb.trim().let { if (it.isEmpty()) null else it.toLongOrNull() }
        if (customGb.isNotBlank() && gb == null) { errorRes = R.string.invalid_gb; return }
        val price = customPrice.trim().let { if (it.isEmpty()) null else it.toLongOrNull() }
        if (customPrice.isNotBlank() && price == null) { errorRes = R.string.invalid_price; return }
        val expiresAt = customDateMs?.let { ExpiryInput.night12(it) }
        vm.createKeyOnServers(
            serverIds = serverIds, gb = gb, expiresAtEpochMs = expiresAt,
            isCredit = isCredit, priceKs = price, baseName = baseName,
            dontCount = dontCount, isTelegram = isTelegram, isViber = isViber,
            onResult = onResult,
        )
    }

    /** v1.0.8: retry ONLY the failed servers. Servers that already got the
     *  key are never re-created — the repository answers AlreadyCreated
     *  for them — so tapping Retry twice cannot duplicate a key. */
    fun retryFailed() {
        val failedIds = multiStatus
            ?.filterIsInstance<ServerCreateResult.Failed>()
            ?.map { it.serverId }.orEmpty()
        if (failedIds.isEmpty()) return
        createMulti(failedIds)
    }

    fun create() {
        if (name.isBlank()) { errorRes = R.string.error_name_required; return }
        if (multiServer) {
            if (ticked.isEmpty()) { errorRes = R.string.error_no_server_ticked; return }
            createMulti(servers.filter { it.id in ticked }.map { it.id })
            return
        }
        val onCreated: (KeyRow?) -> Unit = { row ->
            if (row != null) {
                copyText(
                    context,
                    SsLink.taggedShareUrl(row.shareUrl, row.displayName, row.expiresAtEpochMs),
                )
                Toast.makeText(context, context.getString(R.string.copied_link), Toast.LENGTH_SHORT).show()
            }
        }
        if (selectedPreset != null) {
            vm.createKeyWithPreset(
                selectedPreset!!, isCredit, name.trim(),
                dontCount = dontCount, isTelegram = isTelegram, isViber = isViber,
                toastOnCreate = false, onCreated = onCreated,
            )
            onDismiss()
            return
        }
        val gb = customGb.trim().let { if (it.isEmpty()) null else it.toLongOrNull() }
        if (customGb.isNotBlank() && gb == null) { errorRes = R.string.invalid_gb; return }
        val price = customPrice.trim().let { if (it.isEmpty()) null else it.toLongOrNull() }
        if (customPrice.isNotBlank() && price == null) { errorRes = R.string.invalid_price; return }
        val expiresAt = customDateMs?.let { ExpiryInput.night12(it) }
        vm.createKey(
            gb = gb, expiresAtEpochMs = expiresAt, isCredit = isCredit, priceKs = price,
            name = name.trim(), dontCount = dontCount, isTelegram = isTelegram, isViber = isViber,
            toastOnCreate = false, onCreated = onCreated,
        )
        onDismiss()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_key_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                // v1.0.8: after a partial multi-server create the dialog
                // stays open on this per-server status list.
                if (multiStatus != null) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        multiStatus!!.forEach { result ->
                            val serverName = servers.firstOrNull { it.id == result.serverId }
                                ?.let { displayOf(it) } ?: result.serverId
                            val (mark, textRes, failed) = when (result) {
                                is ServerCreateResult.Created -> Triple("✓", R.string.multi_created, false)
                                is ServerCreateResult.AlreadyCreated -> Triple("✓", R.string.multi_already_exists, false)
                                is ServerCreateResult.Failed -> Triple("✗", R.string.multi_failed, true)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    serverName, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    "$mark ${stringResource(textRes)}", fontSize = 14.sp,
                                    color = if (failed) KhpColors.Red else KhpColors.Lime,
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it; errorRes = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.key_name) + " *") },
                    placeholder = { Text(stringResource(R.string.key_name)) },
                    singleLine = true,
                )
                // v1.0.8: Servers — one tick box per server, all ticked by
                // default. Hidden entirely with a single server (the
                // single-server path below stays exactly as before).
                if (multiServer) {
                    Text(stringResource(R.string.servers_title), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    servers.chunked(3).forEach { rowServers ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            rowServers.forEach { server ->
                                CheckBoxCard(
                                    checked = server.id in ticked,
                                    onCheckedChange = { checked ->
                                        tickedIds = if (checked) ticked + server.id else ticked - server.id
                                    },
                                    label = shortCodeOf(server),
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            repeat(3 - rowServers.size) { Spacer(modifier = Modifier.weight(1f)) }
                        }
                    }
                    val codes = servers.filter { it.id in ticked }
                        .map { "-${MoveKey.shortServerCode(displayOf(it))}" }
                        .filter { it.length > 1 }
                    if (codes.isNotEmpty()) {
                        Text(
                            stringResource(R.string.multi_server_suffix_hint, codes.joinToString(" / ")),
                            fontSize = 12.sp, color = KhpColors.OnSurfaceMuted,
                        )
                    }
                }
                Text(stringResource(R.string.preset), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                presets.forEach { preset ->
                    PresetRow(
                        preset = preset,
                        selected = selectedPreset == preset,
                        enabled = !presetsDisabled,
                        onClick = {
                            selectedPreset = if (selectedPreset == preset) null else preset
                        },
                    )
                }
                TextButton(onClick = onEditPresets, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.edit_presets), color = KhpColors.Lime)
                }
                Text(stringResource(R.string.custom), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                OutlinedTextField(
                    value = customGb,
                    onValueChange = { customGb = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth().onFocusChanged { gbFocused = it.isFocused },
                    label = { Text(stringResource(R.string.custom_gb)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !customDisabled,
                )
                DatePickerField(
                    dateMs = customDateMs,
                    enabled = !customDisabled,
                    onDatePicked = { customDateMs = it },
                )
                OutlinedTextField(
                    value = customPrice,
                    onValueChange = { customPrice = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth().onFocusChanged { priceFocused = it.isFocused },
                    label = { Text(stringResource(R.string.custom_price)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !customDisabled,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isCredit, onCheckedChange = { isCredit = it })
                    Column {
                        Text(stringResource(R.string.credit), fontSize = 14.sp)
                        Text(stringResource(R.string.credit_hint), fontSize = 12.sp, color = KhpColors.OnSurfaceMuted)
                    }
                }
                CheckBoxCard(
                    checked = dontCount,
                    onCheckedChange = { dontCount = it },
                    label = stringResource(R.string.dont_count),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckBoxCard(
                        checked = isTelegram,
                        onCheckedChange = { isTelegram = it },
                        label = "TG",
                        modifier = Modifier.weight(1f),
                    )
                    CheckBoxCard(
                        checked = isViber,
                        onCheckedChange = { isViber = it },
                        label = stringResource(R.string.viber),
                        modifier = Modifier.weight(1f),
                    )
                }
                // v1.0.8: "Will create N keys" preview, live as servers
                // are ticked/unticked and as the preset/custom choice
                // changes — the sample's format (name • GB • Exp D/M/YYYY).
                if (multiServer && multiStatus == null && name.isNotBlank() && ticked.isNotEmpty()) {
                    val previewGb = selectedPreset?.gb ?: customGb.trim().toLongOrNull()
                    val previewExpiry = selectedPreset?.let { ExpiryInput.presetExpiryEpochMs(it.months) }
                        ?: customDateMs?.let { ExpiryInput.night12(it) }
                    val tickedServers = servers.filter { it.id in ticked }
                    Text(
                        pluralStringResource(R.plurals.will_create_keys, tickedServers.size, tickedServers.size),
                        fontWeight = FontWeight.Bold, fontSize = 15.sp,
                    )
                    tickedServers.forEach { server ->
                        Text(
                            "•  " + MultiCreate.formatPreviewLine(
                                MultiCreate.suffixedKeyName(name.trim(), displayOf(server)),
                                previewGb, previewExpiry,
                            ),
                            fontSize = 14.sp, color = KhpColors.OnSurfaceMuted,
                        )
                    }
                }
                if (errorRes != null) {
                    Text(stringResource(errorRes!!), color = KhpColors.Red, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            // v1.0.8: after a partial multi-server create the Create button
            // becomes Retry — it re-runs ONLY the failed servers.
            val hasFailed = multiStatus
                ?.any { it is ServerCreateResult.Failed } == true
            if (multiStatus != null && hasFailed) {
                Button(
                    onClick = { retryFailed() },
                    colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                ) { Text(stringResource(R.string.retry), fontWeight = FontWeight.Bold) }
            } else if (multiStatus == null) {
                Button(
                    onClick = { create() },
                    colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                ) { Text(stringResource(R.string.create_and_copy), fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(if (multiStatus != null) R.string.close else R.string.cancel))
            }
        },
    )
}

/** v1.0.7: bordered checkbox box (Don't-count / TG / VIBER). */
@Composable
private fun CheckBoxCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .border(1.dp, KhpColors.SurfaceHigh, RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * v1.0.7: the Custom expiry date field — read-only, tapping it opens a
 * calendar DatePicker (no typing dd/mm/yyyy by hand). [dateMs] is the
 * chosen date at device-local midnight; the picker works in UTC, so the
 * date is converted both ways by day (never by instant).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DatePickerField(
    dateMs: Long?,
    enabled: Boolean,
    onDatePicked: (Long) -> Unit,
) {
    var showPicker by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = dateMs?.let { ExpiryInput.formatDateDdMmYyyy(it) } ?: "",
        onValueChange = {},
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled) { showPicker = true },
        label = { Text(stringResource(R.string.custom_expiry_date)) },
        placeholder = { Text("dd/mm/yyyy") },
        trailingIcon = {
            IconButton(onClick = { if (enabled) showPicker = true }) {
                Icon(Icons.Filled.DateRange, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
            }
        },
        singleLine = true,
        readOnly = true,
        enabled = enabled,
    )
    if (showPicker) {
        val initialUtc = utcMidnightOfLocalDate(dateMs ?: dayStartMs(System.currentTimeMillis()))
        val state = rememberDatePickerState(initialSelectedDateMillis = initialUtc)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onDatePicked(localMidnightOfUtcDate(it)) }
                    showPicker = false
                }) { Text(stringResource(R.string.ok)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.cancel)) }
            },
        ) {
            DatePicker(state = state)
        }
    }
}

/** Device-local midnight -> the UTC midnight of the same calendar date. */
private fun utcMidnightOfLocalDate(localMidnightMs: Long): Long {
    val tz = TimeZone.getDefault()
    return localMidnightMs - tz.getOffset(localMidnightMs)
}

/** UTC midnight (as the Material3 picker reports it) -> device-local midnight. */
private fun localMidnightOfUtcDate(utcMs: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMs }
    return Calendar.getInstance().apply {
        set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

@Composable
private fun PresetRow(
    preset: KeyPreset,
    selected: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (selected) KhpColors.Lime else Color.Transparent,
                RoundedCornerShape(8.dp),
            )
            .border(
                androidx.compose.foundation.BorderStroke(
                    1.dp,
                    if (selected) Color.Transparent else KhpColors.SurfaceHigh,
                ),
                RoundedCornerShape(8.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${preset.months}M • ${preset.gb} GB",
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.Black else KhpColors.OnBackground,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${UsageFormat.formatKs(preset.priceKs)} Ks",
            color = if (selected) Color.Black else KhpColors.Lime,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** v1.0.7 Edit key: one dialog for name, GB limit, expiry, price, credit
 *  and Mark-as-paid — plus the RENEWAL plan. Picking a preset renews the
 *  key in place (same name/password/link): fresh GB limit, expiry extended
 *  from the old expiry, and the renewal counts as a sale today. The
 *  confirm button reads 'Create' while a renewal preset is picked, else
 *  'Save'. No Custom time UI: the date field opens a calendar DatePicker
 *  and expiry is night 12:00 of the chosen date. Don't-count + TG / VIBER
 *  boxes sit under Credit, like in Add key. */
@Composable
private fun EditKeyDialog(
    row: KeyRow,
    presets: List<KeyPreset>,
    dontCount: Boolean,
    isTelegram: Boolean,
    isViber: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, Long?, Long?, Long?, Boolean, Boolean, Boolean, Boolean, Boolean, KeyPreset?) -> Unit,
) {
    var name by remember { mutableStateOf(row.name) }
    var gbText by remember { mutableStateOf(row.dataLimitBytes?.let { (it / 1_000_000_000L).toString() } ?: "") }
    var dateMs by remember {
        mutableStateOf<Long?>(row.expiresAtEpochMs?.let { lastValidDayMs(it) })
    }
    var priceText by remember { mutableStateOf(row.priceKs?.toString() ?: "") }
    var isCredit by remember { mutableStateOf(row.isCredit) }
    var markPaid by remember { mutableStateOf(false) }
    var dontCountState by remember { mutableStateOf(dontCount) }
    var isTelegramState by remember { mutableStateOf(isTelegram) }
    var isViberState by remember { mutableStateOf(isViber) }
    var selectedPreset by remember { mutableStateOf<KeyPreset?>(null) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

    // A picked renewal preset owns GB / expiry / price — the custom fields
    // dim until it is tapped again to deselect.
    val renewalActive = selectedPreset != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_key), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.key_name)) },
                    singleLine = true,
                )
                Text(stringResource(R.string.renewal_plan), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                presets.forEach { preset ->
                    PresetRow(
                        preset = preset,
                        selected = selectedPreset == preset,
                        onClick = {
                            selectedPreset = if (selectedPreset == preset) null else preset
                        },
                    )
                }
                OutlinedTextField(
                    value = gbText,
                    onValueChange = { gbText = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_gb)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !renewalActive,
                )
                DatePickerField(
                    dateMs = dateMs,
                    enabled = !renewalActive,
                    onDatePicked = { dateMs = it },
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.key_price)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !renewalActive,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isCredit, onCheckedChange = { isCredit = it })
                    Column {
                        Text(stringResource(R.string.credit), fontSize = 14.sp)
                        Text(stringResource(R.string.credit_hint), fontSize = 12.sp, color = KhpColors.OnSurfaceMuted)
                    }
                }
                CheckBoxCard(
                    checked = dontCountState,
                    onCheckedChange = { dontCountState = it },
                    label = stringResource(R.string.dont_count),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CheckBoxCard(
                        checked = isTelegramState,
                        onCheckedChange = { isTelegramState = it },
                        label = "TG",
                        modifier = Modifier.weight(1f),
                    )
                    CheckBoxCard(
                        checked = isViberState,
                        onCheckedChange = { isViberState = it },
                        label = stringResource(R.string.viber),
                        modifier = Modifier.weight(1f),
                    )
                }
                if (row.isCredit && row.paidAtEpochMs == null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = markPaid, onCheckedChange = { markPaid = it })
                        Text(stringResource(R.string.mark_paid), fontSize = 14.sp)
                    }
                }
                if (errorRes != null) {
                    Text(stringResource(errorRes!!), color = KhpColors.Red, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val gb = gbText.trim().let { if (it.isEmpty()) null else it.toLongOrNull() }
                    if (gbText.isNotBlank() && gb == null) { errorRes = R.string.invalid_gb; return@Button }
                    val price = priceText.trim().let { if (it.isEmpty()) null else it.toLongOrNull() }
                    if (priceText.isNotBlank() && price == null) { errorRes = R.string.invalid_price; return@Button }
                    val expiresAt = dateMs?.let { ExpiryInput.night12(it) }
                    onSave(
                        name.trim(), gb, expiresAt, price, isCredit, markPaid,
                        dontCountState, isTelegramState, isViberState, selectedPreset,
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) {
                Text(
                    stringResource(if (renewalActive) R.string.create else R.string.save),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** v1.0.3: edit the three sellable presets (months / GB / price). */
@Composable
private fun PresetEditorDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    val presets by vm.presets.collectAsState()
    var rows by remember {
        mutableStateOf(
            (presets + List(3) { KeyPreset(1, 400, 4000) }).take(3)
                .map { Triple(it.months.toString(), it.gb.toString(), it.priceKs.toString()) },
        )
    }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.key_presets), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                rows.forEachIndexed { i, triple ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = triple.first,
                            onValueChange = { v -> rows = rows.toMutableList().also { it[i] = triple.copy(first = v.filter { c -> c.isDigit() }) } },
                            modifier = Modifier.weight(1f),
                            label = { Text(stringResource(R.string.preset_months)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = triple.second,
                            onValueChange = { v -> rows = rows.toMutableList().also { it[i] = triple.copy(second = v.filter { c -> c.isDigit() }) } },
                            modifier = Modifier.weight(1f),
                            label = { Text(stringResource(R.string.preset_gb)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                        )
                        OutlinedTextField(
                            value = triple.third,
                            onValueChange = { v -> rows = rows.toMutableList().also { it[i] = triple.copy(third = v.filter { c -> c.isDigit() }) } },
                            modifier = Modifier.weight(1f),
                            label = { Text(stringResource(R.string.preset_price)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                        )
                    }
                }
                if (showError) {
                    Text(stringResource(R.string.invalid_preset), color = KhpColors.Red, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val parsed = rows.mapNotNull { (m, g, p) ->
                        val months = m.toIntOrNull()
                        val gb = g.toLongOrNull()
                        val price = p.toLongOrNull()
                        if (months == null || months <= 0 || gb == null || gb <= 0 || price == null || price < 0) null
                        else KeyPreset(months, gb, price)
                    }
                    if (parsed.size != rows.size) { showError = true; return@Button }
                    vm.updatePresets(parsed)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** v1.0.7 About (sample v107-about-sample.png): 'Developed by KHP25'
 *  with three tappable contacts — Telegram Channel @KHP_Premium_KEY,
 *  Telegram Account @KHP25, Facebook Page 'KHP Outline VPN Premium Keys'
 *  — version + the existing privacy line. NO GitHub / source-code link
 *  anywhere, and NEVER the user's real name — KHP25 only. */
@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text(
                    stringResource(R.string.version_label, BuildConfig.VERSION_NAME),
                    color = KhpColors.OnSurfaceMuted,
                    fontSize = 14.sp,
                )
                HorizontalDivider(color = KhpColors.SurfaceHigh)
                Text(stringResource(R.string.developed_by), color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
                Text("KHP25", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                HorizontalDivider(color = KhpColors.SurfaceHigh)
                Text(stringResource(R.string.telegram_channel), color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
                Text(
                    text = "@KHP_Premium_KEY",
                    color = KhpColors.Lime,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.clickable { openUrl("https://t.me/KHP_Premium_KEY") },
                )
                Text(stringResource(R.string.telegram_account), color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
                Text(
                    text = "@KHP25",
                    color = KhpColors.Lime,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.clickable { openUrl("https://t.me/KHP25") },
                )
                Text(stringResource(R.string.facebook_page), color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
                Text(
                    text = "KHP Outline VPN Premium Keys",
                    color = KhpColors.Lime,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    modifier = Modifier.clickable { openUrl("https://www.facebook.com/KHPOutlineVpnPremiumKeys") },
                )
                Spacer(Modifier.height(4.dp))
                Text(stringResource(R.string.about_privacy), color = KhpColors.OnSurfaceMuted, fontSize = 14.sp)
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

/** v1.0.8: in-app update dialog. Idle shows the release notes with
 *  Update / Later; while downloading it shows a linear progress bar +
 *  percent and cannot be dismissed; on failure it shows a short error
 *  with a Close button; on success the Activity fires the system install
 *  prompt and dismisses the dialog (see AppNav). */
@Composable
private fun UpdateDialog(
    release: AppUpdate.ReleaseInfo,
    downloadState: UpdateDownloadState,
    onDismiss: () -> Unit,
    onUpdate: () -> Unit,
    onCloseAfterFailure: () -> Unit,
) {
    val downloading = downloadState is UpdateDownloadState.Downloading
    val failed = downloadState is UpdateDownloadState.Failed
    val notes = remember(release.body) { AppUpdate.notesPreview(release.body) }
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = {
            Text(
                stringResource(R.string.update_available, release.tag),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                when (downloadState) {
                    is UpdateDownloadState.Downloading -> {
                        val progress = downloadState.progress
                        if (progress != null) {
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = KhpColors.Lime,
                                trackColor = KhpColors.SurfaceHigh,
                            )
                            Text(
                                "${(progress * 100).toInt()}%",
                                color = KhpColors.OnSurfaceMuted,
                                fontSize = 14.sp,
                            )
                        } else {
                            LinearProgressIndicator(
                                modifier = Modifier.fillMaxWidth(),
                                color = KhpColors.Lime,
                                trackColor = KhpColors.SurfaceHigh,
                            )
                            Text(
                                stringResource(R.string.update_downloading),
                                color = KhpColors.OnSurfaceMuted,
                                fontSize = 14.sp,
                            )
                        }
                    }
                    is UpdateDownloadState.Failed -> {
                        Text(
                            stringResource(R.string.update_download_failed),
                            color = KhpColors.Red,
                            fontSize = 14.sp,
                        )
                    }
                    else -> {
                        if (notes.isNotBlank()) {
                            Text(notes, fontSize = 14.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                failed -> TextButton(onClick = onCloseAfterFailure) {
                    Text(stringResource(R.string.close))
                }
                downloading -> Unit
                downloadState is UpdateDownloadState.Downloaded -> Unit
                else -> Button(
                    onClick = onUpdate,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = KhpColors.Lime,
                        contentColor = Color.Black,
                    ),
                ) { Text(stringResource(R.string.update_update), fontWeight = FontWeight.Bold) }
            }
        },
        dismissButton = {
            if (!downloading && !failed && downloadState !is UpdateDownloadState.Downloaded) {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.update_later)) }
            }
        },
    )
}

/** v1.0.7: the server's CENTERED long-press card (sample
 *  v107-server-pin-sample.png) — rows in this exact order: Copy API URL /
 *  Edit Server / Rename / Pin (or Unpin when pinned) / Backup &amp; restore
 *  / Delete. */
@Composable
private fun ServerMenuDialog(
    server: ServerEntity,
    onDismiss: () -> Unit,
    onCopyApiUrl: () -> Unit,
    onEditServer: () -> Unit,
    onRenameServer: () -> Unit,
    onTogglePin: () -> Unit,
    onServerBackup: () -> Unit,
    onDeleteServer: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = server.displayName.ifBlank { server.serverName },
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                HorizontalDivider(color = KhpColors.SurfaceHigh, modifier = Modifier.padding(vertical = 12.dp))
                MenuRow(text = stringResource(R.string.copy_api_url), textColor = KhpColors.OnBackground, onClick = onCopyApiUrl)
                MenuRow(text = stringResource(R.string.edit_server), textColor = KhpColors.OnBackground, onClick = onEditServer)
                MenuRow(text = stringResource(R.string.rename), textColor = KhpColors.OnBackground, onClick = onRenameServer)
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onTogglePin).padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Filled.PushPin,
                        contentDescription = null,
                        tint = KhpColors.Lime,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(if (server.pinned) R.string.unpin else R.string.pin),
                        fontSize = 16.sp,
                        color = KhpColors.OnBackground,
                    )
                }
                MenuRow(text = stringResource(R.string.backup_title), textColor = KhpColors.OnBackground, onClick = onServerBackup)
                MenuRow(text = stringResource(R.string.delete), textColor = KhpColors.Red, onClick = onDeleteServer)
            }
        }
    }
}

/** v1.0.7: per-server Backup &amp; restore (sample
 *  v107-server-backup-sample.png) — 'Export this server' (lime pill) +
 *  'Import to this server' (outline pill); only that server's keys are
 *  in the file. */
@Composable
private fun ServerBackupDialog(
    server: ServerEntity,
    onDismiss: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = server.displayName.ifBlank { server.serverName },
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.backup_title),
                    color = KhpColors.OnSurfaceMuted,
                    fontSize = 14.sp,
                )
                HorizontalDivider(color = KhpColors.SurfaceHigh, modifier = Modifier.padding(vertical = 12.dp))
                Button(
                    onClick = onExport,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                ) { Text(stringResource(R.string.export_this_server), fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onImport,
                    modifier = Modifier.fillMaxWidth(),
                    border = androidx.compose.foundation.BorderStroke(1.dp, KhpColors.Lime),
                ) {
                    Text(stringResource(R.string.import_to_this_server), color = KhpColors.Lime, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.server_backup_hint),
                    color = KhpColors.OnSurfaceMuted,
                    fontSize = 13.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun RenameServerDialog(vm: MainViewModel, serverId: String, onDismiss: () -> Unit) {
    val servers by vm.servers.collectAsState()
    val server = servers.firstOrNull { it.id == serverId }
    var name by remember { mutableStateOf(server?.displayName ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_server), fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.server_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) vm.updateServerSettings(serverId, displayName = name.trim()); onDismiss() },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** v1.0.4: rename + replace the Management API URL (the server was
 *  reinstalled and its URL changed). The new URL is validated against the
 *  server before it is saved. */
@Composable
private fun EditServerDialog(vm: MainViewModel, serverId: String, onDismiss: () -> Unit) {
    val servers by vm.servers.collectAsState()
    val server = servers.firstOrNull { it.id == serverId }
    var name by remember { mutableStateOf(server?.displayName ?: "") }
    var apiUrl by remember { mutableStateOf<String?>(null) }
    var trust by remember { mutableStateOf(server?.trustSelfSigned ?: false) }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    var errorDetails by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    LaunchedEffect(serverId) {
        apiUrl = vm.getServerApiUrl(serverId) ?: ""
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_server), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.server_name)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = apiUrl ?: "",
                    onValueChange = { apiUrl = it; errorRes = null; errorDetails = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.api_url_label)) },
                    singleLine = false,
                    minLines = 2,
                )
                Text(stringResource(R.string.new_api_url_hint), color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = trust, onCheckedChange = { trust = it })
                    Text(stringResource(R.string.trust_self_signed), fontSize = 14.sp)
                }
                if (errorRes != null) {
                    Text(text = stringResource(errorRes!!), color = KhpColors.Red, fontSize = 14.sp)
                    if (errorDetails != null) {
                        Spacer(Modifier.height(4.dp))
                        Text(text = errorDetails!!, color = KhpColors.Red, fontSize = 12.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isBlank()) return@Button
                    busy = true
                    vm.updateServerApiUrl(serverId, name.trim(), apiUrl ?: "", trust) { ok, err, details ->
                        busy = false
                        if (ok) onDismiss() else { errorRes = err; errorDetails = details }
                    }
                },
                enabled = !busy && apiUrl != null,
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) {
                if (busy) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.Black, strokeWidth = 2.dp)
                else Text(stringResource(R.string.save), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ServerSettingsDialog(vm: MainViewModel, serverId: String, onDismiss: () -> Unit) {
    val servers by vm.servers.collectAsState()
    val server = servers.firstOrNull { it.id == serverId }
    var domain by remember { mutableStateOf(server?.shareDomain ?: "") }
    var trust by remember { mutableStateOf(server?.trustSelfSigned ?: false) }
    var domainError by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.server_settings), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = domain, onValueChange = { domain = it; domainError = false },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.share_domain)) },
                    singleLine = true,
                )
                Text(stringResource(R.string.share_domain_hint), color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
                if (domainError) {
                    Text(stringResource(R.string.share_domain_invalid), color = KhpColors.Red, fontSize = 14.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = trust, onCheckedChange = { trust = it })
                    Text(stringResource(R.string.trust_self_signed), fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val d = domain.trim()
                    if (d.isNotEmpty() && (d.contains("://") || d.contains('/') || d.contains(':'))) {
                        domainError = true
                        return@Button
                    }
                    vm.updateServerSettings(serverId, shareDomain = d.ifEmpty { null }, trustSelfSigned = trust)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun ConfirmDialog(
    titleRes: Int,
    bodyRes: Int? = null,
    bodyText: String? = null,
    confirmRes: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes), fontWeight = FontWeight.Bold) },
        text = { Text(bodyText ?: stringResource(bodyRes!!)) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Red, contentColor = Color.White),
            ) { Text(stringResource(confirmRes), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

// -------------------------------------------------------------- settings ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    vm: MainViewModel,
    onBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    darkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    presets: List<KeyPreset>,
    onEditPresets: () -> Unit,
    hideExpired: Boolean,
    onToggleHideExpired: (Boolean) -> Unit,
    onUpdateAvailable: (AppUpdate.ReleaseInfo) -> Unit,
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    var lang by remember {
        val prefs = context.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
        mutableStateOf(prefs.getString("language", "") ?: "")
    }
    // v1.0.4: App Lock (PIN) state.
    var lockEnabled by remember { mutableStateOf(App.isAppLockEnabled(app)) }
    var showSetPin by remember { mutableStateOf(false) }
    var showEnterPin by remember { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = null) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = KhpColors.Background),
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(stringResource(R.string.language), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            LanguageOption("my", stringResource(R.string.language_burmese), lang) {
                lang = it; App.setLanguage(context.applicationContext as android.app.Application, it)
            }
            LanguageOption("en", stringResource(R.string.language_english), lang) {
                lang = it; App.setLanguage(context.applicationContext as android.app.Application, it)
            }
            LanguageOption("", stringResource(R.string.language_system), lang) {
                lang = it; App.setLanguage(context.applicationContext as android.app.Application, it)
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.appearance), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            LanguageOption("dark", stringResource(R.string.dark_mode), if (darkMode) "dark" else "light") {
                onToggleDarkMode(true)
            }
            LanguageOption("light", stringResource(R.string.light_mode), if (darkMode) "dark" else "light") {
                onToggleDarkMode(false)
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.security), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.app_lock), fontSize = 16.sp)
                    Text(stringResource(R.string.app_lock_hint), fontSize = 13.sp, color = KhpColors.OnSurfaceMuted)
                }
                Switch(
                    checked = lockEnabled,
                    onCheckedChange = { want ->
                        if (want) showSetPin = true else showEnterPin = true
                    },
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.hide_expired), fontSize = 16.sp)
                }
                Switch(checked = hideExpired, onCheckedChange = onToggleHideExpired)
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.key_presets), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            presets.forEach { preset ->
                Text(
                    text = "${preset.months}M • ${preset.gb} GB — ${UsageFormat.formatKs(preset.priceKs)} Ks",
                    color = KhpColors.OnSurfaceMuted,
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onEditPresets) { Text(stringResource(R.string.edit_presets)) }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.backup_title), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(stringResource(R.string.backup_warning), color = KhpColors.Amber, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onExport,
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.backup_export), fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = onImport) { Text(stringResource(R.string.backup_import)) }
            Spacer(Modifier.height(16.dp))
            // v1.0.7: Auto backup (Telegram) — the bot token and chat IDs
            // are entered once by the user on this phone and stored
            // encrypted; they are NEVER prefilled or hardcoded. The toggle
            // schedules / cancels the daily worker; 'Backup now' sends
            // every server's file immediately.
            Text(stringResource(R.string.auto_backup_title), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            var autoSettings by remember { mutableStateOf<AutoBackupSettings?>(null) }
            LaunchedEffect(Unit) {
                autoSettings = withContext(Dispatchers.IO) { loadAutoBackupSettings(context) }
            }
            autoSettings?.let { settings ->
                fun save(next: AutoBackupSettings) {
                    autoSettings = next
                    scope.launch(Dispatchers.IO) { saveAutoBackupSettings(context, next) }
                }
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.auto_backup_enabled), fontSize = 16.sp)
                        Text(stringResource(R.string.auto_backup_hint), fontSize = 13.sp, color = KhpColors.OnSurfaceMuted)
                    }
                    Switch(
                        checked = settings.enabled,
                        onCheckedChange = { want ->
                            save(settings.copy(enabled = want))
                            if (want) scheduleAutoBackup(context) else cancelAutoBackup(context)
                        },
                    )
                }
                OutlinedTextField(
                    value = settings.botToken,
                    onValueChange = { save(settings.copy(botToken = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.auto_backup_bot_token)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = settings.chatId1,
                    onValueChange = { save(settings.copy(chatId1 = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.auto_backup_chat_id_1)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = settings.chatId2,
                    onValueChange = { save(settings.copy(chatId2 = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.auto_backup_chat_id_2)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = { vm.backupNow() },
                    colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                ) { Text(stringResource(R.string.auto_backup_now), fontWeight = FontWeight.Bold) }
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.about), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(stringResource(R.string.about_text), color = KhpColors.OnSurfaceMuted)
            // v1.0.8: in-app update — manual check. A manual check may
            // speak (latest / offline toasts); the automatic launch check
            // stays silent (see AppNav).
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.update_title), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Spacer(Modifier.height(8.dp))
            var checkingUpdate by remember { mutableStateOf(false) }
            OutlinedButton(
                onClick = {
                    if (checkingUpdate) return@OutlinedButton
                    checkingUpdate = true
                    vm.checkForUpdate(manual = true) { result ->
                        checkingUpdate = false
                        when (result) {
                            is UpdateCheckResult.Available -> onUpdateAvailable(result.release)
                            UpdateCheckResult.UpToDate -> Toast.makeText(
                                context,
                                context.getString(R.string.update_latest),
                                Toast.LENGTH_SHORT,
                            ).show()
                            UpdateCheckResult.Offline -> Toast.makeText(
                                context,
                                context.getString(R.string.update_offline),
                                Toast.LENGTH_SHORT,
                            ).show()
                            UpdateCheckResult.Failed -> Toast.makeText(
                                context,
                                context.getString(R.string.update_check_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                },
                enabled = !checkingUpdate,
            ) { Text(stringResource(R.string.update_check)) }
        }
        if (showSetPin) {
            SetPinDialog(
                onDismiss = { showSetPin = false },
                onSet = { pin ->
                    app.secureStore.putPinHash(PinLock.hashPin(pin))
                    App.setAppLockEnabled(app, true)
                    lockEnabled = true
                    showSetPin = false
                },
            )
        }
        if (showEnterPin) {
            EnterPinDialog(
                onDismiss = { showEnterPin = false },
                onVerified = {
                    app.secureStore.removePinHash()
                    App.setAppLockEnabled(app, false)
                    lockEnabled = false
                    showEnterPin = false
                },
            )
        }
    }
}

/** v1.0.4: set a new 4-digit PIN (PIN + confirm must match). */
@Composable
private fun SetPinDialog(onDismiss: () -> Unit, onSet: (String) -> Unit) {
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_pin_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = pin,
                    onValueChange = { pin = it.filter { c -> c.isDigit() }.take(4) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.pin_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = { confirm = it.filter { c -> c.isDigit() }.take(4) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.confirm_pin_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                )
                if (errorRes != null) {
                    Text(stringResource(errorRes!!), color = KhpColors.Red, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!PinLock.isValidPin(pin)) { errorRes = R.string.pin_invalid; return@Button }
                    if (pin != confirm) { errorRes = R.string.pin_mismatch; return@Button }
                    onSet(pin)
                },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** v1.0.4: enter the current PIN (to turn the lock off). Verifies on the 4th digit. */
@Composable
private fun EnterPinDialog(onDismiss: () -> Unit, onVerified: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    var pin by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.enter_pin_title), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = pin,
                    onValueChange = {
                        val digits = it.filter { c -> c.isDigit() }.take(4)
                        pin = digits
                        wrong = false
                        if (digits.length == 4) {
                            val hash = app.secureStore.getPinHash()
                            if (hash != null && PinLock.verifyPin(digits, hash)) onVerified()
                            else { wrong = true; pin = "" }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.pin_label)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    isError = wrong,
                )
                if (wrong) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.wrong_pin), color = KhpColors.Red, fontSize = 14.sp)
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun LanguageOption(tag: String, label: String, selected: String, onSelect: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onSelect(tag) }.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected == tag, onClick = { onSelect(tag) })
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 16.sp)
        if (selected == tag) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.Filled.Check, contentDescription = null, tint = KhpColors.Lime)
        }
    }
}

// ---------------------------------------------------------------- helpers ---

@Composable
private fun stringResource(resId: Int, vararg args: Any): String {
    val context = LocalContext.current
    return if (args.isEmpty()) context.getString(resId) else context.getString(resId, *args)
}

private fun copyText(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    cm.setPrimaryClip(ClipData.newPlainText("KHP Outline key", text))
}
