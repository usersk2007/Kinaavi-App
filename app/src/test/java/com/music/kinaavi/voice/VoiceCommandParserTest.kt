package com.music.kinaavi.voice

import com.music.kinaavi.data.model.TopPickMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandParserTest {

    @Test
    fun `wake word handles custom assistant name and Kino or Kinaavi phonetic variants`() {
        val defaultWake = VoiceCommandParser.extractAfterWakeWord("Hey Kinaavi", "Kinaavi")
        assertNotNull(defaultWake)
        assertEquals("", defaultWake?.commandAfterWake)

        val inlineWake = VoiceCommandParser.extractAfterWakeWord("Hey Kinavi play Leo Naa Ready", "Kinaavi")
        assertNotNull(inlineWake)
        assertEquals("play Leo Naa Ready", inlineWake?.commandAfterWake)

        val customWake = VoiceCommandParser.extractAfterWakeWord("Ok Jarvis pause", "Jarvis")
        assertNotNull(customWake)
        assertEquals("pause", customWake?.commandAfterWake)

        val unrelated = VoiceCommandParser.extractAfterWakeWord("play some music please", "Kinaavi")
        assertNull(unrelated)
    }

    @Test
    fun `parses English Tamil Tanglish and Hindi transport and volume commands`() {
        assertEquals(VoiceCommand.Pause, VoiceCommandParser.parse("Pause"))
        assertEquals(VoiceCommand.Pause, VoiceCommandParser.parse("paatu niruthu"))
        assertEquals(VoiceCommand.Pause, VoiceCommandParser.parse("गाना रोको"))
        assertEquals(VoiceCommand.Next, VoiceCommandParser.parse("அடுத்த பாட்டு"))
        assertEquals(VoiceCommand.Previous, VoiceCommandParser.parse("पिछला गाना"))
        assertEquals(VoiceCommand.Volume(VolumeAction.Up), VoiceCommandParser.parse("சத்தம் ஏத்து"))
        assertEquals(VoiceCommand.Volume(VolumeAction.SetPercent(65)), VoiceCommandParser.parse("set volume to 65 percent"))
        assertEquals(VoiceCommand.SleepTimer(25), VoiceCommandParser.parse("set sleep timer for 25 minutes"))
        assertEquals(VoiceCommand.SleepTimer(0), VoiceCommandParser.parse("cancel sleep timer"))
        assertEquals(VoiceCommand.ToggleDolbyAtmos(true), VoiceCommandParser.parse("turn on dolby atmos"))
    }

    @Test
    fun `parses mood and regional language combinations`() {
        val blueTamil = VoiceCommandParser.parse("play feeling blue Tamil songs")
        assertTrue(blueTamil is VoiceCommand.PlayMood)
        blueTamil as VoiceCommand.PlayMood
        assertEquals(TopPickMood.FEELING_BLUE, blueTamil.mood)
        assertEquals("ta", blueTamil.languageCode)

        val gamingTanglish = VoiceCommandParser.parse("gaming mood Tamil and English")
        assertTrue(gamingTanglish is VoiceCommand.PlayMood)
        gamingTanglish as VoiceCommand.PlayMood
        assertEquals(TopPickMood.GAMING, gamingTanglish.mood)
        assertEquals("ta-en", gamingTanglish.languageCode)

        val sadHindi = VoiceCommandParser.parse("sad Hindi mood")
        assertTrue(sadHindi is VoiceCommand.PlayMood)
        sadHindi as VoiceCommand.PlayMood
        assertEquals(TopPickMood.FEELING_BLUE, sadHindi.mood)
        assertEquals("hi", sadHindi.languageCode)
    }

    @Test
    fun `extracts song and video search queries cleanly across languages`() {
        val song = VoiceCommandParser.parse("play Naa Ready from Leo in Tamil")
        assertTrue(song is VoiceCommand.PlayQuery)
        song as VoiceCommand.PlayQuery
        assertEquals("Naa Ready from Leo in Tamil", song.query)
        assertEquals("ta", song.languageCode)
        assertEquals(false, song.isVideo)

        val tanglishQuery = VoiceCommandParser.parse("Anirudh Arabic Kuthu song podu")
        assertTrue(tanglishQuery is VoiceCommand.PlayQuery)
        tanglishQuery as VoiceCommand.PlayQuery
        assertEquals("Anirudh Arabic Kuthu", tanglishQuery.query)

        val videoQuery = VoiceCommandParser.parse("play video Kanmani Anbodu")
        assertTrue(videoQuery is VoiceCommand.PlayQuery)
        videoQuery as VoiceCommand.PlayQuery
        assertEquals("Kanmani Anbodu", videoQuery.query)
        assertEquals(true, videoQuery.isVideo)
    }

    @Test
    fun `parses voice appearance customization commands`() {
        val bgCmd = VoiceCommandParser.parse("set ocean abyss background")
        assertTrue(bgCmd is VoiceCommand.ChangeAppearance)
        bgCmd as VoiceCommand.ChangeAppearance
        assertEquals("OCEAN_ABYSS", bgCmd.backgroundStyleName)

        val fontCmd = VoiceCommandParser.parse("change font to editorial serif")
        assertTrue(fontCmd is VoiceCommand.ChangeAppearance)
        fontCmd as VoiceCommand.ChangeAppearance
        assertEquals("EDITORIAL_SERIF", fontCmd.fontName)

        val resetCmd = VoiceCommandParser.parse("reset theme")
        assertEquals(VoiceCommand.ChangeAppearance(reset = true), resetCmd)
    }
}
