package com.music.kinaavi.data.spotify

import com.music.kinaavi.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/** A Spotify playlist's page id in the detail stack: this plus the playlist id (or [SpotifyLibrary.LIKED_ID]). */
const val SPOTIFY_PAGE_PREFIX = "spotify:playlist:"

data class SpotifyPlaylist(
    val id: String,
    val name: String,
    val owner: String?,
    val imageUrl: String?,
)

data class SpotifyTrack(
    val id: String,
    val title: String,
    val artist: String,
    val album: String?,
    val durationMs: Int,
    val imageUrl: String?,
)

data class SpotifyShow(
    val id: String,
    val name: String,
    val publisher: String,
    val imageUrl: String?,
    val isEpisode: Boolean = false,
)

data class SpotifyEpisode(
    val id: String,
    val name: String,
    val showName: String,
    val durationMs: Int,
    val imageUrl: String?,
    val audioPreviewUrl: String?,
)

data class SpotifyEmbedInfo(
    val queryTitle: String,
    val showTitle: String,
    val author: String,
    val coverUrl: String?,
    val previewUrl: String?,
    val kind: String,
    val id: String,
)

object SpotifyLibrary {
    /** The web player's bearer, and its client token when there is one. */
    class Tokens(val bearer: String, val clientToken: String?)

    /**
     * Where the tokens come from: the phone mints them in a WebView, the desktop in JavaFX's.
     * Null tokens mean signed out or expired.
     */
    fun interface Auth {
        suspend fun tokens(): Tokens?
    }

    /** Installed by each application at start-up; until then every call fails as signed out. */
    @Volatile
    var auth: Auth? = null

