package com.music.kinaavi.data.radio

import com.music.kinaavi.data.Http
import com.music.kinaavi.data.model.HomeShelf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Cricfy channel source, integrated the same way the Cricfy app itself loads
 * its catalogue:
 *
 * 1. Firebase Remote Config (the Cricfy project's own config, fetched with the
 *    app's public API key / app id / package) yields the current API hosts in
 *    `cric_api1` / `cric_api2` (plus `r2_config_urls`).
 * 2. `{host}/cats.txt` is an AES-CBC (PKCS7) encrypted JSON list of provider
 *    categories (`title`, `image`, `catLink`) — decrypted with the same
 *    key/IV pairs the Cricfy client ships.
 * 3. Each provider's `catLink` serves either a plain M3U or the same
 *    embedded-key AES envelope; [decryptContent] handles both, then the
 *    shared M3U parser (with its `#EXTVLCOPT` / `#EXTHTTP` / `#KODIPROP` /
 *    pipe-parameter support) turns entries into playable channels.
 *
 * When the Cricfy host is unreachable (it rotates domains frequently), a
 * public mirror of the Cricfy sports catalogue is used instead, and remote
 * retries back off for a while so the TV tab never stalls on a dead host.
 */
object CricfyClient {

    // SECURITY: These credentials must NOT be hardcoded. Supply them via local.properties
    // (CRICFY_FIREBASE_API_KEY, CRICFY_FIREBASE_APP_ID, CRICFY_PACKAGE) or disable
    // the Cricfy source entirely. The third-party app's real keys are never shipped.
    private val FIREBASE_API_KEY get() = System.getProperty("cricfy.firebase.api.key")
        ?: System.getenv("CRICFY_FIREBASE_API_KEY")
        ?: ""
    private val FIREBASE_APP_ID get() = System.getProperty("cricfy.firebase.app.id")
        ?: System.getenv("CRICFY_FIREBASE_APP_ID")
        ?: ""
    private val CRICFY_PACKAGE get() = System.getProperty("cricfy.package")
        ?: System.getenv("CRICFY_PACKAGE")
        ?: "com.cricfy.tv"

    /** `keyHex:ivHex` AES-CBC pairs shipped with the Cricfy client. */
    private val SECRETS = listOf(
        "3368487a78594167534749382f68616d:557143766b766a656345497a38343256",
        "4d7165594743543441594b6f484b7254:6f484b725451755078387a6c386f4a2b",
    )

    /** Public, auto-updated mirror of the Cricfy-labelled sports catalogue. */
    const val PUBLIC_SPORTS_M3U =
        "https://raw.githubusercontent.com/sm-monirulislam/Upcoming-and-Live-Sports-Data/main/Sports_data.m3u"

    private const val SHELF_CACHE_TTL_MS = 30 * 60 * 1000L
    private const val FAILURE_BACKOFF_MS = 10 * 60 * 1000L
    private const val MAX_CHANNELS_PER_PROVIDER = 300
    private const val MAX_ITEMS_PER_SHELF = 80

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(30, TimeUnit.SECONDS)
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .build()
    }

    private val channelCache = ConcurrentHashMap<String, Pair<Long, List<IptvChannel>>>()

    @Volatile private var cachedShelves: List<HomeShelf> = emptyList()
    @Volatile private var cachedShelvesAtMs: Long = 0L
    @Volatile private var lastRemoteFailureAtMs: Long = 0L

    data class CricfyProvider(
        val title: String,
        val image: String,
        val catLink: String,
    )

    // ------------------------------------------------------------------ crypto

    private fun aesCbcDecrypt(ciphertext: ByteArray, key: ByteArray, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return cipher.doFinal(ciphertext)
    }

    /** Decrypts a base64 AES-CBC payload (the `cats.txt` envelope), trying each shipped key pair. */
    internal fun decryptData(encryptedBase64: String): String? {
        val cleaned = encryptedBase64.replace("\n", "").replace("\r", "").replace(" ", "").replace("\t", "")
        val ciphertext = runCatching { Base64.getDecoder().decode(cleaned) }.getOrNull() ?: return null
        for (secret in SECRETS) {
            val parts = secret.split(":")
            if (parts.size != 2) continue
            val key = runCatching { parts[0].hexToBytes() }.getOrNull() ?: continue
            val iv = runCatching { parts[1].hexToBytes() }.getOrNull() ?: continue
            val text = runCatching { String(aesCbcDecrypt(ciphertext, key, iv), Charsets.UTF_8) }
                .getOrNull() ?: continue
            if (text.startsWith("{") || text.startsWith("[") || text.contains("http", ignoreCase = true)) {
                return text
            }
        }
        return null
    }

    /**
     * Decrypts a provider playlist body. Plain M3U passes through untouched;
     * the encrypted envelope embeds its own base64 key/IV: chars `[10, 34)`
     * are the IV, the last 54..10 chars are the key, and the remaining chars
     * (first 10 + middle + last 10) are the base64 ciphertext.
     */
    internal fun decryptContent(content: String): String {
        val trimmed = content.trim()
        if (trimmed.startsWith("#EXTM3U") || trimmed.startsWith("#EXTINF") || trimmed.startsWith("#KODIPROP")) {
            return trimmed
        }
        if (trimmed.length < 79) return trimmed
        return runCatching {
            val encryptedB64 = trimmed.substring(0, 10) + trimmed.substring(34, trimmed.length - 54) + trimmed.substring(trimmed.length - 10)
            val iv = Base64.getDecoder().decode(trimmed.substring(10, 34))
            val key = Base64.getDecoder().decode(trimmed.substring(trimmed.length - 54, trimmed.length - 10))
            val ciphertext = Base64.getDecoder().decode(encryptedB64)
            String(aesCbcDecrypt(ciphertext, key, iv), Charsets.UTF_8)
        }.getOrDefault(trimmed)
    }

    private fun String.hexToBytes(): ByteArray {
        require(length % 2 == 0) { "odd hex length" }
        return ByteArray(length / 2) { i ->
            ((digitOf(this[2 * i]) shl 4) + digitOf(this[2 * i + 1])).toByte()
        }
    }

    private fun digitOf(c: Char): Int = when (c) {
        in '0'..'9' -> c - '0'
        in 'a'..'f' -> c - 'a' + 10
        in 'A'..'F' -> c - 'A' + 10
        else -> throw IllegalArgumentException("bad hex char: $c")
    }

    // ------------------------------------------------------------------ parsing

    internal fun parseProviders(jsonText: String): List<CricfyProvider> {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrNull() ?: return emptyList()
        val array = runCatching { root.jsonArray }.getOrNull() ?: return emptyList()
        return array.mapNotNull { element ->
            val obj = element as? JsonObject ?: return@mapNotNull null
            fun field(vararg names: String): String =
                names.firstNotNullOfOrNull { name ->
                    (obj[name] as? JsonPrimitive)?.content?.takeIf { it.isNotBlank() }
                } ?: ""
            val catLink = field("catLink", "cat_link", "url", "link")
            CricfyProvider(
                title = field("title", "name").ifBlank { "Cricfy TV" },
                image = field("image", "logo", "thumbnail"),
                catLink = catLink,
            ).takeIf { catLink.startsWith("http://") || catLink.startsWith("https://") }
        }
    }

    /** Reads Firebase `fetch` entries, tolerating both plain-string and `{value}` shapes. */
    internal fun parseRemoteConfigEntries(jsonText: String): Map<String, String> {
        val root = runCatching { json.parseToJsonElement(jsonText) }.getOrNull() ?: return emptyMap()
        val entries = runCatching { root.jsonObject["entries"]?.jsonObject }.getOrNull() ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        for ((key, value) in entries) {
            val text = when (value) {
                is JsonPrimitive -> value.contentOrNullLenient()
                is JsonObject -> (value["value"] as? JsonPrimitive)?.contentOrNullLenient()
                else -> null
            }?.trim()
            if (!text.isNullOrBlank()) out[key] = text
        }
        return out
    }

    private fun JsonPrimitive.contentOrNullLenient(): String? =
        runCatching { content }.getOrNull()

    // ------------------------------------------------------------------ network

    private fun getText(url: String): String? {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/125.0.0.0 Mobile Safari/537.36")
            .get()
            .build()
        return runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull()
    }

    private fun fetchRemoteConfigHosts(): List<String> {
        val projectNumber = FIREBASE_APP_ID.split(":").getOrNull(1) ?: return emptyList()
        val url = "https://firebaseremoteconfig.googleapis.com/v1/projects/$projectNumber/namespaces/firebase:fetch"
        val payload = """
            {"appInstanceId":"${UUID.randomUUID().toString().replace("-", "")}","appInstanceIdToken":"","appId":"$FIREBASE_APP_ID","countryCode":"US","languageCode":"en-US","platformVersion":"30","timeZone":"UTC","appVersion":"5.0","appBuild":"50","packageName":"$CRICFY_PACKAGE","sdkVersion":"22.1.0","analyticsUserProperties":{}}
        """.trimIndent()
        val req = Request.Builder()
            .url(url)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("X-Android-Package", CRICFY_PACKAGE)
            .header("X-Goog-Api-Key", FIREBASE_API_KEY)
            .header("X-Google-GFE-Can-Retry", "yes")
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()
        val body = runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return emptyList()
        val entries = parseRemoteConfigEntries(body)
        return listOfNotNull(
            entries["cric_api2"],
            entries["cric_api1"],
            entries["r2_config_urls"],
        ).map { it.trim().trimEnd('/') }.filter { it.startsWith("http") }.distinct()
    }

    private fun fetchProviders(): List<CricfyProvider> {
        for (host in fetchRemoteConfigHosts()) {
            val encrypted = getText("$host/cats.txt") ?: continue
            val decrypted = decryptData(encrypted) ?: continue
            val providers = parseProviders(decrypted)
            if (providers.isNotEmpty()) return providers
        }
        return emptyList()
    }

    private fun fetchProviderChannels(provider: CricfyProvider): List<IptvChannel> {
        val now = System.currentTimeMillis()
        channelCache[provider.catLink]?.let { (atMs, channels) ->
            if (now - atMs < SHELF_CACHE_TTL_MS && channels.isNotEmpty()) return channels
        }
        val body = getText(provider.catLink) ?: return emptyList()
        val content = decryptContent(body)
        val group = provider.title.ifBlank { "Cricfy TV" }
        val channels = IptvClient.parseM3uBody(content, group, MAX_CHANNELS_PER_PROVIDER)
        if (channels.isNotEmpty()) channelCache[provider.catLink] = now to channels
        return channels
    }

    private fun fallbackShelves(): List<HomeShelf> {
        val body = getText(PUBLIC_SPORTS_M3U) ?: return emptyList()
        val channels = IptvClient.parseM3uBody(body, "Cricfy Sports", MAX_CHANNELS_PER_PROVIDER)
        if (channels.isEmpty()) return emptyList()
        val grouped = channels.groupBy { it.group.ifBlank { "Cricfy Sports" } }
        return if (grouped.size > 1) {
            grouped.map { (group, list) ->
                HomeShelf(title = "Live Sports · $group (${list.size})", items = list.take(MAX_ITEMS_PER_SHELF).map(IptvClient::toShelfItem))
            }
        } else {
            listOf(HomeShelf(title = "Live Sports (${channels.size})", items = channels.take(MAX_ITEMS_PER_SHELF).map(IptvClient::toShelfItem)))
        }
    }

    // ------------------------------------------------------------------ public

    /**
     * All Cricfy channels: one shelf per provider category (sports, news,
     * entertainment mirrors, …) exactly as Cricfy presents them. Falls back
     * to the public Cricfy sports mirror when the Cricfy host is down.
     */
    suspend fun loadCricfyShelves(): List<HomeShelf> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        if (cachedShelves.isNotEmpty() && now - cachedShelvesAtMs < SHELF_CACHE_TTL_MS) {
            return@withContext cachedShelves
        }

        // Third-party Firebase credentials are intentionally NOT shipped
        // (supply via -Dcricfy.firebase.* / CRICFY_FIREBASE_* env). When they
        // are absent we still serve the keyless public sports mirror so the
        // "World Live TV" box is never empty.
        val credentialsConfigured = FIREBASE_API_KEY.isNotBlank() && FIREBASE_APP_ID.isNotBlank()

        val shelves: List<HomeShelf> = if (!credentialsConfigured) {
            runCatching { fallbackShelves() }.getOrDefault(emptyList())
        } else {
            val remoteBackingOff = lastRemoteFailureAtMs > 0 && now - lastRemoteFailureAtMs < FAILURE_BACKOFF_MS
            val providers = if (remoteBackingOff) emptyList() else runCatching { fetchProviders() }.getOrDefault(emptyList())

            if (providers.isNotEmpty()) {
                coroutineScope {
                    providers.map { provider ->
                        async {
                            val channels = runCatching { fetchProviderChannels(provider) }.getOrDefault(emptyList())
                            if (channels.isEmpty()) null else HomeShelf(
                                title = "${provider.title} (${channels.size})",
                                items = channels.take(MAX_ITEMS_PER_SHELF).map(IptvClient::toShelfItem),
                            )
                        }
                    }.awaitAll().filterNotNull()
                }
            } else {
                lastRemoteFailureAtMs = System.currentTimeMillis()
                runCatching { fallbackShelves() }.getOrDefault(emptyList())
            }
        }

        if (shelves.isNotEmpty()) {
            cachedShelves = shelves
            cachedShelvesAtMs = System.currentTimeMillis()
            lastRemoteFailureAtMs = 0L
        }
        shelves
    }
}
