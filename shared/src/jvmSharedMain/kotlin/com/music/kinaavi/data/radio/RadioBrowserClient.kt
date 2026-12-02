package com.music.kinaavi.data.radio

import com.music.kinaavi.data.Http
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class RadioStation(
    val id: String,
    val name: String,
    val subtitle: String,
    val streamUrl: String,
    val artworkUrl: String?,
)

/**
 * Fetches live internet radio stations via Radio Browser API mirrors with
 * curated Tamil Nadu & All-India FM stations always available offline-resiliently.
 */
object RadioBrowserClient {

    const val RADIO_PREFIX = "radio:"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(7, TimeUnit.SECONDS)
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    private val stationRegistry: ConcurrentHashMap<String, RadioStation> by lazy {
        ConcurrentHashMap<String, RadioStation>().apply {
            CURATED_TAMIL_STATIONS.forEach { put(it.id, it) }
            CURATED_INDIA_STATIONS.forEach { put(it.id, it) }
        }
    }

    fun isRadioId(videoId: String?): Boolean = videoId?.startsWith(RADIO_PREFIX) == true

    fun stationFor(videoId: String): RadioStation? = stationRegistry[videoId]

    fun streamUrlFor(videoId: String): String? = stationRegistry[videoId]?.streamUrl

    suspend fun loadRadioShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        val tamilLive = fetchStations("/json/stations/bytag/tamil?order=clickcount&reverse=true&limit=24&hidebroken=true")
            .distinctBy { it.name.lowercase() }
        val tamilMerged = (tamilLive + CURATED_TAMIL_STATIONS)
            .distinctBy { it.name.lowercase().trim() }
            .take(24)

        val indiaLive = fetchStations("/json/stations/bycountrycodeexact/IN?order=clickcount&reverse=true&limit=30&hidebroken=true")
            .filterNot { station -> tamilMerged.any { it.name.equals(station.name, ignoreCase = true) } }
        val indiaMerged = (indiaLive + CURATED_INDIA_STATIONS)
            .distinctBy { it.name.lowercase().trim() }
            .take(24)

        val worldLive = fetchStations("/json/stations/topvote/24?hidebroken=true")
            .distinctBy { it.name.lowercase().trim() }

        buildList {
            if (tamilMerged.isNotEmpty()) {
                add(HomeShelf(title = "Tamil Nadu & Tamil Live FM", items = tamilMerged.map(::toShelfItem)))
            }
            if (indiaMerged.isNotEmpty()) {
                add(HomeShelf(title = "All-India Live FM Radio", items = indiaMerged.map(::toShelfItem)))
            }
            if (worldLive.isNotEmpty()) {
                add(HomeShelf(title = "World Live Radio Stations", items = worldLive.map(::toShelfItem)))
            }
        }
    }

    private fun toShelfItem(station: RadioStation): ShelfItem = ShelfItem(
        title = station.name,
        subtitle = station.subtitle,
        thumbnailUrl = station.artworkUrl,
        videoId = station.id,
        browseId = null,
    )

    private fun fetchStations(path: String): List<RadioStation> {
        for (mirror in MIRRORS) {
            val req = Request.Builder()
                .url("$mirror$path")
                .header("User-Agent", "Kinaavi/0.5.5")
                .get()
                .build()
            val body = runCatching {
                client.newCall(req).execute().use { res ->
                    if (res.isSuccessful) res.body?.string() else null
                }
            }.getOrNull() ?: continue

            val array = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull() ?: continue
            val parsed = parseStationArray(array)
            if (parsed.isNotEmpty()) {
                parsed.forEach { stationRegistry[it.id] = it }
                return parsed
            }
        }
        return emptyList()
    }

    private fun parseStationArray(array: JsonArray): List<RadioStation> =
        array.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val lastOk = obj["lastcheckok"]?.jsonPrimitive?.intOrNull ?: 1
            if (lastOk == 0) return@mapNotNull null
            val streamUrl = (obj["url_resolved"]?.jsonPrimitive?.contentOrNull
                ?: obj["url"]?.jsonPrimitive?.contentOrNull)
                ?.trim()
                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?: return@mapNotNull null
            val uuid = obj["stationuuid"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: streamUrl.hashCode().toString()
            val name = obj["name"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val state = obj["state"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val country = obj["countrycode"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val bitrate = obj["bitrate"]?.jsonPrimitive?.intOrNull?.takeIf { it > 0 }
            val subtitle = listOfNotNull(
                state.ifBlank { null } ?: country.ifBlank { null },
                bitrate?.let { "${it}kbps" },
                "Live FM",
            ).joinToString(" · ")
            val favicon = obj["favicon"]?.jsonPrimitive?.contentOrNull
                ?.trim()
                ?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
                ?.replace("http://", "https://")
            RadioStation(
                id = RADIO_PREFIX + uuid,
                name = name,
                subtitle = subtitle,
                streamUrl = streamUrl,
                artworkUrl = favicon,
            )
        }

    private val MIRRORS = listOf(
        "https://de1.api.radio-browser.info",
        "https://fr1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
    )

    private val CURATED_TAMIL_STATIONS = listOf(
        RadioStation(
            id = "${RADIO_PREFIX}suryan_fm_chennai",
            name = "Suryan FM 93.5 Chennai",
            subtitle = "Chennai, TN · Live FM",
            streamUrl = "https://radios.crabdance.com:8002/5",
            artworkUrl = "https://static-media.streema.com/media/cache/94/a0/94a0a1196a85c0b6f340a1e8f9bbcf9e.jpg",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_mirchi_tamil",
            name = "Radio Mirchi 98.3 Tamil",
            subtitle = "Chennai, TN · Live FM",
            streamUrl = "https://14993.live.streamtheworld.com/NJS_HIN_ESTAAC/HLS/playlist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/6/63/Radio_Mirchi_logo.png",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}hello_fm_chennai",
            name = "Hello FM 106.4 Chennai",
            subtitle = "Chennai, TN · Live FM",
            streamUrl = "https://strw3.openstream.co/1319",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/4/48/Hello_FM_106.4_Logo.jpg",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_city_tamil",
            name = "Radio City Tamil",
            subtitle = "Tamil Nadu · Live FM",
            streamUrl = "https://stream.zeno.fm/u2x4h9s5f0hvv",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/1/1d/Radio_City_logo.png",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}arr_hits_tamil",
            name = "A.R. Rahman Tamil Hits FM",
            subtitle = "Tamil Classics · Live FM",
            streamUrl = "https://stream.zeno.fm/8kqg1d5m318uv",
            artworkUrl = "https://static-media.streema.com/media/cache/18/26/18269923d18d71c0a3875447f5986df3.jpg",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}ilaiyaraaja_fm",
            name = "Ilaiyaraaja Evergreen Radio",
            subtitle = "Tamil Nadu · Live FM",
            streamUrl = "https://stream.zeno.fm/49y37a68h2zuv",
            artworkUrl = "https://static-media.streema.com/media/cache/c0/2b/c02b361a3bb5cb846edfc63c7efde36c.jpg",
        ),
    )

    private val CURATED_INDIA_STATIONS = listOf(
        RadioStation(
            id = "${RADIO_PREFIX}air_rainbow_india",
            name = "AIR FM Rainbow 101.4",
            subtitle = "All India Radio · Live FM",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio022/playlist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}air_vividh_bharati",
            name = "AIR Vividh Bharati",
            subtitle = "All India Radio · Live FM",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio001/playlist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
        ),
    )
}
