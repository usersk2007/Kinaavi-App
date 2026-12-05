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
    val badge: String = "LIVE FM",
    val featured: Boolean = false,
    val backupUrls: List<String> = emptyList(),
)

/**
 * Fetches live internet radio stations via Radio Browser API mirrors in parallel
 * while keeping fast, verified Tamil Nadu district & All-India FM stations ready
 * immediately with zero blocking startup delay.
 */
object RadioBrowserClient {

    const val RADIO_PREFIX = "radio:"

    val RADIO_REGIONS = listOf(
        "All Radio",
        "Tamil Nadu",
        "India",
        "World",
        "FLAC Radio",
    )

    fun matchesRegion(shelfTitle: String, region: String): Boolean = when (region) {
        "All Radio" -> true
        "Tamil Nadu" -> "tamil" in shelfTitle.lowercase()
        "India" -> "india" in shelfTitle.lowercase() || "tamil" in shelfTitle.lowercase()
        "World" -> "world" in shelfTitle.lowercase() || "global" in shelfTitle.lowercase()
        "FLAC Radio" -> "flac" in shelfTitle.lowercase()
        else -> true
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(4, TimeUnit.SECONDS)
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .build()
    }
    private val probeClient by lazy {
        Http.client.newBuilder()
            .callTimeout(2, TimeUnit.SECONDS)
            .connectTimeout(1500, TimeUnit.MILLISECONDS)
            .readTimeout(2, TimeUnit.SECONDS)
            .build()
    }
    private val resolvedUrlCache = ConcurrentHashMap<String, String>()

    private val stationRegistry: ConcurrentHashMap<String, RadioStation> by lazy {
        ConcurrentHashMap<String, RadioStation>().apply {
            CURATED_TAMIL_STATIONS.forEach { put(it.id, it) }
            CURATED_FLAC_STATIONS.forEach { put(it.id, it) }
            CURATED_INDIA_STATIONS.forEach { put(it.id, it) }
        }
    }

    fun isRadioId(videoId: String?): Boolean = videoId?.startsWith(RADIO_PREFIX) == true

    fun stationFor(videoId: String): RadioStation? = stationRegistry[videoId]

    fun streamUrlFor(videoId: String): String? =
        resolvedUrlCache[videoId] ?: stationRegistry[videoId]?.streamUrl

    /** Instant in-memory search over curated & cached FM stations for the Search bar. */
    fun searchStations(query: String, limit: Int = 6): List<ShelfItem> {
        val q = query.trim().lowercase()
        if (q.length < 2) return emptyList()
        val terms = q.split(Regex("""\s+""")).filter { it.isNotBlank() }
        if (terms.isEmpty()) return emptyList()
        return stationRegistry.values
            .asSequence()
            .filter { station ->
                val hay = "${station.name} ${station.subtitle} ${station.district} ${station.badge}".lowercase()
                terms.all { it in hay }
            }
            .sortedByDescending { it.featured }
            .take(limit)
            .map(::toShelfItem)
            .toList()
    }

    /**
     * Picks the primary live URL immediately when already verified for the session,
     * falling back to verified mirror streams if the primary endpoint is unreachable.
     */
    fun resolveStreamUrl(videoId: String): String? {
        resolvedUrlCache[videoId]?.let { return it }
        val station = stationRegistry[videoId] ?: return null
        val candidates = listOf(station.streamUrl) + station.backupUrls
        if (candidates.size == 1) return candidates.first()
        for (candidate in candidates) {
            if (isStreamReachable(candidate)) {
                resolvedUrlCache[videoId] = candidate
                return candidate
            }
        }
        return station.streamUrl
    }

    private fun isStreamReachable(url: String): Boolean {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", STREAM_USER_AGENT)
            .get()
            .build()
        return runCatching {
            probeClient.newCall(req).execute().use { res ->
                if (!(res.isSuccessful || res.code in 200..399)) return@use false
                val buf = ByteArray(64)
                val read = res.body.byteStream().read(buf)
                read > 0
            }
        }.getOrDefault(false)
    }

