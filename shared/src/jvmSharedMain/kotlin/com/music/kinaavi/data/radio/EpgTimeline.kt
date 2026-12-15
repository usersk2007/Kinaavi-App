package com.music.kinaavi.data.radio

data class ProgramSlot(
    val channelId: String,
    val title: String,
    val startMs: Long,
    val endMs: Long,
)

data class EpgNowNext(
    val current: ProgramSlot?,
    val next: ProgramSlot?,
    val progress: Float = 0f,
)

object EpgTimeline {

    fun nowNext(programmes: List<ProgramSlot>, nowMs: Long): EpgNowNext {
        val valid = programmes.filter { it.endMs > it.startMs }.sortedBy { it.startMs }
        if (valid.isEmpty()) return EpgNowNext(null, null, 0f)
        val current = valid.lastOrNull { it.startMs <= nowMs && nowMs < it.endMs }
        val next = valid.firstOrNull { it.startMs > nowMs }
        val progress = if (current == null) {
            0f
        } else {
            val span = (current.endMs - current.startMs).coerceAtLeast(1L)
            ((nowMs - current.startMs).toFloat() / span).coerceIn(0f, 1f)
        }
        return EpgNowNext(current = current, next = next, progress = progress)
    }

    fun upcoming(programmes: List<ProgramSlot>, nowMs: Long, limit: Int = 10): List<ProgramSlot> =
        programmes.filter { it.endMs > nowMs }.sortedBy { it.startMs }.take(limit.coerceAtLeast(0))
}
