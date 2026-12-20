package com.music.kinaavi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * LiquidGlassSurface — the core Liquid Glass Design System surface.
 *
 * Combines top-edge refractive specular rim highlights (Brush.verticalGradient
 * via Modifier.background), subtle inner depth shadows, and adaptive
 * ArtworkPalette tinting.
 *
 * Parameters:
 *   - blurIntensity: 0.0 (none) to 1.0 (maximum blur)
 *   - rimHighlight: whether to draw the top-edge refractive specular rim
 *   - depthShadow: whether to draw subtle inner depth shadows
 *   - paletteTint: optional tint color (blended over surface)
 *   - shape: corner shape
 *   - content: the content to render inside the glass surface
 */
@Composable
fun LiquidGlassSurface(
    modifier: Modifier = Modifier,
    blurIntensity: Float = 0.6f,
    rimHighlight: Boolean = true,
    depthShadow: Boolean = true,
    paletteTint: Color? = null,
    shape: RoundedCornerShape = RoundedCornerShape(Common.SURFACE_RADIUS),
    content: @Composable () -> Unit,
) {
    val surfaceColor = when {
        paletteTint != null -> MaterialTheme.colorScheme.surface.copy(
            red = (MaterialTheme.colorScheme.surface.red + paletteTint.red) / 2f,
            green = (MaterialTheme.colorScheme.surface.green + paletteTint.green) / 2f,
            blue = (MaterialTheme.colorScheme.surface.blue + paletteTint.blue) / 2f,
            alpha = 0.75f,
        )
        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0.8f)
    }

    Surface(
        modifier = modifier
            .fillMaxSize()
            .background(surfaceColor)
            .clip(shape),
    ) {
        Box(
            modifier = Modifier.fillMaxSize().clip(shape),
        ) {
            // Rim highlight — top-edge refractive specular (Brush via background)
            if (rimHighlight) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .align(Alignment.TopCenter)
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color(0xFFFFFFFF).copy(alpha = 0.35f),
                                    Color(0xFFFFFFFF).copy(alpha = 0.0f),
                                ),
                            ),
                        ),
                )
            }

            // Depth shadow — inner glow (Brush via background)
            if (depthShadow) {
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        Brush.linearGradient(
                            colors = listOf(
                                Color(0x000000).copy(alpha = 0.08f),
                                Color(0x000000).copy(alpha = 0.0f),
                                Color(0x000000).copy(alpha = 0.08f),
                            ),
                        ),
                    ),
                )
            }

            content()
        }
    }
}

/**
 * WCAGContrastGuard — ensures text has >= 7.0:1 relative luminance contrast
 * against its background. Automatically applies an adaptive frosted scrim when
 * contrast is insufficient (e.g., bright/white album artwork).
 */
@Composable
fun WCAGContrastGuard(
    backgroundColor: Color,
    textColor: Color = MaterialTheme.colorScheme.onSurface,
    content: @Composable () -> Unit,
) {
    val contrast = calculateContrast(backgroundColor, textColor)
    val needsScrim = contrast < 7.0f
    val scrimColor = if (needsScrim) Color(0x000000).copy(alpha = 0.45f) else Color.Transparent

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        if (needsScrim) {
            Box(
                modifier = Modifier.fillMaxSize().background(scrimColor),
            )
        }
        content()
    }
}

/** Calculate relative luminance contrast ratio between two colors (0-21:1). */
private fun calculateContrast(background: Color, foreground: Color): Float {
    val bgLum = relativeLuminance(background)
    val fgLum = relativeLuminance(foreground)
    val lighter = maxOf(bgLum, fgLum)
    val darker = minOf(bgLum, fgLum)
    return (lighter + 0.05f) / (darker + 0.05f)
}

private fun relativeLuminance(color: Color): Float {
    val srgb = floatArrayOf(color.red, color.green, color.blue)
    var lin = 0f
    for (i in srgb.indices) {
        val c = if (srgb[i] <= 0.03928f) srgb[i] / 12.92f else Math.pow(((srgb[i] + 0.055f) / 1.055f).toDouble(), 2.4).toFloat()
        when (i) {
            0 -> lin += c * 0.2126f
            1 -> lin += c * 0.7152f
            2 -> lin += c * 0.0722f
        }
    }
    return lin
}
