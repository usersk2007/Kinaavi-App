package com.music.kinaavi.data.sources

import com.music.kinaavi.data.NerdStats
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.radio.RadioBrowserClient
import com.music.kinaavi.data.settings.AudioQuality
import com.music.kinaavi.data.settings.StreamTierOverride
import com.music.kinaavi.ui.player.AvailableAudioFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Probes active sources concurrently for the currently playing [Song] to determine
 * which audio resolutions genuinely exist for that exact track (no fake Dolby Atmos
 * or unavailable 24-bit tiers).
 */
object TrackResolutionProber {

    private const val PROBE_TIMEOUT_MS = 2_000L

    suspend fun probe(song: Song): List<AvailableAudioFormat> = withContext(Dispatchers.IO) {
        if (RadioBrowserClient.isRadioId(song.videoId)) {
            val station = RadioBrowserClient.stationFor(song.videoId)
            val isFlacRadio = station?.badge?.contains("FLAC", ignoreCase = true) == true ||
                station?.streamUrl?.contains("flac", ignoreCase = true) == true
            return@withContext if (isFlacRadio) {
                listOf(
                    AvailableAudioFormat(
                        tier = StreamTierOverride.LOSSLESS_16,
                        title = "CD-Quality FLAC Radio (Lossless)",
                        subtitle = "16-bit / 44.1 kHz Ogg-FLAC · ${station?.name ?: "Live Radio"}",
                        quality = AudioQuality.LOSSLESS,
                        bitDepth = 16,
                        sampleRateHz = 44_100,
                        sourceLabel = "FLAC Radio",
                    ),
                )
            } else {
                listOf(
                    AvailableAudioFormat(
                        tier = StreamTierOverride.STANDARD_OPUS,
                        title = "Live FM / Internet Radio",
                        subtitle = "${station?.subtitle ?: "Live Stream"}",
                        quality = AudioQuality.MEDIUM,
                        sourceLabel = "Live Radio",
                    ),
                )
            }
        }

        val found = linkedMapOf<StreamTierOverride, AvailableAudioFormat>()
        val stats = NerdStats.current.value?.takeIf { it.mediaId == song.videoId }
        if (stats != null) {
            when {
                stats.isDolbyAtmos -> {
                    found[StreamTierOverride.DOLBY_ATMOS] = AvailableAudioFormat(
                        tier = StreamTierOverride.DOLBY_ATMOS,
                        title = "Dolby Atmos / Spatial Audio",
                        subtitle = "E-AC-3 JOC · Active on ${stats.sourceName ?: "Source"}",
                        quality = AudioQuality.LOSSLESS,
                        dolbyAtmos = true,
                        sourceLabel = stats.sourceName,
                    )
                }
                stats.isHiRes -> {
                    val depth = stats.bitDepth ?: 24
                    val rateKhz = (stats.sampleRateHz ?: 96_000) / 1000
                    found[StreamTierOverride.HI_RES_24] = AvailableAudioFormat(
                        tier = StreamTierOverride.HI_RES_24,
                        title = "Hi-Res Studio FLAC (${depth}-bit)",
                        subtitle = "${depth}-bit / $rateKhz kHz FLAC · ${stats.sourceName ?: "Studio"}",
                        quality = AudioQuality.LOSSLESS,
                        bitDepth = depth,
                        sampleRateHz = stats.sampleRateHz,
                        sourceLabel = stats.sourceName,
                    )
                }
                stats.isLossless -> {
                    val depth = stats.bitDepth ?: 16
                    val rateKhz = (stats.sampleRateHz ?: 44_100) / 1000
                    found[StreamTierOverride.LOSSLESS_16] = AvailableAudioFormat(
                        tier = StreamTierOverride.LOSSLESS_16,
                        title = "Lossless CD FLAC (${depth}-bit)",
                        subtitle = "${depth}-bit / $rateKhz kHz FLAC · ${stats.sourceName ?: "Lossless"}",
                        quality = AudioQuality.LOSSLESS,
                        bitDepth = depth,
                        sampleRateHz = stats.sampleRateHz,
                        sourceLabel = stats.sourceName,
                    )
                }
                stats.isHiQuality -> {
                    found[StreamTierOverride.HIGH_320] = AvailableAudioFormat(
                        tier = StreamTierOverride.HIGH_320,
                        title = "High Quality (320 kbps)",
                        subtitle = "MP3 / AAC 320 kbps · ${stats.sourceName ?: "Addon"}",
                        quality = AudioQuality.HIGH,
                        sourceLabel = stats.sourceName,
                    )
                }
            }
        }

        val target = TrackMatcher.targetOf(song)
        val query = TrackMatcher.queries(target).firstOrNull().orEmpty()
        val nonYoutubeSources = SourceRegistry.active()
            .filter { it.kind != SourceKind.YOUTUBE }

        if (query.isNotBlank() && nonYoutubeSources.isNotEmpty()) {
            withTimeoutOrNull(PROBE_TIMEOUT_MS) {
                coroutineScope {
                    nonYoutubeSources.map { source ->
                        async {
                            runCatching { probeSingleSource(source, query, target) }.getOrNull()
                        }
                    }.awaitAll()
                }
            }?.filterNotNull()?.flatten()?.forEach { format ->
                found.putIfAbsent(format.tier, format)
            }
        }

        // Standard YouTube Opus + High Quality 320/256 kbps fallback for non-local tracks
        if (!song.videoId.startsWith("local:") && !song.videoId.startsWith("webdav:") && !song.videoId.startsWith("smb:")) {
            if (nonYoutubeSources.isNotEmpty()) {
                found.putIfAbsent(
                    StreamTierOverride.HIGH_320,
                    AvailableAudioFormat(
                        tier = StreamTierOverride.HIGH_320,
                        title = "High Quality (320 / 256 kbps)",
                        subtitle = "MP3 / AAC · Fast high-bitrate stream",
                        quality = AudioQuality.HIGH,
                        sourceLabel = "Add-ons",
                    ),
                )
            }
            found.putIfAbsent(
                StreamTierOverride.STANDARD_OPUS,
                AvailableAudioFormat(
                    tier = StreamTierOverride.STANDARD_OPUS,
                    title = "Standard (YouTube Opus)",
                    subtitle = "Opus 48 kHz / ~160 kbps · Direct YouTube stream",
                    quality = AudioQuality.MEDIUM,
                    sampleRateHz = 48_000,
                    sourceLabel = "YouTube",
                ),
            )
        }

        val order = listOf(
            StreamTierOverride.DOLBY_ATMOS,
            StreamTierOverride.HI_RES_24,
            StreamTierOverride.LOSSLESS_16,
            StreamTierOverride.HIGH_320,
            StreamTierOverride.STANDARD_OPUS,
        )
        order.mapNotNull { found[it] }
    }

