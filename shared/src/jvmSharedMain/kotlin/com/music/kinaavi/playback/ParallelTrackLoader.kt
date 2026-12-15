package com.music.kinaavi.playback

import com.music.kinaavi.data.lyrics.LyricLine
import com.music.kinaavi.data.lyrics.LyricsSyncEngine
import com.music.kinaavi.data.lyrics.VocalFrame
import com.music.kinaavi.data.sources.QualityBadge
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull

data class TrackLoadResult(
    val streamUrl: String?,
    val badge: QualityBadge?,
    val lyrics: List<LyricLine>?,
    val moodTags: List<String> = emptyList(),
    val fromCache: Boolean = false,
)

class ParallelTrackLoader(
    val timeoutMs: Long = 5_000L,
    private val cacheMaxEntries: Int = 64,
) {

    private val lock = Any()
    private val cache = object : LinkedHashMap<String, TrackLoadResult>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TrackLoadResult>?): Boolean =
            size > cacheMaxEntries
    }

    fun cached(key: String): TrackLoadResult? = synchronized(lock) { cache[key] }

    suspend fun load(
        key: String,
        resolveStream: suspend () -> String?,
        resolveBadge: suspend (streamUrl: String) -> QualityBadge?,
        resolveLyrics: suspend () -> List<LyricLine>?,
        resolveMood: suspend () -> List<String> = { emptyList() },
        vocalFrames: () -> List<VocalFrame> = { emptyList() },
        trackDurationMs: Long = Long.MAX_VALUE,
    ): TrackLoadResult {
        cached(key)?.let { return it.copy(fromCache = true) }
        val result = coroutineScope {
            val streamDeferred = async {
                runCatching { withTimeoutOrNull(timeoutMs) { resolveStream() } }.getOrNull()
            }
            val badgeDeferred = async {
                val stream = streamDeferred.await()
                if (stream == null) {
                    null
                } else {
                    runCatching { withTimeoutOrNull(timeoutMs) { resolveBadge(stream) } }.getOrNull()
                }
            }
            val lyricsDeferred = async {
                runCatching { withTimeoutOrNull(timeoutMs) { resolveLyrics() } }.getOrNull()
            }
            val moodDeferred = async {
                runCatching { withTimeoutOrNull(timeoutMs) { resolveMood() } }.getOrNull().orEmpty()
            }
            val rawLyrics = lyricsDeferred.await()
            val frames = runCatching { vocalFrames() }.getOrDefault(emptyList())
            val syncedLyrics = if (rawLyrics != null && frames.isNotEmpty()) {
                runCatching { LyricsSyncEngine.syncLyrics(rawLyrics, frames, trackDurationMs).lines }
                    .getOrDefault(rawLyrics)
            } else {
                rawLyrics
            }
            TrackLoadResult(
                streamUrl = streamDeferred.await(),
                badge = badgeDeferred.await(),
                lyrics = syncedLyrics,
                moodTags = moodDeferred.await(),
            )
        }
        if (result.streamUrl != null) {
            synchronized(lock) { cache[key] = result }
        }
        return result
    }

    fun evict(key: String) {
        synchronized(lock) { cache.remove(key) }
    }

    fun clearCache() {
        synchronized(lock) { cache.clear() }
    }
}
