package com.khp.outline.manager

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.domain.UsageFormat
import com.khp.outline.manager.repository.KeyRow
import com.khp.outline.manager.ui.KhpColors
import com.khp.outline.manager.ui.KhpTheme
import com.khp.outline.manager.ui.QrCode
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            KhpTheme {
                AppNav(vm)
            }
        }
    }
}

private sealed interface Dialog {
    data object None : Dialog
    data object AddServer : Dialog
    data class RenameKey(val row: KeyRow) : Dialog
    data class LimitKey(val row: KeyRow) : Dialog
    data class ExpiryKey(val row: KeyRow) : Dialog
    data class QrKey(val row: KeyRow) : Dialog
    data class DeleteKey(val row: KeyRow) : Dialog
    data object DeleteServer : Dialog
    data object ServerSettings : Dialog
    data object RenameServer : Dialog
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppNav(vm: MainViewModel) {
    val context = LocalContext.current
    val selectedServerId by vm.selectedServerId.collectAsState()
    var showSettings by remember { mutableStateOf(false) }
    var dialog by remember { mutableStateOf<Dialog>(Dialog.None) }
    var sheetRow by remember { mutableStateOf<KeyRow?>(null) }

    // Toasts from the ViewModel (already-resolved string resource ids).
    LaunchedEffect(Unit) {
        vm.toast.collect { msg ->
            val text = if (msg.args.isEmpty()) context.getString(msg.resId)
            else context.getString(msg.resId, *msg.args.toTypedArray())
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri -> if (uri != null) vm.exportBackup(uri) }
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) vm.importBackup(uri) }

    when {
        showSettings -> SettingsScreen(
            onBack = { showSettings = false },
            onExport = {
                val name = "khp-outline-backup-" +
                    SimpleDateFormat("yyyyMMdd", Locale.US).format(Date()) + ".json"
                exportLauncher.launch(name)
            },
            onImport = { importLauncher.launch(arrayOf("application/json")) },
        )
        selectedServerId == null -> ServersScreen(
            vm = vm,
            onOpenServer = { vm.selectServer(it) },
            onOpenSettings = { showSettings = true },
            onAddServer = { dialog = Dialog.AddServer },
            onOpenKey = { row -> sheetRow = row },
        )
        else -> {
            val serverId = selectedServerId!!
            KeysScreen(
                vm = vm,
                serverId = serverId,
                onBack = { vm.selectServer(null) },
                onOpenKey = { row -> sheetRow = row },
                onDeleteServer = { dialog = Dialog.DeleteServer },
                onServerSettings = { dialog = Dialog.ServerSettings },
                onRenameServer = { dialog = Dialog.RenameServer },
            )
        }
    }

    // ---- dialogs ----
    when (val d = dialog) {
        Dialog.AddServer -> AddServerDialog(
            vm = vm,
            onDismiss = { dialog = Dialog.None },
        )
        is Dialog.RenameKey -> RenameKeyDialog(
            row = d.row,
            onDismiss = { dialog = Dialog.None },
            onSave = { name -> vm.renameKey(d.row.serverId, d.row.keyId, name); dialog = Dialog.None },
        )
        is Dialog.LimitKey -> LimitDialog(
            row = d.row,
            onDismiss = { dialog = Dialog.None },
            onSave = { gb -> vm.setDataLimit(d.row.serverId, d.row.keyId, gb); dialog = Dialog.None },
        )
        is Dialog.ExpiryKey -> ExpiryDialog(
            row = d.row,
            onDismiss = { dialog = Dialog.None },
            onSave = { at -> vm.setExpiry(d.row.serverId, d.row.keyId, at); dialog = Dialog.None },
        )
        is Dialog.QrKey -> QrDialog(row = d.row, onDismiss = { dialog = Dialog.None })
        is Dialog.DeleteKey -> ConfirmDialog(
            titleRes = R.string.delete_key,
            bodyRes = R.string.delete_key_confirm,
            confirmRes = R.string.delete,
            onDismiss = { dialog = Dialog.None },
            onConfirm = { vm.deleteKey(d.row.serverId, d.row.keyId); dialog = Dialog.None },
        )
        Dialog.DeleteServer -> {
            val serverId = selectedServerId
            ConfirmDialog(
                titleRes = R.string.delete_server,
                bodyRes = R.string.delete_server_confirm,
                confirmRes = R.string.delete,
                onDismiss = { dialog = Dialog.None },
                onConfirm = {
                    if (serverId != null) vm.deleteServer(serverId)
                    dialog = Dialog.None
                },
            )
        }
        Dialog.ServerSettings -> {
            val serverId = selectedServerId
            if (serverId != null) ServerSettingsDialog(
                vm = vm,
                serverId = serverId,
                onDismiss = { dialog = Dialog.None },
            ) else dialog = Dialog.None
        }
        Dialog.RenameServer -> {
            val serverId = selectedServerId
            if (serverId != null) RenameServerDialog(
                vm = vm,
                serverId = serverId,
                onDismiss = { dialog = Dialog.None },
            ) else dialog = Dialog.None
        }
        Dialog.None -> Unit
    }

