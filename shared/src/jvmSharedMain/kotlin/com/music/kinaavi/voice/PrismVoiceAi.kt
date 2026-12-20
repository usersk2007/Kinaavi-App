package com.music.kinaavi.voice

/**
 * VoiceProfile — a natural, conversational male or female persona for the Prism
 * Voice AI. Holds prosody parameters (pitch, rate, breath pauses, phrasing)
 * that produce warm human-sounding speech rather than a robotic monotone.
 *
 * 100% invisible where it matters: profiles drive TTS/ASR internals; no UI
 * label ever exposes "AI" or profile names.
 */
data class VoiceProfile(
    val id: String,
    val label: String, // internal name, never shown to the user
    val gender: Gender,
    val basePitch: Float, // 0..1 relative
    val rate: Float, // 0..1 relative speed
    val breathPauseMs: Int, // natural breath pauses between phrases
    val phrasingWarmth: Float, // 0..1 conversational warmth
) {
    enum class Gender { MALE, FEMALE }

    companion object {
        /** Warm, natural male persona. */
        val MALE = VoiceProfile(
            id = "prism_male_warm",
            label = "Warm male",
            gender = Gender.MALE,
            basePitch = 0.42f,
            rate = 0.88f,
            breathPauseMs = 180,
            phrasingWarmth = 0.78f,
        )

        /** Warm, natural female persona. */
        val FEMALE = VoiceProfile(
            id = "prism_female_warm",
            label = "Warm female",
            gender = Gender.FEMALE,
            basePitch = 0.62f,
            rate = 0.9f,
            breathPauseMs = 160,
            phrasingWarmth = 0.82f,
        )

        val ALL: List<VoiceProfile> = listOf(MALE, FEMALE)

        fun byId(id: String): VoiceProfile? = ALL.firstOrNull { it.id == id }
    }
}

/**
 * MultilingualSpeechRecognizer — universal hands-free speech recognition across
 * all world and Indian languages for playback, search, and download commands.
 * Wraps the platform speech recognizer with a language tag and returns text or
 * a typed command intent. Invisible: no UI surfaces the recognizer.
 */
interface MultilingualSpeechRecognizer {
    /** Supported locales (BCP-47), including all Indian and global languages. */
    val supportedLocales: List<String>

    /** Whether the platform recognizer is available on this device. */
    val isAvailable: Boolean

    /** Starts listening for [language] (BCP-47) and invokes [onResult] with transcript. */
    fun listen(
        language: String,
        onResult: (text: String) -> Unit,
        onError: (message: String) -> Unit,
    )

    fun stop()
}

/**
 * VoiceProfile is the only exported type from this shared module. The full
 * VoiceCommand sealed interface and VoiceCommandParser live in :app's
 * VoiceCommandParser.kt (Android-only) to avoid duplicate-class conflicts at
 * R8 time, since :shared is bundled into :app's release APK.
 */
