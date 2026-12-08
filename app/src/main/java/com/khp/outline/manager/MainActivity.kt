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
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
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
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.khp.outline.manager.data.KeyEntity
import com.khp.outline.manager.data.ServerEntity
import com.khp.outline.manager.domain.ExpiryInput
import com.khp.outline.manager.domain.KeyPreset
import com.khp.outline.manager.domain.UsageFormat
import com.khp.outline.manager.repository.KeyRow
import com.khp.outline.manager.ui.KhpColors
import com.khp.outline.manager.ui.KhpTheme
import com.khp.outline.manager.ui.QrCode
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // v1.0.3: dark / light mode, persisted in khp_prefs (default dark).
            var dark by remember { mutableStateOf(App.isDarkMode(application)) }
            KhpTheme(dark = dark) {
                AppNav(
                    vm = vm,
                    darkMode = dark,
                    onToggleDarkMode = {
                        dark = it
                        App.setDarkMode(application, it)
                    },
                )
            }
        }
    }
}

private sealed interface Dialog {
    data object None : Dialog
    data object AddServer : Dialog
    data object AddKey : Dialog
    data class EditKey(val row: KeyRow) : Dialog
    data class QrKey(val row: KeyRow) : Dialog
    data class DeleteKey(val row: KeyRow) : Dialog
    data object DeleteServer : Dialog
    data object ServerSettings : Dialog
    data object RenameServer : Dialog
    data object PresetEditor : Dialog
    data object About : Dialog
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
    var dialog by remember { mutableStateOf<Dialog>(Dialog.None) }
    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
    val closeDrawer: () -> Unit = { scope.launch { drawerState.close() } }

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

