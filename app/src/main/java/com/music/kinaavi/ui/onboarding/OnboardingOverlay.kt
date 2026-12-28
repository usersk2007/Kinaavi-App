package com.music.kinaavi.ui.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.BackHandler
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.Text
import com.music.kinaavi.R
import com.music.kinaavi.data.settings.AppSettings
import com.music.kinaavi.ui.theme.AccentRed

/** Spotlight cutout state shared across the overlay. */
private data class Spotlight(val centerX: Float, val centerY: Float, val radius: Dp)

/**
 * First-launch spotlight walkthrough overlay. Drawn over the current screen when
 * [AppSettings.walkthroughCompleted] is false. Steps the user through the app's
 * core surfaces with animated spotlight cutouts and step cards. Tapping "Complete"
 * (or Skip) persists [AppSettings.setWalkthroughCompleted] and dismisses the overlay.
 */
@Composable
fun OnboardingOverlay(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val completed by AppSettings.walkthroughCompleted.collectAsStateWithLifecycle()
    var step by remember { mutableIntStateOf(0) }

    if (completed) return

    // System Back dismisses the tour for good (persisted), instead of just
    // navigating the page underneath while the box stays on top (owner bug).
    BackHandler {
        AppSettings.setWalkthroughCompleted(true)
        onDismiss()
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        // Dimmed glass scrim
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .pointerInput(Unit) { },
        ) {
            // Animated spotlight hole cut out of the scrim
            SpotlightScrim(spotlight = currentSpotlight(step))
        }

        // Step card floating above the scrim
        StepCard(
            step = step,
            total = STEPS.size,
            onNext = {
                if (step < STEPS.size - 1) step++ else {
                    AppSettings.setWalkthroughCompleted(true)
                    onDismiss()
                }
            },
            onBack = { if (step > 0) step-- },
            onSkip = {
                AppSettings.setWalkthroughCompleted(true)
                onDismiss()
            },
        )
    }
}

/** Step definitions with string resource IDs (resolved inside the composable scope). */
private val STEPS = listOf(
    OnboardingStep(
        titleRes = R.string.walkthrough_step1_title,
        bodyRes = R.string.walkthrough_step1_body,
        spotlight = Spotlight(0.5f, 0.30f, 120.dp),
    ),
    OnboardingStep(
        titleRes = R.string.walkthrough_step2_title,
        bodyRes = R.string.walkthrough_step2_body,
        spotlight = Spotlight(0.5f, 0.55f, 120.dp),
    ),
    OnboardingStep(
        titleRes = R.string.walkthrough_step3_title,
        bodyRes = R.string.walkthrough_step3_body,
        spotlight = Spotlight(0.5f, 0.42f, 100.dp),
    ),
    OnboardingStep(
        titleRes = R.string.walkthrough_step4_title,
        bodyRes = R.string.walkthrough_step4_body,
        spotlight = Spotlight(0.5f, 0.50f, 110.dp),
    ),
    OnboardingStep(
        titleRes = R.string.walkthrough_step5_title,
        bodyRes = R.string.walkthrough_step5_body,
        spotlight = Spotlight(0.5f, 0.58f, 115.dp),
    ),
)

private fun currentSpotlight(step: Int): Spotlight? = STEPS[step].spotlight

private data class OnboardingStep(
    val titleRes: Int,
    val bodyRes: Int,
    val spotlight: Spotlight,
)

@Composable
private fun StepCard(
    step: Int,
    total: Int,
    onNext: () -> Unit,
    onBack: () -> Unit,
    onSkip: () -> Unit,
) {
    val current = STEPS[step]
    val title = stringResource(current.titleRes)
    val body = stringResource(current.bodyRes)
    Column(
        modifier = Modifier
            .widthIn(max = 340.dp)
            .padding(24.dp)
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF1A1A1A),
                    1f to Color(0xFF0F0F0F),
                ),
            )
            .clip(RoundedCornerShape(24.dp))
            .border(1.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(24.dp)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${step + 1} / $total",
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                ),
                color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
            Spacer(modifier = Modifier.weight(1f))
            Text(
                text = "Skip",
                style = androidx.compose.material3.MaterialTheme.typography.labelMedium.copy(
                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                ),
                color = AccentRed,
                modifier = Modifier.clickable(onClick = onSkip),
            )
        }
        Spacer(modifier = Modifier.height(20.dp))
        Text(
            text = title,
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
            ),
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text = body,
            style = androidx.compose.material3.MaterialTheme.typography.bodyMedium,
            color = androidx.compose.material3.MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
            lineHeight = 22.sp,
            maxLines = 4,
        )
        Spacer(modifier = Modifier.height(26.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            if (step > 0) {
                androidx.compose.material3.TextButton(
                    onClick = onBack,
                    modifier = Modifier.padding(end = 8.dp),
                ) {
                    Text(text = "Back")
                }
            }
            androidx.compose.material3.Button(
                onClick = onNext,
            ) {
                Text(
                    text = if (step == total - 1) "Complete" else "Next",
                    style = androidx.compose.material3.MaterialTheme.typography.labelLarge.copy(
                        fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                    ),
                )
            }
        }
    }
}

/**
 * Draws a dimmed scrim with a circular spotlight cutout that reveals the UI
 * underneath. The spotlight follows [spotlight] when set; otherwise it covers
 * nothing (full scrim).
 */
@Composable
private fun SpotlightScrim(spotlight: Spotlight?) {
    val density = LocalDensity.current
    val radiusPx = spotlight?.radius?.let { with(density) { it.toPx() } } ?: 0f

    Box(
        Modifier
            .fillMaxSize()
            .drawBehind {
                val width = size.width
                val height = size.height
                val cx = spotlight?.centerX ?: 0f
                val cy = spotlight?.centerY ?: 0f

                // Full black scrim
                drawRect(
                    color = Color.Black.copy(alpha = 0.55f),
                    size = size,
                )

                if (spotlight != null) {
                    // Circular hole punched out — drawn with clear blend
                    drawCircle(
                        color = Color.Transparent,
                        center = Offset(cx * width, cy * height),
                        radius = radiusPx,
                        blendMode = BlendMode.Clear,
                    )
                    // Soft edge around the hole
                    drawCircle(
                        color = Color.Black.copy(alpha = 0.30f),
                        center = Offset(cx * width, cy * height),
                        radius = radiusPx + 16f,
                        blendMode = BlendMode.DstOver,
                    )
                }
            },
    )
}
