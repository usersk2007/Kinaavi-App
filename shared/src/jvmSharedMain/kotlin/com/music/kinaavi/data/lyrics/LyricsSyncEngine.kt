package com.music.kinaavi.data.lyrics

import kotlin.math.abs
import kotlin.math.roundToInt

data class VocalFrame(
    val timeMs: Long,
    val energy: Float,
    val pitchHz: Float = 0f,
    val onsetStrength: Float = 0f,
)

data class BeatGrid(
    val bpm: Float,
    val phaseMs: Long,
    val subdivision: Int = 2,
) {
    val beatIntervalMs: Float get() = 60_000f / bpm

    fun snap(timeMs: Long): Long {
        val step = beatIntervalMs / subdivision
        if (step <= 0f) return timeMs
        val k = ((timeMs - phaseMs).toFloat() / step).roundToInt()
        return (phaseMs + k * step).toLong().coerceAtLeast(0L)
    }
}

enum class LyricSection { INTRO, PALLAVI, CHARANAM, INTERLUDE, OUTRO }

data class SyncReport(
    val anchoredFraction: Float,
    val meanCorrectionMs: Long,
    val beatSnappedCount: Int,
    val syllableCount: Int,
)

data class VocalSegment(
    val startMs: Long,
    val endMs: Long,
    val syllableEstimate: Int,
    val meanPitchHz: Float,
    val meanEnergy: Float,
)

data class SyncedLyrics(
    val lines: List<LyricLine>,
    val sections: List<LyricSection>,
    val report: SyncReport,
)

object LyricsSyncEngine {

    private const val ONSET_THRESHOLD = 0.35f
    private const val ENERGY_FLOOR = 0.12f
    private const val BEAT_SNAP_TOLERANCE_MS = 90L
    private const val MIN_SYLLABLE_MS = 70L
    private const val RAP_MIN_SYLLABLE_MS = 45L
    private const val RAP_SYLLABLES_PER_SECOND = 6f
    private const val LAST_LINE_FALLBACK_MS = 5_000L
    private const val INTERLUDE_MIN_GAP_MS = 3_000L
    private const val SEGMENT_MERGE_GAP_MS = 350L
    private const val SEGMENT_MIN_MS = 1_200L
    private const val SEGMENT_ENERGY = 0.18f

    fun vocalOnsets(frames: List<VocalFrame>): List<Long> {
        val sorted = frames.sortedBy { it.timeMs }
        val peaks = mutableListOf<Pair<Long, Float>>()
        for (i in sorted.indices) {
            val frame = sorted[i]
            if (frame.onsetStrength < ONSET_THRESHOLD || frame.energy < ENERGY_FLOOR) continue
            val prev = sorted.getOrNull(i - 1)?.onsetStrength ?: 0f
            val next = sorted.getOrNull(i + 1)?.onsetStrength ?: 0f
            if (frame.onsetStrength >= prev && frame.onsetStrength >= next) {
                peaks += frame.timeMs to frame.onsetStrength
            }
        }
        val kept = mutableListOf<Long>()
        var lastStrength = 0f
        for ((timeMs, strength) in peaks) {
            val last = kept.lastOrNull()
            if (last == null || timeMs - last >= 80L) {
                kept += timeMs
                lastStrength = strength
            } else if (strength > lastStrength) {
                kept[kept.lastIndex] = timeMs
                lastStrength = strength
            }
        }
        return kept
    }

