package com.streamvault.feature.playback.player

import androidx.lifecycle.viewModelScope
import com.streamvault.domain.settings.PLAYER_DIMMER_MAX_LEVEL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

/**
 * The dimmer softens bright scenes without burying dark ones. A plain black layer scales every
 * pixel down, so shadow detail sinks into black on TV panels. The dimmer instead lays a dark grey
 * layer over the picture: highlights drop by about the layer's strength while blacks rise very
 * slightly, so faces and dark scenes stay readable and only the glare goes down.
 */
internal val PLAYER_DIMMER_LEVELS: List<Int> = (0..PLAYER_DIMMER_MAX_LEVEL).toList()

/** Strength of the dimmer layer for each level: Off, Low, Medium, High, Maximum. */
private val DIMMER_LAYER_ALPHA = listOf(0f, 0.18f, 0.30f, 0.42f, 0.52f)

/** Grey value of the dimmer layer (0 = black). Keeps blacks at most about 8% above black. */
internal const val PLAYER_DIMMER_LAYER_GREY = 0.16f

internal fun dimmerLayerAlpha(level: Int): Float =
    DIMMER_LAYER_ALPHA[level.coerceIn(0, PLAYER_DIMMER_MAX_LEVEL)]

/** What a pixel of brightness [value] (0-1) looks like under the dimmer. */
internal fun dimmedValue(value: Float, level: Int): Float {
    val alpha = dimmerLayerAlpha(level)
    return value * (1f - alpha) + PLAYER_DIMMER_LAYER_GREY * alpha
}

internal fun PlayerViewModel.playerDimmerLevel(): Flow<Int> =
    playerPreferencesCoordinator.playerDimmerLevel

fun PlayerViewModel.setPlayerDimmerLevel(level: Int) {
    notifyUserActivity()
    viewModelScope.launch {
        try {
            playerPreferencesCoordinator.setPlayerDimmerLevel(level)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            android.util.Log.w("PlayerDimmer", "Could not save dimmer: ${error.javaClass.simpleName}")
        }
    }
}

/** The name of a dimmer level: Off, Low, Medium, High, Maximum. */
internal fun dimmerLevelLabelRes(level: Int): Int = when (level.coerceIn(0, PLAYER_DIMMER_MAX_LEVEL)) {
    0 -> com.streamvault.feature.playback.R.string.player_dimmer_off
    1 -> com.streamvault.feature.playback.R.string.player_dimmer_low
    2 -> com.streamvault.feature.playback.R.string.player_dimmer_medium
    3 -> com.streamvault.feature.playback.R.string.player_dimmer_high
    else -> com.streamvault.feature.playback.R.string.player_dimmer_max
}
