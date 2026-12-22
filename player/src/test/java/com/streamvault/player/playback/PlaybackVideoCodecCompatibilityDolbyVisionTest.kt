package com.streamvault.player.playback

import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PlaybackVideoCodecCompatibilityDolbyVisionTest {
    private val requested = mutableListOf<String>()
    private val delegate = MediaCodecSelector { mime, _, _ -> requested += mime; mutableListOf<MediaCodecInfo>() }

    @Test
    fun `dolby vision decoders are hidden only while the setting is on`() {
        var ignore = true
        val selector = PlaybackVideoCodecCompatibility(delegate, false) { ignore }

        selector.getDecoderInfos(MimeTypes.VIDEO_DOLBY_VISION, false, false)
        selector.getDecoderInfos(MimeTypes.VIDEO_H265, false, false)
        assertThat(requested).containsExactly(MimeTypes.VIDEO_H265)

        ignore = false
        selector.getDecoderInfos(MimeTypes.VIDEO_DOLBY_VISION, false, false)
        assertThat(requested).containsExactly(MimeTypes.VIDEO_H265, MimeTypes.VIDEO_DOLBY_VISION).inOrder()
    }
}
