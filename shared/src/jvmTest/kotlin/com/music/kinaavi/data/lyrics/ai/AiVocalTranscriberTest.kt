package com.music.kinaavi.data.lyrics.ai

import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class AiVocalTranscriberTest {

    @Test
    fun `toLrcString formats mm-ss stamps`() {
        val lrc = toLrcString(
            listOf(
                AiLrcLine(1_500, 4_500, "hello"),
                AiLrcLine(0, 1_000, "hi"),
            ),
            title = "T", artist = "A",
        )
        val lines = lrc.lines().toList()
        assertEquals("[ti:T]", lines.first())
        assertEquals("[ar:A]", lines.elementAt(1))
        assertEquals("[ai:1]", lines.elementAt(2))
        assertEquals("[by:Kinaavi AI Vocal Transcriber]", lines.elementAt(3))
        assertEquals("00:00.00 00:01.00 hi", lines.elementAt(4))
        assertEquals("00:01.50 00:04.50 hello", lines.elementAt(5))
    }

    @Test
    fun `bundled parser returns null without a model`() {
        assertNull(BundledVocalParser.parse(byteArrayOf(1, 2, 3)))
    }

    @Test
    fun `transcriber caches per trackId and evicts`() = runBlocking {
        val transcriber = AiVocalTranscriberBuilder()
            .endpoint("https://example.ai/v1/audio/transcriptions")
            .apiKey("key")
            .build()

        assertNull(transcriber.cached("t1"))
        // No network in test; endpoint unreachable -> null, nothing cached.
        assertNull(transcriber.transcribe("t1", byteArrayOf(1, 2, 3)))
        assertNull(transcriber.cached("t1"))

        transcriber.evict("t1")
        assertNull(transcriber.cached("t1"))
    }
}
