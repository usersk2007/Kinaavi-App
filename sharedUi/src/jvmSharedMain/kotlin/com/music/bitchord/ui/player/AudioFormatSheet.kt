package com.music.bitchord.ui.player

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.SurroundSound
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
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.music.bitchord.data.NerdStats
import com.music.bitchord.data.model.Song
import com.music.bitchord.data.settings.AppSettings
import com.music.bitchord.data.settings.AudioQuality
import com.music.bitchord.sharedui.resources.Res
import com.music.bitchord.sharedui.resources.ic_dolby_atmos
import com.music.bitchord.sharedui.resources.ic_lossless
import com.music.bitchord.ui.haptics.Haptic
import com.music.bitchord.ui.haptics.rememberHaptics
import dev.chrisbanes.haze.HazeState
import org.jetbrains.compose.resources.painterResource

private val ROW_SHAPE = RoundedCornerShape(16.dp)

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
    modifier: Modifier = Modifier,
) {
    val haptics = rememberHaptics()
    val nerdStats by NerdStats.current.collectAsStateWithLifecycle()
    val dolbyEnabled by AppSettings.dolbyAtmos.collectAsStateWithLifecycle()
    val directStream by AppSettings.directSourceStream.collectAsStateWithLifecycle()
    val currentQuality by AppSettings.audioQualityWifi.collectAsStateWithLifecycle()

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
                        text = "Currently Playing",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                    Text(
                        text = nerdStats?.describe() ?: "Resolving studio stream...",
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
                title = "Dolby Atmos (Spatial Audio)",
                subtitle = "E-AC-3 JOC · Immersive 3D soundfield with binaural rendering",
                active = nerdStats?.isDolbyAtmos == true,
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
                    AppSettings.dolbyAtmos.value = true
                    AppSettings.directSourceStream.value = true
                    onUpgradeQuality?.invoke()
                    onDismiss()
                },
            )

            // Hi-Res Lossless Option
            AudioFormatRow(
                title = "Hi-Res Lossless",
                subtitle = "FLAC 24-bit / 96–192 kHz · Studio Master Audio",
                active = nerdStats?.isHiRes == true,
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
                    AppSettings.audioQualityWifi.value = AudioQuality.LOSSLESS
                    AppSettings.audioQualityCellular.value = AudioQuality.LOSSLESS
                    AppSettings.directSourceStream.value = true
                    onUpgradeQuality?.invoke()
                    onDismiss()
                },
            )

            // Lossless Option
            AudioFormatRow(
                title = "Lossless (CD Quality)",
                subtitle = "FLAC 16-bit / 44.1 kHz · Bit-exact audio",
                active = nerdStats?.isLossless == true && nerdStats?.isHiRes != true,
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
                    AppSettings.audioQualityWifi.value = AudioQuality.LOSSLESS
                    AppSettings.audioQualityCellular.value = AudioQuality.LOSSLESS
                    onUpgradeQuality?.invoke()
                    onDismiss()
                },
            )

            // High Quality AAC
            AudioFormatRow(
                title = "High Quality",
                subtitle = "AAC 320 kbps · High efficiency stream",
                active = nerdStats?.isHiQuality == true,
                icon = Icons.Rounded.Headphones,
                iconPainter = null,
                onSelect = {
                    haptics.play(Haptic.Select)
                    AppSettings.audioQualityWifi.value = AudioQuality.HIGH
                    AppSettings.audioQualityCellular.value = AudioQuality.HIGH
                    onUpgradeQuality?.invoke()
                    onDismiss()
                },
            )

            // Standard Opus
            AudioFormatRow(
                title = "Standard (YouTube Audio)",
                subtitle = "Opus 48 kHz / 160 kbps",
                active = nerdStats?.isLossless != true && nerdStats?.isDolbyAtmos != true && nerdStats?.isHiQuality != true,
                icon = Icons.Rounded.MusicNote,
                iconPainter = null,
                onSelect = {
                    haptics.play(Haptic.Select)
                    AppSettings.audioQualityWifi.value = AudioQuality.AUTO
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
        verticalAlignment = Alignment.CenterVertizontally,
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
