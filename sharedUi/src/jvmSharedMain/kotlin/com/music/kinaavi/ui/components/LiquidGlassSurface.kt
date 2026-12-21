package com.music.kinaavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint

object KinaaviLayout {
    val PAGE_GUTTER = 16.dp
    val BAR_GUTTER = 16.dp
    val SHELF_CARD_WIDTH = 150.dp
    val FLOATING_BAR_MAX_WIDTH = 440.dp
}

@Composable
fun LiquidGlassSurface(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 24.dp,
    tint: Color = Color.White.copy(alpha = 0.08f),
    blurIntensity: Float = 1f,
    paletteTint: Color? = null,
    depthShadow: Boolean = true,
    contentPadding: Dp = KinaaviLayout.PAGE_GUTTER,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(cornerRadius)
    val intensity = blurIntensity.coerceIn(0.25f, 2.5f)
    val effectiveTint = if (paletteTint != null) {
        lerp(tint, paletteTint.copy(alpha = 0.18f), 0.55f)
    } else {
        tint
    }

    Box(
        modifier = modifier
            .clip(shape)
            .optimizedHazeEffect(
                state = hazeState,
                style = HazeStyle(
                    blurRadius = (24f * intensity).dp,
                    tints = listOf(HazeTint(effectiveTint)),
                ),
            )
            .background(effectiveTint)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.38f),
                        Color.White.copy(alpha = 0.10f),
                        Color.White.copy(alpha = 0.03f),
                    ),
                ),
                shape = shape,
            ),
    ) {
        // Apple Music-style shine: a diagonal highlight gradient across the glass.
        Box(
            Modifier
                .matchParentSize()
                .drawBehind {
                    val width = size.width
                    val height = size.height
                    val shine = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        start = Offset(-width * 0.3f, -height * 0.3f),
                        end = Offset(width * 0.7f, height * 0.7f),
                    )
                    drawRect(brush = shine, size = size)
                },
        )
        if (depthShadow) {
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.10f),
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.14f),
                            ),
                        ),
                    ),
            )
            Box(Modifier.fillMaxSize().padding(contentPadding)) {
                content()
            }
        } else {
            Box(Modifier.fillMaxSize().padding(contentPadding)) {
                content()
            }
        }
    }
}
