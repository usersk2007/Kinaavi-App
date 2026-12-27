package com.music.kinaavi.data.lyrics.ai

import com.music.kinaavi.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

/** Badge shown beside lyrics that came from the AI vocal transcriber. */
val AI_TRANSCRIBED_BADGE = "AI Transcribed Sync"

data class AiLrcLine(val startMs: Long, val endMs: Long, val text: String)

data class AiLrcResult(
    val lines: List<AiLrcLine>,
    val source: String,
)

/**
 * AI vocal transcription fallback for synced lyrics.
 *
 * When every configured lyrics source (LrcLib, Musixmatch, …) misses, the host can
 * transcribe the track's own audio through a Whisper-compatible endpoint and turn the
 * result into timestamped LRC. Results are cached per [trackId] so a track is only ever
 * sent upstream once.
 *
 * Two transcription paths:
 *   - [endpoint] — a Whisper-compatible HTTP endpoint (configurable API key, model).
 *   - [bundledParser] — an on-device bundled parser stub; returns null until a model is
 *     wired in, so the endpoint is the real path and the bundled slot is the escape hatch.
 *
 * All network happens on [Dispatchers.IO].
 */
interface AiVocalTranscriber {
    /**
     * Transcribe [audioBytes] for [trackId], returning a timestamped LRC or null when
     * neither the endpoint nor the bundled parser produces anything. Results are cached
     * keyed by [trackId].
     */
    suspend fun transcribe(trackId: String, audioBytes: ByteArray): AiLrcResult?

    /** Transcribe an audio [file] for [trackId]. */
    suspend fun transcribeFile(trackId: String, file: File): AiLrcResult? =
        transcribe(trackId, file.readBytes())

    /** A previously cached transcript for [trackId], or null. */
    fun cached(trackId: String): AiLrcResult?

    /** Drop the cached transcript for [trackId]. */
    fun evict(trackId: String)
}

/** Format [lines] as LRC text with [mm:ss.xx] stamps. */
fun toLrcString(lines: List<AiLrcLine>, title: String = "", artist: String = ""): String =
    buildString {
        appendLine("[ti:$title]")
        appendLine("[ar:$artist]")
        appendLine("[ai:1]")
        appendLine("[by:Kinaavi AI Vocal Transcriber]")
        lines.sortedBy { it.startMs }.forEach { line ->
            appendLine("${formatStamp(line.startMs)} ${formatStamp(line.endMs)} ${line.text}")
        }
    }

private fun formatStamp(ms: Long): String {
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val hundredths = ((ms % 1000) / 10).toInt()
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}.${hundredths.toString().padStart(2, '0')}"
}

/**
 * Default implementation: calls a configurable Whisper-compatible endpoint, falling back
 * to the bundled on-device parser when no endpoint is configured.
 */
