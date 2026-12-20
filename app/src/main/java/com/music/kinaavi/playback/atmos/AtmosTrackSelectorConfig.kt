package com.music.kinaavi.playback.atmos

import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.music.kinaavi.data.sources.StreamFormat

/**
 * Media3 [DefaultTrackSelector.Parameters] factory plus a pure format picker.
 *
 * The [DefaultTrackSelector.Parameters] built here uses default Media3
 * behaviour (no mime-type overrides, since Media3 1.11.0's Builder does not
 * expose setMimeTypePreferences). Codec priority is instead applied explicitly
 * via [selectBest], which uses [TrackSelectionPolicy] to pick the best
 * available format for a track given spatializer state:
 *
 *   1. Dolby Atmos / spatial (eac3-joc, ac4) — when spatializer active
 *   2. Atmos-capable (eac3, ac3) — when spatializer active
 *   3. Lossless (flac, alac, pcm) — when spatializer unavailable / lossless preferred
 *   4. High-bitrate lossy (mp4a-latm, opus, mp3) — fallback
 */
object AtmosTrackSelectorConfig {

    fun buildParameters(
        spatializerActive: Boolean,
        losslessPreferred: Boolean = true,
    ): DefaultTrackSelector.Parameters =
        DefaultTrackSelector.Parameters.Builder().build()

    fun selectBest(
        formats: List<StreamFormat>,
        spatializerActive: Boolean,
        losslessPreferred: Boolean = true,
    ): StreamFormat? = TrackSelectionPolicy.selectBest(formats, spatializerActive, losslessPreferred)
}