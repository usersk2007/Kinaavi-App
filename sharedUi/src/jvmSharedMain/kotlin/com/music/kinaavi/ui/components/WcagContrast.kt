package com.music.kinaavi.ui.components

import androidx.compose.ui.graphics.Color
import com.music.kinaavi.data.contrast.WcagContrastMath

object WcagContrast {

    fun relativeLuminance(r: Float, g: Float, b: Float): Float =
        WcagContrastMath.relativeLuminance(r, g, b)

    fun relativeLuminance(color: Color): Float =
        WcagContrastMath.relativeLuminance(color.red, color.green, color.blue)

    fun contrastRatio(l1: Float, l2: Float): Float = WcagContrastMath.contrastRatio(l1, l2)

    fun highContrastForeground(bgLuminance: Float): Color =
        if (contrastRatio(1f, bgLuminance) >= contrastRatio(0f, bgLuminance)) Color.White else Color.Black

    data class Guard(
        val foreground: Color,
        val scrimColor: Color,
        val scrimAlpha: Float,
        val achievedRatio: Float,
    )

    fun guardFor(backgroundLuminance: Float, targetRatio: Float = 7f): Guard {
        val ink = Color(0xFF0B0F14)
        val result = WcagContrastMath.guardFor(
            backgroundLuminance = backgroundLuminance,
            darkForegroundLuminance = relativeLuminance(ink),
            targetRatio = targetRatio,
        )
        return Guard(
            foreground = if (result.useLightForeground) Color.White else ink,
            scrimColor = if (result.scrimIsBlack) Color.Black else Color.White,
            scrimAlpha = result.scrimAlpha,
            achievedRatio = result.achievedRatio,
        )
    }

    fun guardFor(background: Color, targetRatio: Float = 7f): Guard =
        guardFor(relativeLuminance(background), targetRatio)
}
