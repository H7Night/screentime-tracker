package io.github.h7night.screentime.data

object PrivilegedSources {
    fun command(source: String, androidUser: Int, uid: Int): List<String> {
        require(androidUser in 0..21474) { "Invalid Android user" }
        check(uid == 0 || uid == 2000) { "Unsupported Shizuku identity" }
        return when (source) {
            "root-usagestats.tar" -> {
                check(uid == 0) { "Shizuku is running as ADB: Root is required for the raw UsageStats snapshot" }
                listOf("/system/bin/tar", "-cf", "-", "-C", "/", "data/system/usagestats", "data/system_ce/$androidUser/usagestats")
            }
            "dumpsys-usagestats.txt" -> listOf("/system/bin/dumpsys", "usagestats")
            else -> throw IllegalArgumentException("Unsupported capture source")
        }
    }
}