    // ---- key bottom sheet ----
    val row = sheetRow
    if (row != null) {
        ModalBottomSheet(onDismissRequest = { sheetRow = null }) {
            KeySheet(
                row = row,
                onCopy = {
                    copyText(context, row.shareUrl)
                    Toast.makeText(context, context.getString(R.string.copied_link), Toast.LENGTH_SHORT).show()
                    sheetRow = null
                },
                onShare = { shareText(context, row.shareUrl); sheetRow = null },
                onQr = { sheetRow = null; dialog = Dialog.QrKey(row) },
                onRename = { sheetRow = null; dialog = Dialog.RenameKey(row) },
                onLimit = { sheetRow = null; dialog = Dialog.LimitKey(row) },
                onExpiry = { sheetRow = null; dialog = Dialog.ExpiryKey(row) },
                onDelete = { sheetRow = null; dialog = Dialog.DeleteKey(row) },
            )
        }
    }
}

// ---------------------------------------------------------------- servers ---

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ServersScreen(
    vm: MainViewModel,
    onOpenServer: (String) -> Unit,
    onOpenSettings: () -> Unit,
    onAddServer: () -> Unit,
    onOpenKey: (KeyRow) -> Unit,
) {
    val servers by vm.servers.collectAsState()
    val allKeys by vm.allKeys.collectAsState()
    val isRefreshing by vm.isRefreshing.collectAsState()
    val query by vm.searchQuery.collectAsState()
    var searchResults by remember { mutableStateOf<List<KeyRow>>(emptyList()) }

    LaunchedEffect(query) {
        searchResults = if (query.isBlank()) emptyList() else vm.searchAll(query)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold) },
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
            OutlinedTextField(
                value = query,
                onValueChange = { vm.setSearch(it) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) IconButton(onClick = { vm.setSearch("") }) {
                        Icon(Icons.Filled.Close, contentDescription = null)
                    }
                },
                singleLine = true,
            )
            Spacer(Modifier.height(12.dp))
            if (query.isNotBlank()) {
                if (searchResults.isEmpty()) {
                    EmptyState(R.string.no_keys_match, null)
                } else {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(searchResults, key = { it.serverId + "/" + it.keyId }) { row ->
                            KeyRowCard(row = row, highlighted = false, onClick = { onOpenKey(row) })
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
                text = stringResource(R.string.keys_count, keyCount) + "  •  " + UsageFormat.formatBytes(totalTraffic),
                color = KhpColors.OnSurfaceMuted,
            )
            if (!server.shareDomain.isNullOrBlank()) {
                Text(text = server.shareDomain!!, color = KhpColors.Lime, fontSize = 13.sp)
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
    onBack: () -> Unit,
    onOpenKey: (KeyRow) -> Unit,
    onDeleteServer: () -> Unit,
    onServerSettings: () -> Unit,
    onRenameServer: () -> Unit,
) {
    val servers by vm.servers.collectAsState()
    val server = servers.firstOrNull { it.id == serverId }
    val keys by vm.keysForSelected.collectAsState()
    val isRefreshing by vm.isRefreshing.collectAsState()
    val isCreating by vm.isCreatingKey.collectAsState()
    val lastCreated by vm.lastCreatedKeyId.collectAsState()
    val query by vm.searchQuery.collectAsState()
    val sortMode by vm.sortMode.collectAsState()
    var searchOpen by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // After creating a key, scroll to it so the user sees it immediately.
    LaunchedEffect(lastCreated, keys) {
        val id = lastCreated ?: return@LaunchedEffect
        val idx = keys.indexOfFirst { it.keyId == id }
        if (idx >= 0) listState.animateScrollToItem(idx)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = server?.displayName?.ifBlank { server?.serverName } ?: "",
                        fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.ArrowBack, contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = KhpColors.Background),
                actions = {
                    IconButton(onClick = { searchOpen = !searchOpen; if (searchOpen) vm.setSearch("") }) {
                        Icon(Icons.Filled.Search, contentDescription = stringResource(R.string.search_label))
                    }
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
                        DropdownMenuItem(
                            text = { Text((if (sortMode == SortMode.Traffic) "✓ " else "") + stringResource(R.string.sort_usage)) },
                            onClick = { menuOpen = false; vm.setSort(SortMode.Traffic) },
                        )
                        DropdownMenuItem(
                            text = { Text((if (sortMode == SortMode.Name) "✓ " else "") + stringResource(R.string.sort_name)) },
                            onClick = { menuOpen = false; vm.setSort(SortMode.Name) },
                        )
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
                onClick = { vm.createKey() },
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
            if (searchOpen) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = query,
                    onValueChange = { vm.setSearch(it) },
                    modifier = Modifier.fillMaxWidth(),
                    placeholder = { Text(stringResource(R.string.search_hint)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { vm.setSearch("") }) {
                            Icon(Icons.Filled.Close, contentDescription = null)
                        }
                    },
                    singleLine = true,
                )
                Spacer(Modifier.height(8.dp))
            }
            if (keys.isEmpty()) {
                EmptyState(
                    if (query.isNotBlank()) R.string.no_keys_match else R.string.no_keys,
                    if (query.isNotBlank()) null else R.string.no_keys_hint,
                )
            } else {
                LazyColumn(state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(keys, key = { it.serverId + "/" + it.keyId }) { row ->
                        KeyRowCard(row = row, highlighted = row.keyId == lastCreated, onClick = { onOpenKey(row) })
                    }
                }
            }
        }
    }
}

