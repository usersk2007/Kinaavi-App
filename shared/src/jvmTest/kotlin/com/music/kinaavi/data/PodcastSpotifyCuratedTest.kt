package com.music.kinaavi.data

import com.music.kinaavi.data.radio.IptvClient
import com.music.kinaavi.data.radio.PodcastClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastSpotifyCuratedTest {

    @Test
    fun curatedSpotifyShows_arePlayableRssEditions() {
        val shows = PodcastClient.curatedSpotifyShows()
        assertEquals(5, shows.size)
        assertTrue(shows.all { it.feedUrl.startsWith("https://") })
        assertTrue(shows.all { it.author.contains("Spotify") })
        assertEquals(shows.size, shows.map { it.id }.toSet().size)
        assertTrue(shows.any { it.title.contains("Huberman") && it.feedUrl.contains("megaphone") })
        assertTrue(shows.any { it.title.contains("Diary Of A CEO") })
        assertTrue(shows.any { it.title.contains("Lex Fridman") })
    }

    @Test
    fun curatedFeedEpisodes_resolveToPlayableStreamUrls() {
        val rss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss version="2.0" xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd">
              <channel>
                <title>Huberman Lab</title>
                <item>
                  <title>Episode One: Focus Tools</title>
                  <guid>ep-guid-1</guid>
                  <pubDate>Mon, 15 Dec 2025 08:00:00 GMT</pubDate>
                  <itunes:duration>42:30</itunes:duration>
                  <enclosure url="https://traffic.example.com/ep1.mp3" type="audio/mpeg" length="12345"/>
                </item>
                <item>
                  <title>Episode Two: Sleep Science</title>
                  <guid>ep-guid-2</guid>
                  <pubDate>Tue, 16 Dec 2025 08:00:00 GMT</pubDate>
                  <itunes:duration>36:05</itunes:duration>
                  <enclosure url="https://traffic.example.com/ep2.mp3" type="audio/mpeg" length="9999"/>
                </item>
              </channel>
            </rss>
        """.trimIndent()

        val episodes = PodcastClient.parseRssEpisodes(
            xml = rss,
            showId = "podcast_spotcur_huberman",
            showTitle = "Huberman Lab",
            showAuthor = "Scicomm Media · Spotify",
            showArtwork = null,
        )
        assertEquals(2, episodes.size)
        val first = episodes.first()
        assertTrue(PodcastClient.isPodcastId(first.videoId))
        assertEquals("https://traffic.example.com/ep1.mp3", PodcastClient.streamUrlFor(first.videoId))
    }

    @Test
    fun tvCategories_areLanguageFirstWithoutCricketBranding() {
        val labels = IptvClient.IPTV_CATEGORIES.map { it.first }
        assertFalse(labels.any { it.contains("Cricfy", ignoreCase = true) || it.contains("Cricket", ignoreCase = true) })
        assertTrue(IptvClient.IPTV_CATEGORIES.any { it.first == "World Live TV" && it.second == "cricfy_live" })
        assertTrue(IptvClient.IPTV_CATEGORIES.any { it.first == "Sports Live TV" })
        // World-language boxes lead the grid, ahead of the live catalogues.
        val worldIndex = labels.indexOf("World Live TV")
        val tamilIndex = labels.indexOf("Tamil TV")
        assertTrue(tamilIndex in 0 until worldIndex)
    }
}
