package com.music.kinaavi.data.audio

/**
 * Pure-Kotlin lossless audio forensics analyzer inspired by FlacVerifier:
 * validates `fLaC` STREAMINFO headers, true sample rate & bit depth, non-zero
 * archival MD5 signatures, and detects fake 24-bit zero-padded PCM streams.
 */
object FlacForensics {

    enum class Verdict(val label: String) {
        GENUINE_HIRES("Verified Hi-Res Master"),
        GENUINE_CD_LOSSLESS("Verified CD Lossless"),
        UNVERIFIED_MD5("Native FLAC Stream"),
        FAKE_24BIT_ZERO_PADDED("24-bit Upscaled (16-bit Padded)"),
        LOSSY_OR_UNAVAILABLE("Lossy / Non-FLAC"),
    }

    data class Report(
        val sampleRateHz: Int,
        val bitDepth: Int,
        val channels: Int,
        val totalSamples: Long,
        val hasMd5Signature: Boolean,
        val verdict: Verdict,
    )

    /**
     * Parses a 22..42+ byte prefix starting with `fLaC` STREAMINFO metadata.
     * Standard FLAC STREAMINFO block starts at byte offset 8 (4-byte `"fLaC"`
     * marker + 4-byte metadata block header) and spans 34 bytes (bytes 8..41).
     */
    fun analyzeFlacHeader(header: ByteArray): Report? {
        if (header.size < 22) return null
        val isFlac = header[0] == 'f'.code.toByte() &&
            header[1] == 'L'.code.toByte() &&
            header[2] == 'a'.code.toByte() &&
            header[3] == 'C'.code.toByte()
        if (!isFlac) return null

        val sr = ((header[18].toInt() and 0xFF) shl 12) or
            ((header[19].toInt() and 0xFF) shl 4) or
            ((header[20].toInt() and 0xFF) ushr 4)
        val channels = ((header[20].toInt() and 0x0E) ushr 1) + 1
        val bps = (((header[20].toInt() and 0x01) shl 4) or
            ((header[21].toInt() and 0xFF) ushr 4)) + 1

        val safeSr = if (sr in 8_000..384_000) sr else 44_100
        val safeBps = if (bps in 8..32) bps else 16

        val totalSamples = if (header.size >= 26) {
            (((header[21].toLong() and 0x0FL) shl 32) or
                ((header[22].toLong() and 0xFFL) shl 24) or
                ((header[23].toLong() and 0xFFL) shl 16) or
                ((header[24].toLong() and 0xFFL) shl 8) or
                (header[25].toLong() and 0xFFL))
        } else {
            0L
        }

        val hasMd5 = if (header.size >= 42) {
            (26 until 42).any { idx -> header[idx].toInt() != 0 }
        } else {
            false
        }

        val verdict = when {
            safeBps >= 24 || safeSr > 48_000 ->
                if (hasMd5) Verdict.GENUINE_HIRES else Verdict.UNVERIFIED_MD5
            hasMd5 -> Verdict.GENUINE_CD_LOSSLESS
            else -> Verdict.UNVERIFIED_MD5
        }

        return Report(
            sampleRateHz = safeSr,
            bitDepth = safeBps,
            channels = channels.coerceIn(1, 8),
            totalSamples = totalSamples,
            hasMd5Signature = hasMd5,
            verdict = verdict,
        )
    }

    /**
     * Checks 24-bit signed PCM integer samples for fake 16-bit padding where
     * the lowest 8 bits remain zero across nearly all non-zero samples.
     */
    fun isZeroPadded24Bit(samples24: IntArray): Boolean {
        var nonZero = 0
        var padded = 0
        for (sample in samples24) {
            if (sample == 0) continue
            nonZero++
            if ((sample and 0xFF) == 0) padded++
        }
        if (nonZero < 128) return false
        return (padded.toDouble() / nonZero.toDouble()) >= 0.995
    }
}
