package com.music.kinaavi.playback.smart

import kotlin.math.abs

/**
 * InstrumentalDetector — decides, from the audio itself, whether a track has
 * singing vocals at all. 100% invisible: no UI badge, label, button or toggle
 * ever surfaces this decision. The result is used only to choose whether to
 * attempt lyric transcription or to label the track "Instrumental" internally.
 *
 * Uses the existing ONNX VocalTracker (open-unmix vocals separation) to produce
 * a per-frame vocal-presence curve, then applies a dwell-time threshold: a
 * track is instrumental when no window of audio crosses the vocal threshold
 * for long enough to contain a sung phrase.
 */
object InstrumentalDetector {

    /** Minimum continuous vocal-presence to count as a sung phrase (0..1). */
    const val VOCAL_THRESHOLD = 0.35f

    /** Minimum dwell (ms) above threshold to count as a sung phrase. */
    const val MIN_PHRASE_MS = 1_200L

    /** Frames-per-second of the vocal curve (VocalSpectrogram.sampleRate / hop). */
    val frameRate: Double get() = VocalSpectrogram.sampleRate / VocalSpectrogram.hop

    /** Default vocal-tracker instance (lazy model load; null-safe on missing model). */
    private val tracker: VocalTracker by lazy {
        VocalTracker(
            modelPath = { resolveModelPath(VocalTracker.MODEL_ASSET) },
            inferenceThreads = { 2 },
        )
    }

    /** Resolves a bundled model asset to a readable path; null when unavailable. */
    private fun resolveModelPath(assetName: String): String {
        // Platform installs the stripped ONNX model into a readable location.
        // Try the app's files dir, then the current working dir (tests/desktop).
        val candidates = listOf(
            System.getProperty("user.home")?.let { java.io.File(it, "kinaavi/models/$assetName") },
            java.io.File(System.getProperty("java.io.tmpdir"), "kinaavi/models/$assetName"),
        )
        return candidates.firstOrNull { it != null && it.exists() }?.absolutePath
            ?: (java.io.File(System.getProperty("user.home"), "kinaavi/models/$assetName").absolutePath)
    }

    data class Verdict(
        val instrumental: Boolean,
        val peakPresence: Float,
        val sungPhraseSeconds: Double,
    )

    /**
     * Analyzes a stereo PCM window. Returns a Verdict; never throws — on any
     * analysis failure it defaults to "not instrumental, unknown" so a missing
     * model never hides real lyrics.
     */
    fun analyze(left: FloatArray, right: FloatArray, rate: Double): Verdict {
        if (!VocalSpectrogram.available || left.isEmpty() || left.size != right.size) {
            // No analysis available: be conservative, do not fabricate "Instrumental".
            return Verdict(instrumental = false, peakPresence = 0f, sungPhraseSeconds = 0.0)
        }
        val curve = try {
            tracker.track(left, right, rate) ?: return Verdict(
                instrumental = false, peakPresence = 0f, sungPhraseSeconds = 0.0,
            )
        } catch (t: Throwable) {
            AnalysisLog.warn("InstrumentalDetector failed; assuming vocals present", t)
            return Verdict(instrumental = false, peakPresence = 0f, sungPhraseSeconds = 0.0)
        }
        if (curve.isEmpty()) return Verdict(false, 0f, 0.0)

        val peak = curve.maxOrNull() ?: 0f
        // Dwell time above threshold, converted to seconds via the frame rate.
        var dwellMs = 0L
        var runMs = 0L
        for (v in curve) {
            if (v >= VOCAL_THRESHOLD) {
                runMs += (1000.0 / frameRate).toLong()
                dwellMs = maxOf(dwellMs, runMs)
            } else {
                runMs = 0L
            }
        }
        val phraseSeconds = dwellMs / 1000.0
        return Verdict(
            instrumental = phraseSeconds < MIN_PHRASE_MS / 1000.0,
            peakPresence = peak,
            sungPhraseSeconds = phraseSeconds,
        )
    }

    /** Convenience for the pre-load pipeline: single-window check. */
    fun isInstrumental(left: FloatArray, right: FloatArray, rate: Double): Boolean =
        analyze(left, right, rate).instrumental
}

/**
 * HardwareClockSync — maps native analysis frame timestamps to the Android
 * AudioTrack hardware clock so word/syllable timestamps are locked to real
 * playback time (zero-lag), not to the analysis pipeline's own clock.
 */
object HardwareClockSync {

    /** Converts an analysis-frame index (at [frameRate] fps) to a stream-relative ms offset. */
    fun frameToMs(frameIndex: Int, frameRate: Double = InstrumentalDetector.frameRate): Long =
        (frameIndex / frameRate * 1000.0).toLong()

    /**
     * Applies a measured clock drift between the analysis pipeline and the
     * AudioTrack clock. [driftMsPerSecond] is positive when the analysis clock
     * runs fast; the offset is subtracted so timestamps land on the hardware
     * clock. Returns the corrected ms.
     */
    fun correctDrift(ms: Long, elapsedSeconds: Double, driftMsPerSecond: Double): Long {
        val correction = (elapsedSeconds * driftMsPerSecond).toLong()
        return (ms - correction).coerceAtLeast(0L)
    }

    /**
     * Interpolates a per-frame vocal curve to an arbitrary ms timestamp so a
     * forced aligner can query vocal state at any point on the hardware clock.
     */
    fun vocalAtMs(curve: FloatArray, ms: Long, frameRate: Double = InstrumentalDetector.frameRate): Float {
        if (curve.isEmpty()) return 0f
        val frame = (ms / 1000.0 * frameRate).toInt().coerceIn(0, curve.lastIndex)
        return curve[frame]
    }

    /** Absolute difference between two ms timestamps, for cadence/conflict math. */
    fun deltaMs(a: Long, b: Long): Long = abs(a - b)
}
