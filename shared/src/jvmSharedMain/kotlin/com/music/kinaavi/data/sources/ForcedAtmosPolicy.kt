package com.music.kinaavi.data.sources

import java.util.Locale

enum class AtmosRouting {
    HARDWARE_PASSTHROUGH,
    SOFTWARE_SPATIAL_DECODE,
    BIT_PERFECT_LOSSLESS,
    STANDARD_DECODE,
}

data class QualityBadge(
    val label: String,
    val isDolbyAtmos: Boolean,
    val isLossless: Boolean,
)

object ForcedAtmosPolicy {

    fun badgeFor(format: StreamFormat): QualityBadge {
        val lossless = format.isLossless == true
        val label = when {
            format.isDolbyAtmos -> "Dolby Atmos"
            format.isAtmosCapable -> "Dolby Atmos"
            lossless -> {
                val codec = format.codec?.uppercase(Locale.ROOT)
                val depth = format.bitDepth?.let { "$it-bit" }
                val rate = format.sampleRateHz?.let {
                    "${"%.1f".format(Locale.ROOT, it / 1000f).removeSuffix(".0")} kHz"
                }
                listOfNotNull(codec, depth, rate).joinToString(" · ").ifEmpty { "Lossless" }
            }
            else -> format.summary
        }
        return QualityBadge(label = label, isDolbyAtmos = format.isDolbyAtmos || format.isAtmosCapable, isLossless = lossless)
    }

    fun routingFor(
        format: StreamFormat,
        passthroughSupported: Boolean,
        bitPerfectOutputReady: Boolean,
    ): AtmosRouting = when {
        format.isDolbyAtmos || format.isAtmosCapable -> {
            if (passthroughSupported && !bitPerfectOutputReady) AtmosRouting.HARDWARE_PASSTHROUGH
            else AtmosRouting.SOFTWARE_SPATIAL_DECODE
        }
        format.isLossless == true && bitPerfectOutputReady -> AtmosRouting.BIT_PERFECT_LOSSLESS
        else -> AtmosRouting.STANDARD_DECODE
    }

    private fun losslessScore(format: StreamFormat): Long {
        val depth = (format.bitDepth ?: 0).toLong()
        val rate = (format.sampleRateHz ?: 0).toLong()
        return depth * 10_000_000L + rate
    }

    val streamRank: Comparator<StreamFormat> = Comparator { a, b ->
        val atmosA = a.isDolbyAtmos || a.isAtmosCapable
        val atmosB = b.isDolbyAtmos || b.isAtmosCapable
        when {
            atmosA != atmosB -> if (atmosA) -1 else 1
            (a.isLossless == true) != (b.isLossless == true) -> if (a.isLossless == true) -1 else 1
            (a.isLossless == true && b.isLossless == true) ->
                losslessScore(b).compareTo(losslessScore(a))
            else -> (b.kbps ?: 0).compareTo(a.kbps ?: 0)
        }
    }

    fun pickBest(formats: List<StreamFormat>): StreamFormat? = formats.minWithOrNull(streamRank)

    fun sortedForPlayback(formats: List<StreamFormat>): List<StreamFormat> = formats.sortedWith(streamRank)
}
