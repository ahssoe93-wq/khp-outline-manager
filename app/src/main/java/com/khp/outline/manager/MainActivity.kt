package com.khp.outline.manager

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.khp.outline.manager.data.AutoBackupEntry
import com.khp.outline.manager.data.AutoBackupSettings
import com.khp.outline.manager.data.BackupCodec
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.SaleRecord
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.data.PREFS_NOTIF_OFF_REMINDER_SHOWN
import com.khp.outline.manager.data.areAlertNotificationsEnabled
import com.khp.outline.manager.data.canPostNotifications
import com.khp.outline.manager.data.loadAutoBackupSettings
import com.khp.outline.manager.data.saveAutoBackupSettings
import com.khp.outline.manager.data.buildInstallIntent
import com.khp.outline.manager.domain.AppUpdate
import com.khp.outline.manager.domain.AutoName
import com.khp.outline.manager.domain.BiometricState
import com.khp.outline.manager.domain.LockMethod
import com.khp.outline.manager.domain.buildSalesCsv
import com.khp.outline.manager.domain.decideLockMethod
import com.khp.outline.manager.domain.fingerprintCanBeOffered
import com.khp.outline.manager.domain.parseBulkNames
import com.khp.outline.manager.domain.ExpiryInput
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.MoveKey
import com.khp.outline.manager.domain.PinLock
import com.khp.outline.manager.domain.SaleRow
import com.khp.outline.manager.domain.SalesTotals
import com.khp.outline.manager.domain.ServerStats
import com.khp.outline.manager.domain.SsLink
import com.khp.outline.manager.domain.computeServerStats
import com.khp.outline.manager.domain.isDuplicateKeyName
import com.khp.outline.manager.domain.BigDialogHeader
import com.khp.outline.manager.domain.UnpaidCreditKey
import com.khp.outline.manager.domain.bigDialogHeader
import com.khp.outline.manager.domain.creditSaleRows
import com.khp.outline.manager.domain.groupUnpaidCredit
import com.khp.outline.manager.domain.summarizeCredit
import com.khp.outline.manager.domain.totalsHeaderText
import com.khp.outline.manager.domain.UsageAlertReason
import com.khp.outline.manager.domain.UsageFormat
import com.khp.outline.manager.domain.closedDays
import com.khp.outline.manager.domain.dayStartMs
import com.khp.outline.manager.domain.daysBetween
import com.khp.outline.manager.domain.formatDayLabel
import com.khp.outline.manager.domain.formatShortDay
import com.khp.outline.manager.domain.formatMonthLabel
import com.khp.outline.manager.domain.lastValidDayMs
import com.khp.outline.manager.domain.saleRows
import com.khp.outline.manager.domain.salesForDay
import com.khp.outline.manager.domain.salesForMonth
import com.khp.outline.manager.domain.summarizeSales
import com.khp.outline.manager.repository.KeyRow
import com.khp.outline.manager.ui.KhpColors
import com.khp.outline.manager.ui.KhpTheme
import com.khp.outline.manager.ui.QrCode
import com.khp.outline.manager.worker.AUTO_BACKUP_UNIQUE_WORK_NAME_2
import com.khp.outline.manager.worker.cancelAutoBackup
import com.khp.outline.manager.worker.cancelAutoBackupSecond
import com.khp.outline.manager.worker.cancelDailySalesReport
import com.khp.outline.manager.worker.rescheduleAutoBackup
import com.khp.outline.manager.worker.scheduleAutoBackup
import com.khp.outline.manager.worker.scheduleAutoBackups
import com.khp.outline.manager.worker.scheduleDailySalesReport
import java.io.File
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

    /**
     * v1.0.17 (item 7): the pending app-shortcut action ("add_key" /
     * "backup_now" / "daily_sales", the host of the khp:// deep link
     * the shortcut fires). Set from the launch intent in [onCreate]
     * and from [onNewIntent] when the app is already running (see
     * singleTop in the manifest); AppNav consumes it once by calling
     * [consumeShortcutAction].
     */
    private var shortcutAction by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        shortcutAction = intent?.data?.host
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
                        shortcutAction = shortcutAction,
                        onShortcutConsumed = { shortcutAction = null },
                    )
                } else {
                    LockScreen(onUnlock = { unlocked = true })
                }
            }
        }
    }

    /**
     * v1.0.17 (item 7): a shortcut tap while the app is already
     * running (singleTop) — replace the intent and re-route it, so
     * the shortcut works from anywhere, not just a cold launch.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        shortcutAction = intent.data?.host
    }
}

/**
 * v1.0.4 App Lock: PIN gate shown on launch when the lock is enabled.
 *
 * v1.0.16 (Phase 2, item 3): when fingerprint unlock is ON and the
 * device has enrolled biometrics (API 28+), the fingerprint prompt is
 * offered FIRST — once automatically on launch, and again from the
 * "Use fingerprint" button. Any failure, cancel, or "Use PIN" falls
 * back to the PIN field below; the PIN hash is never touched by the
 * fingerprint path (fingerprint only unlocks, it never replaces or
 * reveals the PIN). API 24-27 and devices without enrolled
 * biometrics are PIN-only.
 */
