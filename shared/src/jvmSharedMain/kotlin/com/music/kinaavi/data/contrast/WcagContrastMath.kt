package com.music.kinaavi.data.contrast

object WcagContrastMath {

    const val TARGET_RATIO = 7f

    fun relativeLuminance(r: Float, g: Float, b: Float): Float {
        fun channel(c: Float): Float {
            val v = c.coerceIn(0f, 1f)
            return if (v <= 0.04045f) v / 12.92f else Math.pow(((v + 0.055) / 1.055).toDouble(), 2.4).toFloat()
        }
        return 0.2126f * channel(r) + 0.7152f * channel(g) + 0.0722f * channel(b)
    }

    fun relativeLuminance(argb: Int): Float = relativeLuminance(
        ((argb shr 16) and 0xFF) / 255f,
        ((argb shr 8) and 0xFF) / 255f,
        (argb and 0xFF) / 255f,
    )

    fun contrastRatio(luminanceA: Float, luminanceB: Float): Float {
        val hi = maxOf(luminanceA, luminanceB).coerceIn(0f, 1f)
        val lo = minOf(luminanceA, luminanceB).coerceIn(0f, 1f)
        return (hi + 0.05f) / (lo + 0.05f)
    }

    fun blendedLuminance(background: Float, scrimIsBlack: Boolean, alpha: Float): Float {
        val bg = background.coerceIn(0f, 1f)
        val a = alpha.coerceIn(0f, 1f)
        return if (scrimIsBlack) bg * (1f - a) else bg + (1f - bg) * a
    }

    fun minScrimAlpha(
        backgroundLuminance: Float,
        foregroundLuminance: Float,
        scrimIsBlack: Boolean,
        targetRatio: Float = TARGET_RATIO,
    ): Float {
        val bg = backgroundLuminance.coerceIn(0f, 1f)
        val fg = foregroundLuminance.coerceIn(0f, 1f)
        if (contrastRatio(fg, bg) >= targetRatio) return 0f
        val alpha = if (scrimIsBlack) {
            val required = (fg + 0.05f) / targetRatio - 0.05f
            if (bg <= 0f) 1f else 1f - required.coerceAtLeast(0f) / bg
        } else {
            val required = targetRatio * (fg + 0.05f) - 0.05f
            if (bg >= 1f) 0f else (required.coerceAtMost(1f) - bg) / (1f - bg)
        }
        return alpha.coerceIn(0f, 0.95f)
    }

    data class ContrastGuard(
        val useLightForeground: Boolean,
        val scrimIsBlack: Boolean,
        val scrimAlpha: Float,
        val effectiveBackgroundLuminance: Float,
        val achievedRatio: Float,
    )

    fun guardFor(
        backgroundLuminance: Float,
        darkForegroundLuminance: Float = 0f,
        targetRatio: Float = TARGET_RATIO,
    ): ContrastGuard {
        val bg = backgroundLuminance.coerceIn(0f, 1f)
        val dark = darkForegroundLuminance.coerceIn(0f, 1f)
        val lightRatio = contrastRatio(1f, bg)
        val darkRatio = contrastRatio(bg, dark)
        val useLight = lightRatio >= darkRatio
        val fg = if (useLight) 1f else dark
        val scrimIsBlack = useLight
        val alpha = minScrimAlpha(bg, fg, scrimIsBlack, targetRatio)
        val effective = blendedLuminance(bg, scrimIsBlack, alpha)
        return ContrastGuard(
            useLightForeground = useLight,
            scrimIsBlack = scrimIsBlack,
            scrimAlpha = alpha,
            effectiveBackgroundLuminance = effective,
            achievedRatio = contrastRatio(fg, effective),
        )
    }
}
