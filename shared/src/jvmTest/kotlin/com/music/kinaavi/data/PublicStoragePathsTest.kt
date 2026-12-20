package com.music.kinaavi.data

import com.music.kinaavi.data.download.DownloadTarget
import com.music.kinaavi.data.download.PublicStoragePaths
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class PublicStoragePathsTest {

    @Test
    fun videoGoesToDownloadsKinaaviVideo() {
        val dir = File("/base")
        val f = PublicStoragePaths.outputFile(DownloadTarget.VIDEO, "clip.mp4", dir)
        assertEquals(File("/base/Kinaavi/Video/clip.mp4"), f)
        assertTrue(f.path.contains("Kinaavi"))
        assertTrue(f.path.contains("Video"))
    }

    @Test
    fun audioGoesToMusicKinaaviAudio() {
        val dir = File("/base")
        val f = PublicStoragePaths.outputFile(DownloadTarget.AUDIO, "track.flac", dir)
        assertEquals(File("/base/Kinaavi/Audio/track.flac"), f)
        assertTrue(f.path.contains("Kinaavi"))
        assertTrue(f.path.contains("Audio"))
    }

    @Test
    fun lyricsGoToDocumentsKinaaviLyrics() {
        val dir = File("/base")
        val f = PublicStoragePaths.outputFile(DownloadTarget.LYRICS_ONLY, "song.lrc", dir)
        assertEquals(File("/base/Kinaavi/Lyrics/song.lrc"), f)
        assertTrue(f.path.contains("Kinaavi"))
        assertTrue(f.path.contains("Lyrics"))
    }

    @Test
    fun subPathForMatchesFolderFor() {
        for (t in DownloadTarget.entries) {
            assertEquals(listOf("Kinaavi", PublicStoragePaths.folderFor(t)), PublicStoragePaths.subPathFor(t))
        }
    }

    @Test
    fun mediaStoreDirNamesArePublicAndDistinct() {
        val video = PublicStoragePaths.mediaStoreDirName(DownloadTarget.VIDEO)
        val audio = PublicStoragePaths.mediaStoreDirName(DownloadTarget.AUDIO)
        val lyrics = PublicStoragePaths.mediaStoreDirName(DownloadTarget.LYRICS_ONLY)
        assertTrue(video.contains("Download"))
        assertTrue(audio.contains("Music"))
        assertTrue(lyrics.contains("Documents"))
        assertFalse(video == audio)
        assertFalse(audio == lyrics)
    }

    @Test
    fun sanitizeStripsPathSeparatorsAndControls() {
        assertEquals("a_b_c_d.flac", PublicStoragePaths.sanitizeFileName("a/b:c*d.flac"))
        assertEquals("normal_name.mp3", PublicStoragePaths.sanitizeFileName("normal_name.mp3"))
    }

    @Test
    fun sanitizeNeverReturnsEmpty() {
        assertEquals("download", PublicStoragePaths.sanitizeFileName("///"))
        assertEquals("download", PublicStoragePaths.sanitizeFileName(""))
    }

    @Test
    fun uniqueFileAppendsCounterOnCollision() {
        val dir = File.createTempFile("kinaavi_collide_", "").apply { delete() }.apply { mkdirs() }
        val f1 = PublicStoragePaths.uniqueFile(dir, "song", "mp3")
        f1.writeText("x")
        val f2 = PublicStoragePaths.uniqueFile(dir, "song", "mp3")
        assertFalse(f1 == f2)
        assertTrue(f2.name.contains("-1"))
    }

    @Test
    fun uniqueFileReturnsSameNameWhenNoCollision() {
        val dir = File.createTempFile("kinaavi_fresh_", "").apply { delete() }.apply { mkdirs() }
        val f = PublicStoragePaths.uniqueFile(dir, "fresh", "flac")
        assertEquals("fresh.flac", f.name)
    }
}
