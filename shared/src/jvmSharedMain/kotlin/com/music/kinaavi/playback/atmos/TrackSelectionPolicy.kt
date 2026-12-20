package com.music.kinaavi.playback.atmos

import com.music.kinaavi.data.sources.ForcedAtmosPolicy
import com.music.kinaavi.data.sources.QualityBadge
import com.music.kinaavi.data.sources.StreamFormat
import kotlin.math.roundToInt

/**
 * Pure, platform-independent codec priority policy for track selection.
 *
 * Priority order:
 *   1. Dolby Atmos / spatial (eac3-joc, ac4) — when spatializer is active
 *   2. Atmos-capable (eac3, ac3) — when spatializer is active
 *   3. Lossless (flac, alac, pcm) — when spatializer unavailable or lossless preferred
 *   4. High-bitrate lossy (mp4a-latm, opus, mp3) — fallback
 *
 * Zero Android dependencies: testable on the JVM gate. Used by
 * [AtmosTrackSelectorConfig] in :app to configure Media3 DefaultTrackSelector.
 */
object TrackSelectionPolicy {

    /** Native encoding IDs mirrored from libkinaavi_atmos.so / AtmosSpatializerNative. */
    const val ENCODING_E_AC3_JOC = 0x10000
    const val ENCODING_AC4 = 0x20000
    const val ENCODING_FLAC = 0x10001
    const val ENCODING_ALAC = 0x10002

    private val ATMOS_CODECS = setOf("eac3-joc", "ec3-joc", "dolby-atmos", "ac4", "ac-4", "atmos")
    private val ATMOS_CAPABLE_CODECS = setOf("eac3", "ec-3", "ec3", "ac3")
    private val LOSSLESS_CODECS = setOf("flac", "alac", "wav", "aiff", "ape", "wv", "dsf", "dff", "pcm", "pcm_s16le", "pcm_s24le", "pcm_f32le")

    fun isAtmosCodec(codec: String?): Boolean = codec?.lowercase() in ATMOS_CODECS
    fun isAtmosCapableCodec(codec: String?): Boolean = codec?.lowercase() in ATMOS_CAPABLE_CODECS
    fun isLosslessCodec(codec: String?): Boolean = codec?.lowercase() in LOSSLESS_CODECS

    /**
     * Selects the best format from [formats] given [spatializerActive] state.
     *
     * When the spatializer is active, Atmos codecs win. Otherwise lossless wins,
     * then high-bitrate fallback. Ties within a tier are broken by kbps.
     */
    fun selectBest(
        formats: List<StreamFormat>,
        spatializerActive: Boolean,
        losslessPreferred: Boolean = true,
    ): StreamFormat? {
        if (formats.isEmpty()) return null

        val exactAtmos = formats.filter { isAtmosCodec(it.codec) }
        val atmosCapable = formats.filter { isAtmosCapableCodec(it.codec) }
        val lossless = formats.filter { isLosslessCodec(it.codec) }
        val fallback = formats.filter {
            !isAtmosCodec(it.codec) && !isAtmosCapableCodec(it.codec) && !isLosslessCodec(it.codec)
        }

        return if (spatializerActive) {
            exactAtmos.maxByOrNull { it.kbps ?: 0 }
                ?: atmosCapable.maxByOrNull { it.kbps ?: 0 }
                ?: (if (losslessPreferred) lossless.maxByOrNull { it.kbps ?: 0 } else null)
                ?: fallback.maxByOrNull { it.kbps ?: 0 }
        } else {
            (if (losslessPreferred) lossless.maxByOrNull { it.kbps ?: 0 } else null)
                ?: exactAtmos.maxByOrNull { it.kbps ?: 0 }
                ?: atmosCapable.maxByOrNull { it.kbps ?: 0 }
                ?: fallback.maxByOrNull { it.kbps ?: 0 }
        }
    }

    fun tierOf(format: StreamFormat): TrackTier {
        val codec = format.codec
        return when {
            isAtmosCodec(codec) -> TrackTier.ATMOS
            isAtmosCapableCodec(codec) -> TrackTier.ATMOS_CAPABLE
            isLosslessCodec(codec) -> TrackTier.LOSSLESS
            else -> TrackTier.FALLBACK
        }
    }

