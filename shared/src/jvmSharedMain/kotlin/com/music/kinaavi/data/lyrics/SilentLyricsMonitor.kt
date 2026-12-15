package com.music.kinaavi.data.lyrics

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object MultilingualSyllableSegmenter {

    fun segmentWord(word: String): List<String> {
        val trimmed = word.trim()
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.any { it.isIndicChar() }) segmentIndic(trimmed) else segmentLatin(trimmed)
    }

    fun segment(text: String): List<String> =
        text.split(Regex("\\s+")).filter { it.isNotBlank() }.flatMap { segmentWord(it) }

    fun syllableCount(text: String): Int = segment(text).size

    private fun Char.isIndicChar(): Boolean = code.let {
        it in 0x0900..0x097F || it in 0x0980..0x09FF || it in 0x0A00..0x0AFF ||
            it in 0x0A80..0x0AFF || it in 0x0B80..0x0BFF || it in 0x0C00..0x0C7F ||
            it in 0x0C80..0x0CFF || it in 0x0D00..0x0D7F
    }

    private fun Char.isIndependentVowel(): Boolean = code.let {
        it in 0x0904..0x0914 || it in 0x0985..0x0994 || it in 0x0A05..0x0A14 ||
            it in 0x0A85..0x0A94 || it in 0x0B85..0x0B94 || it in 0x0C05..0x0C14 ||
            it in 0x0C85..0x0C94 || it in 0x0D05..0x0D14
    }

    private fun Char.isVirama(): Boolean = code in setOf(0x094D, 0x09CD, 0x0A4D, 0x0ACD, 0x0BCD, 0x0C4D, 0x0CCD, 0x0D4D)

    private fun segmentIndic(word: String): List<String> {
        val out = mutableListOf<String>()
        val current = StringBuilder()
        var hasNucleus = false
        fun flush() {
            if (current.isNotEmpty()) out += current.toString()
            current.setLength(0)
            hasNucleus = false
        }
        for (ch in word) {
            val type = Character.getType(ch).toInt()
            val isMark = type == Character.NON_SPACING_MARK.toInt() ||
                type == Character.COMBINING_SPACING_MARK.toInt() ||
                type == Character.ENCLOSING_MARK.toInt()
            when {
                ch.isVirama() -> {
                    current.append(ch)
                    hasNucleus = false
                }
                ch.isIndependentVowel() -> {
                    if (current.isNotEmpty() && hasNucleus) flush()
                    current.append(ch)
                    hasNucleus = true
                }
                isMark -> {
                    current.append(ch)
                    hasNucleus = true
                }
                current.isEmpty() -> {
                    current.append(ch)
                    hasNucleus = true
                }
                !hasNucleus -> {
                    current.append(ch)
                    hasNucleus = true
                }
                current.lastOrNull()?.isVirama() == true -> {
                    current.append(ch)
                    hasNucleus = true
                }
                else -> flush().also {
                    current.append(ch)
                    hasNucleus = true
                }
            }
        }
        flush()
        return out
    }

    private fun Char.isLatinVowel(): Boolean = lowercase() in "aeiouy"

    private fun segmentLatin(word: String): List<String> {
        val vowelRuns = mutableListOf<IntRange>()
        var i = 0
        while (i < word.length) {
            if (word[i].isLatinVowel()) {
                var j = i
                while (j < word.length && word[j].isLatinVowel()) j++
                vowelRuns += i until j
                i = j
            } else {
                i++
            }
        }
        if (vowelRuns.isEmpty()) return listOf(word)
        if (vowelRuns.size == 1) return listOf(word)
        val boundaries = mutableListOf<Int>()
        for (k in 0 until vowelRuns.size - 1) {
            val consonantStart = vowelRuns[k].last + 1
            val consonantEnd = vowelRuns[k + 1].first
            val boundary = if (consonantEnd - consonantStart <= 0) consonantEnd else consonantEnd - 1
            boundaries += boundary
        }
        val out = mutableListOf<String>()
        var start = 0
        for (boundary in boundaries) {
            out += word.substring(start, boundary)
            start = boundary
        }
        out += word.substring(start)
        return out.filter { it.isNotEmpty() }
    }
}

data class LyricsCorrectionReport(
    val trackKey: String,
    val expectedText: String,
    val heardText: String,
    val positionMs: Long,
)