    // Shared key actions (used by the key list and the global search list).
    val onCopyKey: (KeyRow) -> Unit = { row ->
        copyText(context, row.shareUrl)
        Toast.makeText(context, context.getString(R.string.copied_link), Toast.LENGTH_SHORT).show()
    }
    val onShareKey: (KeyRow) -> Unit = { row -> shareText(context, row.shareUrl) }
    val onQrKey: (KeyRow) -> Unit = { row -> dialog = Dialog.QrKey(row) }
    val onEditKey: (KeyRow) -> Unit = { row -> dialog = Dialog.EditKey(row) }
    val onDeleteKey: (KeyRow) -> Unit = { row -> dialog = Dialog.DeleteKey(row) }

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
                onAbout = { closeDrawer(); dialog = Dialog.About },
            )
        },
    ) {
        when {
            showSettings -> SettingsScreen(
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
            )
            selectedServerId == null -> ServersScreen(
                vm = vm,
                onOpenDrawer = openDrawer,
                onOpenServer = { vm.selectServer(it) },
                onOpenSettings = { showSettings = true },
                onAddServer = { dialog = Dialog.AddServer },
                onCopyKey = onCopyKey,
                onShareKey = onShareKey,
                onQrKey = onQrKey,
                onEditKey = onEditKey,
                onDeleteKey = onDeleteKey,
            )
            else -> {
                val serverId = selectedServerId!!
                KeysScreen(
                    vm = vm,
                    serverId = serverId,
                    onOpenDrawer = openDrawer,
                    onAddKey = { dialog = Dialog.AddKey },
                    onDeleteServer = { dialog = Dialog.DeleteServer },
                    onServerSettings = { dialog = Dialog.ServerSettings },
                    onRenameServer = { dialog = Dialog.RenameServer },
                    onCopyKey = onCopyKey,
                    onShareKey = onShareKey,
                    onQrKey = onQrKey,
                    onEditKey = onEditKey,
                    onDeleteKey = onDeleteKey,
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
            onDismiss = { dialog = Dialog.None },
            onSave = { name, gb, expiresAt, priceKs, isCredit, markPaid ->
                vm.saveKeyEdit(d.row.serverId, d.row, name, gb, expiresAt, priceKs, isCredit, markPaid)
                dialog = Dialog.None
            },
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
        Dialog.PresetEditor -> PresetEditorDialog(
            vm = vm,
            onDismiss = { dialog = Dialog.None },
        )
        Dialog.About -> AboutDialog(onDismiss = { dialog = Dialog.None })
        Dialog.None -> Unit
    }
}

// ---------------------------------------------------------------- drawer ---

@Composable
private fun DrawerContent(
    servers: List<ServerEntity>,
    allKeys: List<KeyEntity>,
    selectedServerId: String?,
    onSelectServer: (String) -> Unit,
    onAddServer: () -> Unit,
    onAllServers: () -> Unit,
    onAbout: () -> Unit,
) {
    ModalDrawerSheet(drawerContainerColor = KhpColors.Background) {
        Text(
            text = stringResource(R.string.app_name),
            fontWeight = FontWeight.Bold,
            fontSize = 20.sp,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
        )
        LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
            items(servers, key = { it.id }) { server ->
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
                        .clickable { onSelectServer(server.id) }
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
    onShareKey: (KeyRow) -> Unit,
    onQrKey: (KeyRow) -> Unit,
    onEditKey: (KeyRow) -> Unit,
    onDeleteKey: (KeyRow) -> Unit,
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
                            KeyRowCard(
                                row = row,
                                highlighted = false,
                                showServer = true,
                                onClick = { onEditKey(row) },
                                onCopy = { onCopyKey(row) },
                                onShare = { onShareKey(row) },
                                onQr = { onQrKey(row) },
                                onEdit = { onEditKey(row) },
                                onDelete = { onDeleteKey(row) },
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
    onOpenDrawer: () -> Unit,
    onAddKey: () -> Unit,
    onDeleteServer: () -> Unit,
    onServerSettings: () -> Unit,
    onRenameServer: () -> Unit,
    onCopyKey: (KeyRow) -> Unit,
    onShareKey: (KeyRow) -> Unit,
    onQrKey: (KeyRow) -> Unit,
    onEditKey: (KeyRow) -> Unit,
    onDeleteKey: (KeyRow) -> Unit,
) {
    val servers by vm.servers.collectAsState()
    val server = servers.firstOrNull { it.id == serverId }
    val keys by vm.keysForSelected.collectAsState()
    val isRefreshing by vm.isRefreshing.collectAsState()
    val isCreating by vm.isCreatingKey.collectAsState()
    val lastCreated by vm.lastCreatedKeyId.collectAsState()
    val query by vm.searchQuery.collectAsState()
    val sortMode by vm.sortMode.collectAsState()
    val reachable by vm.serverReachable.collectAsState()
    var menuOpen by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()

    // After creating a key, scroll to it so the user sees it immediately.
    LaunchedEffect(lastCreated, keys) {
        val id = lastCreated ?: return@LaunchedEffect
        val idx = keys.indexOfFirst { it.keyId == id }
        if (idx >= 0) listState.animateScrollToItem(idx)
    }

    // Sales summary (v1.0.3): credit keys count only once paid.
    val paidKeys = keys.filter { it.isPaidSale }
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
                                    stringResource(R.string.keys_count, keys.size),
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
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(text = stringResource(R.string.sort), color = KhpColors.OnSurfaceMuted, fontSize = 14.sp)
                FilterChip(
                    selected = sortMode == SortMode.Newest,
                    onClick = { vm.setSort(SortMode.Newest) },
                    label = { Text(stringResource(R.string.sort_newest)) },
                )
                FilterChip(
                    selected = sortMode == SortMode.Traffic,
                    onClick = { vm.setSort(SortMode.Traffic) },
                    label = { Text(stringResource(R.string.sort_usage)) },
                )
                FilterChip(
                    selected = sortMode == SortMode.Name,
                    onClick = { vm.setSort(SortMode.Name) },
                    label = { Text(stringResource(R.string.sort_name)) },
                )
            }
            if (paidKeys.isNotEmpty() || pendingKeys.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = buildString {
                        if (paidKeys.isNotEmpty()) {
                            append(
                                stringResource(
                                    R.string.sales_summary,
                                    UsageFormat.formatKs(paidKeys.sumOf { it.priceKs ?: 0L }),
                                    paidKeys.size,
                                ),
                            )
                        }
                        if (pendingKeys.isNotEmpty()) {
                            if (isNotEmpty()) append("  •  ")
                            append(
                                stringResource(
                                    R.string.credit_pending,
                                    UsageFormat.formatKs(pendingKeys.sumOf { it.priceKs ?: 0L }),
                                    pendingKeys.size,
                                ),
                            )
                        }
                    },
                    color = KhpColors.OnSurfaceMuted,
                    fontSize = 13.sp,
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
                            onClick = { onEditKey(row) },
                            onCopy = { onCopyKey(row) },
                            onShare = { onShareKey(row) },
                            onQr = { onQrKey(row) },
                            onEdit = { onEditKey(row) },
                            onDelete = { onDeleteKey(row) },
                        )
                    }
                }
            }
        }
    }
}

