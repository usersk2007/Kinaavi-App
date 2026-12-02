package com.music.bitchord.data

import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.QueueBuilder
import java.util.Locale

/**
 * Infers a listener's active regional language preference from App Language +
 * listening history, and filters YouTube Music suggestions (AutoPlay / Radio,
 * Music Videos, Listen Again / Replay, and Quick Picks) so non-regional items
 * from conflicting languages do not pollute a regional feed.
 */
object RegionalLanguageFilter {

    data class ListenerRegionalProfile(
        val primaryLanguage: String? = null,
        val trustedArtists: Set<String> = emptySet(),
    )

    private val REGIONAL_APP_TAGS = setOf("ta", "hi", "te", "ml", "kn", "pa", "bn", "mr", "gu", "ja", "ko", "th")

    private val TAMIL_WORD_REGEX = Regex(
        """\b(tamil|tamizh|kollywood|tamil\s*songs?|tamil\s*hits?|tamil\s*videos?|tamil\s*bgm|isai)\b""",
        RegexOption.IGNORE_CASE,
    )
    private val TAMIL_ANCHOR_ARTISTS = setOf(
        "anirudh ravichander",
        "ilaiyaraaja",
        "ilayaraja",
        "yuvan shankar raja",
        "harris jayaraj",
        "g v prakash kumar",
        "gv prakash",
        "gv prakash kumar",
        "santhosh narayanan",
        "vijay antony",
        "hiphop tamizha",
        "d imman",
        "deva",
        "vidyasagar",
        "sean roldan",
        "sam c s",
        "sai abhyankkar",
        "pradeep kumar",
        "saindhavi",
        "t m soundararajan",
        "spb",
        "s p balasubrahmanyam",
        "k j yesudas",
        "p susheela",
        "s janaki",
        "vaali",
        "vairamuthu",
        "vivek",
        "dhanush",
        "str",
        "silambarasan tr",
        "sivakarthikeyan",
    )

    private val LANGUAGE_KEYWORDS: List<Pair<String, Regex>> = listOf(
        "ta" to TAMIL_WORD_REGEX,
        "hi" to Regex("""\b(hindi|bollywood|bhojpuri|haryanvi|indipop)\b""", RegexOption.IGNORE_CASE),
        "te" to Regex("""\b(telugu|tollywood)\b""", RegexOption.IGNORE_CASE),
        "ml" to Regex("""\b(malayalam|mollywood)\b""", RegexOption.IGNORE_CASE),
        "kn" to Regex("""\b(kannada|sandalwood)\b""", RegexOption.IGNORE_CASE),
        "pa" to Regex("""\b(punjabi|pollywood)\b""", RegexOption.IGNORE_CASE),
        "mr" to Regex("""\b(marathi)\b""", RegexOption.IGNORE_CASE),
        "bn" to Regex("""\b(bengali|bangla)\b""", RegexOption.IGNORE_CASE),
        "gu" to Regex("""\b(gujarati)\b""", RegexOption.IGNORE_CASE),
        "es" to Regex("""\b(spanish|espanol|español|reggaeton|latin\s*hits)\b""", RegexOption.IGNORE_CASE),
        "ko" to Regex("""\b(korean|k-?pop)\b""", RegexOption.IGNORE_CASE),
        "ja" to Regex("""\b(japanese|j-?pop)\b""", RegexOption.IGNORE_CASE),
        "en" to Regex("""\b(english\s*version|english\s*song|english\s*cover|english\s*hits)\b""", RegexOption.IGNORE_CASE),
    )

    private fun detectScripts(text: String): Set<String> {
        if (text.isEmpty()) return emptySet()
        val found = LinkedHashSet<String>()
        for (ch in text) {
            val code = ch.code
            when {
                code in 0x0B80..0x0BFF -> found += "ta"
                code in 0x0900..0x097F -> found += "hi"
                code in 0x0C00..0x0C7F -> found += "te"
                code in 0x0D00..0x0D7F -> found += "ml"
                code in 0x0C80..0x0CFF -> found += "kn"
                code in 0x0A00..0x0A7F -> found += "pa"
                code in 0x0980..0x09FF -> found += "bn"
                code in 0x0A80..0x0AFF -> found += "gu"
                code in 0x0600..0x06FF -> found += "ar"
                code in 0xAC00..0xD7AF -> found += "ko"
                code in 0x3040..0x30FF -> found += "ja"
                code in 0x4E00..0x9FFF -> found += "zh"
                code in 0x0400..0x04FF -> found += "ru"
                code in 0x0E00..0x0E7F -> found += "th"
            }
        }
        return found
    }

    fun extractLanguages(text: String): Set<String> {
        if (text.isBlank()) return emptySet()
        val langs = LinkedHashSet<String>()
        langs += detectScripts(text)
        for ((code, regex) in LANGUAGE_KEYWORDS) {
            if (regex.containsMatchIn(text)) langs += code
        }
        return langs
    }

