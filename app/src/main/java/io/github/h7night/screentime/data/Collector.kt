package io.github.h7night.screentime.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.StatFs
import io.github.h7night.screentime.R
import com.topjohnwu.superuser.Shell
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.OutputStream
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class Collector(private val context: Context) {
    val settings = DeviceSettings(context)
    val dao = CaptureDatabase.get(context).batches()
    private val root = context.filesDir.resolve("raw/android")

    fun hasUsageAccess(): Boolean {
        val ops = context.getSystemService(AppOpsManager::class.java)
        @Suppress("DEPRECATION")
        return ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName) == AppOpsManager.MODE_ALLOWED
    }

    suspend fun requestRoot(): Boolean = withContext(Dispatchers.IO) {
        lock.withLock {
            Shell.getCachedShell()?.takeIf { !it.isRoot }?.close()
            Shell.getShell().isRoot
        }
    }

    suspend fun capture(range: CaptureRange, automatic: Boolean = false): Batch = withContext(Dispatchers.IO) {
        lock.withLock {
            require(range.endMs <= System.currentTimeMillis() + 1000) { "Future capture range" }
            val id = UUID.randomUUID().toString()
            val started = System.currentTimeMillis()
            val deviceId = settings.id
            val privilegeMode = settings.privilegeMode
            val day = Instant.ofEpochMilli(started).atZone(ZoneId.of("UTC")).toLocalDate()
            val destination = root.resolve("$deviceId/$day/$id")
            val temp = context.filesDir.resolve("pending/$id").apply { mkdirs() }
            var batch = Batch(id, started, range.startMs, range.endMs, "running", temp.path)
            dao.save(batch)
            try {
                check(StatFs(context.filesDir.path).availableBytes >= 64L * 1024 * 1024) { context.getString(R.string.error_space) }
                val errors = JSONObject()
                val packages = linkedSetOf<String>()
                suspend fun source(name: String, action: suspend (File) -> Unit) {
                    try { action(temp.resolve(name)) } catch (e: Exception) {
                        errors.put(name, e.message ?: e.javaClass.simpleName)
                        // Keep any partial source as evidence, explicitly marked unavailable.
                    }
                }
                val manager = context.getSystemService(UsageStatsManager::class.java)
                source("usage-events.jsonl") { file ->
                    check(hasUsageAccess()) { "Usage access denied" }
                    val events = manager.queryEvents(range.startMs, range.endMs)
                    file.bufferedWriter().use { writer ->
                        val event = UsageEvents.Event()
                        while (events.hasNextEvent()) {
                            events.getNextEvent(event)
                            if (event.timeStamp < range.startMs || event.timeStamp >= range.endMs) continue
                            event.packageName?.let { packages.add(it) }
                            val record = JSONObject().put("timestamp_ms", event.timeStamp).put("event_type", event.eventType)
                                .put("package_name", event.packageName ?: JSONObject.NULL).put("class_name", event.className ?: JSONObject.NULL)
                            writer.write(record.toString()); writer.newLine()
                        }
                    }
                }
                source("usage-stats.json") { file ->
                    check(hasUsageAccess()) { "Usage access denied" }
                    val stats = JSONArray()
                    manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, range.startMs, range.endMs).forEach { stat ->
                        packages.add(stat.packageName)
                        stats.put(JSONObject().put("package_name", stat.packageName).put("start_ms", stat.firstTimeStamp)
                            .put("end_ms", stat.lastTimeStamp).put("last_used_ms", stat.lastTimeUsed)
                            .put("total_foreground_ms", stat.totalTimeInForeground))
                    }
                    file.writeText(stats.toString())
                }
                source("packages.json") { file ->
                    val mapping = JSONObject()
                    packages.sorted().forEach { pkg ->
                        val label = try {
                            @Suppress("DEPRECATION")
                            context.packageManager.getApplicationLabel(context.packageManager.getApplicationInfo(pkg, 0)).toString()
                        } catch (_: android.content.pm.PackageManager.NameNotFoundException) { null }
                        mapping.put(pkg, label ?: JSONObject.NULL)
                    }
                    file.writeText(mapping.toString())
                }
                val user = Process.myUid() / 100000
                if (privilegeMode != "none") {
                  source("root-usagestats.tar") { file ->
                    if (privilegeMode == "shizuku") ShizukuAccess.writeSource(context, file.name, user, file)
                    else {
                        check(Shell.getShell().isRoot) { "Root access denied" }
                        rootFile(file, "tar -cf ${quote(file.path)} -C / data/system/usagestats data/system_ce/$user/usagestats")
                    }
                    check(file.length() > 0) { "Empty root archive" }
                }
                source("dumpsys-usagestats.txt") { file ->
                    if (privilegeMode == "shizuku") ShizukuAccess.writeSource(context, file.name, user, file)
                    else {
                        check(Shell.getShell().isRoot) { "Root access denied" }
                        rootFile(file, "dumpsys usagestats > ${quote(file.path)}")
                    }
                    check(file.length() > 0) { "Empty dumpsys" }
                }
                }
                val finished = System.currentTimeMillis()
                val failedSources = errors.keys().asSequence().toSet()
                val status = CaptureOutcome.collection(failedSources)
                val backupStatus = CaptureOutcome.backup(privilegeMode, failedSources)
                val metadata = JSONObject().put("schema_version", 1).put("batch_id", id).put("device_id", deviceId)
                    .put("device_name", settings.name).put("platform", "android").put("android_version", Build.VERSION.RELEASE)
                    .put("api_level", Build.VERSION.SDK_INT).put("android_user", user).put("timezone", ZoneId.systemDefault().id)
                    .put("utc_offset_seconds", ZoneId.systemDefault().rules.getOffset(Instant.ofEpochMilli(started)).totalSeconds)
                    .put("query_start_ms", range.startMs).put("query_end_ms", range.endMs)
                    .put("automatic", automatic)
                    .put("privilege_backend", privilegeMode)
                    .put("capture_profile", "standard_with_optional_backup")
                    .put("collection_status", status).put("enhanced_backup_status", backupStatus)
                    .put("capture_started", Instant.ofEpochMilli(started).toString()).put("capture_finished", Instant.ofEpochMilli(finished).toString())
                    .put("status", status).put("source_errors", errors)
                    .put("limitations", "Current Android user only. Root snapshot is a live best-effort copy; not transactional. Empty API data does not establish zero usage. Raw snapshot and dumpsys include all retained history and may include other users; query range applies to Usage APIs only.")
                Archive.commit(temp, destination, metadata)
                batch = batch.copy(status = status, path = destination.path, error = if (errors.length() == 0) "" else errors.toString())
                dao.save(batch)
                settings.cursor = CaptureCursor.advance(settings.cursor, range, status == "complete", automatic)
                batch
            } catch (e: Exception) {
                batch.copy(status = "failed", error = e.message ?: e.javaClass.simpleName).also { dao.save(it) }
            }
        }
    }

    private fun rootFile(file: File, command: String) {
        val result = Shell.cmd("( $command; result=\$?; chown ${Process.myUid()}:${Process.myUid()} ${quote(file.path)}; chmod 600 ${quote(file.path)}; exit \$result )").exec()
        check(result.isSuccess) { "Root command failed (${result.code}): ${result.err.joinToString(" ").take(1000)}" }
    }

    suspend fun recover() = withContext(Dispatchers.IO) {
        lock.withLock {
            val known = dao.all().associateBy { it.id }
            if (root.exists()) root.walkTopDown().filter { it.name == "manifest.json" }
                .map { file -> file to runCatching { JSONObject(file.readText()).getString("capture_started") }.getOrDefault("") }
                .sortedBy { it.second }.forEach { (file, _) ->
                try {
                    val m = Archive.verify(file.parentFile!!)
                    val batch = Batch(m.getString("batch_id"), Instant.parse(m.getString("capture_started")).toEpochMilli(),
                        m.getLong("query_start_ms"), m.getLong("query_end_ms"), m.getString("status"), file.parentFile!!.path,
                        m.getJSONObject("source_errors").let { if (it.length() == 0) "" else it.toString() })
                    dao.save(batch)
                    if (m.getString("device_id") == settings.id) settings.cursor = CaptureCursor.advance(settings.cursor,
                        CaptureRange(batch.startMs, batch.endMs), batch.status == "complete", m.optBoolean("automatic", false))
                } catch (e: Exception) {
                    known.values.find { it.path == file.parentFile!!.path }?.let { dao.save(it.copy(status = "failed", error = "Archive verification failed: ${e.message}")) }
                }
            }
            dao.all().filter { it.status == "running" }.forEach {
                dao.save(it.copy(status = "failed", error = "Capture interrupted; partial evidence retained"))
            }
        }
    }

    suspend fun export(id: String, output: OutputStream) = withContext(Dispatchers.IO) {
        lock.withLock {
            val batch = requireNotNull(dao.find(id))
            require(batch.status == "complete" || batch.status == "incomplete")
            Archive.zip(File(batch.path), output)
        }
    }

    suspend fun restoreIdentity(json: String) = withContext(Dispatchers.IO) { lock.withLock { settings.restoreIdentity(json) } }

    companion object {
        private val lock = Mutex()
        private fun quote(value: String) = "'" + value.replace("'", "'\\''") + "'"
    }
}
