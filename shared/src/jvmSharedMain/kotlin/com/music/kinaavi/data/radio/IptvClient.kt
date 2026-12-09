package com.music.kinaavi.data.radio

import com.music.kinaavi.data.Http
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
 * plus Free-TV/IPTV and custom user M3U playlists.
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
        Triple("South America TV", "https://iptv-org.github.io/iptv/regions/south-america.m3u", "#10B981"),
        Triple("Africa TV", "https://iptv-org.github.io/iptv/regions/africa.m3u", "#F59E0B"),
        Triple("All Countries", "index_all_countries", "#0EA5E9"),
        Triple("All Languages", "index_all_languages", "#38BDF8"),
        // Categories
        Triple("Sports", "https://iptv-org.github.io/iptv/categories/sport.m3u", "#10B981"),
        Triple("Movies", "https://iptv-org.github.io/iptv/categories/movies.m3u", "#F43F5E"),
        Triple("News", "https://iptv-org.github.io/iptv/categories/news.m3u", "#0EA5E9"),
        Triple("Music TV", "https://iptv-org.github.io/iptv/categories/music.m3u", "#FF5E7E"),
        Triple("Entertainment", "https://iptv-org.github.io/iptv/categories/entertainment.m3u", "#EC4899"),
        Triple("Kids", "https://iptv-org.github.io/iptv/categories/kids.m3u", "#F59E0B"),
        Triple("Documentary", "https://iptv-org.github.io/iptv/categories/documentary.m3u", "#14B8A6"),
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
        Triple("Free-TV World", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8", "#8B5CF6"),
        Triple("Global Mix IPTV", "https://raw.githubusercontent.com/aniksarakash/IPTV/main/NONBDIX_IPTV.m3u", "#0EA5E9"),
    )

    suspend fun loadIptvCategory(label: String, m3uUrl: String): List<HomeShelf> = withContext(Dispatchers.IO) {
        when {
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
            } else if (primary.isEmpty() && m3uUrl.contains("/languages/")) {
                val langName = label.removeSuffix(" TV").trim()
                val langMap = loadGroupedIndex("https://iptv-org.github.io/iptv/index.language.m3u", cachedLanguageGroups)
                    .also { cachedLanguageGroups = it }
                addAll(langMap.entries.firstOrNull { it.key.equals(langName, ignoreCase = true) }?.value.orEmpty())
            }
        }
            .distinctBy { it.streamUrl }
            .sortedByDescending { ch ->
                val n = ch.name.lowercase()
                when {
                    "4k" in n || "2160" in n -> 4
                    "1080" in n || "fhd" in n -> 3
                    "720" in n || "hd" in n -> 2
                    else -> 1
                }
            }

        if (merged.isEmpty()) emptyList()
        else {
            val grouped = merged.groupBy { it.group.ifBlank { label } }
            if (grouped.size > 1 && grouped.size <= 10) {
                grouped.map { (groupName, list) ->
                    HomeShelf(title = "$groupName · $label (${list.size})", items = list.map(::toShelfItem))
                }
            } else {
                listOf(HomeShelf(title = "$label (${merged.size} Channels)", items = merged.map(::toShelfItem)))
            }
        }
    }

    suspend fun searchIptv(query: String): List<ShelfItem> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 2) return@withContext emptyList()
        val langMap = loadGroupedIndex("https://iptv-org.github.io/iptv/index.language.m3u", cachedLanguageGroups)
            .also { cachedLanguageGroups = it }
        langMap.values.asSequence().flatten()
            .filter { ch ->
                ch.name.contains(q, ignoreCase = true) || ch.group.contains(q, ignoreCase = true)
            }
            .distinctBy { it.name }
            .take(50)
            .map(::toShelfItem)
            .toList()
    }

    suspend fun loadTvShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        coroutineScope {
            val saved = getSavedIptvShelves()
            val tamilDef = async { fetchM3u("https://iptv-org.github.io/iptv/languages/tam.m3u", "Tamil TV", limit = 60) }
            val freeIndiaDef = async { fetchM3u("https://raw.githubusercontent.com/Free-TV/IPTV/master/playlists/playlist_india.m3u8", "India TV", limit = 40) }
            val musicDef = async { fetchM3u("https://iptv-org.github.io/iptv/categories/music.m3u", "Music TV", limit = 40) }

            val tamilChannels = tamilDef.await()
            val indiaChannels = freeIndiaDef.await()
            val musicChannels = musicDef.await()

            buildList {
                addAll(saved)
                if (tamilChannels.isNotEmpty()) {
                    add(HomeShelf(title = "Tamil Live TV (${tamilChannels.size})", items = tamilChannels.map(::toShelfItem)))
                }
                if (indiaChannels.isNotEmpty()) {
                    add(HomeShelf(title = "India Live TV (Free-TV)", items = indiaChannels.map(::toShelfItem)))
                }
                if (musicChannels.isNotEmpty()) {
                    add(HomeShelf(title = "Live Music TV Channels", items = musicChannels.map(::toShelfItem)))
                }
            }
        }
    }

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

        val lines = body.lineSequence().iterator()
        val out = mutableListOf<IptvChannel>()
        var pendingName: String? = null
        var pendingLogo: String? = null
        var pendingGroup: String = defaultGroup
        val pendingHeaders = mutableMapOf<String, String>()

        while (lines.hasNext() && out.size < limit) {
            val line = lines.next().trim()
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingHeaders.clear()
                pendingName = line.substringAfterLast(',').trim()
                pendingLogo = Regex("""tvg-logo="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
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
            } else if ((line.startsWith("https://") || line.startsWith("http://")) && !pendingName.isNullOrBlank()) {
                val id = "$IPTV_PREFIX${(pendingName + "|" + line).hashCode().toUInt()}"
                val ch = IptvChannel(
                    id = id,
                    name = pendingName,
                    group = pendingGroup,
                    streamUrl = line,
                    logoUrl = pendingLogo,
                    headers = pendingHeaders.toMap(),
                )
                channelRegistry[id] = ch
                out += ch
                pendingName = null
                pendingLogo = null
                pendingHeaders.clear()
            }
        }
        if (out.isNotEmpty()) playlistCache[url] = out
        return out
    }

    data class EpgProgram(val title: String, val startTime: String, val endTime: String)

    /**
     * Parses an XMLTV EPG feed for a channel's current/upcoming program schedule.
     */
    suspend fun loadEpgForChannel(
        channelId: String,
        epgXmlUrl: String = "https://iptv-org.github.io/epg/guides/in.xml",
    ): List<EpgProgram> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(epgXmlUrl).header("User-Agent", "Kinaavi/0.7.4").get().build()
        val body = runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return@withContext emptyList()
        val pattern = Regex(
            """<programme[^>]*start="([^"]+)"[^>]*stop="([^"]+)"[^>]*channel="[^"]*${Regex.escape(channelId)}[^"]*"[^>]*>.*?<title[^>]*>([^<]+)</title>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        pattern.findAll(body).take(6).map { m ->
            EpgProgram(
                title = m.groupValues[3].trim(),
                startTime = m.groupValues[1].take(12),
                endTime = m.groupValues[2].take(12),
            )
        }.toList()
    }

    private fun toShelfItem(ch: IptvChannel): ShelfItem = ShelfItem(
        title = ch.name,
        subtitle = "LIVE TV · ${ch.group}",
        thumbnailUrl = ch.logoUrl,
        videoId = ch.id,
        browseId = null,
        isVideo = true,
    )
}