    fun estimateBeatGrid(frames: List<VocalFrame>): BeatGrid? {
        val sorted = frames.sortedBy { it.timeMs }
        if (sorted.size < 40) return null
        val hop = medianHop(sorted) ?: return null
        if (hop <= 0L) return null
        val signal = sorted.map { maxOf(it.onsetStrength, it.energy * 0.5f) }
        if (signal.maxOrNull() ?: 0f <= 0f) return null
        val minLag = maxOf(2, (60_000f / 210f / hop).toInt())
        val maxLag = minOf(sorted.size - 1, (60_000f / 45f / hop).toInt())
        if (maxLag <= minLag) return null
        var bestLag = -1
        var bestScore = -1f
        for (lag in minLag..maxLag) {
            var sum = 0f
            var count = 0
            var i = 0
            while (i + lag < signal.size) {
                sum += signal[i] * signal[i + lag]
                count++
                i++
            }
            if (count == 0) continue
            val score = sum / count
            if (score > bestScore) {
                bestScore = score
                bestLag = lag
            }
        }
        if (bestLag < 0 || bestScore <= 0f) return null
        fun scoreAt(lag: Int): Float {
            if (lag < 0 || lag >= signal.size) return 0f
            var sum = 0f
            var count = 0
            var i = 0
            while (i + lag < signal.size) {
                sum += signal[i] * signal[i + lag]
                count++
                i++
            }
            return if (count == 0) 0f else sum / count
        }
        var resolvedLag = bestLag
        while (resolvedLag / 2 >= minLag && scoreAt(resolvedLag / 2) >= bestScore * 0.85f) {
            resolvedLag /= 2
        }
        bestLag = resolvedLag
        val before = scoreAt(bestLag - 1)
        val center = scoreAt(bestLag)
        val after = scoreAt(bestLag + 1)
        val denom = before - 2f * center + after
        val shift = if (abs(denom) > 1e-6f) 0.5f * (before - after) / denom else 0f
        val periodMs = (bestLag + shift.coerceIn(-1f, 1f)) * hop.toFloat()
        if (periodMs <= 0f) return null
        val bpm = 60_000f / periodMs
        val firstStrong = sorted.firstOrNull { it.onsetStrength >= 0.6f } ?: sorted.maxByOrNull { it.onsetStrength }
        val phaseMs = if (firstStrong != null) {
            ((firstStrong.timeMs % periodMs.toLong()) + periodMs.toLong()) % periodMs.toLong()
        } else {
            0L
        }
        return BeatGrid(bpm = bpm, phaseMs = phaseMs)
    }

    fun alignLine(
        line: LyricLine,
        endMs: Long,
        frames: List<VocalFrame>,
        grid: BeatGrid? = estimateBeatGrid(frames),
    ): LyricLine {
        if (line.isGap || line.isWordSynced) return line
        val onsets = vocalOnsets(frames)
        return alignLine(line, endMs, onsets, grid).first
    }

    fun syncLyrics(
        lines: List<LyricLine>,
        frames: List<VocalFrame>,
        durationMs: Long = Long.MAX_VALUE,
    ): SyncedLyrics {
        val sorted = lines.sortedBy { it.timeMs }
        if (frames.isEmpty()) {
            return SyncedLyrics(
                lines = sorted,
                sections = detectSections(sorted),
                report = SyncReport(0f, 0L, 0, 0),
            )
        }
        val onsets = vocalOnsets(frames)
        val grid = estimateBeatGrid(frames)
        var anchored = 0
        var corrections = 0L
        var snapped = 0
        var syllableTotal = 0
        val synced = sorted.mapIndexed { index, line ->
            if (line.isGap || line.isWordSynced) {
                line
            } else {
                val end = sorted.getOrNull(index + 1)?.timeMs
                    ?: if (durationMs == Long.MAX_VALUE) line.timeMs + LAST_LINE_FALLBACK_MS else durationMs
                val (aligned, stats) = alignLine(line, maxOf(end, line.timeMs + 1), onsets, grid)
                anchored += stats[0]
                corrections += stats[1]
                snapped += stats[2]
                syllableTotal += stats[3]
                aligned
            }
        }
        return SyncedLyrics(
            lines = synced,
            sections = detectSections(synced),
            report = SyncReport(
                anchoredFraction = if (syllableTotal == 0) 0f else anchored.toFloat() / syllableTotal,
                meanCorrectionMs = if (syllableTotal == 0) 0L else corrections / syllableTotal,
                beatSnappedCount = snapped,
                syllableCount = syllableTotal,
            ),
        )
    }

    fun detectSections(lines: List<LyricLine>): List<LyricSection> {
        val sorted = lines.sortedBy { it.timeMs }
        if (sorted.isEmpty()) return emptyList()
        val keys = sorted.map { normalizeKey(it.text) }
        val counts = keys.filter { it.isNotEmpty() }.groupingBy { it }.eachCount()
        val refrainKey = counts.maxByOrNull { it.value }?.takeIf { it.value >= 2 }?.key
        val sungIndices = sorted.indices.filter { keys[it].isNotEmpty() }
        if (sungIndices.isEmpty()) return List(sorted.size) { LyricSection.INTRO }
        val firstSung = sungIndices.first()
        val lastSung = sungIndices.last()
        val sections = mutableListOf<LyricSection>()
        var previous: LyricSection = LyricSection.CHARANAM
        for (index in sorted.indices) {
            val section = when {
                keys[index].isEmpty() -> {
                    val nextSung = sungIndices.firstOrNull { it > index }
                    val prevSung = sungIndices.lastOrNull { it < index }
                    val gapMs = when {
                        nextSung == null -> Long.MAX_VALUE
                        prevSung == null -> Long.MAX_VALUE
                        else -> sorted[nextSung].timeMs - sorted[prevSung].timeMs
                    }
                    when {
                        index < firstSung -> LyricSection.INTRO
                        index > lastSung -> LyricSection.OUTRO
                        gapMs >= INTERLUDE_MIN_GAP_MS -> LyricSection.INTERLUDE
                        else -> previous
                    }
                }
                refrainKey != null && keys[index] == refrainKey -> LyricSection.PALLAVI
                else -> LyricSection.CHARANAM
            }
            sections += section
            previous = section
        }
        return sections
    }

