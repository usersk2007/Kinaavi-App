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
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import org.w3c.dom.Element
import java.io.File
import java.net.URI
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import javax.xml.parsers.DocumentBuilderFactory

@Serializable
data class PodcastShow(
    val id: String,
    val title: String,
    val author: String,
    val feedUrl: String,
    val artworkUrl: String?,
)

/**
 * Global Podcast & Audiobook streaming engine powered on-demand by:
 * 1. Official Podcast Index API (authenticated on-demand lookup/search/trending only)
 * 2. Spotify Podcasts (Library Sync, Embed __NEXT_DATA__, Show/Episode metadata & RSS mirroring)
 * 3. Apple/iTunes Podcast Directory + fyyd Open Directory + LibriVox Audiobooks
 * 4. Generic webpage RSS/audio link discovery & auto-persisted played/pasted history
 *
 * Strictly isolated from music tracks so music never pollutes podcast shelves.
 */
object PodcastClient {

    const val PODCAST_PAGE_PREFIX = "podcast:show:"
    const val PODCAST_EPISODE_PREFIX = "podcast:ep:"
    const val PODCAST_SPOTIFY_WEB_PREFIX = "podcast:spweb:"

    // On-demand user credentials provided for Podcast Index API (no crawling/scraping permitted).
    private const val PODCAST_INDEX_BASE = "https://api.podcastindex.org/api/1.0"
    private const val PODCAST_INDEX_KEY = "NCKBX9KDS2AWPHPNJEJK"
    private const val PODCAST_INDEX_SECRET = "CejDayWHjXJWDMv#x\$yBHszveuUZ9JyrgyaZ7yTz"

    val WORLD_LANGUAGES = listOf(
        "All" to "IN",
        "Tamil" to "IN",
        "English" to "US",
        "Hindi" to "IN",
        "Telugu" to "IN",
        "Malayalam" to "IN",
        "Kannada" to "IN",
        "Tulu" to "IN",
        "Bengali" to "IN",
        "Punjabi" to "IN",
        "Marathi" to "IN",
        "Gujarati" to "IN",
        "Urdu" to "PK",
        "Chinese" to "CN",
        "Japanese" to "JP",
        "Korean" to "KR",
        "Spanish" to "ES",
        "French" to "FR",
        "German" to "DE",
        "Arabic" to "AE",
        "Audiobooks" to "US",
        "Stories & Kuku" to "IN",
    )

    /**
     * Top Spotify shows whose public RSS edition is the exact same catalogue
     * Spotify carries — following the feed keeps Kinaavi synced episode-for-
     * episode (same titles, same audio enclosures) with no sign-in required.
     * Every feed below was verified live (RSS 200 with playable enclosures).
     * Signed-in Spotify users additionally get their own library via
     * [com.music.kinaavi.data.spotify.SpotifyLibrary].
     */
    private data class CuratedSpotifyFeed(val slug: String, val title: String, val author: String, val feedUrl: String)

    private val SPOTIFY_CURATED_FEEDS = listOf(
        CuratedSpotifyFeed("doac", "The Diary Of A CEO with Steven Bartlett", "DOAC", "https://rss2.flightcast.com/xmsftuzjjykcmqwolaqn6mdn"),
        CuratedSpotifyFeed("huberman", "Huberman Lab", "Scicomm Media", "https://feeds.megaphone.fm/hubermanlab"),
        CuratedSpotifyFeed("modernwisdom", "Modern Wisdom", "Chris Williamson", "https://feeds.megaphone.fm/modernwisdom"),
        CuratedSpotifyFeed("lexfridman", "Lex Fridman Podcast", "Lex Fridman", "https://lexfridman.com/feed/podcast/"),
        CuratedSpotifyFeed("lennys", "Lenny's Podcast", "Lenny Rachitsky", "https://api.substack.com/feed/podcast/10845.rss"),
    )

    /** The curated Spotify shows, registered for episode playback lookups. */
    fun curatedSpotifyShows(): List<PodcastShow> = SPOTIFY_CURATED_FEEDS.map { feed ->
        PodcastShow(
            id = "podcast_spotcur_${feed.slug}",
            title = feed.title,
            author = "${feed.author} · Spotify",
            feedUrl = feed.feedUrl,
            artworkUrl = null,
        ).also { showRegistry[it.id] = it }
    }

