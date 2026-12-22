package com.streamvault.feature.playback.player

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlayerStreamOptionsTest {
    @Test
    fun `title key ignores provider tags quality words years and brackets`() {
        val keys = listOf(
            "EN - The Odyssey (2026)",
            "4K-EN - The Odyssey 2026 HEVC",
            "|EN| The Odyssey [1080p]",
            "The Odyssey (2026) Dolby Vision",
        ).map(::streamTitleKey)
        assertThat(keys.toSet()).containsExactly("the odyssey")
        assertThat(streamTitleKey("Odyssey 5")).isNotEqualTo(streamTitleKey("The Odyssey"))
    }

    @Test
    fun `quality and codec come from the provider name`() {
        assertThat(streamQualityHeight("The Odyssey 4K HEVC")).isEqualTo(2160)
        assertThat(streamQualityHeight("The Odyssey FHD")).isEqualTo(1080)
        assertThat(streamQualityHeight("The Odyssey")).isNull()
        assertThat(streamCodecLabel("The Odyssey 2160p x265 DV")).isEqualTo("HEVC · Dolby Vision")
        assertThat(streamCodecLabel("The Odyssey 1080p H.264")).isEqualTo("H.264")
        assertThat(streamQualityLabel(2160)).isEqualTo("4K")
        assertThat(streamQualityLabel(720)).isEqualTo("720p")
    }

    @Test
    fun `years within one are the same release`() {
        assertThat(streamYearsCompatible(2026, 2025)).isTrue()
        assertThat(streamYearsCompatible(2026, 1997)).isFalse()
        assertThat(streamYearsCompatible(null, 1997)).isTrue()
        assertThat(streamYear("Dune (2021) 4K")).isEqualTo(2021)
    }

    private fun option(key: String, height: Int?, codec: String? = null, current: Boolean = false, failed: Boolean = false, index: Int) =
        PlayerStreamOption(key, key, height, codec, null, 0, current, failed, false, index)

    @Test
    fun `quality order puts best first and h264 before hevc at the same height`() {
        val options = listOf(
            option("sd", 576, index = 0),
            option("uhd-hevc", 2160, "HEVC", index = 1),
            option("uhd-avc", 2160, "H.264", index = 2),
        )
        assertThat(orderedStreamOptions(options, PlayerStreamSort.QUALITY).map { it.key })
            .containsExactly("uhd-avc", "uhd-hevc", "sd").inOrder()
        assertThat(orderedStreamOptions(options, PlayerStreamSort.LIBRARY).map { it.key })
            .containsExactly("sd", "uhd-hevc", "uhd-avc").inOrder()
    }

    @Test
    fun `next stream skips failed copies and wraps around`() {
        val ordered = listOf(
            option("a", 2160, index = 0),
            option("b", 1080, current = true, index = 1),
            option("c", 720, failed = true, index = 2),
        )
        assertThat(nextStreamOption(ordered)?.key).isEqualTo("a")
        assertThat(nextStreamOption(listOf(option("only", 1080, current = true, index = 0)))).isNull()
    }
}
