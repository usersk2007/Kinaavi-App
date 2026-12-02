package com.music.kinaavi.ringtone

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import com.music.kinaavi.data.Http
import com.music.kinaavi.data.TrackLog
import com.music.kinaavi.data.innertube.StreamResolver
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.sources.SourceRegistry
import com.music.kinaavi.data.sources.SourceResolver
import com.music.kinaavi.data.sources.TrackMatcher
import com.music.kinaavi.download.Downloads
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

enum class ToneKind(val label: String, val managerType: Int) {
    RINGTONE("Ringtone", RingtoneManager.TYPE_RINGTONE),
    ALARM("Alarm Sound", RingtoneManager.TYPE_ALARM),
}

sealed interface RingtoneOutcome {
    data class Applied(val uri: Uri, val kind: ToneKind) : RingtoneOutcome
    data class SavedNeedsPermission(val uri: Uri, val kind: ToneKind) : RingtoneOutcome
    data class Failed(val reason: String) : RingtoneOutcome
}

object RingtoneMaker {

    private const val TAG = "KinaaviRingtone"

    fun canWriteSettings(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.System.canWrite(context)
        } else {
            true
        }

    fun writeSettingsIntent(context: Context): Intent =
        Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:${context.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    suspend fun createAndApply(
        context: Context,
        song: Song,
        startMs: Long,
        endMs: Long,
        kind: ToneKind,
    ): RingtoneOutcome = withContext(Dispatchers.IO) {
        val tempSource = File(context.cacheDir, "kinaavi_tone_src_${System.currentTimeMillis()}.tmp")
        val tempOut = File(context.cacheDir, "kinaavi_tone_out_${System.currentTimeMillis()}.m4a")
        try {
            val sourceUri = resolveAudioSource(context, song, tempSource)
                ?: return@withContext RingtoneOutcome.Failed("Could not obtain audio for this track.")

            val clippedOk = clipToM4a(context, sourceUri, startMs.coerceAtLeast(0L), endMs, tempOut)
            if (!clippedOk || !tempOut.exists() || tempOut.length() < 1024L) {
                return@withContext RingtoneOutcome.Failed("Failed to trim audio clip.")
            }

            val savedUri = insertIntoMediaStore(context, song, kind, tempOut)
                ?: return@withContext RingtoneOutcome.Failed("Could not save tone to device storage.")

            if (!canWriteSettings(context)) {
                return@withContext RingtoneOutcome.SavedNeedsPermission(savedUri, kind)
            }

            RingtoneManager.setActualDefaultRingtoneUri(context, kind.managerType, savedUri)
            RingtoneOutcome.Applied(savedUri, kind)
        } catch (e: Exception) {
            TrackLog.w(TAG, "Ringtone creation failed: ${e.message}")
            RingtoneOutcome.Failed(e.message ?: "Unexpected error")
        } finally {
            tempSource.delete()
            tempOut.delete()
        }
    }

    /**
     * Resolves playable source URI for [song] (local file -> completed download -> temp HTTP fetch).
     */
    suspend fun resolvePreviewSource(
        context: Context,
        song: Song,
        tempTarget: File,
    ): Uri? = resolveAudioSource(context, song, tempTarget)

    private suspend fun resolveAudioSource(
        context: Context,
        song: Song,
        tempFile: File,
    ): Uri? {
        song.localUri?.takeIf { it.isNotBlank() }?.let { raw ->
            return Uri.parse(raw)
        }
        Downloads.savedUri(context, song.videoId)?.let { return it }

        val parsedKey = SourceRegistry.parseTrackKey(song.videoId)
        val sourceStream = if (parsedKey != null) {
            runCatching {
                SourceResolver.resolve(parsedKey.first, parsedKey.second, TrackMatcher.targetOf(song))
            }.getOrNull()
        } else {
            null
        }
        val url: String
        val headers: Map<String, String>
        if (sourceStream != null) {
            url = sourceStream.url
            headers = sourceStream.headers
        } else {
            val resolvedUrl = runCatching { StreamResolver.resolve(song.videoId) }.getOrNull() ?: return null
            url = resolvedUrl
            headers = StreamResolver.mediaHeadersFor(resolvedUrl)
        }

        val httpClient = Http.client.newBuilder()
            .callTimeout(35, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .build()
        val reqBuilder = Request.Builder().url(url).get()
        headers.forEach { (k, v) -> reqBuilder.header(k, v) }
        val ok = runCatching {
            httpClient.newCall(reqBuilder.build()).execute().use { res ->
                if (!res.isSuccessful) return@use false
                val body = res.body ?: return@use false
                tempFile.outputStream().use { out ->
                    body.byteStream().use { input -> input.copyTo(out) }
                }
                tempFile.length() > 2048L
            }
        }.getOrDefault(false)
        return if (ok) Uri.fromFile(tempFile) else null
    }

    private fun clipToM4a(
        context: Context,
        sourceUri: Uri,
        startMs: Long,
        endMs: Long,
        outFile: File,
    ): Boolean {
        val extractor = MediaExtractor()
        return try {
            if (sourceUri.scheme == "file") {
                extractor.setDataSource(requireNotNull(sourceUri.path))
            } else {
                extractor.setDataSource(context, sourceUri, null)
            }
            var audioTrackIndex = -1
            var inputFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("audio/")) {
                    audioTrackIndex = i
                    inputFormat = fmt
                    break
                }
            }
            if (audioTrackIndex < 0 || inputFormat == null) return false
            extractor.selectTrack(audioTrackIndex)

            val mime = inputFormat.getString(MediaFormat.KEY_MIME).orEmpty()
            val startUs = startMs * 1_000L
            val endUs = (endMs.coerceAtLeast(startMs + 1_000L)) * 1_000L

            if (mime.equals(MediaFormat.MIMETYPE_AUDIO_AAC, ignoreCase = true) ||
                mime.contains("mp4a", ignoreCase = true)
            ) {
                directMuxAac(extractor, inputFormat, startUs, endUs, outFile)
            } else {
                transcodeToAacM4a(extractor, inputFormat, mime, startUs, endUs, outFile)
            }
        } catch (e: Exception) {
            TrackLog.w(TAG, "clipToM4a failed: ${e.message}")
            false
        } finally {
            runCatching { extractor.release() }
        }
    }

