package com.streamvault.feature.playback.player

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The saved picture brightness, 30-100 percent. */
internal fun PlayerViewModel.playerBrightnessPercent(): Flow<Int> =
    playerPreferencesCoordinator.playerBrightnessPercent

fun PlayerViewModel.setPlayerBrightness(percent: Int) {
    notifyUserActivity()
    viewModelScope.launch {
        try {
            playerPreferencesCoordinator.setPlayerBrightnessPercent(percent)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("PlayerBrightness", "Could not save brightness: ${error.javaClass.simpleName}")
        }
    }
}

/** Levels offered in the brightness dialog, brightest first. */
internal val PLAYER_BRIGHTNESS_LEVELS = listOf(100, 90, 80, 70, 60, 50, 40, 30)

/** Whether the colour fix is on: decoders open without the stream's colour description. */
internal fun PlayerViewModel.playerColorFixEnabled(): Flow<Boolean> =
    playerPreferencesCoordinator.playerIgnoreVideoColorInfo

/** Switches the colour fix and reopens the stream so the decoder picks it up. */
fun PlayerViewModel.toggleColorFix() {
    notifyUserActivity()
    viewModelScope.launch {
        try {
            val enabled = !playerPreferencesCoordinator.playerIgnoreVideoColorInfo.first()
            playerPreferencesCoordinator.setPlayerIgnoreVideoColorInfo(enabled)
            playerEngine.setIgnoreVideoColorInfo(enabled)
            if (currentStreamUrl.isNotBlank()) {
                retryStream(currentStreamUrl, currentChannelFlow.value?.epgChannelId)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("PlayerColorFix", "Could not switch colour fix: ${error.javaClass.simpleName}")
        }
    }
}

/** Whether Dolby Vision files play through the ordinary decoder instead of Dolby Vision. */
internal fun PlayerViewModel.playerDolbyVisionDisabled(): Flow<Boolean> =
    playerPreferencesCoordinator.playerIgnoreDolbyVision

/** Switches Dolby Vision decoding and reopens the stream so the decoder choice applies. */
fun PlayerViewModel.toggleDolbyVision() {
    notifyUserActivity()
    viewModelScope.launch {
        try {
            val disabled = !playerPreferencesCoordinator.playerIgnoreDolbyVision.first()
            playerPreferencesCoordinator.setPlayerIgnoreDolbyVision(disabled)
            playerEngine.setIgnoreDolbyVision(disabled)
            if (currentStreamUrl.isNotBlank()) {
                retryStream(currentStreamUrl, currentChannelFlow.value?.epgChannelId)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("PlayerDolbyVision", "Could not switch Dolby Vision: ${error.javaClass.simpleName}")
        }
    }
}