@Composable
private fun LockScreen(onUnlock: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    var fingerprintFailed by remember { mutableStateOf(false) }
    var biometricTried by remember { mutableStateOf(false) }
    val method = decideLockMethod(
        fingerprintEnabled = App.isFingerprintUnlockEnabled(app),
        pinSet = app.secureStore.getPinHash() != null,
        state = biometricState(context),
        sdkInt = Build.VERSION.SDK_INT,
    )
    // Offer fingerprint once, automatically, when the lock screen opens.
    LaunchedEffect(method) {
        if (method == LockMethod.FINGERPRINT_FIRST && !biometricTried) {
            biometricTried = true
            showBiometricPrompt(
                activity = context as? Activity ?: return@LaunchedEffect,
                onSuccess = onUnlock,
                onFailed = { fingerprintFailed = true },
                onFallback = { /* PIN field below stays — nothing to do */ },
            )
        }
    }
    Column(
        modifier = Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(text = stringResource(R.string.unlock_title), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        if (method == LockMethod.FINGERPRINT_FIRST) {
            Button(
                onClick = {
                    fingerprintFailed = false
                    showBiometricPrompt(
                        activity = context as? Activity ?: return@Button,
                        onSuccess = onUnlock,
                        onFailed = { fingerprintFailed = true },
                        onFallback = { /* PIN field below stays */ },
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(stringResource(R.string.use_fingerprint), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            if (fingerprintFailed) {
                Spacer(Modifier.height(8.dp))
                Text(stringResource(R.string.fingerprint_failed), color = KhpColors.Red, fontSize = 14.sp)
            }
            Spacer(Modifier.height(16.dp))
        }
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

/** v1.0.16 (Phase 2, item 3): the device's biometric state, mapped from BiometricManager. API < 28 has no framework prompt. */
private fun biometricState(context: Context): BiometricState {
    if (Build.VERSION.SDK_INT < 28) return BiometricState.UNAVAILABLE
    val manager = context.getSystemService(BiometricManager::class.java)
        ?: return BiometricState.UNAVAILABLE
    val code = if (Build.VERSION.SDK_INT >= 30) {
        manager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG)
    } else {
        @Suppress("DEPRECATION")
        manager.canAuthenticate()
    }
    return when (code) {
        BiometricManager.BIOMETRIC_SUCCESS -> BiometricState.AVAILABLE
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BiometricState.NONE_ENROLLED
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BiometricState.NO_HARDWARE
        else -> BiometricState.UNAVAILABLE
    }
}

/**
 * v1.0.16 (Phase 2, item 3): one framework BiometricPrompt attempt
 * (android.hardware.biometrics, API 28+, no new dependency).
 * Success unlocks; a failed match reports via [onFailed] (the system
 * prompt stays open for retries); any error, cancel, or "Use PIN"
 * reports via [onFallback] — the PIN field is the fallback in all
 * cases. The prompt never sees, changes, or reveals the PIN hash.
 */
private fun showBiometricPrompt(
    activity: Activity,
    onSuccess: () -> Unit,
    onFailed: () -> Unit,
    onFallback: () -> Unit,
) {
    if (Build.VERSION.SDK_INT < 28) {
        onFallback()
        return
    }
    val executor = ContextCompat.getMainExecutor(activity)
    val prompt = BiometricPrompt.Builder(activity)
        .setTitle(activity.getString(R.string.unlock_title))
        .setSubtitle(activity.getString(R.string.fingerprint_hint))
        .setNegativeButton(activity.getString(R.string.use_pin), executor) { _, _ -> onFallback() }
        .build()
    prompt.authenticate(
        CancellationSignal(),
        executor,
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                onFallback()
            }

            override fun onAuthenticationFailed() {
                onFailed()
            }
        },
    )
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
    /** v1.0.13: a newer release exists, but its APK is not attached yet. */
    data class UpdateNoAsset(val release: AppUpdate.ReleaseInfo) : Dialog
    /** v1.0.7: bulk delete of expired keys (count shown first). */
    data class DeleteExpired(val serverId: String, val count: Int) : Dialog
    /** v1.0.18 (item 7): bulk move — pick the destination server. */
    data class MoveAllPick(val serverId: String) : Dialog
    /** v1.0.18 (item 7): bulk move — confirm source -> destination. */
    data class MoveAllConfirm(val sourceServerId: String, val targetServerId: String, val count: Int) : Dialog
    /** v1.0.18 (item 7): bulk move — "12/23 moved" progress. */
    data class MoveAllProgress(val sourceServerId: String, val targetServerId: String) : Dialog
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppNav(
    vm: MainViewModel,
    darkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    /** v1.0.17 (item 7): the pending app-shortcut action, if any. */
    shortcutAction: String? = null,
    /** v1.0.17 (item 7): called once the shortcut has been routed. */
    onShortcutConsumed: () -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val selectedServerId by vm.selectedServerId.collectAsState()
    val servers by vm.servers.collectAsState()
    val allKeys by vm.allKeys.collectAsState()
    val presets by vm.presets.collectAsState()
    val allSales by vm.allSales.collectAsState()
    // v1.0.16 (item 9): Exp toggle, for the QR / Change-server dialogs.
    val showExpSuffix by vm.showExpSuffix.collectAsState()
    // v1.0.18 (item 3): a restored file's locked bot entries.
    val pendingBackupSecrets by vm.pendingBackupSecrets.collectAsState()
    // v1.0.18 (item 7): the bulk-move run (progress dialog).
    val moveAllState by vm.moveAllState.collectAsState()
    // v1.0.9: the drawer totals line + unpaid-credit section read all sales.
    LaunchedEffect(Unit) { vm.loadAllSales() }
    val todayTotals = remember(allSales) {
        summarizeSales(salesForDay(allSales, dayStartMs(System.currentTimeMillis())))
    }
    val unpaidCredits = remember(allKeys) {
        allKeys.filter { it.isCredit && it.paidAtEpochMs == null }.map {
            UnpaidCreditKey(
                it.serverId, it.keyId, it.name, it.createdAtEpochMs,
                it.dataLimitBytes, it.expiresAtEpochMs, it.priceKs,
            )
        }
    }
    // v1.0.12: today's unpaid-credit totals for the drawer subtitle —
    // credit keys issued today, still unpaid.
    val todayCreditTotals = remember(unpaidCredits, presets) {
        summarizeTodayCredit(unpaidCredits, presets)
    }
    var showSettings by remember { mutableStateOf(false) }
    // v1.0.7: Daily Sales + Expiring soon are top-level screens from the drawer.
    var showDailySales by remember { mutableStateOf(false) }
    var showExpiringSoon by remember { mutableStateOf(false) }
    // v1.0.10: unpaid credit gets its own screen too — the drawer keeps a
    // single row; the day-grouped list lives on the screen.
    var showUnpaidCredit by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<Dialog>(Dialog.None) }
    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
    val closeDrawer: () -> Unit = { scope.launch { drawerState.close() } }

    // v1.0.4: the phone Back button navigates inside the app first — dialog,
    // drawer, daily sales / expiring, settings, then back to All servers.
    // It exits only at the root.
    val backBlocked = dialog != Dialog.None || drawerState.isOpen || showSettings ||
        showDailySales || showExpiringSoon || showUnpaidCredit || selectedServerId != null
    BackHandler(enabled = backBlocked) {
        when {
            dialog != Dialog.None -> dialog = Dialog.None
            drawerState.isOpen -> closeDrawer()
            showExpiringSoon -> showExpiringSoon = false
            showUnpaidCredit -> showUnpaidCredit = false
            showDailySales -> showDailySales = false
            showSettings -> showSettings = false
            selectedServerId != null -> vm.selectServer(null)
        }
    }

    // v1.0.17 (item 7): app shortcuts — route once, then consume:
    // Daily sales opens its screen; Backup now sends immediately;
    // Add key opens the Add Key dialog once a server is selected
    // (the last-selected server is restored by the ViewModel; with
    // none selected yet, the first server is picked). With no server
    // at all the action stays pending until one exists.
    LaunchedEffect(shortcutAction, selectedServerId, servers) {
        when (shortcutAction) {
            "daily_sales" -> {
                showDailySales = true
                onShortcutConsumed()
            }
            "backup_now" -> {
                vm.backupNow()
                onShortcutConsumed()
            }
            "add_key" -> {
                if (selectedServerId != null) {
                    dialog = Dialog.AddKey
                    onShortcutConsumed()
                } else if (servers.isNotEmpty()) {
                    vm.selectServer(servers.first().id)
                }
            }
            else -> Unit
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

    // v1.0.8: automatic update check — on EVERY launch (v1.0.13: the
    // once-a-day throttle is gone), silent unless a newer version is
    // found, and it never interrupts an open dialog. A newer release
    // with no APK asset shows the plain no-asset dialog instead of a
    // generic failure. The banner state is set by the ViewModel itself.
    LaunchedEffect(Unit) {
        vm.checkForUpdate(manual = false) { result ->
            when (result) {
                is UpdateCheckResult.Available -> {
                    if (dialog == Dialog.None) dialog = Dialog.UpdateAvailable(result.release)
                }
                is UpdateCheckResult.NoAsset -> {
                    if (dialog == Dialog.None) dialog = Dialog.UpdateNoAsset(result.release)
                }
                else -> Unit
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

    // v1.0.16 (Phase 3, item 3): server-down alerts need the runtime
    // notification permission on Android 13+ — requested from Settings
    // when the user turns the toggle on; granting it enables the
    // toggle (denying leaves it off, no toast spam).
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) vm.setServerDownAlertsEnabled(true)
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
    // v1.0.13: enable/disable from the key menu — flips the key on/off
    // (server limit 0 / restore remembered limit) with a toast.
    val onToggleKey: (KeyRow) -> Unit = { row -> vm.toggleKeyDisabled(row) }
    // v1.0.15: Renew opens the SAME Edit dialog — its "Renewal plan"
    // section is the existing renewal flow: pick a preset, Create
    // extends in place (from the old expiry if still future, else
    // from today), fresh GB limit each renewal, GB never adds, and it
    // counts as a sale. Same password/link, longer expiry.
    val onRenewKey: (KeyRow) -> Unit = { row -> onEditKey(row) }
    // v1.0.15: Share sends the tagged link straight to Telegram (or
    // any app) through the Android share sheet — no copy-paste.
    val onShareKey: (KeyRow) -> Unit = { row -> shareKeyLink(context, row) }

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
                onUnpaidCredit = { closeDrawer(); showUnpaidCredit = true },
                onAbout = { closeDrawer(); dialog = Dialog.About },
                onSettings = { closeDrawer(); showSettings = true },
                todayTotals = todayTotals,
                todayCreditTotals = todayCreditTotals,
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
                onUpdateNoAsset = { release -> dialog = Dialog.UpdateNoAsset(release) },
                onRequestNotificationPermission = {
                    notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
            )
            showDailySales -> DailySalesScreen(
                vm = vm,
                onBack = { showDailySales = false },
            )
            showExpiringSoon -> ExpiringSoonScreen(
                vm = vm,
                onBack = { showExpiringSoon = false },
            )
            showUnpaidCredit -> UnpaidCreditScreen(
                unpaidCredits = unpaidCredits,
                onMarkPaid = { serverId, keyId -> vm.markKeyPaid(serverId, keyId) },
                onBack = { showUnpaidCredit = false },
                serverNames = servers.associate { it.id to it.displayName.ifBlank { it.serverName } },
                presets = presets,
            )
            selectedServerId == null -> ServersScreen(
                vm = vm,
                onOpenDrawer = openDrawer,
                onOpenServer = { vm.selectServer(it) },
                onAddServer = { dialog = Dialog.AddServer },
                onCopyKey = onCopyKey,
                onEditKey = onEditKey,
                onDeleteKey = onDeleteKey,
                onQrKey = onQrKey,
                onChangeServer = onChangeServer,
                onToggleKey = onToggleKey,
                onRenewKey = onRenewKey,
                onShareKey = onShareKey,
            )
            else -> {
                val serverId = selectedServerId!!
                KeysScreen(
                    vm = vm,
                    serverId = serverId,
                    onOpenDrawer = openDrawer,
                    onAddKey = { dialog = Dialog.AddKey },
                    onCopyKey = onCopyKey,
                    onEditKey = onEditKey,
                    onDeleteKey = onDeleteKey,
                    onQrKey = onQrKey,
                    onChangeServer = onChangeServer,
                    onToggleKey = onToggleKey,
                    onRenewKey = onRenewKey,
                    onShareKey = onShareKey,
                    onShowUpdate = { release -> dialog = Dialog.UpdateAvailable(release) },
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
        Dialog.About -> AboutDialog(
            onDismiss = { dialog = Dialog.None },
            vm = vm,
            onUpdateAvailable = { release -> dialog = Dialog.UpdateAvailable(release) },
            onUpdateNoAsset = { release -> dialog = Dialog.UpdateNoAsset(release) },
        )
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
                // v1.0.16 (item 9): expired-key count for this server,
                // for the moved "Delete expired keys" row.
                expiredCount = run {
                    val now = System.currentTimeMillis()
                    allKeys.count { it.serverId == d.serverId && it.expiresAtEpochMs != null && it.expiresAtEpochMs < now }
                },
                onDeleteExpired = { count -> dialog = Dialog.DeleteExpired(d.serverId, count) },
                // v1.0.18 (item 7): key count for the "Move all keys"
                // row (hidden when the server has no keys).
                keyCount = allKeys.count { it.serverId == d.serverId },
                onMoveAllKeys = { dialog = Dialog.MoveAllPick(d.serverId) },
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
        is Dialog.QrKey -> QrCodeDialog(row = d.row, onDismiss = { dialog = Dialog.None }, showExpSuffix = showExpSuffix)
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
                showExpSuffix = showExpSuffix,
            )
        }
        is Dialog.DeleteExpired -> ConfirmDialog(
            titleRes = R.string.delete_expired_keys,
            bodyText = context.getString(R.string.delete_expired_confirm, d.count),
            confirmRes = R.string.delete,
            onDismiss = { dialog = Dialog.None },
            onConfirm = { vm.deleteExpiredKeys(d.serverId); dialog = Dialog.None },
        )
        // v1.0.18 (item 7): bulk move — pick destination, confirm,
        // then the progress dialog (driven by vm.moveAllState).
        is Dialog.MoveAllPick -> {
            val server = servers.firstOrNull { it.id == d.serverId }
            if (server != null) MoveAllPickDialog(
                sourceServer = server,
                servers = servers,
                onDismiss = { dialog = Dialog.None },
                onPick = { targetId ->
                    val count = allKeys.count { it.serverId == d.serverId }
                    dialog = Dialog.MoveAllConfirm(d.serverId, targetId, count)
                },
            ) else dialog = Dialog.None
        }
        is Dialog.MoveAllConfirm -> {
            val source = servers.firstOrNull { it.id == d.sourceServerId }
            val target = servers.firstOrNull { it.id == d.targetServerId }
            if (source != null && target != null) MoveAllConfirmDialog(
                sourceName = source.displayName.ifBlank { source.serverName },
                targetName = target.displayName.ifBlank { target.serverName },
                count = d.count,
                onDismiss = { dialog = Dialog.None },
                onMove = {
                    vm.startMoveAllKeys(d.sourceServerId, d.targetServerId)
                    dialog = Dialog.MoveAllProgress(d.sourceServerId, d.targetServerId)
                },
            ) else dialog = Dialog.None
        }
        is Dialog.MoveAllProgress -> MoveAllProgressDialog(
            state = moveAllState,
            onDismiss = { dialog = Dialog.None },
            onDone = { vm.clearMoveAllState(); dialog = Dialog.None },
        )
        is Dialog.UpdateAvailable -> UpdateDialog(
            release = d.release,
            downloadState = downloadState,
            onDismiss = { dialog = Dialog.None },
            onUpdate = { vm.downloadUpdate(d.release) },
            onCloseAfterFailure = { vm.resetUpdateDownload(); dialog = Dialog.None },
            // v1.0.18 (item 4): warn BEFORE downloading when the
            // installed certificate differs from the releases.
            needsMigration = vm.updateNeedsMigrationWarning(),
            onBackupNow = { vm.backupNow() },
        )
        is Dialog.UpdateNoAsset -> UpdateNoAssetDialog(
            release = d.release,
            onDismiss = { dialog = Dialog.None },
        )
        Dialog.None -> Unit
    }

    // v1.0.18 (item 3): the backup-password dialog — a restored file
    // carried locked bot entries the stored password could not open.
    // It sits outside the Dialog switch: the ViewModel owns the state.
    if (pendingBackupSecrets != null) {
        BackupPasswordDialog(
            onDismiss = { vm.clearPendingBackupSecrets() },
            onUnlock = { password, onResult -> vm.unlockBackupSecrets(password, onResult) },
        )
    }
}

/**
 * v1.0.12: TODAY's unpaid-credit totals for the drawer subtitle — credit
 * keys issued today (by creation day) that are still unpaid. The caller
 * passes only still-unpaid keys; keys with no creation time are not
 * counted (their day is unknown).
 */
fun summarizeTodayCredit(
    keys: List<UnpaidCreditKey>,
    presets: List<KeyPreset>,
    nowMs: Long = System.currentTimeMillis(),
): SalesTotals {
    val today = dayStartMs(nowMs)
    val todays = keys.filter {
        it.createdAtEpochMs != null && dayStartMs(it.createdAtEpochMs) == today
    }
    return summarizeCredit(todays, presets)
}

// ---------------------------------------------------------------- drawer ---

/**
 * v1.0.14: drawer "Today:" subtitle (sample
 * v1014-neon-values-sample.png) — the LABEL ("Today:") stays grey, the
 * VALUES (key count, amount) are neon green and bold, with wide gaps
 * around the "•". The label comes from R.string.today_badge ("Today" /
 * "ယနေ့") so both locales keep working. Shared by the Daily Sales and
 * Credit rows — one change covers both.
 */
@Composable
private fun TodayTotalsLine(keysText: String, amountText: String, modifier: Modifier = Modifier) {
    Text(
        text = buildAnnotatedString {
            withStyle(SpanStyle(color = KhpColors.OnSurfaceMuted)) {
                append(stringResource(R.string.today_badge))
                append(": ")
            }
            withStyle(SpanStyle(color = KhpColors.Lime, fontWeight = FontWeight.Bold)) {
                append(keysText)
            }
            withStyle(SpanStyle(color = KhpColors.OnSurfaceMuted)) {
                append("   •   ")
            }
            withStyle(SpanStyle(color = KhpColors.Lime, fontWeight = FontWeight.Bold)) {
                append(amountText)
            }
        },
        fontSize = 13.sp,
        modifier = modifier,
    )
}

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
    onUnpaidCredit: () -> Unit,
    onAbout: () -> Unit,
    onSettings: () -> Unit,
    todayTotals: SalesTotals,
    todayCreditTotals: SalesTotals,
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
        // v1.0.15: version inline after the title, grey only — the
        // green corner version is gone (sample
        // v1015-drawer-version-sample.png). BuildConfig, never
        // hardcoded, so it updates itself every release.
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.app_name),
                fontWeight = FontWeight.Bold,
                fontSize = 20.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "(v" + BuildConfig.VERSION_NAME + ")",
                color = KhpColors.OnSurfaceMuted,
                fontSize = 13.sp,
            )
        }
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
            // v1.0.18 (item 1): server-rack icon (option A) — the
            // magnifier did not fit "All servers".
            Icon(Icons.Filled.Dns, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
            Spacer(Modifier.width(12.dp))
            Text(text = stringResource(R.string.all_servers), fontSize = 16.sp)
        }
        Column(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onDailySales)
                .padding(horizontal = 28.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.DateRange, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
                Spacer(Modifier.width(12.dp))
                Text(text = stringResource(R.string.daily_sales_paid), fontSize = 16.sp)
            }
            // v1.0.9: today's totals under the item, comma format, only when
            // today has sales — "Today: 1 key • 10,000 ks".
            if (todayTotals.keys > 0) {
                TodayTotalsLine(
                    keysText = todayTotals.keysText(),
                    amountText = todayTotals.amountText(),
                    modifier = Modifier.padding(start = 36.dp, top = 2.dp),
                )
            }
        }
        // v1.0.10: single drawer row — the day-grouped unpaid-credit list
        // with Paid buttons lives on its own screen now (a long inline
        // list in the menu looked childish).
        // v1.0.12: today's unpaid-credit totals under the item, same style
        // as Daily Sales — "Today: 2 keys • 10000 ks".
        Column(
            modifier = Modifier.fillMaxWidth().clickable(onClick = onUnpaidCredit)
                .padding(horizontal = 28.dp, vertical = 10.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.AccountBalanceWallet, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
                Spacer(Modifier.width(12.dp))
                Text(text = stringResource(R.string.credits_unpaid_yet), fontSize = 16.sp)
            }
            if (todayCreditTotals.keys > 0) {
                TodayTotalsLine(
                    keysText = todayCreditTotals.keysText(),
                    amountText = todayCreditTotals.amountText(),
                    modifier = Modifier.padding(start = 36.dp, top = 2.dp),
                )
            }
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
            modifier = Modifier.fillMaxWidth().clickable(onClick = onSettings).padding(horizontal = 28.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Settings, contentDescription = null, tint = KhpColors.OnSurfaceMuted)
            Spacer(Modifier.width(12.dp))
            Text(text = stringResource(R.string.settings), fontSize = 16.sp)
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
    onAddServer: () -> Unit,
    onCopyKey: (KeyRow) -> Unit,
    onEditKey: (KeyRow) -> Unit,
    onDeleteKey: (KeyRow) -> Unit,
    onQrKey: (KeyRow) -> Unit,
    onChangeServer: (KeyRow) -> Unit,
    onToggleKey: (KeyRow) -> Unit,
    onRenewKey: (KeyRow) -> Unit,
    onShareKey: (KeyRow) -> Unit,
) {
    val servers by vm.servers.collectAsState()
    val allKeys by vm.allKeys.collectAsState()
    val alerts by vm.usageAlerts.collectAsState()
    // v1.0.16 (Phase 3, item 2): days of GB left per key, for the red badge.
    val gbOutDaysByKey by vm.gbOutDaysByKey.collectAsState()
    val isRefreshing by vm.isRefreshing.collectAsState()
    // v1.0.15 (item 11): per-server reachability for the card dots.
    val reachableById by vm.serverReachableById.collectAsState()
    val query by vm.searchQuery.collectAsState()
    // v1.0.16 (item 9): search-result key cards follow the Exp toggle too.
    val showExpSuffix by vm.showExpSuffix.collectAsState()
    var searchResults by remember { mutableStateOf<List<KeyRow>>(emptyList()) }
    // v1.0.13: the search list shares the always-visible circles, so it
    // shares selection too — keyed "serverId/keyId" because key ids are
    // only unique per server. Back / Cancel exits without deleting.
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteSelected by remember { mutableStateOf(false) }
    fun exitSelection() {
        selectionMode = false
        selectedKeys = emptySet()
    }
    BackHandler(enabled = selectionMode) { exitSelection() }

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
                },
            )
        },
        floatingActionButton = {
            // v1.0.13: the selection bar replaces the FAB in selection mode.
            if (!selectionMode) {
                ExtendedFloatingActionButton(
                    onClick = onAddServer,
                    containerColor = KhpColors.Lime,
                    contentColor = Color.Black,
                    icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                    text = { Text(stringResource(R.string.add_server), fontWeight = FontWeight.Bold) },
                )
            }
        },
        bottomBar = {
            // v1.0.13: selection bar — same as the key list ("N selected"
            // + Cancel + red Delete); Delete groups by server because a
            // search spans servers.
            if (selectionMode) {
                Column(modifier = Modifier.fillMaxWidth().background(KhpColors.Surface)) {
                    HorizontalDivider(color = KhpColors.SurfaceHigh)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = pluralStringResource(R.plurals.keys_selected, selectedKeys.size, selectedKeys.size),
                            fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(onClick = { exitSelection() }) {
                            Text(stringResource(R.string.cancel))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { showDeleteSelected = true },
                            enabled = selectedKeys.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KhpColors.Red, contentColor = Color.White,
                            ),
                        ) {
                            Text(stringResource(R.string.delete), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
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
                                selectionMode = selectionMode,
                                selected = selectedKeys.contains(row.serverId + "/" + row.keyId),
                                onToggleSelect = {
                                    selectedKeys = toggleSelection(
                                        selectedKeys, row.serverId + "/" + row.keyId,
                                    )
                                },
                                onSelectKey = {
                                    selectionMode = true
                                    selectedKeys = setOf(row.serverId + "/" + row.keyId)
                                },
                                onToggleDisabled = { onToggleKey(row) },
                                onCopy = { onCopyKey(row) },
                                onQr = { onQrKey(row) },
                                onEdit = { onEditKey(row) },
                                onDelete = { onDeleteKey(row) },
                                onChangeServer = { onChangeServer(row) },
                                onRenew = { onRenewKey(row) },
                                onShare = { onShareKey(row) },
                                showExpSuffix = showExpSuffix,
                                isTelegram = entityById[row.serverId + "/" + row.keyId]?.isTelegram ?: false,
                                isViber = entityById[row.serverId + "/" + row.keyId]?.isViber ?: false,
                                alerts = alertsByKey[row.serverId + "/" + row.keyId]
                                    ?.map { it.reason } ?: emptyList(),
                                gbOutDays = gbOutDaysByKey[row.serverId + "/" + row.keyId],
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
                        ServerCard(
                            server = server,
                            stats = computeServerStats(keys),
                            reachable = reachableById[server.id],
                            onClick = { onOpenServer(server.id) },
                        )
                    }
                }
            }
        }
    }
    // v1.0.13: bulk-delete confirm — deletes exactly the selected keys,
    // grouped by server (one deleteKeys call per server, one refresh
    // each); Cancel / dismiss deletes nothing.
    if (showDeleteSelected) {
        ConfirmDialog(
            titleRes = R.string.delete_keys,
            bodyText = stringResource(R.string.delete_selected_confirm, selectedKeys.size),
            confirmRes = R.string.delete,
            onDismiss = { showDeleteSelected = false },
            onConfirm = {
                val toDelete = selectedKeys.toList()
                showDeleteSelected = false
                exitSelection()
                val byServer = searchResults
                    .filter { toDelete.contains(it.serverId + "/" + it.keyId) }
                    .groupBy { it.serverId }
                for ((serverId, rows) in byServer) {
                    vm.deleteKeys(serverId, rows.map { it.keyId })
                }
            },
        )
    }
}

/**
 * v1.0.17 (item 8): the lime bar-chart icon in the All-servers stats
 * line — three ascending bars, like the approved sample
 * (v1017-server-stats-sample.png). Drawn, not an asset: no new
 * resource, no extra APK weight.
 */
@Composable
private fun BarChartIcon(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(14.dp)) {
        val barWidth = size.width / 5f
        val gap = size.width / 10f
        val heights = listOf(0.45f, 0.7f, 1f)
        for ((i, h) in heights.withIndex()) {
            val barHeight = size.height * h
            drawRect(
                color = KhpColors.Lime,
                topLeft = Offset(i * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
            )
        }
    }
}

