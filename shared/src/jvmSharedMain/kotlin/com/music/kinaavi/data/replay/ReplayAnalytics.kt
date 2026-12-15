package com.music.kinaavi.data.replay

import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Serializable
data class ListeningEvent(
    val videoId: String,
    val title: String,
    val artist: String,
    val startedEpochMs: Long,
    val playedMs: Long,
    val mood: String? = null,
    val isAtmos: Boolean = false,
    val isLossless: Boolean = false,
)

data class MonthlyCapsule(
    val month: Int,
    val topTitle: String,
    val topArtist: String,
    val minutes: Long,
)

data class LifeJourneyReplay(
    val year: Int,
    val totalMinutes: Long,
    val topArtists: List<Pair<String, Long>>,
    val topSongs: List<Pair<String, Long>>,
    val moodArc: List<Pair<String, Long>>,
    val atmosMinutes: Long,
    val losslessMinutes: Long,
    val monthlyCapsules: List<MonthlyCapsule>,
    val chapters: List<String>,
)

object Replay2026Analytics {

    private val zone: ZoneId get() = ZoneId.systemDefault()

    fun unlockEpochMs(year: Int): Long =
        LocalDate.of(year + 1, 1, 1).atStartOfDay(zone).toInstant().toEpochMilli()

    fun isUnlockedAt(nowMs: Long, year: Int): Boolean = nowMs >= unlockEpochMs(year)

    fun yearOf(epochMs: Long): Int =
        Instant.ofEpochMilli(epochMs).atZone(zone).year

    fun monthOf(epochMs: Long): Int =
        Instant.ofEpochMilli(epochMs).atZone(zone).monthValue

    fun isCurrentYearCollection(epochMs: Long, replayYear: Int): Boolean =
        yearOf(epochMs) == replayYear + 1

    fun nextUnlockAfter(nowMs: Long, firstYear: Int = 2026, lastYear: Int = 2035): Pair<Int, Long>? {
        for (year in firstYear..lastYear) {
            val unlock = unlockEpochMs(year)
            if (unlock > nowMs) return year to unlock
        }
        return null
    }

    fun aggregate(events: List<ListeningEvent>, year: Int): LifeJourneyReplay {
        val inYear = events.filter { yearOf(it.startedEpochMs) == year }
        val totalMinutes = inYear.sumOf { it.playedMs } / 60_000L
        val byArtist = inYear.groupBy { it.artist.ifBlank { "Unknown artist" } }
            .mapValues { (_, list) -> list.sumOf { it.playedMs } }
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value }
        val bySong = inYear.groupBy { it.videoId }
            .mapValues { (_, list) -> list.sumOf { it.playedMs } }
            .entries.sortedByDescending { it.value }
            .map { entry ->
                val first = inYear.first { it.videoId == entry.key }
                first.title to entry.value
            }
        val moodArc = inYear.groupBy { it.mood ?: "Unknown" }
            .mapValues { (_, list) -> list.size.toLong() }
            .entries.sortedByDescending { it.value }
            .map { it.key to it.value }
        val atmosMinutes = inYear.filter { it.isAtmos }.sumOf { it.playedMs } / 60_000L
        val losslessMinutes = inYear.filter { it.isLossless }.sumOf { it.playedMs } / 60_000L
        val monthly = (1..12).mapNotNull { month ->
            val monthEvents = inYear.filter { monthOf(it.startedEpochMs) == month }
            if (monthEvents.isEmpty()) {
                null
            } else {
                val top = monthEvents.groupBy { it.videoId }
                    .maxByOrNull { (_, list) -> list.sumOf { it.playedMs } }
                    ?.key?.let { id -> monthEvents.first { it.videoId == id } }
                MonthlyCapsule(
                    month = month,
                    topTitle = top?.title.orEmpty(),
                    topArtist = top?.artist.orEmpty(),
                    minutes = monthEvents.sumOf { it.playedMs } / 60_000L,
                )
            }
        }
        val chapters = buildList {
            add("The year begins")
            if (byArtist.isNotEmpty()) add("Your top artist: ${byArtist.first().first}")
            if (bySong.isNotEmpty()) add("The song that defined $year: ${bySong.first().first}")
            if (atmosMinutes > 0) add("Dolby Atmos listening journey")
            if (losslessMinutes > 0) add("Lossless listening journey")
            add("Your sonic aura")
        }
        return LifeJourneyReplay(
            year = year,
            totalMinutes = totalMinutes,
            topArtists = byArtist,
            topSongs = bySong,
            moodArc = moodArc,
            atmosMinutes = atmosMinutes,
            losslessMinutes = losslessMinutes,
            monthlyCapsules = monthly,
            chapters = chapters,
        )
    }
}
