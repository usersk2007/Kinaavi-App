package com.music.kinaavi.ringtone

import android.media.MediaPlayer
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.model.durationMillis
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.Locale
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun RingtoneTrimmerDialog(
    song: Song,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val totalMs = remember(song) {
        (song.durationMillis() ?: 180_000L).coerceAtLeast(15_000L)
    }
    var selectedKind by remember { mutableStateOf(ToneKind.RINGTONE) }
    var range by remember(song.videoId) {
        val defaultEnd = minOf(30_000f, totalMs.toFloat())
        mutableStateOf(0f..defaultEnd)
    }
    var saving by remember { mutableStateOf(false) }
    var previewing by remember { mutableStateOf(false) }
    var previewLoading by remember { mutableStateOf(false) }
    var statusError by remember { mutableStateOf<String?>(null) }

    val previewTemp = remember(song.videoId) {
        File(context.cacheDir, "kinaavi_tone_preview_${song.videoId.hashCode()}.tmp")
    }
    var previewPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

    fun stopPreview() {
        runCatching { previewPlayer?.stop() }
        runCatching { previewPlayer?.release() }
        previewPlayer = null
        previewing = false
    }

    DisposableEffect(song.videoId) {
        onDispose {
            stopPreview()
            previewTemp.delete()
        }
    }

    LaunchedEffect(previewing, range) {
        val mp = previewPlayer ?: return@LaunchedEffect
        while (previewing) {
            val pos = runCatching { mp.currentPosition }.getOrDefault(0)
            if (pos >= range.endInclusive.toInt()) {
                runCatching { mp.seekTo(range.start.toInt()) }
            }
            delay(150L)
        }
    }

    Dialog(onDismissRequest = {
        if (!saving) {
            stopPreview()
            onDismiss()
        }
    }) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    text = "Set as Ringtone or Alarm",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "${song.title} · ${song.artist}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )

                // Tone Kind Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    ToneKind.entries.forEach { kind ->
                        val active = selectedKind == kind
                        Row(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                                    else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                )
                                .clickable(enabled = !saving) { selectedKind = kind }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = if (kind == ToneKind.RINGTONE) {
                                    Icons.Rounded.NotificationsActive
                                } else {
                                    Icons.Rounded.Alarm
                                },
                                contentDescription = null,
                                tint = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = kind.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Visual waveform preview for trim boundaries
                val primary = MaterialTheme.colorScheme.primary
                val muted = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.25f)
                Canvas(
                    Modifier
                        .fillMaxWidth()
                        .height(44.dp),
                ) {
                    val bars = 40
                    val slotW = size.width / bars
                    val barW = (slotW * 0.56f).coerceAtLeast(2.dp.toPx())
                    val startFrac = (range.start / totalMs.toFloat()).coerceIn(0f, 1f)
                    val endFrac = (range.endInclusive / totalMs.toFloat()).coerceIn(0f, 1f)
                    for (i in 0 until bars) {
                        val pos = (i + 0.5f) / bars
                        val env = (0.3 + 0.4 * abs(sin(i * 0.65)) + 0.25 * abs(cos(i * 1.2))).toFloat()
                        val h = size.height * env.coerceIn(0.25f, 0.95f)
                        val inRange = pos in startFrac..endFrac
                        drawRoundRect(
                            color = if (inRange) primary else muted,
                            topLeft = Offset(i * slotW + (slotW - barW) / 2f, (size.height - h) / 2f),
                            size = Size(barW, h),
                            cornerRadius = CornerRadius(barW / 2f),
                        )
                    }
                }

                RangeSlider(
                    value = range,
                    onValueChange = { next ->
                        val minSpan = 3_000f
                        val clampedEnd = next.endInclusive.coerceAtLeast(next.start + minSpan).coerceAtMost(totalMs.toFloat())
                        range = next.start.coerceAtMost(clampedEnd - minSpan)..clampedEnd
                    },
                    valueRange = 0f..totalMs.toFloat(),
                    enabled = !saving,
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Start: ${formatClipTime(range.start.toLong())}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Clip: ${formatClipTime((range.endInclusive - range.start).toLong())}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "End: ${formatClipTime(range.endInclusive.toLong())}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }

                statusError?.let { msg ->
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Audition button
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.clickable(enabled = !saving && !previewLoading) {
                            if (previewing) {
                                stopPreview()
                            } else {
                                statusError = null
                                previewLoading = true
                                scope.launch {
                                    val uri = RingtoneMaker.resolvePreviewSource(context, song, previewTemp)
                                    previewLoading = false
                                    if (uri == null) {
                                        statusError = "Preview unavailable for this track."
                                    } else {
                                        runCatching {
                                            val mp = MediaPlayer().apply {
                                                setDataSource(context, uri)
                                                prepare()
                                                seekTo(range.start.toInt())
                                                start()
                                            }
                                            previewPlayer = mp
                                            previewing = true
                                        }.onFailure {
                                            statusError = "Could not preview audio."
                                        }
                                    }
                                }
                            }
                        },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (previewLoading) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(
                                    imageVector = if (previewing) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                            Spacer(Modifier.width(4.dp))
                            Text(if (previewing) "Stop" else "Preview", style = MaterialTheme.typography.labelLarge)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(
                            onClick = {
                                stopPreview()
                                onDismiss()
                            },
                            enabled = !saving,
                        ) {
                            Text("Cancel")
                        }
                        Button(
                            onClick = {
                                stopPreview()
                                statusError = null
                                saving = true
                                scope.launch {
                                    val outcome = RingtoneMaker.createAndApply(
                                        context = context,
                                        song = song,
                                        startMs = range.start.toLong(),
                                        endMs = range.endInclusive.toLong(),
                                        kind = selectedKind,
                                    )
                                    saving = false
                                    when (outcome) {
                                        is RingtoneOutcome.Applied -> {
                                            Toast.makeText(
                                                context,
                                                "Applied as ${outcome.kind.label}!",
                                                Toast.LENGTH_SHORT,
                                            ).show()
                                            onDismiss()
                                        }
                                        is RingtoneOutcome.SavedNeedsPermission -> {
                                            Toast.makeText(
                                                context,
                                                "Clip saved! Allow 'Modify system settings' to set as default ${outcome.kind.label}.",
                                                Toast.LENGTH_LONG,
                                            ).show()
                                            runCatching { context.startActivity(RingtoneMaker.writeSettingsIntent(context)) }
                                            onDismiss()
                                        }
                                        is RingtoneOutcome.Failed -> {
                                            statusError = outcome.reason
                                        }
                                    }
                                }
                            },
                            enabled = !saving,
                        ) {
                            if (saving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                )
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(if (saving) "Saving..." else "Save & Set")
                        }
                    }
                }
            }
        }
    }
}

private fun formatClipTime(ms: Long): String {
    val sec = (ms / 1000L).coerceAtLeast(0L)
    return String.format(Locale.ROOT, "%d:%02d", sec / 60L, sec % 60L)
}
