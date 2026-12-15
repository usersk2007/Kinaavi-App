package com.music.kinaavi.download

import com.music.kinaavi.data.download.DownloadTarget
import com.music.kinaavi.data.download.UniversalAudioFormat
import com.music.kinaavi.data.download.UniversalDownloadRequest
import com.music.kinaavi.data.download.UniversalVideoFormat

object UniversalDownloadPlanner {

    enum class Strategy {
        STREAM_COPY,
        TRANSFORMER_ENCODE,
        LYRICS_ONLY,
        UNSUPPORTED,
    }

    data class PlannedDownload(
        val strategy: Strategy,
        val videoFormat: FormatConverter.VideoFormat? = null,
        val audioFormat: FormatConverter.AudioFormat? = null,
        val quality: FormatConverter.QualityPreset = FormatConverter.QualityPreset.LOSSLESS,
        val reason: String = "",
    )

    fun planFor(request: UniversalDownloadRequest, sourceExtension: String): PlannedDownload {
        val source = sourceExtension.lowercase().trimStart('.')
        return when (request.target) {
            DownloadTarget.LYRICS_ONLY -> PlannedDownload(strategy = Strategy.LYRICS_ONLY)
            DownloadTarget.VIDEO -> planVideo(request, source)
            DownloadTarget.AUDIO -> planAudio(request, source)
        }
    }

    private fun planVideo(request: UniversalDownloadRequest, source: String): PlannedDownload =
        when (request.videoFormat) {
            UniversalVideoFormat.MP4 -> PlannedDownload(
                strategy = if (source in setOf("mp4", "mov", "m4v")) Strategy.STREAM_COPY else Strategy.TRANSFORMER_ENCODE,
                videoFormat = FormatConverter.VideoFormat.MP4,
            )
            UniversalVideoFormat.WEBM -> PlannedDownload(
                strategy = if (source == "webm") Strategy.STREAM_COPY else Strategy.TRANSFORMER_ENCODE,
                videoFormat = FormatConverter.VideoFormat.WEBM,
            )
            else -> PlannedDownload(
                strategy = Strategy.UNSUPPORTED,
                reason = "${request.videoFormat.extension.uppercase()} muxing is not available in this build — choose MP4 or WebM, or keep the source file as-is.",
            )
        }

    private fun planAudio(request: UniversalDownloadRequest, source: String): PlannedDownload {
        val target = request.audioFormat
        val sameContainer = source == target.extension ||
            (target == UniversalAudioFormat.ALAC && source == "alac")
        if (sameContainer) {
            return PlannedDownload(
                strategy = Strategy.STREAM_COPY,
                audioFormat = converterFormatFor(target),
            )
        }
        return when (target) {
            UniversalAudioFormat.M4A -> PlannedDownload(
                strategy = Strategy.TRANSFORMER_ENCODE,
                audioFormat = FormatConverter.AudioFormat.AAC,
                quality = FormatConverter.QualityPreset.HIGH,
            )
            UniversalAudioFormat.ALAC -> PlannedDownload(
                strategy = Strategy.UNSUPPORTED,
                reason = "ALAC re-encode needs an encoder this build does not ship — download the source M4A/FLAC instead.",
            )
            else -> PlannedDownload(
                strategy = Strategy.UNSUPPORTED,
                reason = "${target.name} encoding needs an encoder this build does not ship — the original stream is kept untouched.",
            )
        }
    }

    private fun converterFormatFor(target: UniversalAudioFormat): FormatConverter.AudioFormat? = when (target) {
        UniversalAudioFormat.FLAC -> FormatConverter.AudioFormat.FLAC
        UniversalAudioFormat.ALAC, UniversalAudioFormat.M4A -> FormatConverter.AudioFormat.AAC
        UniversalAudioFormat.WAV -> FormatConverter.AudioFormat.WAV
        UniversalAudioFormat.OPUS -> FormatConverter.AudioFormat.OPUS
        UniversalAudioFormat.OGG -> FormatConverter.AudioFormat.OGG
        UniversalAudioFormat.MP3 -> FormatConverter.AudioFormat.MP3
        UniversalAudioFormat.AIFF, UniversalAudioFormat.WMA -> null
    }
}
