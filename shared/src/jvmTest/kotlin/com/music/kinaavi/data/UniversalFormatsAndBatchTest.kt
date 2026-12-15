package com.music.kinaavi.data

import com.music.kinaavi.data.download.BatchItem
import com.music.kinaavi.data.download.KinaaviBatchDownloadEngine
import com.music.kinaavi.data.download.LyricsAttachment
import com.music.kinaavi.data.download.UniversalAudioFormat
import com.music.kinaavi.data.download.UniversalDownloadRequest
import com.music.kinaavi.data.download.UniversalFormats
import com.music.kinaavi.data.download.UniversalVideoFormat
import com.music.kinaavi.data.download.VideoQualityTier
import com.music.kinaavi.data.download.VideoStreamInfo
import com.music.kinaavi.data.download.BatchItemState
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class UniversalFormatsAndBatchTest {

    @Test
    fun tiersSortUpTo16KAndBestAvailableWins() {
        val streams = listOf(
            VideoStreamInfo(1080, UniversalVideoFormat.MP4, "u1080"),
            VideoStreamInfo(8640, UniversalVideoFormat.WEBM, "u8640"),
            VideoStreamInfo(144, UniversalVideoFormat.MP4, "u144"),
            VideoStreamInfo(4320, UniversalVideoFormat.MKV, "u4320"),
        )
        val sorted = UniversalFormats.sortedStreams(streams)
        assertEquals(listOf(144, 1080, 4320, 8640), sorted.map { it.height })
        val best = UniversalFormats.pickVideoStream(UniversalDownloadRequest(), streams)
        assertEquals(8640, best?.height)
        assertEquals(VideoQualityTier.P1440, VideoQualityTier.fromHeight(2000))
    }

    @Test
    fun cappedTierPicksHighestAtOrBelow() {
        val streams = listOf(
            VideoStreamInfo(720, UniversalVideoFormat.MP4, "u720"),
            VideoStreamInfo(2160, UniversalVideoFormat.MP4, "u2160"),
            VideoStreamInfo(1080, UniversalVideoFormat.MP4, "u1080"),
        )
        val picked = UniversalFormats.pickVideoStream(
            UniversalDownloadRequest(videoTier = VideoQualityTier.P1080),
            streams,
        )
        assertEquals(1080, picked?.height)
    }

    @Test
    fun formatCatalogCoversEveryRequiredContainer() {
        assertEquals(
            setOf("mp4", "mkv", "webm", "mov", "avi", "ts", "3gp"),
            UniversalVideoFormat.entries.map { it.extension }.toSet(),
        )
        assertEquals(
            setOf("flac", "m4a", "wav", "opus", "ogg", "mp3", "aiff", "wma"),
            UniversalAudioFormat.entries.map { it.extension }.toSet(),
        )
        assertTrue(UniversalAudioFormat.FLAC.lossless)
        assertTrue(UniversalAudioFormat.ALAC.lossless)
        assertEquals(LyricsAttachment.BOTH, UniversalDownloadRequest().lyricsAttachment)
    }

    @Test
    fun batchEngineBoundsConcurrencyAndCompletesUnlimitedQueue() = runBlocking {
        val active = AtomicInteger(0)
        val maxActive = AtomicInteger(0)
        val engine = KinaaviBatchDownloadEngine(maxConcurrent = 3) { item ->
            val now = active.incrementAndGet()
            maxActive.updateAndGet { maxOf(it, now) }
            delay(40)
            active.decrementAndGet()
            check(item.id.isNotBlank())
        }
        val items = (1..24).map { BatchItem(id = "item-$it", title = "Track $it") }
        engine.submitAll(items)
        engine.awaitIdle()
        val done = engine.items.value
        assertEquals(24, done.size)
        assertTrue(done.all { it.state == BatchItemState.DONE })
        assertTrue("maxActive=${maxActive.get()}", maxActive.get() in 2..3)
    }

    @Test
    fun batchEngineRecordsFailuresWithoutStallingOthers() = runBlocking {
        val engine = KinaaviBatchDownloadEngine(maxConcurrent = 2) { item ->
            if (item.id == "bad") error("network down")
        }
        engine.submitAll(listOf(BatchItem("ok", "Ok"), BatchItem("bad", "Bad")))
        engine.awaitIdle()
        val byId = engine.items.value.associateBy { it.id }
        assertEquals(BatchItemState.DONE, byId.getValue("ok").state)
        assertEquals(BatchItemState.FAILED, byId.getValue("bad").state)
    }
}