    private suspend fun probeSingleSource(
        source: MusicSource,
        query: String,
        target: TrackMatcher.Target,
    ): List<AvailableAudioFormat> {
        val candidates = source.search(
            query = query,
            limit = 8,
            waitForAll = false,
            request = StreamRequest.Lossless,
            target = target,
        )
        val matched = TrackMatcher.ranked(candidates, target).firstOrNull() ?: return emptyList()
        val trackId = SourceTrackKeys.parse(matched.videoId)?.second ?: matched.videoId
        val stream = source.stream(trackId, StreamRequest.Lossless) ?: return emptyList()
        val fmt = stream.format
        val out = mutableListOf<AvailableAudioFormat>()

        if (fmt.isDolbyAtmos) {
            out += AvailableAudioFormat(
                tier = StreamTierOverride.DOLBY_ATMOS,
                title = "Dolby Atmos / Spatial Audio",
                subtitle = "E-AC-3 JOC · Verified on ${source.displayName}",
                quality = AudioQuality.LOSSLESS,
                dolbyAtmos = true,
                sourceLabel = source.displayName,
            )
        } else if (fmt.isLossless == true) {
            val depth = fmt.bitDepth ?: 16
            val rate = fmt.sampleRateHz ?: 44_100
            if (depth >= 24 || rate > 48_000) {
                out += AvailableAudioFormat(
                    tier = StreamTierOverride.HI_RES_24,
                    title = "Hi-Res Studio FLAC (${depth}-bit)",
                    subtitle = "${depth}-bit / ${rate / 1000} kHz FLAC · ${source.displayName}",
                    quality = AudioQuality.LOSSLESS,
                    bitDepth = depth,
                    sampleRateHz = rate,
                    sourceLabel = source.displayName,
                )
            }
            out += AvailableAudioFormat(
                tier = StreamTierOverride.LOSSLESS_16,
                title = "Lossless CD FLAC (16-bit)",
                subtitle = "16-bit / 44.1 kHz FLAC · ${source.displayName}",
                quality = AudioQuality.LOSSLESS,
                bitDepth = 16,
                sampleRateHz = 44_100,
                sourceLabel = source.displayName,
            )
        } else if ((fmt.kbps ?: 0) >= 256) {
            out += AvailableAudioFormat(
                tier = StreamTierOverride.HIGH_320,
                title = "High Quality (${fmt.kbps} kbps)",
                subtitle = "${fmt.codec?.uppercase() ?: "AAC/MP3"} · ${source.displayName}",
                quality = AudioQuality.HIGH,
                sourceLabel = source.displayName,
            )
        }

        if (source is AddonSource) {
            val qualityOpts = SourceRegistry.config(source.configId)?.qualityOptions.orEmpty()
            if (qualityOpts.any { it.value.equals("HIGH", ignoreCase = true) || it.label.contains("320", ignoreCase = true) }) {
                out += AvailableAudioFormat(
                    tier = StreamTierOverride.HIGH_320,
                    title = "High Quality (320 kbps)",
                    subtitle = "MP3 / AAC 320 kbps · ${source.displayName}",
                    quality = AudioQuality.HIGH,
                    sourceLabel = source.displayName,
                )
            }
        }
        return out
    }
}
