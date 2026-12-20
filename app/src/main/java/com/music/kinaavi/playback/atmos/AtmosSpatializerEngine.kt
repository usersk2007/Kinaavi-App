package com.music.kinaavi.playback.atmos

import android.content.Context
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

private const val IMMERSIVE_LEVEL_OTHER = 0
private const val IMMERSIVE_LEVEL_MULTICHANNEL = 1
private const val IMMERSIVE_LEVEL_FULL = 2

/**
 * Reactive state observed from Android's spatializer (API 32+).
 *
 * On API < 32 or when the spatializer is unavailable, all fields report
 * disabled/off and callers gracefully fall back to standard stereo decode.
 */
data class AtmosSpatializerState(
    /** Whether a Spatializer instance exists on this device. */
    val available: Boolean,
    /** Whether spatialization is currently enabled. */
    val spatializerEnabled: Boolean,
    /** Whether head-tracking is supported by the connected route. */
    val headTrackingAvailable: Boolean,
    /** Whether head-tracking is currently enabled. */
    val headTrackingEnabled: Boolean,
    /** One of IMMERSIVE_LEVEL_OTHER / _MULTICHANNEL / _FULL. */
    val immersiveLevel: Int,
)

/**
 * Thin wrapper over Android's [AudioManager.getSpatializer()] with a
 * [StateFlow] for UI observation and an [AudioDeviceCallback] that recalculates
 * state when the output route changes (headphones plugged/unplugged, USB DAC,
 * Bluetooth, etc.).
 *
 * The [AudioManager.Spatializer] type (API 32+) is reached via reflection so
 * this class compiles against any compileSdk and degrades gracefully when the
 * platform API is absent.
 *
 * Graceful no-op on API < 32 or unsupported hardware — never throws.
 */
class AtmosSpatializerEngine private constructor(
    context: Context,
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager

    private val _state = MutableStateFlow(AtmosSpatializerState(
        available = false,
        spatializerEnabled = false,
        headTrackingAvailable = false,
        headTrackingEnabled = false,
        immersiveLevel = IMMERSIVE_LEVEL_OTHER,
    ))
    /** Emits [AtmosSpatializerState] on availability and route changes. */
    val state: StateFlow<AtmosSpatializerState> = _state.asStateFlow()

    private val spatializer: Any? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            runCatching {
                AudioManager::class.java.getMethod("getSpatializer").invoke(audioManager)
            }.getOrNull()
        } else null
    }

    private val isEnabledMethod by lazy {
        spatializer?.let { it.javaClass.getMethod("isEnabled") }
    }
    private val isHeadTrackingAvailableMethod by lazy {
        spatializer?.let { it.javaClass.getMethod("isHeadTrackingAvailable") }
    }
    private val isHeadTrackingEnabledMethod by lazy {
        spatializer?.let { it.javaClass.getMethod("isHeadTrackingEnabled") }
    }
    private val immersiveLevelMethod by lazy {
        spatializer?.let { it.javaClass.getMethod("getImmersiveLevel") }
    }
    private val setEnabledMethod by lazy {
        spatializer?.let { it.javaClass.getMethod("setEnabled", Boolean::class.javaPrimitiveType) }
    }
    private val setHeadTrackingEnabledMethod by lazy {
        spatializer?.let { it.javaClass.getMethod("setHeadTrackingEnabled", Boolean::class.javaPrimitiveType) }
    }

    private var deviceCallback: AudioDeviceCallback? = null

    init {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            if (spatializer != null) {
                refreshState()
                deviceCallback = object : AudioDeviceCallback() {
                    override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                        refreshState()
                    }
                    override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                        refreshState()
                    }
                }
                audioManager.registerAudioDeviceCallback(deviceCallback, null)
            }
        }
        _state.update { it.copy(available = spatializer != null) }
    }

    private fun refreshState() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2 && spatializer != null) {
            _state.update {
                it.copy(
                    spatializerEnabled = runCatching { isEnabledMethod?.invoke(spatializer) as Boolean }.getOrDefault(false),
                    headTrackingAvailable = runCatching { isHeadTrackingAvailableMethod?.invoke(spatializer) as Boolean }.getOrDefault(false),
                    headTrackingEnabled = runCatching { isHeadTrackingEnabledMethod?.invoke(spatializer) as Boolean }.getOrDefault(false),
                    immersiveLevel = runCatching { immersiveLevelMethod?.invoke(spatializer) as Int }.getOrDefault(IMMERSIVE_LEVEL_OTHER),
                )
            }
        }
    }

    /** Enables or disables spatialization. No-op if unavailable. */
    fun setSpatializerEnabled(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            runCatching { setEnabledMethod?.invoke(spatializer, enabled) }
            refreshState()
        }
    }

    /** Enables or disables head-tracking. No-op if unavailable or unsupported. */
    fun setHeadTrackingEnabled(enabled: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S_V2) {
            runCatching { setHeadTrackingEnabledMethod?.invoke(spatializer, enabled) }
            refreshState()
        }
    }

    fun close() {
        deviceCallback?.let { audioManager.unregisterAudioDeviceCallback(it) }
        deviceCallback = null
    }

    companion object {
        fun create(context: Context): AtmosSpatializerEngine = AtmosSpatializerEngine(context)
    }
}