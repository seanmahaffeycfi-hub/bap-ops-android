package com.seanmahaffey.bapops

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/**
 * Uploads pending trips to the Sheet in the background. Queued after every
 * save, edit and delete; Android runs it as soon as there's any internet
 * connection and retries with backoff if the Sheet can't be reached, even
 * if the app has been closed.
 */
class TripUploadWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = when (SyncManager(applicationContext).syncTrips()) {
        is SyncResult.Success -> Result.success()
        is SyncResult.NetworkError -> Result.retry()
        // Not set up yet: nothing to retry until Settings are filled in,
        // and saving Settings queues a fresh upload.
        is SyncResult.MissingSettings, is SyncResult.NotOnTargetNetwork -> Result.success()
    }

    companion object {
        private const val WORK_NAME = "trip-upload"

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<TripUploadWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            // APPEND_OR_REPLACE: an edit made during an upload still gets its own pass.
            WorkManager.getInstance(context)
                .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
        }
    }
}
