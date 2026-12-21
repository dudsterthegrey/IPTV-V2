package com.streamvault.player.playback

import android.media.MediaFormat
import android.os.Build
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.mediacodec.MediaCodecAdapter

/**
 * Wraps the decoder factory so video decoders can be opened without the stream's colour
 * description. Android uses that description to convert decoded pictures for the screen; after
 * a Fire OS update some sticks show swapped colours (blue faces) with it, while players that do
 * not pass it look right. Off unless [ignoreColorInfo] says otherwise.
 */
@UnstableApi
internal class VideoColorInfoAdapterFactory(
    private val delegate: MediaCodecAdapter.Factory,
    private val ignoreColorInfo: () -> Boolean,
) : MediaCodecAdapter.Factory {
    override fun createAdapter(configuration: MediaCodecAdapter.Configuration): MediaCodecAdapter {
        if (ignoreColorInfo() && MimeTypes.isVideo(configuration.format.sampleMimeType)) {
            stripVideoColorInfo(configuration.mediaFormat)
        }
        return delegate.createAdapter(configuration)
    }
}

internal val VIDEO_COLOR_INFO_KEYS: List<String> = buildList {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
        add(MediaFormat.KEY_COLOR_STANDARD)
        add(MediaFormat.KEY_COLOR_TRANSFER)
        add(MediaFormat.KEY_COLOR_RANGE)
    }
}

/**
 * Leaves the colour description unspecified. MediaFormat.removeKey only exists from Android 10;
 * before that, 0 is the platform's "unspecified" value for standard, transfer and range.
 */
internal fun stripVideoColorInfo(mediaFormat: MediaFormat) {
    VIDEO_COLOR_INFO_KEYS.forEach { key ->
        if (!mediaFormat.containsKey(key)) return@forEach
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mediaFormat.removeKey(key)
        } else {
            mediaFormat.setInteger(key, COLOR_INFO_UNSPECIFIED)
        }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && mediaFormat.containsKey(MediaFormat.KEY_HDR_STATIC_INFO)) {
        mediaFormat.removeKey(MediaFormat.KEY_HDR_STATIC_INFO)
    }
}

internal const val COLOR_INFO_UNSPECIFIED = 0
