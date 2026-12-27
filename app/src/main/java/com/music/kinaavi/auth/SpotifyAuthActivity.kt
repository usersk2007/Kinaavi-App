package com.music.kinaavi.auth

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.music.kinaavi.data.settings.AppSettings
import com.music.kinaavi.data.spotify.SpotifyPkceOAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request

/**
 * Spotify Authorization Code with PKCE OAuth activity.
 *
 * Launches the Spotify authorization URL in a WebView, captures the
 * `kinaavi://spotify-callback` deep-link redirect, exchanges the authorization
 * code for access + refresh tokens, and persists them encrypted in
 * [AppSettings] via [EncryptedSharedPreferences].
 *
 * Declared in AndroidManifest.xml with the `kinaavi://spotify-callback`
 * intent filter so Spotify's redirect lands here.
 */
class SpotifyAuthActivity : AppCompatActivity() {

    private var codeVerifier: String = ""
    private var state: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Restore the PKCE pair: Spotify's login round-trip (WebView, app
        // switcher, authenticator app) routinely gets this process killed,
        // and in-memory fields alone made every such return a silent
        // state-mismatch failure — "sign-in doesn't work".
        val prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
        codeVerifier = prefs.getString(KEY_VERIFIER, "").orEmpty()
        state = prefs.getString(KEY_STATE, "").orEmpty()

        val data = intent.data
        if (data != null && data.scheme == "kinaavi" && data.host == "spotify-callback") {
            handleCallbackIntent(data)
        } else {
            startOAuthFlow()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val data = intent.data
        if (data != null && data.scheme == "kinaavi" && data.host == "spotify-callback") {
            handleCallbackIntent(data)
        }
    }

    private fun startOAuthFlow() {
        codeVerifier = SpotifyPkceOAuth.generateCodeVerifier()
        state = SpotifyPkceOAuth.generateState()

        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit()
            .putString(KEY_VERIFIER, codeVerifier)
            .putString(KEY_STATE, state)
            .apply()

        val clientId = spotifyClientId()
        if (clientId.isBlank()) {
            Toast.makeText(
                this,
                "Spotify sign-in is not configured in this build (missing Client ID)",
                Toast.LENGTH_LONG,
            ).show()
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        val authorizeUrl = SpotifyPkceOAuth.authorizeUrl(clientId, codeVerifier, state)

        setContent {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.background,
            ) {
                SpotifyAuthWebView(
                    url = authorizeUrl,
                    onCallback = { callbackUri ->
                        // Custom-scheme redirect can't be loaded in WebView;
                        // re-deliver as an intent so onNewIntent handles it.
                        val intent = Intent().setData(callbackUri)
                        onNewIntent(intent)
                    },
                )
            }
        }
    }

    private fun handleCallbackIntent(data: Uri) {
        val error = data.getQueryParameter("error")
        if (error != null) {
            Toast.makeText(this, "Spotify sign-in failed: $error", Toast.LENGTH_LONG).show()
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        val code = data.getQueryParameter("code")
        val returnedState = data.getQueryParameter("state")
        if (code.isNullOrBlank() || returnedState != state) {
            Toast.makeText(this, "Spotify sign-in expired. Please try again.", Toast.LENGTH_LONG).show()
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        CoroutineScope(Job() + Dispatchers.IO).launch {
            exchangeCodeForTokens(code)
        }
    }

    private suspend fun exchangeCodeForTokens(code: String) = withContext(Dispatchers.IO) {
        val clientId = spotifyClientId()
        val body = FormBody.Builder().apply {
            SpotifyPkceOAuth.tokenExchangeBody(clientId, code, codeVerifier).forEach { (k, v) ->
                add(k, v)
            }
        }.build()

        val request = Request.Builder()
            .url(SpotifyPkceOAuth.TOKEN_URL)
            .post(body)
            .build()

        OkHttpClient().newCall(request).execute().use { response ->
            if (response.isSuccessful) {
                response.body?.string()?.let { tokenJson ->
                    val accessToken = extractJsonField(tokenJson, "access_token") ?: ""
                    val refreshToken = extractJsonField(tokenJson, "refresh_token")
                    val expiresIn = extractLongField(tokenJson, "expires_in") ?: 3600L

                    if (accessToken.isNotBlank()) {
                        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().clear().apply()
                        withContext(Dispatchers.Main) {
                            AppSettings.setSpotifyOauthTokens(accessToken, refreshToken, expiresIn)
                            Toast.makeText(this@SpotifyAuthActivity, "Spotify connected", Toast.LENGTH_SHORT).show()
                            setResult(RESULT_OK)
                            finish()
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            setResult(RESULT_CANCELED)
                            finish()
                        }
                    }
                } ?: run {
                    withContext(Dispatchers.Main) {
                        setResult(RESULT_CANCELED)
                        finish()
                    }
                }
            } else {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        this@SpotifyAuthActivity,
                        "Spotify sign-in failed (HTTP ${response.code})",
                        Toast.LENGTH_LONG,
                    ).show()
                    setResult(RESULT_CANCELED)
                    finish()
                }
            }
        }
    }

    private fun extractJsonField(json: String, field: String): String? {
        val regex = Regex("\"$field\"\\s*:\\s*\"([^\"]+)\"")
        return regex.find(json)?.groupValues?.get(1)
    }

    /** Spotify returns `expires_in` as a bare number, not a quoted string. */
    private fun extractLongField(json: String, field: String): Long? {
        val regex = Regex("\"$field\"\\s*:\\s*\"?(\\d+)\"?")
        return regex.find(json)?.groupValues?.get(1)?.toLongOrNull()
    }

    private companion object {
        const val PREFS_NAME = "spotify_pkce"
        const val KEY_VERIFIER = "code_verifier"
        const val KEY_STATE = "state"
    }

    private fun spotifyClientId(): String {
        return try {
            packageManager.getApplicationInfo(packageName, android.content.pm.PackageManager.GET_META_DATA)
                .metaData?.getString("com.music.kinaavi.SPOTIFY_CLIENT_ID") ?: ""
        } catch (e: Exception) {
            ""
        }
    }

    @Composable
    private fun SpotifyAuthWebView(
        url: String,
        onCallback: (Uri) -> Unit,
    ) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                WebView(context).apply {
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    setBackgroundColor(0xFF121212.toInt())
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(
                            view: WebView,
                            request: android.webkit.WebResourceRequest,
                        ): Boolean {
                            val url = request.url
                            if (url?.scheme == "kinaavi" && url.host == "spotify-callback") {
                                onCallback(url)
                                return true
                            }
                            return false
                        }
                    }
                    loadUrl(url)
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