    private val LANGUAGE_ISO_MAP = mapOf(
        "Tamil" to "ta",
        "English" to "en",
        "Hindi" to "hi",
        "Telugu" to "te",
        "Malayalam" to "ml",
        "Kannada" to "kn",
        "Tulu" to "tcy",
        "Bengali" to "bn",
        "Punjabi" to "pa",
        "Marathi" to "mr",
        "Gujarati" to "gu",
        "Urdu" to "ur",
        "Chinese" to "zh",
        "Japanese" to "ja",
        "Korean" to "ko",
        "Spanish" to "es",
        "French" to "fr",
        "German" to "de",
        "Arabic" to "ar",
        "Stories & Kuku" to "hi,ta",
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(25, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private val showRegistry = ConcurrentHashMap<String, PodcastShow>()
    private val episodeStreamUrls = ConcurrentHashMap<String, String>()
    private val savedShowsList = CopyOnWriteArrayList<PodcastShow>()
    private val episodeProgressMs = ConcurrentHashMap<String, Long>()
    @Volatile
    private var storageFile: File? = null
    @Volatile
    private var progressFile: File? = null

    fun initStorage(filesDir: File) {
        val file = File(filesDir, "kinaavi_saved_podcasts.json")
        storageFile = file
        if (file.exists()) {
            val loaded = runCatching {
                json.decodeFromString<List<PodcastShow>>(file.readText())
            }.getOrDefault(emptyList())
            savedShowsList.clear()
            loaded.forEach { show ->
                showRegistry[show.id] = show
                savedShowsList.add(show)
            }
        }
        val pFile = File(filesDir, "kinaavi_podcast_progress.json")
        progressFile = pFile
        if (pFile.exists()) {
            val loadedProg = runCatching {
                json.decodeFromString<Map<String, Long>>(pFile.readText())
            }.getOrDefault(emptyMap())
            episodeProgressMs.clear()
            episodeProgressMs.putAll(loadedProg)
        }
    }

    fun episodeResumePositionMs(episodeId: String): Long = episodeProgressMs[episodeId] ?: 0L

    fun saveEpisodeProgress(episodeId: String, positionMs: Long, durationMs: Long) {
        if (!isPodcastId(episodeId)) return
        val effective = if (durationMs > 0L && positionMs >= (durationMs * 0.94).toLong()) 0L else positionMs.coerceAtLeast(0L)
        if (effective == 0L) episodeProgressMs.remove(episodeId) else episodeProgressMs[episodeId] = effective
        val target = progressFile ?: return
        runCatching { target.writeText(json.encodeToString(episodeProgressMs.toMap())) }
    }

    /** AntennaPod-compatible OPML 2.0 XML parser. */
    fun parseOpml(xml: String): List<PodcastShow> {
        val out = mutableListOf<PodcastShow>()
        val doc = runCatching {
            DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }.newDocumentBuilder().parse(xml.byteInputStream())
        }.getOrNull() ?: return emptyList()
        val outlines = doc.getElementsByTagName("outline")
        for (i in 0 until outlines.length) {
            val el = outlines.item(i) as? Element ?: continue
            val xmlUrl = el.getAttribute("xmlUrl").trim().takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: continue
            val title = el.getAttribute("text").ifBlank { el.getAttribute("title") }.trim()
                .ifBlank { xmlUrl.substringAfter("://").substringBefore("/") }
            val id = "opml_${xmlUrl.hashCode().toUInt()}"
            val show = PodcastShow(id = id, title = title, author = "OPML Feed", feedUrl = xmlUrl, artworkUrl = null)
            showRegistry[id] = show
            out += show
        }
        return out.distinctBy { it.feedUrl }
    }

    suspend fun importOpml(opmlXmlOrUrl: String): List<ShelfItem> = withContext(Dispatchers.IO) {
        val raw = opmlXmlOrUrl.trim()
        val xml = if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            runCatching {
                client.newCall(Request.Builder().url(raw).header("User-Agent", "Kinaavi/0.9.0").get().build())
                    .execute().use { res -> if (res.isSuccessful) res.body.string() else null }
            }.getOrNull().orEmpty()
        } else {
            raw
        }
        if (xml.isBlank()) return@withContext emptyList()
        val shows = parseOpml(xml)
        shows.reversed().forEach(::saveShowToHistory)
        shows.map(::toShelfItem)
    }

