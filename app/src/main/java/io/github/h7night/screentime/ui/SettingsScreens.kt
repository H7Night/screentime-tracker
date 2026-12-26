package io.github.h7night.screentime.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.h7night.screentime.R
import io.github.h7night.screentime.data.IntervalChoices
import io.github.h7night.screentime.data.ShizukuStatus
import io.github.h7night.screentime.ui.theme.*

@Composable
internal fun SettingsGroups(vm: AppViewModel, busy: Boolean, webDav: WebDavUiState,
    openBackup: () -> Unit, openSync: () -> Unit, openDevice: () -> Unit) {
    val automatic by vm.autoCapture.collectAsStateWithLifecycle()
    val captureMinutes by vm.captureInterval.collectAsStateWithLifecycle()
    val device by vm.deviceName.collectAsStateWithLifecycle()
    val mode by vm.privilegeMode.collectAsStateWithLifecycle()
    val status by vm.shizukuStatus.collectAsStateWithLifecycle()
    val root by vm.rootGranted.collectAsStateWithLifecycle()
    SettingsSection(stringResource(R.string.capture)) {
        SettingsSwitch(stringResource(R.string.background), automatic, !busy, vm::automatic)
        if (automatic) {
            SettingsDivider()
            IntervalRow(stringResource(R.string.capture_interval), captureMinutes, !busy, vm::setCaptureInterval)
        }
        SettingsDivider()
        val summary = if (mode == "shizuku" && status == ShizukuStatus.ROOT) {
            stringResource(R.string.shizuku_ready_short)
        } else backupStatus(mode, status, root)
        SettingsLink(stringResource(R.string.backup_title), summary, onClick = openBackup)
    }
    SettingsSection(stringResource(R.string.settings_sync_group)) {
        val connection = when {
            !webDav.configured -> R.string.not_set
            webDav.lastResult in setOf("error", "unreachable") -> R.string.last_sync_failed
            else -> R.string.configured
        }
        SettingsLink(stringResource(R.string.webdav), stringResource(connection), onClick = openSync)
        SettingsDivider()
        SettingsSwitch(stringResource(R.string.auto_sync), webDav.scheduled, !busy) {
            if (it && !webDav.configured) openSync() else vm.setScheduled(it)
        }
        if (webDav.scheduled) {
            SettingsDivider()
            IntervalRow(stringResource(R.string.sync_interval), webDav.intervalMinutes, !busy, vm::setInterval)
        }
    }
    SettingsSection(stringResource(R.string.general)) {
        SettingsLink(stringResource(R.string.device), device, onClick = openDevice)
        SettingsDivider()
        AppearanceSettings()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IntervalRow(title: String, value: Int, enabled: Boolean, change: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingsLink(title, stringResource(R.string.sync_interval_minutes, value), enabled) { open = true }
    if (open) ModalBottomSheet(onDismissRequest = { open = false }) {
        Text(title, Modifier.padding(horizontal = 16.dp), style = MaterialTheme.typography.titleLarge)
        Column(Modifier.selectableGroup().padding(vertical = 12.dp)) {
            IntervalChoices.forEach { minutes ->
                ChoiceRow(stringResource(R.string.sync_interval_minutes, minutes), value == minutes, enabled) {
                    open = false
                    if (minutes != value) change(minutes)
                }
            }
        }
    }
}

@Composable
private fun ChoiceRow(title: String, selected: Boolean, enabled: Boolean, select: () -> Unit) {
    Row(Modifier.fillMaxWidth().selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = select)
        .heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        RadioButton(selected, onClick = null, enabled = enabled)
    }
}

@Composable
private fun backupStatus(mode: String, status: ShizukuStatus, root: Boolean?) = when (mode) {
    "shizuku" -> stringResource(shizukuStatusText(status))
    "root" -> stringResource(when (root) {
        true -> R.string.root_ok
        false -> R.string.root_missing
        null -> R.string.root_pending
    })
    else -> stringResource(R.string.backup_disabled)
}

@Composable
internal fun BackupOptions(vm: AppViewModel, busy: Boolean) {
    val mode by vm.privilegeMode.collectAsStateWithLifecycle()
    val status by vm.shizukuStatus.collectAsStateWithLifecycle()
    val root by vm.rootGranted.collectAsStateWithLifecycle()
    var help by rememberSaveable { mutableStateOf(false) }
    SettingsSection(stringResource(R.string.backup_method)) {
        Column(Modifier.selectableGroup()) {
            listOf("none" to stringResource(R.string.backup_disabled), "root" to "Root", "shizuku" to "Shizuku")
                .forEachIndexed { index, (key, label) ->
                    if (index > 0) SettingsDivider()
                    ChoiceRow(label, mode == key, !busy) { if (mode != key) vm.privilege(key) }
                }
        }
    }
    if (mode != "none") {
        val granted = if (mode == "root") root == true else status == ShizukuStatus.ROOT || status == ShizukuStatus.SHELL
        val check = if (mode == "root") vm::root else vm::shizuku
        SettingsSection(stringResource(R.string.access_status)) {
            Text(backupStatus(mode, status, root), Modifier.padding(16.dp))
            if (mode == "shizuku" && status == ShizukuStatus.SHELL) {
                Text(stringResource(R.string.adb_partial), Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            }
            if (granted) {
                SettingsDivider()
                TextButton(onClick = check, enabled = !busy, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.recheck))
                }
            }
        }
        if (!granted) Button(onClick = check, enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) {
            Text(stringResource(if (mode == "root") R.string.request_root else R.string.shizuku_authorize))
        }
    }
    TextButton(onClick = { help = !help }) {
        Text(stringResource(if (help) R.string.hide_help else R.string.backup_help_title))
    }
    if (help) {
        Caption(stringResource(R.string.enhanced_backup_help))
        Caption(stringResource(R.string.shizuku_help))
    }
}
