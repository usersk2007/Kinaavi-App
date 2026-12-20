package com.music.kinaavi.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.rounded.DownloadDone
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

/**
 * Liquid Glass Download Options Prompt — shown before every single track/video
 * or batch playlist download. Asks for:
 *   (1) Target: Video / Audio / Lyrics Only
 *   (2) Resolution/Quality (+ one-tap "Best Available" preset)
 *   (3) Format/Extension
 *   (4) Lyrics Option: Embed inside file / Save as separate file / Both / None
 *
 * Max-res cover art is always auto-embedded — no prompt needed for it.
 */
@Composable
fun DownloadOptionsPrompt(
    songTitle: String,
    songArtist: String?,
    onConfirm: (UniversalDownloadRequest) -> Unit,
    onDismiss: () -> Unit,
) {
    val shape = RoundedCornerShape(26.dp)

    // ---- State ----
    var target by remember { mutableStateOf(DownloadTarget.AUDIO) }
    var videoTier by remember { mutableStateOf<VideoQualityTier?>(null) }
    var audioFormat by remember { mutableStateOf(UniversalAudioFormat.FLAC) }
    var videoFormat by remember { mutableStateOf(UniversalVideoFormat.MP4) }
    var lyricsAttachment by remember { mutableStateOf(LyricsAttachment.BOTH) }

    val isVideo = target == DownloadTarget.VIDEO
    val isAudio = target == DownloadTarget.AUDIO
    val isLyricsOnly = target == DownloadTarget.LYRICS_ONLY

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
                                maxLines = 1,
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

                // ---- (1) Target ----
                Text(
                    text = stringResource(Res.string.download_target_video),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    targetChip(
                        label = stringResource(Res.string.download_target_video),
                        selected = isVideo,
                        onClick = { target = DownloadTarget.VIDEO },
                    )
                    targetChip(
                        label = stringResource(Res.string.download_target_audio),
                        selected = isAudio,
                        onClick = { target = DownloadTarget.AUDIO },
                    )
                    targetChip(
                        label = stringResource(Res.string.download_target_lyrics),
                        selected = isLyricsOnly,
                        onClick = { target = DownloadTarget.LYRICS_ONLY },
                    )
                }

                Spacer(Modifier.height(14.dp))

                // ---- (2) Resolution/Quality ----
                if (isVideo || isAudio) {
                    Text(
                        text = stringResource(Res.string.download_quality_best),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        qualityChip(
                            label = stringResource(Res.string.download_quality_best),
                            selected = videoTier == null && audioFormat == UniversalAudioFormat.FLAC,
                            onClick = {
                                videoTier = null
                                audioFormat = UniversalAudioFormat.FLAC
                            },
                        )
                        if (isVideo) {
                            listOf(
                                VideoQualityTier.P1080 to stringResource(Res.string.download_quality_1080p),
                                VideoQualityTier.P720 to stringResource(Res.string.download_quality_720p),
                                VideoQualityTier.P480 to stringResource(Res.string.download_quality_480p),
                                VideoQualityTier.P360 to stringResource(Res.string.download_quality_360p),
                                VideoQualityTier.P240 to stringResource(Res.string.download_quality_240p),
                                VideoQualityTier.P144 to stringResource(Res.string.download_quality_144p),
                            ).forEach { (tier, label) ->
                                qualityChip(
                                    label = label,
                                    selected = videoTier == tier,
                                    onClick = { videoTier = tier },
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // ---- (3) Format/Extension ----
                if (isVideo) {
                    Text(
                        text = stringResource(Res.string.download_format_mp4),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                } else if (isAudio) {
                    Text(
                        text = stringResource(Res.string.download_format_flac),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        formatChip(
                            label = stringResource(Res.string.download_format_flac),
                            selected = audioFormat == UniversalAudioFormat.FLAC,
                            onClick = { audioFormat = UniversalAudioFormat.FLAC },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_m4a),
                            selected = audioFormat == UniversalAudioFormat.ALAC || audioFormat == UniversalAudioFormat.M4A,
                            onClick = { audioFormat = UniversalAudioFormat.M4A },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_mp3),
                            selected = audioFormat == UniversalAudioFormat.MP3,
                            onClick = { audioFormat = UniversalAudioFormat.MP3 },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_wav),
                            selected = audioFormat == UniversalAudioFormat.WAV,
                            onClick = { audioFormat = UniversalAudioFormat.WAV },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_opus),
                            selected = audioFormat == UniversalAudioFormat.OPUS,
                            onClick = { audioFormat = UniversalAudioFormat.OPUS },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_ogg),
                            selected = audioFormat == UniversalAudioFormat.OGG,
                            onClick = { audioFormat = UniversalAudioFormat.OGG },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_alac),
                            selected = audioFormat == UniversalAudioFormat.ALAC,
                            onClick = { audioFormat = UniversalAudioFormat.ALAC },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_aiff),
                            selected = audioFormat == UniversalAudioFormat.AIFF,
                            onClick = { audioFormat = UniversalAudioFormat.AIFF },
                        )
                        formatChip(
                            label = stringResource(Res.string.download_format_wma),
                            selected = audioFormat == UniversalAudioFormat.WMA,
                            onClick = { audioFormat = UniversalAudioFormat.WMA },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                }

                // ---- (4) Lyrics Option ----
                if (isVideo || isAudio) {
                    Text(
                        text = stringResource(Res.string.download_lyrics_embed),
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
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
                            onConfirm(
                                UniversalDownloadRequest(
                                    target = target,
                                    videoFormat = videoFormat,
                                    videoTier = videoTier,
                                    audioFormat = audioFormat,
                                    lyricsFormat = com.music.kinaavi.data.download.LyricsFileFormat.LRC,
                                    lyricsAttachment = lyricsAttachment,
                                    embedCoverArt = true,
                                ),
                            )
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
