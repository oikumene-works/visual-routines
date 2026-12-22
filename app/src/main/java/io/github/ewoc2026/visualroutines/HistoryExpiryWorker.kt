package io.github.ewoc2026.visualroutines

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** Only recovery of an interrupted routine deletion needs a catalog. Work requests contain no user data. */
internal class HistoryExpiryWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext as VisualRoutinesApplication
        // A periodic failure still leaves the next daily run scheduled. Do not repeatedly
        // wake the device for a damaged file. Foreground entry can try again sooner.
        return if (app.expireHistory()) Result.success() else Result.failure()
    }

    companion object {
        const val NAME = "routine-history-expiry"

        /** Foreground entry covers today. Reopening must never move the next check further away. */
        fun schedule(context: Context, needed: Boolean) = with(WorkManager.getInstance(context)) {
            if (needed) enqueueUniquePeriodicWork(
                NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<HistoryExpiryWorker>(1, TimeUnit.DAYS)
                    .setInitialDelay(1, TimeUnit.DAYS)
                    .build(),
            ) else cancelUniqueWork(NAME)
        }
    }
}
