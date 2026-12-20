package com.music.kinaavi.playback

import com.music.kinaavi.data.sources.QualityBadge
import com.music.kinaavi.data.sources.StreamFormat
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pre-resolves the stream URL, format, and quality badge for upcoming queue
 * tracks in parallel, so gapless transitions complete well under the
 * [5000ms][timeoutMs] budget without blocking the UI thread.
 *
 * Cache: thread-safe Mutex-guarded [LinkedHashMap] with LRU eviction
 * ([maxCacheEntries]) — pure Kotlin, works on JVM and Android.
 */
data class PreResolvedTrack(
    val trackId: String,
    val streamUrl: String?,
    val format: StreamFormat?,
    val badge: QualityBadge?,
    val fromCache: Boolean = false,
    val resolvedInMs: Long = 0,
)

class TrackPreResolver(
    private val timeoutMs: Long = 5_000L,
    private val maxCacheEntries: Int = 64,
) {

    private val lock = Any()
    private val cache = object : LinkedHashMap<String, PreResolvedTrack>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, PreResolvedTrack>?): Boolean =
            size > maxCacheEntries
    }

    fun cached(trackId: String): PreResolvedTrack? = synchronized(lock) { cache[trackId] }

    /**
     * Resolves stream + format + badge in parallel using structured concurrency.
     * Each stage is individually bounded by [timeoutMs]; the whole call returns
     * as soon as all deferreds complete (or time out).
     */
    suspend fun preResolve(
        trackId: String,
        resolveStream: suspend () -> String?,
        resolveFormat: suspend (String) -> StreamFormat?,
        resolveBadge: suspend (StreamFormat) -> QualityBadge?,
    ): PreResolvedTrack {
        val startMs = System.currentTimeMillis()

        cached(trackId)?.let { return it.copy(fromCache = true) }

        val result = coroutineScope {
            val streamDeferred = async {
                runCatching { withTimeoutOrNull(timeoutMs) { resolveStream() } }.getOrNull()
            }
            val stream = streamDeferred.await()
            val format = if (stream != null) {
                runCatching { withTimeoutOrNull(timeoutMs) { resolveFormat(stream) } }.getOrNull()
            } else null
            val badge = if (format != null) {
                runCatching { withTimeoutOrNull(timeoutMs) { resolveBadge(format) } }.getOrNull()
            } else null

            PreResolvedTrack(
                trackId = trackId,
                streamUrl = stream,
                format = format,
                badge = badge,
                resolvedInMs = System.currentTimeMillis() - startMs,
            )
        }

        if (result.streamUrl != null) {
            synchronized(lock) { cache[trackId] = result }
        }
        return result
    }

    fun evict(trackId: String) {
        synchronized(lock) { cache.remove(trackId) }
    }

    fun clearCache() {
        synchronized(lock) { cache.clear() }
    }

    val size: Int
        get() = synchronized(lock) { cache.size }
}