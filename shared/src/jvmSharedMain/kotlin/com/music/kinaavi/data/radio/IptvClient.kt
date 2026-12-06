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

    private fun toShelfItem(ch: IptvChannel): ShelfItem = ShelfItem(
        title = ch.name,
        subtitle = "LIVE TV · ${ch.group}",
        thumbnailUrl = ch.logoUrl,
        videoId = ch.id,
        browseId = null,
    )
}
