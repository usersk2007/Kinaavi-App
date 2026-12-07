package com.music.kinaavi.data.radio

import com.music.kinaavi.data.Http
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.spotify.SpotifyLibrary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

data class PodcastShow(
    val id: String,
    val title: String,
    val author: String,
    val feedUrl: String,
    val artworkUrl: String?,
)

/**
 * Pure podcast & audiobook engine aggregating Spotify Podcasts (Library/Search/Embed),
 * Apple/iTunes Podcasts RSS feeds, fyyd Open Podcast Directory, and LibriVox Audiobooks —
 * strictly isolated from music songs so podcasts never return music tracks.
 */
object PodcastClient {

    const val PODCAST_PAGE_PREFIX = "podcast:show:"
    const val PODCAST_EPISODE_PREFIX = "podcast:ep:"

    val WORLD_LANGUAGES = listOf(
        "All" to "IN",
        "Tamil" to "IN",
        "English" to "US",
        "Hindi" to "IN",
        "Telugu" to "IN",
        "Malayalam" to "IN",
        "Kannada" to "IN",
        "Audiobooks" to "US",
        "Stories & Kuku" to "IN",
        "Japanese" to "JP",
        "Korean" to "KR",
        "Spanish" to "ES",
        "French" to "FR",
        "German" to "DE",
        "Arabic" to "AE",
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(10, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(9, TimeUnit.SECONDS)
            .build()
    }

    private val showRegistry = ConcurrentHashMap<String, PodcastShow>()
    private val episodeStreamUrls = ConcurrentHashMap<String, String>()

    fun isPodcastBrowseId(browseId: String?): Boolean = browseId?.startsWith(PODCAST_PAGE_PREFIX) == true

    fun isPodcastId(videoId: String?): Boolean = videoId?.startsWith(PODCAST_EPISODE_PREFIX) == true

    fun streamUrlFor(videoId: String): String? = episodeStreamUrls[videoId]

    /** For unit tests and custom feed seeding. */
    internal fun registerEpisodeStream(episodeId: String, streamUrl: String) {
        episodeStreamUrls[episodeId] = streamUrl
    }

    suspend fun loadPodcastsByLanguage(language: String): List<HomeShelf> = withContext(Dispatchers.IO) {
        if (language.equals("All", ignoreCase = true)) return@withContext loadPodcastShelves()
        if (language.equals("Audiobooks", ignoreCase = true)) {
            return@withContext coroutineScope {
                val lvDef = async { fetchLibriVoxAudiobooks(query = null, limit = 40) }
                val itDef = async { fetchItunesShows("https://itunes.apple.com/search?term=audiobook+stories&media=podcast&entity=podcast&limit=40") }
                val lv = lvDef.await()
                val itShows = itDef.await()
                buildList {
                    if (lv.isNotEmpty()) add(HomeShelf(title = "Free Full Audiobooks (LibriVox)", items = lv.map(::toShelfItem)))
                    if (itShows.isNotEmpty()) add(HomeShelf(title = "Audiobook Podcasts", items = itShows.map(::toShelfItem)))
                }
            }
        }
        val country = WORLD_LANGUAGES.firstOrNull { it.first.equals(language, ignoreCase = true) }?.second ?: "US"
        val effectiveLang = if (language.startsWith("Stories")) "hindi stories kuku audio" else language
        coroutineScope {
            val queries = listOf(
                effectiveLang,
                "$effectiveLang podcast",
                "$effectiveLang stories audiobook",
                "$effectiveLang talk culture news",
            )
            val showsDef = queries.map { q ->
                async {
                    val encoded = URLEncoder.encode(q, "UTF-8")
                    val c = fetchItunesShows("https://itunes.apple.com/search?term=$encoded&country=$country&media=podcast&entity=podcast&limit=35")
                    val u = if (country != "US") {
                        fetchItunesShows("https://itunes.apple.com/search?term=$encoded&country=US&media=podcast&entity=podcast&limit=25")
                    } else emptyList()
                    c + u
                }
            }
            val fyydDef = async { fetchFyydPodcasts(effectiveLang) }
            val spotifyDef = async {
                runCatching {
                    SpotifyLibrary.searchShowsAndEpisodes("$effectiveLang podcast").map { sp ->
                        PodcastShow(
                            id = "sp_${sp.id}",
                            title = sp.name,
                            author = sp.publisher.ifBlank { "$language Spotify" },
                            feedUrl = "spotify:show:${sp.id}",
                            artworkUrl = sp.imageUrl,
                        ).also { showRegistry[it.id] = it }
                    }
                }.getOrDefault(emptyList())
            }
            val audiobooksDef = async { fetchLibriVoxAudiobooks(query = effectiveLang, limit = 15) }

            val shows = (showsDef.awaitAll().flatten() + fyydDef.await()).distinctBy { it.id }
            val spotifyLangShows = spotifyDef.await()
            val audiobooks = audiobooksDef.await()

            buildList {
                if (spotifyLangShows.isNotEmpty()) {
                    add(HomeShelf(title = "$language Spotify Podcasts (${spotifyLangShows.size})", items = spotifyLangShows.map(::toShelfItem)))
                }
                if (shows.isNotEmpty()) {
                    add(HomeShelf(title = "$language Podcasts (${shows.size})", items = shows.take(75).map(::toShelfItem)))
                }
                if (audiobooks.isNotEmpty()) {
                    add(HomeShelf(title = "$language & Classic Audiobooks", items = audiobooks.map(::toShelfItem)))
                }
            }
        }
    }

    suspend fun loadPodcastShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        coroutineScope {
            val tamilQueries = listOf(
                "tamil podcast",
                "tamil stories",
                "naallanaa murukku",
                "vocal oli",
                "kadhai osai",
                "schumy vanna kaviyangal",
                "tamil tech podcast",
            )
            val musicAndCultureQueries = listOf(
                "indian music history",
                "the ranveer show",
                "stories of mahabharata",
                "science tech india podcast",
            )

            val spotifySavedDef = async {
                runCatching { SpotifyLibrary.savedShows() }.getOrDefault(emptyList())
            }
            val spotifySavedEpDef = async {
                runCatching { SpotifyLibrary.savedEpisodes() }.getOrDefault(emptyList())
            }
            val tamilDeferred = tamilQueries.map { q -> async { searchItunesPodcasts(q, limit = 12) } }
            val trendDeferred = musicAndCultureQueries.map { q -> async { searchItunesPodcasts(q, limit = 12) } }

            val spotifyShows = spotifySavedDef.await().map { sp ->
                PodcastShow(
                    id = "sp_${sp.id}",
                    title = sp.name,
                    author = sp.publisher.ifBlank { "Spotify Podcast" },
                    feedUrl = "spotify:show:${sp.id}",
                    artworkUrl = sp.imageUrl,
                ).also { showRegistry[it.id] = it }
            }
            val spotifyEps = spotifySavedEpDef.await().mapNotNull { ep ->
                val audioUrl = ep.audioPreviewUrl ?: return@mapNotNull null
                val epId = "${PODCAST_EPISODE_PREFIX}sp_${ep.id}"
                episodeStreamUrls[epId] = audioUrl
                ShelfItem(
                    title = ep.name,
                    subtitle = ep.showName.ifBlank { "Spotify Episode" },
                    thumbnailUrl = ep.imageUrl,
                    videoId = epId,
                    browseId = null,
                )
            }
            val tamilShows = tamilDeferred.awaitAll().flatten().distinctBy { it.id }.take(30)
            val trendingShows = trendDeferred.awaitAll().flatten()
                .filterNot { show -> tamilShows.any { it.id == show.id } }
                .distinctBy { it.id }
                .take(30)

            buildList {
                if (spotifyShows.isNotEmpty()) {
                    add(HomeShelf(title = "Your Spotify Podcasts", items = spotifyShows.map(::toShelfItem)))
                }
                if (spotifyEps.isNotEmpty()) {
                    add(HomeShelf(title = "Your Spotify Podcast Episodes", items = spotifyEps))
                }
                if (tamilShows.isNotEmpty()) {
                    add(HomeShelf(title = "Tamil & Regional Podcasts", items = tamilShows.map(::toShelfItem)))
                }
                if (trendingShows.isNotEmpty()) {
                    add(HomeShelf(title = "Global & Story Podcasts", items = trendingShows.map(::toShelfItem)))
                }
            }
        }
    }

