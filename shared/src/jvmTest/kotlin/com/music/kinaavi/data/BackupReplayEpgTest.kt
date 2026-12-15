package com.music.kinaavi.data

import com.music.kinaavi.data.backup.ProfileSnapshot
import com.music.kinaavi.data.backup.UninstallProofBackup
import com.music.kinaavi.data.radio.EpgTimeline
import com.music.kinaavi.data.radio.ProgramSlot
import com.music.kinaavi.data.replay.ListeningEvent
import com.music.kinaavi.data.replay.Replay2026Analytics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class BackupReplayEpgTest {

    private fun epoch(dateTime: LocalDateTime): Long =
        dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun backupMergePreservesEarliestInstallDateForever() {
        val local = ProfileSnapshot(firstInstallEpochMs = 2_000, historyVideoIds = listOf("b", "c"))
        val restored = ProfileSnapshot(firstInstallEpochMs = 1_000, historyVideoIds = listOf("a", "b"))
        val merged = UninstallProofBackup.merge(local, restored)
        assertEquals(1_000L, merged.firstInstallEpochMs)
        assertEquals(listOf("a", "b", "c"), merged.historyVideoIds)
        val mergedAgain = UninstallProofBackup.merge(merged, ProfileSnapshot(firstInstallEpochMs = 9_999))
        assertEquals(1_000L, mergedAgain.firstInstallEpochMs)
    }

    @Test
    fun backupRoundTripsThroughSnapshotFile() {
        val dir = Files.createTempDirectory("kinaavi-backup").toFile()
        val file = File(dir, UninstallProofBackup.SNAPSHOT_FILE_NAME)
        val snapshot = ProfileSnapshot(
            firstInstallEpochMs = 123,
            likedVideoIds = listOf("x"),
            settings = mapOf("theme" to "dark"),
        )
        UninstallProofBackup.writeTo(file, snapshot)
        assertEquals(snapshot, UninstallProofBackup.readFrom(file))
        assertTrue(file.name.startsWith(".kinaavi"))
    }

    @Test
    fun replayUnlocksExactlyAtJan1Midnight2027() {
        val unlock = Replay2026Analytics.unlockEpochMs(2026)
        val expected = LocalDate.of(2027, 1, 1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        assertEquals(expected, unlock)
        assertFalse(Replay2026Analytics.isUnlockedAt(unlock - 1, 2026))
        assertTrue(Replay2026Analytics.isUnlockedAt(unlock, 2026))
        val next = Replay2026Analytics.nextUnlockAfter(unlock - 1)
        assertEquals(2026, next?.first)
    }

    @Test
    fun replayRollsOverInto2027Collection() {
        val event2026 = ListeningEvent("v1", "Song A", "Artist A", epoch(LocalDateTime.of(2026, 6, 15, 12, 0)), 240_000, mood = "Romantic", isAtmos = true)
        val event2027 = ListeningEvent("v2", "Song B", "Artist B", epoch(LocalDateTime.of(2027, 2, 1, 12, 0)), 300_000)
        assertTrue(Replay2026Analytics.isCurrentYearCollection(event2027.startedEpochMs, 2026))
        val replay = Replay2026Analytics.aggregate(listOf(event2026, event2027), year = 2026)
        assertEquals(2026, replay.year)
        assertEquals(4L, replay.totalMinutes)
        assertEquals(4L, replay.atmosMinutes)
        assertEquals("Song A", replay.topSongs.firstOrNull()?.first)
        assertEquals(1, replay.monthlyCapsules.size)
        assertEquals(6, replay.monthlyCapsules.single().month)
    }

    @Test
    fun epgComputesCurrentNextAndProgress() {
        val programmes = listOf(
            ProgramSlot("ch", "Morning Show", 0, 3_600_000),
            ProgramSlot("ch", "News at One", 3_600_000, 7_200_000),
            ProgramSlot("ch", "Movie", 7_200_000, 10_800_000),
        )
        val now = EpgTimeline.nowNext(programmes, nowMs = 5_400_000)
        assertEquals("News at One", now.current?.title)
        assertEquals("Movie", now.next?.title)
        assertEquals(0.5f, now.progress, 0.001f)
        val beforeAll = EpgTimeline.nowNext(programmes, nowMs = -1)
        assertEquals(null, beforeAll.current)
        assertEquals("Morning Show", beforeAll.next?.title)
    }
}
