package com.streamvault.feature.playback.player

import android.view.KeyEvent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.streamvault.core.ui.components.dialogs.AppDialog as Dialog
import com.streamvault.core.ui.design.requestFocusSafely
import com.streamvault.core.ui.interaction.TvClickableSurface
import com.streamvault.core.ui.theme.Primary
import com.streamvault.core.ui.theme.SurfaceElevated
import com.streamvault.core.ui.theme.SurfaceHighlight
import com.streamvault.feature.playback.R

/** The volume label used in the panel, the settings sheet and the live action list. */
@Composable
internal fun playerVolumeLabel(state: PlayerVolumeState): String = when {
    state.muted -> stringResource(R.string.player_volume_muted)
    state.boostDb > 0 -> stringResource(R.string.player_volume_boost_value, state.percent, state.boostDb)
    else -> stringResource(R.string.player_volume_value, state.percent)
}

/**
 * Volume up/down without the TV remote. It stays open so several presses can be made, and it
 * does not dim the picture. Left and Right also step the volume.
 */
@Composable
internal fun PlayerVolumeDialog(
    state: PlayerVolumeState,
    onVolumeUp: () -> Unit,
    onVolumeDown: () -> Unit,
    onToggleMute: () -> Unit,
    onDismiss: () -> Unit,
) {
    val upFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { upFocus.requestFocusSafely(tag = "PlayerVolumeDialog", target = "Volume up") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val dialogWindow = (androidx.compose.ui.platform.LocalView.current.parent as?
            androidx.compose.ui.window.DialogWindowProvider)?.window
        LaunchedEffect(dialogWindow) { dialogWindow?.setDimAmount(0f) }
        Box(
            modifier = Modifier.fillMaxSize().clickable(onClick = onDismiss),
            contentAlignment = Alignment.CenterEnd
        ) {
            Column(
                modifier = Modifier
                    .padding(end = 48.dp)
                    .widthIn(min = 300.dp, max = 380.dp)
                    .background(SurfaceElevated, RoundedCornerShape(12.dp))
                    .padding(24.dp)
                    .onPreviewKeyEvent { event ->
                        if (event.nativeKeyEvent.action != KeyEvent.ACTION_DOWN) return@onPreviewKeyEvent false
                        when (event.nativeKeyEvent.keyCode) {
                            KeyEvent.KEYCODE_DPAD_RIGHT -> { onVolumeUp(); true }
                            KeyEvent.KEYCODE_DPAD_LEFT -> { onVolumeDown(); true }
                            else -> false
                        }
                    },
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.player_volume_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Text(
                    text = stringResource(
                        if (state.usesDeviceVolume) R.string.player_volume_device_hint else R.string.player_volume_app_hint
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
                Text(
                    text = playerVolumeLabel(state),
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (state.muted) Color.White.copy(alpha = 0.6f) else Primary,
                    modifier = Modifier.padding(top = 6.dp)
                )
                VolumeBar(state)
                VolumeButton(
                    text = stringResource(R.string.player_volume_up),
                    enabled = !state.atTop || state.muted,
                    onClick = onVolumeUp,
                    modifier = Modifier.focusRequester(upFocus)
                )
                VolumeButton(
                    text = stringResource(R.string.player_volume_down),
                    enabled = !state.atBottom,
                    onClick = onVolumeDown
                )
                VolumeButton(
                    text = stringResource(if (state.muted) R.string.player_volume_unmute else R.string.player_volume_mute),
                    onClick = onToggleMute
                )
            }
        }
    }
}

@Composable
private fun VolumeBar(state: PlayerVolumeState) {
    val fraction = if (state.muted) 0f else (state.percent / 100f).coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp))
            .background(Color.White.copy(alpha = 0.15f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(fraction)
                .height(8.dp)
                .background(if (state.boostDb > 0) Color(0xFFFFB300) else Primary)
        )
    }
}

@Composable
private fun VolumeButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TvClickableSurface(
        onClick = { if (enabled) onClick() },
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.06f),
            focusedContainerColor = SurfaceHighlight
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.4f),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}
