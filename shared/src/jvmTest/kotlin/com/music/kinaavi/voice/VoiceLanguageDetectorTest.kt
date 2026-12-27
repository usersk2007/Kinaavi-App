package com.music.kinaavi.voice

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceLanguageDetectorTest {

    @Test
    fun tanglishIsDetectedAsRomanizedTamil() {
        val guess = VoiceLanguageDetector.detect("enna paatu play pannu romba nalla irukku")
        assertEquals("ta-Latn", guess.tag)
        assertTrue(guess.romanized)
    }

    @Test
    fun tamilScriptIsDetectedDirectly() {
        val guess = VoiceLanguageDetector.detect("இந்த பாடலை வாசி")
        assertEquals("ta-IN", guess.tag)
    }

    @Test
    fun hinglishIsDetectedAsRomanizedHindi() {
        val guess = VoiceLanguageDetector.detect("mujhe yeh gaana chalao")
        assertEquals("hi-Latn", guess.tag)
    }

    @Test
    fun plainEnglishStaysEnglish() {
        val guess = VoiceLanguageDetector.detect("play the song please turn the volume up")
        assertEquals("en-IN", guess.tag)
    }

    @Test
    fun devanagariIsHindi() {
        val guess = VoiceLanguageDetector.detect("यह गाना बजाओ")
        assertEquals("hi-IN", guess.tag)
    }

    @Test
    fun emptyTextDefaultsToEnglishWithNoConfidence() {
        val guess = VoiceLanguageDetector.detect("   ")
        assertEquals("en-IN", guess.tag)
        assertEquals(0f, guess.confidence, 0.001f)
    }

    @Test
    fun asrCatalogHasMultilingualFallbackForTamil() {
        val models = OnDeviceAsrModels.forLanguage("ta-Latn")
        assertTrue(models.isNotEmpty())
        assertTrue(models.all { it.languageTag == "multi" || it.languageTag == "ta" })
        assertTrue(OnDeviceAsrModels.totalSizeMb(models) > 0)
    }
}
