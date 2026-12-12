package io.github.h7night.screentime.data

import android.content.Context
import android.os.Build
import java.util.UUID
import org.json.JSONObject

class DeviceSettings(context: Context) {
    private val prefs = context.getSharedPreferences("device", Context.MODE_PRIVATE)
    val id: String
        get() = synchronized(identityLock) { prefs.getString("id", null) ?: UUID.randomUUID().toString().also {
            check(prefs.edit().putString("id", it).commit())
        } }
    var name: String
        get() = prefs.getString("name", Build.MODEL)!!
        set(value) { require(value.isNotBlank() && value.length <= 100); check(prefs.edit().putString("name", value.trim()).commit()) }
    var cursor: Long
        get() = prefs.getLong("cursor", 0)
        set(value) { check(prefs.edit().putLong("cursor", value).commit()) }
    var automatic: Boolean
        get() = prefs.getBoolean("automatic", false)
        set(value) { check(prefs.edit().putBoolean("automatic", value).commit()) }
    var captureIntervalMinutes: Int
        get() = normalizeInterval(prefs.getInt("capture_interval_minutes", 15))
        set(value) { check(prefs.edit().putInt("capture_interval_minutes", normalizeInterval(value)).commit()) }
    var privilegeMode: String
        get() = prefs.getString("privilege_mode", "none")!!
        set(value) { require(value in setOf("none", "root", "shizuku")); check(prefs.edit().putString("privilege_mode", value).commit()) }
    fun exportIdentity(): String = JSONObject().put("device_id", id).put("device_name", name).toString(2)
    fun restoreIdentity(json: String) {
        val obj = JSONObject(json)
        val id = obj.getString("device_id")
        require(UUID.fromString(id).toString() == id)
        val name = obj.getString("device_name")
        require(name.isNotBlank() && name.length <= 100)
        synchronized(identityLock) { check(prefs.edit().putString("id", id).putString("name", name).remove("cursor").commit()) }
    }
    companion object { private val identityLock = Any() }
}
