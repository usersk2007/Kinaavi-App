package com.music.kinaavi.data.lyrics.ai

import com.music.kinaavi.data.lyrics.LyricLine
import com.music.kinaavi.data.lyrics.VocalSegment

/**
 * The Lyrics AI monitor: verifies a provider's synced lyrics against the
 * track's own vocal activity before the player trusts them.
 *
 * [LyricsSyncEngine][com.music.kinaavi.data.lyrics.LyricsSyncEngine] already
 * aligns and beat-snaps lines when frames are available; this monitor is the
 * cheaper always-on check that runs on segment-level vocal activity (from the
 * bundled vocal-separation model or the sync engine's own segments):
 *
 *  - a systematic offset (provider LRC shifted by a constant) is estimated as
 *    the median distance from each line start to its nearest vocal onset and
 *    can be applied with [applyOffset];
 *  - lines landing where nobody sings are flagged [MonitoredLine.suspectSync]
 *    so the UI/engine knows to distrust or re-align them;
 *  - long silences before a line are reported as instrumental gaps, which is
 *    what the full-screen lyrics view uses for its section markers.
 *
 * Pure logic, no Android types — unit-tested on the JVM.
 */
object LyricsAiMonitor {

    data class MonitoredLine(
        val line: LyricLine,
        /** Silence before this line started, vs. the previous line's end. */
        val instrumentalBeforeMs: Long,
        /** True when no vocal segment starts near this line (likely mis-synced). */
        val suspectSync: Boolean,
    )

    private const val ONSET_WINDOW_MS = 2_500L
    private const val MIN_SAMPLES_FOR_OFFSET = 3
    const val MAX_OFFSET_MS = 5_000L

    fun monitor(
        lines: List<LyricLine>,
        vocalSegments: List<VocalSegment>,
    ): List<MonitoredLine> {
        val segments = vocalSegments.sortedBy { it.startMs }
        var previousEndMs: Long? = null
        return lines.map { line ->
            val gapBefore = previousEndMs?.let { (line.timeMs - it).coerceAtLeast(0L) } ?: line.timeMs
            previousEndMs = line.sungUntilMs ?: line.timeMs
            val suspect = !line.isGap && segments.isNotEmpty() &&
                segments.none { it.startMs in (line.timeMs - 1_500L)..(line.timeMs + ONSET_WINDOW_MS) }
            MonitoredLine(line = line, instrumentalBeforeMs = gapBefore, suspectSync = suspect)
        }
    }

    /**
     * Median (segmentStart − lineStart) over lines with a vocal onset within
     * [ONSET_WINDOW_MS], clamped to ±[MAX_OFFSET_MS]. Zero when there is not
     * enough evidence (< [MIN_SAMPLES_FOR_OFFSET] matched lines).
     */
    fun estimateOffsetMs(
        lines: List<LyricLine>,
        vocalSegments: List<VocalSegment>,
    ): Long {
        if (vocalSegments.isEmpty()) return 0L
        val samples = lines.filterNot { it.isGap }.mapNotNull { line ->
            vocalSegments.minByOrNull { kotlin.math.abs(it.startMs - line.timeMs) }
                ?.let { it.startMs - line.timeMs }
                ?.takeIf { kotlin.math.abs(it) <= ONSET_WINDOW_MS }
        }
        if (samples.size < MIN_SAMPLES_FOR_OFFSET) return 0L
        val sorted = samples.sorted()
        val median = sorted[sorted.size / 2]
        return median.coerceIn(-MAX_OFFSET_MS, MAX_OFFSET_MS)
    }

    /** Shifts every timestamp by [offsetMs] (words and sung-until included). */
    fun applyOffset(lines: List<LyricLine>, offsetMs: Long): List<LyricLine> {
        if (offsetMs == 0L) return lines
        fun shift(t: Long): Long = (t + offsetMs).coerceAtLeast(0L)
        return lines.map { line ->
            line.copy(
                timeMs = shift(line.timeMs),
                sungUntilMs = line.sungUntilMs?.let(::shift),
                words = line.words.map { word ->
                    word.copy(startMs = shift(word.startMs), endMs = shift(word.endMs))
                },
            )
        }
    }
}
