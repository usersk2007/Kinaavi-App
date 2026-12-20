package com.music.kinaavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * Prominent one-tap Download icon — crisp, immediately visible on the YouTube
 * video player, Now Playing audio deck, playlist headers, and podcast episode
 * screens. Opens the Liquid Glass Download Options Prompt (Target / Resolution /
 * Format / Lyrics attachment) with max-res cover art auto-embedded.
 *
 * Usage:
 *   OneTapDownloadButton(title = "Song", artist = "Artist", onClick = { request -> ... })
 */
@Composable
fun OneTapDownloadButton(
    title: String,
    artist: String? = null,
    enabled: Boolean = true,
    onClick: (com.music.kinaavi.data.download.UniversalDownloadRequest) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPrompt by remember { mutableStateOf(false) }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f))
            .border(
                width = 1.dp,
                color = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                shape = RoundedCornerShape(16.dp),
            )
            .clickable(enabled = enabled) { showPrompt = true }
            .padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = "Download",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(Modifier.size(10.dp))
            Column {
                Text(
                    text = "Download",
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (artist != null) {
                    Text(
                        text = artist,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }

    if (showPrompt) {
        DownloadOptionsPrompt(
            songTitle = title,
            songArtist = artist,
            onConfirm = { req ->
                showPrompt = false
                onClick(req)
            },
            onDismiss = { showPrompt = false },
        )
    }
}

/**
 * Small compact download icon for playlist headers and podcast episode lists.
 */
@Composable
fun DownloadIconButton(
    onDownload: () -> Unit,
    enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.16f))
            .border(
                width = 1.dp,
                color = tint.copy(alpha = 0.4f),
                shape = CircleShape,
            )
            .clickable(enabled = enabled, onClick = onDownload),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Download,
            contentDescription = "Download",
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

/**
 * Filled "Downloaded" confirmation icon (replaces the download icon after success).
 */
@Composable
fun DownloadDoneIcon(
    tint: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    Icon(
        imageVector = Icons.Filled.DownloadDone,
        contentDescription = "Downloaded",
        tint = tint,
        modifier = modifier.size(20.dp),
    )
}
