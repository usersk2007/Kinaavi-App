package com.music.kinaavi.playback.audio

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrecisionAudioSinkAtmosTest {

    @Test
    fun encodedDolbyFormatsBypassPrecisionDsp() {
        assertTrue(isImmersiveDolbyFormat("audio/eac3-joc", 6))
        assertTrue(isImmersiveDolbyFormat("audio/ac4", 6))
        assertTrue(isImmersiveDolbyFormat("audio/eac3", 6))
        assertTrue(isImmersiveDolbyFormat("AUDIO/EAC3-JOC", 2))
    }

    @Test
    fun decodedMultichannelPcmBypassesPrecisionDsp() {
        assertTrue(isImmersiveDolbyFormat("audio/raw", 6))
        assertTrue(isImmersiveDolbyFormat("audio/raw", 3))
    }

    @Test
    fun stereoAndMonoPcmKeepPrecisionPath() {
        assertFalse(isImmersiveDolbyFormat("audio/raw", 2))
        assertFalse(isImmersiveDolbyFormat("audio/raw", 1))
        assertFalse(isImmersiveDolbyFormat("audio/mp4a-latm", 2))
        assertFalse(isImmersiveDolbyFormat(null, 2))
    }
}
