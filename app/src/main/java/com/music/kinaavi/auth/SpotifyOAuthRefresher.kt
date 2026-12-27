package com.music.kinaavi.auth

import com.music.kinaavi.BuildConfig
import com.music.kinaavi.data.Http
import com.music.kinaavi.data.settings.AppSettings
import com.music.kinaavi.data.spotify.SpotifyPkceOAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * The missing half of Spotify sign-in: silent access-token refresh.
 *
 * Login (PKCE, in [SpotifyAuthActivity]) stores an access token (1 hour),
 * a refresh token and the expiry. Until now *nothing* ever spent the refresh
 * token, so every Spotify surface died an hour after login and the user was
 * pushed back through the login screen — the repeatedly reported bug.
 *
 * [refreshIfNeeded] is safe to call on every launch and before Spotify work:
 * it returns the stored access token while it is fresh, performs exactly one
 * refresh (single-flight mutex) when it is expiring, and only clears the
 * stored tokens when Spotify itself answers `invalid_grant` (revoked) —
 * the one case where asking the user to sign in again is correct.
 */
object SpotifyOAuthRefresher {

    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val formType = "application/x-www-form-urlencoded".toMediaType()

    /**
     * A currently-valid OAuth access token, or null when signed out (or the
     * refresh token was revoked / no client id is configured).
     */
    suspend fun refreshIfNeeded(): String? = mutex.withLock {
        val access = AppSettings.spotifyOauthAccessToken.value
        val refresh = AppSettings.spotifyOauthRefreshToken.value
        val expiresAt = AppSettings.spotifyOauthTokenExpiresAt.value
        val now = System.currentTimeMillis()
        if (!SpotifyPkceOAuth.needsRefresh(
                hasAccessToken = access.isNotBlank(),
                expiresAtMs = expiresAt,
                nowMs = now,
                hasRefreshToken = refresh.isNotBlank(),
            )
        ) {
            return@withLock access.takeIf { it.isNotBlank() }
        }

        val clientId = BuildConfig.SPOTIFY_CLIENT_ID
        if (clientId.isBlank()) return@withLock null

        val body = SpotifyPkceOAuth.tokenRefreshBody(clientId, refresh)
            .entries.joinToString("&") { (k, v) ->
                "${java.net.URLEncoder.encode(k, "UTF-8")}=${java.net.URLEncoder.encode(v, "UTF-8")}"
            }
        val request = Request.Builder()
            .url(SpotifyPkceOAuth.TOKEN_URL)
            .header("Content-Type", "application/x-www-form-urlencoded")
            .post(body.toRequestBody(formType))
            .build()

        val responseBody = withContext(Dispatchers.IO) {
            runCatching {
                Http.client.newCall(request).execute().use { res ->
                    val text = res.body?.string().orEmpty()
                    res.code to text
                }
            }.getOrNull()
        } ?: return@withLock null

        val (code, text) = responseBody
        val root = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()
        if (code !in 200..299 || root == null) {
            // invalid_grant = the refresh token itself is dead (revoked or
            // rotated elsewhere). Only then is a fresh login the right answer;
            // transient failures (5xx, network) keep the stored tokens.
            if (root?.get("error")?.jsonPrimitive?.contentOrNull == "invalid_grant") {
                AppSettings.clearSpotifyOauthTokens()
            }
            return@withLock null
        }

        val newAccess = root["access_token"]?.jsonPrimitive?.contentOrNull?.takeIf { it.isNotBlank() }
            ?: return@withLock null
        val newRefresh = root["refresh_token"]?.jsonPrimitive?.contentOrNull
            ?.takeIf { it.isNotBlank() } ?: refresh
        val expiresIn = root["expires_in"]?.jsonPrimitive?.longOrNull ?: 3_600L
        AppSettings.setSpotifyOauthTokens(newAccess, newRefresh, expiresIn)
        newAccess
    }
}