    /**
     * Infers a single regional language from [text] (scripts/keywords first,
     * falling back to unambiguous Tamil anchor artists when [artist] matches).
     */
    fun detectLanguage(text: String, artist: String = ""): String? {
        val explicit = extractLanguages("$text $artist")
        if (explicit.size == 1) return explicit.first()
        if (explicit.isNotEmpty()) return explicit.first()
        if (artist.isNotBlank()) {
            val artistTokens = QueueBuilder.artistSet(artist)
            if (artistTokens.any { it in TAMIL_ANCHOR_ARTISTS }) return "ta"
        }
        return null
    }

    fun languageSearchName(languageCode: String): String = when (languageCode.lowercase(Locale.ROOT)) {
        "ta" -> "Tamil"
        "hi" -> "Hindi"
        "te" -> "Telugu"
        "ml" -> "Malayalam"
        "kn" -> "Kannada"
        "pa" -> "Punjabi"
        "bn" -> "Bengali"
        "mr" -> "Marathi"
        "gu" -> "Gujarati"
        "ja" -> "Japanese"
        "ko" -> "Korean"
        "th" -> "Thai"
        "es" -> "Spanish"
        else -> ""
    }

    /**
     * Builds the listener's regional language profile from App Language and
     * recent/top listening history.
     */
    fun buildProfile(
        appLocaleTag: String,
        historySongs: List<Song>,
        topArtists: List<String> = emptyList(),
    ): ListenerRegionalProfile {
        val normTag = LocaleTags.normalizeAppTag(appLocaleTag)
        val langCounts = HashMap<String, Int>()
        val artistLangMap = HashMap<String, MutableMap<String, Int>>()

        for (song in historySongs) {
            val detected = detectLanguage("${song.title} ${song.albumName.orEmpty()}", song.artist) ?: continue
            langCounts[detected] = (langCounts[detected] ?: 0) + 1
            for (artist in QueueBuilder.artistSet(song.artist)) {
                val counts = artistLangMap.getOrPut(artist) { HashMap() }
                counts[detected] = (counts[detected] ?: 0) + 1
            }
        }

        val appRegional = normTag.takeIf { it in REGIONAL_APP_TAGS }
        val dominantHistoryLang = langCounts.entries
            .maxByOrNull { it.value }
            ?.takeIf { (_, count) ->
                val totalDetected = langCounts.values.sum().coerceAtLeast(1)
                count >= 2 || (count == 1 && totalDetected == 1)
            }
            ?.key

        val primary = appRegional ?: dominantHistoryLang
        if (primary == null) {
            val fallbackArtists = topArtists.flatMap { QueueBuilder.artistSet(it) }.toSet()
            return ListenerRegionalProfile(primaryLanguage = null, trustedArtists = fallbackArtists)
        }

        val trusted = LinkedHashSet<String>()
        if (primary == "ta") trusted += TAMIL_ANCHOR_ARTISTS
        for ((artist, counts) in artistLangMap) {
            if ((counts[primary] ?: 0) > 0) trusted += artist
        }
        // If most of history isn't conflicting, include top artists in the listener's chart too.
        val primaryDominant = (langCounts[primary] ?: 0) * 2 >= langCounts.values.sum()
        if (primaryDominant || appRegional == primary) {
            for (song in historySongs) {
                val songLang = detectLanguage("${song.title} ${song.albumName.orEmpty()}", song.artist)
                if (songLang == null || songLang == primary) {
                    trusted += QueueBuilder.artistSet(song.artist)
                }
            }
            for (top in topArtists) {
                if (detectLanguage(top) in setOf(null, primary)) {
                    trusted += QueueBuilder.artistSet(top)
                }
            }
        }

        return ListenerRegionalProfile(primaryLanguage = primary, trustedArtists = trusted)
    }

    /**
     * Resolves the target regional language for a playing track or video [seed].
     */
    fun targetLanguageForSeed(seed: Song, profile: ListenerRegionalProfile): String? {
        val seedExplicit = detectLanguage("${seed.title} ${seed.albumName.orEmpty()}", seed.artist)
        if (seedExplicit != null) return seedExplicit
        val seedArtists = QueueBuilder.artistSet(seed.artist)
        if (profile.primaryLanguage != null && seedArtists.any { it in profile.trustedArtists }) {
            return profile.primaryLanguage
        }
        return profile.primaryLanguage
    }

    /**
     * Checks whether a track or shelf item conflicts with [targetLanguage].
     * Conflicting scripts or explicit foreign language markers (e.g., Hindi/Telugu/
     * Malayalam/Kannada/Punjabi when [targetLanguage] is Tamil) are rejected.
     */
    fun hasConflictingLanguage(
        title: String,
        subtitleOrArtist: String,
        targetLanguage: String,
    ): Boolean {
        val combined = "$title $subtitleOrArtist"
        val langs = extractLanguages(combined)
        if (langs.isNotEmpty() && targetLanguage !in langs) return true
        // Reject explicit Tamil/Hindi/... cross-dubbed credits when target differs
        if (langs.any { it != targetLanguage }) {
            // Only keep if title itself explicitly carries targetLanguage (bilingual/original tag in title)
            val titleLangs = extractLanguages(title)
            if (targetLanguage !in titleLangs) return true
        }
        return false
    }

