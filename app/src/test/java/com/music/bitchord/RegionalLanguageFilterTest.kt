package com.music.bitchord

import com.music.bitchord.data.LocaleTags
import com.music.bitchord.data.RegionalLanguageFilter
import com.music.bitchord.data.model.HomeShelf
import com.music.bitchord.data.model.ShelfItem
import com.music.bitchord.data.model.ShelfLayout
import com.music.bitchord.data.model.Song
import com.music.bitchord.playback.QueueBuilder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RegionalLanguageFilterTest {

    private fun song(
        id: String,
        title: String,
        artist: String,
        album: String? = null,
        isVideo: Boolean = false,
    ) = Song(
        videoId = id,
        title = title,
        artist = artist,
        albumName = album,
        thumbnailUrl = null,
        isVideo = isVideo,
    )

    @Test
    fun `indian regional languages map to IN in LocaleTags`() {
        assertEquals("IN", LocaleTags.ytGl("ta"))
        assertEquals("IN", LocaleTags.ytGl("hi"))
        assertEquals("IN", LocaleTags.ytSearchGl("ta"))
        assertEquals("IN", LocaleTags.ytSearchGl("hi"))
    }

    @Test
    fun `listener listening mostly to tamil builds a tamil profile even under english UI`() {
        val history = listOf(
            song("1", "Coolie Disco", "Anirudh Ravichander"),
            song("2", "Monica (Tamil)", "Anirudh Ravichander"),
            song("3", "Uyire", "A. R. Rahman"),
            song("4", "Rowdy Baby", "Dhanush, Yuvan Shankar Raja"),
        )
        val profile = RegionalLanguageFilter.buildProfile("en", history, listOf("Anirudh Ravichander"))

        assertEquals("ta", profile.primaryLanguage)
        assertTrue("anirudh ravichander" in profile.trustedArtists)
        assertTrue("yuvan shankar raja" in profile.trustedArtists)
    }

    @Test
    fun `viewing a tamil video excludes hindi telugu and unrelated foreign video suggestions`() {
        val seed = song(
            id = "seed",
            title = "Arabic Kuthu (Tamil Official Video)",
            artist = "Anirudh Ravichander",
            isVideo = true,
        )
        val candidates = listOf(
            song("v1", "Hukum Video Song", "Anirudh Ravichander", isVideo = true),
            song("v2", "Kesariya (Hindi)", "Arijit Singh", isVideo = true),
            song("v3", "Pushpa Title Song (Telugu)", "Devi Sri Prasad", isVideo = true),
            song("v4", "நீ தானே என் பொன்வசந்தம்", "Ilaiyaraaja", isVideo = true),
            song("v5", "Shape of You", "Ed Sheeran", isVideo = true),
        )
        val profile = RegionalLanguageFilter.ListenerRegionalProfile(
            primaryLanguage = "ta",
            trustedArtists = setOf("anirudh ravichander", "ilaiyaraaja"),
        )

        val extended = QueueBuilder.extend(
            existing = listOf(seed),
            candidates = candidates,
            limit = 10,
            preferVideos = true,
            targetLanguage = "ta",
            trustedArtists = profile.trustedArtists,
            strictRegional = true,
        )

        assertEquals(listOf("v1", "v4"), extended.map { it.videoId })
    }

    @Test
    fun `home video and listen again shelves filter out non-tamil items`() {
        val profile = RegionalLanguageFilter.ListenerRegionalProfile(
            primaryLanguage = "ta",
            trustedArtists = setOf("anirudh ravichander", "yuvan shankar raja"),
        )
        val videoShelf = HomeShelf(
            title = "Recommended music videos",
            layout = ShelfLayout.VIDEO,
            items = listOf(
                ShelfItem("Vaathi Coming Video", "Anirudh Ravichander", null, "t1", null, isVideo = true),
                ShelfItem("Tauba Tauba (Hindi Video)", "Karan Aujla", null, "h1", null, isVideo = true),
                ShelfItem("Devara (Telugu)", "Anirudh Ravichander", null, "te1", null, isVideo = true),
                ShelfItem("Random Pop Video", "Unknown Global Artist", null, "g1", null, isVideo = true),
            ),
        )
        val listenAgain = HomeShelf(
            title = "Listen again",
            layout = ShelfLayout.LIST,
            items = listOf(
                ShelfItem("Yuvan Mashup (Tamil)", "Yuvan Shankar Raja", null, "t2", null),
                ShelfItem("Bhojpuri Hit", "Pawan Singh", null, "h2", null),
            ),
        )

        val filtered = RegionalLanguageFilter.filterShelves(listOf(videoShelf, listenAgain), profile)

        assertEquals(2, filtered.size)
        assertEquals(listOf("t1"), filtered[0].items.map { it.videoId })
        assertEquals(listOf("t2"), filtered[1].items.map { it.videoId })
        assertFalse(filtered[0].items.any { it.videoId == "te1" || it.videoId == "h1" })
    }
}