    /**
     * Fetches playable podcast episodes for any RSS show or Spotify Show.
     * Strictly uses real RSS enclosures or Spotify episode audio (never substitutes songs).
     */
    suspend fun episodesForShow(browseId: String): List<Song> = withContext(Dispatchers.IO) {
        val showId = browseId.removePrefix(PODCAST_PAGE_PREFIX)
        val show = showRegistry[showId] ?: lookupItunesPodcast(showId) ?: return@withContext emptyList()
        if (show.feedUrl.startsWith("spotify:show:")) {
            val spId = show.feedUrl.removePrefix("spotify:show:")
            // Spodcast-style RSS sync: locate the canonical RSS XML feed by exact show title across iTunes & fyyd
            val candidates = (searchItunesPodcasts(show.title, limit = 8) +
                fetchItunesShows("https://itunes.apple.com/search?term=${URLEncoder.encode(show.title, "UTF-8")}&country=US&media=podcast&entity=podcast&limit=8") +
                fetchFyydPodcasts(show.title))
                .distinctBy { it.feedUrl }
            val bestRss = candidates.firstOrNull { normalizeTitle(it.title) == normalizeTitle(show.title) }
                ?: candidates.firstOrNull { it.title.contains(show.title, ignoreCase = true) || show.title.contains(it.title, ignoreCase = true) }
                ?: candidates.firstOrNull()
            if (bestRss != null && bestRss.feedUrl.startsWith("http")) {
                val mirrored = fetchAndParseRss(bestRss.feedUrl, showId, show.title, show.author, show.artworkUrl)
                if (mirrored.isNotEmpty()) return@withContext mirrored
            }
            // Fallback to direct Spotify show episodes that carry audio URLs
            val spEpisodes = runCatching { SpotifyLibrary.showEpisodes(spId, show.title) }.getOrDefault(emptyList())
            val directPlayable = spEpisodes.mapNotNull { ep ->
                val audio = ep.audioPreviewUrl ?: return@mapNotNull null
                val epId = "$PODCAST_EPISODE_PREFIX${ep.id}"
                episodeStreamUrls[epId] = audio
                Song(
                    videoId = epId,
                    title = ep.name,
                    artist = show.author.ifBlank { show.title },
                    thumbnailUrl = ep.imageUrl ?: show.artworkUrl,
                    durationText = formatDurationText((ep.durationMs / 1000).coerceAtLeast(1)),
                    albumName = show.title,
                )
            }
            return@withContext directPlayable
        }
        fetchAndParseRss(show.feedUrl, showId, show.title, show.author, show.artworkUrl)
    }

