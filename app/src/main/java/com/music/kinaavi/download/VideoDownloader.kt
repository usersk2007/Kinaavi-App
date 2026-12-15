package com.music.kinaavi.download

import com.music.kinaavi.data.DebugLog as Log
import com.music.kinaavi.data.Http
import com.music.kinaavi.data.MonotonicClock
import com.music.kinaavi.data.TrackLog
import com.music.kinaavi.data.innertube.StreamResolver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import okhttp3.Response
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import org.schabi.newpipe.extractor.stream.VideoStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap

/**
 * Downloads YouTube videos using NewPipe's video stream extraction.
 *
 * Two modes:
 *  - Progressive: single file containing both audio and video (up to 1080p typically)
 *  - Adaptive: separate audio and video streams, requires FFmpeg to merge (4K, high bitrate)
 *
 * Uses the same extraction gate as StreamResolver to avoid concurrent extraction
 * collapsing (Rhino JS parsing is CPU-bound and serialises).
 */
object VideoDownloader {

    private const val TAG = "Kinaavi"

    private const val BUFFER_BYTES = 64 * 1024
    private const val CHUNK_BYTES = 2L * 1024 * 1024

    /** Cache of extracted video streams, keyed by videoId. */
    private val videoStreamCache = ConcurrentHashMap<String, ExtractResult>()

    /**
     * Available video quality options for downloads.
     */
    enum class VideoQuality(val label: String, val maxHeight: Int, val preferAdaptive: Boolean) {
        LOW("360p", 360, false),
        MEDIUM("720p", 720, false),
        HIGH("1080p", 1080, false),
        ULTRA("4K", 2160, true),
        BEST("Best available", Int.MAX_VALUE, true)
    }

    /**
     * Video download format options.
     */
    enum class VideoFormat(val label: String, val extension: String, val mimeType: String) {
        MP4("MP4", "mp4", "video/mp4"),
        WEBM("WebM", "webm", "video/webm"),
        MKV("MKV", "mkv", "video/x-matroska")
    }

    /**
     * Audio-only download format options (for extracting audio from video).
     */
    enum class AudioFormat(val label: String, val extension: String, val mimeType: String) {
        OPUS("OPUS", "opus", "audio/opus"),
        AAC("AAC", "m4a", "audio/mp4"),
        MP3("MP3", "mp3", "audio/mpeg"),
        FLAC("FLAC", "flac", "audio/flac"),
        OGG("OGG", "ogg", "audio/ogg"),
        WAV("WAV", "wav", "audio/x-wav")
    }

