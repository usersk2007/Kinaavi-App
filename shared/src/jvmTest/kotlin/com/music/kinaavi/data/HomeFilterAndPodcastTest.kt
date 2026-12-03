package com.music.kinaavi.data

import com.music.kinaavi.data.model.HomeShelf
import com.music.kinaavi.data.model.ShelfItem
import com.music.kinaavi.data.model.ShelfLayout
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.radio.PodcastClient
import com.music.kinaavi.data.radio.RadioBrowserClient
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HomeFilterAndPodcastTest {

    @Test
    fun filterShelvesDropsCommunityAndConflictingHindiShelvesAndMergesVideos() {
        val profile = RegionalLanguageFilter.ListenerRegionalProfile(
            primaryLanguage = "ta",
            trustedArtists = setOf("anirudh ravichander", "a.r. rahman"),
        )
        val shelves = listOf(
            HomeShelf(
                title = "From the community",
                items = listOf(ShelfItem("Random Mix", "User Playlist", null, null, "VL123")),
            ),
            HomeShelf(
                title = "Kaashi Season",
                items = listOf(ShelfItem("Kaashi Season", "Arijit Singh Hindi", null, null, "VL456")),
            ),
            HomeShelf(
                title = "Trending Music Videos",
                items = listOf(
                    ShelfItem("Leo Badass Video", "Anirudh Ravichander", null, "vid1", null, isVideo = true),
                    ShelfItem("Tum Hi Ho", "Arijit Singh", null, "vid2", null, isVideo = true),
                ),
                layout = ShelfLayout.VIDEO,
            ),
            HomeShelf(
                title = "Tamil Music Videos",
                items = listOf(
                    ShelfItem("Hukum Video Song", "Anirudh Ravichander", null, "vid3", null, isVideo = true),
                ),
                layout = ShelfLayout.VIDEO,
            ),
        )

        val result = RegionalLanguageFilter.filterShelves(shelves, profile)

        assertFalse(result.any { it.title.contains("community", ignoreCase = true) })
        assertFalse(result.any { it.title.contains("Kaashi", ignoreCase = true) })
        val videoShelves = result.filter { it.layout == ShelfLayout.VIDEO }
        assertEquals(1, videoShelves.size)
        assertEquals("Tamil Music Videos", videoShelves.single().title)
        val videoIds = videoShelves.single().items.mapNotNull { it.videoId }
        assertTrue("vid1" in videoIds)
        assertTrue("vid3" in videoIds)
        assertFalse("vid2" in videoIds)
    }

    @Test
    fun podcastRssParserExtractsPlayableEnclosuresAndDurations() {
        val rss = """
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <title>Tamil Tech Talk</title>
                <item>
                  <title>Episode 12: Spatial Audio</title>
                  <guid>ep-12</guid>
                  <itunes:duration>15:30</itunes:duration>
                  <itunes:image href="https://example.com/ep12.jpg"/>
                  <enclosure url="https://cdn.example.com/audio/ep12.mp3" type="audio/mpeg"/>
                </item>
                <item>
                  <title>Broken Item Without Enclosure</title>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val episodes = PodcastClient.parseRssEpisodes(
            xml = rss,
            showId = "show99",
            showTitle = "Tamil Tech Talk",
            showAuthor = "Host Tamil",
            showArtwork = "https://example.com/show.jpg",
        )

        assertEquals(1, episodes.size)
        val ep = episodes.single()
        assertTrue(PodcastClient.isPodcastId(ep.videoId))
        assertEquals("Episode 12: Spatial Audio", ep.title)
        assertEquals("Host Tamil", ep.artist)
        assertEquals("15:30", ep.durationText)
        assertEquals(930, PodcastClient.parseDurationSeconds("15:30"))
        assertEquals("https://example.com/ep12.jpg", ep.thumbnailUrl)
        assertEquals("https://cdn.example.com/audio/ep12.mp3", PodcastClient.streamUrlFor(ep.videoId))
    }

    @Test
    fun curatedTamilFmStationsResolveImmediately() {
        assertTrue(RadioBrowserClient.isRadioId("${RadioBrowserClient.RADIO_PREFIX}chennai_vividh_bharati"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}chennai_vividh_bharati"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}coimbatore_air_fm"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}madurai_air_fm"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}trichy_amuthu_fm"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}tirunelveli_air_fm"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}mirchi_tamil_chennai"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}mirchi_madurai_fm"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}suryan_fm_tamil"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}hello_fm_tamil"))
        assertNotNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}madurai_ss_fm"))
        assertNull(RadioBrowserClient.streamUrlFor("${RadioBrowserClient.RADIO_PREFIX}nonexistent_station"))

        val instant = RadioBrowserClient.instantRadioShelves()
        val allItems = instant.flatMap { it.items }
        assertTrue(allItems.any { RadioBrowserClient.matchesDistrict(it, "Coimbatore") })
        assertTrue(allItems.any { RadioBrowserClient.matchesDistrict(it, "Madurai") && it.title.contains("Mirchi", ignoreCase = true) })
        assertTrue(allItems.any { RadioBrowserClient.matchesDistrict(it, "Trichy") })

        val mirchiSearch = RadioBrowserClient.searchStations("mirchi madurai")
        assertTrue(mirchiSearch.any { it.title.contains("Mirchi", ignoreCase = true) && it.title.contains("Madurai", ignoreCase = true) })
        assertTrue(mirchiSearch.all { !it.thumbnailUrl.isNullOrBlank() })
    }
}
