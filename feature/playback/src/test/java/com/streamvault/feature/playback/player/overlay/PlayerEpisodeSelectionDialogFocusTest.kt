package com.streamvault.feature.playback.player.overlay

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasAnyDescendant
import com.google.common.truth.Truth.assertThat
import com.streamvault.domain.model.Episode
import com.streamvault.domain.model.Season
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1920dp-h1080dp-xhdpi")
class PlayerEpisodeSelectionDialogFocusTest {
    @get:Rule
    val compose = createComposeRule()

    private fun season(number: Int, count: Int, idBase: Long = 0L) = Season(
        seasonNumber = number,
        episodes = (1..count).map { e ->
            Episode(id = idBase + number * 100L + e, title = "Episode title $number-$e", episodeNumber = e, seasonNumber = number)
        }
    )

    @Test
    fun `menu opened on a late episode puts focus on that episode`() {
        val seasons = listOf(season(1, 22), season(2, 22))
        compose.setContent {
            PlayerEpisodeSelectionDialog(
                visible = true,
                seriesTitle = "New Girl",
                seasons = seasons,
                currentEpisodeId = 215L,
                currentSeasonNumber = 2,
                onDismiss = {},
                onSelectEpisode = {}
            )
        }
        compose.waitForIdle()

        val focused = compose.onAllNodes(isFocused(), useUnmergedTree = true).fetchSemanticsNodes()
        assertThat(focused).isNotEmpty()
        val focusedOnEpisode15 = compose.onAllNodes(
            isFocused() and hasAnyDescendant(hasText("Episode title 2-15", substring = true)),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        assertThat(focusedOnEpisode15).isNotEmpty()
    }

    @Test
    fun `a series reload while the menu is open does not replace its list`() {
        val seasonsState = mutableStateOf(listOf(season(1, 10)))
        compose.setContent {
            PlayerEpisodeSelectionDialog(
                visible = true,
                seriesTitle = "New Girl",
                seasons = seasonsState.value,
                currentEpisodeId = 105L,
                currentSeasonNumber = 1,
                onDismiss = {},
                onSelectEpisode = {}
            )
        }
        compose.waitForIdle()

        // The background refresh replaces the episodes with new rows and ids.
        seasonsState.value = listOf(season(1, 10, idBase = 5_000L))
        compose.waitForIdle()

        val focused = compose.onAllNodes(
            isFocused() and hasAnyDescendant(hasText("Episode title 1-5", substring = true)),
            useUnmergedTree = true
        ).fetchSemanticsNodes()
        assertThat(focused).isNotEmpty()
    }
}