    fun vocalSegments(frames: List<VocalFrame>): List<VocalSegment> {
        val sorted = frames.sortedBy { it.timeMs }
        if (sorted.isEmpty()) return emptyList()
        val onsets = vocalOnsets(sorted)
        val runs = mutableListOf<List<VocalFrame>>()
        var current = mutableListOf<VocalFrame>()
        var lastVoicedMs: Long? = null
        for (frame in sorted) {
            val voiced = frame.energy >= SEGMENT_ENERGY
            val gap = lastVoicedMs?.let { frame.timeMs - it } ?: 0L
            if (voiced) {
                if (current.isNotEmpty() && gap > SEGMENT_MERGE_GAP_MS) {
                    runs += current
                    current = mutableListOf()
                }
                current += frame
                lastVoicedMs = frame.timeMs
            } else if (current.isNotEmpty() && gap > SEGMENT_MERGE_GAP_MS) {
                runs += current
                current = mutableListOf()
            }
        }
        if (current.isNotEmpty()) runs += current
        return runs.mapNotNull { run ->
            val start = run.first().timeMs
            val end = run.last().timeMs
            if (end - start < SEGMENT_MIN_MS) return@mapNotNull null
            val onsetCount = onsets.count { it in start..end }
            val durationSec = (end - start) / 1000f
            VocalSegment(
                startMs = start,
                endMs = end,
                syllableEstimate = maxOf(1, if (onsetCount > 0) onsetCount else (durationSec * 2.2f).toInt()),
                meanPitchHz = run.map { it.pitchHz }.filter { it > 0f }.average().toFloat().takeIf { it.isFinite() } ?: 0f,
                meanEnergy = run.map { it.energy }.average().toFloat(),
            )
        }
    }

    fun skeletonLines(frames: List<VocalFrame>): List<LyricLine> =
        vocalSegments(frames).map { segment ->
            val count = segment.syllableEstimate.coerceIn(1, 24)
            LyricLine(
                timeMs = segment.startMs,
                text = MutableList(count) { "♪" }.joinToString(" "),
                sungUntilMs = segment.endMs,
            )
        }

    fun sectionLabel(section: LyricSection, tamil: Boolean): String = if (tamil) {
        when (section) {
            LyricSection.INTRO -> "முன்னுரை"
            LyricSection.PALLAVI -> "பல்லவி"
            LyricSection.CHARANAM -> "சரணம்"
            LyricSection.INTERLUDE -> "இடையிசை"
            LyricSection.OUTRO -> "முடிவு"
        }
    } else {
        when (section) {
            LyricSection.INTRO -> "Intro"
            LyricSection.PALLAVI -> "Pallavi"
            LyricSection.CHARANAM -> "Charanam"
            LyricSection.INTERLUDE -> "Interlude"
            LyricSection.OUTRO -> "Outro"
        }
    }

    fun syllableWeight(syllable: String): Float {
        if (syllable.isEmpty()) return 1f
        var weight = 1f
        for (ch in syllable) {
            when (ch.code) {
                0x0BBE, 0x0BC0, 0x0BC2, 0x0BC7, 0x0BC8, 0x0BCB, 0x0BD2,
                0x093E, 0x0940, 0x0942, 0x0947, 0x0948, 0x094B, 0x094C,
                0x0986, 0x0987, 0x0988,
                -> weight = maxOf(weight, 1.5f)
            }
        }
        val vowelRuns = Regex("[aeiouyAEIOUY]{2,}").findAll(syllable).count()
        if (vowelRuns > 0 && syllable.none { it.code > 0x7F }) weight = maxOf(weight, 1.3f)
        return weight
    }