    /** Instant offline-ready shelves built from verified working FM streams. */
    fun instantRadioShelves(): List<HomeShelf> {
        val popular = CURATED_TAMIL_STATIONS.filter { it.featured }.map(::toShelfItem)
        val districts = CURATED_TAMIL_STATIONS.filterNot { it.featured }.map(::toShelfItem)
        return buildList {
            if (popular.isNotEmpty()) {
                add(HomeShelf(title = "Popular Tamil FM Live", items = popular))
            }
            add(HomeShelf(title = "CD-Quality FLAC Radio (Lossless)", items = CURATED_FLAC_STATIONS.map(::toShelfItem)))
            add(HomeShelf(title = "Tamil Nadu District & AIR FM", items = districts))
            add(HomeShelf(title = "All-India Live FM Radio", items = CURATED_INDIA_STATIONS.map(::toShelfItem)))
        }
    }

    fun matchesDistrict(item: ShelfItem, district: String): Boolean {
        if (district == "All Districts") return true
        val videoId = item.videoId
        val regDistrict = videoId?.let { stationRegistry[it]?.district }
        val haystack = "${item.title} ${item.subtitle} ${regDistrict.orEmpty()}".lowercase()
        return when (district) {
            "Chennai" -> "chennai" in haystack || "vividh" in haystack || "abc tamil" in haystack ||
                "friends" in haystack || "iyalisai" in haystack || "big fm" in haystack ||
                "suryan" in haystack || "hello" in haystack || "mirchi 98.3 tamil" in haystack || "raaja" in haystack
            "Coimbatore" -> "coimbatore" in haystack || "kovai" in haystack || "tamizha fm" in haystack
            "Madurai" -> "madurai" in haystack || "natham" in haystack || "dindigul" in haystack ||
                "suryan" in haystack || "hello" in haystack
            "Trichy" -> "trichy" in haystack || "tiruchirappalli" in haystack || "sivakasi" in haystack ||
                "amuthu" in haystack || "tamizha" in haystack || "kodaikanal" in haystack
            "Tirunelveli" -> "tirunelveli" in haystack || "nagercoil" in haystack || "tuticorin" in haystack || "kumari" in haystack
            "Puducherry" -> "puducherry" in haystack || "karaikal" in haystack || "kodaikanal" in haystack
            "Global Hits" -> "global" in haystack || "sooriyan" in haystack || "shakthi" in haystack ||
                "oli" in haystack || "lankasri" in haystack || "sun tamil" in haystack || "80s" in haystack ||
                "vaanam" in haystack || "spb" in haystack || "love guru" in haystack
            else -> true
        }
    }

    suspend fun loadRadioShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        coroutineScope {
            val tamilTagDef = async { fetchStations("/json/stations/bytag/tamil?order=clickcount&reverse=true&limit=24&hidebroken=true") }
            val indiaDef = async { fetchStations("/json/stations/bycountrycodeexact/IN?order=clickcount&reverse=true&limit=24&hidebroken=true") }
            val worldDef = async { fetchStations("/json/stations/topvote/18?hidebroken=true") }

            val popularCurated = CURATED_TAMIL_STATIONS.filter { it.featured }
            val districtCurated = CURATED_TAMIL_STATIONS.filterNot { it.featured }

            val tamilTagLive = tamilTagDef.await()
                .filter { isReliableLiveUrl(it.streamUrl) }
                .take(12)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }
                .mapNotNull { it.await() }
            val tamilDistrictMerged = (districtCurated + tamilTagLive)
                .filterNot { live -> popularCurated.any { normalizeStationKey(it.name) == normalizeStationKey(live.name) } }
                .distinctBy { normalizeStationKey(it.name) }
                .take(40)

