package io.github.h7night.screentime.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.SavedStateHandle
import io.github.h7night.screentime.R
import io.github.h7night.screentime.data.*
import rikka.shizuku.Shizuku
import io.github.h7night.screentime.worker.CaptureWorker
import io.github.h7night.screentime.worker.WebDavSyncWorker
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.LocalDate
import java.time.ZoneId
import java.io.File

data class WebDavUiState(
    val endpoint: String = "",
    val username: String = "",
    val password: String = "",
    val hasCa: Boolean = false,
    val scheduled: Boolean = false,
    val intervalMinutes: Int = 30,
    val lastSyncMs: Long = 0,
    val lastResult: String = "",
    val lastError: String = "",
    val configured: Boolean = false,
)

class AppViewModel(application: Application, private val state: SavedStateHandle) : AndroidViewModel(application) {
    val collector = Collector(application)
    val settings = collector.settings
    val batches = collector.dao.observe().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val loaded = MutableStateFlow(false)
    val busy = MutableStateFlow(false)
    val rootGranted = MutableStateFlow<Boolean?>(null)
    val privilegeMode = MutableStateFlow(settings.privilegeMode)
    val shizukuStatus = MutableStateFlow(ShizukuAccess.status())
    private val binderReceived = Shizuku.OnBinderReceivedListener { refreshShizuku() }
    private val binderDead = Shizuku.OnBinderDeadListener { refreshShizuku() }
    private val permissionResult = Shizuku.OnRequestPermissionResultListener { code, _ ->
        if (code == ShizukuAccess.PERMISSION_REQUEST) refreshShizuku()
    }
    val archiveBytes = MutableStateFlow<Long?>(null)
    val latestEvents = MutableStateFlow<Int?>(null)
    val deviceName = MutableStateFlow(settings.name)
    val autoCapture = MutableStateFlow(settings.automatic)
    val captureInterval = MutableStateFlow(settings.captureIntervalMinutes)
    val webDavSettings = WebDavSettings(application)
    val webDav = MutableStateFlow(readWebDav())
    private val messages = Channel<String>(Channel.BUFFERED)
    val feedback = messages.receiveAsFlow()
    private val operations = Mutex()
    var pendingExport: String?
        get() = state["pending_export"]
        set(value) { state["pending_export"] = value }
    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceived)
        Shizuku.addBinderDeadListener(binderDead)
        Shizuku.addRequestPermissionResultListener(permissionResult)
        action {
            collector.recover()
            CaptureWorker.schedule(application, settings.automatic, settings.captureIntervalMinutes)
            WebDavSyncWorker.schedule(application, webDavSettings.scheduled, webDavSettings.intervalMinutes)
            loaded.value = true
        }
        viewModelScope.launch {
            collector.dao.observe().collectLatest { list ->
                try {
                    withContext(Dispatchers.IO) {
                        archiveBytes.value = getApplication<Application>().filesDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
                        val latest = list.firstOrNull { it.status == "complete" }
                        latestEvents.value = latest?.let { File(it.path, "usage-events.jsonl").takeIf(File::isFile)?.useLines { lines -> lines.count() } }
                    }
                } catch (e: CancellationException) { throw e }
                catch (e: Exception) {
                    archiveBytes.value = null
                    latestEvents.value = null
                    messages.send(getApplication<Application>().getString(R.string.error_generic, e.message ?: e.javaClass.simpleName))
                }
            }
        }
    }
    private fun text(id: Int) = getApplication<Application>().getString(id)
    private fun action(block: suspend () -> Unit) {
        viewModelScope.launch {
            operations.withLock {
                busy.value = true
                try { block() } catch (e: CancellationException) { throw e }
                catch (e: Exception) { messages.send(getApplication<Application>().getString(R.string.error_generic, e.message ?: e.javaClass.simpleName)) }
                finally { busy.value = false; loaded.value = true }
            }
        }
    }
    fun root() = action {
        val granted = collector.requestRoot()
        rootGranted.value = granted
        messages.send(text(if (granted) R.string.root_ok else R.string.root_denied))
    }
    fun refreshShizuku() { shizukuStatus.value = ShizukuAccess.status() }
    fun shizuku() = action {
        refreshShizuku()
        when (shizukuStatus.value) {
            ShizukuStatus.UNAUTHORIZED -> Shizuku.requestPermission(ShizukuAccess.PERMISSION_REQUEST)
            ShizukuStatus.DENIED -> messages.send(text(R.string.shizuku_denied_help))
            ShizukuStatus.UNAVAILABLE -> messages.send(text(R.string.shizuku_unavailable_help))
            else -> messages.send(text(R.string.shizuku_ready))
        }
    }
    fun privilege(value: String) = action {
        withContext(Dispatchers.IO) { settings.privilegeMode = value }
        privilegeMode.value = value
        refreshShizuku()
    }
    override fun onCleared() {
        Shizuku.removeBinderReceivedListener(binderReceived)
        Shizuku.removeBinderDeadListener(binderDead)
        Shizuku.removeRequestPermissionResultListener(permissionResult)
        super.onCleared()
    }
    fun capture(start: String, end: String) = action {
        if (!collector.hasUsageAccess()) { messages.send(text(R.string.error_usage)); return@action }
        val range = try {
            val zone = ZoneId.systemDefault()
            val from = LocalDate.parse(start)
            val through = LocalDate.parse(end)
            require(!through.isAfter(LocalDate.now(zone)) && !from.isAfter(through))
            CaptureRange(from.atStartOfDay(zone).toInstant().toEpochMilli(), minOf(System.currentTimeMillis(), through.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()))
        } catch (_: Exception) { messages.send(text(R.string.error_range)); return@action }
        val result = collector.capture(range)
        val status = when(result.status) { "complete" -> R.string.complete; "incomplete" -> R.string.incomplete; else -> R.string.failed }
        val backupIncomplete = result.status == "complete" && withContext(Dispatchers.IO) {
            org.json.JSONObject(File(result.path, "manifest.json").readText()).optString("enhanced_backup_status") == "incomplete"
        }
        messages.send(if (backupIncomplete) text(R.string.capture_backup_warning) else getApplication<Application>().getString(R.string.capture_result, text(status)))
    }
    fun saveWebDav(endpoint: String, username: String, password: String, ca: Uri?, onSaved: () -> Unit) = action {
        persistWebDav(endpoint, username, password, ca)
        onSaved()
        messages.send(text(R.string.webdav_saved))
    }

    fun uploadLatest(endpoint: String, username: String, password: String, ca: Uri?, onSaved: () -> Unit) = action {
        persistWebDav(endpoint, username, password, ca)
        onSaved()
        when (val outcome = syncLatestBatch(collector, webDavSettings)) {
            WebDavSyncOutcome.Archived -> messages.send(text(R.string.webdav_uploaded))
            WebDavSyncOutcome.NoBatch -> messages.send(text(R.string.webdav_no_batch))
            WebDavSyncOutcome.Unreachable -> messages.send(text(R.string.webdav_unreachable))
            is WebDavSyncOutcome.Failed -> error(outcome.message)
        }
        webDav.value = readWebDav()
    }

    fun setScheduled(enabled: Boolean) = action {
        if (enabled && !webDavSettings.configured()) {
            messages.send(text(R.string.webdav_need_config))
            return@action
        }
        withContext(Dispatchers.IO) { webDavSettings.scheduled = enabled }
        WebDavSyncWorker.schedule(getApplication(), enabled, webDavSettings.intervalMinutes)
        webDav.value = readWebDav()
    }

    fun setInterval(minutes: Int) = action {
        withContext(Dispatchers.IO) { webDavSettings.intervalMinutes = minutes }
        if (webDavSettings.scheduled) WebDavSyncWorker.schedule(getApplication(), true, webDavSettings.intervalMinutes)
        webDav.value = readWebDav()
    }

    fun refreshWebDav() { webDav.value = readWebDav() }

    private suspend fun persistWebDav(endpoint: String, username: String, password: String, ca: Uri?) {
        val clean = try { webDavBase(endpoint) } catch (_: IllegalArgumentException) { error(text(R.string.webdav_invalid)) }
        require(username.isNotBlank() && password.isNotEmpty()) { text(R.string.webdav_invalid) }
        withContext(Dispatchers.IO) {
            webDavSettings.endpoint = clean
            webDavSettings.username = username
            webDavSettings.password = password
            if (ca != null) {
                val stream = requireNotNull(getApplication<Application>().contentResolver.openInputStream(ca)) {
                    text(R.string.webdav_ca_unreadable)
                }
                webDavSettings.saveCa(stream)
            }
        }
        webDav.value = readWebDav()
        if (webDavSettings.scheduled) WebDavSyncWorker.schedule(getApplication(), true, webDavSettings.intervalMinutes)
    }

    private fun readWebDav() = WebDavUiState(
        endpoint = webDavSettings.endpoint,
        username = webDavSettings.username,
        password = webDavSettings.password,
        hasCa = webDavSettings.hasCa,
        scheduled = webDavSettings.scheduled,
        intervalMinutes = webDavSettings.intervalMinutes,
        lastSyncMs = webDavSettings.lastSyncMs,
        lastResult = webDavSettings.lastResult,
        lastError = webDavSettings.lastError,
        configured = webDavSettings.configured(),
    )

    fun export(uri: Uri, id: String?) = action {
        withContext(Dispatchers.IO) {
            val resolver = getApplication<Application>().contentResolver
            try { requireNotNull(resolver.openOutputStream(uri, "wt")).use { collector.export(requireNotNull(id) { "Export selection was lost; select the batch again" }, it) } }
            catch (e: Exception) { runCatching { android.provider.DocumentsContract.deleteDocument(resolver, uri) }; throw e }
        }
        messages.send(text(R.string.export_done))
    }
    fun saveName(value: String) = action { withContext(Dispatchers.IO) { settings.name = value }; deviceName.value = settings.name; messages.send(text(R.string.saved)) }
    fun automatic(value: Boolean) = action {
        withContext(Dispatchers.IO) { settings.automatic = value; CaptureWorker.schedule(getApplication(), value, settings.captureIntervalMinutes) }
        autoCapture.value = value
    }
    fun setCaptureInterval(minutes: Int) = action {
        withContext(Dispatchers.IO) {
            settings.captureIntervalMinutes = minutes
            if (settings.automatic) CaptureWorker.schedule(getApplication(), true, settings.captureIntervalMinutes)
        }
        captureInterval.value = settings.captureIntervalMinutes
    }
    fun exportIdentity(uri: Uri) = action {
        withContext(Dispatchers.IO) {
            requireNotNull(getApplication<Application>().contentResolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(settings.exportIdentity()) }
        }
        messages.send(text(R.string.export_done))
    }
    fun importIdentity(uri: Uri) = action {
        val json = withContext(Dispatchers.IO) {
            requireNotNull(getApplication<Application>().contentResolver.openInputStream(uri)).bufferedReader().use {
                val chars = CharArray(4097)
                var total = 0
                while (total < chars.size) {
                    val n = it.read(chars, total, chars.size - total)
                    if (n < 0) break
                    total += n
                }
                require(total in 1..4096)
                String(chars, 0, total)
            }
        }
        collector.restoreIdentity(json)
        deviceName.value = settings.name
        messages.send(text(R.string.saved))
    }
}
