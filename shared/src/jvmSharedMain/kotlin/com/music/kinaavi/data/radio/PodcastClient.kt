package com.music.kinaavi.data.radio

import com.music.kinaavi.data.Http
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.data.model.Song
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
 * Discovers real podcasts via the Apple/iTunes Podcasts Search API and parses
 * RSS XML enclosure feeds into playable audio episodes (MP3/M4A/AAC), completely
 * separate from music-video search results.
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
        "Japanese" to "JP",
        "Korean" to "KR",
        "Spanish" to "ES",
        "French" to "FR",
        "German" to "DE",
        "Arabic" to "AE",
    )

    suspend fun loadPodcastsByLanguage(language: String): List<HomeShelf> = withContext(Dispatchers.IO) {
        if (language.equals("All", ignoreCase = true)) return@withContext loadPodcastShelves()
        val country = WORLD_LANGUAGES.firstOrNull { it.first.equals(language, ignoreCase = true) }?.second ?: "US"
        coroutineScope {
            val queries = listOf(
                "$language podcast",
                "$language music stories",
                "$language tech comedy culture",
            )
            val shows = queries.map { q ->
                async {
                    val encoded = URLEncoder.encode(q, "UTF-8")
                    fetchItunesShows("https://itunes.apple.com/search?term=$encoded&country=$country&media=podcast&entity=podcast&limit=18")
                }
            }.awaitAll().flatten().distinctBy { it.id }.take(40)
            if (shows.isEmpty()) emptyList()
            else listOf(HomeShelf(title = "$language Podcasts", items = shows.map(::toShelfItem)))
        }
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(7, TimeUnit.SECONDS)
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

    suspend fun loadPodcastShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        coroutineScope {
            val tamilQueries = listOf(
                "tamil podcast",
                "tamil stories",
                "tamil cinema music",
                "naallanaa murukku",
                "vocal oli",
                "kadhai osai",
                "schumy vanna kaviyangal",
                "tamil tech podcast",
            )
            val musicAndCultureQueries = listOf(
                "a r rahman music podcast",
                "indian music history",
                "spotify tamil",
                "the ranveer show",
                "stories of mahabharata",
                "science tech india podcast",
            )

            val tamilDeferred = tamilQueries.map { q -> async { searchItunesPodcasts(q, limit = 10) } }
            val trendDeferred = musicAndCultureQueries.map { q -> async { searchItunesPodcasts(q, limit = 10) } }

            val tamilShows = tamilDeferred.awaitAll().flatten()
                .distinctBy { it.id }
                .take(28)

            val trendingShows = trendDeferred.awaitAll().flatten()
                .filterNot { show -> tamilShows.any { it.id == show.id } }
                .distinctBy { it.id }
                .take(28)

            buildList {
                if (tamilShows.isNotEmpty()) {
                    add(HomeShelf(title = "Tamil & Regional Podcasts", items = tamilShows.map(::toShelfItem)))
                }
                if (trendingShows.isNotEmpty()) {
                    add(HomeShelf(title = "Music, Tech & Story Podcasts", items = trendingShows.map(::toShelfItem)))
                }
            }
        }
    }

    suspend fun episodesForShow(browseId: String): List<Song> = withContext(Dispatchers.IO) {
        val showId = browseId.removePrefix(PODCAST_PAGE_PREFIX)
        val show = showRegistry[showId] ?: lookupItunesPodcast(showId) ?: return@withContext emptyList()
        val req = Request.Builder()
            .url(show.feedUrl)
            .header("User-Agent", "Kinaavi/0.5.6")
            .get()
            .build()
        val xml = runCatching {
            client.newCall(req).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        }.getOrNull() ?: return@withContext emptyList()

        parseRssEpisodes(
            xml = xml,
            showId = showId,
            showTitle = show.title,
            showAuthor = show.author,
            showArtwork = show.artworkUrl,
        )
    }

    internal fun parseRssEpisodes(
        xml: String,
        showId: String,
        showTitle: String,
        showAuthor: String,
        showArtwork: String?,
        limit: Int = 40,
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

    suspend fun searchPodcasts(query: String, language: String = "All"): List<ShelfItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isBlank()) return@withContext emptyList()
        if (clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true)) {
            val id = "rss_${clean.hashCode()}"
            val show = PodcastShow(
                id = id,
                title = clean.substringAfter("://").substringBefore("/").ifBlank { "RSS Podcast" },
                author = "Direct RSS Feed",
                feedUrl = clean,
                artworkUrl = null,
            )
            showRegistry[id] = show
            return@withContext listOf(toShelfItem(show))
        }
        val country = WORLD_LANGUAGES.firstOrNull { it.first.equals(language, ignoreCase = true) }?.second ?: "US"
        val effectiveQuery = if (!language.equals("All", ignoreCase = true) &&
            !clean.contains(language, ignoreCase = true)
        ) {
            "$clean $language"
        } else {
            clean
        }
        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
        val shows = fetchItunesShows(
            "https://itunes.apple.com/search?term=$encoded&country=$country&media=podcast&entity=podcast&limit=25"
        )
        shows.map(::toShelfItem)
    }

    fun suggestPodcastQueries(query: String): List<String> {
        val clean = query.trim()
        if (clean.length < 2) return emptyList()
        return listOf(
            clean,
            "$clean Tamil",
            "$clean English",
            "$clean Tech",
            "$clean News",
        ).distinct()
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
            .header("User-Agent", "Kinaavi/0.5.6")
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
