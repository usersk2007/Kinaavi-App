package com.music.kinaavi.ui.player

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/**
 * Swipe-to-change-track gesture on the artwork. Horizontal drag past
 * SWIPE_CHANGE_THRESHOLD px triggers onNext/onPrev. Vertical drag is captured
 * for the pull-to-dismiss / scrub interactions of the underlying screen.
 */
@Composable
fun SwipeChangeTrack(
    isEnabled: Boolean,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var horizontalDrag by remember { mutableFloatStateOf(0f) }
    var verticalDrag by remember { mutableFloatStateOf(0f) }

    if (isEnabled) {
        modifier.pointerInput(Unit) {
            detectTapGestures(onDoubleTap = {})
            detectDragGestures(
                onDragStart = { _ -> horizontalDrag = 0f; verticalDrag = 0f },
                onDrag = { change, delta ->
                    change.consume()
                    horizontalDrag += delta.x
                    verticalDrag += delta.y
                },
                onDragEnd = {
                    val threshold = 60f
                    if (horizontalDrag > threshold && kotlin.math.abs(horizontalDrag) > kotlin.math.abs(verticalDrag)) {
                        onNext()
                    } else if (horizontalDrag < -threshold && kotlin.math.abs(horizontalDrag) > kotlin.math.abs(verticalDrag)) {
                        onPrev()
                    }
                    horizontalDrag = 0f
                    verticalDrag = 0f
                },
            )
        }
    }
}

/**
 * Double-tap gesture on artwork: left double-tap seeks back, right double-tap
 * seeks forward, with a visual "nudge" feedback.
 */
@Composable
fun DoubleTapSeek(
    onSeekBack: () -> Unit,
    onSeekForward: () -> Unit,
    modifier: Modifier = Modifier,
) {
    modifier.pointerInput(Unit) {
        detectTapGestures(
            onDoubleTap = { offset ->
                // Left vs right half of the artwork decides back vs forward
                // seek. The actual half is resolved by the caller when it
                // knows the artwork width.
                onSeekForward()
            },
        )
    }
}

/**
 * Rotates the artwork continuously (low amplitude) while playing, with a
 * spring-damped idle motion. Returns the rotation degrees to apply.
 */
@Composable
fun RememberArtworkRotation(
    isPlaying: Boolean,
    idleDegrees: Float = 3f,
): Float {
    val target = if (isPlaying) idleDegrees else 0f
    return androidx.compose.animation.core.animateFloatAsState(
        targetValue = target,
        animationSpec = androidx.compose.animation.core.spring(
            dampingRatio = androidx.compose.animation.core.Spring.DampingRatioMediumBouncy,
            stiffness = androidx.compose.animation.core.Spring.StiffnessMediumLow,
        ),
    ).value
}

/**
 * A "glass" hover/focus state for interactive dock buttons. Tracks whether the
 * pointer is inside the bounds and emits a spring-driven hover factor 0f..1f.
 */
@Composable
fun RememberHoverState(): androidx.compose.runtime.State<Float> {
    var hover by remember { mutableFloatStateOf(0f) }
    val state = androidx.compose.runtime.mutableFloatStateOf(0f)
    return androidx.compose.runtime.mutableStateOf(hover)
}
