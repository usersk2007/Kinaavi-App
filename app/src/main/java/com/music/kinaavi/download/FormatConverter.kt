@file:OptIn(androidx.media3.common.util.UnstableApi::class)

package com.music.kinaavi.download

import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaMuxer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import com.music.kinaavi.data.DebugLog as Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import kotlin.coroutines.resume

/**
 * Converts audio/video files between formats using Media3 Transformer, and
 * merges separate audio + video streams by remuxing (stream copy) with
 * [MediaMuxer].
 *
 * Supported conversions:
 *  - Audio: AAC (M4A) via Transformer re-encode.
 *  - Video: MP4 (H.264 + AAC) and WebM (VP9 + Opus) via Transformer re-encode.
 *  - Merge: adaptive video-only + audio-only downloads into a single MP4 by
 *    stream copy — no re-encode, no quality loss.
 *
 * FLAC, MP3, OGG, WAV, OPUS (as a standalone encode) and MKV need an FFmpeg
 * build with libavformat/encoders, which this app does not ship; those formats
 * fail with a clear message instead of writing mislabeled bytes.
 */
object FormatConverter {

    private const val TAG = "Kinaavi"

    /**
     * Target audio format for conversion.
     */
    enum class AudioFormat(val label: String, val extension: String, val mimeType: String, val media3Supported: Boolean) {
        FLAC("FLAC", "flac", "audio/flac", false),
        MP3("MP3", "mp3", "audio/mpeg", false),
        AAC("AAC", "m4a", "audio/mp4", true),
        OGG("OGG", "ogg", "audio/ogg", false),
        WAV("WAV", "wav", "audio/x-wav", false),
        OPUS("OPUS", "opus", "audio/opus", false),
    }

    /**
     * Target video format for conversion.
     */
    enum class VideoFormat(val label: String, val extension: String, val mimeType: String, val media3Supported: Boolean) {
        MP4("MP4", "mp4", "video/mp4", true),
        WEBM("WebM", "webm", "video/webm", true),
        MKV("MKV", "mkv", "video/x-matroska", false),
    }

    /**
     * Conversion quality preset. The Transformer path uses the platform
     * encoders' default settings for the target mime type; the preset is
     * carried through the API for display/record purposes.
     */
    enum class QualityPreset(val label: String, val audioBitrate: Int?, val videoBitrate: Int?) {
        LOW("Low (128k audio)", 128_000, 1_000_000),
        MEDIUM("Medium (256k audio)", 256_000, 4_000_000),
        HIGH("High (320k audio)", 320_000, 8_000_000),
        LOSSLESS("Lossless (FLAC)", null, null),
        ORIGINAL("Original quality", null, null),
    }

    /**
     * Result of a conversion operation.
     */
    sealed interface ConversionResult {
        data class Success(val outputUri: Uri, val outputPath: String) : ConversionResult
        data class Failure(val error: String) : ConversionResult
    }

