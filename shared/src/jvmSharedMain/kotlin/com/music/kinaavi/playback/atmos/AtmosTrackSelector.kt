package com.music.kinaavi.playback.atmos

import com.music.kinaavi.data.sources.ForcedAtmosPolicy
import com.music.kinaavi.data.sources.QualityBadge
import com.music.kinaavi.data.sources.StreamFormat

sealed class TrackDecision {
    object AcceptAtmos : TrackDecision()
    object AcceptLossless : TrackDecision()
    object AcceptStandard : TrackDecision()
    object DeclineUnsupported : TrackDecision()
}

data class TrackSelection(
    val decision: TrackDecision,
    val encoding: Int,
    val channelCount: Int,
    val bitPerfect: Boolean,
    val spatialize: Boolean,
    val badge: QualityBadge,
)

object AtmosTrackSelector {
    private val ATMOS_CODECS = setOf("eac3-joc", "ec3-joc", "dolby-atmos", "ac4", "ac-4", "atmos")
    private val ATMOS_CAPABLE_CODECS = setOf("eac3", "ec-3", "ec3")
    private val LOSSLESS_CODECS = setOf("flac", "alac", "wav", "aiff", "ape", "wv", "dsf", "dff", "pcm", "pcm_s16le", "pcm_s24le", "pcm_f32le")

    fun select(
        format: StreamFormat,
        deviceSupportsAtmos: Boolean,
        bitPerfectReady: Boolean,
    ): TrackSelection {
        val codec = format.codec ?: ""
        val lower = codec.lowercase()
        val isAtmos = lower in ATMOS_CODECS || lower in ATMOS_CAPABLE_CODECS
        val lossless = lower in LOSSLESS_CODECS
        val badge = ForcedAtmosPolicy.badgeFor(format)
        val encoding = when {
            lower == "eac3-joc" || lower == "ec3-joc" -> TrackSelectionPolicy.ENCODING_E_AC3_JOC
            lower == "ac4" || lower == "ac-4" || lower == "atmos" -> TrackSelectionPolicy.ENCODING_AC4
            lower == "flac" -> TrackSelectionPolicy.ENCODING_FLAC
            lower == "alac" -> TrackSelectionPolicy.ENCODING_ALAC
            else -> 0
        }
        val channels = format.codec?.let { if (it in ATMOS_CODECS) 6 else 2 } ?: 2

        return when {
            isAtmos && deviceSupportsAtmos && !bitPerfectReady ->
                TrackSelection(TrackDecision.AcceptAtmos, encoding, channels, bitPerfect = true, spatialize = false, badge = badge)
            isAtmos ->
                TrackSelection(TrackDecision.AcceptAtmos, encoding, channels, bitPerfect = false, spatialize = true, badge = badge)
            lossless && bitPerfectReady ->
                TrackSelection(TrackDecision.AcceptLossless, encoding, channels, bitPerfect = true, spatialize = false, badge = badge)
            lossless ->
                TrackSelection(TrackDecision.AcceptLossless, encoding, channels, bitPerfect = false, spatialize = false, badge = badge)
            else ->
                TrackSelection(TrackDecision.AcceptStandard, encoding, channels, bitPerfect = false, spatialize = false, badge = badge)
        }
    }

    fun declineIfUnsupported(format: StreamFormat, deviceSupportsCodec: Boolean): Boolean =
        !deviceSupportsCodec && (format.codec?.lowercase() in ATMOS_CODECS || format.codec?.lowercase() in ATMOS_CAPABLE_CODECS)
}