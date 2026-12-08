package com.music.kinaavi.voice

import android.content.Context
import android.media.AudioManager
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import com.music.kinaavi.data.RegionalLanguageFilter
import com.music.kinaavi.data.YtMusicRepository
import com.music.kinaavi.data.model.SearchFilter
import com.music.kinaavi.data.model.SearchResult
import com.music.kinaavi.data.model.Song
import com.music.kinaavi.data.model.TopPickMood
import com.music.kinaavi.data.settings.AppBackgroundStyle
import com.music.kinaavi.data.settings.AppFont
import com.music.kinaavi.data.settings.AppSettings
import com.music.kinaavi.playback.SleepTimer
import com.music.kinaavi.playback.playSongs
import com.music.kinaavi.playback.toggleAutoplay
import com.music.kinaavi.playback.toggleShuffle
import com.music.kinaavi.playback.upgradeQuality
import com.music.kinaavi.ui.components.DEFAULT_MOOD_LANGUAGE_OPTIONS
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

/**
 * Executes parsed multilingual voice commands against playback, search,
 * regional mood queues, volume, sleep timer, and navigation callbacks.
 */
class AppVoiceCommandExecutor(
    private val context: Context,
    private val controllerProvider: () -> MediaController?,
    private val currentSongProvider: () -> Song?,
    private val toggleLike: (Song) -> Unit,
    private val startRadio: (Song) -> Unit,
    private val playMoodWithLanguage: (TopPickMood, String, String?) -> Unit,
    private val openScreen: (AppScreenTarget) -> Unit,
) : VoiceCommandExecutor {

    private fun reply(en: String, ta: String, hi: String): String = when (AppSettings.aiLanguage.value) {
        "ta" -> ta
        "hi" -> hi
        else -> en
    }

    override suspend fun executeVoiceCommand(command: VoiceCommand): String {
        val activeController = controllerProvider()
        return when (command) {
            VoiceCommand.GreetingOnly -> reply(
                "Yes, I am listening. What song or mood would you like?",
                "சொல்லுங்க, எந்த பாட்டு இல்ல மூட் போடட்டும்?",
                "बताइए, कौन सा गाना या मूड चलाऊँ?",
            )
            VoiceCommand.CancelAssistant -> reply("Okay.", "சரி.", "ठीक है।")
            VoiceCommand.Pause -> {
                activeController?.pause()
                reply("Paused.", "நிறுத்தப்பட்டது.", "रोक दिया।")
            }
            VoiceCommand.Resume -> {
                activeController?.play()
                reply("Resuming playback.", "தொடங்குகிறேன்.", "फिर से चला रहा हूँ।")
            }
            VoiceCommand.Next -> {
                activeController?.seekToNext()
                reply("Playing next track.", "அடுத்த பாட்டு போடுகிறேன்.", "अगला गाना चला रहा हूँ।")
            }
            VoiceCommand.Previous -> {
                activeController?.seekToPrevious()
                reply("Playing previous track.", "முந்தைய பாட்டு போடுகிறேன்.", "पिछला गाना चला रहा हूँ।")
            }
            VoiceCommand.Replay -> {
                activeController?.seekTo(0L)
                activeController?.play()
                reply("Restarting song.", "மீண்டும் போடுகிறேன்.", "गाना फिर से शुरू कर रहा हूँ।")
            }
            is VoiceCommand.SeekBy -> {
                val c = activeController ?: return reply(
                    "No track is active right now.",
                    "இப்போது பாட்டு எதுவும் ஓடவில்லை.",
                    "अभी कोई गाना नहीं चल रहा।",
                )
                val target = (c.currentPosition + command.deltaSeconds * 1000L).coerceAtLeast(0L)
                c.seekTo(target)
                val sec = abs(command.deltaSeconds)
                if (command.deltaSeconds >= 0) {
                    reply("Skipped ahead $sec seconds.", "$sec வினாடி முன்னாடி நகர்த்தினேன்.", "$sec सेकंड आगे किया।")
                } else {
                    reply("Rewound $sec seconds.", "$sec வினாடி பின்னாடி நகர்த்தினேன்.", "$sec सेकंड पीछे किया।")
                }
            }
            is VoiceCommand.Shuffle -> {
                val c = activeController ?: return reply(
                    "Open or start a queue first.",
                    "முதலில் ஒரு பாட்டை போடுங்க.",
                    "पहले कोई गाना चलाएँ।",
                )
                val want = command.enabled
                if (want == null || c.shuffleModeEnabled != want) c.toggleShuffle()
                val nextState = want ?: !c.shuffleModeEnabled
                if (nextState) {
                    reply("Shuffle turned on.", "ஷஃபிள் ஆன் பண்ணியாச்சு.", "शफल चालू कर दिया।")
                } else {
                    reply("Shuffle turned off.", "ஷஃபிள் ஆஃப் பண்ணியாச்சு.", "शफल बंद कर दिया।")
                }
            }
            is VoiceCommand.Repeat -> {
                val c = activeController ?: return reply(
                    "No track is active right now.",
                    "இப்போது பாட்டு எதுவும் ஓடவில்லை.",
                    "अभी कोई गाना नहीं चल रहा।",
                )
                val next = when (command.target) {
                    RepeatTarget.ONE -> Player.REPEAT_MODE_ONE
                    RepeatTarget.ALL -> Player.REPEAT_MODE_ALL
                    RepeatTarget.OFF -> Player.REPEAT_MODE_OFF
                    RepeatTarget.TOGGLE -> when (c.repeatMode) {
                        Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
                        Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
                        else -> Player.REPEAT_MODE_OFF
                    }
                }
                AppSettings.setRepeatMode(next)
                c.repeatMode = next
                when (next) {
                    Player.REPEAT_MODE_ONE -> reply("Repeating this song.", "இந்த பாட்டு தொடர்ந்து ஓடும்.", "यह गाना दोहराया जाएगा।")
                    Player.REPEAT_MODE_ALL -> reply("Repeating entire queue.", "முழு வரிசையும் ரிப்பீட் ஆகும்.", "पूरी प्लेलिस्ट दोहराई जाएगी।")
                    else -> reply("Repeat turned off.", "ரிப்பீட் ஆஃப் பண்ணியாச்சு.", "रिपीट बंद कर दिया।")
                }
            }
            is VoiceCommand.Like -> {
                val song = currentSongProvider() ?: return reply(
                    "Nothing is playing to like.",
                    "இப்போது எந்த பாட்டும் ஓடவில்லை.",
                    "अभी कोई गाना नहीं चल रहा।",
                )
                toggleLike(song)
                if (command.liked) {
                    reply("Updated like for ${song.title}.", "${song.title} லைக் செய்தாச்சு.", "${song.title} को लाइक किया।")
                } else {
                    reply("Updated favorite status for ${song.title}.", "${song.title} லைக் நீக்கப்பட்டது.", "${song.title} का लाइक अपडेट किया।")
                }
            }
            is VoiceCommand.Volume -> handleVolume(command.action)
            is VoiceCommand.SleepTimer -> {
                if (command.minutes <= 0) {
                    SleepTimer.cancel()
                    reply("Sleep timer cancelled.", "ஸ்லீப் டைமர் ரத்து செய்தாச்சு.", "स्लीप टाइमर रद्द किया।")
                } else {
                    SleepTimer.start(command.minutes)
                    reply(
                        "Sleep timer set for ${command.minutes} minutes.",
                        "${command.minutes} நிமிட ஸ்லீப் டைமர் செட் பண்ணியாச்சு.",
                        "${command.minutes} मिनट का स्लीप टाइमर सेट किया।",
                    )
                }
            }
            is VoiceCommand.ToggleAutoplay -> {
                if (AppSettings.autoplay.value != command.enabled) {
                    activeController?.toggleAutoplay() ?: AppSettings.setAutoplay(command.enabled)
                }
                if (command.enabled) {
                    reply("AutoPlay turned on.", "ஆட்டோபிளே ஆன் பண்ணியாச்சு.", "ऑटोप्ले चालू कर दिया।")
                } else {
                    reply("AutoPlay turned off.", "ஆட்டோபிளே ஆஃப் பண்ணியாச்சு.", "ऑटोप्ले बंद कर दिया।")
                }
            }
            is VoiceCommand.ToggleDolbyAtmos -> {
                AppSettings.setDolbyAtmos(command.enabled)
                if (command.enabled) {
                    reply("Dolby Atmos enabled.", "டால்பி அட்மோஸ் ஆன் பண்ணியாச்சு.", "डॉल्बी एटमॉस चालू कर दिया।")
                } else {
                    reply("Dolby Atmos turned off.", "டால்பி அட்மோஸ் ஆஃப் பண்ணியாச்சு.", "डॉल्बी एटमॉस बंद कर दिया।")
                }
            }
            is VoiceCommand.SwitchMediaMode -> {
                AppSettings.setPreferMusicOnly(!command.preferVideo)
                if (command.preferVideo) {
                    val current = currentSongProvider()
                    if (current != null && activeController != null) {
                        val match = withContext(Dispatchers.IO) {
                            YtMusicRepository.search("${current.title} ${current.artist}", SearchFilter.VIDEOS)
                                .getOrNull().orEmpty()
                                .mapNotNull { row ->
                                    when (row) {
                                        is SearchResult.TopTrack -> row.song
                                        is SearchResult.Track -> row.song
                                        is SearchResult.Browse -> null
                                    }
                                }
                                .firstOrNull()
                        }
                        if (match != null) activeController.playSongs(listOf(match), 0)
                    }
                    reply("Switched to video mode.", "வீடியோ மோடுக்கு மாத்தினேன்.", "वीडियो मोड चालू किया।")
                } else {
                    activeController?.upgradeQuality()
                    reply("Switched to studio audio mode.", "ஆடியோ மோடுக்கு மாத்தினேன்.", "ऑडियो मोड चालू किया।")
                }
            }
            is VoiceCommand.OpenScreen -> {
                openScreen(command.target)
                val screenName = command.target.name.lowercase(Locale.ROOT)
                    .replaceFirstChar { it.uppercase() }
                reply("Opening $screenName.", "$screenName திறக்கிறேன்.", "$screenName खोल रहा हूँ।")
            }
            is VoiceCommand.ChangeAppearance -> {
                if (command.reset) {
                    AppSettings.setAppBackgroundStyle(AppBackgroundStyle.ADAPTIVE)
                    AppSettings.setAppFont(AppFont.DEFAULT)
                    AppSettings.setBackgroundDimPercent(35)
                    return reply("Reset theme and font to Kinaavi default.", "தீம் மற்றும் எழுத்துரு இயல்புநிலைக்கு மாற்றப்பட்டது.", "थीम और फ़ॉन्ट डिफ़ॉल्ट पर रीसेट हो गए।")
                }
                val changes = mutableListOf<String>()
                command.backgroundStyleName?.let { name ->
                    runCatching { AppBackgroundStyle.valueOf(name) }.getOrNull()?.let { style ->
                        AppSettings.setAppBackgroundStyle(style)
                        changes += style.label
                    }
                }
                command.fontName?.let { name ->
                    val parsedFont = runCatching { AppFont.valueOf(name) }.getOrNull()
                    if (parsedFont != null) {
                        AppSettings.setAppFont(parsedFont)
                        changes += parsedFont.name.replace('_', ' ').lowercase(Locale.ROOT)
                            .replaceFirstChar { it.uppercase() }
                    }
                }
                command.dimPercent?.let { pct ->
                    AppSettings.setBackgroundDimPercent(pct)
                    changes += "$pct% dim"
                }
                val summary = changes.joinToString(" & ").ifBlank { "Appearance" }
                reply("Updated $summary.", "$summary மாற்றியாச்சு.", "$summary अपडेट हो गया।")
            }
            VoiceCommand.WhatsPlaying -> {
                val s = currentSongProvider()
                if (s == null) {
                    reply("Nothing is playing right now.", "இப்போது எந்த பாட்டும் ஓடவில்லை.", "अभी कोई गाना नहीं चल रहा है।")
                } else {
                    reply(
                        "This is ${s.title} by ${s.artist}.",
                        "இப்போது ஓடுவது ${s.artist} பாடிய ${s.title}.",
                        "अभी ${s.artist} का गाना ${s.title} चल रहा है।",
                    )
                }
            }
            is VoiceCommand.PlayMood -> {
                val aiLang = AppSettings.aiLanguage.value
                val lastMoodLang = AppSettings.preferredMoodLanguage.value
                val resolvedLang = command.languageCode
                    ?: aiLang.takeIf { it == "ta" || it == "ta-en" || it == "hi" || it == "en" }
                    ?: lastMoodLang.takeIf { it.isNotBlank() }
                    ?: "ta"
                val moodLabel = command.mood.name.lowercase(Locale.ROOT).replace('_', ' ')
                    .replaceFirstChar { it.uppercase() }
                val langLabel = DEFAULT_MOOD_LANGUAGE_OPTIONS
                    .firstOrNull { it.code == resolvedLang }?.label ?: "Regional"
                playMoodWithLanguage(command.mood, moodLabel, resolvedLang)
                reply(
                    "Playing top $langLabel $moodLabel songs.",
                    "சிறந்த $langLabel $moodLabel பாட்டுகளை போடுகிறேன்.",
                    "टॉप $langLabel $moodLabel गाने चला रहा हूँ।",
                )
            }
            is VoiceCommand.PlayPodcast -> {
                val c = activeController ?: return reply(
                    "Player is starting, please wait a second.",
                    "பிளேயர் தயாராகிறது, ஒரு நொடி பொறுங்கள்.",
                    "प्लेयर शुरू हो रहा है, एक सेकंड रुकें।",
                )
                val hits = withContext(Dispatchers.IO) {
                    com.music.kinaavi.data.radio.PodcastClient.searchPodcasts(command.query)
                }
                val firstEpisode = withContext(Dispatchers.IO) {
                    val directEp = hits.firstOrNull { !it.videoId.isNullOrBlank() && !com.music.kinaavi.data.radio.PodcastClient.isSpotifyWebEpisodeId(it.videoId) }
                    if (directEp != null) {
                        listOf(
                            Song(
                                videoId = directEp.videoId!!,
                                title = directEp.title,
                                artist = directEp.subtitle,
                                thumbnailUrl = directEp.thumbnailUrl,
                            ),
                        )
                    } else {
                        val showBrowse = hits.firstOrNull { !it.browseId.isNullOrBlank() }?.browseId
                        if (showBrowse != null) {
                            com.music.kinaavi.data.radio.PodcastClient.episodesForShow(showBrowse)
                                .filterNot { com.music.kinaavi.data.radio.PodcastClient.isSpotifyWebEpisodeId(it.videoId) }
                        } else emptyList()
                    }
                }
                if (firstEpisode.isEmpty()) {
                    return reply(
                        "Couldn't find a playable podcast episode for ${command.query}.",
                        "${command.query} பாட்காஸ்ட் கிடைக்கவில்லை.",
                        "${command.query} पॉडकास्ट नहीं मिला।",
                    )
                }
                c.playSongs(firstEpisode.take(20), 0)
                val first = firstEpisode.first()
                reply(
                    "Playing podcast ${first.title}.",
                    "${first.title} பாட்காஸ்ட் போடுகிறேன்.",
                    "${first.title} पॉडकास्ट चला रहा हूँ।",
                )
            }
            is VoiceCommand.PlayRadioStation -> {
                val c = activeController ?: return reply(
                    "Player is starting, please wait a second.",
                    "பிளேயர் தயாராகிறது, ஒரு நொடி பொறுங்கள்.",
                    "प्लेयर शुरू हो रहा है, एक सेकंड रुकें।",
                )
                val stations = withContext(Dispatchers.IO) {
                    com.music.kinaavi.data.radio.RadioBrowserClient.searchStations(command.query, limit = 10)
                }
                val song = stations.firstOrNull { !it.videoId.isNullOrBlank() }?.let { item ->
                    Song(
                        videoId = item.videoId!!,
                        title = item.title,
                        artist = item.subtitle,
                        thumbnailUrl = item.thumbnailUrl,
                        sourceQuality = "LIVE FM",
                    )
                } ?: return reply(
                    "No FM radio station found for ${command.query}.",
                    "${command.query} ரேடியோ கிடைக்கவில்லை.",
                    "${command.query} रेडियो स्टेशन नहीं मिला।",
                )
                c.playSongs(listOf(song), 0)
                reply(
                    "Tuning live radio ${song.title}.",
                    "${song.title} லைவ் ரேடியோ போடுகிறேன்.",
                    "${song.title} लाइव रेडियो चला रहा हूँ।",
                )
            }
            is VoiceCommand.PlayTvChannel -> {
                val c = activeController ?: return reply(
                    "Player is starting, please wait a second.",
                    "பிளேயர் தயாராகிறது, ஒரு நொடி பொறுங்கள்.",
                    "प्लेयर शुरू हो रहा है, एक सेकंड रुकें।",
                )
                val channels = withContext(Dispatchers.IO) {
                    com.music.kinaavi.data.radio.IptvClient.searchIptv(command.query)
                }
                val ch = channels.firstOrNull { !it.videoId.isNullOrBlank() }?.let { item ->
                    Song(
                        videoId = item.videoId!!,
                        title = item.title,
                        artist = item.subtitle,
                        thumbnailUrl = item.thumbnailUrl,
                        isVideo = true,
                        sourceQuality = "LIVE TV",
                    )
                } ?: return reply(
                    "No Live TV channel found for ${command.query}.",
                    "${command.query} டிவி சேனல் கிடைக்கவில்லை.",
                    "${command.query} टीवी चैनल नहीं मिला।",
                )
                c.playSongs(listOf(ch), 0)
                reply(
                    "Playing Live TV ${ch.title}.",
                    "${ch.title} லைவ் டிவி போடுகிறேன்.",
                    "${ch.title} लाइव टीवी चला रहा हूँ।",
                )
            }
            is VoiceCommand.SetPlaybackSpeed -> {
                val c = activeController ?: return reply(
                    "No active track.",
                    "இப்போது எதுவும் ஓடவில்லை.",
                    "अभी कुछ नहीं चल रहा।",
                )
                c.setPlaybackSpeed(command.speed)
                reply(
                    "Playback speed set to ${command.speed}x.",
                    "வேகம் ${command.speed}x வைத்தாச்சு.",
                    "स्पीड ${command.speed}x सेट की गई।",
                )
            }
            is VoiceCommand.PlayQuery -> handlePlayQuery(activeController, command)
            is VoiceCommand.Unknown -> reply(
                "I heard \"${command.rawText}\", but I'm not sure what to run. Say a song name, mood like Relax Tamil, Pause, or Next.",
                "\"${command.rawText}\" கேட்டது, ஆனால் புரியவில்லை. பாட்டு பெயர் அல்லது மூட் சொல்லுங்க.",
                "मैंने \"${command.rawText}\" सुना, लेकिन कमांड समझ नहीं आया। कोई गाना या मूड बोलें।",
            )
        }
    }

    private fun handleVolume(action: VolumeAction): String {
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        return when (action) {
            VolumeAction.Up -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                reply("Turning volume up.", "சத்தம் அதிகரிக்கிறேன்.", "आवाज़ बढ़ा रहा हूँ।")
            }
            VolumeAction.Down -> {
                am.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_LOWER, AudioManager.FLAG_SHOW_UI)
                reply("Lowering volume.", "சத்தம் குறைக்கிறேன்.", "आवाज़ कम कर रहा हूँ।")
            }
            VolumeAction.Mute -> {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, AudioManager.FLAG_SHOW_UI)
                reply("Muted media volume.", "சத்தம் மியூட் செய்தாச்சு.", "आवाज़ म्यूट कर दी।")
            }
            VolumeAction.Max -> {
                am.setStreamVolume(AudioManager.STREAM_MUSIC, maxVol, AudioManager.FLAG_SHOW_UI)
                reply("Volume set to maximum.", "முழு சத்தம் வைத்தாச்சு.", "आवाज़ पूरी कर दी।")
            }
            is VolumeAction.SetPercent -> {
                val target = ((action.percent / 100f) * maxVol).toInt().coerceIn(0, maxVol)
                if (target != curVol) {
                    am.setStreamVolume(AudioManager.STREAM_MUSIC, target, AudioManager.FLAG_SHOW_UI)
                }
                reply(
                    "Volume set to ${action.percent} percent.",
                    "சத்தம் ${action.percent} சதவீதம் வைத்தாச்சு.",
                    "वॉल्यूम ${action.percent} प्रतिशत पर सेट किया।",
                )
            }
        }
    }

    private suspend fun handlePlayQuery(
        activeController: MediaController?,
        command: VoiceCommand.PlayQuery,
    ): String {
        val c = activeController ?: return reply(
            "Music player is still starting. Please try again in a second.",
            "பிளேயர் தயாராகிறது, ஒரு நொடி கழித்து சொல்லுங்க.",
            "प्लेयर तैयार हो रहा है, कृपया फिर बोलें।",
        )
        val langName = command.languageCode?.let { code ->
            RegionalLanguageFilter.languageSearchName(code).ifBlank { if (code == "en") "English" else "" }
        }?.takeIf { it.isNotBlank() }
        val searchQuery = if (langName != null && !command.query.contains(langName, ignoreCase = true)) {
            "${command.query} $langName"
        } else {
            command.query
        }
        val filter = if (command.isVideo) SearchFilter.VIDEOS else SearchFilter.SONGS
        val songs = withContext(Dispatchers.IO) {
            val primary = YtMusicRepository.search(searchQuery, filter).getOrNull().orEmpty()
                .mapNotNull { row ->
                    when (row) {
                        is SearchResult.TopTrack -> row.song
                        is SearchResult.Track -> row.song
                        is SearchResult.Browse -> null
                    }
                }
            val fallback = if (primary.isEmpty()) {
                YtMusicRepository.search(searchQuery, SearchFilter.ALL).getOrNull().orEmpty()
                    .mapNotNull { row ->
                        when (row) {
                            is SearchResult.TopTrack -> row.song
                            is SearchResult.Track -> row.song
                            is SearchResult.Browse -> null
                        }
                    }
            } else {
                primary
            }
            if (command.languageCode != null && command.languageCode != "ta-en") {
                RegionalLanguageFilter.filterAndRankCandidates(
                    candidates = fallback,
                    targetLanguage = command.languageCode,
                    trustedArtists = emptySet(),
                )
            } else {
                fallback
            }
        }
        val topMatch = songs.firstOrNull() ?: return reply(
            "I couldn't find ${command.query}. Check your internet connection or try a clearer song name.",
            "${command.query} கிடைக்கவில்லை. இணையத்தை சரிபார்த்து மீண்டும் சொல்லுங்க.",
            "${command.query} नहीं मिला। कृपया इंटरनेट जांचें या स्पष्ट नाम बोलें।",
        )
        c.playSongs(songs.take(25), 0)
        if (songs.size < 4 && !command.isVideo) {
            startRadio(topMatch)
        }
        return reply(
            "Playing ${topMatch.title} by ${topMatch.artist}.",
            "${topMatch.artist} பாடிய ${topMatch.title} போடுகிறேன்.",
            "${topMatch.artist} का ${topMatch.title} चला रहा हूँ।",
        )
    }
}
