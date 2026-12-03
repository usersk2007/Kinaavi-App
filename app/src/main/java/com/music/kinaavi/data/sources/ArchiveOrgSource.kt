package com.music.kinaavi.data.sources

import android.net.Uri
import com.music.kinaavi.data.Http
import com.music.kinaavi.data.TrackLog
import com.music.kinaavi.data.model.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Built-in Internet Archive (archive.org) free lossless FLAC & live concert source.
 * Requires no account or API key and serves full unencrypted FLAC/MP3 audio streams.
 */
class ArchiveOrgSource(
    override val config: SourceConfig,
) : MusicSource, SourceRegistry.ConfigBacked {

    override val configId: String get() = config.id
    override val kind: SourceKind get() = SourceKind.ARCHIVE_ORG
    override val displayName: String get() = config.label.ifBlank { SourceKind.ARCHIVE_ORG.label }

    private val client by lazy {
        Http.client.newBuilder()
            .callTimeout(6, TimeUnit.SECONDS)
            .connectTimeout(2500, TimeUnit.MILLISECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .build()
    }

    override suspend fun health(): SourceHealth = withContext(Dispatchers.IO) {
        val req = Request.Builder()
            .url("https://archive.org/advancedsearch.php?q=mediatype:audio+AND+format:Flac&rows=1&output=json")
            .header("User-Agent", USER_AGENT)
            .get()
            .build()
        val ok = runCatching {
            client.newCall(req).execute().use { it.isSuccessful }
        }.getOrDefault(false)
        if (ok) SourceHealth.Ok() else SourceHealth.Unreachable("Internet Archive is unreachable right now")
    }

    override suspend fun search(
        query: String,
        limit: Int,
        waitForAll: Boolean,
        request: StreamRequest?,
        target: TrackMatcher.Target?,
    ): List<Song> = withContext(Dispatchers.IO) {
        val cleaned = query.trim()
        if (cleaned.isEmpty()) return@withContext emptyList()
        val rawDocs = searchItems(cleaned, rows = limit.coerceIn(1, 10))
        val targetTokens = target?.title
            ?.lowercase(Locale.ROOT)
            ?.split(Regex("""[^a-z0-9]+"""))
            ?.filter { it.length > 2 }
            ?.toSet()
            .orEmpty()

        rawDocs.mapNotNull { doc ->
            val identifier = doc["identifier"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@mapNotNull null
            val title = doc["title"]?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotBlank() }
                ?: identifier
            if (targetTokens.isNotEmpty()) {
                val itemLower = title.lowercase(Locale.ROOT)
                val overlap = targetTokens.count { it in itemLower }
                if (overlap == 0) return@mapNotNull null
            }
            val creator = when (val c = doc["creator"]) {
                is JsonArray -> c.firstOrNull()?.jsonPrimitive?.contentOrNull
                else -> c?.jsonPrimitive?.contentOrNull
            }?.trim()?.takeIf { it.isNotBlank() } ?: "Internet Archive"

            Song(
                videoId = SourceRegistry.trackKey(config.id, identifier),
                title = title,
                artist = creator,
                albumName = "Internet Archive FLAC",
                thumbnailUrl = "https://archive.org/services/img/$identifier",
                durationText = null,
                sourceQuality = "FLAC",
            )
        }.take(limit)
    }

    override suspend fun stream(trackId: String, request: StreamRequest): SourceStream? =
        withContext(Dispatchers.IO) {
            val encodedId = Uri.encode(trackId)
            val metaUrl = "https://archive.org/metadata/$encodedId/files"
            val req = Request.Builder()
                .url(metaUrl)
                .header("User-Agent", USER_AGENT)
                .get()
                .build()
            val body = runCatching {
                client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
            }.getOrNull() ?: return@withContext null

            val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
                ?: return@withContext null
            val files = (root["result"] as? JsonArray)?.mapNotNull { it as? JsonObject }
                ?: return@withContext null

            val allowLossless = request is StreamRequest.Lossless
            val chosen = if (allowLossless) {
                pickFile(files, preferred = listOf("flac", "24bit flac", "wave", "vbr mp3", "mp3", "ogg"))
            } else {
                pickFile(files, preferred = listOf("vbr mp3", "mp3", "ogg", "m4a", "flac"))
            } ?: return@withContext null

            val fileName = chosen["name"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return@withContext null
            val formatName = chosen["format"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)
            val sizeBytes = chosen["size"]?.jsonPrimitive?.contentOrNull?.toLongOrNull()
            val lengthSec = chosen["length"]?.jsonPrimitive?.contentOrNull?.toDoubleOrNull()
            val kbps = if (sizeBytes != null && lengthSec != null && lengthSec > 1.0) {
                ((sizeBytes * 8.0) / lengthSec / 1000.0).roundToInt().coerceIn(64, 9216)
            } else if ("flac" in formatName) {
                1000
            } else {
                320
            }
            val codec = when {
                "flac" in formatName || fileName.endsWith(".flac", ignoreCase = true) -> "flac"
                "ogg" in formatName || fileName.endsWith(".ogg", ignoreCase = true) -> "vorbis"
                "m4a" in formatName || fileName.endsWith(".m4a", ignoreCase = true) -> "aac"
                else -> "mp3"
            }

            val encodedPath = fileName.split('/').joinToString("/") { Uri.encode(it) }
            SourceStream(
                url = "https://archive.org/download/$encodedId/$encodedPath",
                format = StreamFormat(codec = codec, kbps = kbps),
                belowRequest = !allowLossless || codec != "flac",
            )
        }

    private fun pickFile(files: List<JsonObject>, preferred: List<String>): JsonObject? {
        for (targetFmt in preferred) {
            val match = files.firstOrNull { file ->
                val name = file["name"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val fmt = file["format"]?.jsonPrimitive?.contentOrNull.orEmpty().lowercase(Locale.ROOT)
                !name.endsWith("_meta.xml", ignoreCase = true) &&
                    (fmt.contains(targetFmt) || name.endsWith(".${targetFmt.substringAfterLast(' ')}", ignoreCase = true))
            }
            if (match != null) return match
        }
        return null
    }

    private fun searchItems(query: String, rows: Int): List<JsonObject> {
        val lucene = "($query) AND mediatype:audio AND format:Flac"
        val url = "https://archive.org/advancedsearch.php?q=${Uri.encode(lucene)}" +
            "&fl[]=identifier,title,creator&rows=$rows&output=json"
        val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).get().build()
        val body = runCatching {
            client.newCall(req).execute().use { res -> if (res.isSuccessful) res.body?.string() else null }
        }.getOrNull() ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return emptyList()
        val response = root["response"] as? JsonObject ?: return emptyList()
        val docs = response["docs"] as? JsonArray ?: return emptyList()
        TrackLog.d(TAG, "Archive.org search '$query' returned ${docs.size} FLAC items")
        return docs.mapNotNull { it as? JsonObject }
    }

    private companion object {
        private const val TAG = "Kinaavi"
        private const val USER_AGENT = "Kinaavi/0.5.8 (Android Music Player)"
        private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    }
}
