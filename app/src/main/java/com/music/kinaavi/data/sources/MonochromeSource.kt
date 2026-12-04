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
import kotlinx.serialization.json.booleanOrNull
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
 * Built-in Monochrome & Hi-Fi FLAC / Dolby Atmos resolver with ISRC matching.
 *
 * Supports BOTH:
 * 1. Monochrome v2 FLAC API (`https://tracks.monochrome.st`, `/search/tracks?q=` + `/track/{id}`)
 *    returning unencrypted lossless FLAC directly (`fLaC` verified).
 * 2. Compatible Hi-Fi API mirrors (`hifi-api`, `/search/?s=` + `/track/?id=&quality=`)
 *    supporting 24-bit Hi-Res, 16-bit FLAC, and E-AC-3 JOC Dolby Atmos manifests.
 * 3. Live dynamic mirror discovery (`spotube-plugin-lossless-sources/main/sources.json` & uptime feeds).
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
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(TIMEOUT_SEC, TimeUnit.SECONDS)
            .build()
    }

    private data class TrackMeta(
        val audioQuality: String?,
        val isAtmos: Boolean,
        val isrc: String?,
        val directMonochromeBase: String? = null,
    )

    private val trackMetaCache = ConcurrentHashMap<String, TrackMeta>()
    private val failedMirrors = ConcurrentHashMap<String, Long>()
    @Volatile
    private var dynamicMonochromeMirrors: List<String> = emptyList()
    @Volatile
    private var dynamicHifiMirrors: List<String> = emptyList()
    @Volatile
    private var lastDynamicFetchMs = 0L

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        refreshDynamicMirrorsIfNeeded()
        for (base in activeMonochromeBases()) {
            val req = Request.Builder().url("$base/health").header("User-Agent", USER_AGENT).get().build()
            val ok = runCatching {
                client.newCall(req).execute().use { res ->
                    res.isSuccessful && (res.body?.string()?.contains("ok", ignoreCase = true) == true)
                }
            }.getOrDefault(false)
            if (ok) return@withContext SourceHealth.Ok()
        }
        for (mirror in activeHifiMirrors()) {
            val req = Request.Builder().url("$mirror/search/?s=test").header("User-Agent", USER_AGENT).get().build()
            val body = runCatching {
                client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
            }.getOrNull() ?: continue
            if (body.contains("\"items\"") && !body.contains("PREVIEW", ignoreCase = true)) {
                return@withContext SourceHealth.Ok()
            }
        }
        SourceHealth.Unreachable(
            "Public Hi-Res/FLAC mirrors are temporarily busy; paste a custom Hi-Fi API URL if needed.",
        )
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
        refreshDynamicMirrorsIfNeeded()

        val wantedIsrc = target?.isrc?.trim()?.takeIf { it.isNotEmpty() }?.uppercase(Locale.ROOT)
        val monoResults = searchMonochromeV2(cleaned, limit)
        val hifiResults = if (monoResults.isEmpty() || AppSettings.dolbyAtmos.value) {
            fetchHifiSearchItems(cleaned).orEmpty().mapNotNull { parseHifiTrackItem(it) }
        } else {
            emptyList()
        }

        val combined = (monoResults + hifiResults)
        val ordered = if (wantedIsrc != null) {
            val exact = combined.filter { it.second.equals(wantedIsrc, ignoreCase = true) }
            val rest = combined.filterNot { it.second.equals(wantedIsrc, ignoreCase = true) }
            exact + rest
        } else {
            combined
        }
        ordered.distinctBy { it.first.videoId }.take(limit).map { it.first }
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? =
        withContext(Dispatchers.IO) {
            val meta = trackMetaCache[trackId]
            if (trackId.startsWith(MONO_V2_ID_PREFIX) || meta?.directMonochromeBase != null) {
                val rawId = trackId.removePrefix(MONO_V2_ID_PREFIX)
                resolveMonochromeV2Stream(rawId, meta?.directMonochromeBase)?.let { return@withContext it }
            }
            val qualities = qualityChain(request, meta)
            for (q in qualities) {
                val resolved = fetchStreamForQuality(trackId, q)
                if (resolved != null) return@withContext resolved
            }
            null
        }

    private fun searchMonochromeV2(query: String, limit: Int): List<Pair<Song, String?>> {
        val encoded = Uri.encode(query)
        val rowLimit = limit.coerceIn(1, 15)
        for (base in activeMonochromeBases()) {
            val urls = listOf(
                "$base/search/tracks?q=$encoded&limit=$rowLimit",
                "$base/search?q=$encoded",
            )
            for (url in urls) {
                val body = getJsonBody(base, url) ?: continue
                val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: continue
                val tracks = root["tracks"] as? JsonArray ?: continue
                val parsed = tracks.mapNotNull { elem ->
                    val obj = elem as? JsonObject ?: return@mapNotNull null
                    if (obj["playable"]?.jsonPrimitive?.booleanOrNull == false) return@mapNotNull null
                    val rawId = obj["id"]?.jsonPrimitive?.contentOrNull
                        ?: obj["trackId"]?.jsonPrimitive?.contentOrNull
                        ?: return@mapNotNull null
                    val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                        ?: return@mapNotNull null
                    val artists = (obj["artistNames"] as? JsonArray)
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                        ?.takeIf { it.isNotEmpty() }
                        ?.joinToString(", ")
                        ?: "Unknown Artist"
                    val albumTitle = obj["releaseTitle"]?.jsonPrimitive?.contentOrNull
                        ?: obj["albumTitle"]?.jsonPrimitive?.contentOrNull
                    val isrc = obj["isrc"]?.jsonPrimitive?.contentOrNull
                    val rawDuration = obj["duration"]?.jsonPrimitive?.intOrNull
                        ?: obj["durationSeconds"]?.jsonPrimitive?.intOrNull
                    val durationSec = parseDurationSeconds(rawDuration)
                    val durationText = durationSec?.takeIf { it > 0 }?.let { sec ->
                        String.format(Locale.ROOT, "%d:%02d", sec / 60, sec % 60)
                    }
                    val coverId = obj["artwork"]?.jsonPrimitive?.contentOrNull
                        ?: obj["coverId"]?.jsonPrimitive?.contentOrNull
                        ?: obj["artworkUrl"]?.jsonPrimitive?.contentOrNull
                    val thumbUrl = when {
                        coverId?.startsWith("http") == true -> coverId
                        !coverId.isNullOrBlank() -> "https://coverartarchive.org/release/$coverId/front-500"
                        else -> null
                    }
                    val keyedTrackId = "$MONO_V2_ID_PREFIX$rawId"
                    trackMetaCache[keyedTrackId] = TrackMeta(
                        audioQuality = "HI_RES_LOSSLESS",
                        isAtmos = false,
                        isrc = isrc,
                        directMonochromeBase = base,
                    )
                    val song = Song(
                        videoId = SourceRegistry.trackKey(config.id, keyedTrackId),
                        title = title,
                        artist = artists,
                        albumName = albumTitle,
                        thumbnailUrl = thumbUrl,
                        durationText = durationText,
                        sourceQuality = "FLAC",
                    )
                    song to isrc
                }
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    private fun resolveMonochromeV2Stream(rawId: String, preferredBase: String?): SourceStream? {
        val encoded = Uri.encode(rawId)
        val bases = buildList {
            if (preferredBase != null) add(preferredBase)
            addAll(activeMonochromeBases())
        }.distinct()
        for (base in bases) {
            val streamUrl = "$base/track/$encoded"
            val req = Request.Builder()
                .url(streamUrl)
                .header("User-Agent", USER_AGENT)
                .header("Range", "bytes=0-31")
                .get()
                .build()
            val streamFormat = runCatching {
                client.newCall(req).execute().use { res ->
                    if (!res.isSuccessful && res.code != 206) {
                        if (res.code == 429 || res.code >= 500 || res.code == 404) {
                            failedMirrors[base] = MonotonicClock.nowMs() + MIRROR_BACKOFF_MS
                        }
                        null
                    } else {
                        val header = res.body.bytes()
                        parseFlacStreamFormat(header)
                    }
                }
            }.getOrNull()
            if (streamFormat != null) {
                return SourceStream(
                    url = streamUrl,
                    headers = mapOf("User-Agent" to USER_AGENT),
                    format = streamFormat,
                    belowRequest = false,
                )
            }
        }
        return null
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

    private fun fetchHifiSearchItems(query: String): List<JsonObject>? {
        val encoded = Uri.encode(query)
        for (mirror in activeHifiMirrors()) {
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
        for (mirror in activeHifiMirrors()) {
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

        val presentation = data["assetPresentation"]?.jsonPrimitive?.contentOrNull
        if (presentation.equals("PREVIEW", ignoreCase = true)) return null

        val bitDepth = data["bitDepth"]?.jsonPrimitive?.intOrNull
        val sampleRate = data["sampleRate"]?.jsonPrimitive?.intOrNull
        val audioQuality = data["audioQuality"]?.jsonPrimitive?.contentOrNull ?: requestedQuality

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

    private fun parseHifiTrackItem(obj: JsonObject): Pair<Song, String?>? {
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

    private fun refreshDynamicMirrorsIfNeeded() {
        val now = MonotonicClock.nowMs()
        if (now - lastDynamicFetchMs < DYNAMIC_REFRESH_MS &&
            (dynamicMonochromeMirrors.isNotEmpty() || dynamicHifiMirrors.isNotEmpty())
        ) return
        lastDynamicFetchMs = now

        val req = Request.Builder()
            .url("https://raw.githubusercontent.com/kipavy/spotube-plugin-lossless-sources/main/sources.json")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val body = runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body.string() else null }
        }.getOrNull() ?: return
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return
        val activeArr = (root["sources"] as? JsonArray)?.takeIf { it.isNotEmpty() }
            ?: (root["candidates"] as? JsonArray)
            ?: return

        val monoList = mutableListOf<String>()
        val hifiList = mutableListOf<String>()
        for (el in activeArr) {
            val obj = el as? JsonObject ?: continue
            val base = obj["base"]?.jsonPrimitive?.contentOrNull?.trim()?.trimEnd('/') ?: continue
            if (!base.startsWith("https://")) continue
            val type = obj["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            if (type == "monochrome") monoList += base else hifiList += base
        }
        if (monoList.isNotEmpty()) dynamicMonochromeMirrors = monoList.distinct()
        if (hifiList.isNotEmpty()) dynamicHifiMirrors = hifiList.distinct()
    }

    private fun activeMonochromeBases(): List<String> {
        val custom = config.baseUrl.trim().trimEnd('/').takeIf { it.startsWith("http") }
        val pool = buildList {
            if (custom != null) add(custom)
            addAll(dynamicMonochromeMirrors)
            addAll(MONOCHROME_V2_MIRRORS)
        }.distinct()
        val now = MonotonicClock.nowMs()
        return pool.filter { now >= (failedMirrors[it] ?: 0L) }.ifEmpty { pool.take(2) }
    }

    private fun activeHifiMirrors(): List<String> {
        val custom = config.baseUrl.trim().trimEnd('/').takeIf { it.startsWith("http") }
        val pool = buildList {
            if (custom != null) add(custom)
            addAll(dynamicHifiMirrors)
            addAll(HIFI_MIRRORS)
        }.distinct()
        val now = MonotonicClock.nowMs()
        return pool.filter { now >= (failedMirrors[it] ?: 0L) }.ifEmpty { pool.take(3) }
    }

    private fun getJsonBody(mirror: String, url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        return try {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) {
                    if (res.code == 429 || res.code >= 500 || res.code == 403 || res.code == 404) {
                        failedMirrors[mirror] = MonotonicClock.nowMs() + MIRROR_BACKOFF_MS
                    }
                    null
                } else {
                    res.body.string()
                }
            }
        } catch (e: Exception) {
            TrackLog.d(TAG, "Monochrome mirror $mirror error: ${e.message}")
            failedMirrors[mirror] = MonotonicClock.nowMs() + MIRROR_BACKOFF_MS
            null
        }
    }

    internal companion object {
        internal fun parseDurationSeconds(rawDuration: Int?): Int? =
            rawDuration?.let { if (it > 1_000) it / 1_000 else it }

        internal fun parseFlacStreamFormat(header: ByteArray): StreamFormat? {
            val valid = header.size >= 4 &&
                header[0] == 'f'.code.toByte() &&
                header[1] == 'L'.code.toByte() &&
                header[2] == 'a'.code.toByte() &&
                header[3] == 'C'.code.toByte()
            if (!valid) return null
            if (header.size >= 22) {
                val sr = ((header[18].toInt() and 0xFF) shl 12) or
                    ((header[19].toInt() and 0xFF) shl 4) or
                    ((header[20].toInt() and 0xFF) ushr 4)
                val bps = (((header[20].toInt() and 0x01) shl 4) or
                    ((header[21].toInt() and 0xFF) ushr 4)) + 1
                val safeSr = if (sr in 8_000..384_000) sr else 44_100
                val safeBps = if (bps in 8..32) bps else 16
                val kbps = if (safeBps >= 24) 2304 else 1411
                return StreamFormat(
                    codec = "flac",
                    kbps = kbps,
                    sampleRateHz = safeSr,
                    bitDepth = safeBps,
                )
            }
            return StreamFormat(
                codec = "flac",
                kbps = 1411,
                sampleRateHz = 44_100,
                bitDepth = 16,
            )
        }

        private const val TAG = "Kinaavi"
        private const val USER_AGENT = "Kinaavi/0.6.0 (Android Music Player)"
        private const val TIMEOUT_SEC = 5L
        private const val MIRROR_BACKOFF_MS = 180_000L
        private const val DYNAMIC_REFRESH_MS = 30 * 60_000L
        private const val MONO_V2_ID_PREFIX = "mono2:"
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
        private val MONOCHROME_V2_MIRRORS = listOf(
            "https://tracks.monochrome.st",
        )
        private val HIFI_MIRRORS = listOf(
            "https://api.monochrome.tf",
            "https://monochrome-api.samidy.com",
            "https://hifi-api-bffw.onrender.com",
        )
    }
}
