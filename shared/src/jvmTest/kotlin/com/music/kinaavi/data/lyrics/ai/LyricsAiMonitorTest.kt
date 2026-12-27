package com.music.kinaavi.data.lyrics.ai

import com.music.kinaavi.data.lyrics.LyricLine
import com.music.kinaavi.data.lyrics.VocalSegment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsAiMonitorTest {

    private fun segment(start: Long, end: Long) = VocalSegment(
        startMs = start, endMs = end, syllableEstimate = 10, meanPitchHz = 200f, meanEnergy = 0.8f,
    )

    private fun line(start: Long, text: String = "line", until: Long? = null) =
        LyricLine(timeMs = start, text = text, sungUntilMs = until)

    @Test
    fun detectsConstantProviderOffset() {
        // Provider LRC is uniformly 800 ms late vs. the vocals.
        val lines = listOf(line(10_800), line(20_800), line(30_800), line(40_800))
        val segments = listOf(segment(10_000, 12_000), segment(20_000, 22_000), segment(30_000, 32_000), segment(40_000, 42_000))
        assertEquals(-800L, LyricsAiMonitor.estimateOffsetMs(lines, segments))
    }

    @Test
    fun insufficientEvidenceMeansNoCorrection() {
        val lines = listOf(line(10_800))
        val segments = listOf(segment(10_000, 12_000))
        assertEquals(0L, LyricsAiMonitor.estimateOffsetMs(lines, segments))
        assertEquals(0L, LyricsAiMonitor.estimateOffsetMs(lines, emptyList()))
    }

    @Test
    fun applyOffsetShiftsLinesAndClampsAtZero() {
        val shifted = LyricsAiMonitor.applyOffset(listOf(line(500, until = 1_500)), -800L)
        assertEquals(0L, shifted[0].timeMs)
        assertEquals(700L, shifted[0].sungUntilMs)
    }

    @Test
    fun flagsLinesWhereNobodySingsAsSuspect() {
        val lines = listOf(line(10_000, until = 12_000), line(60_000, until = 62_000))
        val segments = listOf(segment(10_000, 12_000))
        val monitored = LyricsAiMonitor.monitor(lines, segments)
        assertFalse(monitored[0].suspectSync)
        assertTrue(monitored[1].suspectSync)
        assertEquals(48_000L, monitored[1].instrumentalBeforeMs)
    }
}