    /**
     * Convert an audio file to the target format.
     *
     * @param context Android context
     * @param inputUri Uri of the input file
     * @param format Target audio format
     * @param quality Quality preset
     * @param outputName Optional custom output filename (without extension)
     * @return ConversionResult with output URI on success
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun convertAudio(
        context: Context,
        inputUri: Uri,
        format: AudioFormat,
        quality: QualityPreset = QualityPreset.HIGH,
        outputName: String? = null,
    ): ConversionResult {
        if (!format.media3Supported) {
            return ConversionResult.Failure(
                "${format.label} conversion requires FFmpeg with libavformat/libswresample, which this build does not include. Use AAC instead."
            )
        }
        return convertWithMedia3Transformer(
            context = context,
            inputUri = inputUri,
            outputExtension = format.extension,
            audioMimeType = format.mimeType,
            videoMimeType = null,
            removeVideo = true,
            outputName = outputName,
        )
    }

    /**
     * Convert a video file to the target format.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun convertVideo(
        context: Context,
        inputUri: Uri,
        format: VideoFormat,
        quality: QualityPreset = QualityPreset.HIGH,
        outputName: String? = null,
    ): ConversionResult {
        if (!format.media3Supported) {
            return ConversionResult.Failure(
                "${format.label} conversion requires FFmpeg with libavformat, which this build does not include. Use MP4 or WebM instead."
            )
        }
        return convertWithMedia3Transformer(
            context = context,
            inputUri = inputUri,
            outputExtension = format.extension,
            audioMimeType = if (format == VideoFormat.MP4) MimeTypes.AUDIO_AAC else MimeTypes.AUDIO_OPUS,
            videoMimeType = if (format == VideoFormat.MP4) MimeTypes.VIDEO_H264 else MimeTypes.VIDEO_VP9,
            removeVideo = false,
            outputName = outputName,
        )
    }

    /**
     * Extract audio from a video file.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    suspend fun extractAudio(
        context: Context,
        inputUri: Uri,
        format: AudioFormat,
        quality: QualityPreset = QualityPreset.HIGH,
        outputName: String? = null,
    ): ConversionResult {
        if (!format.media3Supported) {
            return ConversionResult.Failure(
                "${format.label} extraction requires FFmpeg with libavformat/libswresample, which this build does not include. Use AAC instead."
            )
        }
        return convertWithMedia3Transformer(
            context = context,
            inputUri = inputUri,
            outputExtension = format.extension,
            audioMimeType = format.mimeType,
            videoMimeType = null,
            removeVideo = true,
            outputName = outputName,
        )
    }

    /**
     * Merge separate audio and video files into a single container by stream
     * copy (no re-encode). MP4 only: [MediaMuxer] cannot write WebM/MKV.
     * Used to combine an adaptive video-only stream with its audio-only
     * companion into one playable file.
     */
    suspend fun mergeAudioVideo(
        context: Context,
        videoUri: Uri,
        audioUri: Uri,
        format: VideoFormat = VideoFormat.MP4,
        quality: QualityPreset = QualityPreset.HIGH,
        outputName: String? = null,
    ): ConversionResult = withContext(Dispatchers.IO) {
        if (format != VideoFormat.MP4) {
            return@withContext ConversionResult.Failure(
                "Merging separate audio/video streams supports MP4 only (MediaMuxer cannot write ${format.label})."
            )
        }
        val outDir = File(context.cacheDir, "merged").apply { mkdirs() }
        val base = outputName ?: "kinaavi-merged-${System.currentTimeMillis()}"
        val out = File(outDir, "$base.mp4")
        runCatching {
            remux(context, videoUri, audioUri, out)
            if (out.length() <= 0L) error("Merged file is empty")
            ConversionResult.Success(Uri.fromFile(out), out.absolutePath)
        }.getOrElse { e ->
            Log.w(TAG, "audio/video merge failed", e)
            out.delete()
            ConversionResult.Failure("Could not merge audio and video: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /**
     * Stream-copy the video track of [videoUri] and the audio track of
     * [audioUri] into [out] (MP4), interleaved by presentation time so the
     * muxer sees increasing timestamps.
     */
    private fun remux(context: Context, videoUri: Uri, audioUri: Uri, out: File) {
        val videoExtractor = MediaExtractor()
        val audioExtractor = MediaExtractor()
        var muxer: MediaMuxer? = null
        try {
            videoExtractor.setDataSource(context, videoUri, null)
            audioExtractor.setDataSource(context, audioUri, null)
            val videoTrack = pickTrack(videoExtractor, "video/")
            val audioTrack = pickTrack(audioExtractor, "audio/")
            require(videoTrack >= 0) { "No video track in video stream" }
            require(audioTrack >= 0) { "No audio track in audio stream" }
            muxer = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            videoExtractor.selectTrack(videoTrack)
            audioExtractor.selectTrack(audioTrack)
            val videoMux = muxer.addTrack(videoExtractor.getTrackFormat(videoTrack))
            val audioMux = muxer.addTrack(audioExtractor.getTrackFormat(audioTrack))
            muxer.start()

            val video = TrackReader(videoExtractor, videoMux)
            val audio = TrackReader(audioExtractor, audioMux)
            while (!video.done || !audio.done) {
                val next = when {
                    video.done -> audio
                    audio.done -> video
                    video.nextPts <= audio.nextPts -> video
                    else -> audio
                }
                next.writeNext(muxer)
            }
            muxer.stop()
        } finally {
            runCatching { muxer?.release() }
            runCatching { videoExtractor.release() }
            runCatching { audioExtractor.release() }
        }
    }

    private fun pickTrack(extractor: MediaExtractor, mimePrefix: String): Int {
        for (i in 0 until extractor.trackCount) {
            val mime = extractor.getTrackFormat(i).getString(MediaFormatMimeKey) ?: continue
            if (mime.startsWith(mimePrefix)) return i
        }
        return -1
    }

    private const val MediaFormatMimeKey = "mime"

    /** One input track being drained into the muxer, smallest-PTS-first. */
    private class TrackReader(
        private val extractor: MediaExtractor,
        private val muxTrack: Int,
    ) {
        private val buffer: ByteBuffer = ByteBuffer.allocate(2 * 1024 * 1024)
        private var size: Int = extractor.readSampleData(buffer, 0)
        private val firstPts: Long = if (size >= 0) extractor.sampleTime else 0L

        val done: Boolean get() = size < 0
        val nextPts: Long get() = if (done) Long.MAX_VALUE else (extractor.sampleTime - firstPts).coerceAtLeast(0L)

        fun writeNext(muxer: MediaMuxer) {
            if (done) return
            val extractorFlags = extractor.sampleFlags
            if (extractorFlags and MediaExtractor.SAMPLE_FLAG_ENCRYPTED != 0) {
                // Encrypted samples cannot be remuxed; drop and move on.
                extractor.advance()
                buffer.clear()
                size = extractor.readSampleData(buffer, 0)
                return
            }
            // BufferInfo flags and extractor sample flags are different
            // constant sets with overlapping values — map them explicitly.
            var flags = 0
            if (extractorFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) {
                flags = flags or MediaCodec.BUFFER_FLAG_KEY_FRAME
            }
            if (extractorFlags and MediaExtractor.SAMPLE_FLAG_PARTIAL_FRAME != 0) {
                flags = flags or MediaCodec.BUFFER_FLAG_PARTIAL_FRAME
            }
            val info = MediaCodec.BufferInfo()
            info.offset = 0
            info.size = size
            info.presentationTimeUs = nextPts
            info.flags = flags
            runCatching { muxer.writeSampleData(muxTrack, buffer, info) }
            extractor.advance()
            buffer.clear()
            size = extractor.readSampleData(buffer, 0)
        }
    }

    /**
     * Convert using Media3 Transformer (supports MP4, WebM, AAC, Opus in
     * MP4/WebM). Runs the export on the main thread, as Transformer requires,
     * mirroring the lyrics-share export in the player.
     */
    @androidx.annotation.OptIn(UnstableApi::class)
    private suspend fun convertWithMedia3Transformer(
        context: Context,
        inputUri: Uri,
        outputExtension: String,
        audioMimeType: String?,
        videoMimeType: String?,
        removeVideo: Boolean = false,
        outputName: String? = null,
    ): ConversionResult {
        val outDir = File(context.cacheDir, "converted").apply { mkdirs() }
        val baseName = outputName ?: "kinaavi-converted"
        val out = File(outDir, "$baseName-${System.currentTimeMillis()}.$outputExtension")

        val item = EditedMediaItem.Builder(MediaItem.fromUri(inputUri))
            .apply { if (removeVideo) setRemoveVideo(true) }
            .build()
        val composition = Composition.Builder(
            listOf(EditedMediaItemSequence.Builder(item).build())
        ).build()

        val succeeded = withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { cont ->
                val builder = Transformer.Builder(context)
                if (audioMimeType != null) builder.setAudioMimeType(audioMimeType)
                if (videoMimeType != null) builder.setVideoMimeType(videoMimeType)
                val transformer = builder
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (cont.isActive) cont.resume(true)
                        }

                        override fun onError(
                            composition: Composition,
                            exportResult: ExportResult,
                            exportException: ExportException,
                        ) {
                            Log.w(TAG, "format conversion failed ($outputExtension)", exportException)
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                    .build()
                out.delete()
                transformer.start(composition, out.path)
                cont.invokeOnCancellation {
                    Handler(Looper.getMainLooper()).post { transformer.cancel() }
                }
            }
        }

        return if (succeeded && out.isFile && out.length() > 0L) {
            ConversionResult.Success(Uri.fromFile(out), out.absolutePath)
        } else {
            out.delete()
            ConversionResult.Failure("Conversion to .$outputExtension failed on this device.")
        }
    }

    /**
     * Check if a format conversion is supported with current build.
     */
    fun isConversionSupported(format: AudioFormat): Boolean = format.media3Supported

    fun isConversionSupported(format: VideoFormat): Boolean = format.media3Supported

    /**
     * Get the output file path for a conversion.
     */
    fun getOutputPath(context: Context, inputName: String, outputExtension: String, customName: String? = null): String {
        val baseName = customName ?: inputName.substringBeforeLast('.').takeIf { it.isNotBlank() } ?: inputName
        val downloadsDir = File(context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS)?.absolutePath ?: context.filesDir.absolutePath)
        return File(downloadsDir, "$baseName.$outputExtension").absolutePath
    }
}
