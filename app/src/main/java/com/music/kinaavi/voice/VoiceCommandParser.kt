package com.music.kinaavi.voice

import com.music.kinaavi.data.model.TopPickMood
import java.util.Locale

enum class AppScreenTarget {
    HOME,
    SEARCH,
    LIBRARY,
    DOWNLOADS,
    REPLAY,
    SETTINGS,
    PLAYER,
    QUEUE,
    LYRICS,
}

sealed interface VolumeAction {
    data object Up : VolumeAction
    data object Down : VolumeAction
    data object Mute : VolumeAction
    data object Max : VolumeAction
    data class SetPercent(val percent: Int) : VolumeAction
}

enum class RepeatTarget {
    ONE,
    ALL,
    OFF,
    TOGGLE,
}

data class WakeExtraction(
    val matchedWake: Boolean,
    val commandAfterWake: String,
)

sealed interface VoiceCommand {
    data object GreetingOnly : VoiceCommand
    data object Pause : VoiceCommand
    data object Resume : VoiceCommand
    data object Next : VoiceCommand
    data object Previous : VoiceCommand
    data object Replay : VoiceCommand
    data class SeekBy(val deltaSeconds: Int) : VoiceCommand
    data class Shuffle(val enabled: Boolean?) : VoiceCommand
    data class Repeat(val target: RepeatTarget) : VoiceCommand
    data class Like(val liked: Boolean) : VoiceCommand
    data class Volume(val action: VolumeAction) : VoiceCommand
    data class SleepTimer(val minutes: Int) : VoiceCommand
    data class ToggleAutoplay(val enabled: Boolean) : VoiceCommand
    data class ToggleDolbyAtmos(val enabled: Boolean) : VoiceCommand
    data class SwitchMediaMode(val preferVideo: Boolean) : VoiceCommand
    data class OpenScreen(val target: AppScreenTarget) : VoiceCommand
    data class ChangeAppearance(
        val backgroundStyleName: String? = null,
        val fontName: String? = null,
        val dimPercent: Int? = null,
        val reset: Boolean = false,
    ) : VoiceCommand
    data object WhatsPlaying : VoiceCommand
    data object CancelAssistant : VoiceCommand
    data class PlayMood(val mood: TopPickMood, val languageCode: String?) : VoiceCommand
    data class PlayPodcast(val query: String) : VoiceCommand
    data class PlayRadioStation(val query: String) : VoiceCommand
    data class PlayTvChannel(val query: String) : VoiceCommand
    data class SetPlaybackSpeed(val speed: Float) : VoiceCommand
    data class PlayQuery(val query: String, val languageCode: String?, val isVideo: Boolean = false) : VoiceCommand
    data class Unknown(val rawText: String) : VoiceCommand
}

/**
 * Deterministic multilingual command parser supporting English, Tamil, Tanglish
 * (Tamil + English), and Hindi (both Devanagari and romanized Hinglish) so voice
 * commands execute accurately offline before hitting network search.
 */
object VoiceCommandParser {

    private val KINAAVI_ALIASES = listOf(
        "kinaavi", "kinavi", "kinaawi", "kinave", "kenavi", "canavi", "kinavy",
        "ginavi", "kinnari", "கினாவி", "किनावी",
    )

    private val WAKE_PREFIXES = listOf(
        "hey", "ok", "okay", "hi", "hello", "yo", "listen",
        "ஏய்", "ஹே", "ஹாய்", "ஓகே", "சொல்லு", "டேய்",
        "हे", "अरे", "हेलो", "ओके", "सुनो",
    )

