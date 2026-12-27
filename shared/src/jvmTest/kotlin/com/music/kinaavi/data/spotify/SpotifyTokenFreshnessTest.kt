package com.music.kinaavi.data.spotify

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotifyTokenFreshnessTest {

    private val now = 1_000_000_000L

    @Test
    fun freshTokenNeedsNoRefresh() {
        assertTrue(SpotifyPkceOAuth.isAccessTokenFresh(now + 3_600_000, now))
        assertFalse(
            SpotifyPkceOAuth.needsRefresh(
                hasAccessToken = true, expiresAtMs = now + 3_600_000, nowMs = now, hasRefreshToken = true,
            ),
        )
    }

    @Test
    fun expiringInsideSkewNeedsRefresh() {
        assertFalse(SpotifyPkceOAuth.isAccessTokenFresh(now + 30_000, now))
        assertTrue(
            SpotifyPkceOAuth.needsRefresh(
                hasAccessToken = true, expiresAtMs = now + 30_000, nowMs = now, hasRefreshToken = true,
            ),
        )
    }

    @Test
    fun expiredButRefreshableIsNotALogin() {
        assertTrue(
            SpotifyPkceOAuth.needsRefresh(
                hasAccessToken = true, expiresAtMs = now - 1, nowMs = now, hasRefreshToken = true,
            ),
        )
        // No refresh token left = the only state that should show login again.
        assertFalse(
            SpotifyPkceOAuth.needsRefresh(
                hasAccessToken = true, expiresAtMs = now - 1, nowMs = now, hasRefreshToken = false,
            ),
        )
    }
}
