package com.streamvault.data.cloud

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import com.streamvault.domain.repository.CloudSyncRepository
import com.streamvault.domain.repository.PlaybackHistoryRepository
import com.streamvault.domain.sync.AutomaticSyncActivity
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import dagger.hilt.android.qualifiers.ApplicationContext

/**
 * Runs cross-device sync for the life of the app process: once at start, shortly after watch
 * progress changes (so another device sees it), and every few minutes to pick up other devices'
 * progress. It also syncs at once when the app comes back on screen (so another TV's progress is
 * there right away), and hands a sync to WorkManager when the app leaves the screen or the TV
 * turns off (so the last position is sent even if the app is frozen). Does nothing while signed out.
 */
@Singleton
class CloudSyncRunner @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val cloudSync: CloudSyncRepository,
    private val playbackHistoryRepository: PlaybackHistoryRepository
) {
    private val foregroundSyncRequests = Channel<Unit>(Channel.CONFLATED)

    private val appVisibility = object : Application.ActivityLifecycleCallbacks {
        private var startedActivities = 0

        override fun onActivityStarted(activity: Activity) {
            startedActivities++
            if (startedActivities == 1) foregroundSyncRequests.trySend(Unit)
        }

        override fun onActivityStopped(activity: Activity) {
            if (activity.isChangingConfigurations) return
            startedActivities = (startedActivities - 1).coerceAtLeast(0)
            if (startedActivities == 0) CloudSyncWorker.enqueue(context)
        }

        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
        override fun onActivityResumed(activity: Activity) = Unit
        override fun onActivityPaused(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    @OptIn(FlowPreview::class)
    suspend fun run() = coroutineScope {
        (context.applicationContext as? Application)?.registerActivityLifecycleCallbacks(appVisibility)
        launch {
            for (request in foregroundSyncRequests) {
                // At launch the loop below has usually just synced; skip a back-to-back repeat.
                val lastSyncedAt = cloudSync.state.first().lastSyncedAt
                if (System.currentTimeMillis() - lastSyncedAt > RECENT_SYNC_MS) cloudSync.syncNow()
            }
        }
        launch {
            while (true) {
                cloudSync.syncNow()
                delay(PERIODIC_SYNC_MS)
            }
        }
        launch {
            playbackHistoryRepository.getRecentlyWatched(limit = 20)
                .map { list -> list.maxOfOrNull { it.lastWatchedAt } ?: 0L }
                .distinctUntilChanged()
                .drop(1)
                .debounce(AFTER_CHANGE_DELAY_MS)
                // Progress saves every few seconds while watching; send it when playback pauses or ends.
                .filter { !AutomaticSyncActivity.hasPlayback }
                .collect { cloudSync.syncNow() }
        }
        launch {
            AutomaticSyncActivity.playbackActive
                .drop(1)
                .filter { active -> !active }
                .collect {
                    delay(STOPPED_PLAYBACK_DELAY_MS)
                    cloudSync.syncNow()
                }
        }
    }

    private companion object {
        const val PERIODIC_SYNC_MS = 5L * 60 * 1000
        const val AFTER_CHANGE_DELAY_MS = 20_000L
        const val STOPPED_PLAYBACK_DELAY_MS = 5_000L
        const val RECENT_SYNC_MS = 15_000L
    }
}