    fun extractAfterWakeWord(transcript: String, assistantName: String): WakeExtraction? {
        val raw = transcript.trim()
        if (raw.isEmpty()) return null
        val normalizedCustom = assistantName.trim().lowercase(Locale.ROOT)
        val aliases = buildList {
            if (normalizedCustom.isNotEmpty()) add(normalizedCustom)
            if (normalizedCustom.isEmpty() || normalizedCustom == "kinaavi") {
                addAll(KINAAVI_ALIASES)
            }
        }.distinct()

        val lowered = raw.lowercase(Locale.ROOT)
        for (alias in aliases) {
            for (prefix in WAKE_PREFIXES) {
                val pattern = Regex("^(?:.*\\b)?${Regex.escape(prefix)}[,\\s]+${Regex.escape(alias)}(?:[,\\s:!?]+(.*))?$", RegexOption.IGNORE_CASE)
                val match = pattern.find(lowered)
                if (match != null) {
                    val afterOffset = match.groups[1]?.range?.first ?: raw.length
                    val remainder = if (afterOffset < raw.length) raw.substring(afterOffset).trim() else ""
                    return WakeExtraction(matchedWake = true, commandAfterWake = remainder)
                }
            }
            // Direct invocation if sentence begins with the assistant name
            val direct = Regex("^${Regex.escape(alias)}(?:[,\\s:!?]+(.*))?$", RegexOption.IGNORE_CASE).find(lowered)
            if (direct != null) {
                val afterOffset = direct.groups[1]?.range?.first ?: raw.length
                val remainder = if (afterOffset < raw.length) raw.substring(afterOffset).trim() else ""
                return WakeExtraction(matchedWake = true, commandAfterWake = remainder)
            }
        }
        return null
    }

