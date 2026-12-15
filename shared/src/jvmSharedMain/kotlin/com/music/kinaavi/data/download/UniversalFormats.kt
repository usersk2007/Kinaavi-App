package com.music.kinaavi.data.download

enum class UniversalVideoFormat(val extension: String, val mimeType: String) {
    MP4("mp4", "video/mp4"),
    MKV("mkv", "video/x-matroska"),
    WEBM("webm", "video/webm"),
    MOV("mov", "video/quicktime"),
    AVI("avi", "video/x-msvideo"),
    TS("ts", "video/mp2t"),
    THREE_GP("3gp", "video/3gpp"),
}

enum class UniversalAudioFormat(val extension: String, val mimeType: String, val lossless: Boolean) {
    FLAC("flac", "audio/flac", true),
    ALAC("m4a", "audio/mp4", true),
    WAV("wav", "audio/x-wav", true),
    M4A("m4a", "audio/mp4", false),
    OPUS("opus", "audio/opus", false),
    OGG("ogg", "audio/ogg", false),
    MP3("mp3", "audio/mpeg", false),
    AIFF("aiff", "audio/aiff", true),
    WMA("wma", "audio/x-ms-wma", false),
}

enum class LyricsFileFormat(val extension: String) {
    LRC("lrc"),
    ENHANCED_LRC("lrc"),
    TTML("ttml"),
    SRT("srt"),
    VTT("vtt"),
    ASS("ass"),
    TXT("txt"),
}

enum class VideoQualityTier(val height: Int, val label: String) {
    P144(144, "144p"),
    P240(240, "240p"),
    P360(360, "360p"),
    P480(480, "480p"),
    P720(720, "720p"),
    P1080(1080, "1080p"),
    P1440(1440, "1440p"),
    P2160(2160, "2160p 4K"),
    P4320(4320, "4320p 8K"),
    P8640(8640, "8640p 16K");

    companion object {
        val ascending: List<VideoQualityTier> = entries.sortedBy { it.height }

        fun fromHeight(height: Int): VideoQualityTier {
            val exactOrBelow = ascending.lastOrNull { it.height <= height }
            return exactOrBelow ?: ascending.first()
        }

        fun bestAvailable(heights: Collection<Int>): VideoQualityTier? =
            heights.maxOrNull()?.let { fromHeight(it) }
    }
}

data class VideoStreamInfo(
    val height: Int,
    val format: UniversalVideoFormat,
    val url: String,
    val bitrateKbps: Int = 0,
)

enum class DownloadTarget {
    VIDEO,
    AUDIO,
    LYRICS_ONLY,
}

enum class LyricsAttachment {
    EMBED,
    SEPARATE,
    BOTH,
    NONE,
}

data class UniversalDownloadRequest(
    val target: DownloadTarget = DownloadTarget.AUDIO,
    val videoFormat: UniversalVideoFormat = UniversalVideoFormat.MP4,
    val videoTier: VideoQualityTier? = null,
    val audioFormat: UniversalAudioFormat = UniversalAudioFormat.FLAC,
    val lyricsFormat: LyricsFileFormat = LyricsFileFormat.LRC,
    val lyricsAttachment: LyricsAttachment = LyricsAttachment.BOTH,
    val embedCoverArt: Boolean = true,
)

object UniversalFormats {

    fun sortedStreams(streams: List<VideoStreamInfo>): List<VideoStreamInfo> =
        streams.sortedWith(compareBy<VideoStreamInfo> { it.height }.thenBy { it.bitrateKbps })

    fun pickVideoStream(request: UniversalDownloadRequest, streams: List<VideoStreamInfo>): VideoStreamInfo? {
        if (streams.isEmpty()) return null
        val sorted = sortedStreams(streams)
        val wanted = request.videoTier ?: return sorted.last()
        val atOrBelow = sorted.lastOrNull { it.height <= wanted.height }
        return atOrBelow ?: sorted.first()
    }

    fun requiresTranscode(sourceExtension: String, target: UniversalVideoFormat): Boolean =
        sourceExtension.lowercase().trimStart('.') != target.extension

    fun requiresTranscode(sourceExtension: String, target: UniversalAudioFormat): Boolean =
        sourceExtension.lowercase().trimStart('.') != target.extension

    fun outputExtension(request: UniversalDownloadRequest): String = when (request.target) {
        DownloadTarget.VIDEO -> request.videoFormat.extension
        DownloadTarget.AUDIO -> request.audioFormat.extension
        DownloadTarget.LYRICS_ONLY -> request.lyricsFormat.extension
    }
}
