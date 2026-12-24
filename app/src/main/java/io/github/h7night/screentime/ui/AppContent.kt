package io.github.h7night.screentime.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudSync
import androidx.compose.material.icons.outlined.Devices
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.*
import io.github.h7night.screentime.R
import io.github.h7night.screentime.data.Batch
import io.github.h7night.screentime.data.IntervalChoices
import io.github.h7night.screentime.data.ShizukuStatus
import io.github.h7night.screentime.ui.component.*
import io.github.h7night.screentime.ui.theme.AppearanceSettings
import io.github.h7night.screentime.ui.theme.SettingsLink
import io.github.h7night.screentime.ui.theme.SettingsSection
import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.serialization.Serializable

@Serializable object Overview
@Serializable object Capture
@Serializable object Batches
@Serializable object Device
@Serializable object SyncSettings
@Serializable object Configuration
@Serializable object Logs
private enum class Tab(val title: Int, val route: Any, val icon: Int) {
    Home(R.string.overview, Overview, R.drawable.symbol_home),
    Data(R.string.data, Batches, R.drawable.symbol_database),
    History(R.string.records, Logs, R.drawable.symbol_history),
    Settings(R.string.settings, Configuration, R.drawable.symbol_settings),
}

@Composable fun AppContent(vm: AppViewModel = viewModel()) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val context = LocalContext.current
    val batches by vm.batches.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val rootGranted by vm.rootGranted.collectAsStateWithLifecycle()
    val privilegeMode by vm.privilegeMode.collectAsStateWithLifecycle()
    val shizukuStatus by vm.shizukuStatus.collectAsStateWithLifecycle()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { vm.refreshShizuku(); vm.refreshWebDav() }
    val archiveBytes by vm.archiveBytes.collectAsStateWithLifecycle()
    val eventCount by vm.latestEvents.collectAsStateWithLifecycle()
    val deviceName by vm.deviceName.collectAsStateWithLifecycle()
    val automatic by vm.autoCapture.collectAsStateWithLifecycle()
    val captureInterval by vm.captureInterval.collectAsStateWithLifecycle()
    val webDav by vm.webDav.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.feedback.collect { snackbar.showSnackbar(it) } }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val id = vm.pendingExport; vm.pendingExport = null
        if (uri != null) vm.export(uri, id)
    }
    val identityExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { if (it != null) vm.exportIdentity(it) }
    val identityImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) vm.importIdentity(it) }
    var confirmIdentity by rememberSaveable { mutableStateOf(false) }
    val detail = entry?.destination?.let {
        it.hasRoute<Capture>() || it.hasRoute<Device>() || it.hasRoute<SyncSettings>()
    } == true
    val exportBatch: (Batch) -> Unit = { vm.pendingExport = it.id; exporter.launch("screentime-${it.id}.zip") }
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, bottomBar = {
        if (!detail) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Tab.entries.forEach { tab ->
                    val selected = when(tab) {
                        Tab.Home -> entry?.destination?.hasRoute<Overview>() == true
                        Tab.Data -> entry?.destination?.hasRoute<Batches>() == true
                        Tab.History -> entry?.destination?.hasRoute<Logs>() == true
                        Tab.Settings -> entry?.destination?.hasRoute<Configuration>() == true
                    }
                    NavigationBarItem(selected = selected, onClick = {
                        nav.navigate(tab.route) { popUpTo(nav.graph.startDestinationId) { saveState = true }; launchSingleTop = true; restoreState = true }
                    }, icon = { Icon(painterResource(tab.icon), contentDescription = null, modifier = Modifier.size(24.dp)) }, label = { Text(stringResource(tab.title), style = MaterialTheme.typography.labelMedium) },
                        alwaysShowLabel = true,
                        colors = NavigationBarItemDefaults.colors(
                            indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ))
                }
            }
        }
    }) { padding ->
        NavHost(nav, startDestination = Overview, modifier = Modifier.padding(padding).consumeWindowInsets(padding)) {
            composable<Overview> {
                Page {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Heading(stringResource(R.string.overview))
                        IconButton(onClick = { nav.navigate(Configuration) }) {
                            Icon(painterResource(R.drawable.symbol_settings), stringResource(R.string.settings))
                        }
                    }
                    Caption(deviceName)
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(stringResource(R.string.latest_events), style = MaterialTheme.typography.titleMedium)
                            Text(
                                eventCount?.let { NumberFormat.getIntegerInstance().format(it) }
                                    ?: stringResource(R.string.no_value),
                                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                            )
                            Caption(
                                batches.firstOrNull { it.status == "complete" }?.let { time(it.createdMs) }
                                    ?: stringResource(if (loaded) R.string.awaiting_capture else R.string.loading_archives),
                            )
                        }
                    }
                    if (privilegeMode == "none") {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { StatusIcon(positive = true); Caption(stringResource(R.string.standard_capture)) }
                    } else TextButton(onClick = if (privilegeMode == "shizuku") vm::shizuku else vm::root, enabled = !busy, contentPadding = PaddingValues(0.dp)) {
                        val granted = if (privilegeMode == "shizuku") shizukuStatus in setOf(ShizukuStatus.ROOT, ShizukuStatus.SHELL) else rootGranted == true
                        StatusIcon(positive = granted); Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (privilegeMode == "shizuku") shizukuStatusText(shizukuStatus) else when(rootGranted) { true -> R.string.root_ok; false -> R.string.root_retry; null -> R.string.root_unknown }))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { StatusIcon(positive = webDav.configured); Caption(stringResource(if (webDav.configured) R.string.nas_configured else R.string.nas_unconfigured)) }
                    Spacer(Modifier.height(4.dp))
                    if (!vm.collector.hasUsageAccess()) {
                        TextButton(onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) {
                            Text(stringResource(R.string.usage_access))
                        }
                    }
                    Button(
                        onClick = {
                            val today = LocalDate.now().toString()
                            vm.capture(today, today)
                        },
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = MaterialTheme.shapes.medium,
                    ) { Text(stringResource(if (busy) R.string.collecting else R.string.collect_now)) }
                    ActionButton(stringResource(R.string.collect_history), { nav.navigate(Capture) }, !busy)
                    TextButton(onClick = { nav.navigate(Batches) }, enabled = !busy) {
                        Text(stringResource(R.string.export_history))
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    HorizontalDivider(Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Caption(stringResource(R.string.local_only_note))
                }
            }
            composable<Batches> {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Heading(stringResource(R.string.data)) }
                    item {
                        Panel {
                            MetricRow(stringResource(R.string.batches), if (loaded) batches.size.toString() else stringResource(R.string.no_value))
                            MetricRow(stringResource(R.string.complete_batches), if (loaded) batches.count { it.status == "complete" }.toString() else stringResource(R.string.no_value))
                            MetricRow(
                                stringResource(R.string.archive_storage),
                                archiveBytes?.let { android.text.format.Formatter.formatShortFileSize(context, it) }
                                    ?: stringResource(R.string.no_value),
                            )
                        }
                    }
                    item { ActionButton(stringResource(R.string.collect_history), { nav.navigate(Capture) }, !busy) }
                    if (!loaded) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    else if (batches.isEmpty()) item { Caption(stringResource(R.string.no_batches)) }
                    val zone = ZoneId.systemDefault()
                    batches.groupBy { Instant.ofEpochMilli(it.createdMs).atZone(zone).toLocalDate() }.forEach { (day, archives) ->
                        item(key = day.toString()) {
                            Text(day.format(DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.LONG)), style = MaterialTheme.typography.titleMedium)
                        }
                        items(archives, key = { it.id }) { batch -> BatchRow(batch, true, !busy) { exportBatch(batch) } }
                    }
                }
            }
            composable<Logs> {
                LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item { Heading(stringResource(R.string.capture_records)); Caption(stringResource(R.string.no_sync_note)) }
                    if (!loaded) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    else if (batches.isEmpty()) item { Caption(stringResource(R.string.no_batches)) }
                    items(batches, key = { it.id }) { batch -> BatchRow(batch, false, false) {} }
                }
            }
            composable<Configuration> {
                Page {
                    Heading(stringResource(R.string.settings))
                    SettingsSection(stringResource(R.string.appearance_section)) { AppearanceSettings() }
                    SettingsSection(stringResource(R.string.device_configuration)) {
                        SettingsLink(stringResource(R.string.name), deviceName, Icons.Outlined.Devices) {
                            nav.navigate(Device)
                        }
                    }
                    SettingsSection(stringResource(R.string.privilege_mode)) {
                        SettingsPanelContent {
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                FilterChip(selected = privilegeMode == "none", onClick = { vm.privilege("none") }, label = { Text(stringResource(R.string.backup_disabled)) }, enabled = !busy)
                                FilterChip(selected = privilegeMode == "root", onClick = { vm.privilege("root") }, label = { Text("Root") }, enabled = !busy)
                                FilterChip(selected = privilegeMode == "shizuku", onClick = { vm.privilege("shizuku") }, label = { Text("Shizuku") }, enabled = !busy)
                            }
                            Caption(stringResource(R.string.enhanced_backup_help))
                            if (privilegeMode == "shizuku") {
                                Caption(stringResource(shizukuStatusText(shizukuStatus)))
                                Caption(stringResource(R.string.shizuku_help))
                                ActionButton(stringResource(R.string.shizuku_authorize), vm::shizuku, !busy)
                            }
                        }
                    }
                    SettingsSection(stringResource(R.string.settings_sync_group)) {
                        SettingsLink(
                            stringResource(R.string.webdav),
                            stringResource(if (webDav.configured) R.string.nas_configured else R.string.nas_unconfigured),
                            Icons.Outlined.CloudSync,
                        ) { nav.navigate(SyncSettings) }
                    }
                    SettingsSection(stringResource(R.string.automation)) {
                        SettingsPanelContent {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(stringResource(R.string.background), style = MaterialTheme.typography.bodyLarge)
                                Switch(checked = automatic, onCheckedChange = vm::automatic, enabled = !busy)
                            }
                            Caption(stringResource(R.string.background_help))
                            Caption(stringResource(R.string.capture_interval))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IntervalChoices.forEach { minutes ->
                                    FilterChip(selected = captureInterval == minutes, onClick = { vm.setCaptureInterval(minutes) },
                                        enabled = !busy && automatic,
                                        label = { Text(stringResource(R.string.sync_interval_minutes, minutes)) })
                                }
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(stringResource(R.string.auto_sync), style = MaterialTheme.typography.bodyLarge)
                                    Caption(stringResource(R.string.sync_help))
                                }
                                Switch(checked = webDav.scheduled, onCheckedChange = vm::setScheduled, enabled = !busy)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                IntervalChoices.forEach { minutes ->
                                    FilterChip(selected = webDav.intervalMinutes == minutes, onClick = { vm.setInterval(minutes) },
                                        enabled = !busy && webDav.scheduled,
                                        label = { Text(stringResource(R.string.sync_interval_minutes, minutes)) })
                                }
                            }
                            MetricRow(stringResource(R.string.sync_last), syncStatusText(webDav))
                            if (webDav.lastResult == "error" && webDav.lastError.isNotEmpty()) {
                                Text(webDav.lastError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
            composable<SyncSettings> {
                Page {
                    DetailHeading(stringResource(R.string.webdav)) { nav.popBackStack() }
                    WebDavPanel(vm, webDav, busy, batches.any { it.status == "complete" })
                }
            }
            composable<Capture> {
                var start by rememberSaveable { mutableStateOf(LocalDate.now().minusDays(1).toString()) }
                var end by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
                Page {
                    DetailHeading(stringResource(R.string.capture)) { nav.popBackStack() }
                    Caption(stringResource(R.string.range_help))
                    OutlinedTextField(start, { start = it }, label = { Text(stringResource(R.string.start_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium)
                    OutlinedTextField(end, { end = it }, label = { Text(stringResource(R.string.end_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium)
                    ActionButton(stringResource(if (busy) R.string.collecting else R.string.collect_now), { vm.capture(start, end) }, !busy)
                    ActionButton(stringResource(R.string.view_archives), { nav.popBackStack() }, !busy)
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            composable<Device> {
                var name by rememberSaveable(deviceName) { mutableStateOf(deviceName) }
                Page {
                    DetailHeading(stringResource(R.string.device_configuration)) { nav.popBackStack() }
                    Panel {
                        Caption(stringResource(R.string.device_id)); Text(vm.settings.id, style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium)
                        ActionButton(stringResource(R.string.save), { vm.saveName(name) }, !busy && name.isNotBlank())
                    }
                    ActionButton(stringResource(R.string.identity_export), { identityExporter.launch("screentime-device.json") }, !busy)
                    TextButton(onClick = { confirmIdentity = true }, enabled = !busy) { Text(stringResource(R.string.identity_import)) }
                }
            }
        }
    }
    if (confirmIdentity) AlertDialog(onDismissRequest = { confirmIdentity = false }, title = { Text(stringResource(R.string.identity_confirm)) }, text = { Text(stringResource(R.string.identity_warning)) },
        confirmButton = { TextButton(onClick = { confirmIdentity = false; identityImporter.launch(arrayOf("application/json")) }) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = { confirmIdentity = false }) { Text(stringResource(R.string.cancel)) } })
}

private fun shizukuStatusText(status: ShizukuStatus) = when (status) {
    ShizukuStatus.UNAVAILABLE -> R.string.shizuku_unavailable
    ShizukuStatus.UNAUTHORIZED -> R.string.shizuku_unauthorized
    ShizukuStatus.DENIED -> R.string.shizuku_denied
    ShizukuStatus.ROOT -> R.string.shizuku_root
    ShizukuStatus.SHELL -> R.string.shizuku_shell
}
private fun time(value: Long) = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(value))
@Composable
private fun syncStatusText(webDav: WebDavUiState): String {
    val status = stringResource(when (webDav.lastResult) {
        "" -> R.string.sync_never
        "ok" -> R.string.sync_ok
        "unreachable" -> R.string.sync_unreachable
        "no_batch" -> R.string.sync_no_batch
        else -> R.string.sync_failed
    })
    return if (webDav.lastSyncMs == 0L) status else "${time(webDav.lastSyncMs)} · $status"
}

@Composable
private fun WebDavPanel(vm: AppViewModel, webDav: WebDavUiState, busy: Boolean, hasBatch: Boolean) {
    var endpoint by rememberSaveable(webDav.endpoint) { mutableStateOf(webDav.endpoint) }
    var username by rememberSaveable(webDav.username) { mutableStateOf(webDav.username) }
    var password by remember(webDav.password) { mutableStateOf(webDav.password) }
    var ca by remember { mutableStateOf<android.net.Uri?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) ca = uri
    }
    val ready = endpoint.isNotBlank() && username.isNotBlank() && password.isNotEmpty()
    Panel {
        Caption(stringResource(R.string.webdav_help))
        OutlinedTextField(endpoint, { endpoint = it }, label = { Text(stringResource(R.string.webdav_url)) },
            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy)
        OutlinedTextField(username, { username = it }, label = { Text(stringResource(R.string.webdav_user)) },
            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy)
        OutlinedTextField(password, { password = it }, label = { Text(stringResource(R.string.webdav_password)) },
            modifier = Modifier.fillMaxWidth(), singleLine = true, enabled = !busy,
            visualTransformation = PasswordVisualTransformation())
        ActionButton(stringResource(if (ca != null || webDav.hasCa) R.string.webdav_ca_selected else R.string.webdav_pick_ca),
            { picker.launch(arrayOf("*/*")) }, !busy)
        ActionButton(stringResource(R.string.webdav_save), { vm.saveWebDav(endpoint, username, password, ca) }, !busy && ready)
        ActionButton(stringResource(R.string.webdav_upload_latest),
            { vm.uploadLatest(endpoint, username, password, ca) },
            !busy && hasBatch && ready)
    }
}

@Composable
private fun BatchRow(batch: Batch, showExport: Boolean, enabled: Boolean, onExport: () -> Unit) {
    var expanded by rememberSaveable(batch.id) { mutableStateOf(false) }
    val status = when(batch.status) {
        "complete" -> R.string.complete
        "incomplete" -> R.string.incomplete
        "running" -> R.string.running
        else -> R.string.failed
    }
    val expansion = stringResource(if (expanded) R.string.details_expanded else R.string.details_collapsed)
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth().semantics { stateDescription = expansion }
                .clickable(role = Role.Button) { expanded = !expanded }
                .heightIn(min = 48.dp).padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (showExport) stringResource(R.string.archive_range, time(batch.startMs), time(batch.endMs - 1))
                    else time(batch.createdMs),
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                )
                Text(
                    stringResource(status),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (batch.status == "complete" || batch.status == "running") MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.error,
                )
                if (batch.status == "complete" && batch.error.isNotEmpty()) {
                    Caption(stringResource(R.string.backup_warning))
                }
            }
            Icon(painterResource(R.drawable.symbol_chevron_right), null, Modifier.size(18.dp))
        }
        if (expanded) {
            Caption(batch.id)
            if (batch.error.isNotEmpty()) Text(batch.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (showExport && (batch.status == "complete" || batch.status == "incomplete")) {
            TextButton(onClick = onExport, enabled = enabled) { Text(stringResource(R.string.export)) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
@Composable private fun Heading(text: String) { Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp)) }
@Composable private fun Caption(text: String) { Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
@Composable private fun DetailHeading(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.symbol_arrow_back), stringResource(R.string.back))
        }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}
@Composable private fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}

@Composable
private fun SettingsPanelContent(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
}
