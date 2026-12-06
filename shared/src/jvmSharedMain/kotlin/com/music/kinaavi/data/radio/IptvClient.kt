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
 * (music TV + India TV channels) and exposes them as clean shelves.
 */
object IptvClient {

    const val IPTV_PREFIX = "iptv:"

    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(6, TimeUnit.SECONDS)
            .connectTimeout(3, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val channelRegistry = ConcurrentHashMap<String, IptvChannel>()

    fun isIptvId(videoId: String?): Boolean = videoId?.startsWith(IPTV_PREFIX) == true

    fun streamUrlFor(videoId: String): String? = channelRegistry[videoId]?.streamUrl

    fun channelFor(videoId: String): IptvChannel? = channelRegistry[videoId]

    val IPTV_CATEGORIES = listOf(
        Triple("Music TV", "https://iptv-org.github.io/iptv/categories/music.m3u", "#FF5E7E"),
        Triple("India TV", "https://iptv-org.github.io/iptv/countries/in.m3u", "#FFB86C"),
        Triple("Tamil TV", "https://iptv-org.github.io/iptv/languages/ta.m3u", "#2AF598"),
        Triple("Hindi TV", "https://iptv-org.github.io/iptv/languages/hi.m3u", "#38BDF8"),
        Triple("English TV", "https://iptv-org.github.io/iptv/languages/en.m3u", "#A855F7"),
        Triple("Movies", "https://iptv-org.github.io/iptv/categories/movies.m3u", "#F43F5E"),
        Triple("News", "https://iptv-org.github.io/iptv/categories/news.m3u", "#0EA5E9"),
        Triple("Sports", "https://iptv-org.github.io/iptv/categories/sport.m3u", "#10B981"),
        Triple("Entertainment", "https://iptv-org.github.io/iptv/categories/entertainment.m3u", "#EC4899"),
        Triple("Free-TV World", "https://raw.githubusercontent.com/Free-TV/IPTV/master/playlist.m3u8", "#8B5CF6"),
    )

    suspend fun loadIptvCategory(label: String, m3uUrl: String): List<HomeShelf> = withContext(Dispatchers.IO) {
        val channels = fetchM3u(m3uUrl, label, limit = 60)
        if (channels.isEmpty()) emptyList()
        else listOf(HomeShelf(title = "$label (IPTV)", items = channels.map(::toShelfItem)))
    }

    suspend fun loadTvShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        coroutineScope {
            val musicDef = async { fetchM3u("https://iptv-org.github.io/iptv/categories/music.m3u", "Music TV", limit = 24) }
            val indiaDef = async { fetchM3u("https://iptv-org.github.io/iptv/countries/in.m3u", "India Live TV", limit = 24) }

            val musicChannels = musicDef.await()
            val indiaChannels = indiaDef.await()

            buildList {
                if (musicChannels.isNotEmpty()) {
                    add(HomeShelf(title = "Live Music TV Channels", items = musicChannels.map(::toShelfItem)))
                }
                if (indiaChannels.isNotEmpty()) {
                    add(HomeShelf(title = "India Live TV (IPTV)", items = indiaChannels.map(::toShelfItem)))
                }
            }
        }
    }

    private fun fetchM3u(url: String, defaultGroup: String, limit: Int): List<IptvChannel> {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Kinaavi/0.7.0")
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
                    ?.takeIf { it.startsWith("http") }
                pendingGroup = Regex("""group-title="([^"]+)"""").find(line)?.groupValues?.getOrNull(1)
                    ?.takeIf { it.isNotBlank() } ?: defaultGroup
            } else if (line.startsWith("https://") && !pendingName.isNullOrBlank()) {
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
        val req = Request.Builder().url(epgXmlUrl).header("User-Agent", "Kinaavi/0.7.0").get().build()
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
