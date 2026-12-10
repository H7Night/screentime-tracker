package io.github.h7night.screentime.worker

import android.content.Context
import androidx.work.*
import io.github.h7night.screentime.data.CaptureRange
import io.github.h7night.screentime.data.Collector
import java.util.concurrent.TimeUnit

class CaptureWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val collector = Collector(applicationContext)
        if (!collector.settings.automatic) return Result.success()
        collector.recover()
        val now = System.currentTimeMillis()
        val start = if (collector.settings.cursor > 0) (collector.settings.cursor - 60_000).coerceAtLeast(0) else now - 86_400_000
        if (start >= now) return Result.failure()
        val batch = collector.capture(CaptureRange(start, now), automatic = true)
        return if (batch.status == "complete") Result.success() else Result.failure()
    }
    companion object {
        fun schedule(context: Context, enabled: Boolean) {
            val manager = WorkManager.getInstance(context)
            if (enabled) manager.enqueueUniquePeriodicWork("usage-capture", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<CaptureWorker>(15, TimeUnit.MINUTES)
                    .setConstraints(Constraints.Builder().setRequiresStorageNotLow(true).build()).build())
            else manager.cancelUniqueWork("usage-capture")
        }
    }
}
