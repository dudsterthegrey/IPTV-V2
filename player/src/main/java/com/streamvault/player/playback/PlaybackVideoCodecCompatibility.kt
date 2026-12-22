package com.streamvault.player.playback

import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector

@UnstableApi
internal class PlaybackVideoCodecCompatibility(
    private val delegate: MediaCodecSelector,
    private val emulatorWorkaroundEligible: Boolean,
    /**
     * Hides Dolby Vision decoders when true. Media3 then plays Dolby Vision profiles that carry a
     * standard base layer (8 and 9) on the HEVC/AVC decoder. A Fire OS update made Dolby Vision
     * decoding on the Fire TV Stick 4K Max show blue faces.
     */
    private val ignoreDolbyVision: () -> Boolean = { false }
) : MediaCodecSelector {
    override fun getDecoderInfos(
        mimeType: String,
        requiresSecureDecoder: Boolean,
        requiresTunnelingDecoder: Boolean
    ): MutableList<MediaCodecInfo> = if (
        mimeType == androidx.media3.common.MimeTypes.VIDEO_DOLBY_VISION && ignoreDolbyVision()
    ) {
        mutableListOf()
    } else delegate.getDecoderInfos(
        mimeType, requiresSecureDecoder, requiresTunnelingDecoder
    ).map { info ->
        // Goldfish advertises seamless AVC adaptation but can retain the old output crop.
        // Keep Media3's renderer and let its nonseamless adaptation recreate the codec.
        if (emulatorWorkaroundEligible && mimeType == "video/avc" &&
            info.mimeType == "video/avc" && info.name == "c2.goldfish.h264.decoder" &&
            info.adaptive
        ) {
            MediaCodecInfo.newInstance(
                info.name, info.mimeType, info.codecMimeType, info.capabilities,
                info.hardwareAccelerated, info.softwareOnly, info.vendor,
                /* forceDisableAdaptive = */ true,
                /* forceSecure = */ info.secure
            )
        } else {
            info
        }
    }.toMutableList()
}
