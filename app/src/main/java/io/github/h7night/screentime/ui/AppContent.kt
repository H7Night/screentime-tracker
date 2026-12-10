package io.github.h7night.screentime.ui

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.*
import io.github.h7night.screentime.R
import io.github.h7night.screentime.ui.component.Panel
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Serializable object Overview
@Serializable object Capture
@Serializable object Batches
@Serializable object Device
@Serializable object Configuration

private enum class Tab(val title: Int, val route: Any) {
    Home(R.string.overview, Overview), Collect(R.string.capture, Capture), History(R.string.batches, Batches), Profile(R.string.device, Device)
}

@Composable fun AppContent(vm: AppViewModel = viewModel()) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val context = LocalContext.current
    val batches by vm.batches.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val loaded by vm.loaded.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(vm) { vm.feedback.collect { snackbar.showSnackbar(it) } }
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        val id = vm.pendingExport
        vm.pendingExport = null
        if (uri != null) vm.export(uri, id)
    }
    val identityExporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { if (it != null) vm.exportIdentity(it) }
    val identityImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { if (it != null) vm.importIdentity(it) }
    var confirmIdentity by rememberSaveable { mutableStateOf(false) }
    val isSettings = entry?.destination?.hasRoute<Configuration>() == true
    Scaffold(snackbarHost = { SnackbarHost(snackbar) }, bottomBar = {
        if (!isSettings) NavigationBar(Modifier.fillMaxWidth().border(1.dp, MaterialTheme.colorScheme.outlineVariant), containerColor = MaterialTheme.colorScheme.surface) {
            Tab.entries.forEach { tab ->
                val selected = when(tab) {
                    Tab.Home -> entry?.destination?.hasRoute<Overview>() == true
                    Tab.Collect -> entry?.destination?.hasRoute<Capture>() == true
                    Tab.History -> entry?.destination?.hasRoute<Batches>() == true
                    Tab.Profile -> entry?.destination?.hasRoute<Device>() == true
                }
                NavigationBarItem(selected = selected, onClick = {
                    nav.navigate(tab.route) { popUpTo(nav.graph.startDestinationId) { saveState = true }; launchSingleTop = true; restoreState = true }
                }, icon = { Text(stringResource(tab.title).take(1), style = MaterialTheme.typography.labelLarge, modifier = Modifier.size(18.dp)) },
                    label = { Text(stringResource(tab.title), style = MaterialTheme.typography.labelSmall) }, alwaysShowLabel = true,
                    colors = NavigationBarItemDefaults.colors(indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), selectedIconColor = MaterialTheme.colorScheme.primary, selectedTextColor = MaterialTheme.colorScheme.primary))
            }
        }
    }) { padding ->
        NavHost(nav, startDestination = Overview, modifier = Modifier.padding(padding)) {
            composable<Overview> {
                Page(R.string.overview) {
                    Text(stringResource(R.string.collector_title), style = MaterialTheme.typography.headlineLarge)
                    Text(stringResource(R.string.collector_subtitle), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Panel {
                        Text(stringResource(R.string.local_mode), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.local_help), style = MaterialTheme.typography.bodyMedium)
                        if (loaded) Text(stringResource(R.string.batch_count, batches.size), color = MaterialTheme.colorScheme.primary)
                    }
                    OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }) { Text(stringResource(R.string.usage_access)) }
                    Button(onClick = vm::root, enabled = !busy) { Text(stringResource(R.string.request_root)) }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            composable<Capture> {
                var start by rememberSaveable { mutableStateOf(LocalDate.now().minusDays(1).toString()) }
                var end by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
                Page(R.string.capture) {
                    Text(stringResource(R.string.range_help), style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(start, { start = it }, label = { Text(stringResource(R.string.start_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(end, { end = it }, label = { Text(stringResource(R.string.end_date)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Button(onClick = { vm.capture(start, end) }, enabled = !busy) { Text(stringResource(if (busy) R.string.collecting else R.string.collect_now)) }
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                }
            }
            composable<Batches> {
                LazyColumn(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    item { Text(stringResource(R.string.batches), style = MaterialTheme.typography.headlineSmall) }
                    if (!loaded) item { CircularProgressIndicator() }
                    else if (batches.isEmpty()) item { Text(stringResource(R.string.no_batches)) }
                    items(batches, key = { it.id }) { batch ->
                        Panel {
                            val status = when(batch.status) { "complete" -> R.string.complete; "incomplete" -> R.string.incomplete; "running" -> R.string.running; else -> R.string.failed }
                            Text(stringResource(status), color = if (batch.status == "complete") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
                            Text(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(batch.createdMs)))
                            Text(batch.id, style = MaterialTheme.typography.bodySmall)
                            if (batch.error.isNotEmpty()) Text(batch.error, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                            if (batch.status == "complete" || batch.status == "incomplete") OutlinedButton(onClick = {
                                vm.pendingExport = batch.id; exporter.launch("screentime-${batch.id}.zip")
                            }, enabled = !busy) { Text(stringResource(R.string.export)) }
                        }
                    }
                }
            }
            composable<Device> {
                var name by rememberSaveable { mutableStateOf(vm.settings.name) }
                Page(R.string.device) {
                    Panel {
                        Text(stringResource(R.string.device_id), style = MaterialTheme.typography.titleLarge)
                        Text(vm.settings.id, style = MaterialTheme.typography.bodySmall)
                        OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Button(onClick = { vm.saveName(name) }, enabled = !busy && name.isNotBlank()) { Text(stringResource(R.string.save)) }
                    }
                    OutlinedButton(onClick = { nav.navigate(Configuration) }) { Text(stringResource(R.string.settings)) }
                    OutlinedButton(onClick = { identityExporter.launch("screentime-device.json") }, enabled = !busy) { Text(stringResource(R.string.identity_export)) }
                    TextButton(onClick = { confirmIdentity = true }, enabled = !busy) { Text(stringResource(R.string.identity_import)) }
                }
            }
            composable<Configuration> {
                var automatic by remember { mutableStateOf(vm.settings.automatic) }
                Page(R.string.settings) {
                    TextButton(onClick = { nav.popBackStack() }) { Text(stringResource(R.string.back)) }
                    Panel {
                        Text(stringResource(R.string.background), style = MaterialTheme.typography.titleLarge)
                        Switch(checked = automatic, onCheckedChange = { automatic = it; vm.automatic(it) }, enabled = !busy)
                        Text(stringResource(R.string.background_help), style = MaterialTheme.typography.bodyMedium)
                    }
                    Panel {
                        Text(stringResource(R.string.webdav), style = MaterialTheme.typography.titleLarge)
                        Text(stringResource(R.string.webdav_help), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
    if (confirmIdentity) AlertDialog(onDismissRequest = { confirmIdentity = false },
        title = { Text(stringResource(R.string.identity_confirm)) }, text = { Text(stringResource(R.string.identity_warning)) },
        confirmButton = { TextButton(onClick = { confirmIdentity = false; identityImporter.launch(arrayOf("application/json")) }) { Text(stringResource(R.string.confirm)) } },
        dismissButton = { TextButton(onClick = { confirmIdentity = false }) { Text(stringResource(R.string.cancel)) } })
}

@Composable private fun Page(title: Int, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.headlineSmall)
        content()
    }
}
