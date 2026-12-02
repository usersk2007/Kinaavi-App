package com.music.kinaavi.data.sources

import android.net.Uri
import android.util.Base64
import com.music.kinaavi.data.Http
import com.music.kinaavi.data.MonotonicClock
import com.music.kinaavi.data.TrackLog
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.settings.AppSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Built-in Monochrome (hifi-api) lossless & Dolby Atmos source with ISRC
 * matching and automatic public-mirror failover.
 */
class MonochromeSource(
    override val config: SourceConfig,
) : MusicSource, SourceRegistry.ConfigBacked {

    override val configId: String get() = config.id
    override val kind: SourceKind get() = SourceKind.MONOCHROME
    override val displayName: String get() = config.label.ifBlank { SourceKind.MONOCHROME.label }

    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(TIMEOUT_SEC, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }

    private data class TrackMeta(
        val audioQuality: String?,
        val isAtmos: Boolean,
        val isrc: String?,
    )

    private val trackMetaCache = ConcurrentHashMap<String, TrackMeta>()
    private val failedMirrors = ConcurrentHashMap<String, Long>()

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        for (mirror in activeMirrors()) {
            val req = Request.Builder().url("$mirror/info/").get().build()
            val ok = runCatching {
                client.newCall(req).execute().use { it.isSuccessful }
            }.getOrDefault(false)
            if (ok) return@withContext SourceHealth.Ok()
        }
        SourceHealth.Unreachable("Monochrome mirrors unavailable")
    }

    override suspend fun search(
        query: String,
        limit: Int,
        waitForAll: Boolean,
        request: StreamRequest?,
        target: TrackMatcher.Target?,
    ): List<Song> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext emptyList()

        val rawItems = fetchSearchItems(cleaned) ?: return@withContext emptyList()
        val parsed = rawItems.mapNotNull { parseTrackItem(it) }
        val wantedIsrc = target?.isrc?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(Locale.ROOT)
        val ordered = if (wantedIsrc != null) {
            val exact = parsed.filter { it.second.equals(wantedIsrc, ignoreCase = true) }
            val rest = parsed.filterNot { it.second.equals(wantedIsrc, ignoreCase = true) }
            exact + rest
        } else {
            parsed
        }
        ordered.take(limit).map { it.first }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? =
        withContext(Dispatchers.IO) {
            val meta = trackMetaCache[trackId]
            val qualities = qualityChain(request, meta)
            for (q in qualities) {
                val resolved = fetchStreamForQuality(trackId, q)
                if (resolved != null) return@withContext resolved
            }
            null
        }

    private fun qualityChain(request: StreamRequest, meta: TrackMeta?): List<String> = when (request) {
        is StreamRequest.Capped -> if (request.maxKbps <= 128) listOf("LOW", "HIGH") else listOf("HIGH")
        is StreamRequest.Best -> listOf("HIGH", "LOW")
        is StreamRequest.Lossless -> buildList {
            if (AppSettings.dolbyAtmos.value && meta?.isAtmos == true) add("DOLBY_ATMOS")
            add("HI_RES_LOSSLESS")
            add("LOSSLESS")
            add("HIGH")
        }
    }

    private fun fetchSearchItems(query: String): List<JsonObject>? {
        val encoded = Uri.encode(query)
        for (mirror in activeMirrors()) {
            val url = "$mirror/search/?s=$encoded"
            val body = getJsonBody(mirror, url) ?: continue
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: continue
            val dataObj = root["data"] as? JsonObject
            val items: JsonArray? = (dataObj?.get("items") as? JsonArray)
                ?: (root["items"] as? JsonArray)
                ?: ((dataObj?.get("tracks") as? JsonObject)?.get("items") as? JsonArray)
            if (items != null) return items.mapNotNull { it as? JsonObject }
        }
        return null
    }

    private fun fetchStreamForQuality(trackId: String, quality: String): SourceStream? {
        val encodedId = Uri.encode(trackId)
        for (mirror in activeMirrors()) {
            val url = "$mirror/track/?id=$encodedId&quality=$quality"
            val body = getJsonBody(mirror, url) ?: continue
            val parsed = parseTrackStreamResponse(body, quality)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun parseTrackStreamResponse(body: String, requestedQuality: String): SourceStream? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val data = (root["data"] as? JsonObject) ?: root

        val bitDepth = data["bitDepth"]?.jsonPrimitive?.intOrNull
        val sampleRate = data["sampleRate"]?.jsonPrimitive?.intOrNull
        val audioQuality = data["audioQuality"]?.jsonPrimitive?.contentOrNull ?: requestedQuality

        // Direct progressive URL returned by some mirrors
        data["originalTrackUrl"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }?.let { direct ->
            return SourceStream(
                url = direct,
                format = buildFormat(codec = "flac", quality = audioQuality, sampleRate = sampleRate, bitDepth = bitDepth),
                belowRequest = audioQuality == "HIGH" || audioQuality == "LOW",
            )
        }
        data["url"]?.jsonPrimitive?.contentOrNull?.takeIf { it.startsWith("http") }?.let { direct ->
            return SourceStream(
                url = direct,
                format = buildFormat(codec = null, quality = audioQuality, sampleRate = sampleRate, bitDepth = bitDepth),
                belowRequest = audioQuality == "HIGH" || audioQuality == "LOW",
            )
        }

        val manifestB64 = data["manifest"]?.jsonPrimitive?.contentOrNull ?: return null
        val manifestMime = data["manifestMimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
        val decoded = runCatching {
            String(Base64.decode(manifestB64, Base64.DEFAULT), Charsets.UTF_8)
        }.getOrNull() ?: return null

        if (manifestMime.contains("tidal.bts", ignoreCase = true) || decoded.trimStart().startsWith("{")) {
            val mJson = runCatching { json.parseToJsonElement(decoded).jsonObject }.getOrNull() ?: return null
            val streamUrl = (mJson["urls"] as? JsonArray)
                ?.firstOrNull()?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.startsWith("http") }
                ?: return null
            val codecs = mJson["codecs"]?.jsonPrimitive?.contentOrNull
            val mimeType = mJson["mimeType"]?.jsonPrimitive?.contentOrNull
            return SourceStream(
                url = streamUrl,
                format = buildFormat(
                    codec = codecs ?: mimeType,
                    quality = audioQuality,
                    sampleRate = sampleRate,
                    bitDepth = bitDepth,
                ),
                belowRequest = audioQuality == "HIGH" || audioQuality == "LOW",
            )
        }
        return null
    }

    private fun buildFormat(
        codec: String?,
        quality: String,
        sampleRate: Int?,
        bitDepth: Int?,
    ): StreamFormat {
        val upperQ = quality.uppercase(Locale.ROOT)
        val normCodec = when {
            codec?.contains("ec-3", ignoreCase = true) == true ||
                codec?.contains("eac3", ignoreCase = true) == true ||
                upperQ == "DOLBY_ATMOS" -> "eac3-joc"
            codec?.contains("flac", ignoreCase = true) == true || upperQ.contains("LOSSLESS") -> "flac"
            codec?.contains("mp4a", ignoreCase = true) == true || codec?.contains("aac", ignoreCase = true) == true -> "aac"
            else -> codec
        }
        val kbps = when {
            upperQ == "DOLBY_ATMOS" -> 768
            upperQ == "HI_RES_LOSSLESS" -> 2304
            upperQ == "LOSSLESS" -> 1411
            upperQ == "HIGH" -> 320
            upperQ == "LOW" -> 96
            else -> null
        }
        return StreamFormat(
            codec = normCodec,
            kbps = kbps,
            sampleRateHz = sampleRate,
            bitDepth = bitDepth,
        )
    }

    private fun parseTrackItem(obj: JsonObject): Pair<Song, String?>? {
        val rawId = obj["id"]?.jsonPrimitive?.contentOrNull ?: return null
        val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return null
        val artist = ((obj["artists"] as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull }
            ?.takeIf { it.isNotEmpty() }
            ?.joinToString(", "))
            ?: (obj["artist"] as? JsonObject)?.get("name")?.jsonPrimitive?.contentOrNull
            ?: "Unknown Artist"
        val albumObj = obj["album"] as? JsonObject
        val albumTitle = albumObj?.get("title")?.jsonPrimitive?.contentOrNull
        val coverUuid = albumObj?.get("cover")?.jsonPrimitive?.contentOrNull
        val thumbnailUrl = coverUuid?.replace("-", "/")?.let { path ->
            "https://resources.tidal.com/images/$path/1280x1280.jpg"
        }
        val durationSec = obj["duration"]?.jsonPrimitive?.intOrNull
        val durationText = durationSec?.takeIf { it > 0 }?.let { sec ->
            String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60)
        }
        val isrc = obj["isrc"]?.jsonPrimitive?.contentOrNull
        val quality = obj["audioQuality"]?.jsonPrimitive?.contentOrNull
        val tags = ((obj["mediaMetadata"] as? JsonObject)?.get("tags") as? JsonArray)
            ?.mapNotNull { it.jsonPrimitive.contentOrNull }
            .orEmpty()
        val isAtmos = tags.any { it.contains("DOLBY_ATMOS", ignoreCase = true) } ||
            quality?.contains("ATMOS", ignoreCase = true) == true
        trackMetaCache[rawId] = TrackMeta(audioQuality = quality, isAtmos = isAtmos, isrc = isrc)

        val song = Song(
            videoId = SourceRegistry.trackKey(config.id, rawId),
            title = title,
            artist = artist,
            albumName = albumTitle,
            thumbnailUrl = thumbnailUrl,
            durationText = durationText,
            sourceQuality = quality,
        )
        return song to isrc
    }

    private fun activeMirrors(): List<String> {
        val now = MonotonicClock.nowMs()
        val live = MIRRORS.filter { mirror ->
            val until = failedMirrors[mirror] ?: 0L
            now >= until
        }
        return live.ifEmpty { MIRRORS }
    }

    private fun getJsonBody(mirror: String, url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Kinaavi/0.5.5")
            .get()
            .build()
        return try {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    if (res.code == 429 || res.code >= 500) {
                        failedMirrors[mirror] = MonotonicClock.nowMs() + MIRROR_BACKOFF_MS
                    }
                    null
                } else {
                    res.body?.string()
                }
            }
        } catch (e: Exception) {
            TrackLog.d(TAG, "Monochrome mirror $mirror error: ${e.message}")
            failedMirrors[mirror] = MonotonicClock.nowMs() + MIRROR_BACKOFF_MS
            null
        }
    }

    private companion object {
        private const val TAG = "Kinaavi"
        private const val TIMEOUT_SEC = 6L
        private const val MIRROR_BACKOFF_MS = 180_000L
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
        private val MIRRORS = listOf(
            "https://api.monochrome.tf",
            "https://eu-central.monochrome.tf",
            "https://us-west.monochrome.tf",
            "https://tidal.kinoplus.online",
        )
    }
}
