package com.music.kinaavi.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.kinaavi.data.NerdStats
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.settings.AudioQuality
import com.music.kinaavi.data.settings.StreamTierOverride
import com.music.kinaavi.sharedui.resources.Res
import com.music.kinaavi.sharedui.resources.ic_dolby_atmos
import com.music.kinaavi.sharedui.resources.ic_lossless
import com.music.kinaavi.ui.haptics.Haptic
import com.music.kinaavi.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.painterResource

private fun formatStats(stats: NerdStats.Snapshot?): String {
    if (stats == null) return "Resolving studio stream..."
    val parts = mutableListOf<String>()
    when {
        stats.isDolbyAtmos -> parts.add("Dolby Atmos")
        stats.isHiRes -> parts.add("Hi-Res Lossless")
        stats.isLossless -> parts.add("Lossless")
        stats.isHiQuality -> parts.add("High Quality")
        else -> parts.add("Standard Quality")
    }
    val codec = stats.mimeType?.substringAfterLast('/')?.uppercase() ?: stats.claimed?.codec?.uppercase()
    if (codec != null) parts.add(codec)
    val rate = stats.sampleRateHz
    if (rate != null) parts.add("${rate / 1000} kHz")
    val depth = stats.bitDepth
    if (depth != null && depth > 0) parts.add("${depth}-bit")
    val bitrate = stats.bitrateKbps
    if (bitrate != null && bitrate > 0) parts.add("$bitrate kbps")
    return parts.joinToString(" · ")
}

/**
 * Format selection drawer showing available and active audio qualities for the current song:
 * Dolby Atmos (E-AC-3 JOC), Hi-Res Lossless (24-bit 96/192kHz), Lossless (16-bit 44.1kHz FLAC),
 * High Quality (320kbps AAC), and Standard (Opus).
 */