/** KHP-style key card (v1.0.3): lime left bar, thin clean lines, inline
 *  action pills, long-press menu (Copy / Edit / Delete). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeyRowCard(
    row: KeyRow,
    highlighted: Boolean,
    showServer: Boolean = false,
    onClick: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onQr: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Card(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { menuOpen = true }),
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
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(4.dp).fillMaxHeight().background(KhpColors.Lime))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.displayName,
                        fontSize = 17.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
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
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = row.trafficBytes?.let { UsageFormat.formatBytes(it) }
                            ?: stringResource(R.string.unknown_usage),
                        color = KhpColors.OnSurfaceMuted, fontSize = 14.sp,
                    )
                }
                if (showServer) {
                    Spacer(Modifier.height(2.dp))
                    Text(text = row.serverName, color = KhpColors.OnSurfaceMuted, fontSize = 13.sp)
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
                Spacer(Modifier.height(4.dp))
                Text(
                    text = buildString {
                        if (row.dataLimitBytes != null) append(UsageFormat.formatBytes(row.dataLimitBytes!!))
                        else append(stringResource(R.string.no_gb_limit))
                        append(" • ")
                        if (row.expiresAtEpochMs != null) append(expiryLabel(row.expiresAtEpochMs!!))
                        else append(stringResource(R.string.no_expiry))
                        if (row.priceKs != null) {
                            append(" • ")
                            append(stringResource(R.string.price_ks, UsageFormat.formatKs(row.priceKs!!)))
                        }
                    },
                    color = if (row.isExpired) KhpColors.Red else KhpColors.OnSurfaceMuted,
                    fontSize = 13.sp,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActionPill(R.string.copy, onCopy)
                    ActionPill(R.string.share, onShare)
                    ActionPill(R.string.qr_code, onQr)
                    ActionPill(R.string.edit, onEdit)
                }
            }
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.copy)) },
                onClick = { menuOpen = false; onCopy() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.edit)) },
                onClick = { menuOpen = false; onEdit() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.delete), color = KhpColors.Red) },
                onClick = { menuOpen = false; onDelete() },
            )
        }
    }
}

@Composable
private fun ActionPill(labelRes: Int, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.height(32.dp),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
        border = androidx.compose.foundation.BorderStroke(1.dp, KhpColors.SurfaceHigh),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = KhpColors.OnBackground),
    ) {
        Text(stringResource(labelRes), fontSize = 13.sp)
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

/** v1.0.3 Add key: tap a preset to issue immediately; Custom section for
 *  custom GB / date / time / price; Credit toggle applies to either path. */
