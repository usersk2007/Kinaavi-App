package com.music.kinaavi.data.radio

import com.music.kinaavi.data.Http
import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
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
    val district: String = "Tamil Nadu",
)

/**
 * Fetches live internet radio stations via Radio Browser API mirrors in parallel
 * while keeping fast, verified Tamil Nadu district & All-India FM stations ready
 * immediately with zero blocking startup delay.
 */
object RadioBrowserClient {

    const val RADIO_PREFIX = "radio:"

    val TAMIL_DISTRICTS = listOf(
        "All Districts",
        "Chennai",
        "Coimbatore",
        "Madurai",
        "Trichy",
        "Tirunelveli",
        "Puducherry",
        "Global Hits",
    )

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(4, TimeUnit.SECONDS)
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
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

    /** Instant offline-ready shelves built from verified working FM streams. */
    fun instantRadioShelves(): List<HomeShelf> = listOf(
        HomeShelf(title = "Tamil Nadu District & Popular FM", items = CURATED_TAMIL_STATIONS.map(::toShelfItem)),
        HomeShelf(title = "All-India Live FM Radio", items = CURATED_INDIA_STATIONS.map(::toShelfItem)),
    )

    fun matchesDistrict(item: ShelfItem, district: String): Boolean {
        if (district == "All Districts") return true
        val videoId = item.videoId
        val regDistrict = videoId?.let { stationRegistry[it]?.district }
        val haystack = "${item.title} ${item.subtitle} ${regDistrict.orEmpty()}".lowercase()
        return when (district) {
            "Chennai" -> "chennai" in haystack || "vividh" in haystack || "abc tamil" in haystack || "friends" in haystack
            "Coimbatore" -> "coimbatore" in haystack || "kovai" in haystack
            "Madurai" -> "madurai" in haystack
            "Trichy" -> "trichy" in haystack || "tiruchirappalli" in haystack || "sivakasi" in haystack || "amuthu" in haystack
            "Tirunelveli" -> "tirunelveli" in haystack || "nagercoil" in haystack || "tuticorin" in haystack
            "Puducherry" -> "puducherry" in haystack || "karaikal" in haystack || "kodaikanal" in haystack
            "Global Hits" -> "global" in haystack || "sooriyan" in haystack || "shakthi" in haystack || "oli" in haystack || "slbc" in haystack || "sun tamil" in haystack || "80s" in haystack || "vaanam" in haystack
            else -> true
        }
    }

