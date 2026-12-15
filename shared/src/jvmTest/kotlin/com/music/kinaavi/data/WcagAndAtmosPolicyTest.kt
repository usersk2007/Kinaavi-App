package com.music.kinaavi.data

import com.music.kinaavi.data.contrast.WcagContrastMath
import com.music.kinaavi.data.sources.AtmosRouting
import com.music.kinaavi.data.sources.ForcedAtmosPolicy
import com.music.kinaavi.data.sources.StreamFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WcagAndAtmosPolicyTest {

    @Test
    fun guardGuaranteesSevenToOneOverWhiteArtwork() {
        val guard = WcagContrastMath.guardFor(1f)
        assertTrue("white art ratio=${guard.achievedRatio}", guard.achievedRatio >= 7f)
        assertTrue(!guard.useLightForeground)
    }

    @Test
    fun guardGuaranteesSevenToOneOverMidAndDarkArtwork() {
        for (lum in listOf(0f, 0.05f, 0.18f, 0.35f, 0.5f, 0.75f, 1f)) {
            val guard = WcagContrastMath.guardFor(lum)
            assertTrue("lum=$lum ratio=${guard.achievedRatio}", guard.achievedRatio >= 6.99f)
        }
    }

    @Test
    fun whiteLuminanceIsOneAndBlackIsZero() {
        assertEquals(1f, WcagContrastMath.relativeLuminance(0xFFFFFFFF.toInt()), 0.001f)
        assertEquals(0f, WcagContrastMath.relativeLuminance(0xFF000000.toInt()), 0.001f)
    }

    @Test
    fun atmosRoutesToPassthroughOnlyWhenSupported() {
        val atmos = StreamFormat(codec = "eac3-joc", kbps = 768)
        assertEquals(
            AtmosRouting.HARDWARE_PASSTHROUGH,
            ForcedAtmosPolicy.routingFor(atmos, passthroughSupported = true, bitPerfectOutputReady = false),
        )
        assertEquals(
            AtmosRouting.SOFTWARE_SPATIAL_DECODE,
            ForcedAtmosPolicy.routingFor(atmos, passthroughSupported = false, bitPerfectOutputReady = false),
        )
    }

    @Test
    fun ac4IsDolbyAtmosAndLosslessRoutesBitPerfect() {
        assertTrue(StreamFormat(codec = "ac4").isDolbyAtmos)
        assertTrue(StreamFormat(codec = "eac3").isAtmosCapable)
        val flac = StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000)
        assertEquals(
            AtmosRouting.BIT_PERFECT_LOSSLESS,
            ForcedAtmosPolicy.routingFor(flac, passthroughSupported = false, bitPerfectOutputReady = true),
        )
        val badge = ForcedAtmosPolicy.badgeFor(flac)
        assertTrue(badge.label.contains("24-bit"))
        assertTrue(badge.label.contains("192 kHz"))
        assertTrue(badge.isLossless)
    }

    @Test
    fun atmosAlwaysOutranksLosslessAndLossy() {
        val best = ForcedAtmosPolicy.pickBest(
            listOf(
                StreamFormat(codec = "mp3", kbps = 320),
                StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000),
                StreamFormat(codec = "eac3-joc", kbps = 768),
            ),
        )
        assertEquals("eac3-joc", best?.codec)
        val sorted = ForcedAtmosPolicy.sortedForPlayback(
            listOf(
                StreamFormat(codec = "opus", kbps = 160),
                StreamFormat(codec = "flac", bitDepth = 16, sampleRateHz = 44_100),
                StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 96_000),
            ),
        )
        assertEquals(24, sorted.first().bitDepth)
    }
}
