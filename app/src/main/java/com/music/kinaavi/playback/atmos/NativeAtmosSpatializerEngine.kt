package com.music.kinaavi.playback.atmos

import com.music.kinaavi.playback.atmos.AtmosSpatializerNative
import java.nio.ByteBuffer

class NativeAtmosSpatializerEngine(
    sampleRateHz: Int,
    inputChannels: Int,
    outputChannels: Int,
) {
    private val native = AtmosSpatializerNative(sampleRateHz, inputChannels, outputChannels)

    val isReady: Boolean get() = native.isReady

    fun configure(): Boolean = native.configure()

    fun process(input: ByteBuffer, inputOffset: Int, output: ByteBuffer, outputOffset: Int, frameCount: Int): Int =
        native.process(input, inputOffset, output, outputOffset, frameCount)

    fun flush(output: ByteBuffer, outputOffset: Int): Int = native.flush(output, outputOffset)

    fun reset() = native.reset()

    fun setSpatializationEnabled(enabled: Boolean) = native.setSpatializationEnabled(enabled)

    fun isSpatializationEnabled(): Boolean = native.isSpatializationEnabled()

    fun setGain(gain: Float) = native.setGain(gain)

    fun close() = native.close()
}