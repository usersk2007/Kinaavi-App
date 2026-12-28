package com.music.kinaavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.music.kinaavi.sharedui.resources.*
import org.jetbrains.compose.resources.stringResource
import com.music.kinaavi.data.download.DownloadTarget
import com.music.kinaavi.data.download.LyricsAttachment
import com.music.kinaavi.data.download.UniversalAudioFormat
import com.music.kinaavi.data.download.UniversalDownloadRequest
import com.music.kinaavi.data.download.UniversalVideoFormat
import com.music.kinaavi.data.download.VideoQualityTier

/** What to save, as the dialog's Selection boxes name it. */
private enum class DownloadMode { AUDIO_ONLY, AUDIO_LYRICS, LYRICS_ONLY, VIDEO }

/**
 * Liquid Glass Download Options Prompt — shown before every single track/video
 * or batch playlist download.
 *
 * Audio context ([fromVideo] = false): Selection = Audio only / Audio + Lyrics /
 * Lyrics only. Video context: Selection = Video only, no lyrics options.
 * Quality is a dropdown (no "Best available" preset); the embed-lyrics row only
 * appears for Audio + Lyrics. [exactSizeLabel] is shown verbatim at the bottom
 * when the caller knows the source's exact byte size — never an estimate.
 *
 * Max-res cover art is always auto-embedded — no prompt needed for it.
 */
