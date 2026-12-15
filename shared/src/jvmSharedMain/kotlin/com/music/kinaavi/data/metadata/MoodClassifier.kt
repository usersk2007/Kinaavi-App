package com.music.kinaavi.data.metadata

import java.util.Locale

enum class SongMood {
    EUPHORIC,
    SOULFUL,
    MELANCHOLIC,
    ENERGETIC,
    ROMANTIC,
    DEVOTIONAL,
    CHILL,
    ATMOSPHERIC,
}

data class MoodTag(
    val mood: SongMood,
    val score: Int,
)

object MoodClassifier {

    private val keywords: Map<SongMood, List<String>> = mapOf(
        SongMood.EUPHORIC to listOf("euphoric", "anthem", "celebration", "victory", "festival", "feastival", "mass", "dhoom", "verithanam", "survive"),
        SongMood.SOULFUL to listOf("soulful", "soul", "thamiz", "tamizh", "classical", "carnatic", "raga", "sadhana", "aasaithambi", "unakkaga"),
        SongMood.MELANCHOLIC to listOf("sad", "melancholy", "alone", "lonely", "pain", "breakup", "heartbreak", "miss you", "vallinam", "piriva", "regret", "feeling blue"),
        SongMood.ENERGETIC to listOf("party", "dance", "workout", "energy", "beat", "mass beat", "kuthu", "dj", "punjabi beat", "rap", "fast"),
        SongMood.ROMANTIC to listOf("love", "romantic", "romance", "kathal", "kadhal", "premam", "ishq", "mohabbat", "enna solla", "unna", "heroine", "sorgam"),
        SongMood.DEVOTIONAL to listOf("devotional", "bakthi", "bhajan", "aarti", "pooja", "krishna", "shiva", "murugan", "devudu", "allaha", "jesus", "allah", "temple", "dheiveega", "theivam"),
        SongMood.CHILL to listOf("chill", "lofi", "lo-fi", "relax", "relaxing", "calm", "sleep", "acoustic", "mellody", "melody", "soft", "evening", "night drive"),
        SongMood.ATMOSPHERIC to listOf("atmospheric", "ambient", "space", "dream", "dreamy", "cinematic", "travel", "journey", "aerial", "horizon", "sky"),
    )

    fun classify(
        title: String,
        artist: String = "",
        album: String? = null,
        lyricsText: String? = null,
        bpm: Int? = null,
    ): List<MoodTag> {
        val haystack = listOf(title, artist, album.orEmpty(), lyricsText.orEmpty())
            .joinToString(" ")
            .lowercase(Locale.ROOT)
        val scores = HashMap<SongMood, Int>()
        for ((mood, words) in keywords) {
            var score = 0
            for (word in words) {
                if (word.lowercase(Locale.ROOT) in haystack) score += 2
            }
            if (score > 0) scores[mood] = score
        }
        if (bpm != null) {
            when {
                bpm >= 140 -> scores[SongMood.ENERGETIC] = (scores[SongMood.ENERGETIC] ?: 0) + 2
                bpm >= 120 -> scores[SongMood.EUPHORIC] = (scores[SongMood.EUPHORIC] ?: 0) + 1
                bpm in 70..95 -> scores[SongMood.CHILL] = (scores[SongMood.CHILL] ?: 0) + 1
                bpm in 96..119 -> scores[SongMood.ROMANTIC] = (scores[SongMood.ROMANTIC] ?: 0) + 1
            }
        }
        if (scores.isEmpty()) return listOf(MoodTag(SongMood.CHILL, 1))
        return scores.entries
            .map { MoodTag(it.key, it.value) }
            .sortedWith(compareByDescending<MoodTag> { it.score }.thenBy { it.mood.ordinal })
    }

    fun primary(
        title: String,
        artist: String = "",
        album: String? = null,
        lyricsText: String? = null,
        bpm: Int? = null,
    ): SongMood = classify(title, artist, album, lyricsText, bpm).first().mood
}