    fun parse(rawTranscript: String): VoiceCommand {
        val trimmed = rawTranscript.trim()
        if (trimmed.isEmpty()) return VoiceCommand.GreetingOnly

        val cleaned = trimmed
            .replace(Regex("[,!?.।]+$"), "")
            .trim()
        val lower = cleaned.lowercase(Locale.ROOT)

        // Cancel / Dismiss assistant
        if (lower in setOf("cancel", "never mind", "nevermind", "close", "dismiss", "nothing", "வேண்டாம்", "விடு", "छोड़ो", "कुछ नहीं")) {
            return VoiceCommand.CancelAssistant
        }

        // What's playing
        if (containsAny(lower, listOf(
                "what song", "what's playing", "whats playing", "which song", "who sang", "who sings",
                "current song", "now playing", "enna paatu", "enna song", "என்ன பாட்டு",
                "कौन सा गाना", "kaun sa gana", "yeh kaun sa",
            ))
        ) {
            return VoiceCommand.WhatsPlaying
        }

        // Sleep timer
        if (containsAny(lower, listOf("sleep timer", "stop music in", "pause in", "நிமிஷ", "स्लीप टाइमर", "मिनट में बंद"))) {
            if (containsAny(lower, listOf("cancel", "off", "stop timer", "clear", "ரத்து", "बंद कर"))) {
                return VoiceCommand.SleepTimer(0)
            }
            val minutes = extractFirstInt(lower) ?: 15
            return VoiceCommand.SleepTimer(minutes.coerceIn(1, 240))
        }

        // Volume commands
        if (containsAny(lower, listOf("volume", "sound", "loud", "quiet", "mute", "unmute", "சத்தம்", "वॉल्यूम", "आवाज़"))) {
            if (containsAny(lower, listOf("mute", "silent", "சத்தம் கம்ப்ளீட்", "म्यूट"))) {
                return VoiceCommand.Volume(VolumeAction.Mute)
            }
            val pct = extractFirstInt(lower)
            if (pct != null && containsAny(lower, listOf("to ", "percent", "%", "செட்", "पर"))) {
                return VoiceCommand.Volume(VolumeAction.SetPercent(pct.coerceIn(0, 100)))
            }
            if (containsAny(lower, listOf("max", "full", "100", "முழு"))) {
                return VoiceCommand.Volume(VolumeAction.Max)
            }
            if (containsAny(lower, listOf("up", "increase", "raise", "higher", "louder", "jaasti", "yethu", "ஏத்து", "அதிக", "बढ़ा", "तेज़"))) {
                return VoiceCommand.Volume(VolumeAction.Up)
            }
            if (containsAny(lower, listOf("down", "decrease", "lower", "softer", "kammi", "kurai", "குறை", "கம்மி", "कम"))) {
                return VoiceCommand.Volume(VolumeAction.Down)
            }
            if (pct != null) {
                return VoiceCommand.Volume(VolumeAction.SetPercent(pct.coerceIn(0, 100)))
            }
        }

        // Seek commands
        if (containsAny(lower, listOf("seek", "forward", "rewind", "backward", "jump", "munnadi", "pinnadi", "முன்னாடி", "பின்னாடி", "आगे", "पीछे")) &&
            !containsAny(lower, listOf("next song", "previous song", "adutha paatu"))
        ) {
            val sec = extractFirstInt(lower) ?: 15
            val isBack = containsAny(lower, listOf("rewind", "back", "pinnadi", "பின்னாடி", "पीछे"))
            return VoiceCommand.SeekBy(if (isBack) -sec else sec)
        }

        // Dolby Atmos & AutoPlay
        if (containsAny(lower, listOf("dolby", "atmos", "spatial audio"))) {
            val off = containsAny(lower, listOf("off", "disable", "stop", "ஆஃப்", "बंद"))
            return VoiceCommand.ToggleDolbyAtmos(enabled = !off)
        }
        if (containsAny(lower, listOf("autoplay", "auto play", "ஆட்டோபிளே"))) {
            val off = containsAny(lower, listOf("off", "disable", "stop", "ஆஃப்", "बंद"))
            return VoiceCommand.ToggleAutoplay(enabled = !off)
        }

        // Switch Video / Audio mode
        if (containsAny(lower, listOf("switch to video", "video mode", "show video", "வீடியோ போடு", "வீடியோ மாத்து"))) {
            return VoiceCommand.SwitchMediaMode(preferVideo = true)
        }
        if (containsAny(lower, listOf("switch to audio", "audio only", "audio mode", "music mode", "ஆடியோ மட்டும்"))) {
            return VoiceCommand.SwitchMediaMode(preferVideo = false)
        }

        // Like / Dislike
        if (containsAny(lower, listOf("unlike", "dislike", "remove like", "பிடிக்கல", "पसंद नहीं"))) {
            return VoiceCommand.Like(false)
        }
        if (containsAny(lower, listOf("like this", "love this", "favorite this", "add to favorite", "லைக் பண்ணு", "पसंद है", "लाइक"))) {
            return VoiceCommand.Like(true)
        }

        // Shuffle & Repeat
        if (containsAny(lower, listOf("shuffle", "ஷஃபிள்", "शफल"))) {
            val state = when {
                containsAny(lower, listOf("on", "enable", "start", "ஆன்", "चालू")) -> true
                containsAny(lower, listOf("off", "disable", "stop", "ஆஃப்", "बंद")) -> false
                else -> null
            }
            return VoiceCommand.Shuffle(state)
        }
        if (containsAny(lower, listOf("repeat", "loop", "ரிப்பீட்", "दोहरा"))) {
            val target = when {
                containsAny(lower, listOf("one", "single", "this song", "current", "ஒரே", "एक")) -> RepeatTarget.ONE
                containsAny(lower, listOf("off", "stop", "disable", "ஆஃப்", "बंद")) -> RepeatTarget.OFF
                containsAny(lower, listOf("all", "queue", "playlist", "எல்லா", "सभी")) -> RepeatTarget.ALL
                else -> RepeatTarget.TOGGLE
            }
            return VoiceCommand.Repeat(target)
        }

        // Screen navigation
        if (containsAny(lower, listOf("open ", "show ", "go to ", "திற", "காட்டு", "खोलो", "दिखाओ")) &&
            !containsAny(lower, listOf("play "))
        ) {
            screenTargetFor(lower)?.let { return VoiceCommand.OpenScreen(it) }
        }

        // UI customization (background themes, fonts, dimming, reset)
        detectAppearanceCommand(lower)?.let { return it }

        // Playback speed ("speed 1.5", "playback speed 2x", "normal speed")
        if (containsAny(lower, listOf("playback speed", "speed ", " வேகம்", "स्पीड"))) {
            val speed = when {
                containsAny(lower, listOf("normal", "1x", "1.0", "regular")) -> 1.0f
                else -> Regex("""(\d(?:\.\d+)?)""").find(lower)?.groupValues?.getOrNull(1)?.toFloatOrNull()?.coerceIn(0.5f, 2.5f)
            }
            if (speed != null) return VoiceCommand.SetPlaybackSpeed(speed)
        }

        // Podcast / Live Radio / Live TV voice launch
        if (containsAny(lower, listOf("podcast", "audiobook", "பாட்காஸ்ட்", "पॉडकास्ट"))) {
            val cleanedPod = extractPlayQuery(cleaned)
                .replace(Regex("""\b(podcast|podcasts|audiobook)\b""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "tamil" }
            return VoiceCommand.PlayPodcast(cleanedPod)
        }
        if (containsAny(lower, listOf("live tv", "tv channel", "television", "டிவி போடு", "டிவி", "टीवी"))) {
            val cleanedTv = extractPlayQuery(cleaned)
                .replace(Regex("""\b(live tv|tv channel|channel|tv)\b""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "tamil" }
            return VoiceCommand.PlayTvChannel(cleanedTv)
        }
        if (containsAny(lower, listOf("fm radio", "live radio", "radio station", "ரேடியோ", "रेडियो")) ||
            (containsAny(lower, listOf("radio")) && !containsAny(lower, listOf("start radio")))
        ) {
            val cleanedRadio = extractPlayQuery(cleaned)
                .replace(Regex("""\b(fm radio|live radio|radio station|radio)\b""", RegexOption.IGNORE_CASE), "")
                .trim()
                .ifBlank { "tamil" }
            return VoiceCommand.PlayRadioStation(cleanedRadio)
        }

        // Playback transport (only when there isn't a song query attached)
        if (isPureTransport(lower, listOf("pause", "stop", "stop playing", "niruthu", "niruthunga", "நிறுத்து", "நிறுத்துங்க", "रोको", "रुको", "बंद करो"))) {
            return VoiceCommand.Pause
        }
        if (isPureTransport(lower, listOf("next", "skip", "next song", "next track", "adutha", "adutha paatu", "அடுத்த பாட்டு", "அடுத்து", "अगला", "अगला गाना"))) {
            return VoiceCommand.Next
        }
        if (isPureTransport(lower, listOf("previous", "prev", "last song", "previous song", "munthaiya", "முந்தைய பாட்டு", "पिछला", "पिछला गाना"))) {
            return VoiceCommand.Previous
        }
        if (isPureTransport(lower, listOf("restart", "replay", "start over", "மீண்டும் போடு", "फिर से"))) {
            return VoiceCommand.Replay
        }
        if (isPureTransport(lower, listOf("play", "resume", "continue", "unpause", "தொடங்கு", "போடு", "चलाओ"))) {
            return VoiceCommand.Resume
        }

        // Detect language hint in utterance
        val languageCode = detectLanguageHint(lower)

        // Mood detection (explicit "mood" word OR strong mood request without specific artist/song title)
        detectMood(lower)?.let { mood ->
            // Distinguish "play sad Tamil songs" / "feeling blue mood" / "gaming mood" from specific song names
            if (isMoodRequest(lower, mood)) {
                return VoiceCommand.PlayMood(mood = mood, languageCode = languageCode)
            }
        }

        // Song / video / artist search query extraction
        val isVideo = containsAny(lower, listOf("video", "music video", "mv", "வீடியோ", "वीडियो"))
        val query = extractPlayQuery(cleaned)
        if (query.isNotBlank()) {
            return VoiceCommand.PlayQuery(
                query = query,
                languageCode = languageCode,
                isVideo = isVideo,
            )
        }

        return VoiceCommand.Unknown(cleaned)
    }

    private fun isPureTransport(lower: String, phrases: List<String>): Boolean {
        if (phrases.any { lower == it }) return true
        if (lower.split(Regex("\\s+")).size <= 3 && phrases.any { it in lower }) {
            return !containsAny(lower, listOf("by ", "from ", "song ", "music ")) ||
                phrases.any { lower == "next song" || lower == "previous song" || lower == "adutha paatu" || lower == "अगला गाना" || lower == "पिछला गाना" }
        }
        return false
    }

    private fun screenTargetFor(lower: String): AppScreenTarget? = when {
        containsAny(lower, listOf("download", "offline", "டவுன்லோட்")) -> AppScreenTarget.DOWNLOADS
        containsAny(lower, listOf("setting", "preference", "செட்டிங்", "सेटिंग")) -> AppScreenTarget.SETTINGS
        containsAny(lower, listOf("library", "saved", "playlist", "லைப்ரரி")) -> AppScreenTarget.LIBRARY
        containsAny(lower, listOf("replay", "stats", "wrapped")) -> AppScreenTarget.REPLAY
        containsAny(lower, listOf("search", "find", "தேடு", "खोज")) -> AppScreenTarget.SEARCH
        containsAny(lower, listOf("lyric", "வரிகள்", "लिरिक्स")) -> AppScreenTarget.LYRICS
        containsAny(lower, listOf("queue", "up next", "வரிசை")) -> AppScreenTarget.QUEUE
        containsAny(lower, listOf("player", "now playing")) -> AppScreenTarget.PLAYER
        containsAny(lower, listOf("home", "ஹோம்", "होम")) -> AppScreenTarget.HOME
        else -> null
    }

    internal fun detectLanguageHint(lower: String): String? = when {
        containsAny(lower, listOf("tamil and english", "tamil + english", "tanglish", "தமிழ் அண்ட் இங்கிலீஷ்")) -> "ta-en"
        containsAny(lower, listOf("tamil", "tamizh", "kollywood", "தமிழ்", "தமிழில்")) -> "ta"
        containsAny(lower, listOf("hindi", "bollywood", "हिंदी", "हिन्दी")) -> "hi"
        containsAny(lower, listOf("telugu", "tollywood", "தெலுங்கு", "तेलुगु")) -> "te"
        containsAny(lower, listOf("malayalam", "mollywood", "மலையாளம்", "मलयालम")) -> "ml"
        containsAny(lower, listOf("kannada", "sandalwood", "கன்னடம்", "कन्नड़")) -> "kn"
        containsAny(lower, listOf("punjabi", "bhangra", "பஞ்சாபி", "पंजाबी")) -> "pa"
        containsAny(lower, listOf("bengali", "bangla", "বাংলা")) -> "bn"
        containsAny(lower, listOf("marathi", "मराठी")) -> "mr"
        containsAny(lower, listOf("spanish", "espanol", "español")) -> "es"
        containsAny(lower, listOf("french", "français", "francais")) -> "fr"
        containsAny(lower, listOf("german", "deutsch")) -> "de"
        containsAny(lower, listOf("japanese", "j-pop", "jpop", "日本語")) -> "ja"
        containsAny(lower, listOf("korean", "k-pop", "kpop", "한국어")) -> "ko"
        containsAny(lower, listOf("arabic", "العربية")) -> "ar"
        containsAny(lower, listOf("english", "hollywood", "global", "இங்கிலீஷ்", "அங்கிலம்", "अंग्रेज़ी")) -> "en"
        else -> null
    }

    private fun detectAppearanceCommand(lower: String): VoiceCommand.ChangeAppearance? {
        val mentionsUi = containsAny(
            lower,
            listOf(
                "background", "wallpaper", "theme", "backdrop", "font", "typeface", "dim",
                "prism", "aurora", "obsidian", "ocean", "crimson", "emerald", "rose",
            ),
        )
        if (!mentionsUi) return null

        if (containsAny(lower, listOf("reset theme", "reset background", "default theme", "default background"))) {
            return VoiceCommand.ChangeAppearance(reset = true)
        }
        val bg = when {
            containsAny(lower, listOf("prism", "aurora")) -> "PRISM_AURORA"
            containsAny(lower, listOf("obsidian", "gold")) -> "OBSIDIAN_GOLD"
            containsAny(lower, listOf("ocean", "abyss")) -> "OCEAN_ABYSS"
            containsAny(lower, listOf("crimson", "sunset")) -> "CRIMSON_SUNSET"
            containsAny(lower, listOf("emerald", "mist")) -> "EMERALD_MIST"
            containsAny(lower, listOf("rose", "quartz")) -> "ROSE_QUARTZ"
            containsAny(lower, listOf("adaptive", "default backdrop")) -> "ADAPTIVE"
            else -> null
        }
        val font = when {
            containsAny(lower, listOf("serif", "editorial")) -> "EDITORIAL_SERIF"
            containsAny(lower, listOf("geometric")) -> "GEOMETRIC_SANS"
            containsAny(lower, listOf("rounded", "soft")) -> "ROUNDED_SOFT"
            containsAny(lower, listOf("mono", "studio")) -> "STUDIO_MONO"
            containsAny(lower, listOf("condensed", "display")) -> "CONDENSED_DISPLAY"
            containsAny(lower, listOf("airy", "light font")) -> "LIGHT_AIRY"
            containsAny(lower, listOf("classic bold", "bold font")) -> "CLASSIC_BOLD"
            containsAny(lower, listOf("script", "cursive", "artistic")) -> "ARTISTIC_SCRIPT"
            containsAny(lower, listOf("legacy")) -> "LEGACY"
            containsAny(lower, listOf("default font")) -> "DEFAULT"
            else -> null
        }
        val dim = if ("dim" in lower) extractFirstInt(lower)?.coerceIn(0, 80) else null
        return if (bg != null || font != null || dim != null) {
            VoiceCommand.ChangeAppearance(backgroundStyleName = bg, fontName = font, dimPercent = dim)
        } else {
            null
        }
    }

    internal fun detectMood(lower: String): TopPickMood? = when {
        containsAny(lower, listOf("heartbreak", "breakup", "break up", "broken heart", "ditch")) -> TopPickMood.HEARTBREAK
        containsAny(lower, listOf("feeling blue", "sad", "melancholy", "sogam", "sogamana", "சோகம்", "சோகமான", "உடைந்த", "उदास", "दुखी", "दर्द")) -> TopPickMood.FEELING_BLUE
        containsAny(lower, listOf("gaming", "gamer", "esports", "bgmi", "pubg", "கேமிங்", "गेमिंग")) -> TopPickMood.GAMING
        containsAny(lower, listOf("energy", "energetic", "workout", "gym", "pump", "hype", "mass", "kuthu", "எனர்ஜி", "வொர்க்அவுட்", "एनर्जी", "वर्कआउट")) -> TopPickMood.ENERGY
        containsAny(lower, listOf("relax", "calm", "chill", "unwind", "peaceful", "ரிலாக்ஸ்", "அமைதி", "रिलैक्स", "शांत")) -> TopPickMood.RELAX
        containsAny(lower, listOf("focus", "study", "work", "concentration", "reading", "படிப்பு", "கவனம்", "फोकस", "पढ़ाई")) -> TopPickMood.FOCUS
        containsAny(lower, listOf("feel good", "happy", "joy", "upbeat", "good mood", "சந்தோஷம்", "खुश")) -> TopPickMood.FEEL_GOOD
        containsAny(lower, listOf("romantic", "romance", "love", "kadhal", "காதல்", "लव", "रोमांटिक")) -> TopPickMood.LOVE
        containsAny(lower, listOf("home", "cozy", "weekend", "வீடு", "घर")) && containsAny(lower, listOf("mood", "songs", "vibe", "mix", "paatu")) -> TopPickMood.HOME
        else -> null
    }

    private fun isMoodRequest(lower: String, mood: TopPickMood): Boolean {
        if ("mood" in lower || "vibe" in lower || "mix" in lower || "station" in lower) return true
        val genericWords = listOf(
            "play", "put", "some", "song", "songs", "music", "tracks", "playlist", "podu", "paatu", "gaane", "gana",
            "in", "for", "me", "feeling", "i'm", "im", "am", "feel",
            "tamil", "hindi", "telugu", "malayalam", "kannada", "punjabi", "english", "tanglish",
            "எனக்கு", "பாட்டு", "போடு", "தமிழ்", "தமிழில்", "गाने", "चलाओ", "गाना",
            "sad", "happy", "relax", "relaxing", "chill", "chilling", "calm", "energy", "energetic",
            "workout", "gaming", "focus", "study", "love", "romantic", "heartbreak", "breakup", "blue",
            "sogam", "sogamana", "kadhal", "சோகம்", "சோகமான", "ரிலாக்ஸ்", "காதல்", "கேமிங்",
            "उदास", "दुखी", "प्यार", "रिलैक्स", "एनर्जी", "लव",
        )
        val tokens = lower.split(Regex("\\s+")).filter { it.isNotBlank() }
        // If essentially every token is a mood/generic carrier word (or e.g. "I'm feeling blue"), it's a Mood command, not a specific track title!
        val nonGeneric = tokens.count { tok -> tok !in genericWords }
        return nonGeneric <= 1 && (mood != TopPickMood.LOVE || "love" in lower && "songs" in lower || "kadhal" in lower || "mood" in lower || "காதல்" in lower || "लव" in lower)
    }

    internal fun extractPlayQuery(cleaned: String): String {
        var q = cleaned
        val leadPrefixes = listOf(
            "could you please play ", "can you please play ", "can you play ", "please play ",
            "play the song ", "play song ", "play video ", "play music ", "play ", "put on ",
            "search and play ", "search for ", "search ", "listen to ",
            "எனக்கு ", "தயவுசெய்து ", "இந்த பாட்டு போடு ", "பாட்டு போடு ",
            "मुझे ", "मेरे लिए ", "गाना चलाओ ", "चलाओ ",
        )
        var changed = true
        while (changed) {
            changed = false
            val low = q.lowercase(Locale.ROOT)
            for (prefix in leadPrefixes) {
                if (low.startsWith(prefix)) {
                    q = q.substring(prefix.length).trim()
                    changed = true
                    break
                }
            }
        }
        // Strip trailing Tamil / Tanglish / Hindi / English carrier words
        val trailSuffixes = listOf(
            " song podu", " paatu podu", " video podu", " song play pannu", " podu", " pannu",
            " paatu", " பாட்டு போடு", " வீடியோ போடு", " போடு", " பாட்டு",
            " गाना चलाओ", " चलाओ", " सुनाओ", " गाना",
            " song for me", " for me", " please", " right now",
        )
        changed = true
        while (changed) {
            changed = false
            val low = q.lowercase(Locale.ROOT)
            for (suffix in trailSuffixes) {
                if (low.endsWith(suffix) && q.length > suffix.length + 1) {
                    q = q.substring(0, q.length - suffix.length).trim()
                    changed = true
                    break
                }
            }
        }
        return q.trim()
    }

    private fun extractFirstInt(text: String): Int? =
        Regex("\\b(\\d{1,3})\\b").find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()

    private fun containsAny(haystack: String, needles: List<String>): Boolean =
        needles.any { it in haystack }
}
