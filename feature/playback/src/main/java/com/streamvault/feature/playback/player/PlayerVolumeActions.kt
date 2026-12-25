package com.streamvault.feature.playback.player

import android.content.Context
import android.media.AudioManager
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Boost steps above full volume, in dB; the same steps as Settings > Volume boost. */
internal val PLAYER_VOLUME_BOOST_STEPS_DB = listOf(3, 6, 10)
internal const val PLAYER_APP_VOLUME_STEP = 10

/**
 * The Volume panel's state. With [usesDeviceVolume] the panel moves the device's media volume
 * (which many TV boxes pass on to the TV). Where the device's volume is fixed, it moves the app's
 * own level instead. Past the top of either, it adds the app's loudness boost.
 */
data class PlayerVolumeState(
    val percent: Int = 100,
    val boostDb: Int = 0,
    val usesDeviceVolume: Boolean = false,
    val muted: Boolean = false,
) {
    val atBottom: Boolean get() = percent <= 0 && boostDb == 0
    val atTop: Boolean get() = percent >= 100 && boostDb >= PLAYER_VOLUME_BOOST_STEPS_DB.last()
}

/** The next boost step up, or null at the top. */
internal fun nextVolumeBoostDb(current: Int): Int? = PLAYER_VOLUME_BOOST_STEPS_DB.firstOrNull { it > current }

/** The next boost step down; 0 turns the boost off. */
internal fun previousVolumeBoostDb(current: Int): Int = PLAYER_VOLUME_BOOST_STEPS_DB.lastOrNull { it < current } ?: 0

internal fun nextAppVolumePercent(current: Int, up: Boolean): Int =
    if (up) {
        ((current / PLAYER_APP_VOLUME_STEP) + 1) * PLAYER_APP_VOLUME_STEP
    } else {
        ((current + PLAYER_APP_VOLUME_STEP - 1) / PLAYER_APP_VOLUME_STEP - 1) * PLAYER_APP_VOLUME_STEP
    }.coerceIn(0, 100)

private fun PlayerViewModel.audioManager(): AudioManager? =
    appContext.getSystemService(Context.AUDIO_SERVICE) as? AudioManager

private fun AudioManager.deviceVolumeAdjustable(): Boolean =
    try {
        !isVolumeFixed && getStreamMaxVolume(AudioManager.STREAM_MUSIC) > 0
    } catch (_: RuntimeException) {
        false
    }

/** Re-reads the device and app volume into [PlayerViewModel.volumeState]. */
fun PlayerViewModel.refreshVolumeState() {
    viewModelScope.launch {
        try {
            volumeStateFlow.value = readVolumeState()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("PlayerVolume", "Could not read volume: ${error.javaClass.simpleName}")
        }
    }
}

private suspend fun PlayerViewModel.readVolumeState(): PlayerVolumeState {
    val boostDb = playerPreferencesCoordinator.playerVolumeBoostDb.first()
    val muted = playerEngine.isMuted.value
    val manager = audioManager()
    return if (manager != null && manager.deviceVolumeAdjustable()) {
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val current = manager.getStreamVolume(AudioManager.STREAM_MUSIC)
        PlayerVolumeState((current * 100 + max / 2) / max, boostDb, usesDeviceVolume = true, muted = muted)
    } else {
        PlayerVolumeState(playerPreferencesCoordinator.playerAppVolumePercent.first(), boostDb, usesDeviceVolume = false, muted = muted)
    }
}

fun PlayerViewModel.volumeUp() = changeVolume(up = true)

fun PlayerViewModel.volumeDown() = changeVolume(up = false)

private fun PlayerViewModel.changeVolume(up: Boolean) {
    notifyUserActivity()
    viewModelScope.launch {
        try {
            val state = readVolumeState()
            if (state.muted && up) {
                playerEngine.setMuted(false)
                playerPreferencesCoordinator.setPlayerMuted(false)
            }
            when {
                // Down first removes any boost, then lowers the volume.
                !up && state.boostDb > 0 ->
                    playerPreferencesCoordinator.setPlayerVolumeBoostDb(previousVolumeBoostDb(state.boostDb))
                // Up at full volume adds boost.
                up && state.percent >= 100 ->
                    nextVolumeBoostDb(state.boostDb)?.let { playerPreferencesCoordinator.setPlayerVolumeBoostDb(it) }
                state.usesDeviceVolume -> audioManager()?.adjustStreamVolume(
                    AudioManager.STREAM_MUSIC,
                    if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER,
                    0
                )
                else -> {
                    val percent = nextAppVolumePercent(state.percent, up)
                    playerPreferencesCoordinator.setPlayerAppVolumePercent(percent)
                    if (!playerEngine.isMuted.value) playerEngine.setVolume(percent / 100f)
                }
            }
            volumeStateFlow.value = readVolumeState()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("PlayerVolume", "Could not change volume: ${error.javaClass.simpleName}")
        }
    }
}

/** Mute from the Volume panel, then refresh it. */
fun PlayerViewModel.toggleMuteFromVolumePanel() {
    toggleMute()
    refreshVolumeState()
}