    private fun directMuxAac(
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
        startUs: Long,
        endUs: Long,
        outFile: File,
    ): Boolean {
        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var started = false
        return try {
            val outTrack = muxer.addTrack(inputFormat)
            muxer.start()
            started = true
            val maxSize = runCatching { inputFormat.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE) }.getOrDefault(256 * 1024)
            val buffer = ByteBuffer.allocate(maxSize.coerceAtLeast(64 * 1024))
            val info = MediaCodec.BufferInfo()
            var basePts = -1L
            while (true) {
                val sampleSize = extractor.readSampleData(buffer, 0)
                if (sampleSize < 0) break
                val pts = extractor.sampleTime
                if (pts < startUs) {
                    extractor.advance()
                    continue
                }
                if (pts > endUs) break
                if (basePts < 0L) basePts = pts
                info.offset = 0
                info.size = sampleSize
                info.presentationTimeUs = (pts - basePts).coerceAtLeast(0L)
                info.flags = extractor.sampleFlags
                muxer.writeSampleData(outTrack, buffer, info)
                extractor.advance()
            }
            true
        } finally {
            if (started) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun transcodeToAacM4a(
        extractor: MediaExtractor,
        inputFormat: MediaFormat,
        inputMime: String,
        startUs: Long,
        endUs: Long,
        outFile: File,
    ): Boolean {
        val sampleRate = runCatching { inputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE) }.getOrDefault(44100)
        val channels = runCatching { inputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT) }.getOrDefault(2).coerceIn(1, 2)

