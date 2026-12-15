package com.music.kinaavi.ui.components

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.kinaavi.data.settings.AppSettings
import dev.chrisbanes.haze.ExperimentalHazeApi
import dev.chrisbanes.haze.HazeInputScale
import dev.chrisbanes.haze.HazeProgressive
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect

/** The blur along the very bottom edge, where it is at its strongest. */
private val BLUR_MAX = 24.dp

/** Where up the strip the fade begins handing over to the page beneath. */
private const val HEAD_FADE_START = 0.55f

/** Enough stops that the eased fade does not band across a near-flat colour. */
private const val HEAD_FADE_STOPS = 8

/** The strip's opacity: none at its head, eased in to whole at its foot. */
private val HeadFade = Brush.verticalGradient(
    colorStops = Array(HEAD_FADE_STOPS + 1) { i ->
        val t = i / HEAD_FADE_STOPS.toFloat()
        val at = HEAD_FADE_START * t
        at to Color.Black.copy(alpha = EaseInOut.transform(t))
    },
)

/**
 * Apple's scroll edge at the foot of the screen, as on Apple Music's tab
 * bar: whatever scrolls under the mini player and tab pill is blurred,
 * hardest along the bottom edge and easing out to none above the bars.
 *
 * The mirror image of [TopFadeBlur] — same third-resolution sampling, same
 * eased ramp — so top and bottom frost over at the same weight. When
 * progressive blur is off (or dynamic blur is reduced) this falls back to
 * the flat [BottomFadeScrim], which costs nothing to leave in.
 *
 * [pageColor] is what shows where the blur has nothing to sample: past the
 * bottom of the screen.
 */
@OptIn(ExperimentalHazeApi::class)
@Composable
fun BottomFadeBlur(
    hazeState: HazeState,
    modifier: Modifier = Modifier,
    withMiniPlayer: Boolean = false,
    pageColor: Color = MaterialTheme.colorScheme.background,
    /** Liquid glass must be on, as with the top blur — otherwise the flat scrim. */
    enabled: Boolean = true,
) {
    val progressiveBlur by AppSettings.progressiveBlur.collectAsStateWithLifecycle()
    val reduceDynamicBlur by AppSettings.reduceDynamicBlur.collectAsStateWithLifecycle()
    if (!enabled || !progressiveBlur || reduceDynamicBlur) {
        BottomFadeScrim(
            modifier = modifier,
            withMiniPlayer = withMiniPlayer,
            pageColor = pageColor,
        )
        return
    }

    val inset = floatingBarInsets.asPaddingValues().calculateBottomPadding()
    val height by animateDpAsState(
        targetValue = inset + if (withMiniPlayer) FADE_HEIGHT_WITH_MINI_PLAYER else FADE_HEIGHT,
        animationSpec = tween(220),
        label = "bottomBlurHeight",
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            // The strip is a third-resolution copy of the page, softer than the
            // page itself even where the blur has run out, so its head fades
            // out instead of ending in a line — the mirror of TopFadeBlur.
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .drawWithContent {
                drawContent()
                drawRect(HeadFade, blendMode = BlendMode.DstIn)
            }
            .hazeEffect(state = hazeState) {
                backgroundColor = pageColor
                tints = emptyList()
                blurRadius = BLUR_MAX
                noiseFactor = 0f
                inputScale = HazeInputScale.Fixed(0.33f)
                progressive = HazeProgressive.verticalGradient(
                    easing = EaseInOut,
                    startIntensity = 0f,
                    endIntensity = 1f,
                )
            },
    )
}
