package com.streamvault.player

import android.os.Build

private const val LEGACY_TEXTURE_VIEW_MAX_SDK = Build.VERSION_CODES.N_MR1
private const val FIRE_TV_MEDIATEK_TEXTURE_VIEW_MAX_SDK = Build.VERSION_CODES.P

/**
 * MediaTek chips whose GPU swaps the two colour channels of decoded video, which turns skin blue
 * in a TextureView. A SurfaceView goes to the display hardware instead and looks right.
 * mt8696 is the Fire TV Stick 4K Max.
 */
private val SWAPPED_CHROMA_TEXTURE_HARDWARE = setOf("mt8696")

/** Whether the Auto video surface setting should draw through a TextureView on this device. */
internal fun prefersTextureViewForAutoSurface(
    sdkInt: Int,
    manufacturer: String,
    hardware: String
): Boolean {
    if (sdkInt <= LEGACY_TEXTURE_VIEW_MAX_SDK) return true
    return manufacturer.equals("Amazon", ignoreCase = true) &&
        hardware.startsWith("mt", ignoreCase = true) &&
        hardware.lowercase(java.util.Locale.ROOT) !in SWAPPED_CHROMA_TEXTURE_HARDWARE &&
        sdkInt <= FIRE_TV_MEDIATEK_TEXTURE_VIEW_MAX_SDK
}
