package com.music.kinaavi.data.lyrics

fun List<LyricLine>.toSrt(): String {
    val sorted = filter { it.text.isNotBlank() }.sortedBy { it.timeMs }
    return sorted.mapIndexed { index, line ->
        val start = line.timeMs.coerceAtLeast(0)
        val wordEnd = maxOf(line.endMs, start + 500L)
        val nextStart = sorted.getOrNull(index + 1)?.timeMs
        val cueEnd = if (nextStart != null) minOf(wordEnd, nextStart.coerceAtLeast(start + 500L)) else wordEnd
        "${index + 1}\n${srtStamp(start)} --> ${srtStamp(cueEnd)}\n${line.text.trim()}"
    }.joinToString("\n\n")
}

fun List<LyricLine>.toVtt(): String {
    val sorted = filter { it.text.isNotBlank() }.sortedBy { it.timeMs }
    val cues = sorted.mapIndexed { index, line ->
        val start = line.timeMs.coerceAtLeast(0)
        val end = maxOf(line.endMs, start + 500L)
        val body = if (line.isWordSynced) {
            line.words.joinToString(" ") { word ->
                "<${vttStamp(word.startMs.coerceAtLeast(start))}>${escapeVttText(word.text)}"
            }
        } else {
            escapeVttText(line.text.trim())
        }
        "${vttStamp(start)} --> ${vttStamp(end)}\n$body"
    }
    return (listOf("WEBVTT") + cues).joinToString("\n\n")
}

fun List<LyricLine>.toAss(): String {
    val sorted = filter { it.text.isNotBlank() }.sortedBy { it.timeMs }
    val header = """
        [Script Info]
        Title: Kinaavi Lyrics
        ScriptType: v4.00+

        [V4+ Styles]
        Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding
        Style: Default,Arial,20,&H00FFFFFF,&H0000FFFF,&H00000000,&H64000000,-1,0,0,0,100,100,0,0,1,2,1,2,10,10,20,1

        [Events]
        Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text
    """.trimIndent()
    val dialogues = sorted.map { line ->
        val start = line.timeMs.coerceAtLeast(0)
        val end = maxOf(line.endMs, start + 500L)
        val text = if (line.isWordSynced) {
            line.words.joinToString(" ") { word ->
                val centiseconds = ((word.endMs - word.startMs).coerceAtLeast(10L) / 10).toInt()
                "{\\kf$centiseconds}${word.text}"
            }
        } else {
            line.text.trim().replace("\n", "\\N")
        }
        "Dialogue: 0,${assStamp(start)},${assStamp(end)},Default,,0,0,0,,$text"
    }
    return header + "\n" + dialogues.joinToString("\n")
}

fun List<LyricLine>.toTxt(): String =
    filter { it.text.isNotBlank() }.sortedBy { it.timeMs }.joinToString("\n") { it.text.trim() }

fun List<LyricLine>.toTtmlBody(): String {
    val sorted = filter { it.text.isNotBlank() }.sortedBy { it.timeMs }
    val paragraphs = sorted.joinToString("\n") { line ->
        val start = line.timeMs.coerceAtLeast(0)
        val end = maxOf(line.endMs, start + 500L)
        val inner = if (line.isWordSynced) {
            line.words.joinToString("") { word ->
                val wStart = word.startMs.coerceAtLeast(start)
                val wEnd = maxOf(word.endMs, wStart + 10L)
                "<span begin=\"${clockStamp(wStart)}\" end=\"${clockStamp(wEnd)}\">${escapeXml(word.text)}</span> "
            }.trimEnd()
        } else {
            escapeXml(line.text.trim())
        }
        "      <p begin=\"${clockStamp(start)}\" end=\"${clockStamp(end)}\">$inner</p>"
    }
    return "<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n" +
        "<tt xmlns=\"http://www.w3.org/ns/ttml\" xmlns:tts=\"http://www.w3.org/ns/ttml#styling\">\n" +
        "  <head/>\n  <body>\n    <div>\n$paragraphs\n    </div>\n  </body>\n</tt>"
}

fun List<LyricLine>.serializeLyrics(format: LyricsSerialFormat): String = when (format) {
    LyricsSerialFormat.LRC -> toLrc()
    LyricsSerialFormat.ENHANCED_LRC -> toEnhancedLrc()
    LyricsSerialFormat.TTML -> toTtmlBody()
    LyricsSerialFormat.SRT -> toSrt()
    LyricsSerialFormat.VTT -> toVtt()
    LyricsSerialFormat.ASS -> toAss()
    LyricsSerialFormat.TXT -> toTxt()
}

enum class LyricsSerialFormat {
    LRC,
    ENHANCED_LRC,
    TTML,
    SRT,
    VTT,
    ASS,
    TXT,
}

private fun pad2(value: Long): String = value.toString().padStart(2, '0')
private fun pad3(value: Long): String = value.toString().padStart(3, '0')

private fun srtStamp(timeMs: Long): String {
    val t = timeMs.coerceAtLeast(0)
    return "${pad2(t / 3_600_000)}:${pad2(t / 60_000 % 60)}:${pad2(t / 1_000 % 60)},${pad3(t % 1_000)}"
}

private fun assStamp(timeMs: Long): String {
    val t = timeMs.coerceAtLeast(0)
    return "${t / 3_600_000}:${pad2(t / 60_000 % 60)}:${pad2(t / 1_000 % 60)}.${(t % 1_000 / 10).toString().padStart(2, '0')}"
}

private fun vttStamp(timeMs: Long): String {
    val t = timeMs.coerceAtLeast(0)
    return "${pad2(t / 60_000 % 60)}:${pad2(t / 1_000 % 60)}.${pad3(t % 1_000)}"
}

private fun clockStamp(timeMs: Long): String {
    val t = timeMs.coerceAtLeast(0)
    return "${pad2(t / 3_600_000)}:${pad2(t / 60_000 % 60)}:${pad2(t / 1_000 % 60)}.${pad3(t % 1_000)}"
}

private fun escapeXml(text: String): String = text
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")

private fun escapeVttText(text: String): String = text
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
