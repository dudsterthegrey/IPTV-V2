package com.streamvault.domain.settings

import com.streamvault.domain.model.LiveChannelObservedQuality
import com.streamvault.domain.model.VodVariantObservation
import kotlinx.coroutines.flow.Flow

/** Player and multiview preferences exposed without leaking persistence details. */
interface PlayerPreferences : SettingsPreferences {
    val playerMuted: Flow<Boolean>

    /**
     * How bright the picture is shown, 30-100 percent; 100 is unchanged. TV sticks have no
     * backlight an app can control, so the player dims the picture with an overlay instead.
     */
    val playerBrightnessPercent: Flow<Int>
        get() = kotlinx.coroutines.flow.flowOf(PLAYER_BRIGHTNESS_FULL)

    suspend fun setPlayerBrightnessPercent(percent: Int) = Unit

    /**
     * Opens video decoders without the stream's colour description (matrix, range, transfer).
     * A workaround for devices that show wrong colours, such as blue faces, with that description.
     */
    val playerIgnoreVideoColorInfo: Flow<Boolean>
        get() = kotlinx.coroutines.flow.flowOf(false)

    suspend fun setPlayerIgnoreVideoColorInfo(enabled: Boolean) = Unit

    /**
     * Plays Dolby Vision files through the ordinary HEVC/AVC decoder, using the standard HDR or SDR
     * picture inside them. For devices whose Dolby Vision decoding shows wrong colours.
     */
    val playerIgnoreDolbyVision: Flow<Boolean>
        get() = kotlinx.coroutines.flow.flowOf(false)

    suspend fun setPlayerIgnoreDolbyVision(enabled: Boolean) = Unit

    /** The player's own volume, 0-100 percent, for devices whose system volume is fixed. */
    val playerAppVolumePercent: Flow<Int>
        get() = kotlinx.coroutines.flow.flowOf(100)

    suspend fun setPlayerAppVolumePercent(percent: Int) = Unit

    /** Pins which copy of a grouped movie or series plays from the library. */
    suspend fun setPreferredVodVariant(providerId: Long, logicalGroupId: String, rawItemId: Long) = Unit

    val liveVariantObservations: Flow<Map<Long, LiveChannelObservedQuality>>

    val vodVariantObservations: Flow<Map<Long, VodVariantObservation>>

    val globalVodTrackPreferences: Flow<VodTrackPreferences?>

    val lastActiveProviderId: Flow<Long?>

    val multiViewPerformanceMode: Flow<String?>

    fun getLastLiveCategoryId(providerId: Long): Flow<Long?>

    fun getAspectRatioForChannel(channelId: Long): Flow<String?>

    /** Where a show's intro ends (marked by the user in the player), in ms; null if not marked. */
    fun observeSeriesIntroEndMs(providerId: Long, seriesId: Long): Flow<Long?>

    suspend fun setSeriesIntroEndMs(providerId: Long, seriesId: Long, introEndMs: Long?)

    fun observeAudioVideoOffsetForChannel(channelId: Long): Flow<Int?>

    fun getMultiViewPreset(presetIndex: Int): Flow<List<Long>>

    suspend fun clearAudioVideoOffsetForChannel(channelId: Long)

    suspend fun recordLiveVariantObservation(
        rawChannelId: Long,
        observedQuality: LiveChannelObservedQuality
    )

    suspend fun recordVodVariantObservation(
        rawItemId: Long,
        observation: VodVariantObservation
    )

    fun getVodTrackPreferences(scope: VodTrackPreferenceScope): Flow<VodTrackPreferences?>

    suspend fun setGlobalVodTrackPreferences(preferences: VodTrackPreferences)

    suspend fun setVodTrackPreferences(
        scope: VodTrackPreferenceScope,
        preferences: VodTrackPreferences
    )

    suspend fun setPlayerMuted(muted: Boolean)

    suspend fun setAspectRatioForChannel(channelId: Long, ratio: String)

    suspend fun setAudioVideoOffsetForChannel(channelId: Long, offsetMs: Int)

    suspend fun setPreferredLiveVariant(
        providerId: Long,
        logicalGroupId: String,
        rawChannelId: Long
    )

    suspend fun setMultiViewPreset(presetIndex: Int, channelIds: List<Long>)

    suspend fun setMultiViewPerformanceMode(mode: String)
}

const val PLAYER_BRIGHTNESS_FULL = 100
const val PLAYER_BRIGHTNESS_MIN = 30