@Composable
private fun KeyRowCard(row: KeyRow, highlighted: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(
            containerColor = if (highlighted) Color(0xFF2E3B12) else KhpColors.Surface,
        ),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = row.displayName,
                    fontSize = 17.sp, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = row.trafficBytes?.let { UsageFormat.formatBytes(it) }
                        ?: stringResource(R.string.unknown_usage),
                    color = KhpColors.OnSurfaceMuted, fontSize = 14.sp,
                )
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
                Spacer(Modifier.height(4.dp))
                Text(
                    text = stringResource(
                        R.string.used_of_limit,
                        UsageFormat.formatBytes(used),
                        UsageFormat.formatBytes(limit),
                    ),
                    color = KhpColors.OnSurfaceMuted, fontSize = 13.sp,
                )
            }
            row.expiresAtEpochMs?.let { at ->
                Spacer(Modifier.height(4.dp))
                Text(text = expiryLabel(at), color = expiryColor(at), fontSize = 13.sp)
            }
            if (row.serverName.isNotBlank() && row.displayName != row.serverName) {
                // shown on the global-search list so the server is visible
            }
        }
    }
}

@Composable
private fun expiryLabel(expiresAt: Long): String {
    val now = System.currentTimeMillis()
    val fmt = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
    return when {
        expiresAt < now -> stringResource(R.string.expired)
        expiresAt - now < 7L * 24 * 60 * 60 * 1000 -> {
            val days = ((expiresAt - now) / (24 * 60 * 60 * 1000)).toInt() + 1
            stringResource(R.string.expires_in_days, days)
        }
        else -> stringResource(R.string.expires_on, fmt.format(Date(expiresAt)))
    }
}

@Composable
private fun expiryColor(expiresAt: Long): Color {
    val now = System.currentTimeMillis()
    return when {
        expiresAt < now -> KhpColors.Red
        expiresAt - now < 7L * 24 * 60 * 60 * 1000 -> KhpColors.Amber
        else -> KhpColors.OnSurfaceMuted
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

// ------------------------------------------------------------- key sheet ----

@Composable
private fun KeySheet(
    row: KeyRow,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onQr: () -> Unit,
    onRename: () -> Unit,
    onLimit: () -> Unit,
    onExpiry: () -> Unit,
    onDelete: () -> Unit,
) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 32.dp)) {
        Text(text = row.displayName, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        Text(
            text = row.trafficBytes?.let { UsageFormat.formatBytes(it) + " " + stringResource(R.string.used) }
                ?: stringResource(R.string.unknown_usage),
            color = KhpColors.OnSurfaceMuted,
        )
        Spacer(Modifier.height(16.dp))
        SheetAction(R.string.copy, Icons.Filled.ContentCopy, onCopy)
        SheetAction(R.string.share, Icons.Filled.Share, onShare)
        SheetAction(R.string.qr_code, Icons.Filled.QrCode, onQr)
        SheetAction(R.string.rename, Icons.Filled.Edit, onRename)
        SheetAction(R.string.set_gb_limit, Icons.Filled.Edit, onLimit)
        SheetAction(R.string.set_expiry, Icons.Filled.Edit, onExpiry)
        SheetAction(R.string.delete, Icons.Filled.Delete, onDelete, danger = true)
    }
}

@Composable
private fun SheetAction(labelRes: Int, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit, danger: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (danger) KhpColors.Red else KhpColors.Lime)
        Spacer(Modifier.width(16.dp))
        Text(
            text = stringResource(labelRes),
            fontSize = 16.sp,
            color = if (danger) KhpColors.Red else KhpColors.OnBackground,
        )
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

