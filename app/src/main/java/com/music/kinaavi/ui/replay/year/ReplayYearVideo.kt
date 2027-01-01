package com.music.kinaavi.ui.replay.year

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.Clock
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.BitmapOverlay
import androidx.media3.effect.OverlayEffect
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import androidx.media3.datasource.DataSourceBitmapLoader
import com.music.kinaavi.data.DebugLog as Log
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** 1080x1920 story frame for the exported Replay video. */
internal const val REPLAY_VIDEO_WIDTH = 1080
internal const val REPLAY_VIDEO_HEIGHT = 1920

/** How long each card holds in the exported video. */
internal const val REPLAY_SLIDE_MS = 3_600L

private const val FRAME_RATE = 30
private const val TRANSITION_MS = 450L
private const val VIDEO_BITRATE = 8_000_000
private const val TAG = "ReplayYearVideo"

/**
 * Draws the captured story cards into a rolling 9:16 film: each card holds
 * with a slow push-in, and cards cross-dissolve into the next. One bitmap is
 * reused in place; frames are decoded lazily and only the neighbours are kept
 * in memory so a long year doesn't hold a dozen 1080x1920 bitmaps at once.
 */
@OptIn(UnstableApi::class)
private class ReplayYearOverlay(
    private val frames: List<File>,
    private val perSlideMs: Long,
    private val width: Int,
    private val height: Int,
) : BitmapOverlay() {
    private val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val loaded = HashMap<Int, Bitmap>()
    private val dest = RectF()
    private var drawnAt: Long = Long.MIN_VALUE

    private fun frame(index: Int): Bitmap? {
        if (index !in frames.indices) return null
        loaded[index]?.let { if (!it.isRecycled) return it }
        val keep = setOf(index - 1, index, index + 1)
        for (key in loaded.keys.toList()) {
            if (key !in keep) loaded.remove(key)?.let { if (!it.isRecycled) it.recycle() }
        }
        val decoded = runCatching { BitmapFactory.decodeFile(frames[index].path) }.getOrNull() ?: return null
        loaded[index] = decoded
        return decoded
    }

    private fun drawCard(canvas: Canvas, card: Bitmap, zoom: Float, alpha: Float) {
        canvas.save()
        val cx = width / 2f
        val cy = height / 2f
        canvas.scale(zoom, zoom, cx, cy)
        dest.set(0f, 0f, width.toFloat(), height.toFloat())
        paint.alpha = (alpha.coerceIn(0f, 1f) * 255f).toInt()
        canvas.drawBitmap(card, null, dest, paint)
        canvas.restore()
        paint.alpha = 255
    }

    override fun getBitmap(presentationTimeUs: Long): Bitmap {
        val tMs = (presentationTimeUs / 1000L).coerceAtLeast(0L)
        if (tMs == drawnAt) return bitmap
        drawnAt = tMs
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.BLACK)
        val lastIndex = frames.lastIndex
        if (lastIndex < 0) return bitmap
        val slideIndex = ((tMs / perSlideMs).toInt()).coerceIn(0, lastIndex)
        val within = (tMs - slideIndex * perSlideMs).coerceAtLeast(0L)
        val progress = (within.toFloat() / perSlideMs).coerceIn(0f, 1f)
        // Slow push-in across each card so the still feels alive.
        val zoom = 1.0f + 0.05f * progress
        val entering = within < TRANSITION_MS && slideIndex > 0
        if (entering) {
            frame(slideIndex - 1)?.let { previous ->
                drawCard(canvas, previous, 1.05f, 1f)
            }
            val alpha = within.toFloat() / TRANSITION_MS
            frame(slideIndex)?.let { current ->
                // Fade in over the outgoing card, starting slightly zoomed in.
                drawCard(canvas, current, 1.08f - 0.08f * alpha, alpha)
            }
        } else {
            frame(slideIndex)?.let { current ->
                drawCard(canvas, current, zoom, 1f)
            }
        }
        return bitmap
    }
}

/**
 * Renders the captured card PNGs [frames] into an H.264 MP4 at [out].
 *
 * Reuses the same Media3 Transformer pipeline as the lyrics share video: a
 * dark still spans the whole timeline at 30fps and the overlay paints each
 * story card (with motion and cross-dissolves) over it. Silent, so it exports
 * anywhere and plays in any gallery or story uploader.
 */
@OptIn(UnstableApi::class)
internal suspend fun exportReplayYearVideo(
    context: Context,
    frames: List<File>,
    out: File,
): Boolean {
    if (frames.isEmpty()) return false
    val totalMs = REPLAY_SLIDE_MS * frames.size
    val folder = out.parentFile ?: return false
    folder.mkdirs()
    val base = File(folder, "replay-base.png")
    val baseOk = withContext(Dispatchers.IO) {
        runCatching {
            val bitmap = Bitmap.createBitmap(REPLAY_VIDEO_WIDTH, REPLAY_VIDEO_HEIGHT, Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(Color.BLACK)
            base.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
            true
        }.getOrDefault(false)
    }
    if (!baseOk) return false

    val overlay = ReplayYearOverlay(frames, REPLAY_SLIDE_MS, REPLAY_VIDEO_WIDTH, REPLAY_VIDEO_HEIGHT)
    val still = EditedMediaItem.Builder(
        MediaItem.Builder()
            .setUri(Uri.fromFile(base))
            .setMimeType(MimeTypes.IMAGE_PNG)
            .setImageDurationMs(totalMs)
            .build(),
    )
        .setFrameRate(FRAME_RATE)
        .build()
    val sequence = EditedMediaItemSequence.Builder(still).build()
    val composition = Composition.Builder(listOf(sequence))
        .setEffects(Effects(emptyList(), listOf(OverlayEffect(listOf(overlay)))))
        .build()

    return withContext(Dispatchers.Main) {
        suspendCancellableCoroutine { cont ->
            val transformer = Transformer.Builder(context)
                .setVideoMimeType(MimeTypes.VIDEO_H264)
                .setAssetLoaderFactory(
                    DefaultAssetLoaderFactory(
                        context,
                        DefaultDecoderFactory.Builder(context).build(),
                        Clock.DEFAULT,
                        DefaultMediaSourceFactory(context),
                        DataSourceBitmapLoader(context),
                    ),
                )
                .setEncoderFactory(
                    DefaultEncoderFactory.Builder(context)
                        .setRequestedVideoEncoderSettings(
                            VideoEncoderSettings.Builder().setBitrate(VIDEO_BITRATE).build(),
                        )
                        .build(),
                )
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        if (cont.isActive) cont.resume(true)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        Log.w(TAG, "replay video export failed", exportException)
                        if (cont.isActive) cont.resume(false)
                    }
                })
                .build()
            out.delete()
            transformer.start(composition, out.path)
            cont.invokeOnCancellation { Handler(Looper.getMainLooper()).post { transformer.cancel() } }
        }
    }
}
