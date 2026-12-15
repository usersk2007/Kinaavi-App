package com.music.kinaavi.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StatusBarContrastTest {
    @Test
    fun darkTopBandUsesSubtleBaseScrim() {
        assertEquals(0.16f, topBandScrimAlpha(0f), 0.0001f)
        assertEquals(0.16f, topBandScrimAlpha(null), 0.0001f)
    }

    @Test
    fun lightTopBandUsesMaximumScrim() {
        assertEquals(0.90f, topBandScrimAlpha(1f), 0.0001f)
        assertEquals(0.90f, topBandScrimAlpha(2f), 0.0001f)
    }

    @Test
    fun mixedTopBandInterpolatesScrimInLinearLuminance() {
        val mixed = averageRelativeLuminance(
            intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFFFFFFF.toInt()),
        )

        assertEquals(0.5f, mixed, 0.0001f)
        assertEquals(0.80f, topBandScrimAlpha(mixed), 0.0001f)
    }

    @Test
    fun whiteStatusIconsClearSevenToOneAtEveryLuminance() {
        for (lum in listOf(0f, 0.1f, 0.25f, 0.5f, 0.75f, 1f)) {
            val alpha = topBandScrimAlpha(lum)
            val blended = lum * (1f - alpha)
            val ratio = (1f + 0.05f) / (blended + 0.05f)
            assertTrue("lum=$lum alpha=$alpha ratio=$ratio", ratio >= 6.99f)
        }
    }
}
