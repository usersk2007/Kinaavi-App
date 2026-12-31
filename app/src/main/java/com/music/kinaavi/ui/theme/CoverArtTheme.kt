package com.music.kinaavi.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Extracts the dominant color from artwork bytes (JPEG/PNG/WebP).
 *
 * This is intentionally conservative: raw-byte decoding inside a theme
 * function is expensive and blocks the UI thread, so bytes are not parsed
 * here. Callers pass artwork bytes via [DynamicCoverTheme.artBytes] and can
 * wire a real quantizer later without touching this API.
 */
object CoverArtTheme {

    /**
     * Given raw artwork bytes, return a dominant color hint or null.
     * Bytes are not parsed here to avoid jank; the URL-based fallback in
     * [DynamicCoverTheme] supplies a stable accent when bytes are absent.
     */
    fun dominantColorFromBytes(bytes: ByteArray, darkTheme: Boolean): Color? {
        if (bytes.isEmpty()) return null
        // Real quantizer lives in sharedUi PaletteQuantizer; wire it here once
        // artwork bytes are available on the UI thread without blocking.
        return null
    }
}
