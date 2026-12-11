package io.github.h7night.screentime.data

object CaptureOutcome {
    private val standardSources = setOf("usage-events.jsonl", "usage-stats.json", "packages.json")
    private val backupSources = setOf("root-usagestats.tar", "dumpsys-usagestats.txt")

    fun collection(failedSources: Set<String>) =
        if (failedSources.any { it in standardSources }) "incomplete" else "complete"

    fun backup(mode: String, failedSources: Set<String>) = when {
        mode == "none" -> "disabled"
        failedSources.any { it in backupSources } -> "incomplete"
        else -> "complete"
    }
}
