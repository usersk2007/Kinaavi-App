package com.music.kinaavi.data.metadata

import com.music.kinaavi.data.Http
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

data class ArtistMilestone(
    val year: Int?,
    val label: String,
)

data class ArtistStartingView(
    val mbid: String,
    val name: String,
    val startingYear: Int? = null,
    val startingCity: String? = null,
    val country: String? = null,
    val biography: String? = null,
    val members: List<String> = emptyList(),
    val milestones: List<ArtistMilestone> = emptyList(),
) {
    val startingViewLine: String
        get() = listOfNotNull(
            startingYear?.toString(),
            startingCity,
            country,
        ).joinToString(" · ").ifEmpty { name }
}

object MusicBrainzArtistClient {

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    suspend fun fetchArtist(name: String): ArtistStartingView? = withContext(Dispatchers.IO) {
        val query = URLEncoder.encode("artist:\"${name.trim()}\"", "UTF-8")
        val request = Request.Builder()
            .url("https://musicbrainz.org/ws/2/artist/?query=$query&fmt=json&limit=1")
            .header("User-Agent", "Kinaavi/1.0 ( personal music player )")
            .get()
            .build()
        val client = Http.client.newBuilder()
            .callTimeout(8, TimeUnit.SECONDS)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
        val body = runCatching {
            client.newCall(request).execute().use { res -> if (res.isSuccessful) res.body.string() else null }
        }.getOrNull() ?: return@withContext null
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull() ?: return@withContext null
        val artist = root["artists"]?.jsonArray?.firstOrNull()?.jsonObject ?: return@withContext null
        parseArtistObject(artist)
    }

    fun parseArtistJson(jsonText: String): ArtistStartingView? {
        val root = runCatching { json.parseToJsonElement(jsonText).jsonObject }.getOrNull() ?: return null
        val artist = root["artists"]?.jsonArray?.firstOrNull()?.jsonObject ?: root
        return parseArtistObject(artist)
    }

    fun parseArtistObject(artist: kotlinx.serialization.json.JsonObject): ArtistStartingView? {
        fun text(key: String): String? = artist[key]?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null }
        val name = text("name") ?: return null
        val lifeSpan = artist["life-span"]?.jsonObject
        fun yearOf(value: String?): Int? = value?.take(4)?.toIntOrNull()
        val begin = lifeSpan?.get("begin")?.jsonPrimitive?.contentOrNull
        val end = lifeSpan?.get("end")?.jsonPrimitive?.contentOrNull
        val startingCity = artist["begin-area"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
            ?: artist["area"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull?.takeIf { artist["begin-area"] == null }
        val country = artist["country"]?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null }
            ?: artist["area"]?.jsonObject?.get("country")?.jsonPrimitive?.contentOrNull?.trim()?.ifEmpty { null }
        val members = mutableListOf<String>()
        val milestones = mutableListOf<ArtistMilestone>()
        val beginYear = yearOf(begin)
        if (beginYear != null) {
            val label = when (artist["type"]?.jsonPrimitive?.contentOrNull) {
                "Person" -> "Born"
                "Group" -> "Formed"
                else -> "Active from"
            }
            milestones += ArtistMilestone(beginYear, label)
        }
        val endYear = yearOf(end)
        if (endYear != null) milestones += ArtistMilestone(endYear, "Ended")
        artist["relations"]?.jsonArray?.forEach { relationEl ->
            val relation = runCatching { relationEl.jsonObject }.getOrNull() ?: return@forEach
            val type = relation["type"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val memberName = relation["artist"]?.jsonObject?.get("name")?.jsonPrimitive?.contentOrNull
                ?: relation["credit"]?.jsonPrimitive?.contentOrNull
                ?: return@forEach
            if (type.contains("member", ignoreCase = true)) {
                members += memberName
                val since = yearOf(relation["begin"]?.jsonPrimitive?.contentOrNull)
                milestones += ArtistMilestone(since, "$memberName joined")
            }
        }
        return ArtistStartingView(
            mbid = text("id").orEmpty(),
            name = name,
            startingYear = beginYear,
            startingCity = startingCity,
            country = country,
            biography = text("biography") ?: text("annotation") ?: text("disambiguation")?.takeIf { it.length > 40 },
            members = members.distinct(),
            milestones = milestones.sortedBy { it.year ?: Int.MAX_VALUE },
        )
    }
}