    /**
     * True when [title]/[artist] is explicitly tagged in [targetLanguage] or
     * credited to a [trustedArtists] member.
     */
    fun isConfirmedRegional(
        title: String,
        artist: String,
        targetLanguage: String,
        trustedArtists: Set<String>,
    ): Boolean {
        val detected = detectLanguage(title, artist)
        if (detected == targetLanguage) return true
        val artists = QueueBuilder.artistSet(artist)
        return artists.any { it in trustedArtists }
    }

    /**
     * Filters and ranks radio/AutoPlay [candidates] to stay within [targetLanguage]
     * and prefer history-aligned / regional artists when [strict] is enabled.
     */
    fun filterAndRankCandidates(
        candidates: List<Song>,
        targetLanguage: String?,
        trustedArtists: Set<String>,
        seedArtists: Set<String> = emptySet(),
        strict: Boolean = false,
    ): List<Song> {
        if (targetLanguage == null || candidates.isEmpty()) return candidates
        val compatible = candidates.filterNot { candidate ->
            hasConflictingLanguage(
                title = "${candidate.title} ${candidate.albumName.orEmpty()}",
                subtitleOrArtist = candidate.artist,
                targetLanguage = targetLanguage,
            )
        }
        val combinedTrusted = if (seedArtists.isEmpty()) trustedArtists else trustedArtists + seedArtists
        val confirmed = compatible.filter {
            isConfirmedRegional(
                title = "${it.title} ${it.albumName.orEmpty()}",
                artist = it.artist,
                targetLanguage = targetLanguage,
                trustedArtists = combinedTrusted,
            )
        }
        val neutral = compatible.filterNot { it in confirmed }
        // In strict regional mode (e.g. watching Tamil videos / active Tamil taste),
        // avoid falling back to random untagged global/English hits when regional
        // matches are available; otherwise keep confirmed matches first.
        return if (strict && confirmed.isNotEmpty()) {
            confirmed
        } else {
            confirmed + neutral
        }
    }

    private val REGIONAL_FILTERED_SHELVES = listOf(
        "listen again",
        "most listened",
        "replay",
        "quick picks",
        "recommended music videos",
        "top music videos",
        "daily top music videos",
        "video charts",
        "music videos",
        "trending",
        "forgotten favorites",
    )

    private fun shouldFilterShelf(shelf: HomeShelf): Boolean {
        if (shelf.layout == ShelfLayout.VIDEO) return true
        val lower = shelf.title.trim().lowercase(Locale.ROOT)
        return REGIONAL_FILTERED_SHELVES.any { lower.contains(it) }
    }

    /**
     * Filters Home shelves so regional video shelves, Listen Again / Replay,
     * and Quick Picks never display conflicting-language YouTube videos or songs.
     */
    fun filterShelves(
        shelves: List<HomeShelf>,
        profile: ListenerRegionalProfile,
    ): List<HomeShelf> {
        val targetLang = profile.primaryLanguage ?: return shelves
        return shelves.mapNotNull { shelf ->
            if (!shouldFilterShelf(shelf)) return@mapNotNull shelf
            val shelfMatchesLang = detectLanguage(shelf.title) == targetLang
            val isVideoShelf = shelf.layout == ShelfLayout.VIDEO ||
                shelf.title.contains("video", ignoreCase = true) ||
                shelf.title.contains("trending", ignoreCase = true) ||
                shelf.title.contains("charts", ignoreCase = true)

            val nonConflicting = shelf.items.filterNot { item ->
                hasConflictingLanguage(
                    title = item.title,
                    subtitleOrArtist = item.subtitle,
                    targetLanguage = targetLang,
                )
            }

            val filteredItems: List<ShelfItem> = if (isVideoShelf && !shelfMatchesLang) {
                val confirmed = nonConflicting.filter { item ->
                    isConfirmedRegional(
                        title = item.title,
                        artist = item.subtitle,
                        targetLanguage = targetLang,
                        trustedArtists = profile.trustedArtists,
                    )
                }
                // For generic YouTube video/trending shelves, only keep regional/history matches
                // so Bollywood/global pop videos don't flood the user's Tamil video shelf.
                confirmed
            } else {
                val confirmed = nonConflicting.filter { item ->
                    isConfirmedRegional(
                        title = item.title,
                        artist = item.subtitle,
                        targetLanguage = targetLang,
                        trustedArtists = profile.trustedArtists,
                    )
                }
                val neutral = nonConflicting.filterNot { it in confirmed }
                confirmed + neutral
            }

            if (filteredItems.isEmpty()) null else shelf.copy(items = filteredItems)
        }
    }
}