    /**
     * Routing decision for a given stream format.
     *
     * Mirrors the native [AtmosSpatializerEngine] (Android-side) routing:
     *   - Atmos + passthrough-capable → bit-perfect passthrough (no spatialize)
     *   - Atmos without passthrough → HRTF-binaural spatialize
     *   - Lossless + bit-perfect output ready → bit-perfect passthrough
     *   - Everything else → standard decode
     */
    fun decisionFor(
        format: StreamFormat,
        passthroughSupported: Boolean,
        bitPerfectOutputReady: Boolean,
        atmosEnabled: Boolean = true,
        spatializationEnabled: Boolean = true,
    ): AtmosDecision {
        val isAtmos = isAtmosCodec(format.codec) || isAtmosCapableCodec(format.codec)
        val lossless = isLosslessCodec(format.codec)
        val badge = ForcedAtmosPolicy.badgeFor(format)

        return when {
            isAtmos && atmosEnabled && passthroughSupported && !bitPerfectOutputReady ->
                AtmosDecision(
                    route = AtmosRoute.BitPerfectPassthrough,
                    format = format,
                    badge = badge,
                    spatialize = false,
                    bitPerfect = true,
                )
            isAtmos && atmosEnabled ->
                AtmosDecision(
                    route = AtmosRoute.HrtfBinaural,
                    format = format,
                    badge = badge,
                    spatialize = spatializationEnabled,
                    bitPerfect = false,
                )
            lossless && bitPerfectOutputReady ->
                AtmosDecision(
                    route = AtmosRoute.BitPerfectPassthrough,
                    format = format,
                    badge = badge,
                    spatialize = false,
                    bitPerfect = true,
                )
            else ->
                AtmosDecision(
                    route = AtmosRoute.StandardDecode,
                    format = format,
                    badge = badge,
                    spatialize = false,
                    bitPerfect = false,
                )
        }
    }

    /** Pure-JVM binaural HRTF (inter-aural delay + low-pass cross-feed + makeup gain). */
    class HrtfBinaural private constructor(
        val sampleRateHz: Int,
        val channelCount: Int,
        private val delaySamples: Int,
        private val delayLeft: FloatArray,
        private val delayRight: FloatArray,
        private var delayIndex: Int,
        private var lowpassLeft: Float,
        private var lowpassRight: Float,
        var enabled: Boolean = true,
    ) {
        fun process(left: Float, right: Float): FloatArray {
            if (!enabled || channelCount != 2 || delaySamples == 0) {
                return floatArrayOf(left, right)
            }
            val d = delayIndex
            val dl = delayLeft[d]
            val dr = delayRight[d]
            lowpassLeft += 0.3f * (dr - lowpassLeft)
            lowpassRight += 0.3f * (dl - lowpassRight)
            val outL = left + lowpassRight * 0.2f
            val outR = right + lowpassLeft * 0.2f
            delayLeft[d] = left
            delayRight[d] = right
            delayIndex = (d + 1) % delaySamples
            return floatArrayOf(outL * 0.82f, outR * 0.82f)
        }

        fun reset() {
            delayLeft.fill(0f)
            delayRight.fill(0f)
            delayIndex = 0
            lowpassLeft = 0f
            lowpassRight = 0f
        }

        companion object {
            fun create(sampleRateHz: Int, channelCount: Int): HrtfBinaural {
                val sr = sampleRateHz.coerceIn(8000, 192000)
                val cc = channelCount.coerceIn(1, 8)
                val delay = ((sr * 0.6 / 1000f).roundToInt()).coerceAtLeast(1)
                return HrtfBinaural(sr, cc, delay, FloatArray(delay), FloatArray(delay), 0, 0f, 0f)
            }
        }
    }
}

sealed class AtmosRoute {
    object HrtfBinaural : AtmosRoute()
    object BitPerfectPassthrough : AtmosRoute()
    object StandardDecode : AtmosRoute()
}

data class AtmosDecision(
    val route: AtmosRoute,
    val format: StreamFormat,
    val badge: QualityBadge,
    val spatialize: Boolean,
    val bitPerfect: Boolean,
)

enum class TrackTier {
    ATMOS,
    ATMOS_CAPABLE,
    LOSSLESS,
    FALLBACK,
}
