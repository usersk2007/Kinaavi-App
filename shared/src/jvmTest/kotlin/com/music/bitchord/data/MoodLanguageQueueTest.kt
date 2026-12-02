package com.music.bitchord.data

import com.music.bitchord.data.model.Song
import com.music.bitchord.data.model.TopPickMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MoodLanguageQueueTest {

    @Test
    fun `moodSearchQueries builds language-targeted queries for single and Tanglish choices`() {
        val tamilRelax = TopPicks.moodSearchQueries(TopPickMood.RELAX, "ta")
        assertEquals(listOf("Tamil relaxing chill"), tamilRelax)

        val tanglishEnergy = TopPicks.moodSearchQueries(TopPickMood.ENERGY, "ta-en")
        assertEquals(listOf("Tamil energetic party workout", "English energetic party workout"), tanglishEnergy)

        val hindiBlue = TopPicks.moodSearchQueries(TopPickMood.FEELING_BLUE, "hi")
        assertEquals(listOf("Hindi sad melody"), hindiBlue)
    }

    @Test
    fun `scoreMoodShelf heavily prioritizes chosen language hints over generic mood words`() {
        val hindiShelfScore = TopPicks.scoreMoodShelf(
            shelfTitle = "Bollywood Sad Hits",
            mood = TopPickMood.FEELING_BLUE,
            hints = listOf("bollywood"),
            languageCode = "ta",
        )
        val tamilShelfScore = TopPicks.scoreMoodShelf(
            shelfTitle = "Kollywood Tamil Sad Melodies",
            mood = TopPickMood.FEELING_BLUE,
            hints = listOf("bollywood"),
            languageCode = "ta",
        )
        assertTrue(tamilShelfScore > hindiShelfScore)
    }

    @Test
    fun `filterMoodSongsForLanguage removes conflicting regional tracks and keeps chosen language first`() {
        val mixedSongs = listOf(
            Song(videoId = "h1", title = "Tum Hi Ho", artist = "Arijit Singh", thumbnailUrl = null, albumName = "Hindi Romantic"),
            Song(videoId = "t1", title = "Munbe Vaa (Tamil)", artist = "A. R. Rahman, Shreya Ghoshal", thumbnailUrl = null),
            Song(videoId = "t2", title = "New York Nagaram", artist = "A. R. Rahman", thumbnailUrl = null),
            Song(videoId = "te1", title = "Inkem Inkem Telugu", artist = "Sid Sriram", thumbnailUrl = null),
        )

        val tamilResult = TopPicks.filterMoodSongsForLanguage(mixedSongs, "ta")
        assertTrue(tamilResult.any { it.videoId == "t1" })
        assertTrue(tamilResult.any { it.videoId == "t2" })
        assertFalse(tamilResult.any { it.videoId == "h1" })
        assertFalse(tamilResult.any { it.videoId == "te1" })
        assertEquals("t1", tamilResult.first().videoId)

        val tanglishResult = TopPicks.filterMoodSongsForLanguage(mixedSongs, "ta-en")
        assertTrue(tanglishResult.any { it.videoId == "t1" })
        assertFalse(tanglishResult.any { it.videoId == "h1" })
    }

    @Test
    fun `moodStation carries languageCode and merges language hints`() {
        val station = TopPicks.moodStation(TopPickMood.GAMING, hints = listOf("indian"), languageCode = "ta")
        assertEquals("ta", station.languageCode)
        assertTrue("tamil" in station.hints)
        assertTrue("indian" in station.hints)

        val allStation = TopPicks.moodStation(TopPickMood.GAMING, languageCode = "all")
        assertEquals(null, allStation.languageCode)
    }
}
