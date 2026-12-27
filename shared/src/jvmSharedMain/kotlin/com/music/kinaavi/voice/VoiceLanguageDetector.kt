package com.music.kinaavi.voice

/**
 * Decides which language (and script) a voice transcript is in, so the right
 * recognizer locale / TTS voice / parser can be picked — including romanized
 * code-mixed speech ("Tanglish", Hinglish, Teglish) that script checks miss.
 *
 * Pure logic over the transcript text: native scripts are detected by Unicode
 * block first (unambiguous), then Latin text is scored against small
 * function-word vocabularies per language. No network, no API keys.
 */
object VoiceLanguageDetector {

    data class Guess(
        /** BCP-47 tag, e.g. "ta-IN", "ta-Latn" (Tanglish), "hi-Latn", "en-IN". */
        val tag: String,
        /** "Tamil", "Tamil (romanized)", "English", … */
        val scriptLabel: String,
        val confidence: Float,
        val romanized: Boolean,
    )

    fun detect(rawText: String): Guess {
        val text = rawText.trim()
        if (text.isEmpty()) return Guess("en-IN", "English", 0f, false)

        scriptGuess(text)?.let { return it }

        val tokens = text.lowercase().split(Regex("[^\\p{L}]+")).filter { it.isNotBlank() }
        val scores = mutableMapOf<String, Int>()
        fun bump(tag: String, words: Set<String>) {
            scores[tag] = (scores[tag] ?: 0) + tokens.count { it in words }
        }
        bump("ta-Latn", TANGGLISH)
        bump("hi-Latn", HINGLISH)
        bump("te-Latn", TEGLISH)
        bump("ml-Latn", MANGGLISH)
        bump("en", ENGLISH_HINTS)

        val total = scores.values.sum()
        if (total == 0) return Guess("en-IN", "English", 0.3f, false)
        val best = scores.maxByOrNull { it.value }!!
        val label = when (best.key) {
            "ta-Latn" -> "Tamil (romanized)"
            "hi-Latn" -> "Hindi (romanized)"
            "te-Latn" -> "Telugu (romanized)"
            "ml-Latn" -> "Malayalam (romanized)"
            else -> "English"
        }
        val tag = if (best.key == "en") "en-IN" else best.key
        return Guess(tag, label, best.value.toFloat() / total, best.key != "en")
    }

    private fun scriptGuess(text: String): Guess? {
        for (c in text) {
            val cp = c.code
            val hit: Pair<String, String>? = when (cp) {
                in 0x0B80..0x0BFF -> "ta-IN" to "Tamil"
                in 0x0900..0x097F -> "hi-IN" to "Hindi"
                in 0x0C00..0x0C7F -> "te-IN" to "Telugu"
                in 0x0D00..0x0D7F -> "ml-IN" to "Malayalam"
                in 0x0C80..0x0CFF -> "kn-IN" to "Kannada"
                in 0x0980..0x09FF -> "bn-IN" to "Bengali"
                in 0x0A80..0x0AFF -> "gu-IN" to "Gujarati"
                in 0x0A00..0x0A7F -> "pa-IN" to "Punjabi"
                in 0x0600..0x06FF, in 0x0750..0x077F -> "ur-IN" to "Urdu"
                in 0x0590..0x05FF -> "he-IL" to "Hebrew"
                in 0x0400..0x04FF -> "ru-RU" to "Russian"
                in 0x4E00..0x9FFF -> "zh-CN" to "Chinese"
                in 0x3040..0x309F, in 0x30A0..0x30FF -> "ja-JP" to "Japanese"
                in 0xAC00..0xD7AF -> "ko-KR" to "Korean"
                in 0x0E00..0x0E7F -> "th-TH" to "Thai"
                in 0x0370..0x03FF -> "el-GR" to "Greek"
                else -> null
            }
            if (hit != null) return Guess(hit.first, hit.second, 1f, false)
        }
        return null
    }

    private val TANGGLISH = setOf(
        "enna", "epdi", "eppadi", "sollu", "pannu", "paatu", "padu", "romba",
        "konjam", "illai", "irukku", "venum", "vendum", "seyyu", "seidhu",
        "kelu", "ketka", "vaanga", "poitu", "eppa", "evlo", "yaaru", "edhu",
        "inga", "anga", "sapidu", "nalla", "super", "arputham", "mudiyum",
    )
    private val HINGLISH = setOf(
        "mujhe", "gaana", "gana", "chalao", "chalao", "bajao", "kya", "nahi",
        "nahin", "bahut", "mera", "tera", "uska", "yeh", "woh", "kaise", "kab",
        "kyun", "accha", "acha", "theek", "chahiye", "sunao", "lagao",
    )
    private val TEGLISH = setOf(
        "enti", "ela", "cheppu", "paadu", "avunu", "ledhu", "konchem", "baaga",
        "emiti", "ekkada", "ekkada", "chala", "super", "vinavachu", "padali",
    )
    private val MANGGLISH = setOf(
        "entha", "cheyyuka", "paattu", "evide", "angane", "koncham", "sheda",
        "undallo", "illa", "enthina", "paripadi", "kelkuka",
    )
    private val ENGLISH_HINTS = setOf(
        "the", "is", "are", "play", "song", "music", "please", "turn", "volume",
        "what", "when", "where", "who", "loop", "shuffle", "next", "previous",
        "set", "open", "show", "download",
    )
}

/**
 * Catalog of optional on-device ASR models the user can download per language.
 * Nothing is bundled in the APK (storage stays small); the system recognizer
 * remains the zero-download default. Sizes are the published file sizes.
 */
object OnDeviceAsrModels {

    data class Spec(
        val id: String,
        /** Primary BCP-47 language this model serves best. */
        val languageTag: String,
        val displayName: String,
        val downloadUrl: String,
        val approxSizeMb: Int,
        val format: String,
    )

    val catalog: List<Spec> = listOf(
        Spec(
            id = "whisper-tiny",
            languageTag = "multi",
            displayName = "Whisper Tiny (multilingual, smallest)",
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-tiny.bin",
            approxSizeMb = 75,
            format = "whisper.cpp GGML",
        ),
        Spec(
            id = "whisper-base",
            languageTag = "multi",
            displayName = "Whisper Base (multilingual, better accuracy)",
            downloadUrl = "https://huggingface.co/ggerganov/whisper.cpp/resolve/main/ggml-base.bin",
            approxSizeMb = 142,
            format = "whisper.cpp GGML",
        ),
        Spec(
            id = "vosk-small-en",
            languageTag = "en",
            displayName = "Vosk Small English (offline streaming)",
            downloadUrl = "https://alphacephei.com/vosk/models/vosk-model-small-en-us-0.15.zip",
            approxSizeMb = 40,
            format = "Vosk",
        ),
    )

    /** Models usable for [languageTag] ("ta-IN", "ta-Latn", "en", …), best first. */
    fun forLanguage(languageTag: String): List<Spec> {
        val lang = languageTag.substringBefore('-').substringBefore('_').lowercase()
        val exact = catalog.filter { it.languageTag == lang }
        val multilingual = catalog.filter { it.languageTag == "multi" }
        return exact + multilingual
    }

    fun totalSizeMb(specs: List<Spec>): Int = specs.sumOf { it.approxSizeMb }
}