@Composable
internal fun AudioFormatSheet(
    song: Song,
    hazeState: HazeState,
    onDismiss: () -> Unit,
    onUpgradeQuality: (() -> Unit)? = null,
    onRevertToOriginal: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val nerdStats by NerdStats.current.collectAsStateWithLifecycle()
    val dolbyAtmosPref by PlayerSettings.dolbyAtmos.collectAsStateWithLifecycle()
    val tierOverride by PlayerSettings.preferredStreamTier.collectAsStateWithLifecycle()

    PlayerDrawer(
        hazeState = hazeState,
        title = "Audio Quality & Formats",
        onDismiss = onDismiss,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // Stats summary card
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(ROW_SHAPE)
                    .background(Color.White.copy(alpha = 0.08f))
                    .padding(14.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "Currently Playing (${nerdStats?.sourceName ?: "YouTube"})",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.65f),
                    )
                    Text(
                        text = formatStats(nerdStats),
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Dolby Atmos Option
            AudioFormatRow(
                title = "Dolby Atmos / Spatial Audio",
                subtitle = if (dolbyAtmosPref && nerdStats?.isDolbyAtmos != true) {
                    "Spatial Binaural DSP active · Native E-AC-3 JOC preferred if available"
                } else {
                    "E-AC-3 JOC · Immersive 3D soundfield"
                },
                active = tierOverride == StreamTierOverride.DOLBY_ATMOS || nerdStats?.isDolbyAtmos == true,
                icon = null,
                iconPainter = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_dolby_atmos),
                        contentDescription = null,
                        tint = Color.Unspecified,
                        modifier = Modifier.size(22.dp),
                    )
                },
                onSelect = {
                    haptics.play(Haptic.Select)
                    PlayerSettings.selectAudioFormat(
                        dolbyAtmos = true,
                        quality = AudioQuality.LOSSLESS,
                        tierOverride = StreamTierOverride.DOLBY_ATMOS,
                    )
                    onUpgradeQuality?.invoke()
                    onDismiss()
                },
            )

            // Hi-Res Lossless 24-bit Option
            AudioFormatRow(
                title = "Hi-Res Studio FLAC (24-bit)",
                subtitle = "24-bit / 48–192 kHz FLAC · Qobuz & Monochrome",
                active = tierOverride == StreamTierOverride.HI_RES_24 ||
                    (tierOverride == StreamTierOverride.AUTO && nerdStats?.isHiRes == true && nerdStats?.isDolbyAtmos != true),
                icon = null,
                iconPainter = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_lossless),
                        contentDescription = null,
                        tint = Color(0xFFFFD700),
                        modifier = Modifier.size(20.dp),
                    )
                },
                onSelect = {
                    haptics.play(Haptic.Select)
                    PlayerSettings.selectAudioFormat(
                        dolbyAtmos = false,
                        quality = AudioQuality.LOSSLESS,
                        tierOverride = StreamTierOverride.HI_RES_24,
                    )
                    onUpgradeQuality?.invoke()
                    onDismiss()
                },
            )

            // Lossless CD 16-bit Option
            AudioFormatRow(
                title = "Lossless CD FLAC (16-bit)",
                subtitle = "16-bit / 44.1 kHz FLAC · Exact bit-level stream",
                active = tierOverride == StreamTierOverride.LOSSLESS_16 ||
                    (tierOverride == StreamTierOverride.AUTO && nerdStats?.isLossless == true && nerdStats?.isHiRes != true && nerdStats?.isDolbyAtmos != true),
                icon = null,
                iconPainter = {
                    Icon(
                        painter = painterResource(Res.drawable.ic_lossless),
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp),
                    )
                },
                onSelect = {
                    haptics.play(Haptic.Select)
                    PlayerSettings.selectAudioFormat(
                        dolbyAtmos = false,
                        quality = AudioQuality.LOSSLESS,
                        tierOverride = StreamTierOverride.LOSSLESS_16,
                    )
                    onUpgradeQuality?.invoke()
                    onDismiss()
                },
            )

            // High Quality 320 kbps
            AudioFormatRow(
                title = "High Quality (320 kbps)",
                subtitle = "MP3 / AAC 320 kbps · Qobuz & Addons",
                active = tierOverride == StreamTierOverride.HIGH_320 || nerdStats?.isHiQuality == true,
                icon = Icons.Rounded.Headphones,
                iconPainter = null,
                onSelect = {
                    haptics.play(Haptic.Select)
                    PlayerSettings.selectAudioFormat(
                        dolbyAtmos = false,
                        quality = AudioQuality.HIGH,
                        tierOverride = StreamTierOverride.HIGH_320,
                    )
                    onUpgradeQuality?.invoke()
                    onDismiss()
                },
            )

            // Standard Opus
            AudioFormatRow(
                title = "Standard (YouTube Opus)",
                subtitle = "Opus 48 kHz / ~160 kbps · Direct YouTube stream",
                active = tierOverride == StreamTierOverride.STANDARD_OPUS ||
                    (tierOverride == StreamTierOverride.AUTO && nerdStats?.isLossless != true && nerdStats?.isDolbyAtmos != true && nerdStats?.isHiQuality != true),
                icon = Icons.Rounded.MusicNote,
                iconPainter = null,
                onSelect = {
                    haptics.play(Haptic.Select)
                    PlayerSettings.selectAudioFormat(
                        dolbyAtmos = false,
                        quality = AudioQuality.MEDIUM,
                        tierOverride = StreamTierOverride.STANDARD_OPUS,
                    )
                    onRevertToOriginal?.invoke()
                    onDismiss()
                },
            )
        }
    }
}

@Composable
private fun AudioFormatRow(
    title: String,
    subtitle: String,
    active: Boolean,
    icon: ImageVector?,
    iconPainter: (@Composable () -> Unit)?,
    onSelect: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(ROW_SHAPE)
            .background(Color.White.copy(alpha = if (active) 0.14f else 0.05f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onSelect,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = if (active) 0.18f else 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            if (iconPainter != null) {
                iconPainter()
            } else if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (active) Color.White else Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.size(20.dp),
                )
            }
        }

        Spacer(modifier = Modifier.width(12.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
                color = if (active) Color.White else Color.White.copy(alpha = 0.85f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.55f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (active) {
            Spacer(modifier = Modifier.width(8.dp))
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Active",
                tint = Color.White,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
