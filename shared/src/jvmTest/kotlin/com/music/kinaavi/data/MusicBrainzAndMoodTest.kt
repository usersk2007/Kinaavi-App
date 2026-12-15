package com.music.kinaavi.data

import com.music.kinaavi.data.metadata.MoodClassifier
import com.music.kinaavi.data.metadata.MusicBrainzArtistClient
import com.music.kinaavi.data.metadata.SongMood
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MusicBrainzAndMoodTest {

    @Test
    fun parsesArtistStartingView() {
        val json = """
            {
              "artists": [{
                "id": "mb-123",
                "name": "Test Composer",
                "type": "Person",
                "country": "IN",
                "life-span": {"begin": "1970-01-01", "end": null},
                "begin-area": {"name": "Madurai"},
                "disambiguation": "Indian composer",
                "relations": [
                  {"type": "member of band", "artist": {"name": "The Waves"}}
                ]
              }]
            }
        """.trimIndent()
        val view = MusicBrainzArtistClient.parseArtistJson(json)
        assertEquals("mb-123", view?.mbid)
        assertEquals(1970, view?.startingYear)
        assertEquals("Madurai", view?.startingCity)
        assertEquals("IN", view?.country)
        assertEquals(listOf("The Waves"), view?.members)
        assertTrue(view?.milestones?.any { it.label == "Born" && it.year == 1970 } == true)
        assertTrue(view!!.startingViewLine.contains("1970"))
    }

    @Test
    fun unparsableJsonReturnsNull() {
        assertNull(MusicBrainzArtistClient.parseArtistJson("not json"))
        assertNull(MusicBrainzArtistClient.parseArtistJson("""{"nope": true}"""))
    }

    @Test
    fun devotionalKeywordsClassifyAsDevotional() {
        assertEquals(
            SongMood.DEVOTIONAL,
            MoodClassifier.primary("Krishna Bhajan", artist = "Devotional Singer"),
        )
    }

    @Test
    fun sadLoveBalladClassifiesMelancholicOrRomantic() {
        val primary = MoodClassifier.primary("Miss You Love", lyricsText = "alone and lonely breakup pain")
        assertTrue(primary == SongMood.MELANCHOLIC || primary == SongMood.ROMANTIC)
    }

    @Test
    fun highBpmBoostsEnergy() {
        val tags = MoodClassifier.classify("Some Track", bpm = 180)
        assertTrue(tags.any { it.mood == SongMood.ENERGETIC })
    }
}
