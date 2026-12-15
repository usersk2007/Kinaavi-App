package com.music.kinaavi.data

import com.music.kinaavi.data.lyrics.LyricLine
import com.music.kinaavi.data.servers.PersonalMusicServerBuilder
import com.music.kinaavi.data.servers.PersonalServerConfig
import com.music.kinaavi.data.servers.PersonalServerKind
import com.music.kinaavi.data.sources.ForcedAtmosPolicy
import com.music.kinaavi.data.sources.StreamFormat
import com.music.kinaavi.data.vault.HttpVaultDownloader
import com.music.kinaavi.data.vault.OfflineVault
import com.music.kinaavi.data.vault.VaultDownloader
import com.music.kinaavi.data.vault.VaultEntry
import com.music.kinaavi.data.vault.VaultEntryState
import com.music.kinaavi.data.vault.VaultKind
import com.music.kinaavi.playback.ParallelTrackLoader
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.atomic.AtomicInteger

class VaultServerAndLoaderTest {

    @Test
    fun offlineVaultPersistsPrivateDownloadsAndResumeState() = runBlocking {
        val dir = Files.createTempDirectory("kinaavi-vault").toFile()
        val fake = object : VaultDownloader {
            override suspend fun download(entry: VaultEntry, destination: File, onProgress: (Long, Long) -> Unit) {
                destination.parentFile?.mkdirs()
                val bytes = "fake-audio".toByteArray()
                destination.writeBytes(bytes)
                onProgress(bytes.size.toLong(), bytes.size.toLong())
            }
        }
        val vault = OfflineVault(dir, fake)
        val entry = VaultEntry(
            id = "ep1",
            title = "Episode 1",
            kind = VaultKind.PODCAST_EPISODE,
            sourceUrl = "https://example.invalid/ep1.mp3",
            localFileName = "ep1.mp3",
            durationMs = 1_800_000,
        )
        vault.enqueue(entry)
        val saved = vault.entry("ep1")
        assertEquals(VaultEntryState.READY, saved?.state)
        assertTrue(File(vault.vaultDir, "ep1.mp3").exists())
        assertTrue(File(vault.vaultDir, "offline_index.json").exists())
        vault.updatePlayback("ep1", positionMs = 900_000, playbackSpeed = 5f)
        val reloaded = OfflineVault(dir, fake)
        val resumed = reloaded.entry("ep1")
        assertEquals(900_000L, resumed?.positionMs)
        assertEquals(3f, resumed?.playbackSpeed ?: 0f, 0.001f)
        assertEquals(0.5f, resumed?.resumeFraction ?: 0f, 0.001f)
        assertTrue(HttpVaultDownloader() is VaultDownloader)
    }

    @Test
    fun serverBuilderGeneratesCopyReadySnippetsAndPingUrls() {
        val navidrome = PersonalServerConfig(PersonalServerKind.NAVIDROME, "https://music.example.com/", "shyam")
        assertEquals(
            "https://music.example.com/rest/ping.view?f=json&v=1.16.1&c=Kinaavi",
            PersonalMusicServerBuilder.pingUrl(navidrome),
        )
        val snippet = PersonalMusicServerBuilder.setupSnippet(navidrome)
        assertTrue(snippet.contains("docker-compose"))
        assertTrue(snippet.contains("deluan/navidrome"))
        assertTrue(snippet.contains("https://music.example.com"))
        val json = PersonalMusicServerBuilder.kinaaviServerJson(
            PersonalServerConfig(PersonalServerKind.WEBDAV, "https://dav.example.com/music/", "shyam"),
        )
        assertTrue(json.contains("WEBDAV"))
        assertTrue(json.contains("dav.example.com/music"))
        assertNull(PersonalMusicServerBuilder.pingUrl(PersonalServerConfig(PersonalServerKind.SMB, "smb://nas")))
    }

    @Test
    fun parallelLoaderRunsStreamBadgeLyricsTogetherAndCaches() = runBlocking {
        val streamCalls = AtomicInteger(0)
        val loader = ParallelTrackLoader(timeoutMs = 2_000)
        val result = loader.load(
            key = "track-1",
            resolveStream = {
                streamCalls.incrementAndGet()
                delay(40)
                "https://stream.example/track.flac"
            },
            resolveBadge = { ForcedAtmosPolicy.badgeFor(StreamFormat(codec = "flac", bitDepth = 24, sampleRateHz = 192_000)) },
            resolveLyrics = { delay(20); listOf(LyricLine(0, "la")) },
            resolveMood = { listOf("Chill") },
        )
        assertEquals("https://stream.example/track.flac", result.streamUrl)
        assertEquals("FLAC · 24-bit · 192 kHz", result.badge?.label)
        assertEquals(1, result.lyrics?.size)
        assertEquals(listOf("Chill"), result.moodTags)
        val cached = loader.load(
            key = "track-1",
            resolveStream = { streamCalls.incrementAndGet(); "should-not-run" },
            resolveBadge = { null },
            resolveLyrics = { null },
        )
        assertTrue(cached.fromCache)
        assertEquals(1, streamCalls.get())
    }

    @Test
    fun parallelLoaderTimesOutSlowStreamWithinBudget() = runBlocking {
        val loader = ParallelTrackLoader(timeoutMs = 40)
        val started = System.nanoTime()
        val result = loader.load(
            key = "slow",
            resolveStream = { delay(400); "late" },
            resolveBadge = { null },
            resolveLyrics = { listOf(LyricLine(0, "x")) },
        )
        val elapsedMs = (System.nanoTime() - started) / 1_000_000
        assertNull(result.streamUrl)
        assertTrue("elapsed=${elapsedMs}ms", elapsedMs < 350)
    }
}
