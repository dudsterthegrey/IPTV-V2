package com.streamvault.feature.playback.player

import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Boost steps above full volume, in dB; the same steps as Settings > Volume boost. */
internal val PLAYER_VOLUME_BOOST_STEPS_DB = listOf(3, 6, 10)
internal const val PLAYER_APP_VOLUME_STEP = 10

/**
 * The Volume panel's state: the app's own volume, saved and applied to every stream, plus the
 * loudness boost above 100%. It does not move the device's system volume: on HDMI boxes Android
 * often pins that at maximum while still reporting it adjustable, so lowering it did nothing.
 */
data class PlayerVolumeState(
    val percent: Int = 100,
    val boostDb: Int = 0,
    val muted: Boolean = false,
) {
    val atBottom: Boolean get() = percent <= 0 && boostDb == 0
    val atTop: Boolean get() = percent >= 100 && boostDb >= PLAYER_VOLUME_BOOST_STEPS_DB.last()
}

/** The next boost step up, or null at the top. */
internal fun nextVolumeBoostDb(current: Int): Int? = PLAYER_VOLUME_BOOST_STEPS_DB.firstOrNull { it > current }

/** The next boost step down; 0 turns the boost off. */
internal fun previousVolumeBoostDb(current: Int): Int = PLAYER_VOLUME_BOOST_STEPS_DB.lastOrNull { it < current } ?: 0

/** Below this level the volume moves 1% at a time, for fine control of quiet listening. */
internal const val PLAYER_APP_VOLUME_FINE_BELOW = 10

internal fun nextAppVolumePercent(current: Int, up: Boolean): Int {
    val level = current.coerceIn(0, 100)
    val next = when {
        // 0-10: one percent per press (10 -> 9 down, 9 -> 10 up).
        up && level < PLAYER_APP_VOLUME_FINE_BELOW -> level + 1
        !up && level <= PLAYER_APP_VOLUME_FINE_BELOW -> level - 1
        up -> ((level / PLAYER_APP_VOLUME_STEP) + 1) * PLAYER_APP_VOLUME_STEP
        else -> ((level + PLAYER_APP_VOLUME_STEP - 1) / PLAYER_APP_VOLUME_STEP - 1) * PLAYER_APP_VOLUME_STEP
    }
    return next.coerceIn(0, 100)
}

/** Re-reads the saved volume into [PlayerViewModel.volumeState]. */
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

private suspend fun PlayerViewModel.readVolumeState(): PlayerVolumeState = PlayerVolumeState(
    percent = playerPreferencesCoordinator.playerAppVolumePercent.first(),
    boostDb = playerPreferencesCoordinator.playerVolumeBoostDb.first(),
    muted = playerEngine.isMuted.value,
)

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