    private const val GQL = "https://api-partner.spotify.com/pathfinder/v2/query"
    private const val LIBRARY = "973e511ca44261fda7eebac8b653155e7caee3675abb4fb110cc1b8c78b091c3"
    private const val PLAYLIST = "346811f856fb0b7e4f6c59f8ebea78dd081c6e2fb01b77c954b26259d5fc6763"
    /** The pseudo-playlist id for the Liked Songs collection, which has no playlist uri. */
    const val LIKED_ID = "liked"
    /** Spotify's own Liked Songs artwork, the purple heart; the collection has no cover of its own. */
    private const val LIKED_COVER = "https://misc.scdn.co/liked-songs/liked-songs-640.png"
    private const val LIKED = "087278b20b743578a6262c2b0b4bcd20d879c503cc359a2285baf083ef944240"
    /** The phone's canvas client sent this one; kept so its requests look unchanged. */
    private const val USER_AGENT =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) " +
            "Chrome/122.0.0.0 Safari/537.36"
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val mediaType = "application/json; charset=utf-8".toMediaType()

    /** Every playlist in the library, however many pages it takes. */
    suspend fun playlists(): List<SpotifyPlaylist> = withContext(Dispatchers.IO) {
        val headers = authHeaders()
        val collected = mutableListOf<SpotifyPlaylist>()
        var offset = 0
        while (true) {
            val (items, total, raw) = playlistPage(headers, offset)
            collected += items
            offset += raw
            if (raw == 0 || offset >= total) break
        }
        // Liked Songs is not a playlist to Spotify's library query, so it is
        // always offered first rather than depending on it turning up there.
        listOf(SpotifyPlaylist(id = LIKED_ID, name = "Liked Songs", owner = null, imageUrl = LIKED_COVER)) + collected
    }

    /**
     * Every track of a playlist, however long. [onPage] gets the running list
     * after each page, so a thousand-song playlist fills in as it loads
     * rather than appearing all at once at the end.
     */
    suspend fun tracks(
        playlistId: String,
        onPage: (List<SpotifyTrack>) -> Unit = {},
    ): List<SpotifyTrack> = withContext(Dispatchers.IO) {
        val headers = authHeaders()
        val collected = mutableListOf<SpotifyTrack>()
        var offset = 0
        while (true) {
            val (items, total, raw) = if (playlistId == LIKED_ID) {
                likedPage(headers, offset)
            } else {
                trackPage(headers, playlistId, offset)
            }
            collected += items
            offset += raw
            onPage(collected.toList())
            if (raw == 0 || offset >= total) break
        }
        collected
    }

    private fun playlistPage(headers: Map<String, String>, offset: Int): Triple<List<SpotifyPlaylist>, Int, Int> {
        val variables = buildJsonObject {
            putJsonArray("filters") { add("Playlists") }
            put("order", null as String?)
            put("textFilter", "")
            putJsonArray("features") {
                add("LIKED_SONGS")
                add("YOUR_EPISODES_V2")
                add("PRERELEASES")
                add("EVENTS")
            }
            put("limit", 50)
            put("offset", offset)
            put("flatten", true)
            putJsonArray("expandedFolders") {}
            put("folderUri", null as String?)
            put("includeFoldersWhenFlattening", false)
        }
        return parsePlaylistPage(gql("libraryV3", LIBRARY, variables, headers))
    }

    private fun trackPage(
        headers: Map<String, String>,
        playlistId: String,
        offset: Int,
    ): Triple<List<SpotifyTrack>, Int, Int> {
        val variables = buildJsonObject {
            put("uri", "spotify:playlist:$playlistId")
            put("offset", offset)
            put("limit", 100)
            put("enableWatchFeedEntrypoint", false)
        }
        return parseTrackPage(gql("fetchPlaylist", PLAYLIST, variables, headers))
    }

    /**
     * The playlist's cover at its largest. The library list only carries a
     * thumbnail, which looks soft once it fills a playlist page's header, so
     * the page asks for the real image after it opens.
     */
    suspend fun cover(playlistId: String): String? = withContext(Dispatchers.IO) {
        if (playlistId == LIKED_ID) return@withContext LIKED_COVER
        val variables = buildJsonObject {
            put("uri", "spotify:playlist:$playlistId")
            put("offset", 0)
            put("limit", 1)
            put("enableWatchFeedEntrypoint", false)
        }
        val root = gql("fetchPlaylist", PLAYLIST, variables, authHeaders())
        largestSource(root.obj("data")?.obj("playlistV2")?.obj("images"))
    }

    private fun likedPage(headers: Map<String, String>, offset: Int): Triple<List<SpotifyTrack>, Int, Int> {
        val variables = buildJsonObject {
            put("offset", offset)
            put("limit", 100)
        }
        return parseLikedPage(gql("fetchLibraryTracks", LIKED, variables, headers))
    }

    private val oembedCoverCache = ConcurrentHashMap<String, String>()

    /**
     * Fetches the official square/high-res cover art URL from Spotify's public unauthenticated
     * `oembed` endpoint (`https://open.spotify.com/oembed?url=...`), guaranteeing crisp artwork
     * even when embed `__NEXT_DATA__` or Pathfinder payloads omit or reorder image arrays.
     */
    suspend fun fetchOembedCover(spotifyUrl: String): String? = withContext(Dispatchers.IO) {
        val clean = spotifyUrl.trim().substringBefore("?")
        if (clean.isBlank()) return@withContext null
        oembedCoverCache[clean]?.takeIf { it.isNotBlank() }?.let { return@withContext it }
        val encoded = java.net.URLEncoder.encode(clean, "UTF-8")
        val req = Request.Builder()
            .url("https://open.spotify.com/oembed?url=$encoded")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val body = runCatching {
            Http.client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return@withContext null
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withContext null
        val thumb = root.str("thumbnail_url")?.trim()?.takeIf { it.startsWith("http") }
        if (thumb != null) oembedCoverCache[clean] = thumb
        thumb
    }

    /** Searches Spotify's real Podcast Shows & Episodes catalog using WebPlayer tokens. */
    suspend fun searchShowsAndEpisodes(query: String): List<SpotifyShow> = withContext(Dispatchers.IO) {
        val headers = runCatching { authHeaders() }.getOrNull() ?: return@withContext emptyList()
        val encoded = java.net.URLEncoder.encode(query.trim(), "UTF-8")
        val req = Request.Builder()
            .url("https://api.spotify.com/v1/search?q=$encoded&type=show,episode,audiobook&limit=25")
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .get()
            .build()
        val body = runCatching {
            Http.client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withContext emptyList()
        val shows = root.obj("shows")?.arr("items").orEmpty().mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            val name = o.str("name") ?: return@mapNotNull null
            SpotifyShow(
                id = id,
                name = name,
                publisher = o.str("publisher").orEmpty(),
                imageUrl = o.arr("images")?.largestImageUrl(),
                isEpisode = false,
            )
        }
        val books = root.obj("audiobooks")?.arr("items").orEmpty().mapNotNull { el ->
            val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            val name = o.str("name") ?: return@mapNotNull null
            val author = o.arr("authors")?.firstOrNull()?.let { runCatching { it.jsonObject.str("name") }.getOrNull() }.orEmpty()
            SpotifyShow(
                id = id,
                name = name,
                publisher = if (author.isNotBlank()) "$author · Audiobook" else "Spotify Audiobook",
                imageUrl = o.arr("images")?.largestImageUrl(),
                isEpisode = false,
            )
        }
        (shows + books).enrichShowCovers()
    }

    /**
     * Resolves a public Spotify Show, Episode, or Track URL via `open.spotify.com/embed/...`
     * with oEmbed fallback so high-resolution cover art always loads cleanly.
     */
    suspend fun resolveEmbedShowOrEpisode(spotifyUrl: String): SpotifyEmbedInfo? =
        withContext(Dispatchers.IO) {
            val clean = spotifyUrl.trim().substringBefore("?")
            val segments = clean.substringAfter("open.spotify.com/", "").split('/').filter { it.isNotBlank() }
            if (segments.size < 2) return@withContext null
            val kind = segments[0].lowercase()
            val id = segments[1]
            if (kind !in setOf("show", "episode", "track")) return@withContext null
            val canonicalUrl = "https://open.spotify.com/$kind/$id"
            val embedUrl = "https://open.spotify.com/embed/$kind/$id"
            val req = Request.Builder().url(embedUrl).header("User-Agent", USER_AGENT).get().build()
            val html = runCatching {
                Http.client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
            }.getOrNull()
            val match = html?.let {
                Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
                    .find(it)
            }
            val root = match?.let {
                runCatching { json.parseToJsonElement(it.groupValues[1]).jsonObject }.getOrNull()
            }
            val ent = root?.obj("props")?.obj("pageProps")?.obj("state")?.obj("data")?.obj("entity")
            if (ent == null) {
                val oembedThumb = fetchOembedCover(canonicalUrl) ?: return@withContext null
                return@withContext SpotifyEmbedInfo(
                    queryTitle = "Spotify $kind",
                    showTitle = "Spotify Podcast",
                    author = "Spotify",
                    coverUrl = oembedThumb,
                    previewUrl = null,
                    kind = kind,
                    id = id,
                )
            }
            val epName = ent.str("name").orEmpty().ifBlank { ent.str("title").orEmpty() }
            val showName = ent.str("subtitle").orEmpty().ifBlank { epName }
            val cover = extractEmbedEntityCover(ent) ?: fetchOembedCover(canonicalUrl)
            val preview = ent.obj("audioPreview")?.str("url")
            val primaryTitle = if (kind == "show") showName else "$epName $showName".trim()
            SpotifyEmbedInfo(
                queryTitle = primaryTitle,
                showTitle = showName,
                author = ent.obj("relatedEntity")?.str("title").orEmpty(),
                coverUrl = cover,
                previewUrl = preview,
                kind = kind,
                id = id,
            )
        }

    private suspend fun List<SpotifyShow>.enrichShowCovers(): List<SpotifyShow> {
        if (all { !it.imageUrl.isNullOrBlank() }) return this
        return coroutineScope {
            map { show ->
                async {
                    if (!show.imageUrl.isNullOrBlank()) {
                        show
                    } else {
                        val fallback = fetchOembedCover("https://open.spotify.com/show/${show.id}")
                        if (!fallback.isNullOrBlank()) show.copy(imageUrl = fallback) else show
                    }
                }
            }.awaitAll()
        }
    }

    /** Returns the signed-in user's saved Spotify Podcasts (`me/shows` + Pathfinder `libraryV3`). */
    suspend fun savedShows(): List<SpotifyShow> = withContext(Dispatchers.IO) {
        val headers = runCatching { authHeaders() }.getOrNull() ?: return@withContext emptyList()
        val req = Request.Builder()
            .url("https://api.spotify.com/v1/me/shows?limit=50")
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .get()
            .build()
        val v1Shows = runCatching {
            val body = Http.client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
                ?: return@runCatching emptyList()
            val root = json.parseToJsonElement(body).jsonObject
            root.arr("items").orEmpty().mapNotNull { el ->
                val o = el.jsonObject.obj("show") ?: return@mapNotNull null
                val id = o.str("id") ?: return@mapNotNull null
                val name = o.str("name") ?: return@mapNotNull null
                SpotifyShow(
                    id = id,
                    name = name,
                    publisher = o.str("publisher").orEmpty(),
                    imageUrl = o.arr("images")?.largestImageUrl(),
                )
            }
        }.getOrDefault(emptyList())

        if (v1Shows.isNotEmpty()) return@withContext v1Shows.enrichShowCovers()

        // Fallback to Pathfinder libraryV3 with Podcasts & Shows filter using WebPlayer token
        val gqlShows = runCatching {
            val variables = buildJsonObject {
                putJsonArray("filters") { add("Podcasts & Shows") }
                put("order", null as String?)
                put("textFilter", "")
                putJsonArray("features") {
                    add("LIKED_SONGS")
                    add("YOUR_EPISODES_V2")
                }
                put("limit", 50)
                put("offset", 0)
                put("flatten", true)
                putJsonArray("expandedFolders") {}
                put("folderUri", null as String?)
                put("includeFoldersWhenFlattening", false)
            }
            val root = gql("libraryV3", LIBRARY, variables, headers)
            val items = root.obj("data")?.obj("me")?.obj("libraryV3")?.arr("items").orEmpty()
            items.mapNotNull { el ->
                val itemObj = el.jsonObject.obj("item") ?: return@mapNotNull null
                val uri = itemObj.str("_uri") ?: return@mapNotNull null
                if (!uri.startsWith("spotify:show:")) return@mapNotNull null
                val data = itemObj.obj("data") ?: return@mapNotNull null
                val name = data.str("name") ?: return@mapNotNull null
                val img = coverUrl(data.obj("coverArt"))
                    ?: coverUrl(data.obj("coverArtV2"))
                    ?: coverUrl(data.obj("images"))
                    ?: data.obj("visualIdentity")?.arr("image")?.largestImageUrl()
                SpotifyShow(
                    id = uri.removePrefix("spotify:show:"),
                    name = name,
                    publisher = data.obj("publisher")?.str("name").orEmpty(),
                    imageUrl = img,
                )
            }
        }.getOrDefault(emptyList())
        gqlShows.enrichShowCovers()
    }

    /**
     * Fetches episodes of a Spotify Podcast Show (`v1/shows/{id}/episodes` first when permitted,
     * then `open.spotify.com/embed/show/{id}` `__NEXT_DATA__` + oEmbed fallback).
     */
    suspend fun showEpisodes(showId: String, showTitle: String = ""): List<SpotifyEpisode> = withContext(Dispatchers.IO) {
        val headers = runCatching { authHeaders() }.getOrNull()
        val apiEpisodes = if (headers != null) {
            val req = Request.Builder()
                .url("https://api.spotify.com/v1/shows/$showId/episodes?limit=50")
                .apply { headers.forEach { (k, v) -> header(k, v) } }
                .get()
                .build()
            val body = runCatching {
                Http.client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
            }.getOrNull()
            val root = body?.let { runCatching { json.parseToJsonElement(it).jsonObject }.getOrNull() }
            root?.arr("items").orEmpty().mapNotNull { el ->
                val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val id = o.str("id") ?: return@mapNotNull null
                val name = o.str("name") ?: return@mapNotNull null
                SpotifyEpisode(
                    id = id,
                    name = name,
                    showName = showTitle,
                    durationMs = o.int("duration_ms") ?: 0,
                    imageUrl = o.arr("images")?.largestImageUrl(),
                    audioPreviewUrl = o.str("audio_preview_url"),
                )
            }
        } else {
            emptyList()
        }
        val showFallbackCover = fetchOembedCover("https://open.spotify.com/show/$showId")
        if (apiEpisodes.isNotEmpty()) {
            return@withContext apiEpisodes.map { ep ->
                if (ep.imageUrl.isNullOrBlank()) ep.copy(imageUrl = showFallbackCover) else ep
            }
        }

        // Embed fallback: works even on WebPlayer tokens or anonymous sessions
        val embedReq = Request.Builder()
            .url("https://open.spotify.com/embed/show/$showId")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val html = runCatching {
            Http.client.newCall(embedReq).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()
        val match = Regex("""<script id="__NEXT_DATA__" type="application/json">(.*?)</script>""", RegexOption.DOT_MATCHES_ALL)
            .find(html) ?: return@withContext emptyList()
        val root = runCatching { json.parseToJsonElement(match.groupValues[1]).jsonObject }.getOrNull()
            ?: return@withContext emptyList()
        val ent = root.obj("props")?.obj("pageProps")?.obj("state")?.obj("data")?.obj("entity")
            ?: return@withContext emptyList()
        val showCover = extractEmbedEntityCover(ent) ?: showFallbackCover
        val list = ent.arr("trackList") ?: ent.arr("episodeList")
        if (!list.isNullOrEmpty()) {
            return@withContext list.mapNotNull { el ->
                val o = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
                val uri = o.str("uri").orEmpty()
                val epId = uri.substringAfterLast(':').takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val title = o.str("title") ?: o.str("name") ?: return@mapNotNull null
                SpotifyEpisode(
                    id = epId,
                    name = title,
                    showName = showTitle.ifBlank { ent.str("subtitle").orEmpty() },
                    durationMs = o.int("duration") ?: o.int("durationMs") ?: 0,
                    imageUrl = o.arr("images")?.largestImageUrl() ?: showCover,
                    audioPreviewUrl = o.str("audioPreviewUrl"),
                )
            }
        }
        val latestName = ent.str("name")?.takeIf { it.isNotBlank() } ?: return@withContext emptyList()
        listOf(
            SpotifyEpisode(
                id = ent.str("uri")?.substringAfterLast(':').orEmpty().ifBlank { showId },
                name = latestName,
                showName = showTitle.ifBlank { ent.str("subtitle").orEmpty() },
                durationMs = ent.int("duration") ?: 0,
                imageUrl = showCover,
                audioPreviewUrl = ent.obj("audioPreview")?.str("url"),
            ),
        )
    }

    /** Returns the signed-in user's saved Spotify Podcast Episodes (`me/episodes`). */
    suspend fun savedEpisodes(): List<SpotifyEpisode> = withContext(Dispatchers.IO) {
        val headers = runCatching { authHeaders() }.getOrNull() ?: return@withContext emptyList()
        val req = Request.Builder()
            .url("https://api.spotify.com/v1/me/episodes?limit=30")
            .apply { headers.forEach { (k, v) -> header(k, v) } }
            .get()
            .build()
        val body = runCatching {
            Http.client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withContext emptyList()
        val eps = root.arr("items").orEmpty().mapNotNull { el ->
            val o = runCatching { el.jsonObject.obj("episode") }.getOrNull() ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            val name = o.str("name") ?: return@mapNotNull null
            val showObj = o.obj("show")
            val showTitle = showObj?.str("name").orEmpty()
            val epImg = o.arr("images")?.largestImageUrl()
                ?: showObj?.arr("images")?.largestImageUrl()
            SpotifyEpisode(
                id = id,
                name = name,
                showName = showTitle,
                durationMs = o.int("duration_ms") ?: 0,
                imageUrl = epImg,
                audioPreviewUrl = o.str("audio_preview_url"),
            )
        }
        coroutineScope {
            eps.map { ep ->
                async {
                    if (!ep.imageUrl.isNullOrBlank()) ep
                    else ep.copy(imageUrl = fetchOembedCover("https://open.spotify.com/episode/${ep.id}"))
                }
            }.awaitAll()
        }
    }

    private suspend fun authHeaders(): Map<String, String> {
        val tokens = auth?.tokens()
            ?: throw IllegalStateException("Spotify sign-in expired")
        return buildMap {
            put("Authorization", "Bearer ${tokens.bearer}")
            put("Accept", "application/json")
            put("app-platform", "WebPlayer")
            put("Origin", "https://open.spotify.com")
            put("Referer", "https://open.spotify.com/")
            put("User-Agent", USER_AGENT)
            tokens.clientToken?.let { put("Client-Token", it) }
        }
    }

    private fun gql(operation: String, hash: String, variables: JsonObject, headers: Map<String, String>): JsonObject {
        val body = buildJsonObject {
            put("variables", variables)
            put("operationName", operation)
            putJsonObject("extensions") {
                putJsonObject("persistedQuery") {
                    put("version", 1)
                    put("sha256Hash", hash)
                }
            }
        }
        val request = Request.Builder()
            .url(GQL)
            .post(body.toString().toRequestBody(mediaType))
            .apply { headers.forEach { (name, value) -> header(name, value) } }
            .build()
        val text = Http.client.newCall(request).execute().use { response ->
            val payload = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IllegalStateException("Spotify $operation failed (${response.code})")
            }
            payload
        }
        val root = json.parseToJsonElement(text).jsonObject
        val error = root.arr("errors")?.firstOrNull()?.jsonObject?.str("message")
        if (!error.isNullOrBlank()) throw IllegalStateException(error)
        return root
    }
}

/** The playlists kept, the library's total, and how many entries the page held before filtering. */
internal fun parsePlaylistPage(root: JsonObject): Triple<List<SpotifyPlaylist>, Int, Int> {
    val library = root.obj("data")?.obj("me")?.obj("libraryV3")
        ?: throw IllegalStateException("Spotify library response was empty")
    val rawItems = library.arr("items").orEmpty()
    val items = rawItems.mapNotNull { element ->
        val wrapper = element.jsonObject.obj("item") ?: return@mapNotNull null
        val typeName = wrapper.str("__typename").orEmpty()
        if (!typeName.contains("Playlist", ignoreCase = true)) return@mapNotNull null
        val data = wrapper.obj("data") ?: return@mapNotNull null
        if (data.str("__typename") != "Playlist") return@mapNotNull null
        val uri = wrapper.str("_uri") ?: return@mapNotNull null
        val name = data.str("name").orEmpty()
        if (name.isBlank()) return@mapNotNull null
        SpotifyPlaylist(
            id = uri.substringAfterLast(":"),
            name = name,
            owner = data.obj("ownerV2")?.obj("data")?.str("name"),
            imageUrl = coverUrl(data.obj("images")),
        )
    }
    return Triple(items, library.int("totalCount") ?: rawItems.size, rawItems.size)
}

/** The tracks kept, the playlist's total, and how many entries the page held before filtering. */
internal fun parseTrackPage(root: JsonObject): Triple<List<SpotifyTrack>, Int, Int> {
    val content = root.obj("data")?.obj("playlistV2")?.obj("content")
        ?: throw IllegalStateException("Spotify playlist response was empty")
    val rawItems = content.arr("items").orEmpty()
    val items = rawItems.mapNotNull { element ->
        val data = element.jsonObject.obj("itemV2")?.obj("data") ?: return@mapNotNull null
        val title = data.str("name").orEmpty()
        if (title.isBlank()) return@mapNotNull null
        val uri = data.str("uri") ?: data.str("_uri") ?: return@mapNotNull null
        val artist = data.obj("artists")?.arr("items").orEmpty().mapNotNull { artist ->
            artist.jsonObject.obj("profile")?.str("name")?.takeIf { it.isNotBlank() }
        }.joinToString(", ")
        val album = data.obj("albumOfTrack")
        SpotifyTrack(
            id = uri.substringAfterLast(":"),
            title = title,
            artist = artist,
            album = album?.str("name"),
            durationMs = data.obj("duration")?.int("totalMilliseconds") ?: 0,
            imageUrl = album?.obj("coverArt")?.arr("sources")?.lastUrl(),
        )
    }
    return Triple(items, content.int("totalCount") ?: rawItems.size, rawItems.size)
}

/** The Liked Songs page: `me.library.tracks`, each entry wrapping the track under `track`. */
internal fun parseLikedPage(root: JsonObject): Triple<List<SpotifyTrack>, Int, Int> {
    val tracks = root.obj("data")?.obj("me")?.obj("library")?.obj("tracks")
        ?: throw IllegalStateException("Spotify liked songs response was empty")
    val rawItems = tracks.arr("items").orEmpty()
    val items = rawItems.mapNotNull { element ->
        val wrapper = element.jsonObject.obj("track") ?: return@mapNotNull null
        val data = wrapper.obj("data") ?: return@mapNotNull null
        val title = data.str("name").orEmpty()
        if (title.isBlank()) return@mapNotNull null
        val uri = wrapper.str("_uri") ?: data.str("uri") ?: return@mapNotNull null
        val album = data.obj("albumOfTrack")
        SpotifyTrack(
            id = uri.substringAfterLast(":"),
            title = title,
            artist = data.obj("artists")?.arr("items").orEmpty().mapNotNull { artist ->
                artist.jsonObject.obj("profile")?.str("name")?.takeIf { it.isNotBlank() }
            }.joinToString(", "),
            album = album?.str("name"),
            durationMs = (data.obj("trackDuration") ?: data.obj("duration"))?.int("totalMilliseconds") ?: 0,
            imageUrl = album?.obj("coverArt")?.arr("sources")?.lastUrl(),
        )
    }
    return Triple(items, tracks.int("totalCount") ?: rawItems.size, rawItems.size)
}

/**
 * Reads the largest image URL from either a Pathfinder playlist `images` object (`items[0].sources`)
 * or a Podcast Show `coverArt` object (direct `sources` array), ordering strictly by width/maxWidth
 * because Spotify often puts 64px icons last.
 */
internal fun largestSource(images: JsonObject?): String? {
    if (images == null) return null
    images.arr("sources")?.largestImageUrl()?.let { return it }
    images.arr("items")?.firstOrNull()?.let { first ->
        runCatching { first.jsonObject.arr("sources")?.largestImageUrl() }.getOrNull()?.let { return it }
    }
    return null
}

internal fun extractEmbedEntityCover(ent: JsonObject): String? {
    ent.obj("visualIdentity")?.arr("image")?.largestImageUrl()?.let { return it }
    ent.arr("relatedEntityCoverArt")?.largestImageUrl()?.let { return it }
    ent.obj("relatedEntityCoverArt")?.arr("sources")?.largestImageUrl()?.let { return it }
    ent.obj("coverArt")?.arr("sources")?.largestImageUrl()?.let { return it }
    return null
}

private fun JsonArray.largestImageUrl(): String? =
    mapNotNull { el ->
        val obj = runCatching { el.jsonObject }.getOrNull() ?: return@mapNotNull null
        val url = obj.str("url")?.trim()?.takeIf { it.startsWith("http") } ?: return@mapNotNull null
        val w = obj.int("width") ?: obj.int("maxWidth") ?: obj.int("height") ?: 0
        url to w
    }.maxByOrNull { it.second }?.first

private fun coverUrl(images: JsonObject?): String? = largestSource(images)

private fun JsonArray.lastUrl(): String? = largestImageUrl()

private fun JsonObject.obj(key: String): JsonObject? =
    this[key]?.takeIf { it !is JsonNull }?.let { runCatching { it.jsonObject }.getOrNull() }

private fun JsonObject.arr(key: String): JsonArray? =
    this[key]?.takeIf { it !is JsonNull }?.let { runCatching { it.jsonArray }.getOrNull() }

private fun JsonObject.str(key: String): String? =
    this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.contentOrNull

private fun JsonObject.int(key: String): Int? =
    this[key]?.takeIf { it !is JsonNull }?.jsonPrimitive?.intOrNull
