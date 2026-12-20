package com.music.kinaavi.data

import com.music.kinaavi.data.radio.PodcastClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PodcastClientTest {

    @Test
    fun curatedSpotifyShows_returnsFiveCuratedFeeds() {
        val shows = PodcastClient.curatedSpotifyShows()
        assertEquals(5, shows.size)

        val expectedSlugs = listOf("doac", "huberman", "modernwisdom", "lexfridman", "lennys")
        val ids = shows.map { it.id }.sorted()
        assertEquals(
            expectedSlugs.sorted().map { "podcast_spotcur_$it" },
            ids,
        )

        // Author suffixed with " · Spotify"; feed URLs non-blank.
        shows.forEach { show ->
            assertTrue("Author missing ' · Spotify' suffix: ${show.author}", show.author.endsWith(" · Spotify"))
            assertTrue("Feed URL blank for ${show.id}", show.feedUrl.isNotBlank())
        }
    }

    @Test
    fun curatedSpotifyShows_registeredInRegistry() {
        PodcastClient.curatedSpotifyShows()
        // streamUrlFor returns null until episodes are parsed (no crash on lookup).
        assertEquals(null, PodcastClient.streamUrlFor("podcast_spotcur_doac_unknown"))
    }

    @Test
    fun parseRssEpisodes_populatesStreamUrls() {
        val rss = """
            <?xml version="1.0" encoding="UTF-8"?>
            <rss xmlns:itunes="http://www.itunes.com/dtds/podcast-1.0.dtd" version="2.0">
                <channel>
                    <title>Test Show</title>
                    <itunes:author>Test Author</itunes:author>
                    <item>
                        <title>Episode One</title>
                        <enclosure url="https://example.com/ep1.mp3" type="audio/mpeg"/>
                    </item>
                </channel>
            </rss>
        """.trimIndent()

        val episodes = PodcastClient.parseRssEpisodes(
            xml = rss,
            showId = "podcast_spotcur_test",
            showTitle = "Test Show",
            showAuthor = "Test Author",
            showArtwork = null,
        )

        assertEquals(1, episodes.size)
        val ep = episodes.first { it.title == "Episode One" }
        assertNotNull(PodcastClient.streamUrlFor(ep.videoId))
        assertEquals("https://example.com/ep1.mp3", PodcastClient.streamUrlFor(ep.videoId))
    }
}
