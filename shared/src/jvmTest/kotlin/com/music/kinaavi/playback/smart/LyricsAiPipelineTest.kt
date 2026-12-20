package com.music.kinaavi.playback.smart

import com.music.kinaavi.data.lyrics.LyricLine
import com.music.kinaavi.data.lyrics.LyricAlignment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricsAiPipelineTest {

    private fun line(ms: Long, text: String, sungUntil: Long? = null) =
        LyricLine(timeMs = ms, text = text, sungUntilMs = sungUntil, alignment = LyricAlignment.Start)

    @Test
    fun instrumentalDetectorDefaultsToNonInstrumentalWhenNoAnalysis() {
        val v = InstrumentalDetector.analyze(FloatArray(0), FloatArray(0), 44_100.0)
        assertFalse("No analysis must not fabricate Instrumental", v.instrumental)
    }

    @Test
    fun instrumentalDetectorWithoutNativeAnalysisIsConservative() {
        // No native analysis on the JVM test host: must NOT fabricate "Instrumental".
        val silent = FloatArray(64) { 0f }
        val v = InstrumentalDetector.analyze(silent, silent, 44_100.0)
        assertFalse("Conservative default when analysis unavailable", v.instrumental)
    }

    @Test
    fun hardwareClockSyncFrameToMsIsMonotonic() {
        val frameRate = InstrumentalDetector.frameRate
        val a = HardwareClockSync.frameToMs(0, frameRate)
        val b = HardwareClockSync.frameToMs(100, frameRate)
        assertTrue(b > a)
    }

    @Test
    fun hardwareClockSyncCorrectsDrift() {
        // Analysis clock runs fast by 100ms/s; after 2s the correction is 200ms.
        val corrected = HardwareClockSync.correctDrift(ms = 5_000L, elapsedSeconds = 2.0, driftMsPerSecond = 100.0)
        assertEquals(4_800L, corrected)
    }

    @Test
    fun hardwareClockSyncVocalAtMsClampsBounds() {
        val curve = floatArrayOf(0f, 0.5f, 1f)
        val fps = 100.0 // explicit so clamping is deterministic without native lib
        assertEquals(0f, HardwareClockSync.vocalAtMs(curve, -100L, fps), 0.001f)
        assertEquals(1f, HardwareClockSync.vocalAtMs(curve, 1_000_000L, fps), 0.001f)
        assertEquals(0.5f, HardwareClockSync.vocalAtMs(curve, 10L, fps), 0.001f)
    }

    @Test
    fun wrongLyricsRejectsRunsPastAudio() {
        val lines = listOf(line(0, "ok", sungUntil = 2_000), line(9_000, "too long", sungUntil = 12_000))
        val (kept, rejected) = WrongLyricsRejector.filter(lines, trackDurationMs = 10_000)
        assertEquals(1, kept.size)
        assertEquals(1, rejected.size)
        assertEquals("too long", rejected.single().line.text)
    }

    @Test
    fun wrongLyricsRejectsTooShortLines() {
        val lines = listOf(line(0, "ok", sungUntil = 2_000), line(3_000, "mumble", sungUntil = 3_100))
        val (kept, rejected) = WrongLyricsRejector.filter(lines, trackDurationMs = 30_000)
        assertEquals(1, kept.size)
        assertEquals("mumble", rejected.single().line.text)
    }

    @Test
    fun wrongLyricsKeepsValidLines() {
        val lines = listOf(line(0, "one", sungUntil = 2_000), line(3_000, "two", sungUntil = 5_000))
        val (kept, rejected) = WrongLyricsRejector.filter(lines, trackDurationMs = 30_000)
        assertEquals(2, kept.size)
        assertTrue(rejected.isEmpty())
    }

    @Test
    fun wrongLyricsDetectsTimestampCollision() {
        val lines = listOf(line(1_000, "a"), line(1_000, "b"))
        assertTrue(WrongLyricsRejector.hasTimestampCollision(lines))
        assertFalse(WrongLyricsRejector.hasTimestampCollision(listOf(line(1_000, "a"), line(2_000, "b"))))
    }

    @Test
    fun transcriberReturnsNotApplicableForExistingLyrics() = kotlinx.coroutines.runBlocking {
        val t = AutomaticLyricsTranscriber(modelPath = { null })
        // Existing source lyrics -> NotApplicable (no re-transcribe), regardless of audio.
        val r2 = t.transcribe(FloatArray(10) { 0f }, FloatArray(10) { 0f }, 44_100.0, sourceLyrics = listOf(line(0, "x")))
        assertTrue(r2 is AutomaticLyricsTranscriber.Result.NotApplicable)
    }

    @Test
    fun transcriberReturnsModelUnavailableWhenNoModel() = kotlinx.coroutines.runBlocking {
        val t = AutomaticLyricsTranscriber(modelPath = { null })
        // No native analysis (honest non-instrumental) + no lyrics + no model -> ModelUnavailable, never fake lyrics.
        val r = t.transcribe(FloatArray(10) { 0f }, FloatArray(10) { 0f }, 44_100.0, sourceLyrics = null)
        assertTrue(r is AutomaticLyricsTranscriber.Result.ModelUnavailable)
    }
}
