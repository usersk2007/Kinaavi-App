package com.music.kinaavi.data.plugins

import com.music.kinaavi.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class PluginManifest(
    val name: String,
    val version: String? = null,
    val streamUrl: String,
    val apiBase: String? = null,
)

enum class PluginFailureKind {
    INVALID_URL,
    MANIFEST_UNREACHABLE,
    MANIFEST_NOT_JSON,
    MANIFEST_MISSING_STREAM,
    STREAM_UNREACHABLE,
    STREAM_NOT_AUDIO,
    STREAM_EMPTY,
}

sealed interface PluginVerificationResult {
    val canSave: Boolean

    data class Verified(
        val manifest: PluginManifest,
        val probedContentType: String?,
        val probedBytes: Int,
    ) : PluginVerificationResult {
        override val canSave: Boolean = true
    }

    data class Failed(
        val kind: PluginFailureKind,
        val detail: String,
    ) : PluginVerificationResult {
        override val canSave: Boolean = false
    }
}

class PluginLiveValidator(
    private val client: OkHttpClient = Http.client,
) {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val probeClient: OkHttpClient by lazy {
        client.newBuilder()
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    suspend fun verify(rawManifestUrl: String): PluginVerificationResult = withContext(Dispatchers.IO) {
        val url = rawManifestUrl.trim()
        if (!url.startsWith("http://", ignoreCase = true) && !url.startsWith("https://", ignoreCase = true)) {
            return@withContext PluginVerificationResult.Failed(PluginFailureKind.INVALID_URL, "Plugin URL must start with http:// or https://")
        }
        val manifestRequest = Request.Builder()
            .url(url)
            .header("Accept", "application/json, application/vnd.apple.mpegurl, audio/*, */*")
            .get()
            .build()
        val manifestBody = runCatching {
            probeClient.newCall(manifestRequest).execute().use { res ->
                if (res.isSuccessful) res.body.string() else null
            }
        }.getOrElse {
            return@withContext PluginVerificationResult.Failed(PluginFailureKind.MANIFEST_UNREACHABLE, it.message ?: "Manifest request failed")
        } ?: return@withContext PluginVerificationResult.Failed(PluginFailureKind.MANIFEST_UNREACHABLE, "Manifest server returned an error")

        val manifest = parseManifest(manifestBody, url) ?: if (isPlaylistBody(manifestBody)) {
            PluginManifest(name = "Playlist", streamUrl = url)
        } else {
            return@withContext PluginVerificationResult.Failed(
                if (manifestBody.trimStart().startsWith("{")) PluginFailureKind.MANIFEST_MISSING_STREAM else PluginFailureKind.MANIFEST_NOT_JSON,
                if (manifestBody.trimStart().startsWith("{")) "Manifest JSON has no stream URL" else "Plugin URL did not return a JSON manifest or playlist",
            )
        }

        probeStream(manifest)
    }

    private fun probeStream(manifest: PluginManifest): PluginVerificationResult {
        val request = Request.Builder()
            .url(manifest.streamUrl)
            .header("Range", "bytes=0-65535")
            .get()
            .build()
        return runCatching {
            probeClient.newCall(request).execute().use { res ->
                val contentType = res.header("Content-Type")
                if (!res.isSuccessful && res.code != 206) {
                    return@use PluginVerificationResult.Failed(PluginFailureKind.STREAM_UNREACHABLE, "Stream server returned HTTP ${res.code}")
                }
                val bytes = res.body.bytes()
                when {
                    bytes.isEmpty() -> PluginVerificationResult.Failed(PluginFailureKind.STREAM_EMPTY, "Stream returned no audio bytes")
                    !looksLikeAudio(contentType, bytes) ->
                        PluginVerificationResult.Failed(PluginFailureKind.STREAM_NOT_AUDIO, "Stream content is not playable audio or a playlist")
                    else -> PluginVerificationResult.Verified(manifest, contentType, bytes.size)
                }
            }
        }.getOrElse {
            PluginVerificationResult.Failed(PluginFailureKind.STREAM_UNREACHABLE, it.message ?: "Stream probe failed")
        }
    }

    fun parseManifest(body: String, sourceUrl: String): PluginManifest? {
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return null
        fun String?.absolute(): String? {
            val value = this?.trim().orEmpty()
            if (value.isEmpty()) return null
            if (value.startsWith("http://", ignoreCase = true) || value.startsWith("https://", ignoreCase = true)) return value
            val base = sourceUrl.substringBeforeLast("/", missingDelimiterValue = "")
            return if (base.startsWith("http")) "$base/$value" else value
        }
        val streamUrl = (
            root["streamUrl"]?.jsonPrimitive?.contentOrNull
                ?: root["stream"]?.jsonPrimitive?.contentOrNull
                ?: root["url"]?.jsonPrimitive?.contentOrNull
                ?: root["endpoint"]?.jsonPrimitive?.contentOrNull
                ?: root["streams"]?.jsonArray?.firstOrNull()?.jsonObject?.get("url")?.jsonPrimitive?.contentOrNull
            ).absolute() ?: return null
        return PluginManifest(
            name = root["name"]?.jsonPrimitive?.contentOrNull?.ifBlank { null } ?: "Custom plugin",
            version = root["version"]?.jsonPrimitive?.contentOrNull,
            streamUrl = streamUrl,
            apiBase = (root["apiBase"] ?: root["baseUrl"])?.jsonPrimitive?.contentOrNull,
        )
    }

    companion object {
        fun isPlaylistBody(body: String): Boolean {
            val head = body.take(4096)
            return "#EXTM3U" in head || head.contains("#EXTINF")
        }

        fun looksLikeAudio(contentType: String?, bytes: ByteArray): Boolean {
            val type = contentType?.lowercase().orEmpty()
            if (type.startsWith("audio/") || type.contains("mpegurl") || type.contains("octet-stream")) return true
            if (bytes.size < 4) return false
            fun magic(vararg expected: Byte): Boolean = expected.indices.all { bytes[it] == expected[it] }
            if (magic(0x49, 0x44, 0x33)) return true
            if (magic(0x66, 0x4C, 0x61, 0x43)) return true
            if (magic(0x4F, 0x67, 0x67, 0x53)) return true
            if (magic(0x52, 0x49, 0x46, 0x46)) return true
            if (bytes[4] == 0x66.toByte() && bytes[5] == 0x74.toByte() && bytes[6] == 0x79.toByte() && bytes[7] == 0x70.toByte()) return true
            if (bytes[0] == 0x47.toByte()) return true
            val head = bytes.decodeToString().take(4096)
            return isPlaylistBody(head)
        }
    }
}