    fun exportOpml(): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("""<opml version="2.0">""")
        appendLine("""  <head><title>Kinaavi Podcast Subscriptions</title></head>""")
        appendLine("""  <body>""")
        appendLine("""    <outline text="feeds">""")
        savedShowsList.filter { it.feedUrl.startsWith("http") }.forEach { show ->
            val safeTitle = show.title.replace("\"", "'").replace("&", "&amp;").replace("<", "&lt;")
            val safeUrl = show.feedUrl.replace("&", "&amp;").replace("\"", "&quot;")
            appendLine("""      <outline type="rss" text="$safeTitle" title="$safeTitle" xmlUrl="$safeUrl" />""")
        }
        appendLine("""    </outline>""")
        appendLine("""  </body>""")
        appendLine("""</opml>""")
    }

    fun isPodcastBrowseId(browseId: String?): Boolean = browseId?.startsWith(PODCAST_PAGE_PREFIX) == true

    fun isPodcastId(videoId: String?): Boolean = videoId?.startsWith(PODCAST_EPISODE_PREFIX) == true

    fun isSpotifyWebEpisodeId(videoId: String?): Boolean = videoId?.startsWith(PODCAST_SPOTIFY_WEB_PREFIX) == true

    fun spotifyWebUrlFor(videoId: String): String =
        "https://open.spotify.com/episode/${videoId.removePrefix(PODCAST_SPOTIFY_WEB_PREFIX)}"

    fun streamUrlFor(videoId: String): String? = episodeStreamUrls[videoId]

    fun getSavedPodcastShelf(): HomeShelf? {
        if (savedShowsList.isEmpty()) return null
        return HomeShelf(
            title = "Saved & Played Podcasts (${savedShowsList.size})",
            items = savedShowsList.map(::toShelfItem),
        )
    }

    private fun saveShowToHistory(show: PodcastShow) {
        showRegistry[show.id] = show
        savedShowsList.removeAll { it.id == show.id || (it.feedUrl.isNotBlank() && it.feedUrl == show.feedUrl) }
        savedShowsList.add(0, show)
        while (savedShowsList.size > 60) {
            savedShowsList.removeAt(savedShowsList.lastIndex)
        }
        val target = storageFile ?: return
        runCatching { target.writeText(json.encodeToString(savedShowsList.toList())) }
    }

    /** For unit tests and custom feed seeding. */
    internal fun registerEpisodeStream(episodeId: String, streamUrl: String) {
        episodeStreamUrls[episodeId] = streamUrl
    }

    private fun buildPodcastIndexRequest(url: String): Request {
        val epoch = (System.currentTimeMillis() / 1000L).toString()
        val raw = "$PODCAST_INDEX_KEY$PODCAST_INDEX_SECRET$epoch"
        val sha1 = MessageDigest.getInstance("SHA-1")
            .digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return Request.Builder()
            .url(url)
            .header("User-Agent", "Kinaavi/0.8.0")
            .header("X-Auth-Key", PODCAST_INDEX_KEY)
            .header("X-Auth-Date", epoch)
            .header("Authorization", sha1)
            .get()
            .build()
    }

    private fun parsePodcastIndexFeeds(body: String?, requiredLangIso: String? = null): List<PodcastShow> {
        if (body.isNullOrBlank()) return emptyList()
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val feeds = root["feeds"]?.jsonArray ?: root["feed"]?.let { listOf(it) } ?: return emptyList()
        val out = mutableListOf<PodcastShow>()
        for (elem in feeds) {
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: continue
            val feedUrl = obj["url"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: continue
            val langTag = obj["language"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            if (!requiredLangIso.isNullOrBlank() && langTag.isNotBlank()) {
                val allowedPrefixes = requiredLangIso.split(',').map { it.trim().lowercase() }
                if (allowedPrefixes.none { p -> langTag.lowercase().startsWith(p) }) {
                    // For ultra-regional languages like Tulu, also allow Kannada/Indian tagged or title-matched feeds
                    val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    if (requiredLangIso != "tcy" && !title.contains(requiredLangIso, ignoreCase = true)) {
                        continue
                    }
                }
            }
            val feedId = obj["id"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: feedUrl.hashCode().toUInt().toString()
            val id = "pi_$feedId"
            val title = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: continue
            val author = (obj["author"] ?: obj["ownerName"])?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val art = (obj["artwork"] ?: obj["image"])?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
            val show = PodcastShow(
                id = id,
                title = title,
                author = author,
                feedUrl = feedUrl,
                artworkUrl = art,
            )
            showRegistry[id] = show
            out += show
        }
        return out
    }

    private fun searchPodcastIndex(query: String, max: Int = 35, requiredLangIso: String? = null): List<PodcastShow> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "$PODCAST_INDEX_BASE/search/byterm?q=$encoded&max=$max&clean"
        val body = runCatching {
            client.newCall(buildPodcastIndexRequest(url)).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        }.getOrNull()
        return parsePodcastIndexFeeds(body, requiredLangIso)
    }

    private fun trendingPodcastIndex(langIso: String? = null, max: Int = 40): List<PodcastShow> {
        val langParam = langIso?.takeIf { it.isNotBlank() }?.let { "&lang=${URLEncoder.encode(it, "UTF-8")}" }.orEmpty()
        val url = "$PODCAST_INDEX_BASE/podcasts/trending?max=$max$langParam"
        val body = runCatching {
            client.newCall(buildPodcastIndexRequest(url)).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        }.getOrNull()
        return parsePodcastIndexFeeds(body, requiredLangIso = null)
    }

    private fun lookupPodcastIndexByFeedUrl(feedUrl: String): PodcastShow? {
        val encoded = URLEncoder.encode(feedUrl.trim(), "UTF-8")
        val url = "$PODCAST_INDEX_BASE/podcasts/byfeedurl?url=$encoded"
        val body = runCatching {
            client.newCall(buildPodcastIndexRequest(url)).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        }.getOrNull()
        return parsePodcastIndexFeeds(body).firstOrNull()
    }

    private fun fetchPodcastIndexEpisodes(
        feedUrl: String,
        feedId: String?,
        showId: String,
        showTitle: String,
        showAuthor: String,
        showArtwork: String?,
    ): List<Song> {
        val apiUrl = if (!feedId.isNullOrBlank()) {
            "$PODCAST_INDEX_BASE/episodes/byfeedid?id=${URLEncoder.encode(feedId, "UTF-8")}&max=60"
        } else {
            "$PODCAST_INDEX_BASE/episodes/byfeedurl?url=${URLEncoder.encode(feedUrl, "UTF-8")}&max=60"
        }
        val body = runCatching {
            client.newCall(buildPodcastIndexRequest(apiUrl)).execute().use { res ->
                if (res.isSuccessful) res.body?.string() else null
            }
        }.getOrNull() ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val items = root["items"]?.jsonArray ?: return emptyList()
        val out = mutableListOf<Song>()
        for (elem in items) {
            val obj = runCatching { elem.jsonObject }.getOrNull() ?: continue
            val epTitle = obj["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() } ?: continue
            val audioUrl = obj["enclosureUrl"]?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: continue
            val epImage = (obj["image"] ?: obj["feedImage"])?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: showArtwork
            val durationSec = obj["duration"]?.jsonPrimitive?.intOrNull
            val epKey = "${showId}_${(obj["id"]?.jsonPrimitive?.contentOrNull ?: audioUrl).hashCode().toUInt()}"
            val epId = "$PODCAST_EPISODE_PREFIX$epKey"
            episodeStreamUrls[epId] = audioUrl
            out += Song(
                videoId = epId,
                title = epTitle,
                artist = showAuthor.ifBlank { showTitle },
                thumbnailUrl = epImage,
                durationText = durationSec?.takeIf { it > 0 }?.let(::formatDurationText),
                albumName = showTitle,
            )
        }
        return out
    }

    /**
     * Spotify catalogue search for the Podcast tab's search box: signed-in
     * results registered like any other show, so tapping one opens its
     * episodes ([episodesForShow]). Empty when Spotify is not connected —
     * callers merge these ahead of RSS results.
     */
    suspend fun searchSpotifyShows(query: String): List<ShelfItem> = withContext(Dispatchers.IO) {
        if (query.trim().length < 2) return@withContext emptyList()
        runCatching {
            SpotifyLibrary.searchShowsAndEpisodes(query.trim()).map { sp ->
                val show = PodcastShow(
                    id = "sp_${sp.id}",
                    title = sp.name,
                    author = sp.publisher.ifBlank { "Spotify" },
                    feedUrl = "spotify:show:${sp.id}",
                    artworkUrl = sp.imageUrl,
                ).also { showRegistry[it.id] = it }
                toShelfItem(show)
            }
        }.getOrDefault(emptyList())
    }

    suspend fun loadPodcastsByLanguage(language: String): List<HomeShelf> = withContext(Dispatchers.IO) {
        if (language.equals("All", ignoreCase = true)) return@withContext loadPodcastShelves()
        if (language.equals("Audiobooks", ignoreCase = true)) {
            return@withContext coroutineScope {
                val lvDef = async { fetchLibriVoxAudiobooks(query = null, limit = 40) }
                val piDef = async { searchPodcastIndex("audiobook", max = 30) }
                val itDef = async { fetchItunesShows("https://itunes.apple.com/search?term=audiobook+stories&media=podcast&entity=podcast&limit=35") }
                val lv = lvDef.await()
                val pi = piDef.await()
                val itShows = itDef.await()
                buildList {
                    if (lv.isNotEmpty()) add(HomeShelf(title = "Free Full Audiobooks (LibriVox)", items = lv.map(::toShelfItem)))
                    if (pi.isNotEmpty()) add(HomeShelf(title = "Podcast Index Audiobooks", items = pi.map(::toShelfItem)))
                    if (itShows.isNotEmpty()) add(HomeShelf(title = "Audiobook Podcasts", items = itShows.map(::toShelfItem)))
                }
            }
        }
        val country = WORLD_LANGUAGES.firstOrNull { it.first.equals(language, ignoreCase = true) }?.second ?: "US"
        val langIso = LANGUAGE_ISO_MAP[language]
        val effectiveLang = when {
            language.startsWith("Stories") -> "hindi stories tamil audio kuku"
            language.equals("Tulu", ignoreCase = true) -> "tulu podcast yakshagana coastal karnataka"
            else -> language
        }
        coroutineScope {
            val piTrendingDef = async { trendingPodcastIndex(langIso = langIso, max = 100) }
            val piSearchDef = async { searchPodcastIndex(effectiveLang, max = 60, requiredLangIso = langIso) }
            val queries = listOf(
                effectiveLang,
                "$effectiveLang podcast",
                "$effectiveLang stories",
            )
            val itunesDef = queries.map { q ->
                async {
                    val encoded = URLEncoder.encode(q, "UTF-8")
                    val c = fetchItunesShows("https://itunes.apple.com/search?term=$encoded&country=$country&media=podcast&entity=podcast&limit=100")
                    val u = if (country != "US") {
                        fetchItunesShows("https://itunes.apple.com/search?term=$encoded&country=US&media=podcast&entity=podcast&limit=100")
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
            val audiobooksDef = async { fetchLibriVoxAudiobooks(query = language, limit = 12) }

            val piTrending = piTrendingDef.await()
            val piSearch = piSearchDef.await()
            val itunesAndFyyd = (itunesDef.awaitAll().flatten() + fyydDef.await())
                .filter { s ->
                    language == "English" ||
                        s.title.contains(language, ignoreCase = true) ||
                        s.author.contains(language, ignoreCase = true) ||
                        langIso in setOf("ta", "hi", "te", "ml", "kn", "bn", "pa", "mr", "gu", "ur", "zh", "ja", "ko", "es", "fr", "de", "ar")
                }
            val mergedRssShows = (piTrending + piSearch + itunesAndFyyd)
                .distinctBy { normalizeTitle(it.title) }
                .take(250)
            val spotifyLangShows = spotifyDef.await()
            val audiobooks = audiobooksDef.await()

            buildList {
                if (language.equals("English", ignoreCase = true)) {
                    add(HomeShelf(title = "Top Spotify Podcasts (Synced)", items = curatedSpotifyShows().map(::toShelfItem)))
                }
                if (spotifyLangShows.isNotEmpty()) {
                    add(HomeShelf(title = "$language Spotify Podcasts (${spotifyLangShows.size})", items = spotifyLangShows.map(::toShelfItem)))
                }
                if (mergedRssShows.isNotEmpty()) {
                    add(HomeShelf(title = "$language Podcasts (${mergedRssShows.size})", items = mergedRssShows.map(::toShelfItem)))
                }
                if (audiobooks.isNotEmpty()) {
                    add(HomeShelf(title = "$language Audiobooks", items = audiobooks.map(::toShelfItem)))
                }
            }
        }
    }

    suspend fun loadPodcastShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        coroutineScope {
            val savedShelf = getSavedPodcastShelf()
            val spotifyShowsDef = async {
                runCatching {
                    SpotifyLibrary.savedShows().map { sp ->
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
            val spotifyEpsDef = async {
                runCatching { SpotifyLibrary.savedEpisodes() }.getOrDefault(emptyList())
            }
            val piTamilDef = async { trendingPodcastIndex(langIso = "ta", max = 60) }
            val piTamilSearchDef = async { searchPodcastIndex("tamil podcast", max = 40, requiredLangIso = "ta") }
            val piTrendingDef = async { trendingPodcastIndex(langIso = null, max = 100) }
            val itunesTamilDef = async { searchItunesPodcasts("tamil podcast", limit = 50) }
            // Global directory: trending charts per language, merged and
            // deduped. The shelf title carries the real merged count.
            val directoryLangs = listOf("en", "hi", "ta", "ml", "te", "kn", "bn", "es", "fr", "de", "ar", "ja", "ko", "zh", "ur")
            val directoryDefs = directoryLangs.map { iso -> async { trendingPodcastIndex(langIso = iso, max = 100) } }

            val spotifyShows = spotifyShowsDef.await()
            val spotifyEps = spotifyEpsDef.await().mapNotNull { ep ->
                val audio = ep.audioPreviewUrl
                val epId = if (!audio.isNullOrBlank()) {
                    "$PODCAST_EPISODE_PREFIX${ep.id}".also { episodeStreamUrls[it] = audio }
                } else {
                    "$PODCAST_SPOTIFY_WEB_PREFIX${ep.id}"
                }
                ShelfItem(
                    title = ep.name,
                    subtitle = ep.showName.ifBlank { "Spotify Episode" },
                    thumbnailUrl = ep.imageUrl,
                    videoId = epId,
                    browseId = null,
                )
            }
            val tamilShows = (piTamilDef.await() + piTamilSearchDef.await() + itunesTamilDef.await())
                .distinctBy { normalizeTitle(it.title) }
                .take(100)
            val trendingShows = piTrendingDef.await()
                .filterNot { show -> tamilShows.any { normalizeTitle(it.title) == normalizeTitle(show.title) } }
                .distinctBy { normalizeTitle(it.title) }
                .take(100)
            val seenTitles = (tamilShows + trendingShows).map { normalizeTitle(it.title) }.toSet()
            val directoryShows = directoryDefs.awaitAll().flatten()
                .filterNot { normalizeTitle(it.title) in seenTitles }
                .distinctBy { normalizeTitle(it.title) }

            buildList {
                if (savedShelf != null) add(savedShelf)
                // Top Spotify shows synced via their public RSS editions —
                // playable immediately, and identical picks to Spotify itself.
                val curated = curatedSpotifyShows()
                add(HomeShelf(title = "Top Spotify Podcasts (Synced)", items = curated.map(::toShelfItem)))
                val curatedTitles = curated.map { normalizeTitle(it.title) }.toSet()
                val personalSpotifyShows = spotifyShows.filterNot { normalizeTitle(it.title) in curatedTitles }
                if (personalSpotifyShows.isNotEmpty()) {
                    add(HomeShelf(title = "Your Spotify Podcasts", items = personalSpotifyShows.map(::toShelfItem)))
                }
                if (spotifyEps.isNotEmpty()) {
                    add(HomeShelf(title = "Your Spotify Podcast Episodes", items = spotifyEps))
                }
                if (tamilShows.isNotEmpty()) {
                    add(HomeShelf(title = "Tamil Podcasts & Stories (${tamilShows.size})", items = tamilShows.map(::toShelfItem)))
                }
                if (trendingShows.isNotEmpty()) {
                    add(HomeShelf(title = "Global Trending Podcasts (${trendingShows.size})", items = trendingShows.map(::toShelfItem)))
                }
                if (directoryShows.isNotEmpty()) {
                    add(HomeShelf(title = "Global Podcast Directory (${directoryShows.size})", items = directoryShows.map(::toShelfItem)))
                }
            }
        }
    }

    /**
     * Fetches playable full-length episodes for any RSS / Podcast Index / website / Spotify show.
     * Auto-saves opened shows in persistent history so pasted/played links stay accessible.
     */
    suspend fun episodesForShow(browseId: String): List<Song> = withContext(Dispatchers.IO) {
        val showId = browseId.removePrefix(PODCAST_PAGE_PREFIX)
        val show = showRegistry[showId] ?: lookupItunesPodcast(showId) ?: run {
            // Registry miss after a restart for a Spotify show: go straight to
            // Spotify's own episode list instead of an empty page.
            if (showId.startsWith("sp_")) {
                val spId = showId.removePrefix("sp_")
                val eps = runCatching { SpotifyLibrary.showEpisodes(spId) }.getOrDefault(emptyList())
                return@withContext eps.map { ep ->
                    val epId = "$PODCAST_SPOTIFY_WEB_PREFIX${ep.id}"
                    ep.audioPreviewUrl?.let { episodeStreamUrls[epId] = it }
                    Song(
                        videoId = epId,
                        title = ep.name,
                        artist = ep.showName.ifBlank { "Spotify" },
                        thumbnailUrl = ep.imageUrl,
                        durationText = formatDurationText((ep.durationMs / 1000).coerceAtLeast(1)),
                        albumName = ep.showName,
                        sourceQuality = "SPOTIFY",
                    )
                }
            }
            return@withContext emptyList()
        }
        saveShowToHistory(show)

        if (show.feedUrl.startsWith("spotify:show:")) {
            val spId = show.feedUrl.removePrefix("spotify:show:")
            // 1) Mirror to canonical full-audio RSS via Podcast Index + iTunes + fyyd
            val candidates = coroutineScope {
                val piDef = async { searchPodcastIndex(show.title, max = 12) }
                val inDef = async { searchItunesPodcasts(show.title, limit = 10) }
                val usDef = async { fetchItunesShows("https://itunes.apple.com/search?term=${URLEncoder.encode(show.title, "UTF-8")}&country=US&media=podcast&entity=podcast&limit=10") }
                val fyydDef = async { fetchFyydPodcasts(show.title) }
                (piDef.await() + inDef.await() + usDef.await() + fyydDef.await()).distinctBy { it.feedUrl }
            }
            val bestRss = candidates.firstOrNull { normalizeTitle(it.title) == normalizeTitle(show.title) }
                ?: candidates.firstOrNull {
                    normalizeTitle(it.title).contains(normalizeTitle(show.title)) ||
                        normalizeTitle(show.title).contains(normalizeTitle(it.title))
                }
            if (bestRss != null && bestRss.feedUrl.startsWith("http")) {
                val feedId = bestRss.id.removePrefix("pi_").takeIf { bestRss.id.startsWith("pi_") }
                val showArtwork = show.artworkUrl?.takeIf { it.isNotBlank() }
                    ?: bestRss.artworkUrl?.takeIf { it.isNotBlank() }
                    ?: SpotifyLibrary.fetchOembedCover("https://open.spotify.com/show/$spId")
                var rssEps = fetchPodcastIndexEpisodes(bestRss.feedUrl, feedId, showId, show.title, bestRss.author.ifBlank { show.author }, showArtwork)
                if (rssEps.isEmpty()) {
                    rssEps = fetchAndParseRss(bestRss.feedUrl, showId, show.title, bestRss.author.ifBlank { show.author }, showArtwork)
                }
                if (rssEps.isNotEmpty()) {
                    // Spotify's list is authoritative for membership/order (all
                    // episodes); the RSS mirror only upgrades title-matched
                    // items to full audio. Previously the RSS list returned
                    // early with as little as one trailer episode.
                    val spEps = runCatching { SpotifyLibrary.showEpisodes(spId, show.title) }.getOrDefault(emptyList())
                    if (spEps.isEmpty()) return@withContext rssEps
                    return@withContext spEps.map { ep ->
                        val matched = rssEps.firstOrNull { normalizeTitle(it.title) == normalizeTitle(ep.name) }
                        if (matched != null) {
                            matched
                        } else {
                            val epId = "$PODCAST_SPOTIFY_WEB_PREFIX${ep.id}"
                            ep.audioPreviewUrl?.let { episodeStreamUrls[epId] = it }
                            Song(
                                videoId = epId,
                                title = ep.name,
                                artist = show.author.ifBlank { show.title } + " · Spotify",
                                thumbnailUrl = ep.imageUrl?.takeIf { it.isNotBlank() } ?: showArtwork,
                                durationText = formatDurationText((ep.durationMs / 1000).coerceAtLeast(1)),
                                albumName = show.title,
                                sourceQuality = "SPOTIFY",
                            )
                        }
                    }
                }
            }

            // 2) Spotify-Exclusive show (DRM protected full audio, no public RSS feed):
            // return all real episodes using Spotify Web/Embed metadata so user can open/play in Web Player or preview.
            val spEpisodes = runCatching { SpotifyLibrary.showEpisodes(spId, show.title) }.getOrDefault(emptyList())
            val fallbackCover = show.artworkUrl?.takeIf { it.isNotBlank() }
                ?: SpotifyLibrary.fetchOembedCover("https://open.spotify.com/show/$spId")
            return@withContext spEpisodes.map { ep ->
                val epId = "$PODCAST_SPOTIFY_WEB_PREFIX${ep.id}"
                ep.audioPreviewUrl?.let { episodeStreamUrls[epId] = it }
                Song(
                    videoId = epId,
                    title = ep.name,
                    artist = show.author.ifBlank { show.title } + " · Spotify",
                    thumbnailUrl = ep.imageUrl?.takeIf { it.isNotBlank() } ?: fallbackCover,
                    durationText = formatDurationText((ep.durationMs / 1000).coerceAtLeast(1)),
                    albumName = show.title,
                    sourceQuality = "SPOTIFY",
                )
            }
        }

        if (show.id.startsWith("pi_")) {
            val piEps = fetchPodcastIndexEpisodes(
                feedUrl = show.feedUrl,
                feedId = show.id.removePrefix("pi_"),
                showId = showId,
                showTitle = show.title,
                showAuthor = show.author,
                showArtwork = show.artworkUrl,
            )
            if (piEps.isNotEmpty()) return@withContext piEps
        }

        val rssEps = fetchAndParseRss(show.feedUrl, showId, show.title, show.author, show.artworkUrl)
        if (rssEps.isNotEmpty()) return@withContext rssEps

        // Fallback to Podcast Index episode lookup by feed URL
        fetchPodcastIndexEpisodes(show.feedUrl, null, showId, show.title, show.author, show.artworkUrl)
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
            .header("User-Agent", "Kinaavi/0.8.0")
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
        limit: Int = 80,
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

        val channelArt = firstAttribute(doc.documentElement, "itunes:image", "href")
            ?: firstChildText(doc.documentElement, "url")?.takeIf { it.startsWith("http") }
            ?: showArtwork

        val items = doc.getElementsByTagName("item")
        for (i in 0 until minOf(items.length, limit)) {
            val item = items.item(i) as? Element ?: continue
            val epTitle = firstChildText(item, "title")?.trim().orEmpty()
            if (epTitle.isBlank()) continue
            val enclosureUrl = firstEnclosureUrl(item) ?: continue
            val epImage = firstAttribute(item, "itunes:image", "href")
                ?: firstAttribute(item, "image", "href")
                ?: channelArt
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
        val mediaContent = parent.getElementsByTagName("media:content")
        for (i in 0 until mediaContent.length) {
            val el = mediaContent.item(i) as? Element ?: continue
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
     * Pure podcast search & universal link sync:
     * resolves Spotify links, Apple Podcasts links, Podcast Index links, raw RSS/XML feeds,
     * direct audio files, and website pages with embedded RSS/audio tags — auto-persisting them.
     */
    suspend fun searchPodcasts(query: String, language: String = "All"): List<ShelfItem> = withContext(Dispatchers.IO) {
        val raw = query.trim()
        if (raw.isBlank()) return@withContext emptyList()
        if (raw.startsWith("<opml", ignoreCase = true) || raw.endsWith(".opml", ignoreCase = true)) {
            val imported = importOpml(raw)
            if (imported.isNotEmpty()) return@withContext imported
        }

        // 1) Spotify Podcast / Episode URL resolution
        if (raw.contains("open.spotify.com/", ignoreCase = true) || raw.startsWith("spotify:show:", ignoreCase = true)) {
            val normalizedUrl = if (raw.startsWith("spotify:show:")) {
                "https://open.spotify.com/show/${raw.removePrefix("spotify:show:")}"
            } else raw
            val embed = SpotifyLibrary.resolveEmbedShowOrEpisode(normalizedUrl)
            val fallbackKind = if (normalizedUrl.contains("/episode/", ignoreCase = true)) "episode" else "show"
            val spId = embed?.id?.takeIf { it.isNotBlank() }
                ?: normalizedUrl.substringAfter("open.spotify.com/", "").split('/').getOrNull(1)?.substringBefore("?")
            val cover = embed?.coverUrl?.takeIf { it.isNotBlank() }
                ?: SpotifyLibrary.fetchOembedCover("https://open.spotify.com/$fallbackKind/${spId.orEmpty()}")
            if (embed != null || !spId.isNullOrBlank()) {
                val showTitle = embed?.showTitle?.ifBlank { embed.queryTitle } ?: "Spotify Podcast"
                val spShowId = if (embed?.kind == "show") embed.id else spId
                val encodedShow = URLEncoder.encode(showTitle, "UTF-8")
                val rssMatches = if (showTitle != "Spotify Podcast") {
                    coroutineScope {
                        val piDef = async { searchPodcastIndex(showTitle, max = 10) }
                        val inDef = async { searchItunesPodcasts(showTitle, limit = 10) }
                        val usDef = async { fetchItunesShows("https://itunes.apple.com/search?term=$encodedShow&country=US&media=podcast&entity=podcast&limit=10") }
                        val fyydDef = async { fetchFyydPodcasts(showTitle) }
                        (piDef.await() + inDef.await() + usDef.await() + fyydDef.await())
                            .distinctBy { it.feedUrl }
                            .filter {
                                normalizeTitle(it.title).contains(normalizeTitle(showTitle)) ||
                                    normalizeTitle(showTitle).contains(normalizeTitle(it.title))
                            }
                            .map { s -> if (!cover.isNullOrBlank() && s.artworkUrl.isNullOrBlank()) s.copy(artworkUrl = cover) else s }
                    }
                } else {
                    emptyList()
                }
                if (rssMatches.isNotEmpty()) {
                    rssMatches.first().let(::saveShowToHistory)
                    return@withContext rssMatches.map(::toShelfItem)
                }
                if (!spShowId.isNullOrBlank()) {
                    val showKey = if (embed?.kind == "episode" || fallbackKind == "episode") "sp_ep_$spShowId" else "sp_$spShowId"
                    val ps = PodcastShow(
                        id = showKey,
                        title = showTitle,
                        author = embed?.author?.ifBlank { "Spotify Podcast" } ?: "Spotify Podcast",
                        feedUrl = "spotify:show:$spShowId",
                        artworkUrl = cover,
                    )
                    saveShowToHistory(ps)
                    return@withContext listOf(toShelfItem(ps))
                }
            }
            return@withContext emptyList()
        }

        // 2) Generic HTTP(S) Podcast / Apple / Website / RSS / Direct Audio URL
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            val appleIdMatch = Regex("""podcasts\.apple\.com/.*/id(\d+)""", RegexOption.IGNORE_CASE).find(raw)
            if (appleIdMatch != null) {
                val show = lookupItunesPodcast(appleIdMatch.groupValues[1])
                if (show != null) {
                    saveShowToHistory(show)
                    return@withContext listOf(toShelfItem(show))
                }
            }
            val lower = raw.lowercase().substringBefore("?")
            if (lower.endsWith(".mp3") || lower.endsWith(".m4a") || lower.endsWith(".aac") ||
                lower.endsWith(".ogg") || lower.endsWith(".opus") || lower.endsWith(".flac") ||
                lower.endsWith(".m3u8")
            ) {
                val epId = "${PODCAST_EPISODE_PREFIX}web_${raw.hashCode().toUInt()}"
                episodeStreamUrls[epId] = raw
                val epTitle = raw.substringAfterLast("/").substringBefore("?").ifBlank { "Audio Stream" }
                return@withContext listOf(
                    ShelfItem(
                        title = epTitle,
                        subtitle = raw.substringAfter("://").substringBefore("/"),
                        thumbnailUrl = null,
                        videoId = epId,
                        browseId = null,
                    ),
                )
            }
            lookupPodcastIndexByFeedUrl(raw)?.let { piShow ->
                saveShowToHistory(piShow)
                return@withContext listOf(toShelfItem(piShow))
            }

            // Probe webpage or XML feed directly
            val body = runCatching {
                client.newCall(
                    Request.Builder().url(raw)
                        .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0.0.0 Mobile Safari/537.36")
                        .get().build(),
                ).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
            }.getOrNull()
            if (!body.isNullOrBlank()) {
                val trimmed = body.trimStart()
                if (trimmed.startsWith("<?xml") || trimmed.startsWith("<rss") || trimmed.startsWith("<feed")) {
                    val title = Regex("""<title><!\[CDATA\[(.*?)\]\]></title>|<title>(.*?)</title>""", RegexOption.DOT_MATCHES_ALL)
                        .find(trimmed)?.let { it.groupValues[1].ifBlank { it.groupValues[2] } }?.trim()
                        ?.ifBlank { null }
                        ?: raw.substringAfter("://").substringBefore("/")
                    val art = Regex("""<itunes:image[^>]+href=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                        .find(trimmed)?.groupValues?.getOrNull(1)
                    val id = "rss_${raw.hashCode().toUInt()}"
                    val show = PodcastShow(id = id, title = title, author = "RSS Podcast", feedUrl = raw, artworkUrl = art)
                    saveShowToHistory(show)
                    return@withContext listOf(toShelfItem(show))
                }
                // HTML webpage: look for <link rel="alternate" type="application/rss+xml" href="...">
                val rssHref = Regex(
                    """<link[^>]+type=["']application/(?:rss|atom)\+xml["'][^>]+href=["']([^"']+)["']|<link[^>]+href=["']([^"']+)["'][^>]+type=["']application/(?:rss|atom)\+xml["']""",
                    RegexOption.IGNORE_CASE,
                ).find(trimmed)?.let { it.groupValues[1].ifBlank { it.groupValues[2] } }
                val ogTitle = Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(trimmed)?.groupValues?.getOrNull(1)?.trim()
                val ogImage = Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(trimmed)?.groupValues?.getOrNull(1)?.trim()
                if (!rssHref.isNullOrBlank()) {
                    val resolvedRss = runCatching { URI(raw).resolve(rssHref).toString() }.getOrDefault(rssHref)
                    val id = "web_${resolvedRss.hashCode().toUInt()}"
                    val show = PodcastShow(
                        id = id,
                        title = ogTitle ?: raw.substringAfter("://").substringBefore("/"),
                        author = "Web RSS Podcast",
                        feedUrl = resolvedRss,
                        artworkUrl = ogImage,
                    )
                    saveShowToHistory(show)
                    return@withContext listOf(toShelfItem(show))
                }
                // Embedded direct audio on webpage (<meta property="og:audio"> / <audio src=> / JSON contentUrl)
                val audioHit = Regex("""<meta[^>]+property=["']og:audio["'][^>]+content=["']([^"']+)["']|<audio[^>]+src=["']([^"']+)["']|"contentUrl"\s*:\s*"(https?:[^"]+\.(?:mp3|m4a|aac|opus|ogg|m3u8)[^"]*)"""", RegexOption.IGNORE_CASE)
                    .find(trimmed)?.let { m -> listOf(1, 2, 3).firstNotNullOfOrNull { idx -> m.groupValues.getOrNull(idx)?.takeIf { it.isNotBlank() } } }
                if (!audioHit.isNullOrBlank()) {
                    val resolvedAudio = runCatching { URI(raw).resolve(audioHit).toString() }.getOrDefault(audioHit)
                    val epId = "${PODCAST_EPISODE_PREFIX}page_${resolvedAudio.hashCode().toUInt()}"
                    episodeStreamUrls[epId] = resolvedAudio
                    return@withContext listOf(
                        ShelfItem(
                            title = ogTitle ?: "Web Podcast Episode",
                            subtitle = raw.substringAfter("://").substringBefore("/"),
                            thumbnailUrl = ogImage,
                            videoId = epId,
                            browseId = null,
                        ),
                    )
                }
            }

            val fallbackId = "rss_${raw.hashCode().toUInt()}"
            val show = PodcastShow(
                id = fallbackId,
                title = raw.substringAfter("://").substringBefore("/").ifBlank { "RSS Podcast" },
                author = "Direct RSS Feed",
                feedUrl = raw,
                artworkUrl = null,
            )
            saveShowToHistory(show)
            return@withContext listOf(toShelfItem(show))
        }

        // 3) Keyword search across Podcast Index + Spotify + iTunes + fyyd + LibriVox
        val country = WORLD_LANGUAGES.firstOrNull { it.first.equals(language, ignoreCase = true) }?.second ?: "IN"
        val langIso = LANGUAGE_ISO_MAP[language]
        val effectiveQuery = if (!language.equals("All", ignoreCase = true) &&
            !raw.contains(language, ignoreCase = true)
        ) {
            "$raw $language"
        } else {
            raw
        }
        val encoded = URLEncoder.encode(effectiveQuery, "UTF-8")
        coroutineScope {
            val piDef = async { searchPodcastIndex(effectiveQuery, max = 30, requiredLangIso = langIso) }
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
            val localDef = async { fetchItunesShows("https://itunes.apple.com/search?term=$encoded&country=$country&media=podcast&entity=podcast&limit=30") }
            val globalDef = async { fetchItunesShows("https://itunes.apple.com/search?term=$encoded&country=US&media=podcast&entity=podcast&limit=30") }
            val fyydDef = async { fetchFyydPodcasts(effectiveQuery) }
            val booksDef = async { fetchLibriVoxAudiobooks(query = raw, limit = 15) }

            (piDef.await() + spotifyDef.await() + localDef.await() + globalDef.await() + fyydDef.await() + booksDef.await())
                .distinctBy { normalizeTitle(it.title) }
                .map(::toShelfItem)
        }
    }

    private fun fetchFyydPodcasts(query: String): List<PodcastShow> {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val req = Request.Builder()
            .url("https://api.fyyd.de/0.2/search/podcast?term=$encoded&count=20")
            .header("User-Agent", "Kinaavi/0.8.0")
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
        val req = Request.Builder().url(baseUrl).header("User-Agent", "Kinaavi/0.8.0").get().build()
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
            .header("User-Agent", "Kinaavi/0.8.0")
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
