package com.music.kinaavi.playback.atmos

import com.music.kinaavi.data.sources.StreamFormat
import com.music.kinaavi.data.sources.ForcedAtmosPolicy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AtmosEngineAndTrackSelectorTest {

    @Test
    fun eac3JocWithPassthroughRoutesBitPerfect() {
        val dec = TrackSelectionPolicy.decisionFor(
            format = StreamFormat(codec = "eac3-joc", kbps = 768),
            passthroughSupported = true,
            bitPerfectOutputReady = false,
        )
        assertEquals(AtmosRoute.BitPerfectPassthrough, dec.route)
        assertEquals(false, dec.spatialize)
        assertEquals(true, dec.bitPerfect)
        assertEquals("Dolby Atmos", dec.badge.label)
    }

    @Test
    fun eac3JocWithoutPassthroughUsesHrtfBinaural() {
        val dec = TrackSelectionPolicy.decisionFor(
            format = StreamFormat(codec = "eac3-joc", kbps = 768),
            passthroughSupported = false,
            bitPerfectOutputReady = false,
        )
        assertEquals(AtmosRoute.HrtfBinaural, dec.route)
        assertEquals(true, dec.spatialize)
        assertEquals(false, dec.bitPerfect)
    }

    @Test
    fun ac4IsDolbyAtmosAndRoutesHrtfWithoutHardware() {
        val dec = TrackSelectionPolicy.decisionFor(
            format = StreamFormat(codec = "ac4", kbps = 768),
            passthroughSupported = false,
            bitPerfectOutputReady = false,
        )
        assertEquals(AtmosRoute.HrtfBinaural, dec.route)
        assertTrue(dec.badge.label.contains("Atmos"))
    }

    @Test
    fun flacBitPerfectReadyRoutesPassthrough() {
        val dec = TrackSelectionPolicy.decisionFor(
            format = StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000),
            passthroughSupported = false,
            bitPerfectOutputReady = true,
        )
        assertEquals(AtmosRoute.BitPerfectPassthrough, dec.route)
        assertEquals(true, dec.bitPerfect)
        assertTrue(dec.badge.label.contains("24-bit"))
        assertTrue(dec.badge.label.contains("192 kHz"))
    }

    @Test
    fun flacWithoutBitPerfectFallsToStandardDecode() {
        val dec = TrackSelectionPolicy.decisionFor(
            format = StreamFormat(codec = "flac", bitDepth = 16, sampleRateHz = 44_100),
            passthroughSupported = false,
            bitPerfectOutputReady = false,
        )
        assertEquals(AtmosRoute.StandardDecode, dec.route)
    }

    @Test
    fun atmosOutranksLosslessInPickBest() {
        val best = ForcedAtmosPolicy.pickBest(
            listOf(
                StreamFormat(codec = "mp3", kbps = 320),
                StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000),
                StreamFormat(codec = "eac3-joc", kbps = 768),
            ),
        )
        assertEquals("eac3-joc", best?.codec)
    }

    @Test
    fun hrtfBinauralDisabledPassesThrough() {
        val engine = TrackSelectionPolicy.HrtfBinaural.create(48000, 2)
        engine.enabled = false
        val out = engine.process(0.3f, -0.2f)
        assertTrue(out.contentEquals(floatArrayOf(0.3f, -0.2f)))
    }

    @Test
    fun hrtfBinauralEnabledChangesOutputAfterDelayWrap() {
        val engine = TrackSelectionPolicy.HrtfBinaural.create(8000, 2)
        engine.enabled = true
        var first: FloatArray? = null
        var changed = false
        repeat(40) {
            val out = engine.process(1.0f, 0.0f)
            if (first == null) first = out
            else if (!out.contentEquals(first!!)) changed = true
        }
        assertNotNull(first)
        assertTrue("delayed render should change once the delay buffer wraps", changed)
    }

    @Test
    fun hrtfBinauralResetClearsDelay() {
        val engine = TrackSelectionPolicy.HrtfBinaural.create(48000, 2)
        engine.enabled = true
        engine.process(1.0f, 0.0f)
        engine.reset()
        val after = engine.process(1.0f, 0.0f)
        assertNotNull(after)
        assertEquals(2, after.size)
    }

    @Test
    fun trackSelectorMapsEncodings() {
        val eac3 = AtmosTrackSelector.select(StreamFormat(codec = "eac3-joc"), deviceSupportsAtmos = true, bitPerfectReady = false)
        assertEquals(TrackDecision.AcceptAtmos, eac3.decision)
        assertEquals(TrackSelectionPolicy.ENCODING_E_AC3_JOC, eac3.encoding)
        assertEquals(false, eac3.spatialize)
        assertEquals(true, eac3.bitPerfect)

        val ac4 = AtmosTrackSelector.select(StreamFormat(codec = "ac4"), deviceSupportsAtmos = true, bitPerfectReady = false)
        assertEquals(TrackSelectionPolicy.ENCODING_AC4, ac4.encoding)

        val flac = AtmosTrackSelector.select(StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000), deviceSupportsAtmos = false, bitPerfectReady = true)
        assertEquals(TrackDecision.AcceptLossless, flac.decision)
        assertEquals(TrackSelectionPolicy.ENCODING_FLAC, flac.encoding)
        assertEquals(true, flac.bitPerfect)

        val mp3 = AtmosTrackSelector.select(StreamFormat(codec = "mp3", kbps = 320), deviceSupportsAtmos = false, bitPerfectReady = false)
        assertEquals(TrackDecision.AcceptStandard, mp3.decision)
    }

    @Test
    fun trackSelectorDeclinesAtmosWithoutDeviceCodec() {
        assertTrue(AtmosTrackSelector.declineIfUnsupported(StreamFormat(codec = "eac3-joc"), deviceSupportsCodec = false))
        assertFalse(AtmosTrackSelector.declineIfUnsupported(StreamFormat(codec = "eac3-joc"), deviceSupportsCodec = true))
        assertFalse(AtmosTrackSelector.declineIfUnsupported(StreamFormat(codec = "mp3"), deviceSupportsCodec = false))
    }

    @Test
    fun encodingConstantsMatchNativeIds() {
        assertEquals(0x10000, TrackSelectionPolicy.ENCODING_E_AC3_JOC)
        assertEquals(0x20000, TrackSelectionPolicy.ENCODING_AC4)
        assertEquals(0x10001, TrackSelectionPolicy.ENCODING_FLAC)
        assertEquals(0x10002, TrackSelectionPolicy.ENCODING_ALAC)
        assertNotNull(TrackSelectionPolicy.HrtfBinaural.create(44100, 2))
    }
}

