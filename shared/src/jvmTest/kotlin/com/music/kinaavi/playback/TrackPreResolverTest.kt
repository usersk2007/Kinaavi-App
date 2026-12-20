package com.music.kinaavi.playback

import com.music.kinaavi.data.sources.QualityBadge
import com.music.kinaavi.data.sources.StreamFormat
import com.music.kinaavi.data.sources.ForcedAtmosPolicy
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.atomic.AtomicInteger

class TrackPreResolverTest {

    private val badgeForFlac = ForcedAtmosPolicy.badgeFor(StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000))

    private fun streamUrl(value: String?) = { value }

    private fun formatOf(format: StreamFormat) = { _: String -> format }

    private fun badgeOf(badge: QualityBadge?) = { _: StreamFormat -> badge }

    @Test
    fun resolvesAllThreeInParallelAndCaches() = runBlocking {
        val streamCalls = AtomicInteger(0)
        val formatCalls = AtomicInteger(0)
        val badgeCalls = AtomicInteger(0)
        val resolver = TrackPreResolver(timeoutMs = 5_000)

        val result = resolver.preResolve(
            trackId = "track-1",
            resolveStream = { streamCalls.incrementAndGet(); "https://stream.example/track.flac" },
            resolveFormat = { formatCalls.incrementAndGet(); StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000) },
            resolveBadge = { badgeCalls.incrementAndGet(); badgeForFlac },
        )

        assertEquals("https://stream.example/track.flac", result.streamUrl)
        assertNotNull(result.format)
        assertEquals("flac", result.format?.codec)
        assertNotNull(result.badge)
        assertEquals("FLAC · 24-bit · 192 kHz", result.badge?.label)
        assertFalse(result.fromCache)
        assertTrue(result.resolvedInMs >= 0)
        assertEquals(1, streamCalls.get())
        assertEquals(1, formatCalls.get())
        assertEquals(1, badgeCalls.get())
        assertEquals(1, resolver.size)
    }

    @Test
    fun secondCallReturnsCacheHit() = runBlocking {
        val resolver = TrackPreResolver(timeoutMs = 5_000)
        resolver.preResolve(
            trackId = "track-1",
            resolveStream = { "https://stream.example/track.flac" },
            resolveFormat = { StreamFormat(codec = "flac") },
            resolveBadge = { badgeForFlac },
        )

        val cached = resolver.preResolve(
            trackId = "track-1",
            resolveStream = { error("should not be called") },
            resolveFormat = { error("should not be called") },
            resolveBadge = { error("should not be called") },
        )

        assertTrue(cached.fromCache)
        assertEquals("https://stream.example/track.flac", cached.streamUrl)
        assertEquals(1, resolver.size)
    }

    @Test
    fun slowStreamTimesOutWithinBudget() = runBlocking {
        val resolver = TrackPreResolver(timeoutMs = 50)
        val start = System.currentTimeMillis()

        val result = resolver.preResolve(
            trackId = "slow",
            resolveStream = { delay(500); "late" },
            resolveFormat = { error("should not be called") },
            resolveBadge = { error("should not be called") },
        )

        val elapsed = System.currentTimeMillis() - start
        assertNull(result.streamUrl)
        assertTrue("elapsed=${elapsed}ms should be < 350", elapsed < 350)
    }

    @Test
    fun lruCacheEvictsOldestWhenOverCapacity() = runBlocking {
        val resolver = TrackPreResolver(timeoutMs = 5_000, maxCacheEntries = 2)

        resolver.preResolve("t1", { "url1" }, { StreamFormat(codec = "mp3") }, { null })
        resolver.preResolve("t2", { "url2" }, { StreamFormat(codec = "mp3") }, { null })
        // t1 and t2 cached; adding t3 evicts t1 (oldest)
        resolver.preResolve("t3", { "url3" }, { StreamFormat(codec = "mp3") }, { null })

        assertEquals(2, resolver.size)
        assertNull(resolver.cached("t1"))
        assertNotNull(resolver.cached("t2"))
        assertNotNull(resolver.cached("t3"))
    }

    @Test
    fun evictRemovesSpecificEntry() = runBlocking {
        val resolver = TrackPreResolver(timeoutMs = 5_000)
        resolver.preResolve("t1", { "url1" }, { StreamFormat(codec = "mp3") }, { null })
        assertNotNull(resolver.cached("t1"))

        resolver.evict("t1")
        assertNull(resolver.cached("t1"))
        assertEquals(0, resolver.size)
    }

    @Test
    fun clearCacheEmpties() = runBlocking {
        val resolver = TrackPreResolver(timeoutMs = 5_000)
        resolver.preResolve("t1", { "url1" }, { StreamFormat(codec = "mp3") }, { null })
        resolver.preResolve("t2", { "url2" }, { StreamFormat(codec = "mp3") }, { null })
        assertEquals(2, resolver.size)

        resolver.clearCache()
        assertNull(resolver.cached("t1"))
        assertNull(resolver.cached("t2"))
        assertEquals(0, resolver.size)
    }
}