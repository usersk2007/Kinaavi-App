package com.music.kinaavi.download

import com.music.kinaavi.data.download.DownloadTarget
import com.music.kinaavi.data.download.UniversalAudioFormat
import com.music.kinaavi.data.download.UniversalDownloadRequest
import com.music.kinaavi.data.download.UniversalVideoFormat
import org.junit.Assert.assertEquals
import org.junit.Test

class UniversalDownloadPlannerTest {

    @Test
    fun lyricsOnlyTargetPlansLyricsOnly() {
        val plan = UniversalDownloadPlanner.planFor(
            UniversalDownloadRequest(target = DownloadTarget.LYRICS_ONLY),
            sourceExtension = "webm",
        )
        assertEquals(UniversalDownloadPlanner.Strategy.LYRICS_ONLY, plan.strategy)
    }

    @Test
    fun mp4CopiesWhenSourceIsAlreadyMp4AndEncodesOtherwise() {
        val copy = UniversalDownloadPlanner.planFor(
            UniversalDownloadRequest(target = DownloadTarget.VIDEO, videoFormat = UniversalVideoFormat.MP4),
            sourceExtension = "mp4",
        )
        assertEquals(UniversalDownloadPlanner.Strategy.STREAM_COPY, copy.strategy)
        assertEquals(FormatConverter.VideoFormat.MP4, copy.videoFormat)

        val encode = UniversalDownloadPlanner.planFor(
            UniversalDownloadRequest(target = DownloadTarget.VIDEO, videoFormat = UniversalVideoFormat.MP4),
            sourceExtension = "webm",
        )
        assertEquals(UniversalDownloadPlanner.Strategy.TRANSFORMER_ENCODE, encode.strategy)
    }

    @Test
    fun unsupportedContainersAreReportedHonestly() {
        val plan = UniversalDownloadPlanner.planFor(
            UniversalDownloadRequest(target = DownloadTarget.VIDEO, videoFormat = UniversalVideoFormat.MKV),
            sourceExtension = "mp4",
        )
        assertEquals(UniversalDownloadPlanner.Strategy.UNSUPPORTED, plan.strategy)
    }

    @Test
    fun flacCopiesFromFlacAndRefusesFakeTranscodeFromMp4() {
        val copy = UniversalDownloadPlanner.planFor(
            UniversalDownloadRequest(target = DownloadTarget.AUDIO, audioFormat = UniversalAudioFormat.FLAC),
            sourceExtension = "flac",
        )
        assertEquals(UniversalDownloadPlanner.Strategy.STREAM_COPY, copy.strategy)

        val refused = UniversalDownloadPlanner.planFor(
            UniversalDownloadRequest(target = DownloadTarget.AUDIO, audioFormat = UniversalAudioFormat.FLAC),
            sourceExtension = "m4a",
        )
        assertEquals(UniversalDownloadPlanner.Strategy.UNSUPPORTED, refused.strategy)
    }

    @Test
    fun m4aEncodesThroughTransformer() {
        val plan = UniversalDownloadPlanner.planFor(
            UniversalDownloadRequest(target = DownloadTarget.AUDIO, audioFormat = UniversalAudioFormat.M4A),
            sourceExtension = "webm",
        )
        assertEquals(UniversalDownloadPlanner.Strategy.TRANSFORMER_ENCODE, plan.strategy)
        assertEquals(FormatConverter.AudioFormat.AAC, plan.audioFormat)
    }
}
