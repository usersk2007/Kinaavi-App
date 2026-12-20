package com.music.kinaavi.playback.atmos

import com.music.kinaavi.data.sources.StreamFormat
import com.music.kinaavi.playback.atmos.TrackSelectionPolicy
import com.music.kinaavi.playback.atmos.TrackTier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackSelectionPolicyTest {

    private fun flac(bitDepth: Int = 24, rate: Int = 192_000) =
        StreamFormat(codec = "flac", bitDepth = bitDepth, sampleRateHz = rate)

    private fun alac() = StreamFormat(codec = "alac")

    private fun eac3Joc(kbps: Int = 768) = StreamFormat(codec = "eac3-joc", kbps = kbps)

    private fun ac4(kbps: Int = 768) = StreamFormat(codec = "ac4", kbps = kbps)

    private fun eac3(kbps: Int = 640) = StreamFormat(codec = "eac3", kbps = kbps)

    private fun mp3(kbps: Int = 320) = StreamFormat(codec = "mp3", kbps = kbps)

    private fun opus(kbps: Int = 160) = StreamFormat(codec = "opus", kbps = kbps)

    @Test
    fun atmosBeatsLosslessWhenSpatializerActive() {
        val best = TrackSelectionPolicy.selectBest(
            listOf(mp3(), flac(), eac3Joc()),
            spatializerActive = true,
        )
        assertNotNull(best)
        assertEquals("eac3-joc", best!!.codec)
    }

    @Test
    fun losslessBeatsAtmosWhenSpatializerInactive() {
        val best = TrackSelectionPolicy.selectBest(
            listOf(mp3(), flac(), eac3Joc()),
            spatializerActive = false,
        )
        assertNotNull(best)
        assertEquals("flac", best!!.codec)
    }

    @Test
    fun ac4IsRecognizedAsAtmos() {
        assertTrue(TrackSelectionPolicy.isAtmosCodec("ac4"))
        assertEquals(TrackTier.ATMOS, TrackSelectionPolicy.tierOf(ac4()))
    }

    @Test
    fun eac3IsRecognizedAsAtmosCapable() {
        assertTrue(TrackSelectionPolicy.isAtmosCapableCodec("eac3"))
        assertEquals(TrackTier.ATMOS_CAPABLE, TrackSelectionPolicy.tierOf(eac3()))
    }

    @Test
    fun flacIsRecognizedAsLossless() {
        assertTrue(TrackSelectionPolicy.isLosslessCodec("flac"))
        assertTrue(TrackSelectionPolicy.isLosslessCodec("alac"))
        assertEquals(TrackTier.LOSSLESS, TrackSelectionPolicy.tierOf(flac()))
        assertEquals(TrackTier.LOSSLESS, TrackSelectionPolicy.tierOf(alac()))
    }

    @Test
    fun mp3IsFallback() {
        assertEquals(TrackTier.FALLBACK, TrackSelectionPolicy.tierOf(mp3()))
        assertEquals(TrackTier.FALLBACK, TrackSelectionPolicy.tierOf(opus()))
    }

    @Test
    fun emptyFormatsReturnsNull() {
        assertNull(TrackSelectionPolicy.selectBest(emptyList(), spatializerActive = true))
        assertNull(TrackSelectionPolicy.selectBest(emptyList(), spatializerActive = false))
    }

    @Test
    fun higherKbpsWinsWithinSameTier() {
        val best = TrackSelectionPolicy.selectBest(
            listOf(
                StreamFormat(codec = "flac", bitDepth = 16, sampleRateHz = 44_100, kbps = 705),
                StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000, kbps = 4608),
            ),
            spatializerActive = false,
        )
        assertNotNull(best)
        assertEquals(24, best!!.bitDepth)
        assertEquals(192_000, best!!.sampleRateHz)
    }

    @Test
    fun atmosCapableFallsBackToLosslessWhenNoExactAtmos() {
        val best = TrackSelectionPolicy.selectBest(
            listOf(mp3(), flac(), eac3()),
            spatializerActive = true,
        )
        assertNotNull(best)
        assertEquals("eac3", best!!.codec)
    }

    @Test
    fun losslessNotPreferredSkipsToFallback() {
        val best = TrackSelectionPolicy.selectBest(
            listOf(flac(), mp3()),
            spatializerActive = false,
            losslessPreferred = false,
        )
        assertNotNull(best)
        assertEquals("mp3", best!!.codec)
    }

    @Test
    fun encodingConstantsMatchNativeIds() {
        assertEquals(0x10000, TrackSelectionPolicy.ENCODING_E_AC3_JOC)
        assertEquals(0x20000, TrackSelectionPolicy.ENCODING_AC4)
        assertEquals(0x10001, TrackSelectionPolicy.ENCODING_FLAC)
        assertEquals(0x10002, TrackSelectionPolicy.ENCODING_ALAC)
    }
}