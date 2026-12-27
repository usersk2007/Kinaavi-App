package com.music.kinaavi.data.radio

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/**
 * Minimal XMLTV guide parser → [ProgramSlot]s for [EpgTimeline].
 *
 * The TV tab's channels carry numeric/station ids, while public guides
 * (iptv-org and friends) key programmes by the channel id in the M3U
 * `tvg-id`. This parser is deliberately small and forgiving — regex over the
 * programme blocks, no DOM — because guides run to tens of MB and only
 * now/next matters. Titles are entity-decoded; timestamps accept the usual
 * XMLTV forms (`yyyyMMddHHmmss Z`, with or without the zone).
 */
object XmltvParser {

    private val programmeRegex = Regex("""<programme\b([^>]*)>(.*?)</programme>""", RegexOption.DOT_MATCHES_ALL)
    private val channelRegex = Regex("""\bchannel\s*=\s*"([^"]*)\"""")
    private val startRegex = Regex("""\bstart\s*=\s*"([^"]*)\"""")
    private val stopRegex = Regex("""\bstop\s*=\s*"([^"]*)\"""")
    private val titleRegex = Regex("""<title[^>]*>([^<]*)</title>""")

    fun parse(xml: String, channelId: String? = null): List<ProgramSlot> {
        val out = mutableListOf<ProgramSlot>()
        for (match in programmeRegex.findAll(xml)) {
            val attrs = match.groupValues[1]
            val body = match.groupValues[2]
            val channel = channelRegex.find(attrs)?.groupValues?.getOrNull(1)?.trim().orEmpty()
            if (channelId != null && channel != channelId) continue
            val start = parseXmltvTime(startRegex.find(attrs)?.groupValues?.getOrNull(1)).takeIf { it > 0 } ?: continue
            val stop = parseXmltvTime(stopRegex.find(attrs)?.groupValues?.getOrNull(1)).takeIf { it > start } ?: continue
            val title = titleRegex.find(body)?.groupValues?.getOrNull(1)?.let(::decodeEntities)?.trim().orEmpty()
            if (title.isEmpty()) continue
            out += ProgramSlot(channelId = channel, title = title, startMs = start, endMs = stop)
        }
        return out.sortedBy { it.startMs }
    }

    fun parseXmltvTime(raw: String?): Long {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return 0L
        val withZone = value.contains(' ') || value.contains('+') && value.length > 14
        val patterns = if (withZone) {
            listOf("yyyyMMddHHmmss Z", "yyyyMMddHHmmssZ")
        } else {
            listOf("yyyyMMddHHmmss", "yyyyMMddHHmm")
        }
        for (pattern in patterns) {
            try {
                val parsed = SimpleDateFormat(pattern, Locale.US).apply {
                    timeZone = TimeZone.getTimeZone("UTC")
                    isLenient = false
                }.parse(value)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                continue
            }
        }
        return 0L
    }

    private fun decodeEntities(text: String): String =
        text.replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace(Regex("&#(\\d+);")) { m ->
                val codePoint = m.groupValues[1].toIntOrNull()
                val decoded = codePoint?.let { cp -> runCatching { String(Character.toChars(cp)) }.getOrNull() }
                decoded ?: m.value
            }
            .replace("&amp;", "&")
}