class SilentLyricsMonitor(
    val lookAheadMs: Long = 9_000L,
    private val minSimilarity: Float = 0.5f,
) {

    private val _corrections = MutableStateFlow<List<LyricsCorrectionReport>>(emptyList())
    val corrections: StateFlow<List<LyricsCorrectionReport>> = _corrections.asStateFlow()

    fun drainCorrections(): List<LyricsCorrectionReport> {
        val drained = _corrections.value
        _corrections.value = emptyList()
        return drained
    }

    fun linesInLookAhead(lines: List<LyricLine>, positionMs: Long): List<LyricLine> =
        lines.filter { it.timeMs in positionMs..(positionMs + lookAheadMs) }

    fun similarity(expected: String, heard: String): Float {
        val expectedTokens = normalizeTokens(expected)
        val heardTokens = normalizeTokens(heard)
        if (expectedTokens.isEmpty() || heardTokens.isEmpty()) return 0f
        val intersection = expectedTokens.intersect(heardTokens).size
        val union = expectedTokens.union(heardTokens).size
        return if (union == 0) 0f else intersection.toFloat() / union
    }

    fun isMismatch(expected: String, heard: String): Boolean = similarity(expected, heard) < minSimilarity

    fun evaluate(
        trackKey: String,
        candidate: LyricLine,
        heardText: String,
        onsetMs: Long,
        lineEndMs: Long,
    ): LyricLine? {
        if (isMismatch(candidate.text, heardText)) {
            _corrections.value = _corrections.value + LyricsCorrectionReport(
                trackKey = trackKey,
                expectedText = candidate.text,
                heardText = heardText,
                positionMs = onsetMs,
            )
            return null
        }
        if (candidate.isWordSynced) return candidate
        return upgradeToWordSync(candidate, onsetMs, lineEndMs)
    }

    fun upgradeToWordSync(line: LyricLine, startMs: Long, endMs: Long): LyricLine {
        if (line.words.isNotEmpty()) return line
        val words = line.text.split(Regex("\\s+")).filter { it.isNotBlank() }
        if (words.isEmpty()) return line
        val safeStart = startMs.coerceAtLeast(0)
        val safeEnd = maxOf(endMs, safeStart + words.size * 120L)
        val weights = words.map { MultilingualSyllableSegmenter.segmentWord(it).size.coerceAtLeast(1) }
        val totalWeight = weights.sum().coerceAtLeast(1)
        val span = safeEnd - safeStart
        var cursor = safeStart
        val timedWords = words.mapIndexed { index, word ->
            val isLast = index == words.lastIndex
            val wordSpan = if (isLast) {
                safeEnd - cursor
            } else {
                (span * weights[index] / totalWeight).coerceAtLeast(80L)
            }
            val wordStart = cursor
            val wordEnd = if (isLast) safeEnd else (wordStart + wordSpan).coerceAtMost(safeEnd)
            cursor = wordEnd
            val syllables = syllablesOf(word, wordStart, wordEnd)
            LyricWord(startMs = wordStart, endMs = wordEnd, text = word, syllables = syllables)
        }
        return line.copy(timeMs = safeStart, words = timedWords, sungUntilMs = safeEnd)
    }

    fun processLookAhead(
        trackKey: String,
        lines: List<LyricLine>,
        positionMs: Long,
        heardByLineStart: Map<Long, String>,
        onsetsByLineStart: Map<Long, Long> = emptyMap(),
    ): List<LyricLine> {
        val sorted = lines.sortedBy { it.timeMs }
        return sorted.mapIndexed { index, line ->
            if (line.timeMs !in positionMs..(positionMs + lookAheadMs)) {
                line
            } else {
                val heard = heardByLineStart[line.timeMs]
                if (heard.isNullOrBlank()) {
                    line
                } else {
                    val end = sorted.getOrNull(index + 1)?.timeMs ?: (line.timeMs + 5_000L)
                    evaluate(trackKey, line, heard, onsetsByLineStart[line.timeMs] ?: line.timeMs, end) ?: line
                }
            }
        }
    }

    private fun syllablesOf(word: String, startMs: Long, endMs: Long): List<LyricSyllable> {
        val parts = MultilingualSyllableSegmenter.segmentWord(word)
        if (parts.size < 2) return emptyList()
        val span = (endMs - startMs).coerceAtLeast(parts.size.toLong())
        val raw = mutableListOf<LyricSyllable>()
        var charCursor = 0
        var timeCursor = startMs
        parts.forEachIndexed { index, part ->
            val partEnd = if (index == parts.lastIndex) {
                endMs
            } else {
                timeCursor + span * part.length / word.length
            }
            raw += LyricSyllable(
                startMs = timeCursor,
                endMs = maxOf(partEnd, timeCursor + 1),
                startChar = charCursor,
                endChar = charCursor + part.length,
            )
            charCursor += part.length
            timeCursor = raw.last().endMs
        }
        return LyricSyllable.normalized(raw, word.length)
    }

    private fun normalizeTokens(text: String): Set<String> {
        val cleaned = text.lowercase().map { ch ->
            if (ch.isLetterOrDigit() || ch.isIndicCharForNormalize()) ch else ' '
        }.joinToString("")
        val syllables = MultilingualSyllableSegmenter.segment(cleaned)
        return syllables.map { it.trim() }.filter { it.isNotBlank() }.toSet()
    }

    private fun Char.isIndicCharForNormalize(): Boolean = code.let {
        it in 0x0900..0x097F || it in 0x0980..0x09FF || it in 0x0A00..0x0AFF ||
            it in 0x0A80..0x0AFF || it in 0x0B80..0x0BFF || it in 0x0C00..0x0C7F ||
            it in 0x0C80..0x0CFF || it in 0x0D00..0x0D7F
    }
}
