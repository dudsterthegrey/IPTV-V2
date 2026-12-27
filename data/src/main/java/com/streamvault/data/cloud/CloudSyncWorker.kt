package com.streamvault.data.cloud

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.streamvault.domain.repository.CloudSyncRepository
import com.streamvault.domain.model.Result as DomainResult
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import java.util.concurrent.TimeUnit

/**
 * Sends watch progress to the cloud when the app leaves the screen (Home, another app, or the
 * TV turning off). WorkManager runs it even if the app is frozen or closed right after, and
 * retries once the network is back, so the last episode's position reaches the other TVs.
 */
class CloudSyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    @EntryPoint
    @InstallIn(SingletonComponent::class)
    interface Entry {
        fun cloudSyncRepository(): CloudSyncRepository
    }

    override suspend fun doWork(): Result {
        return try {
            // The player saves its last position as it stops; give that save a moment to land.
            delay(PLAYER_SAVE_GRACE_MS)
            val cloudSync = EntryPointAccessors.fromApplication(applicationContext, Entry::class.java)
                .cloudSyncRepository()
            when (cloudSync.syncNow()) {
                is DomainResult.Success -> Result.success()
                else -> if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val WORK_NAME = "CloudSyncOnLeave"
        private const val PLAYER_SAVE_GRACE_MS = 2_000L
        private const val MAX_ATTEMPTS = 5

        fun enqueue(context: Context) {
            val request = OneTimeWorkRequestBuilder<CloudSyncWorker>()
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
        }
    }
}