@Composable
fun DownloadOptionsPrompt(
    songTitle: String,
    songArtist: String?,
    onConfirm: (UniversalDownloadRequest) -> Unit,
    onDismiss: () -> Unit,
    fromVideo: Boolean = false,
    exactSizeLabel: String? = null,
) {
    val shape = RoundedCornerShape(26.dp)

    // ---- State ----
    var mode by remember {
        mutableStateOf(if (fromVideo) DownloadMode.VIDEO else DownloadMode.AUDIO_ONLY)
    }
    var videoTier by remember { mutableStateOf<VideoQualityTier?>(null) }
    var audioFormat by remember { mutableStateOf<UniversalAudioFormat?>(null) }
    var videoFormat by remember { mutableStateOf(UniversalVideoFormat.MP4) }
    var lyricsAttachment by remember { mutableStateOf(LyricsAttachment.EMBED) }
    var qualityExpanded by remember { mutableStateOf(false) }

    val isVideo = mode == DownloadMode.VIDEO
    val isAudio = mode == DownloadMode.AUDIO_ONLY || mode == DownloadMode.AUDIO_LYRICS
    val isAudioLyrics = mode == DownloadMode.AUDIO_LYRICS

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .border(
                    width = 1.dp,
                    color = Color.White.copy(alpha = 0.14f),
                    shape = shape,
                ),
            shape = shape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.96f),
            tonalElevation = 8.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                                Color.Transparent,
                            ),
                        ),
                    )
                    .padding(horizontal = 20.dp, vertical = 18.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                // ---- Header ----
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.18f),
                        modifier = Modifier.size(40.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DownloadDone,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(9.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = songTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (songArtist != null) {
                            Text(
                                text = songArtist,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                Text(
                    text = stringResource(Res.string.download_options_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                Spacer(Modifier.height(14.dp))

                // ---- (1) Selection ----
                Text(
                    text = stringResource(Res.string.download_selection),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (fromVideo) {
                        targetChip(
                            label = stringResource(Res.string.download_video_only),
                            selected = isVideo,
                            onClick = { mode = DownloadMode.VIDEO },
                        )
                    } else {
                        targetChip(
                            label = stringResource(Res.string.download_audio_only),
                            selected = mode == DownloadMode.AUDIO_ONLY,
                            onClick = { mode = DownloadMode.AUDIO_ONLY },
                        )
                        targetChip(
                            label = stringResource(Res.string.download_audio_plus_lyrics),
                            selected = isAudioLyrics,
                            onClick = { mode = DownloadMode.AUDIO_LYRICS },
                        )
                        targetChip(
                            label = stringResource(Res.string.download_lyrics_only),
                            selected = mode == DownloadMode.LYRICS_ONLY,
                            onClick = { mode = DownloadMode.LYRICS_ONLY },
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))

                // ---- (2) Quality dropdown (no "Best available" preset) ----
                if (isVideo || isAudio) {
                    Text(
                        text = stringResource(Res.string.download_quality),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    val qualityLabel = when {
                        isVideo -> videoTier?.label
                        isAudio -> audioFormat?.extension?.uppercase()
                        else -> null
                    }
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f))
                                .border(
                                    width = 1.dp,
                                    color = Color.White.copy(alpha = 0.10f),
                                    shape = RoundedCornerShape(14.dp),
                                )
                                .clickable { qualityExpanded = true }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                        ) {
                            Text(
                                text = qualityLabel ?: stringResource(Res.string.download_select_quality),
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (qualityLabel != null) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        DropdownMenu(
                            expanded = qualityExpanded,
                            onDismissRequest = { qualityExpanded = false },
                        ) {
                            if (isVideo) {
                                VideoQualityTier.ascending.forEach { tier ->
                                    DropdownMenuItem(
                                        text = { Text(tier.label) },
                                        onClick = {
                                            videoTier = tier
                                            qualityExpanded = false
                                        },
                                    )
                                }
                            } else if (isAudio) {
                                UniversalAudioFormat.entries.forEach { format ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                format.extension.uppercase() +
                                                    if (format.lossless) " · Lossless" else "",
                                            )
                                        },
                                        onClick = {
                                            audioFormat = format
                                            qualityExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // ---- (3) Format/Extension (video only; audio formats live in Quality) ----
                if (isVideo) {
                    Text(
                        text = stringResource(Res.string.download_format_label),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        formatChip(
                            label = stringResource(Res.string.download_format_mp4),
                            selected = videoFormat == UniversalVideoFormat.MP4,
                            onClick = { videoFormat = UniversalVideoFormat.MP4 },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_mkv),
                            selected = videoFormat == UniversalVideoFormat.MKV,
                            onClick = { videoFormat = UniversalVideoFormat.MKV },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_webm),
                            selected = videoFormat == UniversalVideoFormat.WEBM,
                            onClick = { videoFormat = UniversalVideoFormat.WEBM },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_mov),
                            selected = videoFormat == UniversalVideoFormat.MOV,
                            onClick = { videoFormat = UniversalVideoFormat.MOV },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_avi),
                            selected = videoFormat == UniversalVideoFormat.AVI,
                            onClick = { videoFormat = UniversalVideoFormat.AVI },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_ts),
                            selected = videoFormat == UniversalVideoFormat.TS,
                            onClick = { videoFormat = UniversalVideoFormat.TS },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_3gp),
                            selected = videoFormat == UniversalVideoFormat.THREE_GP,
                            onClick = { videoFormat = UniversalVideoFormat.THREE_GP },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // ---- (4) Lyrics Option — only for Audio + Lyrics ----
                if (isAudioLyrics) {
                    Text(
                        text = stringResource(Res.string.download_lyrics_label),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        lyricsChip(
                            label = stringResource(Res.string.download_lyrics_embed),
                            selected = lyricsAttachment == LyricsAttachment.EMBED,
                            onClick = { lyricsAttachment = LyricsAttachment.EMBED },
                        )
                        lyricsChip(
                            label = stringResource(Res.string.download_lyrics_separate),
                            selected = lyricsAttachment == LyricsAttachment.SEPARATE,
                            onClick = { lyricsAttachment = LyricsAttachment.SEPARATE },
                        )
                        lyricsChip(
                            label = stringResource(Res.string.download_lyrics_both),
                            selected = lyricsAttachment == LyricsAttachment.BOTH,
                            onClick = { lyricsAttachment = LyricsAttachment.BOTH },
                        )
                        lyricsChip(
                            label = stringResource(Res.string.download_lyrics_none),
                            selected = lyricsAttachment == LyricsAttachment.NONE,
                            onClick = { lyricsAttachment = LyricsAttachment.NONE },
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                }

                // ---- Cover art note ----
                Text(
                    text = stringResource(Res.string.download_cover_art),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )

                // Exact size from the source stream when the caller knows it —
                // shown verbatim at the bottom, never estimated. Hidden when
                // unknown rather than guessed.
                if (exactSizeLabel != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = exactSizeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(20.dp))

                // ---- Actions ----
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = stringResource(Res.string.download_cancel),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    TextButton(
                        onClick = {
                            val request = when (mode) {
                                DownloadMode.AUDIO_ONLY -> UniversalDownloadRequest(
                                    target = DownloadTarget.AUDIO,
                                    videoFormat = videoFormat,
                                    videoTier = null,
                                    audioFormat = audioFormat ?: UniversalAudioFormat.FLAC,
                                    lyricsFormat = com.music.kinaavi.data.download.LyricsFileFormat.LRC,
                                    lyricsAttachment = LyricsAttachment.NONE,
                                    embedCoverArt = true,
                                )
                                DownloadMode.AUDIO_LYRICS -> UniversalDownloadRequest(
                                    target = DownloadTarget.AUDIO,
                                    videoFormat = videoFormat,
                                    videoTier = null,
                                    audioFormat = audioFormat ?: UniversalAudioFormat.FLAC,
                                    lyricsFormat = com.music.kinaavi.data.download.LyricsFileFormat.LRC,
                                    lyricsAttachment = lyricsAttachment,
                                    embedCoverArt = true,
                                )
                                DownloadMode.LYRICS_ONLY -> UniversalDownloadRequest(
                                    target = DownloadTarget.LYRICS_ONLY,
                                    videoFormat = videoFormat,
                                    videoTier = null,
                                    audioFormat = UniversalAudioFormat.FLAC,
                                    lyricsFormat = com.music.kinaavi.data.download.LyricsFileFormat.LRC,
                                    lyricsAttachment = LyricsAttachment.BOTH,
                                    embedCoverArt = true,
                                )
                                DownloadMode.VIDEO -> UniversalDownloadRequest(
                                    target = DownloadTarget.VIDEO,
                                    videoFormat = videoFormat,
                                    videoTier = videoTier,
                                    audioFormat = UniversalAudioFormat.FLAC,
                                    lyricsFormat = com.music.kinaavi.data.download.LyricsFileFormat.LRC,
                                    lyricsAttachment = LyricsAttachment.NONE,
                                    embedCoverArt = true,
                                )
                            }
                            onConfirm(request)
                        },
                    ) {
                        Text(
                            text = stringResource(Res.string.download_start),
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun targetChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                },
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.White.copy(alpha = 0.10f)
                },
                shape = RoundedCornerShape(16.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 13.dp, vertical = 10.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun qualityChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                },
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.White.copy(alpha = 0.10f)
                },
                shape = RoundedCornerShape(14.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun formatChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                },
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.White.copy(alpha = 0.10f)
                },
                shape = RoundedCornerShape(14.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun lyricsChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (selected) {
                    MaterialTheme.colorScheme.primary.copy(alpha = 0.22f)
                } else {
                    MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.72f)
                },
            )
            .border(
                width = 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    Color.White.copy(alpha = 0.10f)
                },
                shape = RoundedCornerShape(14.dp),
            )
            .clickable { onClick() }
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
