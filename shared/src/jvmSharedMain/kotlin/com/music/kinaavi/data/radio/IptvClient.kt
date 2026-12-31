package com.music.kinaavi.data.radio

import com.music.kinaavi.data.Http
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

@Serializable
data class IptvChannel(
    val id: String,
    val name: String,
    val group: String,
    val streamUrl: String,
    val logoUrl: String?,
    val headers: Map<String, String> = emptyMap(),
    /** The XMLTV channel id (`tvg-id`) — the key EPG guides are matched on. */
    val tvgId: String = "",
    /** ClearKey license (`kid:key` hex pair) from a `#KODIPROP` line, when the stream is DRM'd. */
    val drmLicense: String = "",
)

@Serializable
data class SavedIptvSource(
    val label: String,
    val url: String,
)

    /**
     * Fetches and segregates global live TV channels across ALL 212+ languages,
     * 150+ countries, and categories from iptv-org (`index.language.m3u`,
     * `index.country.m3u`, `index.category.m3u`, `languages/tam.m3u`, etc.)
     * plus Free-TV/IPTV, Pluto TV, Samsung TV Plus, Plex M3U, and custom user M3U playlists.
     */
    object IptvClient {

    const val IPTV_PREFIX = "iptv:"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(25, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
    }

    private val channelRegistry = ConcurrentHashMap<String, IptvChannel>()
    private val playlistCache = ConcurrentHashMap<String, List<IptvChannel>>()
    private val backupStreams = ConcurrentHashMap<String, List<String>>()
    private val savedSources = CopyOnWriteArrayList<SavedIptvSource>()
    private val savedChannels = CopyOnWriteArrayList<IptvChannel>()
    @Volatile private var storageDir: File? = null

    fun initStorage(filesDir: File) {
        storageDir = filesDir
        val srcFile = File(filesDir, "kinaavi_saved_iptv_sources.json")
        if (srcFile.exists()) {
            val loaded = runCatching { json.decodeFromString<List<SavedIptvSource>>(srcFile.readText()) }.getOrDefault(emptyList())
            savedSources.clear()
            savedSources.addAll(loaded)
        }
        val chFile = File(filesDir, "kinaavi_saved_iptv_channels.json")
        if (chFile.exists()) {
            val loaded = runCatching { json.decodeFromString<List<IptvChannel>>(chFile.readText()) }.getOrDefault(emptyList())
            savedChannels.clear()
            loaded.forEach { ch ->
                channelRegistry[ch.id] = ch
                savedChannels.add(ch)
            }
        }
    }

    private fun saveSourceAndChannels(url: String, channels: List<IptvChannel>) {
        val label = url.substringAfter("://").substringAfterLast("/").substringBefore("?").ifBlank { "Custom IPTV" }
        savedSources.removeAll { it.url == url }
        savedSources.add(0, SavedIptvSource(label = label, url = url))
        while (savedSources.size > 20) savedSources.removeAt(savedSources.lastIndex)

        channels.take(40).reversed().forEach { ch ->
            channelRegistry[ch.id] = ch
            savedChannels.removeAll { it.streamUrl == ch.streamUrl }
            savedChannels.add(0, ch)
        }
        while (savedChannels.size > 80) savedChannels.removeAt(savedChannels.lastIndex)

        val dir = storageDir ?: return
        runCatching { File(dir, "kinaavi_saved_iptv_sources.json").writeText(json.encodeToString(savedSources.toList())) }
        runCatching { File(dir, "kinaavi_saved_iptv_channels.json").writeText(json.encodeToString(savedChannels.toList())) }
    }

    fun getSavedIptvShelves(): List<HomeShelf> {
        if (savedChannels.isEmpty()) return emptyList()
        return listOf(HomeShelf(title = "Saved IPTV Channels (${savedChannels.size})", items = savedChannels.map(::toShelfItem)))
    }

    suspend fun loadCustomIptvUrl(rawUrl: String): List<HomeShelf> = withContext(Dispatchers.IO) {
        val url = rawUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return@withContext emptyList()
        }
        val parsed = fetchM3u(url, "Saved IPTV", limit = 1000)
        if (parsed.isNotEmpty()) {
            saveSourceAndChannels(url, parsed)
            val grouped = parsed.groupBy { it.group.ifBlank { "Saved IPTV" } }
            return@withContext if (grouped.size in 2..10) {
                grouped.map { (g, list) -> HomeShelf(title = "$g (${list.size})", items = list.map(::toShelfItem)) }
            } else {
                listOf(HomeShelf(title = "Saved IPTV (${parsed.size} Channels)", items = parsed.map(::toShelfItem)))
            }
        }
        // Single direct stream URL (.m3u8 / .ts / stream link)
        val chName = url.substringAfterLast("/").substringBefore("?").ifBlank { "Custom Live Stream" }
        val chId = "$IPTV_PREFIX${url.hashCode().toUInt()}"
        val directChannel = IptvChannel(
            id = chId,
            name = chName,
            group = "Saved Live Stream",
            streamUrl = url,
            logoUrl = null,
        )
        channelRegistry[chId] = directChannel
        saveSourceAndChannels(url, listOf(directChannel))
        listOf(HomeShelf(title = "Saved Live Stream", items = listOf(toShelfItem(directChannel))))
    }

    @Volatile private var cachedLanguageGroups: Map<String, List<IptvChannel>>? = null
    @Volatile private var cachedCountryGroups: Map<String, List<IptvChannel>>? = null
    @Volatile private var cachedCategoryGroups: Map<String, List<IptvChannel>>? = null

    fun isIptvId(videoId: String?): Boolean = videoId?.startsWith(IPTV_PREFIX) == true

    fun streamUrlFor(videoId: String): String? = channelRegistry[videoId]?.streamUrl

    fun headersFor(videoId: String): Map<String, String> = channelRegistry[videoId]?.headers.orEmpty()

    fun drmLicenseFor(videoId: String): String = channelRegistry[videoId]?.drmLicense.orEmpty()

    fun channelFor(videoId: String): IptvChannel? = channelRegistry[videoId]

    fun registerBackupStreams(videoId: String, urls: List<String>) {
        if (urls.isNotEmpty()) backupStreams[videoId] = urls
    }

    fun backupStreamsFor(videoId: String): List<String> = backupStreams[videoId].orEmpty()

    /** Promotes the next mirror stream URL when a primary IPTV channel fails mid-playback. */
    fun failoverToNextBackup(videoId: String): String? {
        val ch = channelRegistry[videoId] ?: return null
        val list = backupStreams[videoId].orEmpty()
        if (list.isEmpty()) return null
        val curIdx = list.indexOf(ch.streamUrl)
        val nextUrl = if (curIdx + 1 < list.size) list[curIdx + 1] else return null
        channelRegistry[videoId] = ch.copy(streamUrl = nextUrl)
        return nextUrl
    }

    // ---- Stream health + prewarm (buffering) ---------------------------------

    /** Last-known reachability of a stream URL. True = HEAD/GET succeeded recently. */
    private val streamHealth = ConcurrentHashMap<String, Boolean>()

    /** Millis after which a cached health result is considered stale. */
    private const val STREAM_HEALTH_TTL_MS = 60_000L
    private val streamHealthTs = ConcurrentHashMap<String, Long>()

    /**
     * Probes [videoId]'s stream URL with a lightweight HTTP GET to see whether
     * the origin is reachable *before* the player tries to open it. Results are
     * cached for [STREAM_HEALTH_TTL_MS] so repeated probes don't hammer the
     * origin. Returns null when the stream hasn't been probed yet.
     */
    suspend fun probeStreamHealth(videoId: String): Boolean? {
        val url = streamUrlFor(videoId) ?: return null
        val now = System.currentTimeMillis()
        val cached = streamHealth[url]
        val ts = streamHealthTs[url] ?: 0L
        if (cached != null && now - ts < STREAM_HEALTH_TTL_MS) return cached
        val healthy = runCatching {
            val req = Request.Builder()
                .url(url)
                .method("GET", null)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0.0.0 Mobile Safari/537.36")
                .header("Range", "bytes=0-65535")
                .build()
            client.newCall(req).execute().use { res ->
                res.code in 200..299 || res.code in 300..399 || res.code == 416
            }
        }.getOrDefault(false)
        streamHealth[url] = healthy
        streamHealthTs[url] = now
        return healthy
    }

    /**
     * Warms up the TCP/TLS connection to [videoId]'s stream URL by opening a
     * ranged GET and reading the first 64 KiB. This primes origin keepalive and
     * any CDN edge cache so the player's first read lands on a warm connection
     * instead of a cold handshake. Safe to call from the UI thread's coroutine
     * scope before [PlaybackService] prepares the player.
     */
    suspend fun prewarmStream(videoId: String) {
        val url = streamUrlFor(videoId) ?: return
        val headers = headersFor(videoId)
        runCatching<Unit> {
            val hb = okhttp3.Headers.Builder()
            headers.forEach { (k, v) -> hb.add(k, v) }
            val req = Request.Builder()
                .url(url)
                .get()
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0.0.0 Mobile Safari/537.36")
                .header("Range", "bytes=0-65535")
                .headers(hb.build())
                .build()
            client.newCall(req).execute().use { res ->
                res.body?.source()?.read(ByteArray(65536))
            }
        }
    }

    /**
     * Returns [videoId]'s stream URL after a health probe, preferring a backup
     * mirror when the primary is unhealthy. Returns null when no URL is known.
     */
    fun resolvedStreamUrlFor(videoId: String): String? {
        val ch = channelRegistry[videoId] ?: return null
        val url = ch.streamUrl
        val healthy = streamHealth[url]
        if (healthy == false) {
            val backups = backupStreams[videoId].orEmpty()
            for (b in backups) {
                if (streamHealth[b] != false) return b
            }
        }
        return url
    }

    /**
     * Quality tiers for IPTV streams. Used for adaptive quality switching.
     */
    enum class IptvQuality {
        AUTO("Auto (Best Available)", 0),
        _4K("4K / 2160p", 2160),
        _1080P("1080p / FHD", 1080),
        _720P("720p / HD", 720),
        _480P("480p / SD", 480),
        _360P("360p / Low", 360),
        AUDIO_ONLY("Audio Only", 0);

        val displayName: String
        val maxHeight: Int
        constructor(displayName: String, maxHeight: Int) {
            this.displayName = displayName
            this.maxHeight = maxHeight
        }
    }

    @Volatile var preferredIptvQuality: IptvQuality = IptvQuality.AUTO

    fun getQualityVariant(channelId: String): String? {
        val ch = channelRegistry[channelId] ?: return null
        if (preferredIptvQuality == IptvQuality.AUTO) return ch.streamUrl
        
        val urls = listOf(ch.streamUrl) + backupStreamsFor(channelId)
        val targetHeight = preferredIptvQuality.maxHeight
        
        if (targetHeight == 0) return urls.firstOrNull()
        
        return urls.firstOrNull { url ->
            val lc = url.lowercase()
            when (preferredIptvQuality) {
                IptvQuality._4K -> "2160" in lc || "4k" in lc || "2160p" in lc
                IptvQuality._1080P -> "1080" in lc || "fhd" in lc || "1080p" in lc
                IptvQuality._720P -> "720" in lc || "hd" in lc || "720p" in lc
                IptvQuality._480P -> "480" in lc || "sd" in lc || "480p" in lc
                IptvQuality._360P -> "360" in lc || "low" in lc || "360p" in lc
                IptvQuality.AUDIO_ONLY -> "audio" in lc || "aac" in lc || "mp3" in lc || lc.endsWith(".ts") || lc.endsWith(".m3u8")
                else -> true
            }
        } ?: urls.firstOrNull()
    }

    /**
     * Featured Indian & Global TV boxes shown on the main Live TV tab,
     * plus dynamic "All World Languages", "All Countries", and "All Categories"
     * explorers backed by `index.language.m3u`, `index.country.m3u`, and `index.category.m3u`.
     */
    val IPTV_CATEGORIES = listOf(
        // Indian Languages (exact iptv-org ISO 639-2/B codes + language index)
        Triple("Tamil TV", "https://iptv-org.github.io/iptv/languages/tam.m3u", "#2AF598"),
        Triple("Telugu TV", "https://iptv-org.github.io/iptv/languages/tel.m3u", "#FF5E7E"),
        Triple("Malayalam TV", "https://iptv-org.github.io/iptv/languages/mal.m3u", "#A855F7"),
        Triple("Kannada TV", "https://iptv-org.github.io/iptv/languages/kan.m3u", "#10B981"),
        Triple("Hindi TV", "https://iptv-org.github.io/iptv/languages/hin.m3u", "#38BDF8"),
        Triple("English TV", "https://iptv-org.github.io/iptv/languages/eng.m3u", "#8B5CF6"),
        Triple("Bengali TV", "https://iptv-org.github.io/iptv/languages/ben.m3u", "#FFB86C"),
        Triple("Punjabi TV", "https://iptv-org.github.io/iptv/languages/pan.m3u", "#F59E0B"),
        Triple("Marathi TV", "https://iptv-org.github.io/iptv/languages/mar.m3u", "#14B8A6"),
        Triple("Gujarati TV", "https://iptv-org.github.io/iptv/languages/guj.m3u", "#EC4899"),
        Triple("Odia TV", "https://iptv-org.github.io/iptv/languages/ori.m3u", "#F43F5E"),
        Triple("Assamese TV", "https://iptv-org.github.io/iptv/languages/asm.m3u", "#0EA5E9"),
        Triple("Urdu TV", "https://iptv-org.github.io/iptv/languages/urd.m3u", "#0284C7"),
        Triple("Tulu & Regional", "index_lang:Tulu", "#2AF598"),
        // Countries & Regions (India, SE Asia, Americas, Africa, Europe)
        Triple("India TV", "https://iptv-org.github.io/iptv/countries/in.m3u", "#FFB86C"),
        Triple("Free-TV India", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_india.m3u8", "#2AF598"),
        Triple("Malaysia TV", "https://iptv-org.github.io/iptv/countries/my.m3u", "#0D9488"),
        Triple("Indonesia TV", "https://iptv-org.github.io/iptv/countries/id.m3u", "#E11D48"),
        Triple("Singapore TV", "https://iptv-org.github.io/iptv/countries/sg.m3u", "#F43F5E"),
        Triple("Sri Lanka TV", "https://iptv-org.github.io/iptv/countries/lk.m3u", "#D97706"),
        Triple("USA TV", "https://iptv-org.github.io/iptv/countries/us.m3u", "#2563EB"),
        Triple("UK TV", "https://iptv-org.github.io/iptv/countries/uk.m3u", "#1D4ED8"),
        Triple("Canada TV", "https://iptv-org.github.io/iptv/countries/ca.m3u", "#DC2626"),
        Triple("Australia TV", "https://iptv-org.github.io/iptv/countries/au.m3u", "#10B981"),
        Triple("UAE TV", "https://iptv-org.github.io/iptv/countries/ae.m3u", "#0EA5E9"),
        Triple("Americas TV", "https://iptv-org.github.io/iptv/regions/amer.m3u", "#10B981"),
        Triple("Africa TV", "https://iptv-org.github.io/iptv/regions/afr.m3u", "#F59E0B"),
        Triple("Europe TV", "https://iptv-org.github.io/iptv/regions/eur.m3u", "#3B82F6"),
        Triple("Asia Region TV", "https://iptv-org.github.io/iptv/regions/asia.m3u", "#F43F5E"),
        Triple("Oceania TV", "https://iptv-org.github.io/iptv/regions/oce.m3u", "#0EA5E9"),
        Triple("Middle East TV", "https://iptv-org.github.io/iptv/regions/mena.m3u", "#D97706"),
        Triple("All Countries", "index_all_countries", "#0EA5E9"),
        Triple("All Languages", "index_all_languages", "#38BDF8"),
        // Categories
        Triple("World Live TV", "cricfy_live", "#C9A227"),
        Triple("Sports Live TV", "https://raw.githubusercontent.com/sm-monirulislam/Upcoming-and-Live-Sports-Data/main/Sports_data.m3u", "#B0764F"),
        Triple("Sports", "https://iptv-org.github.io/iptv/categories/sports.m3u", "#10B981"),
        Triple("Movies", "https://iptv-org.github.io/iptv/categories/movies.m3u", "#F43F5E"),
        Triple("News", "https://iptv-org.github.io/iptv/categories/news.m3u", "#0EA5E9"),
        Triple("Music TV", "https://iptv-org.github.io/iptv/categories/music.m3u", "#FF5E7E"),
        Triple("Entertainment", "https://iptv-org.github.io/iptv/categories/entertainment.m3u", "#EC4899"),
        Triple("Kids", "https://iptv-org.github.io/iptv/categories/kids.m3u", "#F59E0B"),
        Triple("Documentary", "https://iptv-org.github.io/iptv/categories/documentary.m3u", "#14B8A6"),
        Triple("Animation", "https://iptv-org.github.io/iptv/categories/animation.m3u", "#A855F7"),
        Triple("Comedy", "https://iptv-org.github.io/iptv/categories/comedy.m3u", "#F59E0B"),
        Triple("Cooking", "https://iptv-org.github.io/iptv/categories/cooking.m3u", "#F97316"),
        Triple("Culture", "https://iptv-org.github.io/iptv/categories/culture.m3u", "#14B8A6"),
        Triple("Education", "https://iptv-org.github.io/iptv/categories/education.m3u", "#0EA5E9"),
        Triple("Family", "https://iptv-org.github.io/iptv/categories/family.m3u", "#EC4899"),
        Triple("General", "https://iptv-org.github.io/iptv/categories/general.m3u", "#6B7280"),
        Triple("Lifestyle", "https://iptv-org.github.io/iptv/categories/lifestyle.m3u", "#F43F5E"),
        Triple("Religious", "https://iptv-org.github.io/iptv/categories/religious.m3u", "#8B5CF6"),
        Triple("Science", "https://iptv-org.github.io/iptv/categories/science.m3u", "#0891B2"),
        Triple("Series", "https://iptv-org.github.io/iptv/categories/series.m3u", "#7C3AED"),
        Triple("Shopping", "https://iptv-org.github.io/iptv/categories/shop.m3u", "#F59E0B"),
        Triple("Travel", "https://iptv-org.github.io/iptv/categories/travel.m3u", "#0EA5E9"),
        Triple("Weather", "https://iptv-org.github.io/iptv/categories/weather.m3u", "#0284C7"),
        // Major World Languages
        Triple("Arabic TV", "https://iptv-org.github.io/iptv/languages/ara.m3u", "#0EA5E9"),
        Triple("Spanish TV", "https://iptv-org.github.io/iptv/languages/spa.m3u", "#F43F5E"),
        Triple("Chinese TV", "https://iptv-org.github.io/iptv/languages/zho.m3u", "#EF4444"),
        Triple("Japanese TV", "https://iptv-org.github.io/iptv/languages/jpn.m3u", "#EC4899"),
        Triple("Korean TV", "https://iptv-org.github.io/iptv/languages/kor.m3u", "#6366F1"),
        Triple("French TV", "https://iptv-org.github.io/iptv/languages/fra.m3u", "#3B82F6"),
        Triple("German TV", "https://iptv-org.github.io/iptv/languages/deu.m3u", "#EAB308"),
        Triple("Russian TV", "https://iptv-org.github.io/iptv/languages/rus.m3u", "#0284C7"),
        Triple("Turkish TV", "https://iptv-org.github.io/iptv/languages/tur.m3u", "#DC2626"),
        Triple("Thai TV", "https://iptv-org.github.io/iptv/languages/tha.m3u", "#7C3AED"),
        Triple("Portuguese TV", "https://iptv-org.github.io/iptv/languages/por.m3u", "#0D9488"),
        Triple("Italian TV", "https://iptv-org.github.io/iptv/languages/ita.m3u", "#0EA5E9"),
        Triple("Dutch TV", "https://iptv-org.github.io/iptv/languages/nld.m3u", "#10B981"),
        Triple("Polish TV", "https://iptv-org.github.io/iptv/languages/pol.m3u", "#DC2626"),
        Triple("Vietnamese TV", "https://iptv-org.github.io/iptv/languages/vie.m3u", "#DC2626"),
        Triple("Free-TV World", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8", "#8B5CF6"),
        Triple("Global Mix IPTV", "https://raw.githubusercontent.com/aniksarakash/IPTV/main/NONBDIX_IPTV.m3u", "#0EA5E9"),
        // Romaxa55 World IPTV
        Triple("Romaxa55 World", "https://romaxa55.github.io/world_ip_tv/output/index.m3u", "#F43F5E"),
        // Pluto TV
        Triple("Pluto TV", "https://raw.githubusercontent.com/iptv-org/iptv/master/streams/pluto.m3u", "#FF6B35"),
        // Samsung TV Plus
        Triple("Samsung TV Plus", "https://raw.githubusercontent.com/iptv-org/iptv/master/streams/samsung.m3u", "#1428A0"),
        // Plex M3U (public Plex channels)
        Triple("Plex Live TV", "https://raw.githubusercontent.com/iptv-org/iptv/master/streams/plex.m3u", "#E5A00D"),
        // Additional country-specific Free-TV playlists
        Triple("Free-TV USA", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_usa.m3u8", "#2563EB"),
        Triple("Free-TV UK", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_uk.m3u8", "#1D4ED8"),
        Triple("Free-TV Canada", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_canada.m3u8", "#DC2626"),
        Triple("Free-TV Australia", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_australia.m3u8", "#10B981"),
        Triple("Free-TV Germany", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_germany.m3u8", "#EAB308"),
        Triple("Free-TV France", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_france.m3u8", "#3B82F6"),
        // Remaining categories from the iptv-org category index
        Triple("Auto TV", "https://iptv-org.github.io/iptv/categories/auto.m3u", "#64748B"),
        Triple("Business TV", "https://iptv-org.github.io/iptv/categories/business.m3u", "#2563EB"),
        Triple("Classic TV", "https://iptv-org.github.io/iptv/categories/classic.m3u", "#92400E"),
        Triple("Legislative TV", "https://iptv-org.github.io/iptv/categories/legislative.m3u", "#475569"),
        Triple("Outdoor TV", "https://iptv-org.github.io/iptv/categories/outdoor.m3u", "#65A30D"),
        Triple("Relax TV", "https://iptv-org.github.io/iptv/categories/relax.m3u", "#06B6D4"),
        Triple("Shop TV", "https://iptv-org.github.io/iptv/categories/shop.m3u", "#DB2777"),
        Triple("Uncategorized TV", "https://iptv-org.github.io/iptv/categories/undefined.m3u", "#6B7280"),
        // Every major country playlist (full code catalog below)
        Triple("Pakistan TV", "https://iptv-org.github.io/iptv/countries/pk.m3u", "#059669"),
        Triple("Bangladesh TV", "https://iptv-org.github.io/iptv/countries/bd.m3u", "#DC2626"),
        Triple("Nepal TV", "https://iptv-org.github.io/iptv/countries/np.m3u", "#2563EB"),
        Triple("Saudi Arabia TV", "https://iptv-org.github.io/iptv/countries/sa.m3u", "#059669"),
        Triple("Qatar TV", "https://iptv-org.github.io/iptv/countries/qa.m3u", "#7C2D12"),
        Triple("Kuwait TV", "https://iptv-org.github.io/iptv/countries/kw.m3u", "#0EA5E9"),
        Triple("Oman TV", "https://iptv-org.github.io/iptv/countries/om.m3u", "#DC2626"),
        Triple("Bahrain TV", "https://iptv-org.github.io/iptv/countries/bh.m3u", "#DB2777"),
        Triple("Germany Country TV", "https://iptv-org.github.io/iptv/countries/de.m3u", "#CA8A04"),
        Triple("France Country TV", "https://iptv-org.github.io/iptv/countries/fr.m3u", "#2563EB"),
        Triple("Spain TV", "https://iptv-org.github.io/iptv/countries/es.m3u", "#F59E0B"),
        Triple("Italy TV", "https://iptv-org.github.io/iptv/countries/it.m3u", "#059669"),
        Triple("Netherlands Country TV", "https://iptv-org.github.io/iptv/countries/nl.m3u", "#F97316"),
        Triple("Sweden TV", "https://iptv-org.github.io/iptv/countries/se.m3u", "#0284C7"),
        Triple("Norway TV", "https://iptv-org.github.io/iptv/countries/no.m3u", "#EF4444"),
        Triple("Switzerland TV", "https://iptv-org.github.io/iptv/countries/ch.m3u", "#DC2626"),
        Triple("Russia TV", "https://iptv-org.github.io/iptv/countries/ru.m3u", "#2563EB"),
        Triple("Turkey Country TV", "https://iptv-org.github.io/iptv/countries/tr.m3u", "#DC2626"),
        Triple("Japan Country TV", "https://iptv-org.github.io/iptv/countries/jp.m3u", "#DB2777"),
        Triple("Korea TV", "https://iptv-org.github.io/iptv/countries/kr.m3u", "#3B82F6"),
        Triple("China TV", "https://iptv-org.github.io/iptv/countries/cn.m3u", "#EF4444"),
        Triple("Hong Kong TV", "https://iptv-org.github.io/iptv/countries/hk.m3u", "#EC4899"),
        Triple("Taiwan TV", "https://iptv-org.github.io/iptv/countries/tw.m3u", "#0EA5E9"),
        Triple("Thailand Country TV", "https://iptv-org.github.io/iptv/countries/th.m3u", "#7C3AED"),
        Triple("Vietnam TV", "https://iptv-org.github.io/iptv/countries/vn.m3u", "#DC2626"),
        Triple("Philippines TV", "https://iptv-org.github.io/iptv/countries/ph.m3u", "#0284C7"),
        Triple("Brazil TV", "https://iptv-org.github.io/iptv/countries/br.m3u", "#059669"),
        Triple("Mexico TV", "https://iptv-org.github.io/iptv/countries/mx.m3u", "#059669"),
        Triple("Argentina TV", "https://iptv-org.github.io/iptv/countries/ar.m3u", "#38BDF8"),
        Triple("South Africa TV", "https://iptv-org.github.io/iptv/countries/za.m3u", "#059669"),
        Triple("Nigeria TV", "https://iptv-org.github.io/iptv/countries/ng.m3u", "#059669"),
        Triple("Egypt TV", "https://iptv-org.github.io/iptv/countries/eg.m3u", "#DC2626"),
        Triple("New Zealand TV", "https://iptv-org.github.io/iptv/countries/nz.m3u", "#0EA5E9"),
        Triple("Afghanistan TV", "https://iptv-org.github.io/iptv/countries/af.m3u", "#78716C"),
        Triple("Algeria TV", "https://iptv-org.github.io/iptv/countries/dz.m3u", "#059669"),
        Triple("Kazakhstan TV", "https://iptv-org.github.io/iptv/countries/kz.m3u", "#0891B2"),
        Triple("Kenya TV", "https://iptv-org.github.io/iptv/countries/ke.m3u", "#DC2626"),
        Triple("Ukraine TV", "https://iptv-org.github.io/iptv/countries/ua.m3u", "#2563EB"),
        Triple("Poland Country TV", "https://iptv-org.github.io/iptv/countries/pl.m3u", "#DC2626"),
        Triple("Greece TV", "https://iptv-org.github.io/iptv/countries/gr.m3u", "#0284C7"),
        Triple("Ireland TV", "https://iptv-org.github.io/iptv/countries/ie.m3u", "#059669"),
        // Remaining world languages (full code catalog below)
        Triple("Afrikaans TV", "https://iptv-org.github.io/iptv/languages/afr.m3u", "#F59E0B"),
        Triple("Amharic TV", "https://iptv-org.github.io/iptv/languages/amh.m3u", "#059669"),
        Triple("Azerbaijani TV", "https://iptv-org.github.io/iptv/languages/aze.m3u", "#0284C7"),
        Triple("Belarusian TV", "https://iptv-org.github.io/iptv/languages/bel.m3u", "#DC2626"),
        Triple("Bosnian TV", "https://iptv-org.github.io/iptv/languages/bos.m3u", "#2563EB"),
        Triple("Bulgarian TV", "https://iptv-org.github.io/iptv/languages/bul.m3u", "#059669"),
        Triple("Catalan TV", "https://iptv-org.github.io/iptv/languages/cat.m3u", "#F59E0B"),
        Triple("Czech TV", "https://iptv-org.github.io/iptv/languages/ces.m3u", "#2563EB"),
        Triple("Danish TV", "https://iptv-org.github.io/iptv/languages/dan.m3u", "#DC2626"),
        Triple("Greek TV", "https://iptv-org.github.io/iptv/languages/ell.m3u", "#0284C7"),
        Triple("Estonian TV", "https://iptv-org.github.io/iptv/languages/est.m3u", "#3B82F6"),
        Triple("Persian TV", "https://iptv-org.github.io/iptv/languages/fas.m3u", "#059669"),
        Triple("Finnish TV", "https://iptv-org.github.io/iptv/languages/fin.m3u", "#38BDF8"),
        Triple("Hebrew TV", "https://iptv-org.github.io/iptv/languages/heb.m3u", "#2563EB"),
        Triple("Armenian TV", "https://iptv-org.github.io/iptv/languages/hye.m3u", "#F97316"),
        Triple("Hungarian TV", "https://iptv-org.github.io/iptv/languages/hun.m3u", "#059669"),
        Triple("Icelandic TV", "https://iptv-org.github.io/iptv/languages/isl.m3u", "#0284C7"),
        Triple("Georgian TV", "https://iptv-org.github.io/iptv/languages/kat.m3u", "#DC2626"),
        Triple("Kazakh TV", "https://iptv-org.github.io/iptv/languages/kaz.m3u", "#0891B2"),
        Triple("Khmer TV", "https://iptv-org.github.io/iptv/languages/khm.m3u", "#2563EB"),
        Triple("Kurdish TV", "https://iptv-org.github.io/iptv/languages/kur.m3u", "#F59E0B"),
        Triple("Lao TV", "https://iptv-org.github.io/iptv/languages/lao.m3u", "#DC2626"),
        Triple("Latvian TV", "https://iptv-org.github.io/iptv/languages/lav.m3u", "#7F1D1D"),
        Triple("Lithuanian TV", "https://iptv-org.github.io/iptv/languages/lit.m3u", "#F59E0B"),
        Triple("Macedonian TV", "https://iptv-org.github.io/iptv/languages/mkd.m3u", "#DC2626"),
        Triple("Mongolian TV", "https://iptv-org.github.io/iptv/languages/mon.m3u", "#0284C7"),
        Triple("Burmese TV", "https://iptv-org.github.io/iptv/languages/mya.m3u", "#F59E0B"),
        Triple("Norwegian TV", "https://iptv-org.github.io/iptv/languages/nor.m3u", "#EF4444"),
        Triple("Pashto TV", "https://iptv-org.github.io/iptv/languages/pus.m3u", "#059669"),
        Triple("Romanian TV", "https://iptv-org.github.io/iptv/languages/ron.m3u", "#2563EB"),
        Triple("Slovak TV", "https://iptv-org.github.io/iptv/languages/slk.m3u", "#38BDF8"),
        Triple("Slovenian TV", "https://iptv-org.github.io/iptv/languages/slv.m3u", "#059669"),
        Triple("Somali TV", "https://iptv-org.github.io/iptv/languages/som.m3u", "#0284C7"),
        Triple("Albanian TV", "https://iptv-org.github.io/iptv/languages/sqi.m3u", "#DC2626"),
        Triple("Serbian TV", "https://iptv-org.github.io/iptv/languages/srp.m3u", "#EF4444"),
        Triple("Swahili TV", "https://iptv-org.github.io/iptv/languages/swa.m3u", "#059669"),
        Triple("Swedish TV", "https://iptv-org.github.io/iptv/languages/swe.m3u", "#0284C7"),
        Triple("Tagalog TV", "https://iptv-org.github.io/iptv/languages/tgl.m3u", "#F59E0B"),
        Triple("Ukrainian TV", "https://iptv-org.github.io/iptv/languages/ukr.m3u", "#2563EB"),
        Triple("Uzbek TV", "https://iptv-org.github.io/iptv/languages/uzb.m3u", "#0891B2"),
        Triple("Indonesian TV", "https://iptv-org.github.io/iptv/languages/ind.m3u", "#DC2626"),
        Triple("Malay TV", "https://iptv-org.github.io/iptv/languages/msa.m3u", "#F59E0B"),
        Triple("Sinhala TV", "https://iptv-org.github.io/iptv/languages/sin.m3u", "#7C2D12"),
        Triple("Nepali TV", "https://iptv-org.github.io/iptv/languages/nep.m3u", "#2563EB"),
        // State / province explorers (every subdivision playlist, fetched per state)
        Triple("India States TV", "subdiv_in", "#FF9933"),
        Triple("USA States TV", "subdiv_us", "#2563EB"),
        Triple("Canada Provinces TV", "subdiv_ca", "#DC2626"),
        Triple("UK Nations TV", "https://iptv-org.github.io/iptv/countries/uk.m3u", "#1D4ED8"),
        // Extra community playlists
        Triple("Shovo IPTV", "https://shovo127.github.io/IPTV-By-Shovo/index.m3u", "#059669"),
    )

    /**
     * Language-first TV box grid. The owner asked for channels classified by
     * language only (not by country), so the home TV grid surfaces the Cricfy
     * live entry, the all-languages index, and every iptv-org language playlist
     * (plus the regional `index_lang:` explorers). The full [IPTV_CATEGORIES]
     * catalogue — countries, genres, community lists — stays available to
     * search and to the loader; it is simply not shown as country boxes.
     */
    val TV_LANGUAGE_BOXES: List<Triple<String, String, String>> = buildList {
        IPTV_CATEGORIES.firstOrNull { it.second == "cricfy_live" }?.let(::add)
        IPTV_CATEGORIES.firstOrNull { it.second == "index_all_languages" }?.let(::add)
        addAll(
            IPTV_CATEGORIES.filter { (_, url, _) ->
                url.contains("/languages/") || url.startsWith("index_lang")
            },
        )
    }.distinctBy { it.first }

    /**
     * The complete iptv-org playlist catalog this build knows about. Every
     * country, language and category code below maps to a live playlist at
     * `https://iptv-org.github.io/iptv/{countries,languages,categories}/<code>.m3u`;
     * the featured boxes above are the popular subset. Tapping "All Countries"
     * / "All Languages" loads the grouped index files, which carry the same
     * channels grouped in one fetch.
     */
    val COUNTRY_CODES = listOf(
        "af", "al", "dz", "ao", "am", "at", "az", "by", "be", "bo", "ba", "bg", "kh", "cm", "ca", "cl", "cn", "co", "cr", "hr", "cu", "cy", "cz", "dk", "do", "ec", "eg", "sv", "ee", "et", "fi", "fr", "ge", "de", "gh", "gr", "gt", "hn", "hk", "hu", "is", "in", "id", "iq", "ie", "il", "it", "jm", "jp", "jo", "kz", "ke", "kw", "lv", "lb", "ly", "lt", "lu", "mk", "mv", "mt", "md", "mn", "me", "ma", "mm", "my", "np", "nl", "nz", "ni", "ng", "no", "om", "pk", "pa", "py", "pe", "ph", "pl", "pt", "pr", "qa", "ro", "ru", "sa", "sg", "sk", "si", "so", "za", "kr", "lk", "sd", "sy", "tw", "tz", "th", "tn", "tr", "ug", "ua", "ae", "uk", "us", "uy", "uz", "ve", "vn", "ye", "zw", "bd", "bh", "br", "ch", "es", "mx", "ar", "au", "se",
    )

    val LANGUAGE_CODES = listOf(
        "afr", "amh", "ara", "asm", "aze", "bel", "ben", "bos", "bul", "cat", "ces", "dan", "deu", "ell", "eng", "est", "eus", "fas", "fin", "fra", "guj", "heb", "hin", "hun", "hye", "ind", "isl", "ita", "jpn", "kan", "kat", "kaz", "khm", "kor", "kur", "lao", "lav", "lit", "mal", "mar", "mkd", "mon", "msa", "mya", "nep", "nld", "nor", "ori", "pan", "pol", "por", "pus", "ron", "rus", "sin", "slk", "slv", "som", "spa", "sqi", "srp", "swa", "swe", "tam", "tcy", "tel", "tgl", "tha", "tur", "ukr", "urd", "uzb", "vie", "zho",
    )

    val CATEGORY_CODES = listOf(
        "animation", "auto", "business", "classic", "comedy", "cooking", "culture", "documentary", "education", "entertainment", "family", "general", "kids", "legislative", "lifestyle", "movies", "music", "news", "outdoor", "relax", "religious", "science", "series", "shop", "sports", "travel", "undefined", "weather",
    )

    /** Indian subdivision playlists: code (in-<code>) to state name. */
    val SUBDIVISIONS_IN = listOf(
        "tn" to "Tamil Nadu", "kl" to "Kerala", "ap" to "Andhra Pradesh", "tg" to "Telangana",
        "ka" to "Karnataka", "mh" to "Maharashtra", "wb" to "West Bengal", "gj" to "Gujarat",
        "pb" to "Punjab", "dl" to "Delhi", "rj" to "Rajasthan", "mp" to "Madhya Pradesh",
        "br" to "Bihar", "or" to "Odisha", "as" to "Assam", "py" to "Puducherry",
        "ch" to "Chandigarh", "jk" to "Jammu & Kashmir", "uk" to "Uttarakhand", "hp" to "Himachal Pradesh",
        "ct" to "Chhattisgarh", "jh" to "Jharkhand", "ga" to "Goa", "mn" to "Manipur",
        "ml" to "Meghalaya", "nl" to "Nagaland", "tr" to "Tripura", "mz" to "Mizoram",
        "ar" to "Arunachal Pradesh", "sk" to "Sikkim", "ld" to "Ladakh",
        "an" to "Andaman & Nicobar", "dn" to "Dadra & Nagar Haveli",
    )

    /** US subdivision playlists: code (us-<code>) to state name. */
    val SUBDIVISIONS_US = listOf(
        "ca" to "California", "ny" to "New York", "tx" to "Texas", "fl" to "Florida",
        "il" to "Illinois", "pa" to "Pennsylvania", "oh" to "Ohio", "ga" to "Georgia",
        "mi" to "Michigan", "nc" to "North Carolina", "nj" to "New Jersey", "va" to "Virginia",
        "wa" to "Washington", "az" to "Arizona", "ma" to "Massachusetts", "co" to "Colorado",
        "tn" to "Tennessee", "in" to "Indiana", "mo" to "Missouri", "md" to "Maryland",
        "wi" to "Wisconsin", "mn" to "Minnesota", "al" to "Alabama", "sc" to "South Carolina",
        "la" to "Louisiana", "ky" to "Kentucky", "or" to "Oregon", "ok" to "Oklahoma",
        "ct" to "Connecticut", "ut" to "Utah", "ia" to "Iowa", "ar" to "Arkansas",
        "ms" to "Mississippi", "ks" to "Kansas", "nm" to "New Mexico", "ne" to "Nebraska",
        "id" to "Idaho", "hi" to "Hawaii", "nh" to "New Hampshire", "me" to "Maine",
        "ri" to "Rhode Island", "mt" to "Montana", "de" to "Delaware", "sd" to "South Dakota",
        "nd" to "North Dakota", "ak" to "Alaska", "vt" to "Vermont", "wy" to "Wyoming",
        "dc" to "District of Columbia", "pr" to "Puerto Rico", "nv" to "Nevada",
    )

    val SUBDIVISIONS_CA = listOf(
        "on" to "Ontario", "qc" to "Quebec", "bc" to "British Columbia",
    )

    fun countryPlaylistUrl(code: String): String =
        "https://iptv-org.github.io/iptv/countries/${code.lowercase()}.m3u"

    fun languagePlaylistUrl(code: String): String =
        "https://iptv-org.github.io/iptv/languages/${code.lowercase()}.m3u"

    fun categoryPlaylistUrl(code: String): String =
        "https://iptv-org.github.io/iptv/categories/${code.lowercase()}.m3u"

    /**
     * Loads every subdivision playlist for [prefix] (`in`, `us`, `ca`) in
     * parallel and shelves them by state/province. Dead subdivisions simply
     * produce no shelf.
     */
    private suspend fun loadSubdivisionShelves(
        prefix: String,
        subdivisions: List<Pair<String, String>>,
    ): List<HomeShelf> = coroutineScope {
        subdivisions.map { (code, name) ->
            async {
                val channels = fetchM3u(
                    "https://iptv-org.github.io/iptv/subdivisions/$prefix-$code.m3u",
                    "$name TV",
                    limit = 400,
                )
                if (channels.isEmpty()) null
                else HomeShelf(title = "$name TV (${channels.size})", items = channels.take(40).map(::toShelfItem))
            }
        }.awaitAll().filterNotNull().sortedByDescending { it.items.size }
    }

    /**
     * Drops channels whose stream does not answer (dead links are the norm in
     * public playlists). Probes run concurrently (16 at a time, 6s timeout,
     * range request so full streams are never downloaded). Anything that
     * answers 2xx/206 stays; callers fall back to the unprobed list if the
     * probe itself finds nothing (e.g. offline).
     */
    private suspend fun probeAlive(channels: List<IptvChannel>): List<IptvChannel> = coroutineScope {
        val gate = Semaphore(16)
        channels.map { ch ->
            async {
                gate.withPermit {
                    val alive = runCatching {
                        val req = Request.Builder()
                            .url(ch.streamUrl)
                            .header("Range", "bytes=0-2048")
                            .header("User-Agent", "Mozilla/5.0")
                            .get()
                            .build()
                        val call = Http.client.newCall(req)
                        call.timeout().timeout(6, TimeUnit.SECONDS)
                        call.execute().use { res -> res.code in 200..299 }
                    }.getOrDefault(false)
                    if (alive) ch else null
                }
            }
        }.awaitAll().filterNotNull()
    }

    suspend fun loadIptvCategory(label: String, m3uUrl: String): List<HomeShelf> = withContext(Dispatchers.IO) {
        when {
            m3uUrl == "cricfy_live" -> return@withContext CricfyClient.loadCricfyShelves()
            m3uUrl == "subdiv_in" -> return@withContext loadSubdivisionShelves("in", SUBDIVISIONS_IN)
            m3uUrl == "subdiv_us" -> return@withContext loadSubdivisionShelves("us", SUBDIVISIONS_US)
            m3uUrl == "subdiv_ca" -> return@withContext loadSubdivisionShelves("ca", SUBDIVISIONS_CA)
            m3uUrl == "index_all_languages" -> {
                val map = loadGroupedIndex("https://iptv-org.github.io/iptv/index.language.m3u", cachedLanguageGroups)
                    .also { cachedLanguageGroups = it }
                return@withContext map.entries
                    .sortedByDescending { it.value.size }
                    .take(40)
                    .map { (lang, list) ->
                        HomeShelf(title = "$lang (${list.size})", items = list.take(30).map(::toShelfItem))
                    }
            }
            m3uUrl == "index_all_countries" -> {
                val map = loadGroupedIndex("https://iptv-org.github.io/iptv/index.country.m3u", cachedCountryGroups)
                    .also { cachedCountryGroups = it }
                return@withContext map.entries
                    .sortedByDescending { it.value.size }
                    .take(50)
                    .map { (country, list) ->
                        HomeShelf(title = "$country (${list.size})", items = list.take(30).map(::toShelfItem))
                    }
            }
            m3uUrl.startsWith("index_lang:") -> {
                val targetLang = m3uUrl.removePrefix("index_lang:")
                val map = loadGroupedIndex("https://iptv-org.github.io/iptv/index.language.m3u", cachedLanguageGroups)
                    .also { cachedLanguageGroups = it }
                val matched = map.entries
                    .filter { (k, _) ->
                        k.contains(targetLang, ignoreCase = true) ||
                            k.equals("Kannada", ignoreCase = true) ||
                            k.equals("Konkani", ignoreCase = true)
                    }
                    .map { (k, list) -> HomeShelf(title = "$k TV", items = list.take(40).map(::toShelfItem)) }
                if (matched.isNotEmpty()) return@withContext matched
                return@withContext emptyList()
            }
        }

        val primary = fetchM3u(m3uUrl, label, limit = 1000)
        // If a specific regional language M3U has few or 0 items, also merge from index.language.m3u / Free-TV India
        val merged = buildList {
            addAll(primary)
            if (label.equals("Tamil TV", ignoreCase = true)) {
                val extraTamil = (fetchM3u("https://iptv-org.github.io/iptv/countries/in.m3u", "India", limit = 600) +
                    fetchM3u("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_india.m3u8", "India", limit = 200))
                    .filter { ch ->
                        val n = ch.name.lowercase()
                        "tamil" in n || "sun tv" in n || "sun news" in n || "sun music" in n || "ktv" in n ||
                            "vijay" in n || "kalaignar" in n || "jaya" in n || "polimer" in n || "puthiya" in n ||
                            "thanthi" in n || "news18 tamil" in n || "news7" in n || "zee tamil" in n ||
                            "colors tamil" in n || "isaiyaruvi" in n || "raj tv" in n || "sirippoli" in n ||
                            "makkal" in n || "vasanth" in n || "chithiram" in n || "adithya" in n ||
                            "murasu" in n || "seithigal" in n || "pepper" in n || "vendhar" in n || "7s" in n
                    }
                addAll(extraTamil)
            } else if (m3uUrl.contains("/languages/")) {
                val langName = label.removeSuffix(" TV").trim()
                val langMap = loadGroupedIndex("https://iptv-org.github.io/iptv/index.language.m3u", cachedLanguageGroups)
                    .also { cachedLanguageGroups = it }
                addAll(langMap.entries.firstOrNull { it.key.equals(langName, ignoreCase = true) }?.value.orEmpty())
            }
        }
            // Best variant first, then one entry per channel name — no repeated
            // boxes for the same channel at different qualities/sources.
            .sortedByDescending { ch ->
                val n = ch.name.lowercase()
                when {
                    "4k" in n || "2160" in n -> 4
                    "1080" in n || "fhd" in n -> 3
                    "720" in n || "hd" in n -> 2
                    else -> 1
                }
            }
            .distinctBy { it.streamUrl }

        // Keep every merged source's channels (owner: count must not drop),
        // then drop the ones whose streams do not answer on this network.
        val probed = probeAlive(merged)
        val effective = probed.ifEmpty { merged }

        if (effective.isEmpty()) emptyList()
        else {
            // One shelf per language box (owner): no sub-group repetition.
            listOf(HomeShelf(title = "$label (${effective.size} Channels)", items = effective.map(::toShelfItem)))
        }
    }

    suspend fun searchIptv(query: String): List<ShelfItem> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val langMap = loadGroupedIndex("https://iptv-org.github.io/iptv/index.language.m3u", cachedLanguageGroups)
            .also { cachedLanguageGroups = it }
        val fromIndex = langMap.values.asSequence().flatten()
            .filter { ch ->
                ch.name.contains(q, ignoreCase = true) || ch.group.contains(q, ignoreCase = true)
            }
        // Already-loaded channels (saved + Cricfy provider channels) search instantly too.
        val fromRegistry = channelRegistry.values.asSequence()
            .filter { ch ->
                ch.name.contains(q, ignoreCase = true) || ch.group.contains(q, ignoreCase = true)
            }
        (fromRegistry + fromIndex)
            .distinctBy { it.name }
            .take(50)
            .map(::toShelfItem)
            .toList()
    }

    suspend fun loadTvShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        val saved = getSavedIptvShelves()
        
        val sources = listOf(
            IptvSource("https://iptv-org.github.io/iptv/languages/tam.m3u", "Tamil Live TV", 60, "Tamil TV"),
            IptvSource("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_india.m3u8", "India Live TV (Free-TV)", 40, "India TV"),
            IptvSource("https://iptv-org.github.io/iptv/categories/music.m3u", "Live Music TV Channels", 40, "Music TV"),
            IptvSource("https://iptv-org.github.io/iptv/categories/sports.m3u", "Sports TV Channels", 40, "Sports TV"),
            IptvSource("https://iptv-org.github.io/iptv/categories/news.m3u", "News TV Channels", 40, "News TV"),
            IptvSource("https://iptv-org.github.io/iptv/categories/movies.m3u", "Movies TV Channels", 40, "Movies TV"),
            IptvSource("https://iptv-org.github.io/iptv/categories/kids.m3u", "Kids TV Channels", 40, "Kids TV"),
            IptvSource("https://iptv-org.github.io/iptv/categories/documentary.m3u", "Documentary TV Channels", 40, "Documentary TV"),
            IptvSource("https://iptv-org.github.io/iptv/categories/entertainment.m3u", "Entertainment TV Channels", 40, "Entertainment TV"),
            IptvSource("https://iptv-org.github.io/iptv/countries/us.m3u", "USA Live TV", 40, "USA TV"),
            IptvSource("https://iptv-org.github.io/iptv/countries/uk.m3u", "UK Live TV", 40, "UK TV"),
            IptvSource("https://iptv-org.github.io/iptv/countries/ca.m3u", "Canada Live TV", 40, "Canada TV"),
            IptvSource("https://iptv-org.github.io/iptv/countries/au.m3u", "Australia Live TV", 40, "Australia TV"),
            IptvSource("https://iptv-org.github.io/iptv/countries/ae.m3u", "UAE Live TV", 40, "UAE TV"),
            IptvSource("https://iptv-org.github.io/iptv/countries/my.m3u", "Malaysia Live TV", 40, "Malaysia TV"),
            IptvSource("https://iptv-org.github.io/iptv/countries/sg.m3u", "Singapore Live TV", 40, "Singapore TV"),
            IptvSource("https://iptv-org.github.io/iptv/countries/lk.m3u", "Sri Lanka Live TV", 40, "Sri Lanka TV"),
            IptvSource("https://iptv-org.github.io/iptv/countries/id.m3u", "Indonesia Live TV", 40, "Indonesia TV"),
            IptvSource("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8", "Free-TV World", 80, "Free-TV World"),
            IptvSource("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_usa.m3u8", "Free-TV USA", 50, "Free-TV USA"),
            IptvSource("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_uk.m3u8", "Free-TV UK", 50, "Free-TV UK"),
            IptvSource("https://romaxa55.github.io/world_ip_tv/output/index.m3u", "Romaxa55 World IPTV", 100, "Romaxa55 World"),
            IptvSource("https://shovo127.github.io/IPTV-By-Shovo/index.m3u", "Shovo IPTV", 80, "Shovo IPTV"),
            IptvSource("https://raw.githubusercontent.com/aniksarakash/IPTV/main/NONBDIX_IPTV.m3u", "Global Mix IPTV", 100, "Global Mix"),
            IptvSource("https://iptv-org.github.io/iptv/languages/hin.m3u", "Hindi Live TV", 50, "Hindi TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/tel.m3u", "Telugu Live TV", 50, "Telugu TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/mal.m3u", "Malayalam Live TV", 50, "Malayalam TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/kan.m3u", "Kannada Live TV", 50, "Kannada TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/ben.m3u", "Bengali Live TV", 50, "Bengali TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/mar.m3u", "Marathi Live TV", 50, "Marathi TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/guj.m3u", "Gujarati Live TV", 50, "Gujarati TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/pan.m3u", "Punjabi Live TV", 50, "Punjabi TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/eng.m3u", "English Live TV", 50, "English TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/ara.m3u", "Arabic Live TV", 50, "Arabic TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/spa.m3u", "Spanish Live TV", 50, "Spanish TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/zho.m3u", "Chinese Live TV", 50, "Chinese TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/jpn.m3u", "Japanese Live TV", 50, "Japanese TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/kor.m3u", "Korean Live TV", 50, "Korean TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/fra.m3u", "French Live TV", 50, "French TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/deu.m3u", "German Live TV", 50, "German TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/rus.m3u", "Russian Live TV", 50, "Russian TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/tur.m3u", "Turkish Live TV", 50, "Turkish TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/tha.m3u", "Thai Live TV", 50, "Thai TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/vie.m3u", "Vietnamese Live TV", 50, "Vietnamese TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/por.m3u", "Portuguese Live TV", 50, "Portuguese TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/ita.m3u", "Italian Live TV", 50, "Italian TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/nld.m3u", "Dutch Live TV", 50, "Dutch TV"),
            IptvSource("https://iptv-org.github.io/iptv/languages/pol.m3u", "Polish Live TV", 50, "Polish TV"),
            IptvSource("https://de1.api.radio-browser.info/m3u/stations", "Radio Browser TV Streams", 100, "Radio Browser TV"),
            IptvSource("https://de1.api.radio-browser.info/m3u/stations/bycountry/india", "Radio Browser India TV", 50, "Radio Browser India"),
            IptvSource("https://de1.api.radio-browser.info/m3u/stations/bylanguage/tamil", "Radio Browser Tamil TV", 50, "Radio Browser Tamil"),
        )

        coroutineScope {
            val deferredChannels: List<Deferred<List<IptvChannel>>> = sources.map { source ->
                async { fetchM3u(source.url, source.group, limit = source.limit) }
            }
            val cricfyDeferred = async {
                runCatching { CricfyClient.loadCricfyShelves() }.getOrDefault(emptyList())
            }

            val allChannels = deferredChannels.awaitAll()

            buildList {
                addAll(saved)
                sources.forEachIndexed { index, source ->
                    val channels = allChannels[index]
                    if (channels.isNotEmpty()) {
                        add(HomeShelf(title = "${source.title} (${channels.size})", items = channels.map(::toShelfItem)))
                    }
                }
                // World-language channels lead the TV tab; the live provider
                // catalogue shelves come after them.
                addAll(cricfyDeferred.await())
            }
        }
    }

    private data class IptvSource(
        val url: String,
        val title: String,
        val limit: Int,
        val group: String,
    )

    private fun loadGroupedIndex(url: String, existing: Map<String, List<IptvChannel>>?): Map<String, List<IptvChannel>> {
        if (existing != null && existing.isNotEmpty()) return existing
        val channels = fetchM3u(url, "World", limit = 12000)
        if (channels.isEmpty()) return emptyMap()
        val grouped = LinkedHashMap<String, MutableList<IptvChannel>>()
        for (ch in channels) {
            val groups = ch.group.split(';').map { it.trim() }.filter { it.isNotEmpty() }
            for (g in groups) {
                grouped.getOrPut(g) { mutableListOf() }.add(ch)
            }
        }
        return grouped
    }

    private fun fetchM3u(url: String, defaultGroup: String, limit: Int): List<IptvChannel> {
        playlistCache[url]?.let { cached ->
            if (cached.isNotEmpty()) return cached.take(limit)
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0.0.0 Mobile Safari/537.36")
            .get()
            .build()
        val body = runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return emptyList()

        val out = parseM3uBody(body, defaultGroup, limit)
        if (out.isNotEmpty()) playlistCache[url] = out
        return out
    }

    /**
     * Parses an M3U playlist body into channels and registers each one for
     * playback lookup. Beyond iptv-org/Free-TV entries this understands the
     * extras Cricfy-style provider playlists carry: `#EXTVLCOPT` referrer /
     * user-agent lines, `#EXTHTTP` JSON headers, `#KODIPROP` ClearKey license
     * lines, and `url|User-Agent=...&Referer=...` pipe parameters.
     */
    internal fun parseM3uBody(body: String, defaultGroup: String, limit: Int): List<IptvChannel> {
        val out = mutableListOf<IptvChannel>()
        var pendingName: String? = null
        var pendingLogo: String? = null
        var pendingTvgId: String = ""
        var pendingGroup: String = defaultGroup
        var pendingDrmLicense: String = ""
        val pendingHeaders = mutableMapOf<String, String>()

        fun decodeParam(value: String): String =
            runCatching { java.net.URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)

        for (rawLine in body.lineSequence()) {
            if (out.size >= limit) break
            val line = rawLine.trim()
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingHeaders.clear()
                pendingDrmLicense = ""
                pendingName = line.substringAfterLast(',').trim()
                pendingLogo = Regex("""tvg-logo="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                pendingTvgId = Regex("""tvg-id="([^"]+)"""").find(line)?.groupValues?.getOrNull(1) ?: ""
                pendingGroup = Regex("""group-title="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() }
                    ?: Regex("""tvg-language="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                        ?.takeIf { it.isNotBlank() }
                    ?: defaultGroup
                Regex("""http-referrer="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)?.let {
                    pendingHeaders["Referer"] = it
                }
                Regex("""http-user-agent="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)?.let {
                    pendingHeaders["User-Agent"] = it
                }
            } else if (line.startsWith("#EXTVLCOPT:", ignoreCase = true)) {
                val opt = line.substringAfter(':', "").trim()
                if (opt.startsWith("http-user-agent=", ignoreCase = true)) {
                    pendingHeaders["User-Agent"] = opt.substringAfter('=')
                } else if (opt.startsWith("http-referrer=", ignoreCase = true)) {
                    pendingHeaders["Referer"] = opt.substringAfter('=')
                }
            } else if (line.startsWith("#EXTHTTP:", ignoreCase = true)) {
                Regex(""""user-agent"\s*:\s*"([^"]+)"""").find(line)?.groupValues?.getOrNull(1)?.let {
                    pendingHeaders["User-Agent"] = it
                }
                Regex(""""referer"\s*:\s*"([^"]+)"""").find(line)?.groupValues?.getOrNull(1)?.let {
                    pendingHeaders["Referer"] = it
                }
                Regex(""""cookie"\s*:\s*"([^"]+)"""").find(line)?.groupValues?.getOrNull(1)?.let {
                    pendingHeaders["Cookie"] = it
                }
            } else if (line.startsWith("#KODIPROP:inputstream.adaptive.license_key=", ignoreCase = true)) {
                pendingDrmLicense = line.substringAfter('=', "").trim()
            } else if ((line.startsWith("https://") || line.startsWith("http://")) && !pendingName.isNullOrBlank()) {
                val streamUrl = line.substringBefore('|')
                if ('|' in line) {
                    line.substringAfter('|').split('&').forEach { param ->
                        val key = param.substringBefore('=').trim()
                        val value = decodeParam(param.substringAfter('=').trim())
                        if (key.isNotEmpty() && value.isNotEmpty()) {
                            when (key.lowercase()) {
                                "user-agent" -> pendingHeaders["User-Agent"] = value
                                "referer", "referrer" -> pendingHeaders["Referer"] = value
                                "cookie" -> pendingHeaders["Cookie"] = value
                                else -> pendingHeaders[key] = value
                            }
                        }
                    }
                }
                val id = "$IPTV_PREFIX${(pendingName + "|" + line).hashCode().toUInt()}"
                val ch = IptvChannel(
                    id = id,
                    name = pendingName,
                    group = pendingGroup,
                    streamUrl = streamUrl,
                    logoUrl = pendingLogo,
                    headers = pendingHeaders.toMap(),
                    tvgId = pendingTvgId,
                    drmLicense = pendingDrmLicense,
                )
                channelRegistry[id] = ch
                out += ch
                pendingName = null
                pendingLogo = null
                pendingTvgId = ""
                pendingDrmLicense = ""
                pendingHeaders.clear()
            }
        }
        return out
    }

    data class EpgProgram(val title: String, val startTime: String, val endTime: String)

    /** What's on a channel right now, and what's next — the LIVE status. */
    data class EpgNow(
        val nowTitle: String?,
        val nowStartMs: Long,
        val nowEndMs: Long,
        val nextTitle: String?,
        val nextStartMs: Long?,
    )

    /**
     * Community XMLTV guides. iptv-org no longer publishes one merged
     * `epg.xml`; guides are shared per source (see iptv-org/epg GUIDES.md).
     * Tried in order until one actually carries the channel.
     */
    private val EPG_GUIDES = listOf(
        "https://broadcastatlas.com/guide.xml",
        "https://epg.kanya.io/us/guide.xml",
        "https://epg.kanya.io/ke/guide.xml",
    )

    private val epgClient by lazy {
        Http.client.newBuilder()
            .callTimeout(180, TimeUnit.SECONDS)
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(180, TimeUnit.SECONDS)
            .build()
    }

    private data class TimedProgram(val title: String, val startMs: Long, val endMs: Long)
    private class EpgCacheEntry(val atMs: Long, val programmes: List<TimedProgram>)
    private val epgCache = ConcurrentHashMap<String, EpgCacheEntry>()

    /**
     * The programme on [tvgId] right now (and the next one), or null when no
     * guide carries the channel in the coming hours. Results are cached for
     * 30 minutes; guides are streamed line-by-line, never held whole.
     */
    suspend fun epgNowFor(tvgId: String): EpgNow? = withContext(Dispatchers.IO) {
        val id = tvgId.trim()
        if (id.isBlank()) return@withContext null
        val now = System.currentTimeMillis()
        val programmes = epgCache[id]
            ?.takeIf { now - it.atMs < 30 * 60 * 1000L }
            ?.programmes
            ?: run {
                var found: List<TimedProgram> = emptyList()
                for (guide in EPG_GUIDES) {
                    found = parseGuideTimed(guide, id, now)
                    if (found.isNotEmpty()) break
                }
                epgCache[id] = EpgCacheEntry(now, found)
                found
            }
        if (programmes.isEmpty()) return@withContext null
        val sorted = programmes.sortedBy { it.startMs }
        val current = sorted.firstOrNull { it.startMs <= now && now < it.endMs }
        val next = sorted.firstOrNull { it.startMs > now }
        EpgNow(
            nowTitle = current?.title,
            nowStartMs = current?.startMs ?: 0L,
            nowEndMs = current?.endMs ?: 0L,
            nextTitle = next?.title,
            nextStartMs = next?.startMs,
        )
    }

    /**
     * Streams one XMLTV guide keeping only [tvgId]'s programmes that overlap
     * the window [now − 2h, now + 12h]. Stops after 12 programmes.
     */
    private fun parseGuideTimed(url: String, tvgId: String, now: Long): List<TimedProgram> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Kinaavi/0.10 (Android)")
            .get()
            .build()
        val out = mutableListOf<TimedProgram>()
        val windowStart = now - 2 * 60 * 60 * 1000L
        val windowEnd = now + 12 * 60 * 60 * 1000L
        val startAttr = Regex("""start="([^"]+)"""")
        val stopAttr = Regex("""stop="([^"]+)"""")
        val channelAttr = Regex("""channel="([^"]+)"""")
        runCatching {
            epgClient.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return emptyList()
                val reader = res.body?.byteStream()?.bufferedReader() ?: return emptyList()
                reader.useLines { lines ->
                    var inProgramme = false
                    var matched = false
                    var pStart = ""
                    var pStop = ""
                    var pTitle = ""
                    for (raw in lines) {
                        val line = raw.trim()
                        when {
                            line.startsWith("<programme", ignoreCase = true) -> {
                                pStart = startAttr.find(line)?.groupValues?.get(1).orEmpty()
                                pStop = stopAttr.find(line)?.groupValues?.get(1).orEmpty()
                                val channel = channelAttr.find(line)?.groupValues?.get(1).orEmpty()
                                matched = channel.equals(tvgId, ignoreCase = true) ||
                                    (tvgId.isNotBlank() && channel.contains(tvgId, ignoreCase = true))
                                inProgramme = true
                                pTitle = ""
                            }
                            inProgramme && matched && line.startsWith("<title", ignoreCase = true) -> {
                                pTitle = unescapeXml(line.substringAfter('>').substringBefore('<')).trim()
                            }
                            line.startsWith("</programme>", ignoreCase = true) -> {
                                if (matched && pTitle.isNotBlank()) {
                                    val startMs = parseXmltvTime(pStart)
                                    val endMs = parseXmltvTime(pStop)
                                    if (startMs != null && endMs != null && endMs > windowStart && startMs < windowEnd) {
                                        out += TimedProgram(pTitle, startMs, endMs)
                                    }
                                }
                                inProgramme = false
                                matched = false
                                pTitle = ""
                                if (out.size >= 12) return@useLines
                            }
                        }
                    }
                }
            }
        }
        return out
    }

    private fun parseXmltvTime(value: String): Long? {
        val v = value.trim()
        if (v.isBlank()) return null
        val patterns = listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmm Z", "yyyyMMddHHmmssZ", "yyyyMMddHHmmZ")
        for (pattern in patterns) {
            try {
                return java.text.SimpleDateFormat(pattern, java.util.Locale.US).apply { isLenient = false }
                    .parse(v)?.time
            } catch (_: Exception) {
                continue
            }
        }
        return null
    }

    private fun unescapeXml(text: String): String = text
        .replace("&quot;", "\"")
        .replace("&apos;", "'")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;", "&")

    /**
     * Parses an XMLTV EPG feed for a channel's current/upcoming program schedule.
     */
    suspend fun loadEpgForChannel(
        channelId: String,
        epgXmlUrl: String = "https://broadcastatlas.com/guide.xml",
    ): List<EpgProgram> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val fmt = java.text.SimpleDateFormat("yyyyMMddHHmm", java.util.Locale.US)
        parseGuideTimed(epgXmlUrl, channelId, now).sortedBy { it.startMs }.map { p ->
            EpgProgram(
                title = p.title,
                startTime = fmt.format(java.util.Date(p.startMs)),
                endTime = fmt.format(java.util.Date(p.endMs)),
            )
        }
    }

    internal fun toShelfItem(ch: IptvChannel): ShelfItem = ShelfItem(
        title = ch.name,
        subtitle = "LIVE TV · ${ch.group}",
        thumbnailUrl = ch.logoUrl?.takeIf { it.isNotBlank() },
        videoId = ch.id,
        browseId = null,
        isVideo = true,
    )
}
