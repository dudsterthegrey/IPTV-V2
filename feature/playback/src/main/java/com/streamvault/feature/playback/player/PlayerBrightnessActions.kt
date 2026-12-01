package com.streamvault.feature.playback.player

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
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