    private fun normalizeTitle(s: String): String =
        s.lowercase().replace(Regex("[^a-z0-9]"), "")

    private fun fetchAndParseRss(
        feedUrl: String,
        showId: String,
        showTitle: String,
        showAuthor: String,
        showArtwork: String?,
    ): List<Song> {
        val req = Request.Builder()
            .url(feedUrl)
            .header("User-Agent", "Kinaavi/0.7.8")
            .get()
            .build()
        val xml = runCatching {
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        }.getOrNull() ?: return emptyList()

        return parseRssEpisodes(
            xml = xml,
            showId = showId,
            showTitle = showTitle,
            showAuthor = showAuthor,
            showArtwork = showArtwork,
        )
    }

    internal fun parseRssEpisodes(
        xml: String,
        showId: String,
        showTitle: String,
        showAuthor: String,
        showArtwork: String?,
        limit: Int = 60,
    ): List<Song> {
        val episodes = mutableListOf<Song>()
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
            runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
            runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
        }
        val doc = runCatching {
            factory.newDocumentBuilder().parse(xml.byteInputStream())
        }.getOrNull() ?: return emptyList()

        val items = doc.getElementsByTagName("item")
        for (i in 0 until minOf(items.length, limit)) {
            val item = items.item(i) as? Element ?: continue
            val epTitle = firstChildText(item, "title")?.trim().orEmpty()
            if (epTitle.isBlank()) continue
            val enclosureUrl = firstEnclosureUrl(item) ?: continue
            val epImage = firstAttribute(item, "itunes:image", "href")
                ?: firstAttribute(item, "image", "href")
                ?: showArtwork
            val durationText = firstChildText(item, "itunes:duration")?.trim()
            val durationSeconds = parseDurationSeconds(durationText)
            val normalizedDuration = durationSeconds?.let(::formatDurationText) ?: durationText
            val guid = firstChildText(item, "guid")?.trim().orEmpty()
            val epKey = "${showId}_${(guid.ifBlank { "$epTitle|$enclosureUrl" }).hashCode().toUInt()}"
            val epId = "$PODCAST_EPISODE_PREFIX$epKey"
            episodeStreamUrls[epId] = enclosureUrl

            episodes += Song(
                videoId = epId,
                title = epTitle,
                artist = showAuthor.ifBlank { showTitle },
                thumbnailUrl = epImage,
                durationText = normalizedDuration,
                albumName = showTitle,
            )
        }
        return episodes
    }

    private fun firstChildText(parent: Element, tagName: String): String? {
        val list = parent.getElementsByTagName(tagName)
        if (list.length == 0) return null
        return list.item(0)?.textContent
    }

    private fun firstEnclosureUrl(parent: Element): String? {
        val list = parent.getElementsByTagName("enclosure")
        for (i in 0 until list.length) {
            val el = list.item(i) as? Element ?: continue
            val url = el.getAttribute("url").trim()
            if (url.startsWith("http://") || url.startsWith("https://")) return url
        }
        return null
    }

    private fun firstAttribute(parent: Element, tagName: String, attr: String): String? {
        val list = parent.getElementsByTagName(tagName)
        if (list.length == 0) return null
        val value = (list.item(0) as? Element)?.getAttribute(attr)?.trim()
        return value?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
    }

    internal fun parseDurationSeconds(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim()
        if (trimmed.all { it.isDigit() }) return trimmed.toIntOrNull()?.takeIf { it > 0 }
        val parts = trimmed.split(":").mapNotNull { it.trim().toIntOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60 + parts[1]).takeIf { it > 0 }
            3 -> (parts[0] * 3600 + parts[1] * 60 + parts[2]).takeIf { it > 0 }
            else -> null
        }
    }

    private fun formatDurationText(totalSeconds: Int): String {
        val hours = totalSeconds / 3600
        val mins = (totalSeconds % 3600) / 60
        val secs = totalSeconds % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, mins, secs)
        } else {
            "%d:%02d".format(mins, secs)
        }
    }

    /**
     * Pure podcast search & Spotify URL sync:
     * resolves exact Spotify show/episode links via embed `__NEXT_DATA__` to their
     * exact RSS show feeds (and never mixes in unrelated music tracks).
     */
    suspend fun searchPodcasts(query: String, language: String = "All"): List<ShelfItem> = withContext(Dispatchers.IO) {
        val raw = query.trim()
        if (raw.isBlank()) return@withContext emptyList()
        if (raw.contains("open.spotify.com/", ignoreCase = true) || raw.startsWith("spotify:show:", ignoreCase = true)) {
            val normalizedUrl = if (raw.startsWith("spotify:show:")) {
                "https://open.spotify.com/show/${raw.removePrefix("spotify:show:")}"
            } else raw
            val embed = SpotifyLibrary.resolveEmbedShowOrEpisode(normalizedUrl)
            if (embed != null) {
                val (queryTitle, showTitle, previewOrCover) = embed
                val spShowId = normalizedUrl.substringAfter("open.spotify.com/", "")
                    .split('/')
                    .getOrNull(1)
                    ?.substringBefore("?")
                val encodedShow = URLEncoder.encode(showTitle, "UTF-8")
                // Strictly match the real RSS feed of that exact Spotify podcast show
                val rssMatches = coroutineScope {
                    val inDef = async { searchItunesPodcasts(showTitle, limit = 10) }
                    val usDef = async { fetchItunesShows("https://itunes.apple.com/search?term=$encodedShow&country=US&media=podcast&entity=podcast&limit=10") }
                    val fyydDef = async { fetchFyydPodcasts(showTitle) }
                    (inDef.await() + usDef.await() + fyydDef.await())
                        .distinctBy { it.feedUrl }
                        .filter {
                            normalizeTitle(it.title).contains(normalizeTitle(showTitle)) ||
                                normalizeTitle(showTitle).contains(normalizeTitle(it.title))
                        }
                }
                if (rssMatches.isNotEmpty()) {
                    return@withContext rssMatches.map(::toShelfItem)
                }
                if (normalizedUrl.contains("/episode/") && previewOrCover != null && previewOrCover.endsWith(".mp3")) {
                    val epId = "${PODCAST_EPISODE_PREFIX}sp_${normalizedUrl.hashCode().toUInt()}"
                    episodeStreamUrls[epId] = previewOrCover
                    return@withContext listOf(
                        ShelfItem(
                            title = queryTitle,
                            subtitle = showTitle,
                            thumbnailUrl = null,
                            videoId = epId,
                            browseId = null,
                        ),
                    )
                }
                if (!spShowId.isNullOrBlank()) {
                    val ps = PodcastShow(
                        id = "sp_$spShowId",
                        title = showTitle,
                        author = "Spotify Podcast",
                        feedUrl = "spotify:show:$spShowId",
                        artworkUrl = previewOrCover?.takeIf { !it.endsWith(".mp3") },
                    ).also { showRegistry[it.id] = it }
                    return@withContext listOf(toShelfItem(ps))
                }
            }
            return@withContext emptyList()
        }
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            val id = "rss_${raw.hashCode()}"
            val show = PodcastShow(
                id = id,
                title = raw.substringAfter("://").substringBefore("/").ifBlank { "RSS Podcast" },
                author = "Direct RSS Feed",
                feedUrl = raw,
                artworkUrl = null,
            )
            showRegistry[id] = show
            return@withContext listOf(toShelfItem(show))
        }
        val country = WORLD_LANGUAGES.firstOrNull { it.first.equals(language, ignoreCase = true) }?.second ?: "IN"
        val effectiveQuery = if (!language.equals("All", ignoreCase = true) &&
            !raw.contains(language, ignoreCase = true)
        ) {
            "$raw $language"
        } else {
            raw
        }
        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
        coroutineScope {
            val spotifyDef = async {
                runCatching {
                    SpotifyLibrary.searchShowsAndEpisodes(raw).map { sp ->
                        PodcastShow(
                            id = "sp_${sp.id}",
                            title = sp.name,
                            author = sp.publisher.ifBlank { "Spotify Podcast" },
                            feedUrl = "spotify:show:${sp.id}",
                            artworkUrl = sp.imageUrl,
                        ).also { showRegistry[it.id] = it }
                    }
                }.getOrDefault(emptyList())
            }
            val localDef = async { fetchItunesShows("https://itunes.apple.com/search?term=$encoded&country=$country&media=podcast&entity=podcast&limit=35") }
            val globalDef = async { fetchItunesShows("https://itunes.apple.com/search?term=$encoded&country=US&media=podcast&entity=podcast&limit=35") }
            val fyydDef = async { fetchFyydPodcasts(effectiveQuery) }
            val booksDef = async { fetchLibriVoxAudiobooks(query = raw, limit = 15) }

            (spotifyDef.await() + localDef.await() + globalDef.await() + fyydDef.await() + booksDef.await())
                .distinctBy { normalizeTitle(it.title) }
                .map(::toShelfItem)
        }
    }

    private fun fetchFyydPodcasts(query: String): List<PodcastShow> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val req = Request.Builder()
            .url("https://api.fyyd.de/0.2/search/podcast?term=$encoded&count=20")
            .header("User-Agent", "Kinaavi/0.7.8")
            .get()
            .build()
        val body = runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return emptyList()
        val data = runCatching { json.parseToJsonElement(body).jsonObject["data"]?.jsonArray }.getOrNull()
            ?: return emptyList()
        val out = mutableListOf<PodcastShow>()
        for (elem in data) {
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: continue
            val xmlUrl = obj["xmlURL"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("http") } ?: continue
            val id = "fyyd_${obj["id"]?.jsonPrimitive?.contentOrNull ?: xmlUrl.hashCode().toUInt()}"
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: continue
            val art = obj["imgURL"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.startsWith("http") }
            val show = PodcastShow(
                id = id,
                title = title,
                author = obj["subtitle"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty(),
                feedUrl = xmlUrl,
                artworkUrl = art,
            )
            showRegistry[id] = show
            out += show
        }
        return out
    }

    private fun fetchLibriVoxAudiobooks(query: String?, limit: Int): List<PodcastShow> {
        val baseUrl = if (query.isNullOrBlank()) {
            "https://librivox.org/api/feed/audiobooks?format=json&limit=$limit"
        } else {
            val encoded = URLEncoder.encode(query.trim(), "UTF-8")
            "https://librivox.org/api/feed/audiobooks?title=^$encoded&format=json&limit=$limit"
        }
        val req = Request.Builder().url(baseUrl).header("User-Agent", "Kinaavi/0.7.8").get().build()
        val body = runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return emptyList()
        val books = runCatching { json.parseToJsonElement(body).jsonObject["books"]?.jsonArray }.getOrNull()
            ?: return emptyList()
        val out = mutableListOf<PodcastShow>()
        for (elem in books) {
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: continue
            val rssUrl = obj["url_rss"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("http") } ?: continue
            val id = "lv_${obj["id"]?.jsonPrimitive?.contentOrNull ?: rssUrl.hashCode().toUInt()}"
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: continue
            val lang = obj["language"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val show = PodcastShow(
                id = id,
                title = title,
                author = if (lang.isNotBlank()) "Audiobook · $lang" else "Audiobook (LibriVox)",
                feedUrl = rssUrl,
                artworkUrl = null,
            )
            showRegistry[id] = show
            out += show
        }
        return out
    }

    fun suggestPodcastQueries(query: String): List<String> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        return listOf(clean, "$clean Tamil", "$clean English", "$clean Tech", "$clean News").distinct()
    }

    private fun searchItunesPodcasts(query: String, limit: Int): List<PodcastShow> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://itunes.apple.com/search?term=$encoded&country=IN&media=podcast&entity=podcast&limit=$limit"
        return fetchItunesShows(url)
    }

    private fun lookupItunesPodcast(showId: String): PodcastShow? {
        val encoded = URLEncoder.encode(showId, "UTF-8")
        val url = "https://itunes.apple.com/lookup?id=$encoded&entity=podcast"
        return fetchItunesShows(url).firstOrNull()
    }

    private fun fetchItunesShows(url: String): List<PodcastShow> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Kinaavi/0.7.8")
            .get()
            .build()
        val body = runCatching {
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        }.getOrNull() ?: return emptyList()

        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val results = root["results"]?.jsonArray ?: return emptyList()
        val shows = mutableListOf<PodcastShow>()
        for (elem in results) {
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: continue
            val feedUrl = obj["feedUrl"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: continue
            val id = obj["collectionId"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: feedUrl.hashCode().toUInt().toString()
            val title = (obj["collectionName"] ?: obj["trackName"])?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotBlank() } ?: continue
            val author = obj["artistName"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val artwork = (obj["artworkUrl600"] ?: obj["artworkUrl100"])?.jsonPrimitive?.contentOrNull
                ?.trim()
                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            val show = PodcastShow(
                id = id,
                title = title,
                author = author,
                feedUrl = feedUrl,
                artworkUrl = artwork,
            )
            showRegistry[id] = show
            shows += show
        }
        return shows
    }

    private fun toShelfItem(show: PodcastShow): ShelfItem = ShelfItem(
        title = show.title,
        subtitle = if (show.author.isNotBlank()) "${show.author} · Podcast" else "Podcast",
        thumbnailUrl = show.artworkUrl,
        videoId = null,
        browseId = PODCAST_PAGE_PREFIX + show.id,
    )
}
