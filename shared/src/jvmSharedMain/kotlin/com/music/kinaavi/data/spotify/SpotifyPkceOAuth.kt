package com.music.kinaavi.data.spotify

import java.security.MessageDigest
import java.util.Base64
import java.util.concurrent.ThreadLocalRandom

/**
 * Spotify OAuth 2.0 with PKCE (Proof Key for Code Exchange).
 *
 * Generates the code verifier and code challenge, builds the authorization URL,
 * and builds the token exchange / refresh request bodies. The actual network
 * calls and callback handling live in :app (Android Intents, WebView, etc.);
 * this class is pure Kotlin so it can be unit-tested on the JVM.
 *
 * Redirect URI: `kinaavi://spotify-callback` (declared in AndroidManifest.xml).
 */
object SpotifyPkceOAuth {

    /** Spotify accounts authorize endpoint. */
    const val AUTHORIZE_URL = "https://accounts.spotify.com/authorize"

    /** Spotify accounts token endpoint. */
    const val TOKEN_URL = "https://accounts.spotify.com/api/token"

    /** Redirect URI registered with Spotify and declared in AndroidManifest.xml. */
    const val REDIRECT_URI = "kinaavi://spotify-callback"

    /** Scopes: read user's library, playlists, currently playing. */
    const val SCOPES = "user-read-private user-read-email user-library-read playlist-read-private"

    /** Base64-url alphabet without padding, per RFC 7636. */
    private val BASE64_URL = Base64.getUrlEncoder().withoutPadding()

    /** Characters allowed in a code verifier (RFC 7636 §4). */
    private val VERIFIER_CHARS =
        "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

    /**
     * Generates a code verifier: 43–128 characters from the unreserved
     * URI character set, per RFC 7636 §4.
     */
    fun generateCodeVerifier(): String = buildString {
        val length = ThreadLocalRandom.current().nextInt(43, 129)
        repeat(length) { append(VERIFIER_CHARS.random()) }
    }

    /**
     * Generates a code challenge from a code verifier: Base64-url(SHA256(verifier)),
     * with no padding, per RFC 7636 §4.2.
     */
    fun generateCodeChallenge(codeVerifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(codeVerifier.toByteArray())
        return BASE64_URL.encodeToString(digest)
    }

    /**
     * Generates a state parameter for CSRF protection.
     */
    fun generateState(): String = generateCodeVerifier()

    /**
     * Builds the Spotify authorization URL for the Authorization Code flow with PKCE.
     *
     * @param clientId Spotify application client id.
     * @param codeVerifier the verifier from [generateCodeVerifier].
     * @param state the CSRF state from [generateState].
     */
    fun authorizeUrl(
        clientId: String,
        codeVerifier: String,
        state: String,
    ): String {
        val challenge = generateCodeChallenge(codeVerifier)
        return "$AUTHORIZE_URL?" +
            "client_id=$clientId" +
            "&response_type=code" +
            "&redirect_uri=${encode(REDIRECT_URI)}" +
            "&scope=${encode(SCOPES)}" +
            "&code_challenge_method=S256" +
            "&code_challenge=$challenge" +
            "&state=$state"
    }

    /**
     * Builds the token exchange request body for trading an authorization code
     * for an access token + refresh token.
     */
    fun tokenExchangeBody(
        clientId: String,
        code: String,
        codeVerifier: String,
    ): Map<String, String> = mapOf(
        "grant_type" to "authorization_code",
        "code" to code,
        "redirect_uri" to REDIRECT_URI,
        "client_id" to clientId,
        "code_verifier" to codeVerifier,
    )

    /**
     * Builds the token refresh request body for obtaining a new access token
     * using a refresh token.
     */
    fun tokenRefreshBody(
        clientId: String,
        refreshToken: String,
    ): Map<String, String> = mapOf(
        "grant_type" to "refresh_token",
        "refresh_token" to refreshToken,
        "client_id" to clientId,
    )

    /**
     * True while an access token minted at `expiresAtMs` is still usable at
     * `nowMs`, with [skewMs] of safety margin so a token never dies mid-request.
     */
    fun isAccessTokenFresh(expiresAtMs: Long, nowMs: Long, skewMs: Long = 60_000L): Boolean =
        expiresAtMs > nowMs + skewMs

    /**
     * Whether the stored tokens need a silent refresh right now: we hold a
     * refresh token (the durable credential — login is only needed again when
     * even that is gone or Spotify revokes it) and the access token is
     * missing or inside the skew window.
     */
    fun needsRefresh(
        hasAccessToken: Boolean,
        expiresAtMs: Long,
        nowMs: Long,
        hasRefreshToken: Boolean,
        skewMs: Long = 60_000L,
    ): Boolean = hasRefreshToken && (!hasAccessToken || !isAccessTokenFresh(expiresAtMs, nowMs, skewMs))

    private fun encode(value: String): String {
        var encoded = ""
        for (c in value.toCharArray()) {
            when {
                c.isLetterOrDigit() || c == '-' || c == '_' || c == '.' || c == '~' -> encoded += c
                c == ' ' -> encoded += '+'
                else -> {
                    val bytes = c.toString().toByteArray(Charsets.UTF_8)
                    encoded += bytes.joinToString("") { "%${it.toString(16).uppercase()}" }
                }
            }
        }
        return encoded
    }
}