    suspend fun loadRadioShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        coroutineScope {
            val mirchiDef = async { fetchStations("/json/stations/byname/mirchi?hidebroken=true&limit=8") }
            val suryanDef = async { fetchStations("/json/stations/byname/suryan?hidebroken=true&limit=6") }
            val tamilTagDef = async { fetchStations("/json/stations/bytag/tamil?order=clickcount&reverse=true&limit=36&hidebroken=true") }
            val indiaDef = async { fetchStations("/json/stations/bycountrycodeexact/IN?order=clickcount&reverse=true&limit=30&hidebroken=true") }
            val worldDef = async { fetchStations("/json/stations/topvote/18?hidebroken=true") }

            val brandLive = (mirchiDef.await() + suryanDef.await())
                .filter {
                    val lower = "${it.name} ${it.subtitle}".lowercase()
                    "tamil" in lower || "chennai" in lower || "coimbatore" in lower || "madurai" in lower ||
                        "mirchi" in lower || "suryan" in lower || "india" in lower || it.subtitle.contains("IN", ignoreCase = true)
                }

            val tamilTagLive = tamilTagDef.await()
            val tamilMerged = (CURATED_TAMIL_STATIONS + brandLive + tamilTagLive)
                .distinctBy { normalizeStationKey(it.name) }
                .take(40)

            val indiaMerged = (CURATED_INDIA_STATIONS + indiaDef.await())
                .filterNot { station -> tamilMerged.any { normalizeStationKey(it.name) == normalizeStationKey(station.name) } }
                .distinctBy { normalizeStationKey(it.name) }
                .take(24)

            val worldLive = worldDef.await()
                .distinctBy { normalizeStationKey(it.name) }

            buildList {
                if (tamilMerged.isNotEmpty()) {
                    add(HomeShelf(title = "Tamil Nadu District & Popular FM", items = tamilMerged.map(::toShelfItem)))
                }
                if (indiaMerged.isNotEmpty()) {
                    add(HomeShelf(title = "All-India Live FM Radio", items = indiaMerged.map(::toShelfItem)))
                }
                if (worldLive.isNotEmpty()) {
                    add(HomeShelf(title = "World Live Radio Stations", items = worldLive.map(::toShelfItem)))
                }
            }
        }
    }

    private fun normalizeStationKey(name: String): String =
        name.lowercase().replace(Regex("""[^a-z0-9]"""), "")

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
                .header("User-Agent", "Kinaavi/0.5.6")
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
        // Chennai
        RadioStation(
            id = "${RADIO_PREFIX}chennai_vividh_bharati",
            name = "Vividh Bharati Chennai FM",
            subtitle = "Chennai, TN · AIR Live FM",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio024/chunklist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Chennai",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}chennai_abc_tamil",
            name = "ABC Tamil Chennai Hits",
            subtitle = "Chennai, TN · 128kbps MP3 · Live",
            streamUrl = "https://eu8.fastcast4u.com/proxy/ailevdcu?mp=/;",
            artworkUrl = null,
            district = "Chennai",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}chennai_friends_tamil",
            name = "Friends Tamil FM",
            subtitle = "Chennai, TN · 128kbps · Live",
            streamUrl = "https://usa15.fastcast4u.com/proxy/tammus00?mp=/;",
            artworkUrl = null,
            district = "Chennai",
        ),
        // Coimbatore
        RadioStation(
            id = "${RADIO_PREFIX}coimbatore_air_fm",
            name = "AIR Coimbatore Rainbow FM",
            subtitle = "Coimbatore, TN · Live FM",
            streamUrl = "https://radio.wavespb.com/live/3622d8d5aa1809b2/3622d8d5aa1809b2.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Coimbatore",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}coimbatore_air_am",
            name = "AIR Coimbatore AM 999 kHz",
            subtitle = "Coimbatore, TN · Live",
            streamUrl = "https://radio.wavespb.com/live/a6eec8ec7d6ee49d/a6eec8ec7d6ee49d.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Coimbatore",
        ),
        // Madurai
        RadioStation(
            id = "${RADIO_PREFIX}madurai_air_fm",
            name = "AIR Madurai FM",
            subtitle = "Madurai, TN · Live FM",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio126/chunklist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Madurai",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}madurai_air_am",
            name = "AIR Madurai AM 1269 kHz",
            subtitle = "Madurai, TN · Live",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio127/chunklist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Madurai",
        ),
        // Trichy & Sivakasi
        RadioStation(
            id = "${RADIO_PREFIX}trichy_amuthu_fm",
            name = "Tamil Amuthu Trichy FM",
            subtitle = "Trichy, TN · Live FM",
            streamUrl = "https://stream.zeno.fm/feyrkb9htp8uv",
            artworkUrl = null,
            district = "Trichy",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}sivakasi_amuthu_fm",
            name = "Tamil Amuthu Sivakasi FM",
            subtitle = "Virudhunagar / Trichy · Live",
            streamUrl = "https://stream.zeno.fm/nxggffwgtp8uv",
            artworkUrl = null,
            district = "Trichy",
        ),
        // Tirunelveli & Nagercoil
        RadioStation(
            id = "${RADIO_PREFIX}tirunelveli_air_fm",
            name = "AIR Tirunelveli Rainbow FM",
            subtitle = "Tirunelveli, TN · Live FM",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio062/chunklist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Tirunelveli",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}nagercoil_air_fm",
            name = "AIR Nagercoil Kumari FM",
            subtitle = "Kanyakumari, TN · Live FM",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio129/chunklist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Tirunelveli",
        ),
        // Puducherry, Karaikal & Kodaikanal
        RadioStation(
            id = "${RADIO_PREFIX}puducherry_rainbow_fm",
            name = "AIR Rainbow Puducherry FM",
            subtitle = "Puducherry · Live FM",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio098/chunklist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Puducherry",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}karaikal_air_fm",
            name = "AIR Karaikal FM",
            subtitle = "Karaikal, TN · Live FM",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio050/playlist.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Puducherry",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}kodaikanal_air_fm",
            name = "Akashvani Kodaikanal 100.5 FM",
            subtitle = "Dindigul / Kodaikanal, TN · Live FM",
            streamUrl = "https://radio.wavespb.com/live/eef8fc0421c2cc48/eef8fc0421c2cc48.m3u8",
            artworkUrl = "https://upload.wikimedia.org/wikipedia/en/7/75/All_India_Radio_logo.png",
            district = "Puducherry",
        ),
        // Global Tamil Hits (verified 200 OK!)
        RadioStation(
            id = "${RADIO_PREFIX}sun_tamil_radio",
            name = "Sun Tamil Hits Radio",
            subtitle = "Global Tamil Hits · AAC Live",
            streamUrl = "https://stream.zeno.fm/yavek61461zuv.aac",
            artworkUrl = null,
            district = "Global Hits",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}tamil_80s_hits",
            name = "80s Tamil Evergreen Hits",
            subtitle = "Global Tamil Classics · AAC Live",
            streamUrl = "https://stream.zeno.fm/48w230kx8vzuv.aac",
            artworkUrl = null,
            district = "Global Hits",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}sooriyan_fm_sl",
            name = "Sooriyan FM 103.4",
            subtitle = "Colombo Tamil · 128kbps Live",
            streamUrl = "https://radio.lotustechnologieslk.net:8006/",
            artworkUrl = null,
            district = "Global Hits",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}shakthi_fm_sl",
            name = "Shakthi FM 103.9",
            subtitle = "Colombo Tamil · AAC Live",
            streamUrl = "https://mbc.thestreamtech.com:8086/stream",
            artworkUrl = null,
            district = "Global Hits",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}oli_968_sg",
            name = "Oli 96.8 Singapore Tamil",
            subtitle = "Singapore · AAC+ Live",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/OLI968FMAAC.aac",
            artworkUrl = null,
            district = "Global Hits",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_vaanam",
            name = "Radio Vaanam Tamil",
            subtitle = "Global Tamil · 128kbps MP3",
            streamUrl = "https://fra-ranger01.dedicateware.com:8008/stream",
            artworkUrl = null,
            district = "Global Hits",
        ),
    )

    private val CURATED_INDIA_STATIONS = listOf(
        RadioStation(
            id = "${RADIO_PREFIX}air_rainbow_india",
            name = "AIR FM Rainbow India",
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