class DefaultAiVocalTranscriber internal constructor(
    private val endpoint: String?,
    private val apiKey: String?,
    private val model: String,
    private val client: OkHttpClient,
    private val bundledParser: BundledVocalParser,
    private val cache: MutableMap<String, AiLrcResult>,
    private val maxCached: Int,
) : AiVocalTranscriber {

    override suspend fun transcribe(trackId: String, audioBytes: ByteArray): AiLrcResult? {
        cached(trackId)?.let { return it }
        return withContext(Dispatchers.IO) {
            val result = transcribeEndpoint(trackId, audioBytes)
                ?: transcribeBundled(trackId, audioBytes)
            result?.let {
                if (cache.size >= maxCached) cache.remove(cache.keys.first())
                cache[trackId] = it
            }
            result
        }
    }

    override fun cached(trackId: String): AiLrcResult? = cache[trackId]

    override fun evict(trackId: String) { cache.remove(trackId) }

    private suspend fun transcribeEndpoint(trackId: String, audioBytes: ByteArray): AiLrcResult? {
        val url = endpoint ?: return null
        val body = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", "audio.wav", audioBytes.toRequestBody("audio/wav".toMediaTypeOrNull()))
            .addFormDataPart("model", model)
            .addFormDataPart("response_format", "verbose_json")
            .addFormDataPart("timestamp_granularities", "segment")
            .build()
        val request = Request.Builder()
            .url(url)
            .headers(buildHeaders())
            .post(body)
            .build()
        return try {
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val json = response.body?.string() ?: return null
                parseEndpointJson(json)?.let { AiLrcResult(it, "endpoint:$url") }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun buildHeaders(): okhttp3.Headers =
        okhttp3.Headers.Builder().apply {
            apiKey?.let { add("Authorization", "Bearer $it") }
            add("User-Agent", "Kinaavi AI Vocal Transcriber")
        }.build()

    private suspend fun transcribeBundled(trackId: String, audioBytes: ByteArray): AiLrcResult? =
        bundledParser.parse(audioBytes)?.let { lines ->
            AiLrcResult(lines, "bundled")
        }
}

/** Parse Whisper verbose_json into timestamped lines. */
fun parseEndpointJson(json: String): List<AiLrcLine>? {
    val segIdx = indexOfSegments(json) ?: return null
    return parseSegments(json.substring(segIdx))
}

private fun indexOfSegments(json: String): Int? {
    var depth = 0
    var inString = false
    var escaped = false
    for (i in json.indices) {
        val c = json[i]
        if (escaped) { escaped = false; continue }
        if (c == '\\') { escaped = true; continue }
        if (inString) { if (c == '"') inString = false; continue }
        if (c == '"') { inString = true; continue }
        if (c == '{') depth++
        if (c == '}') { depth--; if (depth == 0) return -1 }
        if (!inString && depth == 1 && json.regionMatches(i, "\"segments\"", 0, 11)) {
            return json.indexOf('[', i)
        }
    }
    return null
}

private fun parseSegments(tail: String): List<AiLrcLine> {
    val lines = mutableListOf<AiLrcLine>()
    var i = 0
    while (i < tail.length) {
        val objStart = tail.indexOf('{', i)
        if (objStart == -1) break
        var depth = 0
        var inString = false
        var escaped = false
        var objEnd = -1
        for (j in objStart until tail.length) {
            val c = tail[j]
            if (escaped) { escaped = false; continue }
            if (c == '\\') { escaped = true; continue }
            if (inString) { if (c == '"') inString = false; continue }
            if (c == '"') { inString = true; continue }
            if (c == '{') depth++
            if (c == '}') { depth--; if (depth == 0) { objEnd = j; break } }
        }
        if (objEnd == -1) break
        val obj = tail.substring(objStart, objEnd + 1)
        val startMs = doubleField(obj, "start")?.let { (it * 1000).toLong() } ?: 0L
        val endMs = doubleField(obj, "end")?.let { (it * 1000).toLong() } ?: startMs + 1000
        val text = stringField(obj, "text") ?: ""
        if (text.isNotBlank()) lines.add(AiLrcLine(startMs.coerceAtLeast(0), endMs.coerceAtLeast(startMs), text.trim()))
        i = objEnd + 1
    }
    return lines
}

private fun doubleField(obj: String, key: String): Double? {
    val k = "\"$key\""
    val idx = indexOfKey(obj, k) ?: return null
    val after = obj.substring(idx + k.length)
    val numIdx = after.indexOfFirst { c -> c == '-' || c == '.' || c.isDigit() } ?: return null
    val numTail = after.substring(numIdx)
    var len = 0
    while (len < numTail.length && (numTail[len] == '-' || numTail[len] == '.' || numTail[len].isDigit() || numTail[len] == 'e' || numTail[len] == 'E' || numTail[len] == '+')) len++
    return numTail.substring(0, len).toDoubleOrNull()
}

private fun stringField(obj: String, key: String): String? {
    val k = "\"$key\""
    val idx = indexOfKey(obj, k) ?: return null
    val after = obj.substring(idx + k.length)
    val colon = after.indexOf(':') ?: return null
    val rest = after.substring(colon + 1).trimStart()
    if (rest.firstOrNull() != '"') return null
    var i = 1
    var escaped = false
    while (i < rest.length) {
        val c = rest[i]
        if (escaped) { escaped = false; i++; continue }
        if (c == '\\') { escaped = true; i++; continue }
        if (c == '"') return rest.substring(1, i)
        i++
    }
    return null
}

private fun indexOfKey(haystack: String, needle: String): Int? {
    var from = 0
    while (true) {
        val idx = haystack.indexOf(needle, from)
        if (idx == -1) return null
        val prev = if (idx == 0) '\u0000' else haystack[idx - 1]
        if (prev == '{' || prev == ',' || prev.isWhitespace()) {
            val afterColon = idx + needle.length
            if (afterColon < haystack.length && haystack[afterColon] == ':') return idx
        }
        from = idx + needle.length
    }
}

/**
 * On-device bundled vocal parser. No model ships with the app by default, so this
 * returns null and the endpoint path is used instead. Replace [BundledVocalParser.parse]
 * with a real on-device implementation when a model is bundled.
 */
object BundledVocalParser {
    fun parse(audioBytes: ByteArray): List<AiLrcLine>? = null
}

/** Builder for [DefaultAiVocalTranscriber]. */
class AiVocalTranscriberBuilder {
    private var endpoint: String? = null
    private var apiKey: String? = null
    private var model = "whisper-1"
    private var maxCached = 64

    fun endpoint(value: String) = apply { endpoint = value }
    fun apiKey(value: String) = apply { apiKey = value }
    fun model(value: String) = apply { model = value }
    fun maxCached(value: Int) = apply { maxCached = value.coerceIn(1, 1024) }

    fun build(client: OkHttpClient = Http.client): DefaultAiVocalTranscriber =
        DefaultAiVocalTranscriber(endpoint, apiKey, model, client, BundledVocalParser, mutableMapOf(), maxCached)
}
