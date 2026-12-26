package io.github.h7night.screentime.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.draw.rotate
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
import io.github.h7night.screentime.data.webDavTarget
import io.github.h7night.screentime.data.ShizukuStatus
import io.github.h7night.screentime.ui.component.*
import io.github.h7night.screentime.ui.theme.SettingsDivider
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
@Serializable object BackupOptionsPage
@Serializable object Identity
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
        it.hasRoute<BackupOptionsPage>() || it.hasRoute<Identity>() ||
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
                    Heading(stringResource(R.string.overview))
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
                    if ((privilegeMode == "shizuku" && shizukuStatus != ShizukuStatus.ROOT) ||
                        (privilegeMode == "root" && rootGranted != true)) {
                        SettingsLink(stringResource(R.string.backup_title),
                            if (privilegeMode == "root") stringResource(if (rootGranted == null) R.string.root_pending else R.string.root_missing)
                            else stringResource(shizukuStatusText(shizukuStatus))) { nav.navigate(BackupOptionsPage) }
                    }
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
                    TextButton(onClick = { nav.navigate(Capture) }, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.collect_history))
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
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
                    item { Heading(stringResource(R.string.capture_records)) }
                    if (!loaded) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
                    else if (batches.isEmpty()) item { Caption(stringResource(R.string.no_batches)) }
                    items(batches, key = { it.id }) { batch -> BatchRow(batch, false, false) {} }
                }
            }
            composable<Configuration> {
                Page {
                    Heading(stringResource(R.string.settings))
                    SettingsGroups(vm, busy, webDav,
                        openBackup = { nav.navigate(BackupOptionsPage) },
                        openSync = { nav.navigate(SyncSettings) },
                        openDevice = { nav.navigate(Device) })
                }
            }
            composable<BackupOptionsPage> {
                Page {
                    DetailHeading(stringResource(R.string.backup_title)) { nav.popBackStack() }
                    BackupOptions(vm, busy)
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
                    val today = LocalDate.now()
                    SettingsSection(stringResource(R.string.date_range)) {
                        DateRow(stringResource(R.string.from_date), LocalDate.parse(start), null, today, !busy) {
                            start = it.toString()
                            if (start > end) end = start
                        }
                        SettingsDivider()
                        DateRow(stringResource(R.string.to_date), LocalDate.parse(end), LocalDate.parse(start), today, !busy) {
                            end = it.toString()
                        }
                    }
                    Button(onClick = { vm.capture(start, end) }, enabled = !busy,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) {
                        Text(stringResource(if (busy) R.string.collecting else R.string.collect_now))
                    }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            composable<Device> {
                var name by rememberSaveable(deviceName) { mutableStateOf(deviceName) }
                Page {
                    DetailHeading(stringResource(R.string.device_configuration)) { nav.popBackStack() }
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium)
                    Button(onClick = { vm.saveName(name) }, enabled = !busy && name.isNotBlank() && name != deviceName,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) {
                        Text(stringResource(R.string.save))
                    }
                    SettingsLink(stringResource(R.string.identity_title)) { nav.navigate(Identity) }
                }
            }
            composable<Identity> {
                Page {
                    DetailHeading(stringResource(R.string.identity_title)) { nav.popBackStack() }
                    SettingsSection(stringResource(R.string.device_id)) {
                        Text(vm.settings.id, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium)
                        SettingsDivider()
                        SettingsLink(stringResource(R.string.identity_export), enabled = !busy) {
                            identityExporter.launch("screentime-device.json")
                        }
                        SettingsDivider()
                        SettingsLink(stringResource(R.string.identity_import), enabled = !busy) { confirmIdentity = true }
                    }
                }
            }
        }
    }
    if (confirmIdentity) AlertDialog(onDismissRequest = { confirmIdentity = false }, title = { Text(stringResource(R.string.identity_confirm)) }, text = { Text(stringResource(R.string.identity_warning)) },
        confirmButton = { TextButton(onClick = { confirmIdentity = false; identityImporter.launch(arrayOf("application/json")) }) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = { confirmIdentity = false }) { Text(stringResource(R.string.cancel)) } })
}

