package com.music.kinaavi.data

import com.music.kinaavi.data.radio.PodcastClient
import com.music.kinaavi.data.sponsorblock.SkipSegment
import com.music.kinaavi.data.sponsorblock.SponsorBlockClient
import com.music.kinaavi.data.spotify.extractEmbedEntityCover
import com.music.kinaavi.data.spotify.largestSource
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SponsorBlockAndOpmlTest {

    @Test
    fun selectsLargestSpotifyPodcastCoverFromPathfinderAndEmbedShapes() {
        val embedEntity = Json.parseToJsonElement(
            """
            {
              "visualIdentity": {
                "image": [
                  {"url": "https://image-cdn-ak.spotifycdn.com/300", "maxWidth": 300},
                  {"url": "https://image-cdn-ak.spotifycdn.com/640", "maxWidth": 640},
                  {"url": "https://image-cdn-ak.spotifycdn.com/64", "maxWidth": 64}
                ]
              },
              "relatedEntityCoverArt": [
                {"url": "https://image-cdn-ak.spotifycdn.com/rel640", "maxWidth": 640}
              ]
            }
            """.trimIndent(),
        ).jsonObject
        assertEquals("https://image-cdn-ak.spotifycdn.com/640", extractEmbedEntityCover(embedEntity))

        val pathfinderCoverArt = Json.parseToJsonElement(
            """
            {
              "sources": [
                {"url": "https://i.scdn.co/ab67656300005f1f111", "width": 300},
                {"url": "https://i.scdn.co/ab6765630000ba8a222", "width": 640},
                {"url": "https://i.scdn.co/ab67656300005f1f064", "width": 64}
              ]
            }
            """.trimIndent(),
        ).jsonObject
        assertEquals("https://i.scdn.co/ab6765630000ba8a222", largestSource(pathfinderCoverArt))
    }

    @Test
    fun parsesSponsorBlockHashPrefixAndSkipsMatchingWindow() {
        val json = """
            [
              {
                "videoID": "abc12345678",
                "segments": [
                  {"category": "intro", "UUID": "u1", "segment": [0.0, 14.5]},
                  {"category": "sponsor", "UUID": "u2", "segment": [92.0, 125.0]}
                ]
              },
              {
                "videoID": "other999999",
                "segments": [
                  {"category": "outro", "UUID": "u3", "segment": [10.0, 20.0]}
                ]
              }
            ]
        """.trimIndent()
        val parsed = SponsorBlockClient.parseHashPrefixResponse(json, "abc12345678")
        assertEquals(2, parsed.size)
        assertEquals("intro", parsed[0].category)
        assertNotNull(SponsorBlockClient.findSegmentToSkip(parsed, 95.0))
        assertNull(SponsorBlockClient.findSegmentToSkip(parsed, 50.0))
    }

    @Test
    fun parsesOpmlPodcastFeedsAndTracksResumeProgress() {
        val opml = """
            <?xml version="1.0" encoding="UTF-8"?>
            <opml version="2.0">
              <body>
                <outline text="Tamil History" type="rss" xmlUrl="https://example.com/tamil.xml" />
                <outline title="Tech Talk" type="rss" xmlUrl="https://example.com/tech.xml" />
              </body>
            </opml>
        """.trimIndent()
        val shows = PodcastClient.parseOpml(opml)
        assertEquals(2, shows.size)
        assertEquals("Tamil History", shows[0].title)
        assertEquals("https://example.com/tech.xml", shows[1].feedUrl)

        val epId = "${PodcastClient.PODCAST_EPISODE_PREFIX}unit_test_ep"
        PodcastClient.saveEpisodeProgress(epId, 185_000L, 600_000L)
        assertEquals(185_000L, PodcastClient.episodeResumePositionMs(epId))
        PodcastClient.saveEpisodeProgress(epId, 590_000L, 600_000L)
        assertEquals(0L, PodcastClient.episodeResumePositionMs(epId))
        assertTrue(PodcastClient.exportOpml().contains("<opml version=\"2.0\">"))
    }
}
