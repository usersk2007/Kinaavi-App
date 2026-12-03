package com.music.kinaavi.data.sources

import com.music.kinaavi.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Resolves International Standard Recording Codes (ISRC) from public MusicBrainz
 * metadata so lossless sources (Monochrome / HiFi / Palv / multi-server addons)
 * can match exact studio master recordings across mirrors.
 */
object IsrcResolver {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(2500, TimeUnit.MILLISECONDS)
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(2000, TimeUnit.MILLISECONDS)
            .build()
    }
    private val cache = ConcurrentHashMap<String, String>()

    fun cached(title: String, artist: String): String? =
        cache[cacheKey(title, artist)]?.takeIf { it.isNotBlank() }

    suspend fun lookup(title: String, artist: String): String? {
        val cleanTitle = TrackMatcher.searchableTitle(title, artist).trim()
        val cleanArtist = TrackMatcher.primaryArtist(artist).trim()
        if (cleanTitle.isEmpty()) return null
        val key = cacheKey(cleanTitle, cleanArtist)
        cache[key]?.let { return it.takeIf { s -> s.isNotEmpty() } }

        val resolved = withTimeoutOrNull(1800L) {
            withContext(Dispatchers.IO) {
                queryMusicBrainz(cleanTitle, cleanArtist)
            }
        }
        cache[key] = resolved.orEmpty()
        return resolved
    }

    private fun queryMusicBrainz(title: String, artist: String): String? {
        val qExpr = if (artist.isNotBlank()) {
            "recording:\"$title\" AND artist:\"$artist\""
        } else {
            "recording:\"$title\""
        }
        val url = "https://musicbrainz.org/ws/2/recording/?query=${URLEncoder.encode(qExpr, "UTF-8")}&fmt=json&limit=4&inc=isrcs"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Kinaavi/0.5.6 (https://github.com/usersk2007/Kinaavi-App)")
            .get()
            .build()
        val body = runCatching {
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        }.getOrNull() ?: return null

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        val recordings = root["recordings"]?.jsonArray ?: return null
        for (rec in recordings) {
            val obj = runCatching { rec.jsonObject }.getOrNull() ?: continue
            val isrcs = runCatching { obj["isrcs"]?.jsonArray }.getOrNull() ?: continue
            for (entry in isrcs) {
                val isrc = entry.jsonPrimitive.contentOrNull?.trim()?.uppercase(Locale.ROOT)
                if (!isrc.isNullOrBlank() && ISRC_REGEX.matches(isrc)) {
                    return isrc
                }
            }
        }
        return null
    }

    private fun cacheKey(title: String, artist: String): String =
        "${title.lowercase(Locale.ROOT).trim()}|${artist.lowercase(Locale.ROOT).trim()}"

    private val ISRC_REGEX = Regex("""^[A-Z]{2}[A-Z0-9]{3}\d{7}$""")
}
