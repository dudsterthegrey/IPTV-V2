package com.streamvault.feature.playback.player

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.streamvault.core.ui.components.dialogs.AppDialog as Dialog
import com.streamvault.core.ui.design.requestFocusSafely
import com.streamvault.core.ui.interaction.TvClickableSurface
import com.streamvault.core.ui.theme.ErrorColor
import com.streamvault.core.ui.theme.Primary
import com.streamvault.core.ui.theme.SurfaceElevated
import com.streamvault.core.ui.theme.SurfaceHighlight
import com.streamvault.feature.playback.R

/**
 * The quick Streams popup: play the next copy, or open the full list.
 */
@Composable
internal fun PlayerStreamQuickDialog(
    state: PlayerStreamPickerState,
    onPlayNext: () -> Unit,
    onOpenAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    val next = state.nextOption
    LaunchedEffect(state.loading, next?.key) {
        firstFocus.requestFocusSafely(tag = "PlayerStreamQuickDialog", target = "First stream action")
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomEnd) {
            Column(
                modifier = Modifier
                    .padding(end = 48.dp, bottom = 140.dp)
                    .widthIn(min = 320.dp, max = 460.dp)
                    .background(SurfaceElevated, RoundedCornerShape(12.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.player_streams_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                state.options.firstOrNull { it.isCurrent }?.let { current ->
                    Text(
                        text = stringResource(R.string.player_streams_current_value, current.title),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                when {
                    state.loading -> StreamActionRow(
                        text = stringResource(R.string.player_streams_loading),
                        enabled = false,
                        onClick = {},
                        modifier = Modifier.focusRequester(firstFocus)
                    )
                    next != null -> StreamActionRow(
                        text = stringResource(R.string.player_streams_next_value, streamOptionSummary(next)),
                        onClick = onPlayNext,
                        modifier = Modifier.focusRequester(firstFocus)
                    )
                    else -> StreamActionRow(
                        text = stringResource(R.string.player_streams_none),
                        enabled = false,
                        onClick = {},
                        modifier = Modifier.focusRequester(firstFocus)
                    )
                }
                StreamActionRow(text = stringResource(R.string.player_streams_choose), onClick = onOpenAll)
            }
        }
    }
}

/**
 * The full Streams menu: every copy found with its quality, codec, format and length,
 * plus options for where playback starts, remembering the choice, and the order.
 */
@Composable
internal fun PlayerStreamSelectionDialog(
    state: PlayerStreamPickerState,
    onSelect: (String) -> Unit,
    onToggleResume: () -> Unit,
    onToggleRemember: () -> Unit,
    onToggleSort: () -> Unit,
    onSearchAgain: () -> Unit,
    onDismiss: () -> Unit,
) {
    val firstFocus = remember { FocusRequester() }
    val ordered = state.orderedOptions
    LaunchedEffect(state.loading) {
        firstFocus.requestFocusSafely(tag = "PlayerStreamSelectionDialog", target = "First stream row")
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.CenterEnd) {
            Column(
                modifier = Modifier
                    .padding(end = 48.dp, top = 32.dp, bottom = 32.dp)
                    .widthIn(min = 420.dp, max = 620.dp)
                    .background(SurfaceElevated, RoundedCornerShape(12.dp))
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = stringResource(R.string.player_streams_title),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                if (!state.loading) {
                    Text(
                        text = stringResource(R.string.player_streams_count, state.options.size),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
                LazyColumn(
                    modifier = Modifier.heightIn(max = 520.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (state.loading) {
                        item(key = "loading") {
                            StreamActionRow(
                                text = stringResource(R.string.player_streams_loading),
                                enabled = false,
                                onClick = {},
                                modifier = Modifier.focusRequester(firstFocus)
                            )
                        }
                    } else {
                        items(ordered, key = { it.key }) { option ->
                            StreamOptionRow(
                                option = option,
                                switching = state.switchingKey == option.key,
                                onClick = { onSelect(option.key) },
                                modifier = if (option == ordered.first()) Modifier.focusRequester(firstFocus) else Modifier
                            )
                        }
                        if (ordered.size < 2) {
                            item(key = "none") {
                                Text(
                                    text = stringResource(R.string.player_streams_none),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = Color.White.copy(alpha = 0.7f),
                                    modifier = Modifier.padding(vertical = 8.dp)
                                )
                            }
                        }
                    }
                    item(key = "resume") {
                        StreamActionRow(
                            text = stringResource(
                                if (state.resumeFromPosition) R.string.player_streams_resume_on else R.string.player_streams_resume_off
                            ),
                            onClick = onToggleResume
                        )
                    }
                    if (state.canRemember) {
                        item(key = "remember") {
                            StreamActionRow(
                                text = stringResource(
                                    if (state.rememberChoice) R.string.player_streams_remember_on else R.string.player_streams_remember_off
                                ),
                                onClick = onToggleRemember
                            )
                        }
                    }
                    item(key = "sort") {
                        StreamActionRow(
                            text = stringResource(
                                if (state.sort == PlayerStreamSort.QUALITY) R.string.player_streams_sort_quality else R.string.player_streams_sort_library
                            ),
                            onClick = onToggleSort
                        )
                    }
                    item(key = "search") {
                        StreamActionRow(text = stringResource(R.string.player_streams_search_again), onClick = onSearchAgain)
                    }
                }
            }
        }
    }
}

private fun streamOptionSummary(option: PlayerStreamOption): String =
    listOfNotNull(option.title, streamQualityLabel(option.qualityHeight), option.codecLabel).distinct().joinToString(" · ")

@Composable
private fun StreamOptionRow(
    option: PlayerStreamOption,
    switching: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TvClickableSurface(
        onClick = onClick,
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(8.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (option.isCurrent) Primary.copy(alpha = 0.2f) else Color.Transparent,
            focusedContainerColor = SurfaceHighlight
        ),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = option.title,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (option.isCurrent) Primary else Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                val badge = when {
                    switching -> stringResource(R.string.player_streams_loading)
                    option.isCurrent -> stringResource(R.string.player_streams_current)
                    option.failed -> stringResource(R.string.player_streams_failed_badge)
                    else -> null
                }
                badge?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (option.failed && !option.isCurrent) ErrorColor else Primary,
                        modifier = Modifier.padding(start = 12.dp)
                    )
                }
            }
            val details = listOfNotNull(
                streamQualityLabel(option.qualityHeight),
                option.codecLabel,
                option.formatLabel,
                option.durationSeconds.takeIf { it > 0 }?.let { stringResource(R.string.player_streams_minutes, (it + 30) / 60) }
            )
            if (details.isNotEmpty()) {
                Text(
                    text = details.joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.7f)
                )
            }
        }
    }
}

@Composable
private fun StreamActionRow(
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
            color = if (enabled) Color.White else Color.White.copy(alpha = 0.5f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}
