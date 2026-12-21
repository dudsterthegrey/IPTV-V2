package com.streamvault.player.playback

import android.media.MediaFormat
import com.google.common.truth.Truth.assertThat
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VideoColorInfoAdapterFactoryTest {
    @Test
    fun `colour description keys are removed and everything else kept`() {
        val format = MediaFormat.createVideoFormat("video/avc", 1920, 1080).apply {
            setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709)
            setInteger(MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.COLOR_TRANSFER_SDR_VIDEO)
            setInteger(MediaFormat.KEY_COLOR_RANGE, MediaFormat.COLOR_RANGE_LIMITED)
        }

        stripVideoColorInfo(format)

        // Android 9 (the Fire TV Stick, and this test) has no removeKey: values become unspecified.
        for (key in listOf(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.KEY_COLOR_TRANSFER, MediaFormat.KEY_COLOR_RANGE)) {
            val gone = !format.containsKey(key) || format.getInteger(key) == COLOR_INFO_UNSPECIFIED
            assertThat(gone).isTrue()
        }
        assertThat(format.getInteger(MediaFormat.KEY_WIDTH)).isEqualTo(1920)
        assertThat(format.getString(MediaFormat.KEY_MIME)).isEqualTo("video/avc")
    }
}