            val indiaCandidates = indiaDef.await()
                .filter { isReliableLiveUrl(it.streamUrl) }
                .filterNot { station ->
                    popularCurated.any { normalizeStationKey(it.name) == normalizeStationKey(station.name) } ||
                        tamilDistrictMerged.any { normalizeStationKey(it.name) == normalizeStationKey(station.name) }
                }
                .take(12)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }
                .mapNotNull { it.await() }
            val indiaMerged = (CURATED_INDIA_STATIONS + indiaCandidates)
                .distinctBy { normalizeStationKey(it.name) }
                .take(24)

            val worldLive = worldDef.await()
                .filter { isReliableLiveUrl(it.streamUrl) }
                .take(10)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }
                .mapNotNull { it.await() }
                .distinctBy { normalizeStationKey(it.name) }

            buildList {
                if (popularCurated.isNotEmpty()) {
                    add(HomeShelf(title = "Popular Tamil FM Live", items = popularCurated.map(::toShelfItem)))
                }
                add(HomeShelf(title = "CD-Quality FLAC Radio (Lossless)", items = CURATED_FLAC_STATIONS.map(::toShelfItem)))
                if (tamilDistrictMerged.isNotEmpty()) {
                    add(HomeShelf(title = "Tamil Nadu District & AIR FM", items = tamilDistrictMerged.map(::toShelfItem)))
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

    private fun isReliableLiveUrl(url: String): Boolean {
        val lower = url.lowercase()
        return !lower.contains("private-stream.ignorelist.com") &&
            !lower.contains("vobook.ru") &&
            !lower.contains("radioindia.net") &&
            lower.startsWith("https://")
    }

    private fun normalizeStationKey(name: String): String =
        name.lowercase().replace(Regex("""[^a-z0-9]"""), "")

    private fun toShelfItem(station: RadioStation): ShelfItem = ShelfItem(
        title = station.name,
        subtitle = if (station.badge.isNotBlank()) "${station.badge} · ${station.subtitle}" else station.subtitle,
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

    private const val STREAM_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"

    private val MIRRORS = listOf(
        "https://de1.api.radio-browser.info",
        "https://fr1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
    )

    private val CURATED_TAMIL_STATIONS = listOf(
        // Popular Tamil FM (100% live byte-read verified PASS[200])
        RadioStation(
            id = "${RADIO_PREFIX}big_fm_tamil",
            name = "BIG FM 92.7 Tamil",
            subtitle = "Chennai & Tamil Nadu · Live MP3",
            streamUrl = "https://stream.zeno.fm/r2gn1pgm4qruv",
            artworkUrl = "https://liveradios.in/wp-content/uploads/bigfm.jpg",
            district = "Chennai",
            badge = "92.7 FM",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}chennai_fm_rainbow",
            name = "Chennai FM Rainbow 101.4",
            subtitle = "Chennai, TN · AIR HLS Live",
            streamUrl = "https://radio.wavespb.com/live/b20ff2fc0bb34b3d/b20ff2fc0bb34b3d.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/all-india-air.webp",
            district = "Chennai",
            badge = "101.4 FM",
            featured = true,
            backupUrls = listOf("https://air.pc.cdn.bitgravity.com/air/live/pbaudio024/chunklist.m3u8"),
        ),
        RadioStation(
            id = "${RADIO_PREFIX}club_mirchi_live",
            name = "Club Mirchi Live",
            subtitle = "Mirchi Party Hits · HLS Live",
            streamUrl = "https://mirchiplaylive.akamaized.net/hls/live/2036929-b/MUM/CLUBMI_Auto.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radio-mirchi-tamil.jpg",
            district = "Global Hits",
            badge = "MIRCHI CLUB",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}mirchi_1024_live",
            name = "Mirchi FM 102.4 Live",
            subtitle = "Mirchi Hits · MP3 Live",
            streamUrl = "https://eu8.fastcast4u.com/proxy/clyedupq?mp=/1",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radio-mirchi.webp",
            district = "Global Hits",
            badge = "102.4 MIRCHI",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}gilli_894_tamil",
            name = "Gilli 89.4 / 106.5 Tamil",
            subtitle = "Tamil Hits · 128kbps Live",
            streamUrl = "https://centova.aarenworld.com/proxy/894tamilfm/stream",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radiogilli1.png",
            district = "Global Hits",
            badge = "GILLI FM",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}spb_hits_fm",
            name = "SPB Evergreen Hits FM",
            subtitle = "Tamil Classics · Live MP3",
            streamUrl = "https://stream.zeno.fm/9adkzdcqi4jvv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/City-S.P.-Balasubrahmanyam-Hits.png",
            district = "Global Hits",
            badge = "SPB HITS",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}love_guru_tamil",
            name = "Love Guru Tamil FM",
            subtitle = "Romantic Tamil Hits · Live MP3",
            streamUrl = "https://a10.asurahosting.com:9030/radio.mp3",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/loveguru.png",
            district = "Global Hits",
            badge = "ROMANTIC",
            featured = true,
        ),
        // Chennai District (all verified PASS[200])
        RadioStation(
            id = "${RADIO_PREFIX}chennai_vividh_bharati",
            name = "Vividh Bharati Chennai FM",
            subtitle = "Chennai, TN · AIR HLS Live",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio024/chunklist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/vividh_bharati.webp",
            district = "Chennai",
            badge = "AIR CHENNAI",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}chennai_air_pc",
            name = "AIR Chennai Primary Channel",
            subtitle = "Chennai, TN · AIR HLS Live",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio025/playlist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/air-chennai-pc.jpg",
            district = "Chennai",
            badge = "720 KHZ",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}chennai_friends_tamil",
            name = "Num / Friends Tamil FM",
            subtitle = "Chennai, TN · 128kbps MP3",
            streamUrl = "https://usa15.fastcast4u.com/proxy/tammus00?mp=/;",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/num-tamil-radio.webp",
            district = "Chennai",
            badge = "CHENNAI",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}chennai_amuthu",
            name = "Tamil Amuthu Chennai",
            subtitle = "Chennai, TN · Live MP3",
            streamUrl = "https://stream.zeno.fm/k9e5pmbktp8uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/tamilamidhuchennai.png",
            district = "Chennai",
            badge = "CHENNAI",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}iyalisai_tamil",
            name = "Iyalisai Tamil FM",
            subtitle = "Chennai, TN · Nonstop MP3",
            streamUrl = "https://radio.iyalisai.top/listen/tamil/songs.mp3",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/iYaliSai-150x150.webp",
            district = "Chennai",
            badge = "TAMIL FM",
        ),
        // Madurai District (all verified PASS[200])
        RadioStation(
            id = "${RADIO_PREFIX}madurai_air_fm",
            name = "AIR Madurai 103.3 FM",
            subtitle = "Madurai, TN · AIR HLS Live",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio126/chunklist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/air-madurai.jpg",
            district = "Madurai",
            badge = "103.3 MADURAI",
            backupUrls = listOf("https://radio.wavespb.com/live/5c28fdbb318c1f13/5c28fdbb318c1f13.m3u8"),
        ),
        RadioStation(
            id = "${RADIO_PREFIX}madurai_air_am",
            name = "AIR Madurai AM 1269 PC",
            subtitle = "Madurai, TN · AIR Primary HLS",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio127/chunklist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/akashvanimadurai.jpg",
            district = "Madurai",
            badge = "1269 KHZ",
            backupUrls = listOf("https://radio.wavespb.com/live/f910c4cf0415b953/f910c4cf0415b953.m3u8"),
        ),
        RadioStation(
            id = "${RADIO_PREFIX}madurai_ss_fm",
            name = "SS Madurai Tamil FM",
            subtitle = "Madurai, TN · Live MP3",
            streamUrl = "https://stream.zeno.fm/3dact43wqg0uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/Madurai.png",
            district = "Madurai",
            badge = "MADURAI",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}madurai_natham_fm",
            name = "Natham City FM Madurai",
            subtitle = "Madurai / Dindigul · Live MP3",
            streamUrl = "https://server1.mahamediacast.com/proxy/nathamcityfm/stream",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/Madurai.png",
            district = "Madurai",
            badge = "MADURAI REGION",
        ),
        // Coimbatore District
        RadioStation(
            id = "${RADIO_PREFIX}coimbatore_air_fm",
            name = "AIR Coimbatore Rainbow 103.0",
            subtitle = "Coimbatore, TN · AIR HLS Live",
            streamUrl = "https://radio.wavespb.com/live/3622d8d5aa1809b2/3622d8d5aa1809b2.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/air-coimbatore.jpg",
            district = "Coimbatore",
            badge = "103.0 KOVAI",
            backupUrls = listOf("https://radio.wavespb.com/live/a6eec8ec7d6ee49d/a6eec8ec7d6ee49d.m3u8"),
        ),
        RadioStation(
            id = "${RADIO_PREFIX}coimbatore_air_am",
            name = "AIR Coimbatore Primary 999",
            subtitle = "Coimbatore, TN · AIR HLS Live",
            streamUrl = "https://radio.wavespb.com/live/a6eec8ec7d6ee49d/a6eec8ec7d6ee49d.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/air-coimbatore.jpg",
            district = "Coimbatore",
            badge = "999 KHZ",
        ),
        // Trichy & Sivakasi District
        RadioStation(
            id = "${RADIO_PREFIX}trichy_amuthu_fm",
            name = "Tamil Amuthu Mellisai Trichy",
            subtitle = "Trichy, TN · Live MP3",
            streamUrl = "https://stream.zeno.fm/bfh4ywts2f8uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/tamilamudhumelisai.png",
            district = "Trichy",
            badge = "TRICHY",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}sivakasi_amuthu_fm",
            name = "Tamil Amuthu Sivakasi FM",
            subtitle = "Virudhunagar / Trichy · MP3",
            streamUrl = "https://stream.zeno.fm/nxggffwgtp8uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/tamilamidhuchennai.png",
            district = "Trichy",
            badge = "SOUTH TN",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}tamizha_fm",
            name = "Tamizha FM Trichy",
            subtitle = "Tamil Nadu · Live MP3",
            streamUrl = "https://c22.radioboss.fm:8832/stream",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/tamizha.png",
            district = "Trichy",
            badge = "TAMIZHA FM",
        ),
        // Tirunelveli & Nagercoil
        RadioStation(
            id = "${RADIO_PREFIX}tirunelveli_air_fm",
            name = "AIR Tirunelveli Rainbow FM",
            subtitle = "Tirunelveli, TN · AIR HLS Live",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio062/chunklist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/airtirunelveli.jpg",
            district = "Tirunelveli",
            badge = "TIRUNELVELI",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}nagercoil_air_fm",
            name = "AIR Nagercoil Kumari 101.0 FM",
            subtitle = "Kanyakumari, TN · AIR HLS Live",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio129/chunklist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/air-nagercoil-kumari-fm.jpg",
            district = "Tirunelveli",
            badge = "101.0 KUMARI",
            backupUrls = listOf("https://radio.wavespb.com/live/10c64309264eb009/10c64309264eb009.m3u8"),
        ),
        // Puducherry, Karaikal & Kodaikanal
        RadioStation(
            id = "${RADIO_PREFIX}puducherry_rainbow_fm",
            name = "AIR Rainbow Puducherry 102.8",
            subtitle = "Puducherry · AIR HLS Live",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio098/chunklist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/airpuduceri.jpg",
            district = "Puducherry",
            badge = "102.8 PUDUCHERRY",
            backupUrls = listOf("https://radio.wavespb.com/live/6b93ba50696fddcd/6b93ba50696fddcd.m3u8"),
        ),
        RadioStation(
            id = "${RADIO_PREFIX}karaikal_air_fm",
            name = "AIR Karaikal 100.3 FM",
            subtitle = "Karaikal, TN · AIR HLS Live",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio050/playlist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/akashvanikaraikal.jpg",
            district = "Puducherry",
            badge = "100.3 KARAIKAL",
            backupUrls = listOf("https://radio.wavespb.com/live/51065e9e2f00e83e/51065e9e2f00e83e.m3u8"),
        ),
        RadioStation(
            id = "${RADIO_PREFIX}karaikal_nesaganam",
            name = "Nesaganam Karaikal FM",
            subtitle = "Karaikal, TN · Live MP3",
            streamUrl = "https://usa9.fastcast4u.com/proxy/nesaganam?mp=/1",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/karaikal.jpg",
            district = "Puducherry",
            badge = "KARAIKAL",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}kodaikanal_air_fm",
            name = "Akashvani Kodaikanal 100.5",
            subtitle = "Dindigul / Kodaikanal · AIR HLS",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio051/playlist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/akashvanikodaikal.jpg",
            district = "Puducherry",
            badge = "100.5 KODAI",
            backupUrls = listOf("https://radio.wavespb.com/live/eef8fc0421c2cc48/eef8fc0421c2cc48.m3u8"),
        ),
        // Global Tamil Hits (all verified PASS[200])
        RadioStation(
            id = "${RADIO_PREFIX}sooriyan_fm_sl",
            name = "Sooriyan FM 103.4",
            subtitle = "Colombo Tamil · 128kbps MP3",
            streamUrl = "https://radio.lotustechnologieslk.net:8006/;stream.mp3",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/sooriyan.webp",
            district = "Global Hits",
            badge = "103.4 FM",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}shakthi_fm_sl",
            name = "Shakthi FM 103.9",
            subtitle = "Colombo Tamil · AAC+ Live",
            streamUrl = "https://mbc.thestreamtech.com:8086/stream",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/shakthi.png",
            district = "Global Hits",
            badge = "103.9 FM",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}lankasri_fm",
            name = "Lankasri Tamil FM",
            subtitle = "Global Tamil · Live MP3",
            streamUrl = "https://rbx2.hnux.com/http://5984.cloudrad.io:8032/;stream.mp3",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/lankashri.png",
            district = "Global Hits",
            badge = "LANKASRI",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}oli_968_sg",
            name = "Oli 96.8 Singapore Tamil",
            subtitle = "Singapore · AAC+ Live",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/OLI968FMAAC.aac",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/New_Logo_Oli_96.8Fm.jpg",
            district = "Global Hits",
            badge = "96.8 SG",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}sun_tamil_radio",
            name = "Sun Tamil Hits Radio",
            subtitle = "Global Tamil Hits · AAC Live",
            streamUrl = "https://stream.zeno.fm/yavek61461zuv.aac",
            artworkUrl = "https://liveradios.in/wp-content/uploads/suntamilradio.jpg",
            district = "Global Hits",
            badge = "HITS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}tamil_90s_melodies",
            name = "90s Tamil Melodies HD",
            subtitle = "90s Classics · AAC Live",
            streamUrl = "https://stream.zeno.fm/tqnws2eafwzuv.aac",
            artworkUrl = "https://liveradios.in/wp-content/uploads/90hd.jpg",
            district = "Global Hits",
            badge = "90S HITS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}tamil_80s_hits",
            name = "80s Tamil Evergreen Hits",
            subtitle = "Global Classics · AAC Live",
            streamUrl = "https://stream.zeno.fm/48w230kx8vzuv.aac",
            artworkUrl = "https://liveradios.in/wp-content/uploads/80slogo.jpg",
            district = "Global Hits",
            badge = "80S TAMIL",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}evergreen_tamil_fm",
            name = "Evergreen Tamil Radio",
            subtitle = "All-Time Hits · Live MP3",
            streamUrl = "https://stream.zeno.fm/2fhh49f3zf8uv",
            artworkUrl = "https://liveradios.in/wp-content/uploads/evergreen-tamil-radio.jpg",
            district = "Global Hits",
            badge = "EVERGREEN",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_vaanam",
            name = "Radio Vaanam Tamil",
            subtitle = "Global Tamil · 128kbps MP3",
            streamUrl = "https://fra-ranger01.dedicateware.com:8008/stream",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/tamizha.png",
            district = "Global Hits",
            badge = "VAANAM",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}tamil_panpalai",
            name = "Tamil Panpalai India",
            subtitle = "Tamil Culture & Hits · Live",
            streamUrl = "https://tamilpanpalai.radioca.st/ind",
            artworkUrl = "https://liveradios.in/wp-content/uploads/Tamil-Panpalai.jpg",
            district = "Global Hits",
            badge = "PANPALAI",
        ),
    )

    private val CURATED_FLAC_STATIONS = listOf(
        RadioStation(
            id = "${RADIO_PREFIX}radio_paradise_flac",
            name = "Radio Paradise Main FLAC",
            subtitle = "Eclectic Mix · 16-bit/44.1kHz Ogg-FLAC",
            streamUrl = "https://stream.radioparadise.com/flac",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_paradise_mellow_flac",
            name = "Radio Paradise Mellow FLAC",
            subtitle = "Mellow Mix · 16-bit/44.1kHz Ogg-FLAC",
            streamUrl = "https://stream.radioparadise.com/mellow-flac",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_paradise_rock_flac",
            name = "Radio Paradise Rock FLAC",
            subtitle = "Rock Mix · 16-bit/44.1kHz Ogg-FLAC",
            streamUrl = "https://stream.radioparadise.com/rock-flac",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_paradise_global_flac",
            name = "Radio Paradise Global FLAC",
            subtitle = "Global Mix · 16-bit/44.1kHz Ogg-FLAC",
            streamUrl = "https://stream.radioparadise.com/global-flac",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}newage_radio_gr_flac",
            name = "New Age Radio GR FLAC",
            subtitle = "Ambient & New Age · Ogg-FLAC",
            streamUrl = "https://stream.newageradio.gr:8020/radio.flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}newage_jazz_flac",
            name = "New Age Jazz FLAC",
            subtitle = "Jazz · Ogg-FLAC",
            streamUrl = "https://stream.newageradio.gr/listen/jazz/radio.flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}newage_hq_flac",
            name = "New Age HQ FLAC",
            subtitle = "Chill & Electronic · Ogg-FLAC",
            streamUrl = "https://stream.newageradio.gr/listen/hq/radio.flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}bailrigg_fm_flac",
            name = "Bailrigg FM Lancaster FLAC",
            subtitle = "UK Indie & Campus · Ogg-FLAC",
            streamUrl = "https://bfm-live.lancs.ac.uk/listen/bfm/flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}budapest_rock_flac",
            name = "Budapest Rock FLAC",
            subtitle = "Rock · Ogg-FLAC",
            streamUrl = "https://s2.audiostream.hu/bdpstrock_FLAC",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}blueswave_flac",
            name = "BluesWave Radio FLAC",
            subtitle = "Blues · Ogg-FLAC",
            streamUrl = "https://blueswave.radio:8100/FlacBlues",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}c9_radio_flac",
            name = "C9 Radio Ogg-FLAC",
            subtitle = "France · Ogg-FLAC",
            streamUrl = "https://stream.c9.fr/c9radio-flac.ogg",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}cesnet_cro3_flac",
            name = "CRo 3 Vltava Classical FLAC",
            subtitle = "Czech Radio Classical · Ogg-FLAC",
            streamUrl = "https://amp.cesnet.cz:8443/cro3.flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}cesnet_cro_ddur_flac",
            name = "CRo D-Dur Classical FLAC",
            subtitle = "Czech Radio D-Dur · Ogg-FLAC",
            streamUrl = "https://amp.cesnet.cz:8443/cro-d-dur.flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}cesnet_cro_jazz_flac",
            name = "CRo Jazz FLAC",
            subtitle = "Czech Radio Jazz · Ogg-FLAC",
            streamUrl = "https://amp.cesnet.cz:8443/cro-jazz.flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}cesnet_cro_wave_flac",
            name = "CRo Radio Wave FLAC",
            subtitle = "Alternative & Electronic · Ogg-FLAC",
            streamUrl = "https://amp.cesnet.cz:8443/cro-radio-wave.flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}zetcast_flac",
            name = "Zetcast FLAC",
            subtitle = "Electronic · Ogg-FLAC",
            streamUrl = "http://cdn1.zetcast.net/flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}dancewave_flac",
            name = "DanceWave Ogg-FLAC",
            subtitle = "Club & Dance · Ogg-FLAC",
            streamUrl = "http://dancewave.online/dance.flac.ogg",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}dancewave_retro_flac",
            name = "Retro DanceWave Ogg-FLAC",
            subtitle = "80s/90s Dance · Ogg-FLAC",
            streamUrl = "http://retro.dancewave.online/retrodance.flac.ogg",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}easyradio_bg_flac",
            name = "EasyRadio BG FLAC",
            subtitle = "Easy Listening · Ogg-FLAC",
            streamUrl = "http://live.easyradio.bg/flac",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}sweetfm_flac",
            name = "Sweet FM Forever Arc FLAC",
            subtitle = "Pop & Classics · Ogg-FLAC",
            streamUrl = "http://stream.sweetfm.fr:8000/flac-forever-arc",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC LOSSLESS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}95bfm_auckland",
            name = "95bFM Auckland",
            subtitle = "New Zealand Indie · Live Stream",
            streamUrl = "https://streams.95bfm.com/stream112",
            artworkUrl = null,
            district = "Global Hits",
            badge = "FLAC RADIO",
        ),
    )

    private val CURATED_INDIA_STATIONS = listOf(
        RadioStation(
            id = "${RADIO_PREFIX}air_vividh_bharati",
            name = "AIR Vividh Bharati",
            subtitle = "All India Radio · Live HLS",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio001/playlist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/vividh_bharati.webp",
            badge = "AIR NATIONAL",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}filmy_mirchi_live",
            name = "Filmy Mirchi Hits",
            subtitle = "India Hits · Live MP3",
            streamUrl = "https://stream-142.zeno.fm/6n6ewddtad0uv",
            artworkUrl = "https://onlineradiohub.com/wp-content/uploads/2023/05/filmy-mirchi-hindi.jpg",
            badge = "FILMY MIRCHI",
        ),
    )
}
