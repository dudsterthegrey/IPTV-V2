package com.streamvault.feature.playback.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerVolumeActionsTest {
    @Test
    fun `app volume moves in steps of ten and stays within 0 to 100`() {
        assertThat(nextAppVolumePercent(70, up = true)).isEqualTo(80)
        assertThat(nextAppVolumePercent(70, up = false)).isEqualTo(60)
        assertThat(nextAppVolumePercent(75, up = true)).isEqualTo(80)
        assertThat(nextAppVolumePercent(75, up = false)).isEqualTo(70)
        assertThat(nextAppVolumePercent(100, up = true)).isEqualTo(100)
        assertThat(nextAppVolumePercent(0, up = false)).isEqualTo(0)
    }

    @Test
    fun `from 10 down the volume moves one percent at a time`() {
        assertThat(nextAppVolumePercent(20, up = false)).isEqualTo(10)
        assertThat(nextAppVolumePercent(10, up = false)).isEqualTo(9)
        assertThat(nextAppVolumePercent(9, up = false)).isEqualTo(8)
        assertThat(nextAppVolumePercent(1, up = false)).isEqualTo(0)
        assertThat(nextAppVolumePercent(0, up = true)).isEqualTo(1)
        assertThat(nextAppVolumePercent(9, up = true)).isEqualTo(10)
        assertThat(nextAppVolumePercent(10, up = true)).isEqualTo(20)
    }

    @Test
    fun `boost steps go up to the last step and back down to off`() {
        assertThat(nextVolumeBoostDb(0)).isEqualTo(3)
        assertThat(nextVolumeBoostDb(6)).isEqualTo(10)
        assertThat(nextVolumeBoostDb(10)).isNull()
        assertThat(previousVolumeBoostDb(10)).isEqualTo(6)
        assertThat(previousVolumeBoostDb(3)).isEqualTo(0)
    }

    @Test
    fun `top and bottom account for boost`() {
        assertThat(PlayerVolumeState(percent = 100, boostDb = 10).atTop).isTrue()
        assertThat(PlayerVolumeState(percent = 100, boostDb = 0).atTop).isFalse()
        assertThat(PlayerVolumeState(percent = 0, boostDb = 0).atBottom).isTrue()
        assertThat(PlayerVolumeState(percent = 0, boostDb = 3).atBottom).isFalse()
    }
}
