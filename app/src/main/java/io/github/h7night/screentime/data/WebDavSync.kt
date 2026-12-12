package io.github.h7night.screentime.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

sealed interface WebDavSyncOutcome {
    data object Archived : WebDavSyncOutcome
    data object NoBatch : WebDavSyncOutcome
    data object Unreachable : WebDavSyncOutcome
    data class Failed(val message: String) : WebDavSyncOutcome
}

/**
 * Uploads complete batches that have no confirmed NAS receipt yet. A run handles a bounded
 * number of batches so a long offline period catches up over a few scheduled runs.
 * Shared by the manual button and the periodic worker, so both paths behave the same.
 */
suspend fun syncLatestBatch(collector: Collector, settings: WebDavSettings): WebDavSyncOutcome = withContext(Dispatchers.IO) {
    if (!settings.configured()) {
        settings.record("error", "WebDAV is not configured")
        return@withContext WebDavSyncOutcome.Failed("WebDAV is not configured")
    }
    val complete = collector.dao.all().filter { it.status == "complete" }
    if (complete.isEmpty()) {
        settings.record("no_batch")
        return@withContext WebDavSyncOutcome.NoBatch
    }
    val pending = complete.filter { it.id !in settings.syncedBatches() }.sortedByDescending { it.createdMs }
    if (pending.isEmpty()) {
        settings.record("ok")
        return@withContext WebDavSyncOutcome.Archived
    }
    val target = runCatching { webDavTarget(settings.endpoint) }.getOrElse {
        settings.record("error", it.message.orEmpty())
        return@withContext WebDavSyncOutcome.Failed(it.message.orEmpty())
    }
    if (!reachable(target)) {
        settings.record("unreachable")
        return@withContext WebDavSyncOutcome.Unreachable
    }
    return@withContext try {
        val remote = settings.ca()?.use { WebDav(settings.endpoint, settings.username, settings.password, it) }
            ?: WebDav(settings.endpoint, settings.username, settings.password, null)
        for (batch in pending.take(MAX_BATCHES_PER_RUN)) {
            remote.upload(File(batch.path))
            settings.markSynced(batch.id)
        }
        settings.record("ok")
        WebDavSyncOutcome.Archived
    } catch (e: Exception) {
        settings.record("error", e.message ?: e.javaClass.simpleName)
        WebDavSyncOutcome.Failed(e.message ?: e.javaClass.simpleName)
    }
}

private const val MAX_BATCHES_PER_RUN = 50

private fun reachable(target: WebDavTarget): Boolean = runCatching {
    Socket().use {
        it.connect(InetSocketAddress(target.host, target.port), 2500)
        true
    }
}.getOrDefault(false)
