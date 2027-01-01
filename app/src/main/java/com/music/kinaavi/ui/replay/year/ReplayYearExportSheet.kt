package com.music.kinaavi.ui.replay.year

import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.music.kinaavi.R
import com.music.kinaavi.ui.player.saveVideoToGallery
import com.music.kinaavi.ui.player.shareVideoIntent
import com.music.kinaavi.ui.replay.ShareAction
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private sealed interface ExportPhase {
    data class Preparing(val card: Int, val total: Int) : ExportPhase
    data object Encoding : ExportPhase
    data object Ready : ExportPhase
    data object Failed : ExportPhase
}

/**
 * Turns the whole year story into a downloadable, shareable 1080x1920 MP4.
 *
 * Each card is composed full-size off-screen with [YearCardStill] and read back
 * from a graphics layer into a PNG (the same capture the single-card share
 * sheet uses); after every card has been captured they are handed to the
 * Media3 Transformer encoder in [ReplayYearVideo.kt], which adds the motion
 * and cross-dissolves. The result can be saved to Movies/Kinaavi or sent on.
 */
@Composable
fun ReplayYearExportSheet(year: ReplayYear, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    val density = LocalDensity.current.density

    var phase by remember { mutableStateOf<ExportPhase>(ExportPhase.Preparing(1, year.slides.size)) }
    var captureSlide by remember { mutableStateOf<YearSlide?>(year.slides.first()) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var video by remember { mutableStateOf<File?>(null) }
    var saved by remember { mutableStateOf(false) }

    val cardWidthDp = (REPLAY_VIDEO_WIDTH / density).dp
    val cardHeightDp = (REPLAY_VIDEO_HEIGHT / density).dp

    LaunchedEffect(year) {
        val slides = year.slides
        val frames = mutableListOf<File>()
        val dir = File(context.cacheDir, "replay-export/${year.year}").apply {
            runCatching { deleteRecursively() }
            mkdirs()
        }
        var failed = false
        for ((i, slide) in slides.withIndex()) {
            phase = ExportPhase.Preparing(i + 1, slides.size)
            captureSlide = slide
            // Two frames so the card is composed at the new slide, then a
            // settle window for artwork and the palette to arrive from cache.
            withFrameNanos { }
            delay(if (i == 0) FIRST_SETTLE_MS else SETTLE_MS)
            withFrameNanos { }
            withFrameNanos { }
            val file = File(dir, String.format(Locale.ROOT, "frame-%02d.png", i))
            val ok = runCatching {
                val image = layer.toImageBitmap().asAndroidBitmap()
                withContext(Dispatchers.IO) {
                    FileOutputStream(file).use { out ->
                        image.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
            }.getOrDefault(false)
            if (!ok) {
                failed = true
                break
            }
            frames += file
            if (i == 0) {
                // Show the first captured card as the preview thumbnail.
                preview = runCatching {
                    val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = 4 }
                    android.graphics.BitmapFactory.decodeFile(file.path, options)
                }.getOrNull()
            }
        }
        captureSlide = null
        if (failed || frames.isEmpty()) {
            phase = ExportPhase.Failed
            return@LaunchedEffect
        }
        phase = ExportPhase.Encoding
        val out = File(File(context.cacheDir, "shared").apply { mkdirs() }, "replay-${year.year}.mp4")
        val ok = exportReplayYearVideo(context, frames, out)
        if (ok) {
            video = out
            phase = ExportPhase.Ready
        } else {
            phase = ExportPhase.Failed
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.replay_export_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Text(
            text = stringResource(R.string.replay_export_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        // Preview: either the first captured still once encoding has begun, or
        // the live full-size card being captured (shrunk into this box).
        BoxWithConstraints(
            Modifier
                .fillMaxWidth(0.42f)
                .align(Alignment.CenterHorizontally)
                .aspectRatio(REPLAY_VIDEO_WIDTH.toFloat() / REPLAY_VIDEO_HEIGHT.toFloat())
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val captured = preview
            val slide = captureSlide
            when {
                phase == ExportPhase.Ready && captured != null -> {
                    Image(
                        bitmap = captured.asImageBitmap(),
                        contentDescription = stringResource(R.string.your_replay),
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                slide != null -> {
                    val scale = maxWidth / cardWidthDp
                    YearCardStill(
                        year = year,
                        slide = slide,
                        modifier = Modifier
                            .requiredSize(cardWidthDp, cardHeightDp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            }
                            .clipToBounds(),
                    )
                    if (phase is ExportPhase.Preparing) {
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    }
                }
                phase == ExportPhase.Encoding -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                else -> Image(
                    painter = androidx.compose.ui.res.painterResource(R.drawable.ic_logo),
                    contentDescription = null,
                    modifier = Modifier.fillMaxWidth(0.55f),
                )
            }
        }

        Spacer(Modifier.height(14.dp))
        Text(
            text = when (val p = phase) {
                is ExportPhase.Preparing -> stringResource(R.string.replay_export_preparing, p.card, p.total)
                ExportPhase.Encoding -> stringResource(R.string.replay_export_encoding)
                ExportPhase.Ready -> stringResource(R.string.replay_export_ready)
                ExportPhase.Failed -> stringResource(R.string.replay_export_failed)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (phase == ExportPhase.Failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )

        Spacer(Modifier.height(18.dp))

        val ready = phase == ExportPhase.Ready && video != null
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShareAction(
                label = if (saved) stringResource(R.string.saved) else stringResource(R.string.save),
                icon = Icons.Rounded.Download,
                accent = false,
                enabled = ready && !saved,
                modifier = Modifier.weight(1f),
            ) {
                val file = video ?: return@ShareAction
                scope.launch {
                    saved = saveVideoToGallery(
                        context = context,
                        video = file,
                        label = "${year.year}-replay",
                        prefix = "kinaavi-replay",
                    )
                }
            }
            ShareAction(
                label = stringResource(R.string.share),
                icon = Icons.Rounded.IosShare,
                accent = true,
                enabled = ready,
                modifier = Modifier.weight(1f),
            ) {
                val file = video ?: return@ShareAction
                val intent = shareVideoIntent(context, file) ?: return@ShareAction
                context.startActivity(
                    Intent.createChooser(intent, context.getString(R.string.share_your_replay)),
                )
                onDismiss()
            }
        }
    }
}

private const val FIRST_SETTLE_MS = 1_400L
private const val SETTLE_MS = 900L