@Composable
private fun ServerCard(server: ServerEntity, stats: ServerStats, reachable: Boolean?, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            // v1.0.15: green dot before the name = online, grey =
            // offline or never checked (sample
            // v1015-server-stats-sample.png).
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier.size(12.dp).background(
                        if (reachable == true) KhpColors.Lime else KhpColors.OnSurfaceMuted,
                        CircleShape,
                    ),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = server.displayName.ifBlank { server.serverName },
                    fontSize = 18.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
            Spacer(Modifier.height(4.dp))
            // v1.0.17 (item 8): all-servers stats on ONE line
            // (approved sample v1017-server-stats-sample.png) — a
            // small BLUE ball #3B82F6 + active keys, a RED ball
            // #F44336 + expired keys, then a lime bar-chart icon
            // (three ascending bars) + the usage value. No labels,
            // no wrapping: the old "Active: … Expired: … Usage: …"
            // text wrapped the usage onto a second line. The old
            // R.string.server_stats wording is retired with it.
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Box(
                    modifier = Modifier.size(8.dp).background(
                        Color(0xFF3B82F6), CircleShape,
                    ),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${stats.active} keys",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                )
                Spacer(Modifier.width(16.dp))
                Box(
                    modifier = Modifier.size(8.dp).background(
                        Color(0xFFF44336), CircleShape,
                    ),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "${stats.expired} keys",
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                )
                Spacer(Modifier.width(16.dp))
                BarChartIcon()
                Spacer(Modifier.width(4.dp))
                Text(
                    text = UsageFormat.formatBytes(stats.totalTrafficBytes),
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                )
            }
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
/**
 * v1.0.16 (item 1): a Daily Sales amount ("73,000 ks") that NEVER
 * wraps to a second line — the "ks" used to drop below the number on
 * the monthly total row and on day rows. One line, right-aligned,
 * shrinking 14sp down to 11sp when the amount is long, so the
 * columns stay exactly aligned with the approved sample
 * (v1015-daily-sales-sample.png).
 */
@Composable
private fun DailyAmountText(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val measurer = rememberTextMeasurer()
        val density = LocalDensity.current
        val availablePx = with(density) { maxWidth.toPx() }
        val size = remember(text, availablePx) {
            listOf(14, 13, 12, 11).firstOrNull { size ->
                measurer.measure(
                    text,
                    TextStyle(fontSize = size.sp, fontWeight = FontWeight.Bold),
                ).size.width <= availablePx
            }?.sp ?: 11.sp
        }
        Text(
            text = text,
            fontSize = size, fontWeight = FontWeight.Bold,
            color = color, textAlign = TextAlign.End,
            maxLines = 1, softWrap = false,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DailySalesScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val allSales by vm.allSales.collectAsState()
    val allKeys by vm.allKeys.collectAsState()
    val keyCreatedAtByKey = remember(allKeys) {
        allKeys.associate { it.serverId + "/" + it.keyId to it.createdAtEpochMs }
    }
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
            // v1.0.15: a thin little table (sample
            // v1015-daily-sales-sample.png) — one line per row, the
            // monthly totals in the SAME columns as the day rows so
            // keys / months / amount align top to bottom. The
            // monthly title is "TOTAL OF DECEMBER 2026". Each day
            // row opens its detail on tap, with a small white
            // chevron at the right. TOTAL row values stay neon
            // green; day-row values are white. The lime "Today"
            // badge is GONE (the sample has none). Numbers are
            // computed live — never hardcoded.
            Card(
                modifier = Modifier.fillMaxWidth().weight(1f),
                colors = CardDefaults.cardColors(containerColor = KhpColors.Surface),
            ) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
                ) {
                    item {
                        Text(
                            text = "TOTAL OF " + formatMonthLabel(monthYear, monthZeroBased).uppercase(Locale.ROOT),
                            fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(10.dp))
                        // v1.0.17 (item 1): the TOTAL row is SPREAD WIDE
                        // (approved sample v1017-dailysales-wide-sample.png):
                        // "8 keys" at the FAR LEFT, directly under the
                        // word TOTAL (the date column), "20 M" in the
                        // middle, "68,000 ks" right-aligned to the full
                        // width — it does NOT line up with the day-row
                        // columns any more. Column weights (of 100):
                        // date 33 / keys 25 / term 18 / amount 24, so
                        // the day keys land at ~x320/921 and the term
                        // at ~x500/921 on a 390px screen, with the
                        // amount right-aligned before the chevron.
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = monthTotals.keysText(),
                                fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                color = KhpColors.Lime,
                                maxLines = 1, softWrap = false,
                                modifier = Modifier.weight(33f),
                            )
                            Spacer(Modifier.weight(12f))
                            Text(
                                text = monthTotals.termText(),
                                fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                color = KhpColors.Lime,
                                maxLines = 1, softWrap = false,
                                modifier = Modifier.weight(18f),
                            )
                            // v1.0.16 (item 1): the amount never wraps —
                            // "73,000 ks" stays on ONE line (auto-shrink).
                            DailyAmountText(
                                text = monthTotals.amountText(),
                                color = KhpColors.Lime,
                                modifier = Modifier.weight(37f),
                            )
                        }
                        HorizontalDivider(
                            color = KhpColors.SurfaceHigh,
                            modifier = Modifier.padding(vertical = 8.dp),
                        )
                    }
                    if (days.isEmpty()) {
                        item {
                            Text(
                                text = stringResource(R.string.no_sales_yet),
                                color = KhpColors.OnSurfaceMuted, fontSize = 14.sp,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    } else {
                        items(days, key = { it }) { day ->
                            val daySales = salesForDay(allSales, day)
                            val totals = summarizeSales(daySales)
                            Row(
                                modifier = Modifier.fillMaxWidth()
                                    .padding(vertical = 6.dp)
                                    .clickable { detailDay = day },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // v1.0.17 (item 1): no year — "Dec 10",
                                // not "Dec 10, 2026" (approved sample
                                // v1017-dailysales-wide-sample.png).
                                Text(
                                    text = formatShortDay(day),
                                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.weight(33f),
                                )
                                Text(
                                    text = totals.keysText(),
                                    fontSize = 14.sp,
                                    maxLines = 1, softWrap = false,
                                    modifier = Modifier.weight(25f),
                                )
                                Text(
                                    text = totals.termText(),
                                    fontSize = 14.sp,
                                    maxLines = 1, softWrap = false,
                                    modifier = Modifier.weight(18f),
                                )
                                // v1.0.16 (item 1): the amount never wraps —
                                // "73,000 ks" stays on ONE line (auto-shrink).
                                DailyAmountText(
                                    text = totals.amountText(),
                                    color = KhpColors.OnBackground,
                                    modifier = Modifier.weight(24f),
                                )
                                Text(
                                    text = ">",
                                    fontSize = 15.sp, fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(20.dp),
                                    textAlign = TextAlign.End,
                                )
                            }
                        }
                    }
                }
            }
            // v1.0.16 (Phase 2, item 1): Export CSV sits next to Share —
            // the sales ledger as a CSV file (date, server, key, term,
            // price), newest first, shared from the app cache through
            // the FileProvider so he can save or send it. The CSV is
            // built off the IO thread; a failure speaks with a toast.
            fun exportCsv() {
                scope.launch(Dispatchers.IO) {
                    try {
                        val csv = buildSalesCsv(allSales)
                        val dir = File(context.cacheDir, "sales").apply { mkdirs() }
                        val fileName = "sales-" +
                            SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date()) + ".csv"
                        val file = File(dir, fileName)
                        file.writeText(csv, Charsets.UTF_8)
                        val uri = FileProvider.getUriForFile(
                            context,
                            "${context.packageName}.fileprovider",
                            file,
                        )
                        withContext(Dispatchers.Main) {
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(
                                Intent.createChooser(intent, context.getString(R.string.export_csv)),
                            )
                        }
                    } catch (e: Exception) {
                        withContext(Dispatchers.Main) {
                            Toast.makeText(
                                context,
                                context.getString(R.string.export_csv_failed),
                                Toast.LENGTH_SHORT,
                            ).show()
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, shareText())
                        }
                        context.startActivity(Intent.createChooser(intent, context.getString(R.string.share)))
                    },
                    modifier = Modifier.weight(1f).height(48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                ) { Text(stringResource(R.string.share), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                OutlinedButton(
                    onClick = { exportCsv() },
                    modifier = Modifier.weight(1f).height(48.dp),
                ) { Text(stringResource(R.string.export_csv), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
    detailDay?.let { day ->
        DayDetailDialog(
            dayStartMs = day,
            sales = salesForDay(allSales, day),
            keyCreatedAt = { sale -> keyCreatedAtByKey[sale.serverId + "/" + sale.keyId] },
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
    // v1.0.16 (item 9): expiring-soon names follow the Exp toggle too.
    val showExpSuffix by vm.showExpSuffix.collectAsState()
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
                                    showExpSuffix,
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

// v1.0.10: unpaid credit keys get their own screen — the drawer keeps a
// single row; the day-grouped list (newest first, Unknown date last) with
// a Paid button per key lives here. Tapping Paid records the sale on the
// payment day and the row leaves the list (same flow as v1.0.9 inline).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnpaidCreditScreen(
    unpaidCredits: List<UnpaidCreditKey>,
    onMarkPaid: (String, String) -> Unit,
    onBack: () -> Unit,
    // v1.0.15: server display names for the "( SG-FREE)" second line
    // (UnpaidCreditKey carries only the server id) + presets for the
    // term derivation in creditSaleRows.
    serverNames: Map<String, String> = emptyMap(),
    presets: List<KeyPreset> = emptyList(),
) {
    val creditGroups = remember(unpaidCredits) { groupUnpaidCredit(unpaidCredits) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.credits_unpaid_yet), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, contentDescription = null) }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = KhpColors.Background),
            )
        },
    ) { padding ->
        if (creditGroups.isEmpty()) {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                EmptyState(R.string.no_credit_waiting, null)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                item { Spacer(Modifier.height(4.dp)) }
                creditGroups.forEach { group ->
                    item {
                        Text(
                            text = group.dayStartMs?.let { formatDayLabel(it) }
                                ?: stringResource(R.string.unknown_date),
                            fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            // v1.0.15: date group headers are neon green,
                            // like the Sales screen's month title.
                            color = KhpColors.Lime,
                        )
                    }
                    val rows = creditSaleRows(group.keys, presets)
                    items(rows, key = { it.serverId + "/" + it.keyId }) { row ->
                        CreditRowAligned(
                            row = row,
                            serverName = serverNames[row.serverId] ?: row.serverId,
                            onMarkPaid = { onMarkPaid(row.serverId, row.keyId) },
                        )
                    }
                    item { Spacer(Modifier.height(8.dp)) }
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
    onCopyKey: (KeyRow) -> Unit,
    onEditKey: (KeyRow) -> Unit,
    onDeleteKey: (KeyRow) -> Unit,
    onQrKey: (KeyRow) -> Unit,
    onChangeServer: (KeyRow) -> Unit,
    onToggleKey: (KeyRow) -> Unit,
    onRenewKey: (KeyRow) -> Unit,
    onShareKey: (KeyRow) -> Unit,
    /** v1.0.13: open the update dialog for the banner's Update button. */
    onShowUpdate: (AppUpdate.ReleaseInfo) -> Unit,
) {
    val servers by vm.servers.collectAsState()
    val server = servers.firstOrNull { it.id == serverId }
    val keys by vm.keysForSelected.collectAsState()
    val allKeys by vm.allKeys.collectAsState()
    val alerts by vm.usageAlerts.collectAsState()
    // v1.0.16 (Phase 3, item 2): days of GB left per key, for the red badge.
    val gbOutDaysByKey by vm.gbOutDaysByKey.collectAsState()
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
    // v1.0.16 (item 9): Exp suffix toggle — one toggle for all servers.
    val showExpSuffix by vm.showExpSuffix.collectAsState()
    // v1.0.13: persistent update banner — shown while a downloadable
    // update is known and not dismissed this launch.
    val availableUpdate by vm.availableUpdate.collectAsState()
    val updateBannerDismissed by vm.updateBannerDismissed.collectAsState()
    // v1.0.12: bulk select + delete — entered by tapping a card's
    // select circle (v1.0.16: the top ⋮ menu that used to hold
    // "Select" is gone; the always-visible circles are the way in).
    var selectionMode by remember { mutableStateOf(false) }
    var selectedKeys by remember { mutableStateOf<Set<String>>(emptySet()) }
    var showDeleteSelected by remember { mutableStateOf(false) }
    fun exitSelection() {
        selectionMode = false
        selectedKeys = emptySet()
    }
    // Back exits selection mode first, without deleting anything.
    BackHandler(enabled = selectionMode) { exitSelection() }
    val listState = rememberLazyListState()

    // v1.0.7: load today's sales for the today-only summary.
    LaunchedEffect(serverId) { vm.loadSalesToday(serverId) }

    // v1.0.7: TG/VB flags + usage alerts, looked up from the cached keys.
    val entityById = remember(allKeys) { allKeys.associateBy { it.serverId + "/" + it.keyId } }
    val alertsByKey = remember(alerts) { alerts.groupBy { it.serverId + "/" + it.keyId } }

    // After creating a key, scroll to it so the user sees it immediately.
    LaunchedEffect(lastCreated, keys) {
        val id = lastCreated ?: return@LaunchedEffect
        val idx = keys.indexOfFirst { it.keyId == id }
        if (idx >= 0) listState.animateScrollToItem(idx)
    }

    // Sales summary (v1.0.7): TODAY ONLY, per server — today's recorded
    // sales; the Credit box stays the unpaid-credit filter.
    val todayTotals = remember(todaySales) { summarizeSales(todaySales) }
    // v1.0.18 (item 9): the server header count — keys created 7+
    // days ago with 0 usage (the TopAppBar shows it under the name).
    val neverUsedKeys = remember(keys) { neverUsedCount(keys) }
    val pendingKeys = keys.filter { it.isCredit && it.paidAtEpochMs == null && it.priceKs != null }
    // v1.0.9: a key's creation time (for credit rows + the Paid marker)
    // comes from the cached entities — KeyRow itself carries none.
    val keyCreatedAtByKey = remember(allKeys) {
        allKeys.associate { it.serverId + "/" + it.keyId to it.createdAtEpochMs }
    }
    val pendingCreditKeys = remember(pendingKeys, allKeys) {
        pendingKeys.mapNotNull { row ->
            val entity = allKeys.firstOrNull { it.serverId == row.serverId && it.keyId == row.keyId }
                ?: return@mapNotNull null
            UnpaidCreditKey(
                row.serverId, row.keyId, row.name, entity.createdAtEpochMs,
                row.dataLimitBytes, row.expiresAtEpochMs, row.priceKs,
            )
        }
    }
    val creditRows = remember(pendingCreditKeys, presets) {
        creditSaleRows(pendingCreditKeys, presets)
    }
    val creditTotals = remember(pendingCreditKeys, presets) {
        summarizeCredit(pendingCreditKeys, presets)
    }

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
                        // v1.0.18 (item 9): "3 keys never used" under
                        // the server name (sample
                        // v1018-advanced-2-more-sample.png) — only
                        // when at least one key is never used.
                        if (neverUsedKeys > 0) {
                            Text(
                                text = pluralStringResource(
                                    R.plurals.never_used_count, neverUsedKeys, neverUsedKeys,
                                ),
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
                    // v1.0.16 (item 9): Exp toggle — a SMALL calendar
                    // icon in the old ⋮ spot, the same 48dp height as
                    // the refresh arrow, icon only, no text (sample
                    // v1016-exp-symbol-sample.png option 1, calendar).
                    // Lime = Exp dates shown in key names, grey =
                    // plain names. One tap toggles, for ALL servers at
                    // once; the "Exp dd/mm/yyyy" line on each card
                    // stays visible either way. The old ⋮ menu is
                    // gone: Select = the always-visible circles,
                    // Server settings / Rename / Delete = the drawer
                    // long-press server menu, Delete expired keys =
                    // the same long-press menu.
                    IconButton(onClick = { vm.setShowExpSuffix(!showExpSuffix) }) {
                        Icon(
                            Icons.Filled.DateRange,
                            contentDescription = null,
                            tint = if (showExpSuffix) KhpColors.Lime else KhpColors.OnSurfaceMuted,
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            // v1.0.12: the bottom selection bar replaces the Add key FAB.
            if (!selectionMode) {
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
            }
        },
        bottomBar = {
            // v1.0.12: selection bar — "N selected" + Cancel + red Delete.
            if (selectionMode) {
                Column(modifier = Modifier.fillMaxWidth().background(KhpColors.Surface)) {
                    HorizontalDivider(color = KhpColors.SurfaceHigh)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = pluralStringResource(R.plurals.keys_selected, selectedKeys.size, selectedKeys.size),
                            fontWeight = FontWeight.Bold, fontSize = 15.sp,
                        )
                        Spacer(Modifier.weight(1f))
                        OutlinedButton(onClick = { exitSelection() }) {
                            Text(stringResource(R.string.cancel))
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { showDeleteSelected = true },
                            enabled = selectedKeys.isNotEmpty(),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = KhpColors.Red, contentColor = Color.White,
                            ),
                        ) {
                            Text(stringResource(R.string.delete), fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp)) {
            // v1.0.13: update banner — top of the screen content, above
            // the search field and the list; the list scrolls under it.
            if (isUpdateBannerVisible(availableUpdate, updateBannerDismissed)) {
                val release = availableUpdate!!
                UpdateBanner(
                    release = release,
                    onUpdate = {
                        // v1.0.18 (item 4): when the update cannot
                        // install over the current app, open the dialog
                        // FIRST (it warns + offers Backup now) — do not
                        // start the download yet.
                        if (vm.updateNeedsMigrationWarning()) {
                            onShowUpdate(release)
                        } else {
                            vm.downloadUpdate(release)
                            onShowUpdate(release)
                        }
                    },
                    onDismiss = { vm.dismissUpdateBanner() },
                )
                Spacer(Modifier.height(8.dp))
            }
            if (isRefreshing) {
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(),
                    color = KhpColors.Lime,
                    trackColor = KhpColors.SurfaceHigh,
                )
            }
            Spacer(Modifier.height(8.dp))
            // v1.0.15: pinned-server tabs (sample
            // v1015-servertabs-full-sample.png) — one tap switches the
            // whole key list to that server, no drawer needed. ONLY
            // pinned servers (he mostly pins 3, often 4); 2+ to show.
            // v1.0.16 (items 15-16): 2–4 pinned split the full width
            // equally (sample v1016-tabs-oval-sample.png); 5+ keep the
            // fixed-size sideways-scrolling tabs. Tabs are CAPSULE
            // shaped (fully rounded ends) — RoundedCornerShape(50)
            // clamps to half the tab height. Selected tab is lime
            // with black text, others dark with grey text.
            val pinnedServers = remember(servers) {
                servers.filter { it.pinned }.sortedBy { it.displayName.lowercase() }
            }
            if (pinnedServers.size >= 2) {
                if (tabsUseEqualWidth(pinnedServers.size)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pinnedServers.forEach { pinned ->
                            ServerTab(
                                pinned = pinned,
                                selected = pinned.id == serverId,
                                modifier = Modifier.weight(1f),
                                onClick = { vm.selectServer(pinned.id) },
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        pinnedServers.forEach { pinned ->
                            ServerTab(
                                pinned = pinned,
                                selected = pinned.id == serverId,
                                modifier = Modifier,
                                onClick = { vm.selectServer(pinned.id) },
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }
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
                            selectionMode = selectionMode,
                            selected = selectedKeys.contains(row.keyId),
                            onToggleSelect = { selectedKeys = toggleSelection(selectedKeys, row.keyId) },
                            // v1.0.13: the circle is always visible — tap
                            // it to enter selection mode with this key
                            // selected (in selection mode it toggles).
                            onSelectKey = { selectionMode = true; selectedKeys = setOf(row.keyId) },
                            onToggleDisabled = { onToggleKey(row) },
                            onCopy = { onCopyKey(row) },
                            onQr = { onQrKey(row) },
                            onEdit = { onEditKey(row) },
                            onDelete = { onDeleteKey(row) },
                            onChangeServer = { onChangeServer(row) },
                            onRenew = { onRenewKey(row) },
                            onShare = { onShareKey(row) },
                            showExpSuffix = showExpSuffix,
                            isTelegram = entityById[row.serverId + "/" + row.keyId]?.isTelegram ?: false,
                            isViber = entityById[row.serverId + "/" + row.keyId]?.isViber ?: false,
                            alerts = alertsByKey[row.serverId + "/" + row.keyId]
                                ?.map { it.reason } ?: emptyList(),
                            gbOutDays = gbOutDaysByKey[row.serverId + "/" + row.keyId],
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
            keyCreatedAt = { sale -> keyCreatedAtByKey[sale.serverId + "/" + sale.keyId] },
            onDismiss = { showSalesDialog = false },
        )
    }
    // v1.0.9: the Credit dialog opens even when empty, to show
    // "No credit waiting" instead of nothing happening.
    if (showCreditDialog) {
        // v1.0.10: the Credit header date is the newest pending key's
        // issue day (today when no key carries a creation time).
        val creditDay = remember(pendingCreditKeys) {
            pendingCreditKeys.mapNotNull { it.createdAtEpochMs }.maxOrNull()
                ?.let { dayStartMs(it) } ?: dayStartMs(System.currentTimeMillis())
        }
        CreditDetailDialog(
            dayStartMs = creditDay,
            rows = creditRows,
            totals = creditTotals,
            onMarkPaid = { row -> vm.markKeyPaid(row.serverId, row.keyId) },
            onDismiss = { showCreditDialog = false },
        )
    }
    // v1.0.12: bulk-delete confirm — deletes exactly the selected keys,
    // together; Cancel / dismiss deletes nothing.
    if (showDeleteSelected) {
        ConfirmDialog(
            titleRes = R.string.delete_keys,
            bodyText = stringResource(R.string.delete_selected_confirm, selectedKeys.size),
            confirmRes = R.string.delete,
            onDismiss = { showDeleteSelected = false },
            onConfirm = {
                val toDelete = selectedKeys.toList()
                showDeleteSelected = false
                exitSelection()
                vm.deleteKeys(serverId, toDelete)
            },
        )
    }
}

/**
 * v1.0.16 (items 15-16): one pinned-server tab — CAPSULE shaped
 * (fully rounded ends, NOT a rectangular box and NOT a true ellipse),
 * lime with black text when selected, dark with grey text otherwise.
 * The caller supplies the width: [Modifier.weight(1f)] for the 2–4
 * equal-width layout, plain [Modifier] for the 5+ scrolling row.
 */
@Composable
private fun ServerTab(
    pinned: ServerEntity,
    selected: Boolean,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .background(
                if (selected) KhpColors.Lime else KhpColors.Surface,
                RoundedCornerShape(50),
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = pinned.displayName.ifBlank { pinned.serverName },
            fontSize = 15.sp, fontWeight = FontWeight.Bold,
            color = if (selected) Color.Black else KhpColors.OnSurfaceMuted,
            maxLines = 1, softWrap = false,
            overflow = TextOverflow.Ellipsis,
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
 * v1.0.10: the BIG dialog header (approved sample
 * v109-sales-big-sample.png) — ONE line, bold, ALL CAPS, date first:
 * "DEC9  -  SALES  2 KEYS  6 M  20000 KS" — the label ("DEC9  -  SALES")
 * white (KhpColors.OnBackground, white in the dark theme), ALL values
 * lime (v1.0.14 — keys, term and amount, not just the amount), with a
 * WIDE two-space gap between the label and the values. The header comes
 * from [bigDialogHeader]: a long header arrives already shrunk to 14sp,
 * or split into two lines, so it never clips or wraps mid-part. Shared
 * by the Sales, Credit and day-detail dialogs — one change covers all.
 */
@Composable
private fun TotalsHeaderRow(header: BigDialogHeader) {
    Column {
        header.lines.forEach { line ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (line.white.isNotEmpty()) {
                    Text(
                        text = line.white, fontSize = header.fontSizeSp.sp,
                        fontWeight = FontWeight.Bold, color = KhpColors.OnBackground,
                        maxLines = 1, softWrap = false,
                    )
                }
                if (line.lime.isNotEmpty()) {
                    Text(
                        // The wide gap sits between label and values —
                        // a values-only line (two-line header, line 2)
                        // starts flush, with no leading gap.
                        text = if (line.white.isNotEmpty()) "  ${line.lime}" else line.lime,
                        fontSize = header.fontSizeSp.sp,
                        fontWeight = FontWeight.Bold, color = KhpColors.Lime,
                        maxLines = 1, softWrap = false,
                    )
                }
            }
        }
    }
}

/**
 * v1.0.10: ONE sales row (approved sample v109-sales-big-sample.png) —
 * 13sp, ALL WHITE (no grey anywhere — grey is unreadable): name bold,
 * time / term / price regular. No "=" anywhere; the term is always
 * "3 M" (number, space, letter) and the price is "10000ks" (no space
 * before "ks"). Columns are proportional to the sample (390px dialog,
 * 16px padding — 342px content): name ~118, time ~76, term ~52,
 * price ~96, so they spread across the full dialog width at any size.
 * With a [trailing] slot (the Credit Paid button) the columns shift
 * left to clear the pill, as in the sample (name ~70, time ~66,
 * term ~40, price ~82 of the width left of the pill). A Paid marker
 * note ([SaleRow.paidNote]) prints as a second line.
 */
@Composable
private fun SaleRowAligned(row: SaleRow, trailing: @Composable (() -> Unit)? = null) {
    // v1.0.10: white-on-dark everywhere in the row — OnBackground is
    // white in the dark theme (and stays readable in light mode).
    // v1.0.12: a credit row (trailing = Paid button) NEVER truncates its
    // name — the Paid button moves to its own line below the row, so the
    // name gets the full one-line column widths and wraps instead of
    // ellipsizing. Sales rows keep the one-line layout.
    val nameWeight = 118f
    val timeWeight = 76f
    val termWeight = 52f
    val priceWeight = 96f
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${row.number}. ${row.name}",
                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = KhpColors.OnBackground,
                maxLines = if (trailing == null) 1 else Int.MAX_VALUE,
                overflow = if (trailing == null) TextOverflow.Ellipsis else TextOverflow.Visible,
                softWrap = trailing != null,
                modifier = Modifier.weight(nameWeight),
            )
            Text(
                text = row.createdTimeText, fontSize = 13.sp, color = KhpColors.OnBackground,
                maxLines = 1, softWrap = false,
                modifier = Modifier.weight(timeWeight),
            )
            Text(
                text = row.termText, fontSize = 13.sp, color = KhpColors.OnBackground,
                maxLines = 1, softWrap = false, textAlign = TextAlign.End,
                modifier = Modifier.weight(termWeight),
            )
            Text(
                text = if (row.priceKs != null) "${row.priceKs}ks" else "",
                fontSize = 13.sp, color = KhpColors.OnBackground,
                maxLines = 1, softWrap = false, textAlign = TextAlign.End,
                modifier = Modifier.weight(priceWeight),
            )
        }
        if (trailing != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                trailing()
            }
        }
        row.paidNote?.let { note ->
            Text(
                text = note, fontSize = 11.sp, color = KhpColors.Amber,
                modifier = Modifier.padding(start = 2.dp, top = 2.dp),
            )
        }
        // v1.0.17 (item 6): a credit row's unpaid age — "unpaid 5
        // days" — as a second line, like the Paid marker note.
        row.creditAgeText?.let { age ->
            Text(
                text = age, fontSize = 11.sp, color = KhpColors.Amber,
                modifier = Modifier.padding(start = 2.dp, top = 2.dp),
            )
        }
    }
}

/** v1.0.15: one credit row — TWO lines (sample
 *  v1015-credit-sample.png). Line 1 is the Sales-style aligned row
 *  (number, name, created time, term, price). The number sits in its
 *  own 24dp column so the name starts at one fixed x; the time /
 *  term / price columns use the SAME weights as [SaleRowAligned]
 *  (76 / 52 / 96 of the same 342 total), so they line up with Sales.
 *  Keys with no created time simply have an empty time column.
 *  Line 2 has the server under the name and the Paid pill at the
 *  right. The server is in parentheses, e.g. "( SG-FREE)".
 *  CRITICAL alignment: the front/left edge of the name's first letter
 *  and the front of "(" must line up exactly — in the sample the "("
 *  ink sat 1px right of the name ink at the same origin, so the server
 *  text is shifted 1px left (IntOffset(-1, 0) = one physical pixel).
 *  Rows are ALL white like Sales, including the server line. */
@Composable
private fun CreditRowAligned(
    row: SaleRow,
    serverName: String,
    onMarkPaid: () -> Unit,
) {
    Column(modifier = Modifier.padding(vertical = 3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "${row.number}.",
                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.width(24.dp),
            )
            Text(
                text = row.name,
                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(94f),
            )
            Text(
                text = row.createdTimeText, fontSize = 13.sp,
                maxLines = 1, softWrap = false,
                modifier = Modifier.weight(76f),
            )
            Text(
                text = row.termText, fontSize = 13.sp,
                maxLines = 1, softWrap = false, textAlign = TextAlign.End,
                modifier = Modifier.weight(52f),
            )
            Text(
                text = if (row.priceKs != null) "${row.priceKs}ks" else "",
                fontSize = 13.sp,
                maxLines = 1, softWrap = false, textAlign = TextAlign.End,
                modifier = Modifier.weight(96f),
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.width(24.dp))
            Text(
                text = "( $serverName)",
                fontSize = 13.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).offset { IntOffset(-1, 0) },
            )
            // v1.0.17 (item 6): how long this credit has been unpaid
            // ("unpaid 5 days") — on the server line, before Paid.
            row.creditAgeText?.let { age ->
                Text(
                    text = age, fontSize = 12.sp, color = KhpColors.Amber,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1, softWrap = false,
                    modifier = Modifier.padding(end = 8.dp),
                )
            }
            Button(
                onClick = onMarkPaid,
                colors = ButtonDefaults.buttonColors(
                    containerColor = KhpColors.Lime, contentColor = Color.Black,
                ),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                modifier = Modifier.height(28.dp),
            ) {
                Text(stringResource(R.string.paid), fontWeight = FontWeight.Bold, fontSize = 12.sp)
            }
        }
    }
}

/**
 * v1.0.10: tap Sales -> per-key rows in CREATION order, numbered from 1,
 * in the approved sample layout (v109-sales-big-sample.png): nearly
 * full-width dialog (8px margins), 13sp all-white rows, plain names (no
 * `_Exp_` suffix), one-line BIG header ("DEC9  -  SALES  2 KEYS  6 M
 * 20000 KS"). A next-day Paid credit sale carries its
 * "Dec 9 --> Dec 11 ( Paid )" note as a second line. Empty: centered
 * "No sales yet today".
 */
@Composable
private fun SalesDetailDialog(
    sales: List<SaleRecord>,
    keyCreatedAt: (SaleRecord) -> Long? = { null },
    onDismiss: () -> Unit,
) {
    val rows = remember(sales, keyCreatedAt) { saleRows(sales, keyCreatedAt) }
    val totals = remember(sales) { summarizeSales(sales) }
    // v1.0.10: the header date is the sales' own day (today), so the
    // header is built from the same records the dialog lists.
    val day = remember(sales) {
        sales.firstOrNull()?.let { dayStartMs(it.createdAtEpochMs) }
            ?: dayStartMs(System.currentTimeMillis())
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { TotalsHeaderRow(bigDialogHeader("Sales", day, totals)) },
        text = {
            if (rows.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.no_sales_today),
                        fontSize = 14.sp, color = KhpColors.OnSurfaceMuted,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rows.forEach { row -> SaleRowAligned(row = row) }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

/**
 * v1.0.10: one day's detail — the same BIG header as the Sales dialog
 * ("DEC9  -  SALES  2 KEYS  4 M  14000 KS", per-day totals), nearly
 * full-width, per-server sub-headers that fit inside the dialog, and
 * 13sp all-white rows with plain names and the time on one line.
 */
@Composable
private fun DayDetailDialog(
    dayStartMs: Long,
    sales: List<SaleRecord>,
    keyCreatedAt: (SaleRecord) -> Long? = { null },
    onDismiss: () -> Unit,
) {
    val totals = remember(sales) { summarizeSales(sales) }
    val byServer = remember(sales) {
        sales.groupBy { it.serverId }
            .map { (_, list) -> list.first().serverName to list }
            .sortedBy { (name, _) -> name.lowercase() }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { TotalsHeaderRow(bigDialogHeader("Sales", dayStartMs, totals)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                // v1.0.14: one small blank gap (16dp — one blank row
                // height) between server groups, so they stop running
                // together; rows inside a group keep their 10dp spacing.
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                byServer.forEach { (serverName, serverSales) ->
                    val serverTotals = summarizeSales(serverSales)
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = totalsHeaderText(serverName, serverTotals),
                            fontSize = 13.sp, fontWeight = FontWeight.Bold, color = KhpColors.Lime,
                            maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false,
                        )
                        saleRows(serverSales, keyCreatedAt).forEach { row ->
                            SaleRowAligned(row = row)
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

/** v1.0.10: tap Credit -> the SAME rows as Sales (name, created time,
 *  term "3 M", price "10000ks") plus a Paid button, under the same BIG
 *  header ("DEC9  -  CREDIT  1 KEY  3 M  10000 KS"). [dayStartMs] is the
 *  newest pending key's issue day (the caller computes it — the rows
 *  carry no date). Empty: "No credit waiting". */
@Composable
private fun CreditDetailDialog(
    dayStartMs: Long,
    rows: List<SaleRow>,
    totals: SalesTotals,
    onMarkPaid: (SaleRow) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = { TotalsHeaderRow(bigDialogHeader("Credit", dayStartMs, totals)) },
        text = {
            if (rows.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.no_credit_waiting),
                        fontSize = 14.sp, color = KhpColors.OnSurfaceMuted,
                    )
                }
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    rows.forEach { row ->
                        SaleRowAligned(row = row) {
                            Button(
                                onClick = { onMarkPaid(row) },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = KhpColors.Lime, contentColor = Color.Black,
                                ),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                modifier = Modifier.padding(start = 6.dp).height(28.dp),
                            ) {
                                Text(stringResource(R.string.paid), fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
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
 * displays its own day, not the next morning). v1.0.16 (item 9): the
 * Exp toggle hides the `_Exp_` suffix from the name (plain name) —
 * the right-side Exp line stays visible either way. Purple TG / VB
 * pills sit immediately right of the display name when set; a
 * usage-alert warning row appears under the usage line when the key
 * is near its limit or using suspiciously fast.
 *
 * v1.0.8: a blue 'FROM SG' pill sits after the TG/VB pills when the
 * key was moved from another server (v1.0.16 item 3). */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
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
    // v1.0.12: bulk select — a small checkbox at the left of the card;
    // tapping the card toggles it instead of opening the menu.
    selectionMode: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    // v1.0.13: the circle is ALWAYS visible (see below) — tapping it
    // enters selection mode with this key selected. The menu toggle
    // flips the key on/off (server limit 0 / restore remembered limit).
    onSelectKey: () -> Unit = {},
    onToggleDisabled: () -> Unit = {},
    // v1.0.15: Renew (opens the Edit dialog's renewal section) and
    // Share (straight to Telegram via the share sheet).
    onRenew: () -> Unit = {},
    onShare: () -> Unit = {},
    // v1.0.16 (item 9): Exp suffix toggle — false shows plain names.
    showExpSuffix: Boolean = true,
    // v1.0.16 (Phase 3, item 2): GB-out prediction — days of GB left
    // (null = no prediction); the red badge shows only at <= 7 days.
    gbOutDays: Int? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    // v1.0.7: display name carries the expiry tag.
    // v1.0.16 (item 9): the toggle switches the suffix here — the
    // right-side "Exp dd/mm/yyyy" line below is NOT affected.
    val displayName = remember(row.displayName, row.expiresAtEpochMs, showExpSuffix) {
        SsLink.displayName(row.displayName, row.expiresAtEpochMs, showExpSuffix)
    }
    // v1.0.13: tapping the circle selects; the inner clickable consumes
    // the tap, so the card's own onClick (menu / toggle) does not fire.
    val onCircleClick: () -> Unit = { if (selectionMode) onToggleSelect() else onSelectKey() }
    // v1.0.15: swipe right = copy the key link, swipe left = open the
    // menu. The box NEVER dismisses (confirmValueChange always returns
    // false) — the card snaps back after the action fires. Disabled in
    // selection mode so a swipe can't copy by accident.
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (selectionMode) {
                false
            } else {
                when (value) {
                    SwipeToDismissBoxValue.StartToEnd -> { onCopy(); false }
                    SwipeToDismissBoxValue.EndToStart -> { menuOpen = true; false }
                    SwipeToDismissBoxValue.Settled -> false
                }
            }
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        modifier = Modifier.fillMaxWidth(),
        enableDismissFromStartToEnd = !selectionMode,
        enableDismissFromEndToStart = !selectionMode,
        backgroundContent = {
            val direction = dismissState.dismissDirection
            if (direction != SwipeToDismissBoxValue.Settled) {
                val isCopy = direction == SwipeToDismissBoxValue.StartToEnd
                Box(
                    modifier = Modifier.fillMaxSize()
                        .background(
                            if (isCopy) KhpColors.Lime else KhpColors.SurfaceHigh,
                            RoundedCornerShape(12.dp),
                        )
                        .padding(horizontal = 16.dp),
                    contentAlignment = if (isCopy) Alignment.CenterStart else Alignment.CenterEnd,
                ) {
                    if (isCopy) {
                        Text(
                            text = stringResource(R.string.copy_key),
                            color = Color.Black, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                        )
                    }
                }
            }
        },
    ) {
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(
            onClick = { if (selectionMode) onToggleSelect() else menuOpen = true },
            onLongClick = { if (!selectionMode) menuOpen = true },
        ),
        shape = RoundedCornerShape(12.dp),
        border = androidx.compose.foundation.BorderStroke(
            if (selected) 2.dp else 1.dp,
            if (selected || highlighted) KhpColors.Lime else KhpColors.SurfaceHigh,
        ),
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) {
                if (KhpColors.dark) Color(0xFF2E3B12) else Color(0xFFE9F7C9)
            } else if (row.isDisabled) {
                // v1.0.13: a disabled key reads dimmed at a glance —
                // darker fill than a normal card, in both themes.
                if (KhpColors.dark) Color(0xFF141414) else KhpColors.SurfaceHigh
            } else {
                KhpColors.Surface
            },
        ),
    ) {
        // v1.0.13: the checkbox sits at the left of every card, all the
        // time (approved sample v1012-alwayscircle-sample.png) — the
        // body is laid out next to it; see the Row below.
        val cardBody: @Composable () -> Unit = {
            // v1.0.11: pills sit in FIXED slots, right-aligned as a group,
            // so they line up top-to-bottom across cards: slot 1 = TG/VB,
            // slot 2 = Credit, slot 3 = 'FROM …', slot 4 = Disabled.
            // v1.0.16 (item 2): ONLY the pills that are present are
            // rendered, packed close together — the old invisible
            // placeholder pills left a big empty gap between TG and OFF.
            // The group is right-aligned, so a pill's position against
            // the card's right edge never moves (a Credit-only card
            // still shows Credit in its usual place). The slot order
            // itself is the pure [keyCardPills] helper.
            Row(verticalAlignment = Alignment.CenterVertically) {
                // v1.0.15: badged keys get MAXIMUM name space (Option A,
                // sample v1015-badged-name-sample.png) — the name
                // auto-shrinks just enough to fit on ONE line with the
                // pills, so the full name + date shows; the card height
                // stays uniform. v1.0.16 (item 4): the shrink runs
                // 16sp down to 10sp (was 12sp) — the _Exp_D_M_YYYY
                // part must NEVER be truncated/hidden by pills; if a
                // name still cannot fit even at 10sp, only then does
                // it ellipsize. The name gets whatever width is left
                // after the pills (weight 1f), measured with
                // TextMeasurer — no guessing.
                val nameMeasurer = rememberTextMeasurer()
                BoxWithConstraints(modifier = Modifier.weight(1f)) {
                    val density = LocalDensity.current
                    val availablePx = with(density) { maxWidth.toPx() }
                    val nameSize = remember(displayName, availablePx) {
                        listOf(16, 15, 14, 13, 12, 11, 10).firstOrNull { size ->
                            nameMeasurer.measure(
                                displayName,
                                TextStyle(fontSize = size.sp, fontWeight = FontWeight.Bold),
                            ).size.width <= availablePx
                        }?.sp ?: 10.sp
                    }
                    Text(
                        text = displayName,
                        fontSize = nameSize, fontWeight = FontWeight.Bold,
                        maxLines = 1, softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        // v1.0.13: a disabled key's name is grey, like its
                        // usage line already is.
                        color = if (row.isDisabled) KhpColors.OnSurfaceMuted else KhpColors.OnBackground,
                    )
                }
                val isUnpaidCredit = row.isCredit && row.paidAtEpochMs == null
                // v1.0.18 (item 9): Never used — created 7+ days ago
                // with 0 usage (pure check; no remember, so the day
                // boundary is never stale across recompositions).
                val neverUsed = isNeverUsed(row.createdAtEpochMs, row.trafficBytes)
                val pills = remember(isTelegram, isViber, isUnpaidCredit, row.movedFromServer, row.isDisabled, neverUsed) {
                    keyCardPills(isTelegram, isViber, isUnpaidCredit, row.movedFromServer, row.isDisabled, neverUsed)
                }
                if (pills.isNotEmpty() || gbOutDays != null) {
                    Spacer(Modifier.width(6.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        // Slot 1: TG / VB — v1.0.16 (item 7): purple
                        // with white text (sample
                        // v1015-tgvb-purple-sample.png).
                        if (pills.contains(KeyCardPill.TG)) {
                            BadgePill(text = "TG", containerColor = KhpColors.Purple, textColor = Color.White)
                        } else if (pills.contains(KeyCardPill.VB)) {
                            BadgePill(text = "VB", containerColor = KhpColors.Purple, textColor = Color.White)
                        }
                        // Slot 2: Credit.
                        if (pills.contains(KeyCardPill.CREDIT)) {
                            CreditBadge()
                        }
                        // Slot 3 (v1.0.8): 'FROM JP' — v1.0.16 (item 3):
                        // "FROM " + server code only, blue pill with
                        // white text (sample v1015-fromjp-sample.png).
                        if (pills.contains(KeyCardPill.MOVED_FROM)) {
                            row.movedFromServer?.let { from ->
                                BadgePill(
                                    text = stringResource(R.string.moved_from, MoveKey.shortServerCode(from)),
                                    containerColor = KhpColors.Blue, textColor = Color.White,
                                )
                            }
                        }
                        // Slot 4 (v1.0.14): Disabled — red OFF pill
                        // (v1.0.15, sample v1015-off-pill-sample.png).
                        if (pills.contains(KeyCardPill.DISABLED)) {
                            DisabledBadge()
                        }
                        // Slot 5 (v1.0.18, item 9): Never used — grey
                        // pill with white text (sample
                        // v1018-advanced-2-more-sample.png).
                        if (pills.contains(KeyCardPill.NEVER_USED)) {
                            BadgePill(
                                text = stringResource(R.string.never_used),
                                containerColor = Color(0xFF616161), textColor = Color.White,
                            )
                        }
                        // v1.0.16 (Phase 3, item 2): GB-out prediction —
                        // red "Runs out in ~N days" badge (today when
                        // 0 days are left). Only when a prediction
                        // exists and is <= 7 days (the ViewModel only
                        // supplies those).
                        if (gbOutDays != null) {
                            BadgePill(
                                text = if (gbOutDays == 0) {
                                    stringResource(R.string.gb_out_badge_today)
                                } else {
                                    stringResource(R.string.gb_out_badge, gbOutDays)
                                },
                                containerColor = KhpColors.Red, textColor = Color.White,
                            )
                        }
                    }
                }
            }
            if (row.dataLimitBytes != null) {
                Spacer(Modifier.height(6.dp))
                val used = row.trafficBytes ?: 0L
                val limit = row.dataLimitBytes!!
                // v1.0.13: guard a 0 limit (a key whose limit was set to
                // 0 outside the app — disabled keys show their
                // remembered limit instead, so they never reach this).
                // Without it used/limit is NaN and the bar misbehaves.
                val ratio = if (limit > 0) (used.toDouble() / limit.toDouble()).coerceIn(0.0, 1.0).toFloat() else 0f
                val barColor = when {
                    limit <= 0 -> KhpColors.OnSurfaceMuted
                    used >= limit -> KhpColors.Red
                    used * 10 >= limit * 9 -> KhpColors.Amber
                    else -> KhpColors.Lime
                }
                // v1.0.15: NO status dot here anymore (user decision —
                // it could never be accurate, so it is removed, not
                // fixed; sample v1015-nodot-sample.png). Plain usage
                // bar only; the bar colour stays its own signal
                // (lime < 90%, amber >= 90%, red over limit).
                LinearProgressIndicator(
                    progress = { ratio },
                    modifier = Modifier.fillMaxWidth(),
                    color = barColor,
                    trackColor = KhpColors.SurfaceHigh,
                    drawStopIndicator = {},
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                // v1.0.18 (item 9): a never-used key reads
                // "0 B / 400.0 GB - 7 days, no use" (sample
                // v1018-advanced-2-more-sample.png).
                val usageBase = if (row.dataLimitBytes != null) {
                    stringResource(
                        R.string.used_of_limit,
                        UsageFormat.formatBytes(row.trafficBytes ?: 0L),
                        UsageFormat.formatBytes(row.dataLimitBytes!!),
                    )
                } else {
                    // v1.0.11: no-limit keys read the same way —
                    // "0 B / No GB limit".
                    stringResource(
                        R.string.used_of_limit,
                        UsageFormat.formatBytes(row.trafficBytes ?: 0L),
                        stringResource(R.string.no_gb_limit),
                    )
                }
                val neverUsedAge = neverUsedAgeText(row.createdAtEpochMs, row.trafficBytes)
                Text(
                    text = if (neverUsedAge != null) "$usageBase - $neverUsedAge" else usageBase,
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
                // v1.0.16 (Phase 3, item 1): leak detective — a >= 5 GB
                // jump within 30 minutes between two refreshes.
                if (alerts.contains(UsageAlertReason.Leak)) {
                    Text(
                        text = "⚠ " + stringResource(R.string.alert_leak),
                        color = KhpColors.Amber, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            if (showServer) {
                Spacer(Modifier.height(2.dp))
                Text(text = row.serverName, color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
            }
        }
        // v1.0.13: the small 16dp circle sits at the left of EVERY card,
        // ALL the time (approved sample v1012-alwayscircle-sample.png).
        // The visible circle stays 16dp; its tap target is a 28dp box so
        // the tiny circle is still hittable, and the card body starts
        // where it did in v1.0.12 selection mode (36dp from the edge).
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 0.dp, end = 12.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Box(
                modifier = Modifier.size(28.dp).clickable(onClick = onCircleClick),
                contentAlignment = Alignment.Center,
            ) {
                SelectionCheckbox(selected = selected, modifier = Modifier.padding(top = 2.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) { cardBody() }
        }
    }
    }
    if (menuOpen) {
        KeyMenuDialog(
            displayName = displayName,
            isDisabled = row.isDisabled,
            onDismiss = { menuOpen = false },
            onCopy = { menuOpen = false; onCopy() },
            onShare = { menuOpen = false; onShare() },
            onQr = { menuOpen = false; onQr() },
            onEdit = { menuOpen = false; onEdit() },
            onRenew = { menuOpen = false; onRenew() },
            onChangeServer = { menuOpen = false; onChangeServer() },
            onToggleDisabled = { onToggleDisabled() },
            onDelete = { menuOpen = false; onDelete() },
        )
    }
}

/**
 * v1.0.12: the bulk-select checkbox — a SMALL 16dp circle (radius 8dp,
 * per the approved sample v1012-bulkdelete-sample.png; big circles are
 * hard to look at). Selected: lime fill + black check. Unselected: grey
 * outline, empty.
 */
@Composable
private fun SelectionCheckbox(selected: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(16.dp)
            .background(
                if (selected) KhpColors.Lime else Color.Transparent,
                CircleShape,
            )
            .border(
                2.dp,
                if (selected) KhpColors.Lime else KhpColors.OnSurfaceMuted,
                CircleShape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) {
            Icon(
                Icons.Filled.Check,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(12.dp),
            )
        }
    }
}

/** Small pill beside a key name — TG / VB (purple, v1.0.16) or 'FROM …' (blue, v1.0.16). */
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

/** v1.0.11: Credit pill (slot 2 in the key-card pill row).
 *  v1.0.16 (item 8): SOLID pink box with white "Credit" text
 *  (sample v1015-credit-pink-sample.png) — the old gold/amber pill
 *  is gone. Other amber usages (usage-bar >= 90%, warning texts)
 *  are untouched. */
@Composable
private fun CreditBadge() {
    Box(
        modifier = Modifier
            .background(KhpColors.Pink, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = stringResource(R.string.credit_badge),
            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White,
        )
    }
}

/**
 * v1.0.14: grey Disabled pill (slot 4 in the key-card pill row) —
 * Option A from v1014-disabled-sample.png, the dimmed card's partner.
 * Grey, NEVER red: red already means Delete/error in this app, so a
 * red OFF pill would read as a problem (Option B, not chosen).
 * Fixed grey in both themes, like the sample.
 * v1.0.15: RED "OFF" pill (sample v1015-off-pill-sample.png) — the
 * user wants the disabled state to read at a glance. The menu ON/OFF
 * switch stays exactly as built in v1.0.14.
 */
@Composable
private fun DisabledBadge() {
    Box(
        modifier = Modifier
            .background(KhpColors.Red, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp),
    ) {
        Text(
            text = stringResource(R.string.off_badge),
            fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color.White,
        )
    }
}

/** v1.0.7: the key's centered menu card — Copy / QR / Edit / Delete.
 *  v1.0.8: 'Change server' sits between Edit and Delete.
 *  v1.0.13: 'Disable key' / 'Enable key' sat between Change server and
 *  Delete (approved sample v1012-menu-toggle-sample.png). No switch on
 *  the card — the card-toggle design was shown and rejected.
 *  v1.0.14 (user 2026-12-09 22:34: 'ON / OFF ခလုတ်ထား လို့ Enable /
 *  Disable အစား'): the text row is REPLACED by an ON/OFF switch row
 *  (sample v1014-menu-switch-sample.png) — lime track + ON when the
 *  key is enabled, grey track + OFF when disabled. Tapping it flips
 *  the key through the same v1.0.13 mechanism ([onToggleDisabled]);
 *  the menu STAYS OPEN so the flip is visible in place — the switch
 *  is driven by [isDisabled], which the Flow updates once the server
 *  call lands (and the existing 'Key disabled' / 'Key enabled'
 *  toast confirms it). A failed toggle leaves the switch where it
 *  was and shows the error toast instead. The card pill + dimming +
 *  grey dot update with the same Flow emission. */
@Composable
private fun KeyMenuDialog(
    displayName: String,
    onDismiss: () -> Unit,
    onCopy: () -> Unit,
    onQr: () -> Unit,
    onEdit: () -> Unit,
    onChangeServer: () -> Unit,
    onDelete: () -> Unit,
    isDisabled: Boolean = false,
    onToggleDisabled: () -> Unit = {},
    // v1.0.15: Renew (after Edit Key) and Share (after Copy Key).
    onRenew: () -> Unit = {},
    onShare: () -> Unit = {},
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
                MenuRow(text = stringResource(R.string.copy_key), textColor = KhpColors.OnBackground, onClick = onCopy)
                MenuRow(text = stringResource(R.string.share), textColor = KhpColors.OnBackground, onClick = onShare)
                MenuRow(text = stringResource(R.string.qr_code_label), textColor = KhpColors.OnBackground, onClick = onQr)
                MenuRow(text = stringResource(R.string.edit_key_label), textColor = KhpColors.OnBackground, onClick = onEdit)
                MenuRow(text = stringResource(R.string.renew_key), textColor = KhpColors.OnBackground, onClick = onRenew)
                MenuRow(text = stringResource(R.string.change_server_label), textColor = KhpColors.OnBackground, onClick = onChangeServer)
                // v1.0.14: ON/OFF switch row — replaces the v1.0.13
                // 'Disable key' / 'Enable key' text row. The whole row
                // is tappable; the Switch itself consumes its own taps,
                // so one tap flips exactly once.
                Row(
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleDisabled)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(
                            if (isDisabled) R.string.key_state_off else R.string.key_state_on,
                        ),
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (isDisabled) KhpColors.OnSurfaceMuted else KhpColors.Lime,
                    )
                    Spacer(Modifier.weight(1f))
                    Switch(
                        checked = !isDisabled,
                        onCheckedChange = { onToggleDisabled() },
                        colors = SwitchDefaults.colors(
                            checkedTrackColor = KhpColors.Lime,
                            checkedThumbColor = Color.White,
                            uncheckedTrackColor = Color(0xFF5A5F5A),
                            uncheckedThumbColor = Color(0xFFC8CDC8),
                            uncheckedBorderColor = Color.Transparent,
                        ),
                    )
                }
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
    // v1.0.16 (item 9): the shown name follows the Exp toggle.
    showExpSuffix: Boolean = true,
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
                    text = SsLink.displayName(row.displayName, row.expiresAtEpochMs, showExpSuffix),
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

/**
 * v1.0.18 (item 7): bulk move — pick the destination server. Same row
 * style as [ChangeServerDialog] (current server greyed with "Current",
 * tap a server to pick it — the confirm dialog is the safeguard, so
 * there is no extra Next button here).
 */
@Composable
private fun MoveAllPickDialog(
    sourceServer: ServerEntity,
    servers: List<ServerEntity>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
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
                    text = stringResource(R.string.move_all_keys),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.move_all_pick_destination),
                    color = KhpColors.OnSurfaceMuted,
                    fontSize = 14.sp,
                )
                Spacer(Modifier.height(12.dp))
                servers.forEachIndexed { index, server ->
                    if (index > 0) Spacer(Modifier.height(8.dp))
                    val isCurrent = server.id == sourceServer.id
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .then(
                                if (isCurrent) Modifier
                                else Modifier.border(1.dp, KhpColors.SurfaceHigh, RoundedCornerShape(10.dp))
                                    .clickable { onPick(server.id) },
                            )
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = server.displayName.ifBlank { server.serverName },
                            fontSize = 16.sp,
                            color = if (isCurrent) KhpColors.OnSurfaceMuted else KhpColors.OnBackground,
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
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel), color = KhpColors.Lime)
                    }
                }
            }
        }
    }
}

/**
 * v1.0.18 (item 7): bulk move — confirmation (sample
 * v1018-advanced-3-detail-sample.png): "Move all keys", source ->
 * destination chips, "23 keys will move.", "Name, password, expiry
 * and GB stay the same.", "Sales stay on JP-FREE — no new sale.",
 * Cancel / Move.
 */
@Composable
private fun MoveAllConfirmDialog(
    sourceName: String,
    targetName: String,
    count: Int,
    onDismiss: () -> Unit,
    onMove: () -> Unit,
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
                    text = stringResource(R.string.move_all_keys),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier.border(1.dp, KhpColors.SurfaceHigh, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(text = sourceName, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Text(text = "  →  ", fontSize = 16.sp, color = KhpColors.OnSurfaceMuted)
                    Box(
                        modifier = Modifier.border(1.dp, KhpColors.SurfaceHigh, RoundedCornerShape(8.dp))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                    ) {
                        Text(text = targetName, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = pluralStringResource(R.plurals.move_all_count, count, count),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.move_all_same),
                    fontSize = 13.sp,
                    color = KhpColors.OnSurfaceMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.move_all_sales_stay, sourceName),
                    fontSize = 13.sp,
                    color = KhpColors.OnSurfaceMuted,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(stringResource(R.string.cancel), color = KhpColors.Lime)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = onMove,
                        colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                    ) { Text(stringResource(R.string.move), fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

/**
 * v1.0.18 (item 7): bulk move — progress. While the run is going the
 * dialog shows "12/23 moved" with a progress bar and no buttons (the
 * run continues in the ViewModel even if the dialog is dismissed).
 * When finished it shows the final count — or "Stopped at <key>" in
 * red when a failure stopped the run (already-moved keys stay moved)
 * — with a Done button.
 */
@Composable
private fun MoveAllProgressDialog(
    state: MainViewModel.MoveAllState?,
    onDismiss: () -> Unit,
    onDone: () -> Unit,
) {
    val moved = state?.moved ?: 0
    val total = state?.total ?: 0
    val finished = state?.finished == true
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
                    text = stringResource(R.string.move_all_keys),
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = stringResource(R.string.move_all_moved, moved, total),
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { if (total > 0) moved.toFloat() / total.toFloat() else 0f },
                    modifier = Modifier.fillMaxWidth(),
                    color = KhpColors.Lime,
                    trackColor = KhpColors.SurfaceHigh,
                    drawStopIndicator = {},
                )
                if (finished) {
                    Spacer(Modifier.height(12.dp))
                    if (state?.failedKeyName != null) {
                        Text(
                            text = stringResource(R.string.move_all_stopped_at, state.failedKeyName),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = KhpColors.Red,
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        Text(
                            text = pluralStringResource(R.plurals.move_all_done, moved, moved),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = KhpColors.Lime,
                            textAlign = TextAlign.Center,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        Button(
                            onClick = onDone,
                            colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                        ) { Text(stringResource(R.string.ok), fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

/** v1.0.7: QR code dialog — the tagged share link as a scannable code. */
@Composable
private fun QrCodeDialog(row: KeyRow, onDismiss: () -> Unit, showExpSuffix: Boolean = true) {
    val tagged = remember(row) {
        // The QR / share link ALWAYS carries the _Exp_ tag, even when
        // the Exp toggle hides it from the list name (v1.0.16 item 9).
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
                    text = SsLink.displayName(row.displayName, row.expiresAtEpochMs, showExpSuffix),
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
 *  - Don't-count + TG / VIBER boxes under Credit, no subtexts.
 *  v1.0.13: compact so EVERYTHING fits one screen with NO scroll
 *  (sample v1013-addkey-fit-sample.png) — ~40dp preset rows, Custom GB
 *  + Custom price on ONE row, 48dp fields, tight gaps, compact
 *  checkbox rows. Nothing removed, no behaviour changed.
 *  v1.0.14: the 48dp fields CUT OFF typed text at the bottom (a
 *  Material3 OutlinedTextField is designed for 56dp — forcing 48dp
 *  squeezes its label + text + padding). Fields are back to 56dp;
 *  the screen still fits with no scroll because the gaps shrank
 *  (6dp → 4dp), preset rows tightened (8dp → 6dp vertical padding)
 *  and the Edit-presets button dropped to 24dp — net height is
 *  ~6dp SHORTER than v1.0.13. Nothing removed, no behaviour changed. */
@Composable
private fun AddKeyDialog(vm: MainViewModel, onDismiss: () -> Unit, onEditPresets: () -> Unit) {
    val context = LocalContext.current
    val presets by vm.presets.collectAsState()
    // v1.0.15 (item 12): the selected server's existing key names,
    // for the duplicate-name warning in create().
    val existingKeys by vm.keysForSelected.collectAsState()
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
    // v1.0.15 (item 12): the duplicate warning's state — confirmed
    // once, the re-run creates past the warning.
    var showDuplicateConfirm by remember { mutableStateOf(false) }
    var duplicateConfirmed by remember { mutableStateOf(false) }
    // v1.0.16 (Phase 2, item 4): Bulk mode — many names, one preset.
    var bulkMode by remember { mutableStateOf(false) }
    var bulkNamesText by remember { mutableStateOf("") }

    val customActive = customGb.isNotBlank() || customDateMs != null ||
        customPrice.isNotBlank() || gbFocused || priceFocused
    // v1.0.16 (Phase 2, item 4): Bulk is preset-only — a stale Custom
    // entry must never disable the preset rows in Bulk mode.
    val presetsDisabled = customActive && !bulkMode
    val customDisabled = selectedPreset != null

    fun create() {
        if (name.isBlank()) { errorRes = R.string.error_name_required; return }
        // v1.0.9: GB is required — a preset (its GB counts) or a Custom GB.
        if (!hasGbForCreate(selectedPreset, customGb)) { errorRes = R.string.enter_gb; return }
        // Custom GB / price parse first — the preset path ignores the
        // custom fields (disabled while a preset is selected), so only
        // validate them when no preset is chosen.
        val gb = if (selectedPreset == null) customGb.trim().let { if (it.isEmpty()) null else it.toLongOrNull() } else null
        if (selectedPreset == null && customGb.isNotBlank() && gb == null) { errorRes = R.string.invalid_gb; return }
        val price = if (selectedPreset == null) customPrice.trim().let { if (it.isEmpty()) null else it.toLongOrNull() } else null
        if (selectedPreset == null && customPrice.isNotBlank() && price == null) { errorRes = R.string.invalid_price; return }
        // v1.0.15 (item 12): warn when the name already exists on this
        // server — plain names, case-insensitive. "Create anyway"
        // re-runs create() past the warning; Cancel keeps the dialog.
        if (!duplicateConfirmed && isDuplicateKeyName(name.trim(), existingKeys.map { it.displayName })) {
            showDuplicateConfirm = true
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
        val expiresAt = customDateMs?.let { ExpiryInput.night12(it) }
        vm.createKey(
            gb = gb, expiresAtEpochMs = expiresAt, isCredit = isCredit, priceKs = price,
            name = name.trim(), dontCount = dontCount, isTelegram = isTelegram, isViber = isViber,
            toastOnCreate = false, onCreated = onCreated,
        )
        onDismiss()
    }

    /**
     * v1.0.16 (Phase 2, item 4): Bulk create — one preset for every
     * name, one name per line. Names that already exist on this
     * server are skipped (the ViewModel checks the cached keys and
     * reports them); one toast at the end says how many were created
     * and which were not. No links are copied — there are too many
     * to paste at once. The ViewModel does ONE refresh at the end,
     * never one per key.
     */
    fun createBulk() {
        if (selectedPreset == null) { errorRes = R.string.bulk_select_preset; return }
        val names = parseBulkNames(bulkNamesText)
        if (names.isEmpty()) { errorRes = R.string.bulk_no_names; return }
        val preset = selectedPreset!!
        vm.createKeysBulk(
            preset = preset,
            names = names,
            isCredit = isCredit,
            dontCount = dontCount,
            isTelegram = isTelegram,
            isViber = isViber,
        ) { result ->
            val notCreated = result.skipped + result.failed
            val text = if (notCreated.isEmpty()) {
                context.getString(R.string.bulk_created, result.created, 0)
            } else {
                context.getString(
                    R.string.bulk_created_skipped,
                    result.created,
                    notCreated.joinToString(", "),
                )
            }
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
            onDismiss()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_key_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                // v1.0.16 (Phase 2, item 4): Single / Bulk toggle — Bulk
                // swaps the one name field for a multi-line list; the
                // preset rows and the checkboxes below apply to every
                // key in both modes. Single mode is exactly as before.
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { bulkMode = false },
                        modifier = Modifier.weight(1f),
                        colors = if (!bulkMode) ButtonDefaults.outlinedButtonColors(
                            containerColor = KhpColors.Lime, contentColor = Color.Black,
                        ) else ButtonDefaults.outlinedButtonColors(),
                    ) { Text(stringResource(R.string.single_key), fontWeight = FontWeight.Bold) }
                    OutlinedButton(
                        onClick = { bulkMode = true },
                        modifier = Modifier.weight(1f),
                        colors = if (bulkMode) ButtonDefaults.outlinedButtonColors(
                            containerColor = KhpColors.Lime, contentColor = Color.Black,
                        ) else ButtonDefaults.outlinedButtonColors(),
                    ) { Text(stringResource(R.string.bulk), fontWeight = FontWeight.Bold) }
                }
                if (bulkMode) {
                    OutlinedTextField(
                        value = bulkNamesText,
                        onValueChange = { bulkNamesText = it; errorRes = null },
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        label = { Text(stringResource(R.string.bulk_names_label)) },
                        placeholder = { Text(stringResource(R.string.bulk_names_hint)) },
                        singleLine = false,
                        maxLines = 8,
                    )
                } else {
                    OutlinedTextField(
                        value = name, onValueChange = { name = it; errorRes = null },
                        modifier = Modifier.fillMaxWidth().height(60.dp),
                        label = { Text(stringResource(R.string.key_name) + " *") },
                        placeholder = { Text(stringResource(R.string.key_name)) },
                        singleLine = true,
                    )
                }
                Text(stringResource(R.string.preset), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                presets.forEach { preset ->
                    PresetRow(
                        preset = preset,
                        selected = selectedPreset == preset,
                        enabled = !presetsDisabled,
                        compact = true,
                        onClick = {
                            selectedPreset = if (selectedPreset == preset) null else preset
                        },
                    )
                }
                TextButton(
                    onClick = onEditPresets,
                    modifier = Modifier.height(24.dp),
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(stringResource(R.string.edit_presets), color = KhpColors.Lime)
                }
                // v1.0.16 (Phase 2, item 4): Bulk is preset-only — the
                // Custom GB / price / date fields are hidden in Bulk
                // mode (one preset covers every key); Single mode
                // keeps them exactly as before.
                if (!bulkMode) {
                    Text(stringResource(R.string.custom), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    // v1.0.13: Custom GB + Custom price share ONE row (half
                    // width each) — saves a whole field height.
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customGb,
                            onValueChange = { customGb = it.filter { c -> c.isDigit() } },
                            modifier = Modifier.weight(1f).height(60.dp).onFocusChanged { gbFocused = it.isFocused },
                            label = { Text(stringResource(R.string.custom_gb)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            enabled = !customDisabled,
                        )
                        OutlinedTextField(
                            value = customPrice,
                            onValueChange = { customPrice = it.filter { c -> c.isDigit() } },
                            modifier = Modifier.weight(1f).height(60.dp).onFocusChanged { priceFocused = it.isFocused },
                            label = { Text(stringResource(R.string.custom_price)) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            enabled = !customDisabled,
                        )
                    }
                    DatePickerField(
                        dateMs = customDateMs,
                        enabled = !customDisabled,
                        onDatePicked = { customDateMs = it },
                        compact = true,
                    )
                }
                // v1.0.9: Credit on ONE line — "Credit - customer pays later".
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        Checkbox(checked = isCredit, onCheckedChange = { isCredit = it })
                    }
                    Text(stringResource(R.string.credit_one_line), fontSize = 14.sp)
                }
                // v1.0.15: NO bordered boxes around the checkboxes
                // (sample v1015-addkey-sample.png) — plain rows, and
                // ALL checkbox squares share ONE left edge (Credit,
                // Don't count, TG), with VIBER in a fixed second
                // column on the same row. Same Unspecified minimum
                // size as the Credit row above, so the squares line
                // up exactly. Nothing removed — only the boxes.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                        Checkbox(checked = dontCount, onCheckedChange = { dontCount = it })
                    }
                    Text(stringResource(R.string.dont_count), fontSize = 14.sp)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                Checkbox(checked = isTelegram, onCheckedChange = { isTelegram = it })
                            }
                            Text("TG", fontSize = 14.sp)
                        }
                    }
                    Box(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                                Checkbox(checked = isViber, onCheckedChange = { isViber = it })
                            }
                            Text(stringResource(R.string.viber), fontSize = 14.sp)
                        }
                    }
                }
                if (errorRes != null) {
                    Text(stringResource(errorRes!!), color = KhpColors.Red, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { if (bulkMode) createBulk() else create() },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) {
                Text(
                    stringResource(if (bulkMode) R.string.bulk_create else R.string.create_and_copy),
                    fontWeight = FontWeight.Bold,
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
        },
    )
    // v1.0.15 (item 12): duplicate-name warning — lime "Create anyway"
    // (NOT the red ConfirmDialog: creating is not destructive).
    if (showDuplicateConfirm) {
        AlertDialog(
            onDismissRequest = { showDuplicateConfirm = false },
            title = { Text(stringResource(R.string.add_key_title), fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.duplicate_key_warning, name.trim())) },
            confirmButton = {
                Button(
                    onClick = {
                        showDuplicateConfirm = false
                        duplicateConfirmed = true
                        create()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                ) { Text(stringResource(R.string.create_anyway), fontWeight = FontWeight.Bold) }
            },
            dismissButton = {
                TextButton(onClick = { showDuplicateConfirm = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

/** v1.0.7: bordered checkbox box — v1.0.15: the Add-key dialog uses
 *  plain rows now, so this box lives only in the Edit-key dialog
 *  (Don't-count / TG / VIBER there keep their borders). v1.0.13
 *  [compact] is the Add-key one-screen layout: the Checkbox drops its
 *  48dp minimum touch target (18dp box) and the row padding tightens —
 *  the Edit-key dialog keeps the roomy default. */
@Composable
private fun CheckBoxCard(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    Row(
        modifier = modifier
            .border(1.dp, KhpColors.SurfaceHigh, RoundedCornerShape(8.dp))
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 8.dp, vertical = if (compact) 2.dp else 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (compact) {
            CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
                Checkbox(checked = checked, onCheckedChange = onCheckedChange)
            }
        } else {
            Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        }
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
    /** v1.0.13: 48dp field for the Add-key one-screen layout.
     *  v1.0.14: 56dp — 48dp cut off the typed date text at the
     *  bottom (see AddKeyDialog); the one-screen fit is kept by
     *  the tighter gaps/rows there instead.
     *  v1.0.15: 60dp — fields a touch taller with more inner
     *  padding so the text sits fully clear; the fit is kept by
     *  the tighter preset rows (4dp compact padding). */
    compact: Boolean = false,
) {
    var showPicker by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = dateMs?.let { ExpiryInput.formatDateDdMmYyyy(it) } ?: "",
        onValueChange = {},
        modifier = Modifier.fillMaxWidth()
            .let { if (compact) it.height(60.dp) else it }
            .clickable(enabled = enabled) { showPicker = true },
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

/** v1.0.7: preset row — v1.0.13 [compact] is the Add-key one-screen
 *  layout (~40dp rows: 15sp text, 8dp vertical padding). v1.0.14:
 *  compact padding is 6dp (~36dp rows) to pay for the taller 56dp
 *  text fields — the dialog still fits one screen. v1.0.15:
 *  compact padding is 4dp (~32dp rows) to pay for the taller 60dp
 *  fields. The Edit-key dialog keeps the roomy default. */
@Composable
private fun PresetRow(
    preset: KeyPreset,
    selected: Boolean = false,
    enabled: Boolean = true,
    compact: Boolean = false,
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
            .padding(horizontal = 12.dp, vertical = if (compact) 4.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${preset.months}M • ${preset.gb} GB",
            fontWeight = FontWeight.Bold,
            fontSize = if (compact) 15.sp else 16.sp,
            color = if (selected) Color.Black else KhpColors.OnBackground,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${UsageFormat.formatKs(preset.priceKs)} Ks",
            color = if (selected) Color.Black else KhpColors.Lime,
            fontWeight = FontWeight.Bold,
            fontSize = if (compact) 15.sp else 16.sp,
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
                // v1.0.9: Credit on ONE line — "Credit - customer pays later".
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isCredit, onCheckedChange = { isCredit = it })
                    Text(stringResource(R.string.credit_one_line), fontSize = 14.sp)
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
    // v1.0.15: the rows are the ACTUAL presets, variable length — a
    // small red − circle at the left of every row removes it, "+ Add
    // preset" appends a blank row (e.g. for a 6M preset). The last
    // remaining preset cannot be removed (its − is greyed/disabled).
    // Removing a preset never touches keys already made with it —
    // presets are only defaults for new keys. The column scrolls so
    // many rows cannot overflow the dialog. Cancel / Save stay at
    // the bottom. (Sample v1015-presets-sample.png.)
    var rows by remember {
        mutableStateOf(
            presets.map { Triple(it.months.toString(), it.gb.toString(), it.priceKs.toString()) }
                .ifEmpty { listOf(Triple("", "", "")) },
        )
    }
    var showError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.key_presets), fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                rows.forEachIndexed { i, triple ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val canRemove = rows.size > 1
                        Box(
                            modifier = Modifier.size(28.dp)
                                .background(
                                    if (canRemove) KhpColors.Red else KhpColors.SurfaceHigh,
                                    CircleShape,
                                )
                                .clickable(enabled = canRemove) {
                                    rows = rows.filterIndexed { j, _ -> j != i }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("−", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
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
                TextButton(
                    onClick = { rows = rows + Triple("", "", "") },
                    contentPadding = PaddingValues(0.dp),
                ) {
                    Text(stringResource(R.string.add_preset), color = KhpColors.Lime)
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
 *  anywhere, and NEVER the user's real name — KHP25 only.
 *  v1.0.14: a compact 'Check update' pill in the empty top-right of
 *  the title row (sample v1014-about-drawer-sample.png) — the SAME
 *  manual check as Settings (see [manualUpdateCheckAction]): newer +
 *  APK opens the Update dialog, newer + no APK the plain no-asset
 *  message, up to date a short toast. The title takes the remaining
 *  width ([Modifier.weight]), so the pill can never overlap the
 *  title or the body below: at 390px the dialog is ~342dp wide, the
 *  title row ~294dp, 'About' ~55dp + the pill ~115dp in EN and
 *  ~150dp in MY — both well inside. The pill is a bordered Box,
 *  not a Button, so no 40dp button minimum height fights the 30dp
 *  pill height. */
@Composable
private fun AboutDialog(
    onDismiss: () -> Unit,
    vm: MainViewModel,
    onUpdateAvailable: (AppUpdate.ReleaseInfo) -> Unit,
    onUpdateNoAsset: (AppUpdate.ReleaseInfo) -> Unit,
) {
    val context = LocalContext.current
    fun openUrl(url: String) {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        }
    }
    // v1.0.14: same manual-check handling as SettingsScreen — one
    // shared mapping ([manualUpdateCheckAction]), so the two places
    // can never drift apart.
    var checkingUpdate by remember { mutableStateOf(false) }
    fun checkUpdate() {
        if (checkingUpdate) return
        checkingUpdate = true
        vm.checkForUpdate(manual = true) { result ->
            checkingUpdate = false
            when (val action = manualUpdateCheckAction(result)) {
                is ManualUpdateAction.ShowUpdate -> onUpdateAvailable(action.release)
                is ManualUpdateAction.ShowNoAsset -> onUpdateNoAsset(action.release)
                is ManualUpdateAction.ShowToast -> Toast.makeText(
                    context,
                    context.getString(action.resId),
                    Toast.LENGTH_SHORT,
                ).show()
                ManualUpdateAction.Silent -> Unit
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.about),
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Box(
                    modifier = Modifier.height(30.dp)
                        .border(1.dp, KhpColors.Lime, RoundedCornerShape(15.dp))
                        .clickable(enabled = !checkingUpdate) { checkUpdate() }
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.update_check),
                        color = KhpColors.Lime,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        },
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
 *  prompt and dismisses the dialog (see AppNav).
 *  v1.0.18 (item 4): [needsMigration] — the installed app was signed
 *  with a different certificate than the releases, so the update
 *  cannot install over it: the dialog warns BEFORE downloading and
 *  offers [onBackupNow] (backup → uninstall → install → restore). */
@Composable
private fun UpdateDialog(
    release: AppUpdate.ReleaseInfo,
    downloadState: UpdateDownloadState,
    onDismiss: () -> Unit,
    onUpdate: () -> Unit,
    onCloseAfterFailure: () -> Unit,
    needsMigration: Boolean = false,
    onBackupNow: (() -> Unit)? = null,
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
                        // v1.0.18 (item 4): migration warning FIRST —
                        // before the notes, before the download.
                        if (needsMigration) {
                            Text(
                                stringResource(R.string.update_migration_warning),
                                fontSize = 14.sp, fontWeight = FontWeight.Bold,
                                color = KhpColors.Red,
                            )
                            if (onBackupNow != null) {
                                OutlinedButton(
                                    onClick = onBackupNow,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        stringResource(R.string.auto_backup_now),
                                        fontWeight = FontWeight.Bold,
                                    )
                                }
                            }
                        }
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

/** v1.0.13: a newer release exists, but its APK asset is not attached
 *  yet — say so plainly, with no Update button and no generic failure
 *  message. One Close button; the check runs again on the next launch. */
@Composable
private fun UpdateNoAssetDialog(
    release: AppUpdate.ReleaseInfo,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                stringResource(R.string.update_title),
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Text(
                stringResource(R.string.update_ready_no_asset, release.tag),
                fontSize = 14.sp,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
    )
}

/**
 * v1.0.13: persistent update banner at the top of the key screen — lime
 * bar, "Update available — vX.Y.Z", an Update button and a dismiss ✕.
 * Update starts the existing download/install flow (download + the
 * update dialog showing its progress); ✕ hides the banner until the
 * next launch. The banner sits above the list in the normal column, so
 * the list scrolls under it like any other header row.
 */
@Composable
private fun UpdateBanner(
    release: AppUpdate.ReleaseInfo,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(KhpColors.Lime, RoundedCornerShape(8.dp))
            .padding(start = 12.dp, top = 4.dp, bottom = 4.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.update_banner, release.tag),
            color = Color.Black,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            modifier = Modifier.weight(1f),
        )
        TextButton(
            onClick = onUpdate,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
        ) {
            Text(
                stringResource(R.string.update_update),
                color = Color.Black,
                fontWeight = FontWeight.Bold,
                fontSize = 14.sp,
            )
        }
        IconButton(onClick = onDismiss, modifier = Modifier.size(32.dp)) {
            Icon(
                Icons.Filled.Close,
                contentDescription = null,
                tint = Color.Black,
                modifier = Modifier.size(18.dp),
            )
        }
    }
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
    // v1.0.16 (item 9): "Delete expired keys" moved here from the
    // removed top ⋮ menu — same confirm dialog, count shown first.
    expiredCount: Int = 0,
    onDeleteExpired: (Int) -> Unit = {},
    // v1.0.18 (item 7): "Move all keys" — only shown when this server
    // HAS keys (keyCount > 0).
    keyCount: Int = 0,
    onMoveAllKeys: () -> Unit = {},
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
                // v1.0.16 (item 9): moved here from the removed top ⋮
                // menu — only shown when this server HAS expired keys,
                // exactly as the old menu did.
                if (expiredCount > 0) {
                    MenuRow(text = stringResource(R.string.delete_expired_keys), textColor = KhpColors.OnBackground, onClick = { onDeleteExpired(expiredCount) })
                }
                // v1.0.18 (item 7): Move all keys — only when the
                // server has keys to move.
                if (keyCount > 0) {
                    MenuRow(text = stringResource(R.string.move_all_keys), textColor = KhpColors.OnBackground, onClick = onMoveAllKeys)
                }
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
    /** v1.0.13: a manual check that finds a newer release with no APK. */
    onUpdateNoAsset: (AppUpdate.ReleaseInfo) -> Unit,
    /**
     * v1.0.16 (Phase 3, item 3): ask for the notification permission
     * when the user turns server-down alerts on without it (Android
     * 13+). The launcher lives in AppNav; granting it enables the
     * toggle there.
     */
    onRequestNotificationPermission: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    // v1.0.15: when the last backup was actually sent (for the
    // "Last sent: ..." line under "Backup now").
    val lastBackupSentAt by vm.lastBackupSentAt.collectAsState()
    // v1.0.17 (item 4): when the last auto-backup run FAILED (for
    // the red health warning). The worker writes both stamps while
    // the app is open, so Settings re-reads them on entry.
    val lastAutoBackupFailedAt by vm.lastAutoBackupFailedAt.collectAsState()
    LaunchedEffect(Unit) { vm.refreshBackupStatus() }
            // v1.0.4: App Lock (PIN) state.
    var lockEnabled by remember { mutableStateOf(App.isAppLockEnabled(app)) }
    var showSetPin by remember { mutableStateOf(false) }
    var showEnterPin by remember { mutableStateOf(false) }
    // v1.0.16 (Phase 2, item 3): fingerprint unlock — default OFF,
    // shown only while the lock is on (no lock, nothing to unlock).
    var fingerprintEnabled by remember { mutableStateOf(App.isFingerprintUnlockEnabled(app)) }
    val biometricAvailable = remember {
        fingerprintCanBeOffered(biometricState(context), Build.VERSION.SDK_INT)
    }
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
            // v1.0.15: NO Language section — Burmese does not work on
            // his phone, so the whole section is gone and the app is
            // English-only; Appearance is the first section (sample
            // v1015-no-language-sample.png).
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
            // v1.0.16 (Phase 2, item 3): fingerprint unlock — only
            // while the lock is on. The switch is offered only when
            // the device can do it (API 28+ with an enrolled
            // fingerprint); otherwise the row explains why. Turning it
            // off returns to PIN-only; the PIN hash is never touched.
            if (lockEnabled) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.fingerprint_unlock), fontSize = 16.sp)
                        Text(
                            stringResource(
                                if (biometricAvailable) R.string.fingerprint_hint
                                else R.string.fingerprint_not_enrolled,
                            ),
                            fontSize = 13.sp, color = KhpColors.OnSurfaceMuted,
                        )
                    }
                    Switch(
                        checked = fingerprintEnabled,
                        enabled = biometricAvailable,
                        onCheckedChange = { want ->
                            fingerprintEnabled = want
                            App.setFingerprintUnlockEnabled(app, want)
                        },
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.hide_expired), fontSize = 16.sp)
                }
                Switch(checked = hideExpired, onCheckedChange = onToggleHideExpired)
            }
            Spacer(Modifier.height(16.dp))
            // v1.0.16 (Phase 3, Settings): one Alerts section, three
            // independent toggles. Leak covers the usage-alert
            // notifications as a group (leak + near-limit + fast-use);
            // GB-out covers the prediction badges + their
            // notifications; server-down covers the 30-minute health
            // worker. Server-down needs the notification permission on
            // Android 13+: turning it on without the permission asks
            // for it first, and the toggle stays off if denied.
            Text(stringResource(R.string.alerts_title), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            // v1.0.18 (item 5): one-time notice — the alerts below
            // cannot reach the user while notifications are off
            // (permission denied or system notifications disabled).
            // Shown once: the flag is stamped the first time it
            // appears, so it never nags.
            val notifOffReminderShown = remember {
                context.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
                    .getBoolean(PREFS_NOTIF_OFF_REMINDER_SHOWN, false)
            }
            if (!areAlertNotificationsEnabled(context) && !notifOffReminderShown) {
                LaunchedEffect(Unit) {
                    context.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
                        .edit().putBoolean(PREFS_NOTIF_OFF_REMINDER_SHOWN, true).apply()
                }
                Text(
                    text = stringResource(R.string.alerts_notif_off),
                    fontSize = 14.sp, fontWeight = FontWeight.Bold,
                    color = KhpColors.Amber,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            val leakAlertsEnabled by vm.leakAlertsEnabled.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.alert_leak_toggle), fontSize = 16.sp)
                    Text(stringResource(R.string.alert_leak_toggle_hint), fontSize = 13.sp, color = KhpColors.OnSurfaceMuted)
                }
                Switch(checked = leakAlertsEnabled, onCheckedChange = { vm.setLeakAlertsEnabled(it) })
            }
            val gbPredictionEnabled by vm.gbPredictionEnabled.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.alert_gb_prediction), fontSize = 16.sp)
                    Text(stringResource(R.string.alert_gb_prediction_hint), fontSize = 13.sp, color = KhpColors.OnSurfaceMuted)
                }
                Switch(checked = gbPredictionEnabled, onCheckedChange = { vm.setGbPredictionEnabled(it) })
            }
            val serverDownEnabled by vm.serverDownAlertsEnabled.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.alert_server_down), fontSize = 16.sp)
                    Text(stringResource(R.string.alert_server_down_hint), fontSize = 13.sp, color = KhpColors.OnSurfaceMuted)
                }
                Switch(
                    checked = serverDownEnabled,
                    onCheckedChange = { want ->
                        if (want && !canPostNotifications(context)) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                onRequestNotificationPermission()
                            } else {
                                vm.setServerDownAlertsEnabled(true)
                            }
                        } else {
                            vm.setServerDownAlertsEnabled(want)
                        }
                    },
                )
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
            // v1.0.7: Auto backup (Telegram) — the bot tokens and chat IDs
            // are entered once by the user on this phone and stored
            // encrypted; they are NEVER prefilled or hardcoded. The toggle
            // schedules / cancels the daily worker; 'Backup now' sends
            // every server's file immediately. v1.0.11: two bot entries,
            // one (token + chat ID) per bot, "+ Add bot" adds more.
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
                            // v1.0.17 (item 2): enabling schedules BOTH
                            // times (Time 2 only when set); disabling
                            // cancels both. v1.0.18 (item 8): enabling
                            // also (re-)schedules the midnight sales
                            // report when its toggle is on; disabling
                            // cancels the report too (no daily backup =
                            // no report).
                            if (want) {
                                scheduleAutoBackups(context, settings)
                                if (settings.dailySalesReport) scheduleDailySalesReport(context)
                            } else {
                                cancelAutoBackup(context)
                                cancelDailySalesReport(context)
                            }
                        },
                    )
                }
                // v1.0.18 (item 6): Backup on key change — a separate
                // toggle under the daily one; default ON. The worker
                // only runs while the daily toggle above is ON and a
                // bot is configured.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.backup_on_key_change), fontSize = 16.sp)
                        Text(stringResource(R.string.backup_on_key_change_hint), fontSize = 13.sp, color = KhpColors.OnSurfaceMuted)
                    }
                    Switch(
                        checked = settings.backupOnKeyChange,
                        onCheckedChange = { want -> save(settings.copy(backupOnKeyChange = want)) },
                    )
                }
                // v1.0.18 (item 8): Daily sales report — a separate
                // toggle; default OFF. Scheduling happens in
                // scheduleDailySalesReport below (only while the daily
                // toggle above is ON); turning it off cancels the
                // midnight work.
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.daily_sales_report), fontSize = 16.sp)
                        Text(stringResource(R.string.daily_sales_report_hint), fontSize = 13.sp, color = KhpColors.OnSurfaceMuted)
                    }
                    Switch(
                        checked = settings.dailySalesReport,
                        onCheckedChange = { want ->
                            save(settings.copy(dailySalesReport = want))
                            // Only schedule while the daily backup is
                            // ON (the worker no-ops otherwise); turning
                            // the daily toggle on later re-schedules it.
                            if (want && settings.enabled) scheduleDailySalesReport(context)
                            else if (!want) cancelDailySalesReport(context)
                        },
                    )
                }
                // v1.0.15: "Backup now" sits directly under the toggle
                // — the important action goes atop of all (sample
                // v1015-backupnow-sample.png). Full-width lime button
                // with a "Last sent: ..." line under it ("Never sent
                // yet" when no backup has ever been sent).
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = { vm.backupNow() },
                    colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                ) { Text(stringResource(R.string.auto_backup_now), fontWeight = FontWeight.Bold, fontSize = 16.sp) }
                Text(
                    text = if (lastBackupSentAt != null) {
                        stringResource(
                            R.string.backup_last_sent,
                            SimpleDateFormat("MMM d, yyyy hh:mm a", Locale.US)
                                .format(Date(lastBackupSentAt!!)),
                        )
                    } else {
                        stringResource(R.string.backup_never_sent)
                    },
                    fontSize = 13.sp, color = KhpColors.OnSurfaceMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
                // v1.0.17 (item 4): backup HEALTH warning — a clear RED
                // line while Daily auto backup is ON but the backup is
                // not working: no bot configured at all, or the last
                // send failed (and no successful send since). "Never
                // sent yet" alone is NOT the warning — this line is.
                if (settings.enabled) {
                    val noBot = settings.sendTargets().isEmpty()
                    val lastFailed = lastAutoBackupFailedAt != null &&
                        (lastBackupSentAt == null || lastAutoBackupFailedAt!! > lastBackupSentAt!!)
                    if (noBot || lastFailed) {
                        Text(
                            text = stringResource(
                                if (noBot) R.string.backup_warning_no_bot
                                else R.string.backup_warning_last_failed,
                            ),
                            fontSize = 13.sp, fontWeight = FontWeight.Bold,
                            color = KhpColors.Red,
                            modifier = Modifier.padding(top = 6.dp),
                        )
                    }
                }
                // v1.0.16 (Phase 2, item 2): backup hour — tap to pick
                // the hour the daily backup is sent (minutes fixed at
                // :00). A change saves the hour and, while the backup
                // is enabled, re-enqueues the work so the next run
                // lands on the chosen hour.
                var showBackupHourPicker by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable { showBackupHourPicker = true }
                        .padding(vertical = 8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        // v1.0.17 (item 2): this is Time 1 (09:00
                        // default, unchanged); Time 2 follows below.
                        Text(stringResource(R.string.backup_time_1), fontSize = 16.sp)
                        Text(
                            stringResource(R.string.backup_time_hint),
                            fontSize = 13.sp, color = KhpColors.OnSurfaceMuted,
                        )
                    }
                    Text(
                        formatBackupTime12Hour(settings.backupHour, settings.backupMinute),
                        fontSize = 16.sp, fontWeight = FontWeight.Bold, color = KhpColors.Lime,
                    )
                }
                if (showBackupHourPicker) {
                    BackupHourPickerDialog(
                        currentHour = settings.backupHour,
                        currentMinute = settings.backupMinute,
                        onDismiss = { showBackupHourPicker = false },
                        onConfirm = { hour, minute ->
                            showBackupHourPicker = false
                            if (hour != settings.backupHour || minute != settings.backupMinute) {
                                val next = settings.copy(backupHour = hour, backupMinute = minute)
                                save(next)
                                if (next.enabled) rescheduleAutoBackup(context, hour, minute = minute)
                            }
                        },
                    )
                }
                // v1.0.17 (item 2): Backup Time 2 — a SECOND daily
                // send at a second hour the user picks himself. LEFT
                // UNSET by default (no fixed 21:00 — he rejected it):
                // unset = one send a day, set = two sends a day. The
                // picker's "Not set" clears it again.
                var showBackupHour2Picker by remember { mutableStateOf(false) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                        .clickable { showBackupHour2Picker = true }
                        .padding(vertical = 8.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.backup_time_2), fontSize = 16.sp)
                        Text(
                            stringResource(R.string.backup_time_2_hint),
                            fontSize = 13.sp, color = KhpColors.OnSurfaceMuted,
                        )
                    }
                    Text(
                        text = settings.backupHour2?.let {
                            formatBackupTime12Hour(it, settings.backupMinute2 ?: 0)
                        }
                            ?: stringResource(R.string.backup_time_not_set),
                        fontSize = 16.sp, fontWeight = FontWeight.Bold, color = KhpColors.Lime,
                    )
                }
                if (showBackupHour2Picker) {
                    BackupHourPickerDialog(
                        currentHour = settings.backupHour2 ?: settings.backupHour,
                        currentMinute = settings.backupMinute2 ?: settings.backupMinute,
                        onDismiss = { showBackupHour2Picker = false },
                        onConfirm = { hour, minute ->
                            showBackupHour2Picker = false
                            if (hour != settings.backupHour2 || minute != settings.backupMinute2) {
                                val next = settings.copy(backupHour2 = hour, backupMinute2 = minute)
                                save(next)
                                if (next.enabled) {
                                    rescheduleAutoBackup(
                                        context, hour, AUTO_BACKUP_UNIQUE_WORK_NAME_2, minute,
                                    )
                                }
                            }
                        },
                        onClear = {
                            showBackupHour2Picker = false
                            if (settings.backupHour2 != null) {
                                save(settings.copy(backupHour2 = null))
                                if (settings.enabled) cancelAutoBackupSecond(context)
                            }
                        },
                    )
                }
                // v1.0.11: two bots — one (bot token + chat ID) entry per
                // bot; each bot sends the backup to its paired chat ID.
                // "+ Add bot" appends another empty entry. v1.0.15: the
                // red − circle on a Bot heading removes that entry (the
                // last one stays); a blank entry is simply skipped at
                // send time.
                settings.entries.forEachIndexed { index, entry ->
                    val heading = when (index) {
                        0 -> stringResource(R.string.auto_backup_bot_1)
                        1 -> stringResource(R.string.auto_backup_bot_2)
                        else -> stringResource(R.string.auto_backup_bot_number, index + 1)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            heading, fontWeight = FontWeight.Bold, fontSize = 16.sp,
                            modifier = Modifier.weight(1f),
                        )
                        // v1.0.15: red − circle removes this bot entry;
                        // the last remaining entry cannot be removed
                        // (greyed −, mirrors the presets guard).
                        val canRemoveBot = settings.entries.size > 1
                        Box(
                            modifier = Modifier.size(28.dp)
                                .background(
                                    if (canRemoveBot) KhpColors.Red else KhpColors.SurfaceHigh,
                                    CircleShape,
                                )
                                .clickable(enabled = canRemoveBot) {
                                    save(
                                        settings.copy(
                                            entries = settings.entries.filterIndexed { i, _ -> i != index },
                                        ),
                                    )
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("−", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    fun updateEntry(next: AutoBackupEntry) {
                        val updated = settings.entries.toMutableList()
                            .also { it[index] = next }
                        save(settings.copy(entries = updated))
                    }
                    OutlinedTextField(
                        value = entry.botToken,
                        onValueChange = { updateEntry(entry.copy(botToken = it)) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.auto_backup_bot_token)) },
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = entry.chatId,
                        onValueChange = { updateEntry(entry.copy(chatId = it)) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.auto_backup_chat_id)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                    )
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        save(settings.copy(entries = settings.entries + AutoBackupEntry()))
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.auto_backup_add_bot)) }
                Text(
                    text = stringResource(R.string.remove_bot_hint),
                    fontSize = 13.sp, color = KhpColors.OnSurfaceMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
                // v1.0.18 (item 3): the BACKUP password — locks the bot
                // tokens + chat IDs inside every backup file (per-server,
                // combined, and manual exports). Blank = no secrets in
                // the file. Restore asks for this password when it is
                // not stored (e.g. after reinstall); a forgotten
                // password only loses the tokens, never the keys.
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = settings.backupPassword,
                    onValueChange = { save(settings.copy(backupPassword = it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.backup_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                )
                Text(
                    text = stringResource(R.string.backup_password_hint),
                    fontSize = 13.sp, color = KhpColors.OnSurfaceMuted,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.about), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            // v1.0.12: the REAL installed version (BuildConfig) — the old
            // about_text carried a hardcoded "v1.0.7" and went stale.
            Text(
                stringResource(R.string.version_label, BuildConfig.VERSION_NAME),
                color = KhpColors.OnSurfaceMuted,
            )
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
                    // v1.0.14: same mapping as the About dialog's pill —
                    // [manualUpdateCheckAction] — so the two manual
                    // checks can never drift apart.
                    vm.checkForUpdate(manual = true) { result ->
                        checkingUpdate = false
                        when (val action = manualUpdateCheckAction(result)) {
                            is ManualUpdateAction.ShowUpdate -> onUpdateAvailable(action.release)
                            is ManualUpdateAction.ShowNoAsset -> onUpdateNoAsset(action.release)
                            is ManualUpdateAction.ShowToast -> Toast.makeText(
                                context,
                                context.getString(action.resId),
                                Toast.LENGTH_SHORT,
                            ).show()
                            ManualUpdateAction.Silent -> Unit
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

/**
 * v1.0.18 (item 2): phone-style backup time picker — big hour and
 * minute boxes (tap a box to edit it), AM/PM pills, any minute.
 * Replaces the v1.0.16 Material3 clock dial (hour only, minutes
 * fixed at :00). Sample: v1018-backup-time-picker-sample.png.
 * [onConfirm] gets 24-hour hour (0-23) + minute (0-59).
 */
@Composable
private fun BackupHourPickerDialog(
    currentHour: Int,
    currentMinute: Int = 0,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit,
    onClear: (() -> Unit)? = null,
) {
    val hour24 = currentHour.coerceIn(0, 23)
    val initialHour12 = (hour24 % 12).let { if (it == 0) 12 else it }
    val initialMinute = currentMinute.coerceIn(0, 59)
    var hourValue by remember { mutableStateOf(TextFieldValue(initialHour12.toString())) }
    var minuteValue by remember {
        mutableStateOf(TextFieldValue(String.format(Locale.US, "%02d", initialMinute)))
    }
    var isPm by remember { mutableStateOf(hour24 >= 12) }
    // Sample: the minute box is the highlighted (active) field.
    var editingMinute by remember { mutableStateOf(true) }
    val hourFocus = remember { FocusRequester() }
    val minuteFocus = remember { FocusRequester() }

    fun digitsOnly(value: TextFieldValue, maxLen: Int): TextFieldValue {
        val digits = value.text.filter { it.isDigit() }.take(maxLen)
        return value.copy(text = digits, selection = TextRange(digits.length))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_time), fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TimeNumberBox(
                        value = hourValue,
                        onValueChange = { hourValue = digitsOnly(it, 2) },
                        active = !editingMinute,
                        isMinuteBox = false,
                        onActiveChange = { editingMinute = it },
                        focusRequester = hourFocus,
                    )
                    Text(
                        ":",
                        fontSize = 44.sp, fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 4.dp),
                    )
                    TimeNumberBox(
                        value = minuteValue,
                        onValueChange = { minuteValue = digitsOnly(it, 2) },
                        active = editingMinute,
                        isMinuteBox = true,
                        onActiveChange = { editingMinute = it },
                        focusRequester = minuteFocus,
                    )
                }
                Spacer(Modifier.height(16.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AmPmPill(selected = !isPm, label = "AM", onClick = { isPm = false })
                    AmPmPill(selected = isPm, label = "PM", onClick = { isPm = true })
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    stringResource(R.string.backup_time_minutes_note),
                    fontSize = 13.sp, color = KhpColors.OnSurfaceMuted,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val h12 = hourValue.text.toIntOrNull()?.coerceIn(1, 12) ?: initialHour12
                    val m = minuteValue.text.toIntOrNull()?.coerceIn(0, 59) ?: initialMinute
                    val h24 = (h12 % 12) + if (isPm) 12 else 0
                    onConfirm(h24, m)
                },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (onClear != null) {
                    TextButton(onClick = onClear) { Text(stringResource(R.string.backup_time_not_set)) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

/** v1.0.18 (item 2): one big hour/minute box in the time picker. */
@Composable
private fun TimeNumberBox(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    active: Boolean,
    isMinuteBox: Boolean,
    onActiveChange: (Boolean) -> Unit,
    focusRequester: FocusRequester,
) {
    Box(
        modifier = Modifier
            .size(width = 104.dp, height = 88.dp)
            .background(
                if (active) Color(0xFF7C6FF0) else KhpColors.SurfaceHigh,
                RoundedCornerShape(16.dp),
            )
            .clickable {
                onActiveChange(isMinuteBox)
                focusRequester.requestFocus()
            },
        contentAlignment = Alignment.Center,
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .focusRequester(focusRequester)
                .onFocusChanged { if (it.isFocused) onActiveChange(isMinuteBox) },
            textStyle = TextStyle(
                fontSize = 48.sp, fontWeight = FontWeight.Bold,
                color = Color.White, textAlign = TextAlign.Center,
            ),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
        )
    }
}

/** v1.0.18 (item 2): one AM/PM pill in the time picker. */
@Composable
private fun AmPmPill(selected: Boolean, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(width = 84.dp, height = 44.dp)
            .background(
                if (selected) KhpColors.Lime else Color.Transparent,
                RoundedCornerShape(22.dp),
            )
            .then(
                if (!selected) Modifier.border(1.dp, KhpColors.OnSurfaceMuted, RoundedCornerShape(22.dp))
                else Modifier,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 20.sp, fontWeight = FontWeight.Bold,
            color = if (selected) Color.Black else KhpColors.OnSurfaceMuted,
        )
    }
}

/**
 * v1.0.18 (item 3): unlock a restored backup file's locked bot
 * entries. The keys and sales already restored — only the bot tokens
 * + chat IDs are locked. A wrong password shows the error and keeps
 * the dialog open; Cancel skips the tokens (they can be re-entered
 * in Settings any time).
 */
@Composable
private fun BackupPasswordDialog(
    onDismiss: () -> Unit,
    onUnlock: (String, (Boolean) -> Unit) -> Unit,
) {
    var password by remember { mutableStateOf("") }
    var wrong by remember { mutableStateOf(false) }
    var unlocking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.backup_password_title), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(R.string.backup_password_restore_hint),
                    fontSize = 14.sp, color = KhpColors.OnSurfaceMuted,
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; wrong = false },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.backup_password)) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                )
                if (wrong) {
                    Text(
                        stringResource(R.string.backup_password_wrong),
                        color = KhpColors.Red, fontSize = 14.sp,
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (password.isBlank() || unlocking) return@Button
                    unlocking = true
                    onUnlock(password) { ok ->
                        unlocking = false
                        if (!ok) wrong = true
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.backup_password_unlock), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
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

/** v1.0.15: Share a key straight to Telegram (or any app) — the
 *  tagged link through the Android share sheet, no manual
 *  copy-paste-app-switch. Same tagged link as Copy Key. */
private fun shareKeyLink(context: Context, row: KeyRow) {
    val link = SsLink.taggedShareUrl(row.shareUrl, row.displayName, row.expiresAtEpochMs)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, link)
    }
    context.startActivity(Intent.createChooser(intent, context.getString(R.string.share)))
}
