package io.github.h7night.screentime.data

import android.content.Context
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Persistent WebDAV endpoint, credentials, pinned CA and the scheduled sync state. */
class WebDavSettings(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("webdav", Context.MODE_PRIVATE)
    private val caFile = File(app.filesDir, "webdav/ca.pem")

    var endpoint: String
        get() = prefs.getString("endpoint", "").orEmpty()
        set(value) { check(prefs.edit().putString("endpoint", value.trim()).commit()) }
    var username: String
        get() = prefs.getString("username", "").orEmpty()
        set(value) { check(prefs.edit().putString("username", value.trim()).commit()) }
    var password: String
        get() = prefs.getString("password", "").orEmpty()
        set(value) { check(prefs.edit().putString("password", value).commit()) }
    var scheduled: Boolean
        get() = prefs.getBoolean("scheduled", false)
        set(value) { check(prefs.edit().putBoolean("scheduled", value).commit()) }
    var intervalMinutes: Int
        get() = normalizeInterval(prefs.getInt("interval_minutes", 30))
        set(value) { check(prefs.edit().putInt("interval_minutes", normalizeInterval(value)).commit()) }
    var lastSyncMs: Long
        get() = prefs.getLong("last_sync_ms", 0)
        private set(value) { check(prefs.edit().putLong("last_sync_ms", value).commit()) }
    var lastResult: String
        get() = prefs.getString("last_result", "").orEmpty()
        private set(value) { check(prefs.edit().putString("last_result", value).commit()) }
    var lastError: String
        get() = prefs.getString("last_error", "").orEmpty()
        private set(value) { check(prefs.edit().putString("last_error", value).commit()) }

    val hasCa: Boolean get() = caFile.isFile
    fun ca(): InputStream? = caFile.takeIf(File::isFile)?.inputStream()

    /** Batches already confirmed by a NAS receipt, so scheduled runs can catch up older ones. */
    fun syncedBatches(): Set<String> = prefs.getStringSet("synced_batches", emptySet()).orEmpty().toSet()

    fun markSynced(batchId: String) {
        val updated = syncedBatches() + batchId
        check(prefs.edit().putStringSet("synced_batches", updated).commit())
    }

    fun saveCa(source: InputStream) {
        val directory = checkNotNull(caFile.parentFile)
        check(directory.isDirectory || directory.mkdirs()) { "Cannot create the certificate directory" }
        val temp = File(directory, "ca.pem.tmp")
        try {
            temp.outputStream().use { target ->
                source.use { it.copyTo(target) }
                target.fd.sync()
            }
            Files.move(temp.toPath(), caFile.toPath(), StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temp.delete()
        }
    }

    fun configured(): Boolean = endpoint.isNotBlank() && username.isNotBlank() && password.isNotEmpty()

    fun record(result: String, error: String = "", at: Long = System.currentTimeMillis()) {
        lastSyncMs = at
        lastResult = result
        lastError = error.take(300)
    }
}
