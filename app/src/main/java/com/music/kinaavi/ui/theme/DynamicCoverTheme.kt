package com.music.kinaavi.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/** Wraps app content so the playing track's cover color bleeds into chrome. */
@Composable
fun DynamicCoverTheme(
    coverUrl: String?,
    artBytes: ByteArray? = null,
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val accent = remember { mutableStateOf(KinaaviAccentCyan) }

    LaunchedEffect(coverUrl, artBytes) {
        val color = artBytes?.let { CoverArtTheme.dominantColorFromBytes(it, darkTheme) }
            ?: coverUrl?.let { fallbackAccentFromUrl(it) }
        if (color != null) accent.value = color
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalPlayAccent.provides(accent.value),
        LocalDynamicThemingEnabled.provides(true),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            KinaaviBackgroundDark,
                            accent.value.copy(alpha = 0.03f),
                        ),
                    ),
                ),
        ) {
            content()
        }
    }
}

private fun fallbackAccentFromUrl(url: String): Color {
    var hash = 0
    for (c in url) hash = (31 * hash + c.code).toInt()
    val hues = listOf(
        KinaaviAccentCyan,
        KinaaviAccentEmerald,
        KinaaviAccentViolet,
        KinaaviAccentAmber,
        KinaaviAccentRose,
    )
    return hues[Math.abs(hash) % hues.size]
}

/** The dominant color extracted from the currently-playing artwork. */
val LocalPlayAccent = androidx.compose.runtime.staticCompositionLocalOf { KinaaviAccentCyan }

/** Whether dynamic cover-art theming is enabled. */
val LocalDynamicThemingEnabled = androidx.compose.runtime.staticCompositionLocalOf { false }
