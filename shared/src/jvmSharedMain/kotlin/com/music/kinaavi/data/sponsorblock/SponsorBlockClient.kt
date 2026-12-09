package com.music.kinaavi.data.sponsorblock

import com.music.kinaavi.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class SkipSegment(
    val uuid: String,
    val category: String,
    val startSec: Double,
    val endSec: Double,
)

/**
 * Privacy-preserving SponsorBlock client (inspired by PipePipe, Metrolist, and SimpMusic)
 * supporting hash-prefix queries (`skipSegments/{4-char-sha256}`) to avoid leaking video IDs.
 * Automatically skips `sponsor`, `music_offtopic`, `intro`, `outro`, and `selfpromo` sections.
 */
object SponsorBlockClient {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(5, TimeUnit.SECONDS)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }
    private val segmentCache = ConcurrentHashMap<String, List<SkipSegment>>()
    private val categoriesJson = URLEncoder.encode(
        """["sponsor","intro","outro","selfpromo","interaction","music_offtopic"]""",
        "UTF-8",
    )

    suspend fun getSegments(videoId: String): List<SkipSegment> = withContext(Dispatchers.IO) {
        if (videoId.isBlank() || videoId.contains(':')) return@withContext emptyList()
        segmentCache[videoId]?.let { return@withContext it }

        val prefix = MessageDigest.getInstance("SHA-256")
            .digest(videoId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
            .take(4)

        val hashUrl = "https://sponsor.ajay.app/api/skipSegments/$prefix?categories=$categoriesJson"
        val hashReq = Request.Builder()
            .url(hashUrl)
            .header("User-Agent", "Kinaavi/0.9.0")
            .get()
            .build()
        val body = runCatching {
            client.newCall(hashReq).execute().use { res ->
                when (res.code) {
                    200 -> res.body.string()
                    404 -> "[]"
                    else -> null
                }
            }
        }.getOrNull()

        val parsed = if (!body.isNullOrBlank()) {
            parseHashPrefixResponse(body, videoId)
        } else {
            emptyList()
        }
        segmentCache[videoId] = parsed
        parsed
    }

    internal fun parseHashPrefixResponse(body: String, targetVideoId: String): List<SkipSegment> {
        val root = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: return emptyList()
        val out = mutableListOf<SkipSegment>()
        for (entry in root) {
            val obj = runCatching { entry.jsonObject }.getOrNull() ?: continue
            val vid = obj["videoID"]?.jsonPrimitive?.content ?: continue
            if (vid != targetVideoId) continue
            val segments = obj["segments"]?.jsonArray ?: continue
            for (seg in segments) {
                val segObj = runCatching { seg.jsonObject }.getOrNull() ?: continue
                val cat = segObj["category"]?.jsonPrimitive?.content ?: continue
                val uuid = segObj["UUID"]?.jsonPrimitive?.content.orEmpty()
                val arr = segObj["segment"]?.jsonArray ?: continue
                val start = arr.getOrNull(0)?.jsonPrimitive?.doubleOrNull ?: continue
                val end = arr.getOrNull(1)?.jsonPrimitive?.doubleOrNull ?: continue
                if (end - start >= 1.0) {
                    out += SkipSegment(uuid = uuid, category = cat, startSec = start, endSec = end)
                }
            }
        }
        return out.sortedBy { it.startSec }
    }

    fun findSegmentToSkip(segments: List<SkipSegment>, positionSec: Double): SkipSegment? =
        segments.firstOrNull { positionSec >= it.startSec && positionSec < it.endSec - 0.6 }
}
