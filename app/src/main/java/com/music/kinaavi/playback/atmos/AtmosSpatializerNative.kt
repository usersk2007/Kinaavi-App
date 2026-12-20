package com.music.kinaavi.playback.atmos

import java.io.Closeable
import java.nio.ByteBuffer

private const val ENCODING_E_AC3_JOC = 0x10000
private const val ENCODING_AC4 = 0x20000
private const val ENCODING_FLAC = 0x10001
private const val ENCODING_ALAC = 0x10002

/**
 * JNI bridge to `kinaavi::atmos::AtmosSpatializerEngine` in `libkinaavi_atmos.so`.
 *
 * Decodes multi-channel E-AC-3 JOC / AC-4 spatial object beds (5.1.2 / 7.1.4)
 * into true binaural HRTF spatial PCM for standard headphones/speakers, while
 * supporting bit-perfect ENCODING_E_AC3_JOC / ENCODING_AC4 passthrough on
 * Atmos-capable hardware/USB DACs.
 */
class AtmosSpatializerNative(
    val sampleRateHz: Int,
    val inputChannels: Int,
    val outputChannels: Int,
) : Closeable {

    private var handle: Long = 0L

    init {
        if (isAvailable && inputChannels in 1..8 && outputChannels in 1..8) {
            handle = nativeCreate(sampleRateHz, inputChannels, outputChannels)
        }
    }

    val isReady: Boolean
        get() = handle != 0L

    fun configure(): Boolean {
        val h = handle
        if (h == 0L) return false
        return nativeConfigure(h, sampleRateHz, inputChannels, outputChannels) == 1
    }

    fun process(input: ByteBuffer, inputOffset: Int,
                output: ByteBuffer, outputOffset: Int,
                frameCount: Int): Int {
        val h = handle
        if (h == 0L || frameCount <= 0) return 0
        return nativeProcess(h, input, inputOffset, output, outputOffset, frameCount)
    }

    fun flush(output: ByteBuffer, outputOffset: Int): Int {
        val h = handle
        if (h == 0L) return 0
        return nativeFlush(h, output, outputOffset)
    }

    fun reset() {
        val h = handle
        if (h != 0L) nativeReset(h)
    }

    fun setSpatializationEnabled(enabled: Boolean) {
        val h = handle
        if (h != 0L) nativeSetSpatializationEnabled(h, if (enabled) 1 else 0)
    }

    fun isSpatializationEnabled(): Boolean {
        val h = handle
        if (h == 0L) return false
        return nativeIsSpatializationEnabled(h) == 1
    }

    fun setGain(gain: Float) {
        val h = handle
        if (h != 0L) nativeSetGain(h, gain)
    }

    override fun close() {
        val h = handle
        if (h != 0L) {
            handle = 0L
            nativeDestroy(h)
        }
    }

    private external fun nativeCreate(sampleRateHz: Int, inputChannels: Int,
                                       outputChannels: Int): Long
    private external fun nativeDestroy(handle: Long)
    private external fun nativeConfigure(handle: Long, sampleRateHz: Int,
                                          inputChannels: Int, outputChannels: Int): Int
    private external fun nativeProcess(handle: Long,
                                        input: ByteBuffer, inputOffset: Int,
                                        output: ByteBuffer, outputOffset: Int,
                                        frameCount: Int): Int
    private external fun nativeFlush(handle: Long,
                                      output: ByteBuffer, outputOffset: Int): Int
    private external fun nativeReset(handle: Long)
    private external fun nativeSetSpatializationEnabled(handle: Long, enabled: Int)
    private external fun nativeIsSpatializationEnabled(handle: Long): Int
    private external fun nativeSetGain(handle: Long, gain: Float)

    companion object {
        val isAvailable: Boolean
            get() = runCatching { System.loadLibrary("kinaavi_atmos"); true }.getOrNull() == true

        /**
         * Whether the current track's encoding suggests native Atmos passthrough
         * (ENCODING_E_AC3_JOC / ENCODING_AC4) rather than decoded PCM.
         */
        fun isAtmosEncoding(encoding: Int): Boolean =
            encoding == ENCODING_E_AC3_JOC ||
                encoding == ENCODING_AC4

        fun isLosslessEncoding(encoding: Int): Boolean =
            encoding == ENCODING_FLAC ||
                encoding == ENCODING_ALAC

        fun atmosBadge(): String = "Dolby Atmos"
        fun losslessBadge(): String = "Lossless"
    }
}
