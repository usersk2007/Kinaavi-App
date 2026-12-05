package com.music.kinaavi.data.settings

/**
 * Stream bitrate ceiling on the YouTube fallback path — MEDIUM, HIGH and
 * LOSSLESS all mean "whatever the best available Opus format is" there; what
 * actually tells them apart is which other sources are allowed to answer
 * *before* YouTube gets asked. That part is [permits], and the rungs read:
 *
 * - [LOSSLESS] — the user's own addons and JioSaavn both asked.
 * - [HIGH] — the addons skipped, JioSaavn asked.
 * - [MEDIUM] and [LOW] — both skipped; YouTube's own Opus ladder is all there
 *   is, capped at [maxKbps].
 *
 * [hourly] is what the ceiling costs in data over an hour of listening, which
 * is the only part of this a user actually cares about on a metered plan.
 */
enum class AudioQuality(
    val maxKbps: Int,
    val label: String,
    val detail: String,
    val hourly: String,
) {
    LOW(64, "Low", "~64 kbps · smallest data", "29 MB/hr"),
    MEDIUM(Int.MAX_VALUE, "Medium", "Best available · ~171 kbps Opus", "77 MB/hr"),
    HIGH(Int.MAX_VALUE, "High", "320 kbps & Monochrome / Hi-Res fallback", "144 MB/hr"),
    LOSSLESS(Int.MAX_VALUE, "Lossless", "Monochrome FLAC + your addons · bit-exact Hi-Res", "300+ MB/hr"),
    ;
}

/** What the phone's main player stands on, below the artwork. */
enum class PlayerTheme {
    /** The artwork's own colours hung off its bottom edge, as a mesh. */
    DEFAULT,

    /** v1.5's four quantised blobs, drifting behind the whole screen. */
    LEGACY,

    /** The cover blurred across the whole screen, as the lyrics and queue are. */
    SIMPLE,
}

/** The surface that was last open inside the expanded player. */
enum class LastPlayerScreen {
    MAIN,
    LYRICS,
    QUEUE,
}

/** How the Now Playing cover artwork frames itself inside the player screen. */
enum class CoverArtMode(val label: String, val subtitle: String) {
    FULL_SCREEN_VERTICAL("Full Screen (Vertical Fill)", "Edge-to-edge top to bottom · Zero left/right crop & zero blur"),
    FULL_SCREEN_FIT("Full Screen (Exact Ratio Fit)", "Full width uncropped · Zero distortion, zero pixel cut"),
    CENTERED_SQUARE("Centered Square", "Classic framed square album cover"),
}

/** Explicit stream quality override chosen by the user on the Now Playing screen. */
enum class StreamTierOverride {
    AUTO,
    DOLBY_ATMOS,
    HI_RES_24,
    LOSSLESS_16,
    HIGH_320,
    STANDARD_OPUS,
}
