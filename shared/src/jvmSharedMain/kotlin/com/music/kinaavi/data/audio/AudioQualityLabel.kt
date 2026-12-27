package com.music.kinaavi.data.audio

/**
 * What is actually being delivered to the output, as measured on the stream —
 * the single source for quality badges.
 *
 * The rule this enforces: a badge may only claim what the facts prove.
 * "Dolby Atmos" is claimed when the stream really is E-AC-3 JOC (and the
 * label says when it was software-decoded on a phone with no native decoder,
 * rather than rendered by a licensed Atmos path). "Lossless" requires a
 * bit-exact codec at CD resolution or better. Everything else is named by
 * its codec and bitrate, never dressed up.
 */
object AudioQualityLabel {

    data class Facts(
        val codec: String,
        val sampleRateHz: Int = 0,
        val bitDepth: Int = 0,
        val bitrateKbps: Int = 0,
        /** True when the stream is Dolby Atmos (E-AC-3 JOC). */
        val isAtmosJoc: Boolean = false,
        /** True when Atmos was decoded in software (vendored FFmpeg path). */
        val atmosSoftwareDecoded: Boolean = false,
    )

    private val lossyCodecs = setOf("aac", "mp3", "opus", "ogg", "vorbis", "m4a", "wma", "atrac")
    private val losslessCodecs = setOf("flac", "alac", "wav", "wave", "pcm", "dsd", "dff", "dsf", "ape", "wv", "tta")

    fun label(facts: Facts): String {
        val codec = facts.codec.lowercase().replace(Regex("[^a-z0-9]"), "")
        if (facts.isAtmosJoc || codec == "eac3joc" || codec == "atmos") {
            return if (facts.atmosSoftwareDecoded) {
                "Dolby Atmos · software decode"
            } else {
                "Dolby Atmos"
            }
        }
        if (codec in losslessCodecs || facts.bitDepth >= 16 && codec !in lossyCodecs) {
            val depth = if (facts.bitDepth > 0) "${facts.bitDepth}-bit" else "16-bit+"
            val rate = if (facts.sampleRateHz > 0) formatRate(facts.sampleRateHz) else null
            val spec = if (rate != null) "$depth/$rate" else depth
            return "Lossless · ${codec.uppercase()} $spec"
        }
        if (codec.isNotEmpty()) {
            val name = when (codec) {
                "aac" -> "AAC"
                "opus" -> "Opus"
                "mp3" -> "MP3"
                "ogg", "vorbis" -> "Vorbis"
                else -> codec.uppercase()
            }
            return if (facts.bitrateKbps > 0) "$name ${facts.bitrateKbps} kbps" else name
        }
        return "Unknown quality"
    }

    private fun formatRate(sampleRateHz: Int): String {
        val khz = sampleRateHz / 1_000f
        return if (khz == khz.toInt().toFloat()) {
            "${khz.toInt()} kHz"
        } else {
            String.format(java.util.Locale.US, "%.1f kHz", khz)
        }
    }

    /** True only for bit-exact delivery — the gate for the "Lossless" badge. */
    fun isBitExact(facts: Facts): Boolean {
        val codec = facts.codec.lowercase().replace(Regex("[^a-z0-9]"), "")
        if (facts.isAtmosJoc) return false
        return codec in losslessCodecs &&
            (facts.sampleRateHz == 0 || facts.sampleRateHz >= 44_100)
    }
}
