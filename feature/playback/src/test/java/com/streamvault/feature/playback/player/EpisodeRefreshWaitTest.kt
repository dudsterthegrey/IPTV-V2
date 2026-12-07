package com.streamvault.feature.playback.player

import com.google.common.truth.Truth.assertThat
import com.streamvault.domain.model.ProviderType
import org.junit.Test

class EpisodeRefreshWaitTest {
    @Test
    fun `continue watching episode already in the library starts without waiting`() {
        assertThat(
            shouldAwaitEpisodeRefreshBeforePlayback(
                providerType = ProviderType.XTREAM_CODES,
                isInternalStreamUrl = true,
                episodeFromLoadedSeries = false,
                episodeInLocalLibrary = true
            )
        ).isFalse()
    }

    @Test
    fun `episode the library does not hold yet still waits for the refresh`() {
        assertThat(
            shouldAwaitEpisodeRefreshBeforePlayback(
                providerType = ProviderType.XTREAM_CODES,
                isInternalStreamUrl = true,
                episodeFromLoadedSeries = false,
                episodeInLocalLibrary = false
            )
        ).isTrue()
    }

    @Test
    fun `stalker episodes always refresh because their links expire`() {
        assertThat(
            shouldAwaitEpisodeRefreshBeforePlayback(
                providerType = ProviderType.STALKER_PORTAL,
                isInternalStreamUrl = true,
                episodeFromLoadedSeries = true,
                episodeInLocalLibrary = true
            )
        ).isTrue()
    }

    @Test
    fun `waits are capped`() {
        assertThat(SERIES_REFRESH_PLAYBACK_WAIT_MS).isAtMost(10_000L)
        assertThat(PLAYBACK_PROBE_TIMEOUT_SECONDS).isAtMost(6L)
    }
}
