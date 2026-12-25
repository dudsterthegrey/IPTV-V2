package com.streamvault.feature.playback.player

import com.streamvault.player.TrackType

internal sealed interface PlayerModal {
    data class TrackSelection(val trackType: TrackType) : PlayerModal
    data object VariantSelection : PlayerModal
    data object SpeedSelection : PlayerModal
    data object BrightnessSelection : PlayerModal
    data object AudioVideoOffset : PlayerModal
    data object SubtitleOffset : PlayerModal
    data object StopPlaybackTimer : PlayerModal
    data object IdleStandbyTimer : PlayerModal
    data object ProgramHistory : PlayerModal
    data object Split : PlayerModal
    data object EpisodePicker : PlayerModal
    data object ChapterSelection : PlayerModal
    data object PlaybackSettings : PlayerModal
    data object SubtitleSearch : PlayerModal
    data object ContentSearch : PlayerModal
    data object StreamQuick : PlayerModal
    data object StreamSelection : PlayerModal
    data object VolumeSelection : PlayerModal
    data object DimmerSelection : PlayerModal
}
/**
 * UI-owned modal state for the player screen.
 *
 * The active modal is the single source of truth. The derived queries retain
 * the existing screen contracts while making modal visibility exclusive.
 */
internal data class PlayerModalState(
    val active: PlayerModal? = null
) {
    val trackSelection: TrackType?
        get() = (active as? PlayerModal.TrackSelection)?.trackType

    val showVariantSelection: Boolean
        get() = active is PlayerModal.VariantSelection

    /** A small list dialog (playback speed or brightness) that Back and keys close the same way. */
    val showSpeedSelection: Boolean
        get() = active is PlayerModal.SpeedSelection || active is PlayerModal.BrightnessSelection

    val showSpeedDialog: Boolean
        get() = active is PlayerModal.SpeedSelection

    val showBrightnessSelection: Boolean
        get() = active is PlayerModal.BrightnessSelection

    val showAudioVideoOffsetDialog: Boolean
        get() = active is PlayerModal.AudioVideoOffset

    val showSubtitleOffsetDialog: Boolean
        get() = active is PlayerModal.SubtitleOffset

    val showStopPlaybackTimerDialog: Boolean
        get() = active is PlayerModal.StopPlaybackTimer

    val showIdleStandbyTimerDialog: Boolean
        get() = active is PlayerModal.IdleStandbyTimer

    val showProgramHistory: Boolean
        get() = active is PlayerModal.ProgramHistory

    val showSplitDialog: Boolean
        get() = active is PlayerModal.Split

    val showEpisodePicker: Boolean
        get() = active is PlayerModal.EpisodePicker

    val showChapterSelection: Boolean
        get() = active is PlayerModal.ChapterSelection

    val showPlaybackSettings: Boolean
        get() = active is PlayerModal.PlaybackSettings

    val showSubtitleSearch: Boolean
        get() = active is PlayerModal.SubtitleSearch

    val showContentSearch: Boolean
        get() = active is PlayerModal.ContentSearch

    val showStreamQuick: Boolean
        get() = active is PlayerModal.StreamQuick

    val showStreamSelection: Boolean
        get() = active is PlayerModal.StreamSelection

    val showVolumeSelection: Boolean
        get() = active is PlayerModal.VolumeSelection

    val showDimmerSelection: Boolean
        get() = active is PlayerModal.DimmerSelection

    val hasVisibleModal: Boolean
        get() = active != null

    fun open(modal: PlayerModal): PlayerModalState = PlayerModalState(active = modal)

    fun dismiss(): PlayerModalState = PlayerModalState()
}