    private fun alignLine(
        line: LyricLine,
        endMs: Long,
        onsets: List<Long>,
        grid: BeatGrid?,
    ): Pair<LyricLine, IntArray> {
        val start = line.timeMs.coerceAtLeast(0L)
        val safeEnd = maxOf(endMs, start + 200L)
        val words = line.text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return line to intArrayOf(0, 0, 0, 0)
        val partsPerWord = words.map { word ->
            MultilingualSyllableSegmenter.segmentWord(word).ifEmpty { listOf(word) }
        }
        val flat = mutableListOf<Pair<Int, String>>()
        partsPerWord.forEachIndexed { wordIndex, parts ->
            parts.forEach { part -> flat += wordIndex to part }
        }
        val spanSec = (safeEnd - start) / 1000f
        val minSyllableMs = if (spanSec > 0f && flat.size / spanSec > RAP_SYLLABLES_PER_SECOND) {
            RAP_MIN_SYLLABLE_MS
        } else {
            MIN_SYLLABLE_MS
        }
        val weights = flat.map { syllableWeight(it.second) }
        val totalWeight = weights.sum().coerceAtLeast(0.001f)
        val idealStarts = mutableListOf<Long>()
        var cursor = start.toFloat()
        for (weight in weights) {
            idealStarts += cursor.toLong()
            cursor += (safeEnd - start) * weight / totalWeight
        }
        var anchored = 0
        var snapped = 0
        var correctionSum = 0L
        val starts = LongArray(flat.size)
        var previousEnd = start
        for (i in flat.indices) {
            val ideal = idealStarts[i]
            val isFirst = i == 0
            val gapPrev = if (isFirst) {
                (idealStarts.getOrNull(1) ?: safeEnd) - ideal
            } else {
                ideal - idealStarts[i - 1]
            }
            val gapNext = (idealStarts.getOrNull(i + 1) ?: safeEnd) - ideal
            val windowHalf = if (isFirst) {
                minOf(600L, maxOf(150L, (safeEnd - start) / 4))
            } else {
                maxOf(120L, minOf(gapPrev, gapNext) / 2)
            }
            val candidates = onsets.filter { onset ->
                onset in (ideal - windowHalf)..(ideal + windowHalf) && onset >= previousEnd
            }
            val chosen = candidates.minByOrNull { abs(it - ideal) }
            val anchor: Long
            if (chosen != null) {
                anchor = chosen.coerceAtLeast(previousEnd)
                anchored++
            } else if (grid != null) {
                val snappedTime = grid.snap(ideal)
                if (abs(snappedTime - ideal) <= BEAT_SNAP_TOLERANCE_MS && snappedTime >= previousEnd) {
                    anchor = snappedTime
                    snapped++
                } else {
                    anchor = maxOf(ideal, previousEnd)
                }
            } else {
                anchor = maxOf(ideal, previousEnd)
            }
            correctionSum += abs(anchor - ideal)
            starts[i] = anchor
            previousEnd = anchor + minSyllableMs
        }
        val timedWords = mutableListOf<LyricWord>()
        var flatCursor = 0
        words.forEachIndexed { wordIndex, word ->
            val parts = partsPerWord[wordIndex]
            val wordStart = starts[flatCursor]
            val wordEnd = if (flatCursor + parts.size < flat.size) {
                starts[flatCursor + parts.size]
            } else {
                safeEnd
            }
            val syllables = if (parts.size < 2) {
                emptyList()
            } else {
                val raw = mutableListOf<LyricSyllable>()
                var charCursor = 0
                parts.forEachIndexed { partIndex, part ->
                    val syllableStart = starts[flatCursor + partIndex]
                    val syllableEnd = if (flatCursor + partIndex + 1 < flat.size) {
                        starts[flatCursor + partIndex + 1]
                    } else {
                        wordEnd
                    }
                    raw += LyricSyllable(
                        startMs = syllableStart,
                        endMs = maxOf(syllableEnd, syllableStart + 1),
                        startChar = charCursor,
                        endChar = charCursor + part.length,
                    )
                    charCursor += part.length
                }
                LyricSyllable.normalized(raw, word.length)
            }
            timedWords += LyricWord(
                startMs = wordStart,
                endMs = maxOf(wordEnd, wordStart + 1),
                text = word,
                syllables = syllables,
            )
            flatCursor += parts.size
        }
        val aligned = line.copy(words = timedWords, sungUntilMs = safeEnd)
        return aligned to intArrayOf(anchored, correctionSum.toInt(), snapped, flat.size)
    }

    private fun medianHop(frames: List<VocalFrame>): Long? {
        if (frames.size < 2) return null
        val diffs = frames.zipWithNext { a, b -> b.timeMs - a.timeMs }.filter { it > 0 }.sorted()
        if (diffs.isEmpty()) return null
        return diffs[diffs.size / 2]
    }

    private fun normalizeKey(text: String): String =
        text.lowercase().map { ch ->
            if (ch.isLetterOrDigit()) ch else ' '
        }.joinToString("").split(Regex("\\s+")).filter { it.isNotBlank() }.joinToString(" ")
}
