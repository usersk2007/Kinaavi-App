package com.music.kinaavi.data.radio

import java.net.URI

/**
 * One playable rendition of an HLS master playlist — the data behind the TV
 * player's quality picker. ExoPlayer can switch variants itself; what was
 * missing is a labelled list ("1080p · 4.5 Mbps") to offer the listener and a
 * sane default when they have asked for a ceiling (Wi-Fi vs cellular).
 */
data class HlsRendition(
    val url: String,
    val bandwidthKbps: Int,
    val width: Int = 0,
    val height: Int = 0,
    val name: String = "",
    val codecs: String = "",
)

/** Human label for a rendition, e.g. `1080p · 4.5 Mbps`. */
fun HlsRendition.qualityLabel(): String {
    val res = when {
        height >= 2160 -> "2160p · 4K"
        height >= 1440 -> "1440p"
        height >= 1080 -> "1080p"
        height >= 720 -> "720p"
        height >= 480 -> "480p"
        height > 0 -> "${height}p"
        bandwidthKbps >= 5_000 -> "HD"
        bandwidthKbps > 0 -> "SD"
        else -> "Auto"
    }
    val rate = if (bandwidthKbps >= 1_000) {
        val mbps = bandwidthKbps / 1_000f
        String.format(java.util.Locale.US, "%.1f Mbps", mbps)
    } else if (bandwidthKbps > 0) {
        "$bandwidthKbps kbps"
    } else {
        null
    }
    return if (rate != null) "$res · $rate" else res
}

object HlsQuality {

    /**
     * Parses an HLS master playlist. Variant URLs are resolved against
     * [baseUrl] (relative paths, `../`, and absolute URLs all handled).
     * Renditions come back best-first by bandwidth; unknown bandwidth sorts
     * last. A media playlist (no `#EXT-X-STREAM-INF`) yields one rendition —
     * the playlist URL itself at unknown quality.
     */
    fun parseMasterPlaylist(text: String, baseUrl: String): List<HlsRendition> {
        val lines = text.lineSequence().map { it.trim() }.toList()
        val out = mutableListOf<HlsRendition>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i]
            if (line.startsWith("#EXT-X-STREAM-INF:")) {
                val attrs = line.removePrefix("#EXT-X-STREAM-INF:")
                val urlLine = lines.drop(i + 1).firstOrNull { it.isNotEmpty() && !it.startsWith("#") }
                if (urlLine != null) {
                    val bandwidth = attrLong(attrs, "BANDWIDTH")
                    val resolution = attr(attrs, "RESOLUTION")
                    val height = resolution?.substringAfter('x', "")?.toIntOrNull() ?: 0
                    val width = resolution?.substringBefore('x', "")?.toIntOrNull() ?: 0
                    out += HlsRendition(
                        url = resolve(baseUrl, urlLine),
                        bandwidthKbps = (bandwidth / 1_000).toInt(),
                        width = width,
                        height = height,
                        name = attr(attrs, "NAME").orEmpty(),
                        codecs = attr(attrs, "CODECS").orEmpty(),
                    )
                }
            }
            i++
        }
        if (out.isEmpty() && baseUrl.isNotBlank()) {
            out += HlsRendition(url = baseUrl, bandwidthKbps = 0)
        }
        return out.sortedWith(
            compareByDescending<HlsRendition> { it.bandwidthKbps }
                .thenByDescending { it.height },
        )
    }

    /**
     * The rendition to start with: the best at or under [maxBandwidthKbps]
     * (null = no ceiling → best). Falls back to the lowest rendition rather
     * than nothing when even the cheapest stream is over the ceiling.
     */
    fun select(renditions: List<HlsRendition>, maxBandwidthKbps: Int?): HlsRendition? {
        if (renditions.isEmpty()) return null
        if (maxBandwidthKbps == null || maxBandwidthKbps <= 0) return renditions.first()
        return renditions.firstOrNull { it.bandwidthKbps in 1..maxBandwidthKbps }
            ?: renditions.lastOrNull { it.bandwidthKbps > 0 }
            ?: renditions.first()
    }

    private fun attr(attrs: String, key: String): String? =
        Regex("""$key\s*=\s*"?([^",]+)"?""").find(attrs)?.groupValues?.getOrNull(1)?.trim()?.trim('"')

    private fun attrLong(attrs: String, key: String): Long =
        attr(attrs, key)?.toLongOrNull() ?: 0L

    private fun resolve(baseUrl: String, uri: String): String {
        if (uri.startsWith("http://") || uri.startsWith("https://")) return uri
        return runCatching { URI(baseUrl).resolve(uri).toString() }
            .getOrElse { if (baseUrl.contains('/')) baseUrl.substringBeforeLast('/') + "/" + uri else uri }
    }
}
