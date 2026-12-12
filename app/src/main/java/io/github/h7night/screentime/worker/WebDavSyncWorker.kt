package io.github.h7night.screentime.worker

import android.content.Context
import androidx.work.*
import io.github.h7night.screentime.data.Collector
import io.github.h7night.screentime.data.WebDavSettings
import io.github.h7night.screentime.data.syncLatestBatch
import java.util.concurrent.TimeUnit

/** Uploads the latest complete batch on a WorkManager schedule when the NAS host is reachable. */
class WebDavSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val settings = WebDavSettings(applicationContext)
        if (!settings.scheduled || !settings.configured()) return Result.success()
        syncLatestBatch(Collector(applicationContext), settings)
        return Result.success()
    }

    companion object {
        private const val NAME = "webdav-sync"

        fun schedule(context: Context, enabled: Boolean, intervalMinutes: Int) {
            val manager = WorkManager.getInstance(context)
            if (!enabled) {
                manager.cancelUniqueWork(NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<WebDavSyncWorker>(intervalMinutes.toLong(), TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder()
                    .setRequiredNetworkType(NetworkType.CONNECTED)
                    .setRequiresStorageNotLow(true)
                    .build())
                .build()
            manager.enqueueUniquePeriodicWork(NAME, ExistingPeriodicWorkPolicy.UPDATE, request)
        }
    }
}
