package com.streamvault.feature.playback.player.overlay

import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.performClick
import com.google.common.truth.Truth.assertThat
import com.streamvault.feature.playback.player.FinishedCleanupPrompt
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w1920dp-h1080dp-xhdpi")
class PlayerFinishedCleanupDialogTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun `keep has focus first and delete runs the deletion`() {
        var deleted = 0
        var kept = 0
        compose.setContent {
            PlayerFinishedCleanupDialog(
                title = "The Odyssey",
                subtitleSizeLabel = "48 kB",
                downloadSizeLabel = "1.4 GB",
                onDelete = { deleted++ },
                onKeep = { kept++ }
            )
        }
        compose.waitForIdle()

        compose.onNode(hasText("Keep") and hasClickAction(), useUnmergedTree = false).assertIsFocused()
        compose.onNode(hasText("Subtitle file · 48 kB", substring = true)).assertExists()
        compose.onNode(hasText("Downloaded movie · 1.4 GB", substring = true)).assertExists()

        compose.onNode(hasText("Delete") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertThat(deleted).isEqualTo(1)
        assertThat(kept).isEqualTo(0)
    }

    @Test
    fun `prompt only appears when something is on the device`() {
        assertThat(FinishedCleanupPrompt(title = "x").hasFiles).isFalse()
        assertThat(FinishedCleanupPrompt(title = "x", subtitleDownloadId = "1").hasFiles).isTrue()
        assertThat(FinishedCleanupPrompt(title = "x", downloadIds = listOf("d")).hasFiles).isTrue()
    }
}
