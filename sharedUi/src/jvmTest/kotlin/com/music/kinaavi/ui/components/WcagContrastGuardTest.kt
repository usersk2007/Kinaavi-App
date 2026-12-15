package com.music.kinaavi.ui.components

import androidx.compose.ui.graphics.Color
import com.music.kinaavi.data.contrast.WcagContrastMath
import org.junit.Assert.assertTrue
import org.junit.Test

class WcagContrastGuardTest {

    @Test
    fun guardClearsSevenToOneOverAnyArtworkColour() {
        val backgrounds = listOf(
            Color.White,
            Color.Black,
            Color(0xFFF5E6C8),
            Color(0xFF808080),
            Color(0xFF7B61FF),
            Color(0xFFFFC93C),
        )
        for (bg in backgrounds) {
            val bgLum = WcagContrast.relativeLuminance(bg)
            val guard = WcagContrast.guardFor(bg)
            val blended = WcagContrastMath.blendedLuminance(
                background = bgLum,
                scrimIsBlack = guard.scrimColor == Color.Black,
                alpha = guard.scrimAlpha,
            )
            val fgLum = WcagContrast.relativeLuminance(guard.foreground)
            val ratio = WcagContrastMath.contrastRatio(fgLum, blended)
            assertTrue("bg=$bg ratio=$ratio guard=$guard", ratio >= 6.99f)
            assertTrue("achieved=${guard.achievedRatio}", guard.achievedRatio >= 6.99f)
        }
    }

    @Test
    fun whiteArtworkUsesDarkInkWithWhiteScrim() {
        val guard = WcagContrast.guardFor(Color.White)
        assertTrue(guard.foreground != Color.White)
        assertTrue(guard.scrimColor == Color.White)
    }
}
