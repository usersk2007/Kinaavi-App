package com.music.kinaavi.data

import com.music.kinaavi.data.radio.CricfyClient
import com.music.kinaavi.data.radio.IptvClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CricfyClientTest {

    // AES-CBC (secret1) of CATS_PAYLOAD below, generated with the plugin's own scheme.
    private val catsB64 =
        "c7DkfZCO+WDKpG1ikz9D6Lwy9S5DPrMIuFutNHzQpm/ju5RL/EIcQ7PeK0XeCtbTA/inT15YMoVQDUf0Pc23/nXHEOi8EQz0Wq2jAL/sEuOVTSeiiV84oxONsRCMxbFQWmDd/iateLiwexZyo59yAKXRVM1c9X1DHNzqQ5jYJDWaz+oCMlBKbkRjkMpb9prdNOO9/RLSgqEoG7YbCVrxd9mPMSwGi4oBGBaZsXDeDR1eOyfDb5tu9oAECVbvEOQCzGjG+/F9nZgiNN8VROB69HokTqNFdMl1D3QHG0EWln8="

    private val catsPayload =
        """[{"title":"CricFy Sports","image":"https://example.com/sports.png","catLink":"https://example.com/sports.m3u"},{"title":"CricFy News","image":"https://example.com/news.png","catLink":"https://example.com/news.m3u"}]"""

    private val plainM3u =
        "#EXTM3U\n#EXTINF:-1 group-title=\"Sports\",Star Sports 1 HD\nhttps://example.com/star.m3u8\n"

    // Embedded-key envelope (iv in [10,34), key in [-54,-10)) of plainM3u.
    private val embeddedContent =
        "fHuxeRfSqhEBESExQVFhcYGRobHB0eHw==p3Fw7kYTyzsarZjPZs4xx0hw56kl052AJUKTh6K00+OdZEmeZYLHktPXcwwvt4GfKTQUn+0gHiuf8qH7ELGFckNTbcDfa96o3Pucz6mb5b98AAECAwQFBgcICQoLDA0ODxAREhMUFRYXGBkaGxwdHh8=9f8by6T8Ir"

    @Test
    fun decryptData_unwrapsCatsPayload() {
        assertEquals(catsPayload, CricfyClient.decryptData(catsB64))
    }

    @Test
    fun decryptData_garbageReturnsNull() {
        assertNull(CricfyClient.decryptData("not base64 at all!!!"))
        assertNull(CricfyClient.decryptData(""))
    }

    @Test
    fun parseProviders_readsTitleImageCatLink() {
        val providers = CricfyClient.parseProviders(catsPayload)
        assertEquals(2, providers.size)
        assertEquals("CricFy Sports", providers[0].title)
        assertEquals("https://example.com/sports.png", providers[0].image)
        assertEquals("https://example.com/sports.m3u", providers[0].catLink)
        assertEquals("CricFy News", providers[1].title)
    }

    @Test
    fun parseProviders_skipsEntriesWithoutHttpLink() {
        val providers = CricfyClient.parseProviders(
            """[{"title":"Broken","catLink":""},{"title":"Ok","url":"https://example.com/ok.m3u"}]""",
        )
        assertEquals(1, providers.size)
        assertEquals("Ok", providers[0].title)
    }

    @Test
    fun decryptContent_plainM3uPassesThrough() {
        assertEquals(plainM3u.trim(), CricfyClient.decryptContent(plainM3u))
        assertEquals(plainM3u.trim(), CricfyClient.decryptContent("  $plainM3u  "))
    }

    @Test
    fun decryptContent_embeddedEnvelopeUnwraps() {
        assertEquals(plainM3u, CricfyClient.decryptContent(embeddedContent))
    }

    @Test
    fun decryptContent_shortGarbagePassesThrough() {
        assertEquals("tiny", CricfyClient.decryptContent("tiny"))
    }

    @Test
    fun parseRemoteConfigEntries_plainStringValues() {
        val entries = CricfyClient.parseRemoteConfigEntries(
            """{"entries":{"cric_api1":"https://one.example","cric_api2":"https://two.example"}}""",
        )
        assertEquals("https://one.example", entries["cric_api1"])
        assertEquals("https://two.example", entries["cric_api2"])
    }

    @Test
    fun parseRemoteConfigEntries_objectValues() {
        val entries = CricfyClient.parseRemoteConfigEntries(
            """{"entries":{"cric_api2":{"value":"https://two.example","source":"DEFAULT"}}}""",
        )
        assertEquals("https://two.example", entries["cric_api2"])
    }

    @Test
    fun parseM3uBody_handlesCricfyExtras() {
        val body = """
            #EXTM3U
            #EXTINF:-1 tvg-id="star1" tvg-logo="https://example.com/star.png" group-title="Sports",Star Sports 1 HD
            #EXTVLCOPT:http-referrer=https://ref.example/
            #EXTVLCOPT:http-user-agent=CustomUA/1.0
            https://streams.example/star1.m3u8
            #EXTINF:-1 group-title="News",NDTV 24x7
            #EXTHTTP:{"user-agent":"HttpUA/2.0","cookie":"sid=abc123"}
            https://streams.example/ndtv.m3u8
            #EXTINF:-1 group-title="Movies",DRM Movie Channel
            #KODIPROP:inputstream.adaptive.license_key=0123456789abcdeffedcba9876543210:00112233445566778899aabbccddeeff
            https://streams.example/drm.mpd|User-Agent=PipeUA&Referer=https%3A%2F%2Fpipe.example%2F&X-Custom=zzz
        """.trimIndent()

        val channels = IptvClient.parseM3uBody(body, "Default Group", 100)
        assertEquals(3, channels.size)

        val star = channels.first { it.name == "Star Sports 1 HD" }
        assertEquals("Sports", star.group)
        assertEquals("star1", star.tvgId)
        assertEquals("https://example.com/star.png", star.logoUrl)
        assertEquals("https://ref.example/", star.headers["Referer"])
        assertEquals("CustomUA/1.0", star.headers["User-Agent"])
        assertEquals("", star.drmLicense)

        val ndtv = channels.first { it.name.contains("NDTV") }
        assertEquals("HttpUA/2.0", ndtv.headers["User-Agent"])
        assertEquals("sid=abc123", ndtv.headers["Cookie"])

        val drm = channels.first { it.name.contains("DRM") }
        assertEquals("https://streams.example/drm.mpd", drm.streamUrl)
        assertEquals("PipeUA", drm.headers["User-Agent"])
        assertEquals("https://pipe.example/", drm.headers["Referer"])
        assertEquals("zzz", drm.headers["X-Custom"])
        assertEquals("0123456789abcdeffedcba9876543210:00112233445566778899aabbccddeeff", drm.drmLicense)

        // Registered for playback lookup, headers + DRM included.
        assertEquals("https://streams.example/star1.m3u8", IptvClient.streamUrlFor(star.id))
        assertEquals("https://ref.example/", IptvClient.headersFor(star.id)["Referer"])
        assertTrue(IptvClient.drmLicenseFor(drm.id).startsWith("0123456789abcdef"))
        assertTrue(IptvClient.isIptvId(drm.id))
    }

    @Test
    fun parseM3uBody_respectsLimitAndDefaultGroup() {
        val body = """
            #EXTINF:-1,Alpha
            https://streams.example/a.m3u8
            #EXTINF:-1,Beta
            https://streams.example/b.m3u8
        """.trimIndent()
        val channels = IptvClient.parseM3uBody(body, "Fallback Group", 1)
        assertEquals(1, channels.size)
        assertEquals("Alpha", channels[0].name)
        assertEquals("Fallback Group", channels[0].group)
    }
}
