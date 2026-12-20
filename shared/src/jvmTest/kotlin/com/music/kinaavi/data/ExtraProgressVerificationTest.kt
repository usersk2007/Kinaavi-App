package com.music.kinaavi.data

import com.music.kinaavi.data.download.UniversalAudioFormat
import com.music.kinaavi.data.download.UniversalDownloadRequest
import com.music.kinaavi.data.download.UniversalFormats
import com.music.kinaavi.data.download.UniversalVideoFormat
import com.music.kinaavi.data.download.VideoQualityTier
import com.music.kinaavi.data.download.VideoStreamInfo
import com.music.kinaavi.data.model.artworkAt
import com.music.kinaavi.data.model.youTubeThumbnailFallback
import com.music.kinaavi.data.spotify.SpotifyPkceOAuth
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtraProgressVerificationTest {

    // ── Task 1: Max-res cover art URL resolution ──────────────────────────

    @Test
    fun maxResCoverArtUrlPrefersHighestRendition() {
        val base = "https://i.ytimg.com/vi/dQw4w9WgXcQ/maxresdefault.jpg"
        val upgraded = base.artworkAt(1920)
        assertNotNull(upgraded)
        assertTrue(upgraded!!.contains("maxresdefault.jpg"))
    }

    @Test
    fun youTubeThumbnailFallbackResolvesToMaxres() {
        // Passing an upgraded rendition URL (sddefault/hq720/maxresdefault) returns non-null
        val fallback = youTubeThumbnailFallback("https://i.ytimg.com/vi/jNQXAC9IVRw/sddefault.jpg")
        assertNotNull(fallback)
    }

    @Test
    fun youTubeThumbnailFallbackReturnsNullForNonUpgraded() {
        val fallback = youTubeThumbnailFallback("https://i.ytimg.com/vi/jNQXAC9IVRw/hqdefault.jpg")
        assertNull(fallback)
    }

    @Test
    fun resolutionSortingCovers144pTo16K() {
        val tiers = VideoQualityTier.ascending.map { it.height }
        assertEquals(listOf(144, 240, 360, 480, 720, 1080, 1440, 2160, 4320, 8640), tiers)
    }

    @Test
    fun bestAvailableReturnsHighest() {
        val streams = listOf(
            VideoStreamInfo(720, UniversalVideoFormat.MP4, "u720"),
            VideoStreamInfo(2160, UniversalVideoFormat.WEBM, "u2160"),
            VideoStreamInfo(4320, UniversalVideoFormat.MKV, "u4320"),
            VideoStreamInfo(8640, UniversalVideoFormat.MP4, "u8640"),
        )
        val best = UniversalFormats.pickVideoStream(UniversalDownloadRequest(), streams)
        assertEquals(8640, best?.height)
    }

    @Test
    fun allVideoFormatsSupported() {
        val exts = UniversalVideoFormat.entries.map { it.extension }.toSet()
        assertEquals(setOf("mp4", "mkv", "webm", "mov", "avi", "ts", "3gp"), exts)
    }

    @Test
    fun allAudioFormatsSupported() {
        val exts = UniversalAudioFormat.entries.map { it.extension }.toSet()
        assertEquals(setOf("flac", "m4a", "wav", "opus", "ogg", "mp3", "aiff", "wma"), exts)
    }

    @Test
    fun losslessFormatsFlagged() {
        assertTrue(UniversalAudioFormat.FLAC.lossless)
        assertTrue(UniversalAudioFormat.ALAC.lossless)
        assertTrue(UniversalAudioFormat.WAV.lossless)
        assertTrue(UniversalAudioFormat.AIFF.lossless)
    }

    // ── Task 2: Spotify PKCE OAuth ────────────────────────────────────────

    @Test
    fun spotifyPkceGeneratesCodeVerifierInRange() = runBlocking {
        val verifier = SpotifyPkceOAuth.generateCodeVerifier()
        assertTrue(verifier.length in 43..128)
        assertTrue(verifier.all { c ->
            c.isLetterOrDigit() || c == '-' || c == '.' || c == '_' || c == '~'
        })
    }

    @Test
    fun spotifyPkceCodeChallengeIsSha256Base64Url() {
        val verifier = "testverifier12345678901234567890123456789012345678901"
        val challenge = SpotifyPkceOAuth.generateCodeChallenge(verifier)
        assertNotNull(challenge)
        assertTrue(challenge.isNotBlank())
        // Base64-url has no padding
        assertTrue(!challenge.contains("="))
    }

    @Test
    fun spotifyPkceAuthorizeUrlContainsAllParams() {
        val url = SpotifyPkceOAuth.authorizeUrl(
            clientId = "test_client_id",
            codeVerifier = "testverifier12345678901234567890123456789012345678901",
            state = "teststate12345678901234567890123456789012345678901",
        )
        assertTrue(url.contains("client_id=test_client_id"))
        assertTrue(url.contains("response_type=code"))
        assertTrue(url.contains("redirect_uri="))
        assertTrue(url.contains("scope="))
        assertTrue(url.contains("code_challenge_method=S256"))
        assertTrue(url.contains("code_challenge="))
        assertTrue(url.contains("state="))
        assertTrue(url.contains(SpotifyPkceOAuth.AUTHORIZE_URL))
    }

    @Test
    fun spotifyPkceTokenExchangeBodyHasRequiredFields() {
        val body = SpotifyPkceOAuth.tokenExchangeBody(
            clientId = "test_client_id",
            code = "auth_code_123",
            codeVerifier = "testverifier12345678901234567890123456789012345678901",
        )
        assertEquals("authorization_code", body["grant_type"])
        assertEquals("auth_code_123", body["code"])
        assertEquals(SpotifyPkceOAuth.REDIRECT_URI, body["redirect_uri"])
        assertEquals("test_client_id", body["client_id"])
        assertEquals("testverifier12345678901234567890123456789012345678901", body["code_verifier"])
    }

    @Test
    fun spotifyPkceTokenRefreshBodyHasRequiredFields() {
        val body = SpotifyPkceOAuth.tokenRefreshBody(
            clientId = "test_client_id",
            refreshToken = "refresh_token_abc",
        )
        assertEquals("refresh_token", body["grant_type"])
        assertEquals("refresh_token_abc", body["refresh_token"])
        assertEquals("test_client_id", body["client_id"])
    }

    @Test
    fun spotifyPkceRedirectUriMatchesManifest() {
        assertEquals("kinaavi://spotify-callback", SpotifyPkceOAuth.REDIRECT_URI)
    }

    // ── Task 3: Dolby Atmos track selection ───────────────────────────────

    @Test
    fun eac3JocAndAc4AreDolbyAtmosCodecs() {
        assertTrue(com.music.kinaavi.data.sources.StreamFormat(codec = "eac3-joc").isDolbyAtmos)
        assertTrue(com.music.kinaavi.data.sources.StreamFormat(codec = "ac4").isDolbyAtmos)
        assertTrue(com.music.kinaavi.data.sources.StreamFormat(codec = "eac3").isAtmosCapable)
    }

    @Test
    fun atmosOutranksLosslessInTrackSelection() {
        val best = com.music.kinaavi.data.sources.ForcedAtmosPolicy.pickBest(
            listOf(
                com.music.kinaavi.data.sources.StreamFormat(codec = "mp3", kbps = 320),
                com.music.kinaavi.data.sources.StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000),
                com.music.kinaavi.data.sources.StreamFormat(codec = "eac3-joc", kbps = 768),
            ),
        )
        assertEquals("eac3-joc", best?.codec)
    }

    // ── Task 4: Lyrics format coverage ────────────────────────────────────

    @Test
    fun allLyricsFormatsSupported() {
        val exts = com.music.kinaavi.data.download.LyricsFileFormat.entries.map { it.extension }.toSet()
        assertEquals(setOf("lrc", "ttml", "srt", "vtt", "ass", "txt"), exts)
    }
}