internal fun shizukuStatusText(status: ShizukuStatus) = when (status) {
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
    val validUrl = remember(endpoint) { runCatching { webDavTarget(endpoint) }.isSuccess }
    val dirty = endpoint != webDav.endpoint || username != webDav.username || password != webDav.password || ca != null
    var validate by rememberSaveable { mutableStateOf(false) }
    val ready = validUrl && username.isNotBlank() && password.isNotEmpty()
    val field = Modifier.fillMaxWidth()
    val shape = MaterialTheme.shapes.medium
    OutlinedTextField(endpoint, { endpoint = it }, label = { Text(stringResource(R.string.webdav_url)) },
        modifier = field, shape = shape, singleLine = true, enabled = !busy, isError = validate && !validUrl)
    if (validate && !validUrl) Text(stringResource(R.string.url_error), color = MaterialTheme.colorScheme.error)
    OutlinedTextField(username, { username = it }, label = { Text(stringResource(R.string.webdav_user)) },
        modifier = field, shape = shape, singleLine = true, enabled = !busy, isError = validate && username.isBlank())
    OutlinedTextField(password, { password = it }, label = { Text(stringResource(R.string.webdav_password)) },
        modifier = field, shape = shape, singleLine = true, enabled = !busy, isError = validate && password.isEmpty(),
        visualTransformation = PasswordVisualTransformation())
    if (validate && (username.isBlank() || password.isEmpty())) {
        Text(stringResource(R.string.credentials_required), color = MaterialTheme.colorScheme.error)
    }
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerLowest) {
        SettingsLink(stringResource(R.string.ca_title), stringResource(
            if (ca != null || webDav.hasCa) R.string.ca_chosen else R.string.ca_optional), !busy) {
            picker.launch(arrayOf("*/*"))
        }
    }
    Button(onClick = {
        validate = true
        if (ready) vm.saveWebDav(endpoint, username, password, ca) { ca = null }
    }, enabled = !busy, modifier = field.heightIn(min = 48.dp), shape = shape) {
        Text(stringResource(R.string.webdav_save))
    }
    SettingsSection(stringResource(R.string.manual_sync)) {
        if (hasBatch) {
            TextButton(onClick = {
                validate = true
                if (ready) vm.uploadLatest(endpoint, username, password, ca) { ca = null }
            }, modifier = field.heightIn(min = 48.dp), enabled = !busy) {
                Text(stringResource(if (dirty) R.string.save_upload else R.string.upload_complete))
            }
        } else {
            Text(stringResource(R.string.webdav_no_batch), Modifier.padding(16.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        SettingsDivider()
        Column(Modifier.padding(16.dp)) {
            MetricRow(stringResource(R.string.sync_last), syncStatusText(webDav))
            if (webDav.lastResult == "error" && webDav.lastError.isNotEmpty()) {
                Text(webDav.lastError, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }
        }
    }
    if (busy) LinearProgressIndicator(field)
}

@Composable
private fun DateRow(title: String, date: LocalDate, earliest: LocalDate?, latest: LocalDate,
    enabled: Boolean, change: (LocalDate) -> Unit) {
    val context = LocalContext.current
    SettingsLink(title, date.toString(), enabled) {
        val dialog = android.app.DatePickerDialog(context,
            { _, year, month, day -> change(LocalDate.of(year, month + 1, day)) },
            date.year, date.monthValue - 1, date.dayOfMonth)
        val zone = ZoneId.systemDefault()
        earliest?.let { dialog.datePicker.minDate = it.atStartOfDay(zone).toInstant().toEpochMilli() }
        dialog.datePicker.maxDate = latest.atStartOfDay(zone).toInstant().toEpochMilli()
        dialog.show()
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
            if (!showExport) {
                val dot = when (batch.status) {
                    "complete" -> MaterialTheme.colorScheme.primary
                    "running" -> MaterialTheme.colorScheme.outline
                    else -> MaterialTheme.colorScheme.error
                }
                Box(Modifier.size(9.dp).background(dot, CircleShape))
            }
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
            Icon(painterResource(R.drawable.symbol_chevron_right), null, Modifier.size(18.dp).rotate(if (expanded) 90f else 0f))
        }
        if (expanded) {
            if (showExport) {
                val context = LocalContext.current
                val size by produceState<Long?>(null, batch.path, batch.status) {
                    value = withContext(Dispatchers.IO) {
                        File(batch.path).takeIf { it.isDirectory }?.walkTopDown()
                            ?.filter { it.isFile }?.sumOf { it.length() }
                    }
                }
                size?.let { MetricRow(stringResource(R.string.batch_size), android.text.format.Formatter.formatFileSize(context, it)) }
            } else {
                Caption(stringResource(R.string.archive_range, time(batch.startMs), time(batch.endMs - 1)))
            }
            Caption(batch.id)
            if (batch.error.isNotEmpty()) Text(batch.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
        }
        if (showExport && (batch.status == "complete" || batch.status == "incomplete")) {
            TextButton(onClick = onExport, enabled = enabled, modifier = Modifier.align(Alignment.End)) { Text(stringResource(R.string.export)) }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
@Composable private fun Heading(text: String) { Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(bottom = 4.dp)) }
@Composable internal fun Caption(text: String) { Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
@Composable private fun DetailHeading(title: String, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.symbol_arrow_back), stringResource(R.string.back))
        }
        Text(title, style = MaterialTheme.typography.titleLarge)
    }
}
@Composable private fun Page(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
}
