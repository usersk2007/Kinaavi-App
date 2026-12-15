package com.music.kinaavi.data

import com.music.kinaavi.data.lyrics.LyricLine
import com.music.kinaavi.data.lyrics.LyricWord
import com.music.kinaavi.data.lyrics.LyricsSerialFormat
import com.music.kinaavi.data.lyrics.MultilingualSyllableSegmenter
import com.music.kinaavi.data.lyrics.SilentLyricsMonitor
import com.music.kinaavi.data.lyrics.serializeLyrics
import com.music.kinaavi.data.lyrics.toAss
import com.music.kinaavi.data.lyrics.toSrt
import com.music.kinaavi.data.lyrics.toTtmlBody
import com.music.kinaavi.data.lyrics.toTxt
import com.music.kinaavi.data.lyrics.toVtt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsSerializersAndMonitorTest {

    private val lines = listOf(
        LyricLine(
            timeMs = 1_000,
            text = "Hello beautiful world",
            words = listOf(
                LyricWord(1_000, 1_500, "Hello"),
                LyricWord(1_500, 2_500, "beautiful"),
                LyricWord(2_500, 3_000, "world"),
            ),
        ),
        LyricLine(timeMs = 4_000, text = "Second line here"),
    )

    @Test
    fun srtVttAssTxtTtmlSerializeWithTimestamps() {
        val srt = lines.toSrt()
        assertTrue(srt.contains("00:00:01,000 --> 00:00:03,000"))
        val vtt = lines.toVtt()
        assertTrue(vtt.startsWith("WEBVTT"))
        assertTrue(vtt.contains("<00:01.500>beautiful"))
        val ass = lines.toAss()
        assertTrue(ass.contains("{\\kf100}beautiful"))
        assertEquals("Hello beautiful world\nSecond line here", lines.toTxt())
        val ttml = lines.toTtmlBody()
        assertTrue(ttml.contains("<span begin=\"00:00:01.500\""))
        assertTrue(lines.serializeLyrics(LyricsSerialFormat.SRT) == srt)
    }

    @Test
    fun tamilAndMalayalamSegmentIntoSyllableNuclei() {
        val tamil = MultilingualSyllableSegmenter.segmentWord("வணக்கம்")
        assertEquals(4, tamil.size)
        assertEquals("வணக்கம்", tamil.joinToString(""))
        val malayalam = MultilingualSyllableSegmenter.segmentWord("മലയാളം")
        assertEquals(4, malayalam.size)
        assertEquals("മലയാളം", malayalam.joinToString(""))
        val hindi = MultilingualSyllableSegmenter.segmentWord("नमस्ते")
        assertEquals(3, hindi.size)
        assertEquals(listOf("beau", "ti", "ful"), MultilingualSyllableSegmenter.segmentWord("beautiful"))
    }

    @Test
    fun monitorRejectsMismatchAndQueuesSilentCorrection() {
        val monitor = SilentLyricsMonitor()
        val result = monitor.evaluate(
            trackKey = "t1",
            candidate = LyricLine(timeMs = 1_000, text = "hello beautiful world"),
            heardText = "totally unrelated spoken words here",
            onsetMs = 1_000,
            lineEndMs = 4_000,
        )
        assertNull(result)
        assertEquals(1, monitor.corrections.value.size)
        assertEquals("t1", monitor.corrections.value.first().trackKey)
    }

    @Test
    fun monitorUpgradesLineOnlyLyricsToWordSync() {
        val monitor = SilentLyricsMonitor()
        val upgraded = monitor.upgradeToWordSync(
            LyricLine(timeMs = 1_000, text = "beautiful world"),
            startMs = 1_000,
            endMs = 5_000,
        )
        assertEquals(2, upgraded.words.size)
        assertEquals(1_000L, upgraded.words.first().startMs)
        assertEquals(5_000L, upgraded.words.last().endMs)
        assertTrue(upgraded.words.first().syllables.size >= 2)
    }

    @Test
    fun lookAheadWindowKeepsOnlyNextNineSeconds() {
        val monitor = SilentLyricsMonitor()
        val window = monitor.linesInLookAhead(lines, positionMs = 0)
        assertTrue(window.all { it.timeMs <= 9_000L })
        assertEquals(2, window.size)
    }
}