        extractor.seekTo(startUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC)
        val decoder = MediaCodec.createDecoderByType(inputMime)
        val encoder = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
        val encFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channels).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, 192_000)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 64 * 1024)
        }
        val muxer = MediaMuxer(outFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxerStarted = false
        var muxTrack = -1

        return try {
            decoder.configure(inputFormat, null, null, 0)
            encoder.configure(encFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            decoder.start()
            encoder.start()

            val decInfo = MediaCodec.BufferInfo()
            val encInfo = MediaCodec.BufferInfo()
            var decEos = false
            var encInputEos = false
            var encOutputEos = false

            while (!encOutputEos) {
                if (!decEos) {
                    val inIdx = decoder.dequeueInputBuffer(5_000L)
                    if (inIdx >= 0) {
                        val inBuf = decoder.getInputBuffer(inIdx)!!
                        val size = extractor.readSampleData(inBuf, 0)
                        val pts = extractor.sampleTime
                        if (size < 0 || pts > endUs) {
                            decoder.queueInputBuffer(inIdx, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            decEos = true
                        } else {
                            decoder.queueInputBuffer(inIdx, 0, size, pts, 0)
                            extractor.advance()
                        }
                    }
                }

                val decOutIdx = decoder.dequeueOutputBuffer(decInfo, 5_000L)
                if (decOutIdx >= 0) {
                    val pcmBuf = decoder.getOutputBuffer(decOutIdx)
                    val isEos = (decInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                    val keepFrame = decInfo.size > 0 && decInfo.presentationTimeUs >= startUs
                    if ((keepFrame || isEos) && !encInputEos) {
                        val encInIdx = encoder.dequeueInputBuffer(10_000L)
                        if (encInIdx >= 0) {
                            val encInBuf = encoder.getInputBuffer(encInIdx)!!
                            encInBuf.clear()
                            var copied = 0
                            if (keepFrame && pcmBuf != null) {
                                pcmBuf.position(decInfo.offset)
                                pcmBuf.limit(decInfo.offset + decInfo.size)
                                copied = minOf(decInfo.size, encInBuf.remaining())
                                val slice = pcmBuf.slice().apply { limit(copied) }
                                encInBuf.put(slice)
                            }
                            val pts = (decInfo.presentationTimeUs - startUs).coerceAtLeast(0L)
                            encoder.queueInputBuffer(
                                encInIdx,
                                0,
                                copied,
                                pts,
                                if (isEos) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0,
                            )
                            if (isEos) encInputEos = true
                        }
                    }
                    decoder.releaseOutputBuffer(decOutIdx, false)
                }

                while (true) {
                    val encOutIdx = encoder.dequeueOutputBuffer(encInfo, 5_000L)
                    if (encOutIdx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        if (!muxerStarted) {
                            muxTrack = muxer.addTrack(encoder.outputFormat)
                            muxer.start()
                            muxerStarted = true
                        }
                    } else if (encOutIdx >= 0) {
                        val outBuf = encoder.getOutputBuffer(encOutIdx)
                        if ((encInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0 &&
                            encInfo.size > 0 && muxerStarted && outBuf != null
                        ) {
                            outBuf.position(encInfo.offset)
                            outBuf.limit(encInfo.offset + encInfo.size)
                            muxer.writeSampleData(muxTrack, outBuf, encInfo)
                        }
                        val eos = (encInfo.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0
                        encoder.releaseOutputBuffer(encOutIdx, false)
                        if (eos) {
                            encOutputEos = true
                            break
                        }
                    } else {
                        break
                    }
                }
            }
            muxerStarted
        } catch (e: Exception) {
            TrackLog.w(TAG, "transcodeToAacM4a failed: ${e.message}")
            false
        } finally {
            runCatching { decoder.stop() }
            runCatching { decoder.release() }
            runCatching { encoder.stop() }
            runCatching { encoder.release() }
            if (muxerStarted) runCatching { muxer.stop() }
            runCatching { muxer.release() }
        }
    }

    private fun insertIntoMediaStore(
        context: Context,
        song: Song,
        kind: ToneKind,
        file: File,
    ): Uri? {
        val safeTitle = song.title.replace(Regex("[^a-zA-Z0-9._ -]"), "").take(40).ifBlank { "Track" }
        val displayName = "Kinaavi_${safeTitle}_${System.currentTimeMillis() % 10000}.m4a"
        val resolver = context.contentResolver
        val dir = if (kind == ToneKind.ALARM) Environment.DIRECTORY_ALARMS else Environment.DIRECTORY_RINGTONES

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
            put(MediaStore.MediaColumns.MIME_TYPE, "audio/mp4")
            put(MediaStore.Audio.Media.TITLE, song.title)
            put(MediaStore.Audio.Media.ARTIST, song.artist.ifBlank { "Kinaavi" })
            put(MediaStore.Audio.Media.IS_RINGTONE, if (kind == ToneKind.RINGTONE) 1 else 0)
            put(MediaStore.Audio.Media.IS_ALARM, if (kind == ToneKind.ALARM) 1 else 0)
            put(MediaStore.Audio.Media.IS_NOTIFICATION, 0)
            put(MediaStore.Audio.Media.IS_MUSIC, 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(MediaStore.MediaColumns.RELATIVE_PATH, dir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            } else {
                val targetDir = Environment.getExternalStoragePublicDirectory(dir).apply { mkdirs() }
                val dest = File(targetDir, displayName)
                file.copyTo(dest, overwrite = true)
                put(MediaStore.MediaColumns.DATA, dest.absolutePath)
            }
        }

        val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }
        val uri = resolver.insert(collection, values) ?: return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            resolver.openOutputStream(uri)?.use { out ->
                file.inputStream().use { input -> input.copyTo(out) }
            } ?: return null
            values.clear()
            values.put(MediaStore.MediaColumns.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
        }
        return uri
    }
}
