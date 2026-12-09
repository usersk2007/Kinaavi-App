package com.music.kinaavi.data.catalog

import com.music.kinaavi.data.Http
import com.music.kinaavi.data.model.SearchResult
import com.music.kinaavi.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedUniversalLink(
    val title: String,
    val artist: String,
    val thumbnailUrl: String?,
    val youtubeVideoId: String?,
    val pageUrl: String,
)

data class EnrichedReleaseMetadata(
    val mbid: String,
    val title: String,
    val artist: String,
    val releaseYear: String?,
    val isrc: String?,
    val coverArtArchiveUrl: String?,
)

/**
 * Aggregates open-source & public community music APIs:
 * 1. Songlink / Odesli (`api.song.link`) — resolves Spotify, Apple Music, Tidal, Deezer, SoundCloud & YouTube links
 * 2. MusicBrainz WS/2 + Cover Art Archive (`coverartarchive.org`) — canonical release MBID, ISRC, year & hi-res front art
 * 3. Deezer Public Search (`api.deezer.com`) — fallback metadata & HD artwork search
 */
object OpenCatalogClient {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(10, TimeUnit.SECONDS)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(10, TimeUnit.SECONDS)
            .build()
    }
    private val metadataCache = ConcurrentHashMap<String, EnrichedReleaseMetadata>()

    suspend fun resolveOdesliLink(url: String): ResolvedUniversalLink? = withContext(Dispatchers.IO) {
        val clean = url.trim()
        if (!clean.startsWith("http://") && !clean.startsWith("https://")) return@withContext null
        val encoded = URLEncoder.encode(clean, "UTF-8")
        val req = Request.Builder()
            .url("https://api.song.link/v1-alpha.1/links?url=$encoded&userCountry=IN")
            .header("User-Agent", "Kinaavi/0.9.0")
            .get()
            .build()
        val body = runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body.string() else null }
        }.getOrNull() ?: return@withContext null

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withContext null
        val entityUniqueId = root["entityUniqueId"]?.jsonPrimitive?.contentOrNull
        val entities = root["entitiesByUniqueId"]?.jsonObject
        val primary = entityUniqueId?.let { entities?.get(it)?.jsonObject }
            ?: entities?.values?.firstOrNull()?.jsonObject
            ?: return@withContext null
        val ytLink = root["linksByPlatform"]?.jsonObject?.get("youtubeMusic")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            ?: root["linksByPlatform"]?.jsonObject?.get("youtube")?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
        val ytId = ytLink?.let { link ->
            Regex("""(?:v=|youtu\.be/)([A-Za-z0-9_-]{11})""").find(link)?.groupValues?.getOrNull(1)
        }
        ResolvedUniversalLink(
            title = primary["title"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            artist = primary["artistName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
            thumbnailUrl = primary["thumbnailUrl"]?.jsonPrimitive?.contentOrNull,
            youtubeVideoId = ytId,
            pageUrl = root["pageUrl"]?.jsonPrimitive?.contentOrNull ?: clean,
        )
    }

    suspend fun enrichFromMusicBrainz(title: String, artist: String): EnrichedReleaseMetadata? =
        withContext(Dispatchers.IO) {
            val key = "${title.lowercase().trim()}|${artist.lowercase().trim()}"
            metadataCache[key]?.let { return@withContext it }

            val query = URLEncoder.encode("""recording:"${title.trim()}" AND artist:"${artist.trim()}"""", "UTF-8")
            val req = Request.Builder()
                .url("https://musicbrainz.org/ws/2/recording/?query=$query&fmt=json&limit=3&inc=isrcs+releases")
                .header("User-Agent", "Kinaavi/0.9.0 (https://github.com/usersk2007/Kinaavi-App)")
                .get()
                .build()
            val body = runCatching {
                client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body.string() else null }
            }.getOrNull() ?: return@withContext null

            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withContext null
            val rec = root["recordings"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@withContext null
            val releaseObj = rec["releases"]?.jsonArray?.firstOrNull()?.jsonObject
            val releaseId = releaseObj?.get("id")?.jsonPrimitive?.contentOrNull
            val releaseDate = (rec["first-release-date"] ?: releaseObj?.get("date"))?.jsonPrimitive?.contentOrNull
            val isrc = rec["isrcs"]?.jsonArray?.firstOrNull()?.jsonPrimitive?.contentOrNull
            val caaUrl = releaseId?.let { id -> "https://coverartarchive.org/release/$id/front-500" }
            val result = EnrichedReleaseMetadata(
                mbid = releaseId ?: rec["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                title = rec["title"]?.jsonPrimitive?.contentOrNull ?: title,
                artist = artist,
                releaseYear = releaseDate?.take(4),
                isrc = isrc,
                coverArtArchiveUrl = caaUrl,
            )
            metadataCache[key] = result
            result
        }

    suspend fun searchDeezerCatalog(query: String, limit: Int = 8): List<SearchResult.Track> =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            val req = Request.Builder()
                .url("https://api.deezer.com/search?q=$encoded&limit=$limit")
                .header("User-Agent", "Kinaavi/0.9.0")
                .get()
                .build()
            val body = runCatching {
                client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body.string() else null }
            }.getOrNull() ?: return@withContext emptyList()
            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withContext emptyList()
            val data = root["data"]?.jsonArray ?: return@withContext emptyList()
            data.mapNotNull { elem ->
                val obj = runCatching { elem.jsonObject }.getOrNull() ?: return@mapNotNull null
                val title = obj["title"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val artist = obj["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull.orEmpty()
                val album = obj["album"]?.jsonObject?.get("title")?.jsonPrimitive?.contentOrNull
                val cover = (obj["album"]?.jsonObject?.get("cover_xl")
                    ?: obj["album"]?.jsonObject?.get("cover_big"))?.jsonPrimitive?.contentOrNull
                val durationSec = obj["duration"]?.jsonPrimitive?.intOrNull ?: 0
                val preview = obj["preview"]?.jsonPrimitive?.contentOrNull
                val id = "dz_${obj["id"]?.jsonPrimitive?.contentOrNull ?: title.hashCode()}"
                if (preview.isNullOrBlank()) return@mapNotNull null
                SearchResult.Track(
                    Song(
                        videoId = id,
                        title = title,
                        artist = artist,
                        thumbnailUrl = cover,
                        albumName = album,
                        durationText = if (durationSec > 0) "%d:%02d".format(durationSec / 60, durationSec % 60) else null,
                        sourceQuality = "DEEZER",
                    ),
                )
            }
        }
}
