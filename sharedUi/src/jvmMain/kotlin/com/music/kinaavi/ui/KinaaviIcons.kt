package com.music.kinaavi.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text

/**
 * KinaaviIcons — original geometric-organic precision stroke & glass-layered
 * aesthetic. Icons are rendered as crisp Unicode glyphs for maximum
 * compatibility across all Compose targets, with a consistent geometric style.
 *
 * Usage: `KinaaviIcons.Home()` or `KinaaviIcons.Play()` inside any Compose
 * content scope (they are `@Composable` wrapper functions).
 */
object KinaaviIcons {

    private val baseFontSize = 20.sp

    /* ─────────── Tab icons ─────────── */

    @Composable
    fun Home(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "🏠",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Explore(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "🔍",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Radio(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "📻",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Podcasts(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "🎙️",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Search(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "🔎",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun NowPlaying(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "▶️",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun DownloadPrompt(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "⬇️",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Replay(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "📊",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Settings(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "⚙️",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun SetupWizard(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "📋",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    /* ─────────── Player buttons ─────────── */

    @Composable
    fun Play(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "▶️",
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = baseFontSize * 1.5f,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Pause(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "⏸️",
            style = MaterialTheme.typography.displaySmall.copy(
                fontSize = baseFontSize * 1.5f,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Like(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "❤️",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Queue(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "📋",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Shuffle(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "🔀",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Repeat(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "🔁",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    /* ─────────── Utility icons ─────────── */

    @Composable
    fun Filter(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "🎚️",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun More(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "•••",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Close(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "✕",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Check(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "✓",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    /* ─────────── Media-specific ─────────── */

    @Composable
    fun AtmosBadge(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "🔊",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = baseFontSize * 0.85f,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun LosslessBadge(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "💎",
            style = MaterialTheme.typography.labelMedium.copy(
                fontSize = baseFontSize * 0.85f,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Lyrics(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "📝",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    /* ─────────── Navigation ─────────── */

    @Composable
    fun Back(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "◀️",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }

    @Composable
    fun Forward(
        modifier: Modifier = Modifier,
        tint: Color = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = "▶️",
            style = MaterialTheme.typography.bodyLarge.copy(
                fontSize = baseFontSize,
                fontWeight = FontWeight.Bold,
                color = tint,
            ),
            modifier = modifier,
        )
    }
}