    /**
     * Fetch all of [url] into [sink], for a direct video/audio URL.
     *
     * Uses ranged requests for googlevideo URLs (same pacing avoidance as audio).
     * For other hosts, uses a single GET.
     */
    suspend fun fetchDirect(
        url: String,
        headers: Map<String, String>,
        sink: OutputStream,
        onProgress: (written: Long, total: Long) -> Unit,
    ): Long = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url)
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .build()

        Http.client.newCall(request).execute().use { response ->
            if (response.code !in 200..299) error("Download failed (HTTP ${response.code})")
            val body = response.body ?: error("Download failed: empty response")
            val total = response.header("Content-Length")?.toLongOrNull()?.takeIf { it > 0 }
            val source = body.byteStream()
            val buffer = ByteArray(BUFFER_BYTES)
            var written = 0L

            while (true) {
                coroutineContext.ensureActive()
                val read = source.read(buffer)
                if (read == -1) break
                sink.write(buffer, 0, read)
                written += read
                if (total != null) onProgress(written, total)
            }
            sink.flush()

            if (total != null && written < total) {
                error("Download stopped at ${written}B of $total — try again")
            }
            if (written == 0L) error("Download failed: nothing was sent")
            Log.d(TAG, "fetched ${written}B directly")
            written
        }
    }

    /**
     * Extract video streams for [videoId] using NewPipe.
     * Returns both progressive (audio+video) and adaptive (separate) streams.
     */
    suspend fun extractVideoStreams(videoId: String): ExtractResult = withContext(Dispatchers.IO) {
        val cached = videoStreamCache[videoId]
        if (cached != null) {
            cached
        } else {
            val waited = MonotonicClock.nowMs()
            val extractor = ServiceList.YouTube.getStreamExtractor(
                "https://www.youtube.com/watch?v=$videoId",
            )
            extractor.fetchPage()

            val progressive = extractor.videoStreams
                .filter {
                    !it.content.isNullOrBlank() &&
                    it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
                }
                .sortedByDescending { it.bitrate }

            val adaptiveVideo = extractor.videoOnlyStreams
                .filter {
                    !it.content.isNullOrBlank() &&
                    it.deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP
                }
                .sortedByDescending { it.bitrate }

            val adaptiveAudio = extractor.audioStreams
                .filter {
                    !it.content.isNullOrBlank() &&
                    it.deliveryMethod != DeliveryMethod.PROGRESSIVE_HTTP
                }
                .sortedByDescending { it.averageBitrate }

            TrackLog.d(
                TAG,
                "NewPipe extracted ${progressive.size} progressive, ${adaptiveVideo.size} adaptive video, ${adaptiveAudio.size} adaptive audio streams for $videoId " +
                "(extraction held ${MonotonicClock.nowMs() - waited}ms)"
            )

            val result = ExtractResult(progressive, adaptiveVideo, adaptiveAudio)
            videoStreamCache[videoId] = result
            result
        }
    }

    /**
     * Pick the best progressive stream matching [quality] and [format].
     */
    fun pickProgressiveStream(
        streams: List<VideoStream>,
        quality: VideoQuality,
        format: VideoFormat
    ): VideoStream? {
        val matching = streams.filter { stream ->
            val height = stream.height ?: 0
            val fmt = stream.format
            val mimeType = fmt?.mimeType?.lowercase() ?: ""
            val formatMatches = when (format) {
                VideoFormat.MP4 -> mimeType.contains("mp4") || mimeType.contains("mpeg")
                VideoFormat.WEBM -> mimeType.contains("webm")
                VideoFormat.MKV -> false // MKV requires merging, not a native format
            }
            height <= quality.maxHeight && formatMatches
        }
        return matching.maxByOrNull { it.bitrate }
    }

    /**
     * Pick the best adaptive video + audio pair matching [quality] and [format].
     */
    fun pickAdaptivePair(
        adaptiveVideo: List<VideoStream>,
        adaptiveAudio: List<AudioStream>,
        quality: VideoQuality,
        format: VideoFormat
    ): Pair<VideoStream, AudioStream>? {
        val matchingVideo = adaptiveVideo.filter { stream ->
            val height = stream.height ?: 0
            val fmt = stream.format
            val mimeType = fmt?.mimeType?.lowercase() ?: ""
            val formatMatches = when (format) {
                VideoFormat.MP4 -> mimeType.contains("mp4") || mimeType.contains("mpeg")
                VideoFormat.WEBM -> mimeType.contains("webm")
                VideoFormat.MKV -> true // MKV can contain any codec
            }
            height <= quality.maxHeight && formatMatches
        }
        val bestVideo = matchingVideo.maxByOrNull { it.bitrate } ?: return null
        val bestAudio = adaptiveAudio.maxByOrNull { it.averageBitrate } ?: return null
        return bestVideo to bestAudio
    }

    /**
     * Download a progressive video stream to [sink].
     */
    suspend fun downloadProgressive(
        stream: VideoStream,
        sink: OutputStream,
        onProgress: (written: Long, total: Long) -> Unit,
    ): Long {
        val headers = StreamResolver.mediaHeadersFor(stream.content)
        return fetchDirect(stream.content, headers, sink, onProgress)
    }

    /**
     * Download an adaptive video stream to [sink].
     */
    suspend fun downloadAdaptiveVideo(
        stream: VideoStream,
        sink: OutputStream,
        onProgress: (written: Long, total: Long) -> Unit,
    ): Long {
        val headers = StreamResolver.mediaHeadersFor(stream.content)
        return fetchDirect(stream.content, headers, sink, onProgress)
    }

    /**
     * Download an adaptive audio stream to [sink].
     */
    suspend fun downloadAdaptiveAudio(
        stream: AudioStream,
        sink: OutputStream,
        onProgress: (written: Long, total: Long) -> Unit,
    ): Long {
        val headers = StreamResolver.mediaHeadersFor(stream.content)
        return fetchDirect(stream.content, headers, sink, onProgress)
    }

    /**
     * Result of video stream extraction.
     */
    data class ExtractResult(
        val progressive: List<VideoStream>,
        val adaptiveVideo: List<VideoStream>,
        val adaptiveAudio: List<AudioStream>,
    )
}