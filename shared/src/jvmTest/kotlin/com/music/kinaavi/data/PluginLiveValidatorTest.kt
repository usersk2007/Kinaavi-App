package com.music.kinaavi.data

import com.music.kinaavi.data.plugins.PluginFailureKind
import com.music.kinaavi.data.plugins.PluginLiveValidator
import com.music.kinaavi.data.plugins.PluginVerificationResult
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PluginLiveValidatorTest {

    private fun serverWith(manifestBody: String, streamCode: Int = 200): MockWebServer {
        val server = MockWebServer()
        server.start()
        val streamUrl = server.url("/stream.flac").toString()
        val manifest = manifestBody.replace("__STREAM__", streamUrl)
        server.enqueue(MockResponse().setResponseCode(200).setHeader("Content-Type", "application/json").setBody(manifest))
        server.enqueue(
            MockResponse().setResponseCode(streamCode).setHeader("Content-Type", "audio/flac").setBody("fLaC audio-bytes"),
        )
        return server
    }

    @Test
    fun verifiedPluginCanSave() = runBlocking {
        val server = serverWith("""{"name":"My Plugin","version":"1.0","streamUrl":"__STREAM__"}""")
        server.use {
            val result = PluginLiveValidator().verify(server.url("/manifest.json").toString())
            assertTrue(result is PluginVerificationResult.Verified)
            assertTrue(result.canSave)
            assertEquals("My Plugin", (result as PluginVerificationResult.Verified).manifest.name)
        }
    }

    @Test
    fun brokenStreamCannotSave() = runBlocking {
        val server = serverWith("""{"name":"Broken","streamUrl":"__STREAM__"}""", streamCode = 404)
        server.use {
            val result = PluginLiveValidator().verify(server.url("/manifest.json").toString())
            assertFalse(result.canSave)
            assertEquals(PluginFailureKind.STREAM_UNREACHABLE, (result as PluginVerificationResult.Failed).kind)
        }
    }

    @Test
    fun manifestWithoutStreamCannotSave() = runBlocking {
        val server = serverWith("""{"name":"No Stream"}""")
        server.use {
            val result = PluginLiveValidator().verify(server.url("/manifest.json").toString())
            assertFalse(result.canSave)
            assertEquals(PluginFailureKind.MANIFEST_MISSING_STREAM, (result as PluginVerificationResult.Failed).kind)
        }
    }

    @Test
    fun invalidUrlCannotSave() = runBlocking {
        val result = PluginLiveValidator().verify("ftp://not-http.example/plugin.json")
        assertFalse(result.canSave)
        assertEquals(PluginFailureKind.INVALID_URL, (result as PluginVerificationResult.Failed).kind)
    }
}
