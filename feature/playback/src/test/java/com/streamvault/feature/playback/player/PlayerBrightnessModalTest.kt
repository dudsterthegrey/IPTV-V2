package com.streamvault.feature.playback.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerBrightnessModalTest {
    @Test
    fun `brightness dialog closes like the speed dialog but shows its own list`() {
        val state = PlayerModalState().open(PlayerModal.BrightnessSelection)

        assertThat(state.showBrightnessSelection).isTrue()
        // Shares Back and key handling with the speed list.
        assertThat(state.showSpeedSelection).isTrue()
        assertThat(state.showSpeedDialog).isFalse()
        assertThat(state.dismiss().showBrightnessSelection).isFalse()
    }

    @Test
    fun `speed dialog does not show the brightness list`() {
        val state = PlayerModalState().open(PlayerModal.SpeedSelection)

        assertThat(state.showSpeedDialog).isTrue()
        assertThat(state.showBrightnessSelection).isFalse()
    }

    @Test
    fun `levels run from normal down to the minimum`() {
        assertThat(PLAYER_BRIGHTNESS_LEVELS.first()).isEqualTo(com.streamvault.domain.settings.PLAYER_BRIGHTNESS_FULL)
        assertThat(PLAYER_BRIGHTNESS_LEVELS.last()).isEqualTo(com.streamvault.domain.settings.PLAYER_BRIGHTNESS_MIN)
    }
}
