package com.music.kinaavi.data

import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedPolicyTest {

    private fun item(id: String, title: String, subtitle: String = "") =
        ShelfItem(title = title, subtitle = subtitle, thumbnailUrl = null, videoId = id, browseId = null)

    @Test
    fun madeForYouShelfIsRemovedEntirely() {
        val shelves = listOf(
            HomeShelf("Made For You", listOf(item("1", "A"), item("2", "B"), item("3", "C"))),
            HomeShelf("Tamil Hits", listOf(item("4", "Tamil Song"))),
        )
        val result = RegionalLanguageFilter.filterShelves(
            shelves,
            RegionalLanguageFilter.ListenerRegionalProfile(primaryLanguage = "ta"),
        )
        assertTrue(result.none { it.title.contains("Made For You", ignoreCase = true) })
        assertTrue(result.any { it.title == "Tamil Hits" })
    }

    @Test
    fun madeForYouDetectionIsCaseInsensitive() {
        assertTrue(RegionalLanguageFilter.isMadeForYouShelf(HomeShelf("made for you", emptyList())))
        assertFalse(RegionalLanguageFilter.isMadeForYouShelf(HomeShelf("Quick picks", emptyList())))
    }

    @Test
    fun historyOnlyFilterKeepsPlayedTracksAndTrustedArtists() {
        val items = listOf(
            item("h1", "Played", "Artist A"),
            item("n1", "New", "Artist B"),
            item("n2", "Other", "Artist A"),
        )
        val kept = RegionalLanguageFilter.filterHistoryOnlyItems(items, setOf("h1"), setOf("artist a"))
        assertEquals(listOf("h1", "n2"), kept.map { it.videoId })
        val ranked = RegionalLanguageFilter.rankHistoryFirst(items, setOf("n1"))
        assertEquals("n1", ranked.first().videoId)
    }
}
