package com.music.kinaavi.data.radio

import com.music.kinaavi.data.Http
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class IptvChannel(
    val id: String,
    val name: String,
    val group: String,
    val streamUrl: String,
    val logoUrl: String?,
)

/**
 * Fetches live public IPTV streams from iptv-org's open M3U playlists
 * (languages, countries, categories) plus Free-TV and custom user M3U URLs.
 */
object IptvClient {

    const val IPTV_PREFIX = "iptv:"

    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    private val channelRegistry = ConcurrentHashMap<String, IptvChannel>()
    private val playlistCache = ConcurrentHashMap<String, List<IptvChannel>>()

    fun isIptvId(videoId: String?): Boolean = videoId?.startsWith(IPTV_PREFIX) == true

    fun streamUrlFor(videoId: String): String? = channelRegistry[videoId]?.streamUrl

    fun channelFor(videoId: String): IptvChannel? = channelRegistry[videoId]

    val IPTV_CATEGORIES = listOf(
        // Indian & Regional Languages first
        Triple("Tamil TV", "https://iptv-org.github.io/iptv/languages/ta.m3u", "#2AF598"),
        Triple("Telugu TV", "https://iptv-org.github.io/iptv/languages/te.m3u", "#FF5E7E"),
        Triple("Malayalam TV", "https://iptv-org.github.io/iptv/languages/ml.m3u", "#A855F7"),
        Triple("Kannada TV", "https://iptv-org.github.io/iptv/languages/kn.m3u", "#10B981"),
        Triple("Hindi TV", "https://iptv-org.github.io/iptv/languages/hi.m3u", "#38BDF8"),
        Triple("English TV", "https://iptv-org.github.io/iptv/languages/en.m3u", "#8B5CF6"),
        Triple("Bengali TV", "https://iptv-org.github.io/iptv/languages/bn.m3u", "#FFB86C"),
        Triple("Urdu TV", "https://iptv-org.github.io/iptv/languages/ur.m3u", "#0EA5E9"),
        // Categories
        Triple("India TV", "https://iptv-org.github.io/iptv/countries/in.m3u", "#FFB86C"),
        Triple("Sports", "https://iptv-org.github.io/iptv/categories/sport.m3u", "#10B981"),
        Triple("Movies", "https://iptv-org.github.io/iptv/categories/movies.m3u", "#F43F5E"),
        Triple("News", "https://iptv-org.github.io/iptv/categories/news.m3u", "#0EA5E9"),
        Triple("Music TV", "https://iptv-org.github.io/iptv/categories/music.m3u", "#FF5E7E"),
        Triple("Entertainment", "https://iptv-org.github.io/iptv/categories/entertainment.m3u", "#EC4899"),
        Triple("Kids", "https://iptv-org.github.io/iptv/categories/kids.m3u", "#F59E0B"),
        Triple("Documentary", "https://iptv-org.github.io/iptv/categories/documentary.m3u", "#14B8A6"),
        // Major World Languages & Countries
        Triple("Arabic TV", "https://iptv-org.github.io/iptv/languages/ar.m3u", "#0EA5E9"),
        Triple("Spanish TV", "https://iptv-org.github.io/iptv/languages/es.m3u", "#F43F5E"),
        Triple("Chinese TV", "https://iptv-org.github.io/iptv/languages/zh.m3u", "#EF4444"),
        Triple("Japanese TV", "https://iptv-org.github.io/iptv/languages/ja.m3u", "#EC4899"),
        Triple("Korean TV", "https://iptv-org.github.io/iptv/languages/ko.m3u", "#6366F1"),
        Triple("French TV", "https://iptv-org.github.io/iptv/languages/fr.m3u", "#3B82F6"),
        Triple("German TV", "https://iptv-org.github.io/iptv/languages/de.m3u", "#EAB308"),
        Triple("Russian TV", "https://iptv-org.github.io/iptv/languages/ru.m3u", "#0284C7"),
        Triple("Turkish TV", "https://iptv-org.github.io/iptv/languages/tr.m3u", "#DC2626"),
        Triple("Indonesian TV", "https://iptv-org.github.io/iptv/languages/id.m3u", "#E11D48"),
        Triple("Thai TV", "https://iptv-org.github.io/iptv/languages/th.m3u", "#7C3AED"),
        Triple("USA TV", "https://iptv-org.github.io/iptv/countries/us.m3u", "#2563EB"),
        Triple("UK TV", "https://iptv-org.github.io/iptv/countries/uk.m3u", "#1D4ED8"),
        Triple("Malaysia TV", "https://iptv-org.github.io/iptv/countries/my.m3u", "#0D9488"),
        Triple("Singapore TV", "https://iptv-org.github.io/iptv/countries/sg.m3u", "#E11D48"),
        Triple("Sri Lanka TV", "https://iptv-org.github.io/iptv/countries/lk.m3u", "#D97706"),
        Triple("Free-TV World", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8", "#8B5CF6"),
        Triple("All World TV", "https://iptv-org.github.io/iptv/index.m3u", "#38BDF8"),
    )

    suspend fun loadIptvCategory(label: String, m3uUrl: String): List<HomeShelf> = withContext(Dispatchers.IO) {
        val channels = fetchM3u(m3uUrl, label, limit = 120)
        if (channels.isEmpty()) emptyList()
        else {
            val grouped = channels.groupBy { it.group.ifBlank { label } }
            if (grouped.size > 1 && grouped.size <= 8) {
                grouped.map { (groupName, list) ->
                    HomeShelf(title = "$groupName ($label)", items = list.map(::toShelfItem))
                }
            } else {
                listOf(HomeShelf(title = "$label (IPTV)", items = channels.map(::toShelfItem)))
            }
        }
    }

    suspend fun loadTvShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        coroutineScope {
            val tamilDef = async { fetchM3u("https://iptv-org.github.io/iptv/languages/ta.m3u", "Tamil TV", limit = 40) }
            val indiaDef = async { fetchM3u("https://iptv-org.github.io/iptv/countries/in.m3u", "India Live TV", limit = 40) }
            val musicDef = async { fetchM3u("https://iptv-org.github.io/iptv/categories/music.m3u", "Music TV", limit = 40) }

            val tamilChannels = tamilDef.await()
            val indiaChannels = indiaDef.await()
            val musicChannels = musicDef.await()

            buildList {
                if (tamilChannels.isNotEmpty()) {
                    add(HomeShelf(title = "Tamil Live TV (IPTV)", items = tamilChannels.map(::toShelfItem)))
                }
                if (indiaChannels.isNotEmpty()) {
                    add(HomeShelf(title = "India Live TV (IPTV)", items = indiaChannels.map(::toShelfItem)))
                }
                if (musicChannels.isNotEmpty()) {
                    add(HomeShelf(title = "Live Music TV Channels", items = musicChannels.map(::toShelfItem)))
                }
            }
        }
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

        while (lines.hasNext() && out.size < limit) {
            val line = lines.next().trim()
            if (line.startsWith("#EXTINF:", ignoreCase = true)) {
                pendingName = line.substringAfterLast(',').trim()
                pendingLogo = Regex("""tvg-logo="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                pendingGroup = Regex("""group-title="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() }
                    ?: Regex("""tvg-language="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                        ?.takeIf { it.isNotBlank() }
                    ?: defaultGroup
            } else if ((line.startsWith("https://") || line.startsWith("http://")) && !pendingName.isNullOrBlank()) {
                val id = "$IPTV_PREFIX${(pendingName + "|" + line).hashCode().toUInt()}"
                val ch = IptvChannel(
                    id = id,
                    name = pendingName,
                    group = pendingGroup,
                    streamUrl = line,
                    logoUrl = pendingLogo,
                )
                channelRegistry[id] = ch
                out += ch
                pendingName = null
                pendingLogo = null
            }
        }
        if (out.isNotEmpty()) playlistCache[url] = out
        return out
    }

    private val backupStreams = ConcurrentHashMap<String, List<String>>()

    fun registerBackupStreams(videoId: String, urls: List<String>) {
        if (urls.isNotEmpty()) backupStreams[videoId] = urls
    }

    fun backupStreamsFor(videoId: String): List<String> = backupStreams[videoId].orEmpty()

    data class EpgProgram(val title: String, val startTime: String, val endTime: String)

    /**
     * Parses an XMLTV EPG feed for a channel's current/upcoming program schedule.
     */
    suspend fun loadEpgForChannel(
        channelId: String,
        epgXmlUrl: String = "https://iptv-org.github.io/epg/guides/in.xml",
    ): List<EpgProgram> = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(epgXmlUrl).header("User-Agent", "Kinaavi/0.7.2").get().build()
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
    )
}
