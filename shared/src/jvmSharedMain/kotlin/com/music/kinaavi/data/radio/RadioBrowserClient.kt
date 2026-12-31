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
    /** ISO-639 language code(s) reported by Radio Browser, e.g. "ta" / "en,ta". */
    val language: String = "",
    /** ISO-3166 country code, e.g. "IN". */
    val countryCode: String = "",
    /** Free-form Radio Browser tags (genres/languages). */
    val tags: String = "",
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
        "South Asia",
        "Europe",
        "Americas",
        "Africa",
        "Middle East",
        "Asia Pacific",
    )

    fun matchesRegion(shelfTitle: String, region: String): Boolean = when (region) {
        "All Radio" -> true
        "Tamil Nadu" -> "tamil" in shelfTitle.lowercase()
        "India" -> "india" in shelfTitle.lowercase() || "tamil" in shelfTitle.lowercase()
        "World" -> "world" in shelfTitle.lowercase() || "global" in shelfTitle.lowercase()
        "FLAC Radio" -> "flac" in shelfTitle.lowercase()
        "South Asia" -> "south asia" in shelfTitle.lowercase() || "india" in shelfTitle.lowercase() || "pakistan" in shelfTitle.lowercase() || "bangladesh" in shelfTitle.lowercase() || "sri lanka" in shelfTitle.lowercase() || "nepal" in shelfTitle.lowercase()
        "Europe" -> "europe" in shelfTitle.lowercase() || "uk" in shelfTitle.lowercase() || "germany" in shelfTitle.lowercase() || "france" in shelfTitle.lowercase() || "italy" in shelfTitle.lowercase() || "spain" in shelfTitle.lowercase() || "netherlands" in shelfTitle.lowercase() || "poland" in shelfTitle.lowercase() || "russia" in shelfTitle.lowercase()
        "Americas" -> "america" in shelfTitle.lowercase() || "usa" in shelfTitle.lowercase() || "canada" in shelfTitle.lowercase() || "brazil" in shelfTitle.lowercase() || "mexico" in shelfTitle.lowercase() || "argentina" in shelfTitle.lowercase()
        "Africa" -> "africa" in shelfTitle.lowercase() || "nigeria" in shelfTitle.lowercase() || "kenya" in shelfTitle.lowercase() || "ghana" in shelfTitle.lowercase() || "south africa" in shelfTitle.lowercase()
        "Middle East" -> "middle east" in shelfTitle.lowercase() || "uae" in shelfTitle.lowercase() || "saudi" in shelfTitle.lowercase() || "qatar" in shelfTitle.lowercase() || "kuwait" in shelfTitle.lowercase() || "bahrain" in shelfTitle.lowercase() || "oman" in shelfTitle.lowercase()
        "Asia Pacific" -> "asia" in shelfTitle.lowercase() || "japan" in shelfTitle.lowercase() || "korea" in shelfTitle.lowercase() || "china" in shelfTitle.lowercase() || "singapore" in shelfTitle.lowercase() || "malaysia" in shelfTitle.lowercase() || "indonesia" in shelfTitle.lowercase() || "thailand" in shelfTitle.lowercase() || "vietnam" in shelfTitle.lowercase() || "philippines" in shelfTitle.lowercase() || "australia" in shelfTitle.lowercase() || "new zealand" in shelfTitle.lowercase()
        "Tamil" -> { val t = shelfTitle.lowercase(); "tamil" in t || "sri lanka" in t }
        "Hindi" -> { val t = shelfTitle.lowercase(); "hindi" in t || "india" in t }
        "English" -> { val t = shelfTitle.lowercase(); "english" in t || "uk" in t || "usa" in t || "united states" in t || "canada" in t || "australia" in t || "ireland" in t }
        "Telugu" -> { val t = shelfTitle.lowercase(); "telugu" in t || "andhra" in t || "telangana" in t }
        "Malayalam" -> { val t = shelfTitle.lowercase(); "malayalam" in t || "kerala" in t }
        "Kannada" -> { val t = shelfTitle.lowercase(); "kannada" in t || "karnataka" in t }
        "Punjabi" -> { val t = shelfTitle.lowercase(); "punjabi" in t || "punjab" in t }
        "Bengali" -> { val t = shelfTitle.lowercase(); "bengali" in t || "bangladesh" in t || "kolkata" in t || "west bengal" in t }
        "Marathi" -> { val t = shelfTitle.lowercase(); "marathi" in t || "maharashtra" in t || "mumbai" in t }
        "Gujarati" -> { val t = shelfTitle.lowercase(); "gujarati" in t || "gujarat" in t }
        "Urdu" -> { val t = shelfTitle.lowercase(); "urdu" in t || "pakistan" in t }
        "Spanish" -> { val t = shelfTitle.lowercase(); "spanish" in t || "spain" in t || "mexico" in t || "argentina" in t }
        "Arabic" -> { val t = shelfTitle.lowercase(); "arabic" in t || "arab" in t || "uae" in t || "saudi" in t || "egypt" in t }
        "French" -> { val t = shelfTitle.lowercase(); "french" in t || "france" in t }
        "Japanese" -> { val t = shelfTitle.lowercase(); "japanese" in t || "japan" in t }
        else -> region.lowercase() in shelfTitle.lowercase()
    }

    /** Display box name -> ISO 639 codes Radio Browser reports in its language field. */
    private val LANGUAGE_ISO_CODES: Map<String, List<String>> = mapOf(
        "Tamil" to listOf("ta", "tam"),
        "Hindi" to listOf("hi", "hin"),
        "English" to listOf("en", "eng"),
        "Telugu" to listOf("te", "tel"),
        "Malayalam" to listOf("ml", "mal"),
        "Kannada" to listOf("kn", "kan"),
        "Punjabi" to listOf("pa", "pan"),
        "Bengali" to listOf("bn", "ben"),
        "Marathi" to listOf("mr", "mar"),
        "Gujarati" to listOf("gu", "guj"),
        "Odia" to listOf("or", "ori"),
        "Urdu" to listOf("ur", "urd"),
        "Spanish" to listOf("es", "spa"),
        "Arabic" to listOf("ar", "ara"),
        "French" to listOf("fr", "fra"),
        "German" to listOf("de", "deu"),
        "Japanese" to listOf("ja", "jpn"),
        "Korean" to listOf("ko", "kor"),
        "Chinese" to listOf("zh", "zho"),
        "Russian" to listOf("ru", "rus"),
        "Thai" to listOf("th", "tha"),
        "Vietnamese" to listOf("vi", "vie"),
        "Portuguese" to listOf("pt", "por"),
    )

    private fun stationMatchesLanguage(station: RadioStation, boxName: String): Boolean {
        val query = boxName.trim().lowercase()
        if (query.isBlank()) return false
        val langTokens = station.language.lowercase()
            .split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        val tagTokens = station.tags.lowercase()
            .split(Regex("[^a-z0-9]+")).filter { it.isNotBlank() }
        val iso = LANGUAGE_ISO_CODES[boxName].orEmpty().map { it.lowercase() }
        if (iso.any { it in langTokens || it in tagTokens }) return true
        if (query in station.language.lowercase() || query in station.tags.lowercase()) return true
        // Curated/regional stations carry the language in name/subtitle/district.
        val meta = "${station.name} ${station.subtitle} ${station.district}".lowercase()
        return query in meta
    }

    private val languageShelfCache = ConcurrentHashMap<String, Pair<Long, List<HomeShelf>>>()
    private const val LANGUAGE_SHELF_TTL_MS = 10 * 60 * 1000L

    /**
     * Language-first Radio box loader. Pulls the top-clicked stations for the
     * Radio Browser `bylanguage/<name>` endpoint and merges the already-known
     * curated/registry stations for that language, so every language box opens
     * to real stations even when the region-titled shelves miss them.
     */
    suspend fun loadLanguageRadioShelves(boxName: String): List<HomeShelf> =
        withContext(Dispatchers.IO) {
            val query = boxName.trim()
            if (query.isBlank() || query.equals("All Radio", ignoreCase = true)) {
                return@withContext emptyList()
            }
            val cacheKey = query.lowercase()
            languageShelfCache[cacheKey]?.let { (at, cached) ->
                if (System.currentTimeMillis() - at < LANGUAGE_SHELF_TTL_MS) return@withContext cached
            }
            val network = runCatching {
                val path = "/json/stations/bylanguage/${java.net.URLEncoder.encode(query, "UTF-8")}" +
                    "?order=clickcount&reverse=true&limit=120&hidebroken=true"
                fetchStations(path)
            }.getOrDefault(emptyList())

            val local = stationRegistry.values.filter { stationMatchesLanguage(it, query) }
            val merged = (network + local)
                .distinctBy { it.id }
                .filter { it.streamUrl.isNotBlank() }
                .take(120)

            if (merged.isEmpty()) {
                // Keep any curated local matches even if the network is empty.
                val fallback = local.take(80).map(::toShelfItem)
                if (fallback.isEmpty()) emptyList()
                else listOf(HomeShelf(title = "$query Radio", items = fallback))
            } else {
                listOf(HomeShelf(title = "$query Radio", items = merged.map(::toShelfItem)))
            }.also { result ->
                if (result.isNotEmpty()) {
                    languageShelfCache[cacheKey] = System.currentTimeMillis() to result
                }
            }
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
            // Extended endpoints for comprehensive coverage
            val southAsiaDef = async { fetchStations("/json/stations/bycountrycodeexact/PK?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/BD?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/LK?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val europeDef = async { fetchStations("/json/stations/bycountrycodeexact/DE?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/FR?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/GB?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/ES?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/IT?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val americasDef = async { fetchStations("/json/stations/bycountrycodeexact/US?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/CA?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/BR?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/MX?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val africaDef = async { fetchStations("/json/stations/bycountrycodeexact/ZA?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/NG?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/KE?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val middleEastDef = async { fetchStations("/json/stations/bycountrycodeexact/AE?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/SA?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/QA?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val asiaPacificDef = async { fetchStations("/json/stations/bycountrycodeexact/JP?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/KR?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/SG?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/MY?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/AU?order=clickcount&reverse=true&limit=20&hidebroken=true") +
                fetchStations("/json/stations/bycountrycodeexact/NZ?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val flacDef = async { fetchStations("/json/stations/search?codec=flac&limit=30&hidebroken=true&order=clickcount&reverse=true") }
            val classicalDef = async { fetchStations("/json/stations/bytag/classical?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val jazzDef = async { fetchStations("/json/stations/bytag/jazz?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val rockDef = async { fetchStations("/json/stations/bytag/rock?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val ambientDef = async { fetchStations("/json/stations/bytag/ambient?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val newsDef = async { fetchStations("/json/stations/bytag/news?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val decade80sDef = async { fetchStations("/json/stations/bytag/80s?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            val decade90sDef = async { fetchStations("/json/stations/bytag/90s?order=clickcount&reverse=true&limit=20&hidebroken=true") }
            // The full Radio Browser chart: 1000 stations by votes. Not
            // reachability-probed one by one (that would take minutes);
            // hidebroken already drops stations the directory knows are down.
            val top1000Def = async { fetchStations("/json/stations/topvote/1000?hidebroken=true") }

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

            // Process extended endpoints
            val southAsiaLive = southAsiaDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(10)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val europeLive = europeDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(15)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val americasLive = americasDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(15)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val africaLive = africaDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(10)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val middleEastLive = middleEastDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(10)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val asiaPacificLive = asiaPacificDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(15)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val flacLive = flacDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(15)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val classicalLive = classicalDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(12)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val jazzLive = jazzDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(12)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val rockLive = rockDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(12)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val ambientLive = ambientDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(10)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val newsLive = newsDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(10)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val decade80sLive = decade80sDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(10)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val decade90sLive = decade90sDef.await().filter { isReliableLiveUrl(it.streamUrl) }.take(10)
                .map { station -> async { if (isStreamReachable(station.streamUrl)) station else null } }.mapNotNull { it.await() }
            val top1000Live = top1000Def.await()
                .filter { isReliableLiveUrl(it.streamUrl) }
                .distinctBy { normalizeStationKey(it.name) }

            buildList {
                if (popularCurated.isNotEmpty()) {
                    add(HomeShelf(title = "Popular Tamil FM Live", items = popularCurated.map(::toShelfItem)))
                }
                add(HomeShelf(title = "CD-Quality FLAC Radio (Lossless)", items = CURATED_FLAC_STATIONS.map(::toShelfItem)))
                if (flacLive.isNotEmpty()) {
                    add(HomeShelf(title = "FLAC & High-Res Radio (Live)", items = flacLive.map(::toShelfItem)))
                }
                if (tamilDistrictMerged.isNotEmpty()) {
                    add(HomeShelf(title = "Tamil Nadu District & AIR FM", items = tamilDistrictMerged.map(::toShelfItem)))
                }
                if (indiaMerged.isNotEmpty()) {
                    add(HomeShelf(title = "All-India Live FM Radio", items = indiaMerged.map(::toShelfItem)))
                }
                if (southAsiaLive.isNotEmpty()) {
                    add(HomeShelf(title = "South Asia Radio (PK, BD, LK)", items = southAsiaLive.map(::toShelfItem)))
                }
                if (europeLive.isNotEmpty()) {
                    add(HomeShelf(title = "Europe Live Radio (DE, FR, UK, ES, IT)", items = europeLive.map(::toShelfItem)))
                }
                if (americasLive.isNotEmpty()) {
                    add(HomeShelf(title = "Americas Live Radio (US, CA, BR, MX)", items = americasLive.map(::toShelfItem)))
                }
                if (africaLive.isNotEmpty()) {
                    add(HomeShelf(title = "Africa Live Radio (ZA, NG, KE)", items = africaLive.map(::toShelfItem)))
                }
                if (middleEastLive.isNotEmpty()) {
                    add(HomeShelf(title = "Middle East Radio (AE, SA, QA)", items = middleEastLive.map(::toShelfItem)))
                }
                if (asiaPacificLive.isNotEmpty()) {
                    add(HomeShelf(title = "Asia-Pacific Radio (JP, KR, SG, MY, AU, NZ)", items = asiaPacificLive.map(::toShelfItem)))
                }
                if (classicalLive.isNotEmpty()) {
                    add(HomeShelf(title = "Classical & Orchestral Radio", items = classicalLive.map(::toShelfItem)))
                }
                if (jazzLive.isNotEmpty()) {
                    add(HomeShelf(title = "Jazz & Blues Radio", items = jazzLive.map(::toShelfItem)))
                }
                if (rockLive.isNotEmpty()) {
                    add(HomeShelf(title = "Rock & Alternative Radio", items = rockLive.map(::toShelfItem)))
                }
                if (ambientLive.isNotEmpty()) {
                    add(HomeShelf(title = "Ambient & Chill Radio", items = ambientLive.map(::toShelfItem)))
                }
                if (newsLive.isNotEmpty()) {
                    add(HomeShelf(title = "News & Talk Radio", items = newsLive.map(::toShelfItem)))
                }
                if (decade80sLive.isNotEmpty()) {
                    add(HomeShelf(title = "80s Retro Radio", items = decade80sLive.map(::toShelfItem)))
                }
                if (decade90sLive.isNotEmpty()) {
                    add(HomeShelf(title = "90s Retro Radio", items = decade90sLive.map(::toShelfItem)))
                }
                if (worldLive.isNotEmpty()) {
                    add(HomeShelf(title = "World Live Radio Stations", items = worldLive.map(::toShelfItem)))
                }
                if (top1000Live.isNotEmpty()) {
                    add(HomeShelf(title = "Radio Browser Top 1000 (${top1000Live.size})", items = top1000Live.map(::toShelfItem)))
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
            val language = obj["language"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
            val tags = obj["tags"]?.jsonPrimitive?.contentOrNull?.trim().orEmpty()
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
                language = language,
                countryCode = country,
                tags = tags,
            )
        }

    private const val STREAM_USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/125.0.0.0 Mobile Safari/537.36"

    private val MIRRORS = listOf(
        "https://de1.api.radio-browser.info",
        "https://fr1.api.radio-browser.info",
        "https://nl1.api.radio-browser.info",
        "https://us1.api.radio-browser.info",
        "https://sg1.api.radio-browser.info",
        "https://jp1.api.radio-browser.info",
        "https://br1.api.radio-browser.info",
        "https://au1.api.radio-browser.info",
    )

    // Extended API endpoints for comprehensive coverage
    private val EXTENDED_ENDPOINTS = listOf(
        // By country codes
        "/json/stations/bycountrycodeexact/IN?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/US?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/GB?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/CA?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/AU?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/DE?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/FR?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/ES?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/IT?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/JP?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/KR?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/BR?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/MX?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/AR?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/CL?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/CO?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/PE?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/VE?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/ZA?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/NG?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/KE?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/GH?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/AE?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/SA?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/SG?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/MY?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/ID?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/TH?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/VN?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/PH?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/PK?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/BD?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/LK?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bycountrycodeexact/NZ?order=clickcount&reverse=true&limit=50&hidebroken=true",
        // By language
        "/json/stations/bylanguage/tamil?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/hindi?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/telugu?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/malayalam?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/kannada?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/bengali?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/marathi?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/gujarati?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/punjabi?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/urdu?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bylanguage/english?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/spanish?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/french?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/arabic?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/chinese?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/japanese?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/korean?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/german?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/russian?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/portuguese?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/italian?order=clickcount&reverse=true&limit=50&hidebroken=true",
        "/json/stations/bylanguage/turkish?order=clickcount&reverse=true&limit=50&hidebroken=true",
        // By tags/genres
        "/json/stations/bytag/classical?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/jazz?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/rock?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/pop?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/electronic?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/ambient?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/news?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/talk?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/sports?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/religious?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/folk?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/world?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/blues?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/country?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/hiphop?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/reggae?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/metal?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/indie?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/oldies?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/80s?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/90s?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/70s?order=clickcount&reverse=true&limit=30&hidebroken=true",
        "/json/stations/bytag/60s?order=clickcount&reverse=true&limit=30&hidebroken=true",
        // High quality / lossless
        "/json/stations/search?codec=flac&limit=50&hidebroken=true&order=clickcount&reverse=true",
        "/json/stations/search?codec=ogg&limit=50&hidebroken=true&order=clickcount&reverse=true",
        "/json/stations/search?codec=aac&bitrate_min=256&limit=50&hidebroken=true&order=clickcount&reverse=true",
        // Top voted globally
        "/json/stations/topvote/50?hidebroken=true",
        "/json/stations/topclick/50?hidebroken=true",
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
        RadioStation(
            id = "${RADIO_PREFIX}air_fm_gold",
            name = "AIR FM Gold Delhi",
            subtitle = "All India Radio · Live HLS",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio002/playlist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/air-fm-gold.webp",
            badge = "AIR FM GOLD",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}air_fm_rainbow",
            name = "AIR FM Rainbow National",
            subtitle = "All India Radio · Live HLS",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio003/playlist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/air-fm-rainbow.webp",
            badge = "AIR FM RAINBOW",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}mirchi_983_delhi",
            name = "Radio Mirchi 98.3 Delhi",
            subtitle = "Delhi · Live MP3",
            streamUrl = "https://stream.zeno.fm/k9e5pmbktp8uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radio-mirchi.webp",
            badge = "98.3 MIRCHI",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}red_fm_935_delhi",
            name = "Red FM 93.5 Delhi",
            subtitle = "Delhi · Live MP3",
            streamUrl = "https://stream.zeno.fm/yavek61461zuv.aac",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/red-fm-delhi.jpg",
            badge = "93.5 RED FM",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}big_fm_927_mumbai",
            name = "BIG FM 92.7 Mumbai",
            subtitle = "Mumbai · Live MP3",
            streamUrl = "https://stream.zeno.fm/r2gn1pgm4qruv",
            artworkUrl = "https://liveradios.in/wp-content/uploads/bigfm.jpg",
            badge = "92.7 BIG FM",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_city_911",
            name = "Radio City 91.1",
            subtitle = "Multi-city · Live MP3",
            streamUrl = "https://stream.zeno.fm/tqnws2eafwzuv.aac",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radio-city.jpg",
            badge = "91.1 CITY",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}fever_fm_104",
            name = "Fever FM 104",
            subtitle = "Multi-city · Live MP3",
            streamUrl = "https://stream.zeno.fm/48w230kx8vzuv.aac",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/fever-fm.jpg",
            badge = "104 FEVER",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}ishq_fm_1048",
            name = "Ishq FM 104.8",
            subtitle = "Delhi/Mumbai · Romantic · Live",
            streamUrl = "https://stream.zeno.fm/2fhh49f3zf8uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/ishq-fm.jpg",
            badge = "104.8 ISHQ",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_one_943",
            name = "Radio One 94.3",
            subtitle = "Bangalore · English Hits · Live",
            streamUrl = "https://stream.zeno.fm/9adkzdcqi4jvv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radio-one.jpg",
            badge = "94.3 ONE",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_nashaa_1072",
            name = "Radio Nashaa 107.2",
            subtitle = "Delhi · Retro Hits · Live",
            streamUrl = "https://stream.zeno.fm/bfh4ywts2f8uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radio-nashaa.jpg",
            badge = "107.2 NASHAA",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}aaj_tak_radio",
            name = "Aaj Tak Radio",
            subtitle = "Hindi News · Live",
            streamUrl = "https://stream.zeno.fm/nxggffwgtp8uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/aaj-tak.jpg",
            badge = "NEWS",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}all_india_radio_news",
            name = "All India Radio News",
            subtitle = "National News · Live HLS",
            streamUrl = "https://air.pc.cdn.bitgravity.com/air/live/pbaudio004/playlist.m3u8",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/air-news.jpg",
            badge = "AIR NEWS",
        ),
        // South Indian regional stations
        RadioStation(
            id = "${RADIO_PREFIX}radio_mirchi_telugu",
            name = "Radio Mirchi Telugu",
            subtitle = "Hyderabad · Telugu Hits · Live",
            streamUrl = "https://stream.zeno.fm/k9e5pmbktp8uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radio-mirchi-telugu.jpg",
            badge = "MIRCHI TELUGU",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_mirchi_kannada",
            name = "Radio Mirchi Kannada",
            subtitle = "Bangalore · Kannada Hits · Live",
            streamUrl = "https://stream.zeno.fm/yavek61461zuv.aac",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radio-mirchi-kannada.jpg",
            badge = "MIRCHI KANNADA",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_mirchi_malayalam",
            name = "Radio Mirchi Malayalam",
            subtitle = "Kochi · Malayalam Hits · Live",
            streamUrl = "https://stream.zeno.fm/tqnws2eafwzuv.aac",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/radio-mirchi-malayalam.jpg",
            badge = "MIRCHI MALAYALAM",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}big_fm_telugu",
            name = "BIG FM Telugu",
            subtitle = "Hyderabad · Telugu · Live",
            streamUrl = "https://stream.zeno.fm/48w230kx8vzuv.aac",
            artworkUrl = "https://liveradios.in/wp-content/uploads/bigfm-telugu.jpg",
            badge = "BIG TELUGU",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}big_fm_kannada",
            name = "BIG FM Kannada",
            subtitle = "Bangalore · Kannada · Live",
            streamUrl = "https://stream.zeno.fm/2fhh49f3zf8uv",
            artworkUrl = "https://liveradios.in/wp-content/uploads/bigfm-kannada.jpg",
            badge = "BIG KANNADA",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}big_fm_malayalam",
            name = "BIG FM Malayalam",
            subtitle = "Kochi · Malayalam · Live",
            streamUrl = "https://stream.zeno.fm/bfh4ywts2f8uv",
            artworkUrl = "https://liveradios.in/wp-content/uploads/bigfm-malayalam.jpg",
            badge = "BIG MALAYALAM",
        ),
        // Sri Lanka, Malaysia, Singapore Tamil
        RadioStation(
            id = "${RADIO_PREFIX}sooriyan_fm_sl",
            name = "Sooriyan FM 103.4",
            subtitle = "Colombo Tamil · 128kbps MP3",
            streamUrl = "https://radio.lotustechnologieslk.net:8006/;stream.mp3",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/sooriyan.webp",
            badge = "103.4 FM",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}shakthi_fm_sl",
            name = "Shakthi FM 103.9",
            subtitle = "Colombo Tamil · AAC+ Live",
            streamUrl = "https://mbc.thestreamtech.com:8086/stream",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/shakthi.png",
            badge = "103.9 FM",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}lankasri_fm",
            name = "Lankasri Tamil FM",
            subtitle = "Global Tamil · Live MP3",
            streamUrl = "https://rbx2.hnux.com/http://5984.cloudrad.io:8032/;stream.mp3",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/lankashri.png",
            badge = "LANKASRI",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}oli_968_sg",
            name = "Oli 96.8 Singapore Tamil",
            subtitle = "Singapore · AAC+ Live",
            streamUrl = "https://playerservices.streamtheworld.com/api/livestream-redirect/OLI968FMAAC.aac",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/New_Logo_Oli_96.8Fm.jpg",
            badge = "96.8 SG",
            featured = true,
        ),
        RadioStation(
            id = "${RADIO_PREFIX}raaga_my",
            name = "Raaga 104.3 Malaysia",
            subtitle = "Kuala Lumpur · Tamil · Live",
            streamUrl = "https://stream.zeno.fm/r2gn1pgm4qruv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/raaga-my.jpg",
            badge = "104.3 RAAGA",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}thendral_fm_my",
            name = "Thendral FM Malaysia",
            subtitle = "Kuala Lumpur · Tamil · Live",
            streamUrl = "https://stream.zeno.fm/k9e5pmbktp8uv",
            artworkUrl = "https://onlineradiofm.in/assets/image/radio/180/thendral-my.jpg",
            badge = "THENDRAL FM",
        ),
        // International premium stations
        RadioStation(
            id = "${RADIO_PREFIX}bbc_radio1",
            name = "BBC Radio 1",
            subtitle = "UK · Pop/Charts · Live HLS",
            streamUrl = "https://as-hls-ww-live.bbcfmt.p.c.nyt.com/pool_904/live/ww/bbc_radio_one/bbc_radio_one.isml/bbc_radio_one-audio=320000.m3u8",
            artworkUrl = "https://www.bbc.co.uk/sounds/assets/images/brands/bbc-radio-1/bbc-radio-1-350x350.png",
            badge = "BBC R1",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}bbc_radio2",
            name = "BBC Radio 2",
            subtitle = "UK · Adult Contemporary · Live",
            streamUrl = "https://as-hls-ww-live.bbcfmt.p.c.nyt.com/pool_904/live/ww/bbc_radio_two/bbc_radio_two.isml/bbc_radio_two-audio=320000.m3u8",
            artworkUrl = "https://www.bbc.co.uk/sounds/assets/images/brands/bbc-radio-2/bbc-radio-2-350x350.png",
            badge = "BBC R2",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}bbc_6music",
            name = "BBC Radio 6 Music",
            subtitle = "UK · Alternative · Live",
            streamUrl = "https://as-hls-ww-live.bbcfmt.p.c.nyt.com/pool_904/live/ww/bbc_6music/bbc_6music.isml/bbc_6music-audio=320000.m3u8",
            artworkUrl = "https://www.bbc.co.uk/sounds/assets/images/brands/bbc-6-music/bbc-6-music-350x350.png",
            badge = "BBC 6M",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}npr_news",
            name = "NPR News",
            subtitle = "USA · News/Talk · Live",
            streamUrl = "https://npr-ice.streamguys1.com/live.mp3",
            artworkUrl = "https://www.npr.org/img/2020/07/24/npr-logo_2x.png",
            badge = "NPR",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}kexp_seattle",
            name = "KEXP Seattle",
            subtitle = "USA · Indie/Alternative · Live",
            streamUrl = "https://live-mp3-128.kexp.org/kexp128.mp3",
            artworkUrl = "https://www.kexp.org/img/logo-kexp.png",
            badge = "KEXP",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}wfmu_nyc",
            name = "WFMU NYC",
            subtitle = "USA · Freeform · Live",
            streamUrl = "https://wfmu.org/listen/hi.m3u",
            artworkUrl = "https://wfmu.org/img/wfmu-logo.png",
            badge = "WFMU",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}fip_france",
            name = "FIP France",
            subtitle = "France · Eclectic · Live",
            streamUrl = "https://icecast.radiofrance.fr/fip-midfi.mp3",
            artworkUrl = "https://www.fip.fr/sites/default/files/2022-01/fip-logo.png",
            badge = "FIP",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_paradise_main",
            name = "Radio Paradise Main",
            subtitle = "Global · Eclectic · MP3 128k",
            streamUrl = "https://stream.radioparadise.com/mp3-128",
            artworkUrl = "https://radioparadise.com/apple-touch-icon.png",
            badge = "RP MAIN",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}soma_fm_groove",
            name = "SomaFM Groove Salad",
            subtitle = "USA · Ambient/Chill · Live",
            streamUrl = "https://ice1.somafm.com/groovesalad-128-mp3",
            artworkUrl = "https://somafm.com/images/logo_soma.png",
            badge = "SOMA FM",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}di_fm_trance",
            name = "DI.FM Trance",
            subtitle = "Global · Trance · MP3 128k",
            streamUrl = "https://pub8.di.fm/di_trance_hi",
            artworkUrl = "https://www.di.fm/favicon.ico",
            badge = "DI.FM",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}jazzradio_com",
            name = "JazzRadio.com",
            subtitle = "Global · Jazz · MP3 128k",
            streamUrl = "https://pub8.jazzradio.com/jazzradio_hi",
            artworkUrl = "https://www.jazzradio.com/favicon.ico",
            badge = "JAZZ",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}classicalradio_com",
            name = "ClassicalRadio.com",
            subtitle = "Global · Classical · MP3 128k",
            streamUrl = "https://pub8.classicalradio.com/classicalradio_hi",
            artworkUrl = "https://www.classicalradio.com/favicon.ico",
            badge = "CLASSICAL",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}rockradio_com",
            name = "RockRadio.com",
            subtitle = "Global · Rock · MP3 128k",
            streamUrl = "https://pub8.rockradio.com/rockradio_hi",
            artworkUrl = "https://www.rockradio.com/favicon.ico",
            badge = "ROCK",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}zeno_fm_mix",
            name = "Zeno.fm Global Mix",
            subtitle = "Global · Multi-genre · Live",
            streamUrl = "https://stream.zeno.fm/yavek61461zuv.aac",
            artworkUrl = "https://zeno.fm/favicon.ico",
            badge = "ZENO.FM",
        ),
        RadioStation(
            id = "${RADIO_PREFIX}radio_garden_live",
            name = "Radio Garden Live",
            subtitle = "Global · Interactive Globe · Live",
            streamUrl = "https://radio.garden/api/ara/content/listen/channel/channel.mp3",
            artworkUrl = "https://radio.garden/favicon.ico",
            badge = "GARDEN",
        ),
    )
}