@Composable
private fun RenameKeyDialog(row: KeyRow, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember { mutableStateOf(row.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename_key), fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.key_name)) },
                singleLine = true,
            )
        },
        confirmButton = {
            Button(
                onClick = { if (name.isNotBlank()) onSave(name.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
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
private fun LimitDialog(row: KeyRow, onDismiss: () -> Unit, onSave: (Long?) -> Unit) {
    val currentGb = row.dataLimitBytes?.let { it / 1_000_000_000L }?.toString() ?: ""
    var custom by remember { mutableStateOf(currentGb) }
    val presets = listOf(50L, 100L, 200L, 400L, 1000L, 1500L)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_gb_limit), fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    presets.chunked(3).forEach { chunk ->
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            chunk.forEach { gb ->
                                OutlinedButton(onClick = { onSave(gb) }) { Text("$gb GB") }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = custom, onValueChange = { custom = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_gb)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(custom.toLongOrNull()) },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            Row {
                if (row.dataLimitBytes != null) {
                    TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.remove_limit), color = KhpColors.Red) }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExpiryDialog(row: KeyRow, onDismiss: () -> Unit, onSave: (Long?) -> Unit) {
    var showPicker by remember { mutableStateOf(false) }
    val fmt = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
    fun monthsFromNow(months: Int): Long {
        val cal = Calendar.getInstance()
        cal.add(Calendar.MONTH, months)
        return cal.timeInMillis
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.set_expiry), fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onSave(monthsFromNow(1)) }) { Text("+1 mo") }
                    OutlinedButton(onClick = { onSave(monthsFromNow(2)) }) { Text("+2 mo") }
                    OutlinedButton(onClick = { onSave(monthsFromNow(3)) }) { Text("+3 mo") }
                }
                OutlinedButton(onClick = { showPicker = true }) {
                    Text(row.expiresAtEpochMs?.let { fmt.format(Date(it)) } ?: stringResource(R.string.no_expiry))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
        dismissButton = {
            if (row.expiresAtEpochMs != null) {
                TextButton(onClick = { onSave(null) }) { Text(stringResource(R.string.remove_expiry), color = KhpColors.Red) }
            }
        },
    )
    if (showPicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = row.expiresAtEpochMs ?: System.currentTimeMillis(),
        )
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onSave(it) }
                    showPicker = false
                }) { Text(stringResource(R.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text(stringResource(R.string.cancel)) }
            },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun QrDialog(row: KeyRow, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val bitmap = remember(row.shareUrl) { QrCode.encode(row.shareUrl) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(row.displayName, fontWeight = FontWeight.Bold) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                if (bitmap != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.qr_code),
                        modifier = Modifier.size(280.dp).background(Color.White),
                    )
                } else {
                    Text(stringResource(R.string.error_generic), color = KhpColors.Red)
                }
                Spacer(Modifier.height(8.dp))
                Text(row.shareUrl, color = KhpColors.OnSurfaceMuted, fontSize = 12.sp)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (bitmap != null) shareQrImage(context, bitmap, row.displayName)
                    onDismiss()
                },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.share), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) } },
    )
}

@Composable
private fun ConfirmDialog(titleRes: Int, bodyRes: Int, confirmRes: Int, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(titleRes), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(bodyRes)) },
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
private fun SettingsScreen(onBack: () -> Unit, onExport: () -> Unit, onImport: () -> Unit) {
    val context = LocalContext.current
    var lang by remember {
        val prefs = context.getSharedPreferences("khp_prefs", Context.MODE_PRIVATE)
        mutableStateOf(prefs.getString("language", "") ?: "")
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
        Column(modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
            Text(stringResource(R.string.backup_title), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(stringResource(R.string.backup_warning), color = KhpColors.Amber, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = onExport,
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.backup_export), fontWeight = FontWeight.Bold) }
            OutlinedButton(onClick = onImport) { Text(stringResource(R.string.backup_import)) }
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.about), fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(stringResource(R.string.about_text), color = KhpColors.OnSurfaceMuted)
        }
    }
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

private fun shareText(context: Context, text: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(intent, null))
}

private fun shareQrImage(context: Context, bitmap: Bitmap, name: String) {
    try {
        val dir = File(context.cacheDir, "qr").apply { mkdirs() }
        val file = File(dir, "khp-key-qr.png")
        FileOutputStream(file).use { out -> bitmap.compress(Bitmap.CompressFormat.PNG, 100, out) }
        val uri: Uri = FileProvider.getUriForFile(context, "com.khp.outline.manager.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, name)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, null))
    } catch (e: Exception) {
        Toast.makeText(context, context.getString(R.string.error_generic), Toast.LENGTH_SHORT).show()
    }
}
