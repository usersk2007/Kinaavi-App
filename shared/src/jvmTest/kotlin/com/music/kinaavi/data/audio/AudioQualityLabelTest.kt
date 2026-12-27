package com.music.kinaavi.data.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioQualityLabelTest {

    @Test
    fun atmosSoftwareDecodeIsLabelledHonestly() {
        val label = AudioQualityLabel.label(
            AudioQualityLabel.Facts(codec = "eac3", isAtmosJoc = true, atmosSoftwareDecoded = true),
        )
        assertEquals("Dolby Atmos · software decode", label)
    }

    @Test
    fun nativeAtmosIsPlain() {
        val label = AudioQualityLabel.label(
            AudioQualityLabel.Facts(codec = "eac3", isAtmosJoc = true),
        )
        assertEquals("Dolby Atmos", label)
    }

    @Test
    fun flacHiResIsLosslessWithDepthAndRate() {
        val facts = AudioQualityLabel.Facts(codec = "flac", sampleRateHz = 96_000, bitDepth = 24)
        assertEquals("Lossless · FLAC 24-bit/96 kHz", AudioQualityLabel.label(facts))
        assertTrue(AudioQualityLabel.isBitExact(facts))
    }

    @Test
    fun aacIsNamedLossyNeverLossless() {
        val facts = AudioQualityLabel.Facts(codec = "aac", sampleRateHz = 44_100, bitrateKbps = 256)
        assertEquals("AAC 256 kbps", AudioQualityLabel.label(facts))
        assertFalse(AudioQualityLabel.isBitExact(facts))
    }

    @Test
    fun opusFromStreamingIsNotClaimedLossless() {
        val facts = AudioQualityLabel.Facts(codec = "opus", bitrateKbps = 160)
        assertEquals("Opus 160 kbps", AudioQualityLabel.label(facts))
    }
}
