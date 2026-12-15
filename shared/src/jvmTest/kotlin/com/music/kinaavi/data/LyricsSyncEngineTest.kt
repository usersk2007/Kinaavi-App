package com.music.kinaavi.data

import com.music.kinaavi.data.lyrics.BeatGrid
import com.music.kinaavi.data.lyrics.LyricLine
import com.music.kinaavi.data.lyrics.LyricSection
import com.music.kinaavi.data.lyrics.LyricWord
import com.music.kinaavi.data.lyrics.LyricsSyncEngine
import com.music.kinaavi.data.lyrics.VocalFrame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSyncEngineTest {

    private fun frames(
        durationMs: Long,
        hopMs: Long = 25L,
        energyAt: (Long) -> Float = { 0.9f },
        onsetTimes: Set<Long> = emptySet(),
    ): List<VocalFrame> = (0..durationMs step hopMs).map { t ->
        VocalFrame(
            timeMs = t,
            energy = energyAt(t),
            pitchHz = if (energyAt(t) > 0.2f) 220f else 0f,
            onsetStrength = if (t in onsetTimes) 1f else 0f,
        )
    }

    @Test
    fun beatGridEstimatesTempoFromOnsetClicks() {
        val clicks = (0..30_000 step 500).map { it.toLong() }.toSet()
        val grid = LyricsSyncEngine.estimateBeatGrid(
            frames(30_000L, onsetTimes = clicks),
        )
        assertTrue("grid must be estimated", grid != null)
        val bpm = grid!!.bpm
        assertTrue("bpm $bpm should be near 120", bpm in 114f..126f)
    }

    @Test
    fun alignLineAnchorsWordsOnVocalOnsets() {
        val onsets = setOf(1_000L, 2_000L, 3_000L, 4_000L)
        val line = LyricLine(timeMs = 1_000L, text = "kaalam selum")
        val aligned = LyricsSyncEngine.alignLine(line, 5_000L, frames(5_000L, onsetTimes = onsets), grid = null)
        assertEquals(2, aligned.words.size)
        assertEquals(1_000L, aligned.words[0].startMs)
        assertEquals(3_000L, aligned.words[1].startMs)
        assertEquals(5_000L, aligned.words[1].endMs)
        assertTrue("each word must carry syllable timing when split", aligned.words.all { it.syllables.isNotEmpty() })
        assertTrue("words stay monotonic", aligned.words.zipWithNext().all { (a, b) -> b.startMs >= a.endMs })
    }

    @Test
    fun syncLyricsReportsAnchoringAndKeepsWordSyncedLines() {
        val onsets = setOf(1_000L, 2_000L, 3_000L, 4_000L)
        val plain = LyricLine(timeMs = 1_000L, text = "kaalam selum")
        val synced = LyricLine(
            timeMs = 5_000L,
            text = "already timed",
            words = listOf(LyricWord(startMs = 5_000L, endMs = 5_800L, text = "already")),
        )
        val result = LyricsSyncEngine.syncLyrics(
            listOf(plain, synced),
            frames(10_000L, onsetTimes = onsets),
            durationMs = 10_000L,
        )
        assertEquals(1f, result.report.anchoredFraction, 0.001f)
        assertEquals(4, result.report.syllableCount)
        assertEquals(synced, result.lines.first { it.timeMs == 5_000L })
    }

    @Test
    fun tamilLongVowelSyllableWeighsHeavier() {
        assertEquals(1.5f, LyricsSyncEngine.syllableWeight("கா"), 0.001f)
        assertEquals(1f, LyricsSyncEngine.syllableWeight("க"), 0.001f)
    }

    @Test
    fun sectionsDetectPallaviCharanamInterludeOutro() {
        val lines = listOf(
            LyricLine(0L, ""),
            LyricLine(5_000L, "pallavi line"),
            LyricLine(9_000L, "verse one"),
            LyricLine(13_000L, ""),
            LyricLine(20_000L, "pallavi line"),
            LyricLine(24_000L, "verse two"),
            LyricLine(28_000L, ""),
        )
        assertEquals(
            listOf(
                LyricSection.INTRO,
                LyricSection.PALLAVI,
                LyricSection.CHARANAM,
                LyricSection.INTERLUDE,
                LyricSection.PALLAVI,
                LyricSection.CHARANAM,
                LyricSection.OUTRO,
            ),
            LyricsSyncEngine.detectSections(lines),
        )
    }

    @Test
    fun skeletonLinesCoverVoicedRegionWithoutLyrics() {
        val onsets = (2_000..6_000 step 500).map { it.toLong() }.toSet()
        val sung = frames(
            8_000L,
            energyAt = { t -> if (t in 2_000..6_000) 0.8f else 0.05f },
            onsetTimes = onsets,
        )
        val segments = LyricsSyncEngine.vocalSegments(sung)
        assertEquals(1, segments.size)
        assertEquals(2_000L, segments[0].startMs)
        assertEquals(6_000L, segments[0].endMs)
        val skeleton = LyricsSyncEngine.skeletonLines(sung)
        assertEquals(1, skeleton.size)
        assertEquals(6_000L, skeleton[0].sungUntilMs)
        assertTrue(skeleton[0].text.split(" ").all { it == "♪" })
    }

    @Test
    fun emptyFramesLeaveLinesUnchangedButStillSectioned() {
        val lines = listOf(LyricLine(1_000L, "hello world"), LyricLine(3_000L, "hello world"))
        val result = LyricsSyncEngine.syncLyrics(lines, emptyList())
        assertEquals(lines, result.lines)
        assertEquals(
            listOf(LyricSection.PALLAVI, LyricSection.PALLAVI),
            result.sections,
        )
    }

    @Test
    fun beatGridSnapsUnanchoredSyllablesToGrid() {
        val grid = BeatGrid(bpm = 120f, phaseMs = 0L, subdivision = 2)
        assertEquals(1_250L, grid.snap(1_300L))
        assertEquals(1_000L, grid.snap(1_010L))
    }
}
