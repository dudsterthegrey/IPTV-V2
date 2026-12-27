package com.streamvault.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class AutoSurfacePolicyTest {

    @Test
    fun `fire tv stick 4k max uses surface view so colours are not swapped`() {
        assertThat(prefersTextureViewForAutoSurface(28, "Amazon", "mt8696")).isFalse()
        assertThat(prefersTextureViewForAutoSurface(28, "amazon", "MT8696")).isFalse()
    }

    @Test
    fun `other mediatek fire tvs up to android 9 keep texture view`() {
        assertThat(prefersTextureViewForAutoSurface(28, "Amazon", "mt8695")).isTrue()
        assertThat(prefersTextureViewForAutoSurface(25, "Amazon", "mt8127")).isTrue()
    }

    @Test
    fun `newer or other devices use surface view`() {
        assertThat(prefersTextureViewForAutoSurface(30, "Amazon", "mt8695")).isFalse()
        assertThat(prefersTextureViewForAutoSurface(28, "Amazon", "amlogic")).isFalse()
        assertThat(prefersTextureViewForAutoSurface(28, "onn", "mt8695")).isFalse()
    }

    @Test
    fun `android 7 and older use texture view`() {
        assertThat(prefersTextureViewForAutoSurface(25, "Sony", "bravia")).isTrue()
    }
}
