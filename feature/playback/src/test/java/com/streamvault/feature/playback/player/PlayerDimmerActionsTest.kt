package com.streamvault.feature.playback.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerDimmerActionsTest {
    @Test
    fun `off leaves the picture unchanged`() {
        assertThat(dimmerLayerAlpha(0)).isEqualTo(0f)
        assertThat(dimmedValue(1f, 0)).isEqualTo(1f)
        assertThat(dimmedValue(0f, 0)).isEqualTo(0f)
    }

    @Test
    fun `each level dims highlights more`() {
        val whites = PLAYER_DIMMER_LEVELS.map { dimmedValue(1f, it) }
        assertThat(whites).isInStrictOrder(Comparator.reverseOrder<Float>())
        assertThat(dimmedValue(1f, 4)).isLessThan(0.6f)
    }

    @Test
    fun `dark detail is kept rather than pushed into black`() {
        for (level in PLAYER_DIMMER_LEVELS.drop(1)) {
            // Blacks rise only slightly, and a dark tone stays at least as bright as it was.
            assertThat(dimmedValue(0f, level)).isLessThan(0.09f)
            assertThat(dimmedValue(0.1f, level)).isAtLeast(0.1f)
            // A plain black layer of the same strength would darken that dark tone instead.
            assertThat(0.1f * (1f - dimmerLayerAlpha(level))).isLessThan(0.1f)
        }
    }

    @Test
    fun `levels outside the range are clamped`() {
        assertThat(dimmerLayerAlpha(-3)).isEqualTo(0f)
        assertThat(dimmerLayerAlpha(99)).isEqualTo(dimmerLayerAlpha(4))
    }
}