@Composable
private fun AddKeyDialog(vm: MainViewModel, onDismiss: () -> Unit, onEditPresets: () -> Unit) {
    val presets by vm.presets.collectAsState()
    var isCredit by remember { mutableStateOf(false) }
    var customGb by remember { mutableStateOf("") }
    var customDate by remember { mutableStateOf("") }
    var customTime by remember { mutableStateOf("23:59") }
    var customPrice by remember { mutableStateOf("") }
    var errorRes by remember { mutableStateOf<Int?>(null) }
    val timeOptions = listOf("00:00", "06:00", "12:00", "18:00", "23:59")

    fun createCustom() {
        val gb = customGb.trim().let { if (it.isEmpty()) null else it.toLongOrNull() }
        if (customGb.isNotBlank() && gb == null) { errorRes = R.string.invalid_gb; return }
        val dateMs = customDate.trim().let { if (it.isEmpty()) null else ExpiryInput.parseDateDdMmYyyy(it) }
        if (customDate.isNotBlank() && dateMs == null) { errorRes = R.string.invalid_date; return }
        val price = customPrice.trim().let { if (it.isEmpty()) null else it.toLongOrNull() }
        if (customPrice.isNotBlank() && price == null) { errorRes = R.string.invalid_price; return }
        val time = ExpiryInput.parseTimeHhMm(customTime) ?: (23 to 59)
        val expiresAt = dateMs?.let { ExpiryInput.combine(it, time.first, time.second) }
        vm.createKey(gb = gb, expiresAtEpochMs = expiresAt, isCredit = isCredit, priceKs = price)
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
                Text(stringResource(R.string.preset), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                presets.forEach { preset ->
                    PresetRow(preset = preset, onClick = { vm.createKeyWithPreset(preset, isCredit); onDismiss() })
                }
                TextButton(onClick = onEditPresets, contentPadding = PaddingValues(0.dp)) {
                    Text(stringResource(R.string.edit_presets), color = KhpColors.Lime)
                }
                Text(stringResource(R.string.custom), fontWeight = FontWeight.Bold, fontSize = 15.sp)
                OutlinedTextField(
                    value = customGb,
                    onValueChange = { customGb = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_gb)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = customDate,
                    onValueChange = { customDate = it; errorRes = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_expiry_date)) },
                    placeholder = { Text("dd/mm/yyyy") },
                    singleLine = true,
                )
                Text(stringResource(R.string.custom_expiry_time), fontSize = 14.sp, color = KhpColors.OnSurfaceMuted)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    timeOptions.forEach { t ->
                        OutlinedButton(
                            onClick = { customTime = t },
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp, if (customTime == t) KhpColors.Lime else KhpColors.SurfaceHigh,
                            ),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                            modifier = Modifier.height(32.dp),
                        ) {
                            Text(
                                t, fontSize = 13.sp,
                                color = if (customTime == t) KhpColors.Lime else KhpColors.OnBackground,
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = customPrice,
                    onValueChange = { customPrice = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_price)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isCredit, onCheckedChange = { isCredit = it })
                    Column {
                        Text(stringResource(R.string.credit), fontSize = 14.sp)
                        Text(stringResource(R.string.credit_hint), fontSize = 12.sp, color = KhpColors.OnSurfaceMuted)
                    }
                }
                if (errorRes != null) {
                    Text(stringResource(errorRes!!), color = KhpColors.Red, fontSize = 14.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { createCustom() },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.create_key), fontWeight = FontWeight.Bold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun PresetRow(preset: KeyPreset, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .border(
                androidx.compose.foundation.BorderStroke(1.dp, KhpColors.SurfaceHigh),
                RoundedCornerShape(8.dp),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "${preset.months}M • ${preset.gb} GB",
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = "${UsageFormat.formatKs(preset.priceKs)} Ks",
            color = KhpColors.Lime,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** v1.0.3 Edit key: one dialog for name, GB limit, expiry, price, credit
 *  and Mark-as-paid (replaces the three separate dialogs). */
@Composable
private fun EditKeyDialog(
    row: KeyRow,
    onDismiss: () -> Unit,
    onSave: (String, Long?, Long?, Long?, Boolean, Boolean) -> Unit,
) {
    var name by remember { mutableStateOf(row.name) }
    var gbText by remember { mutableStateOf(row.dataLimitBytes?.let { (it / 1_000_000_000L).toString() } ?: "") }
    var dateText by remember { mutableStateOf(row.expiresAtEpochMs?.let { ExpiryInput.formatDateDdMmYyyy(it) } ?: "") }
    var timeText by remember { mutableStateOf(row.expiresAtEpochMs?.let { ExpiryInput.formatTimeHhMm(it) } ?: "23:59") }
    var priceText by remember { mutableStateOf(row.priceKs?.toString() ?: "") }
    var isCredit by remember { mutableStateOf(row.isCredit) }
    var markPaid by remember { mutableStateOf(false) }
    var errorRes by remember { mutableStateOf<Int?>(null) }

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
                OutlinedTextField(
                    value = gbText,
                    onValueChange = { gbText = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_gb)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it; errorRes = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_expiry_date)) },
                    placeholder = { Text("dd/mm/yyyy") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = timeText,
                    onValueChange = { timeText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.custom_expiry_time)) },
                    placeholder = { Text("23:59") },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it.filter { c -> c.isDigit() } },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.key_price)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isCredit, onCheckedChange = { isCredit = it })
                    Column {
                        Text(stringResource(R.string.credit), fontSize = 14.sp)
                        Text(stringResource(R.string.credit_hint), fontSize = 12.sp, color = KhpColors.OnSurfaceMuted)
                    }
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
                    val dateMs = dateText.trim().let { if (it.isEmpty()) null else ExpiryInput.parseDateDdMmYyyy(it) }
                    if (dateText.isNotBlank() && dateMs == null) { errorRes = R.string.invalid_date; return@Button }
                    val price = priceText.trim().let { if (it.isEmpty()) null else it.toLongOrNull() }
                    if (priceText.isNotBlank() && price == null) { errorRes = R.string.invalid_price; return@Button }
                    val time = ExpiryInput.parseTimeHhMm(timeText) ?: (23 to 59)
                    val expiresAt = dateMs?.let { ExpiryInput.combine(it, time.first, time.second) }
                    onSave(name.trim(), gb, expiresAt, price, isCredit, markPaid)
                },
                colors = ButtonDefaults.buttonColors(containerColor = KhpColors.Lime, contentColor = Color.Black),
            ) { Text(stringResource(R.string.save), fontWeight = FontWeight.Bold) }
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

@Composable
private fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about), fontWeight = FontWeight.Bold) },
        text = { Text(stringResource(R.string.about_text), color = KhpColors.OnSurfaceMuted) },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.close)) }
        },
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
private fun SettingsScreen(
    onBack: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    darkMode: Boolean,
    onToggleDarkMode: (Boolean) -> Unit,
    presets: List<KeyPreset>,
    onEditPresets: () -> Unit,
) {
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
