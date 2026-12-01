package com.lastwave.app.playback

import androidx.media3.common.MimeTypes
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FfmpegCompatTest {

    @Test
    fun `isAtmosCapable succeeds via bundled ffmpeg even without platform Atmos HAL`() {
        assertTrue(FfmpegCompat.isAtmosCapable(hasPlatformAtmos = false, ffmpegEac3 = true))
        assertTrue(FfmpegCompat.isAtmosCapable(hasPlatformAtmos = true, ffmpegEac3 = false))
        assertFalse(FfmpegCompat.isAtmosCapable(hasPlatformAtmos = false, ffmpegEac3 = false))
    }

    @Test
    fun `eac3-joc bypasses unreliable platform spatial renderer when ffmpeg eac3 is present`() {
        assertFalse(
            FfmpegCompat.shouldUsePlatformSpatialRenderer(
                mime = MimeTypes.AUDIO_E_AC3_JOC,
                hasPlatformAtmos = false,
                ffmpegEac3 = true,
            ),
        )
        assertTrue(
            FfmpegCompat.shouldUsePlatformSpatialRenderer(
                mime = MimeTypes.AUDIO_E_AC3_JOC,
                hasPlatformAtmos = true,
                ffmpegEac3 = false,
            ),
        )
    }

    @Test
    fun `standard stereo mimes do not claim the spatial platform renderer`() {
        assertFalse(
            FfmpegCompat.shouldUsePlatformSpatialRenderer(
                mime = MimeTypes.AUDIO_AAC,
                hasPlatformAtmos = false,
                ffmpegEac3 = true,
            ),
        )
        assertFalse(
            FfmpegCompat.shouldUsePlatformSpatialRenderer(
                mime = MimeTypes.AUDIO_FLAC,
                hasPlatformAtmos = false,
                ffmpegEac3 = true,
            ),
        )
    }
}
