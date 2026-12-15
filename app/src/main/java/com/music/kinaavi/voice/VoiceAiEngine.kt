package com.music.kinaavi.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.core.content.ContextCompat
import com.music.kinaavi.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

enum class VoicePhase {
    IDLE,
    GREETING_SPEAKING,
    LISTENING,
    PROCESSING,
    SPEAKING,
    ERROR,
}

enum class VoiceErrorAction {
    GRANT_MIC_PERMISSION,
    INSTALL_TTS_DATA,
    OPEN_BATTERY_SETTINGS,
    OPEN_APP_SETTINGS,
}

data class AiVoicePreset(
    val id: String,
    val label: String,
    val pitch: Float,
    val rate: Float,
    val isFemale: Boolean = false,
)

data class AiTtsVoiceInfo(
    val name: String,
    val localeTag: String,
    val displayLabel: String,
    val isNetwork: Boolean,
)

data class VoiceUiState(
    val sheetVisible: Boolean = false,
    val phase: VoicePhase = VoicePhase.IDLE,
    val partialTranscript: String = "",
    val finalTranscript: String = "",
    val assistantMessage: String = "",
    val errorTitle: String? = null,
    val errorDetail: String? = null,
    val errorAction: VoiceErrorAction? = null,
    val rmsDb: Float = 0f,
    val wakeServiceRunning: Boolean = false,
)

interface VoiceCommandExecutor {
    suspend fun executeVoiceCommand(command: VoiceCommand): String
}

/**
 * Central coordinator for Kinaavi's built-in multilingual Voice AI assistant:
 * - Natural TTS responses with selectable voice personalities & languages (Tamil, Tamil+English, Hindi, English)
 * - Accurate STT capture via Android [SpeechRecognizer] with user-friendly error diagnostics
 * - Seamless handoff from background wake ([VoiceWakeService]) and interactive mic button
 */
object VoiceAiEngine : TextToSpeech.OnInitListener {

    val VOICE_PRESETS: List<AiVoicePreset> = listOf(
        AiVoicePreset("aria_warm", "Aria · Warm Natural", pitch = 1.06f, rate = 0.98f, isFemale = true),
        AiVoicePreset("kavi_clear", "Kavi · Regional Crisp", pitch = 1.02f, rate = 1.00f),
        AiVoicePreset("dev_deep", "Dev · Deep Studio", pitch = 0.80f, rate = 0.94f),
        AiVoicePreset("meera_calm", "Meera · Velvet Calm", pitch = 0.94f, rate = 0.88f, isFemale = true),
        AiVoicePreset("leo_bright", "Surya · Natural Male", pitch = 0.92f, rate = 1.02f),
        AiVoicePreset("nora_airy", "Nora · Soft Lyricist", pitch = 1.14f, rate = 0.92f, isFemale = true),
        AiVoicePreset("arjun_crisp", "Arjun · Confident", pitch = 0.86f, rate = 1.02f),
        AiVoicePreset("nova_studio", "Nova · Studio Neutral", pitch = 1.00f, rate = 1.00f, isFemale = true),
    )

    fun femalePresets(): List<AiVoicePreset> = VOICE_PRESETS.filter { it.isFemale }

    fun malePresets(): List<AiVoicePreset> = VOICE_PRESETS.filter { !it.isFemale }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _uiState = MutableStateFlow(VoiceUiState())
    val uiState: StateFlow<VoiceUiState> = _uiState.asStateFlow()

    private val _availableVoices = MutableStateFlow<List<AiTtsVoiceInfo>>(emptyList())
    val availableVoices: StateFlow<List<AiTtsVoiceInfo>> = _availableVoices.asStateFlow()

    private var appContext: Context? = null
    private var tts: TextToSpeech? = null
    private var ttsReady = false
    private var activeRecognizer: SpeechRecognizer? = null
    private var audioFocusRequest: AudioFocusRequest? = null
    private var commandExecutor: VoiceCommandExecutor? = null
    private var pendingAfterInitSpeech: Pair<String, (() -> Unit)?>? = null
    private val utteranceCallbacks = mutableMapOf<String, () -> Unit>()

    fun initialize(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        if (tts == null) {
            tts = TextToSpeech(ctx, this)
        }
    }

    fun attachExecutor(executor: VoiceCommandExecutor?) {
        commandExecutor = executor
    }

    fun hasMicPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    fun isBatteryOptimizationIgnored(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun setWakeServiceRunning(running: Boolean) {
        _uiState.value = _uiState.value.copy(wakeServiceRunning = running)
    }

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) {
            ttsReady = false
            return
        }
        ttsReady = true
        tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) {
                val cb = utteranceId?.let { utteranceCallbacks.remove(it) }
                if (cb != null) mainHandler.post { cb() }
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                val cb = utteranceId?.let { utteranceCallbacks.remove(it) }
                if (cb != null) mainHandler.post { cb() }
            }

            override fun onError(utteranceId: String?, errorCode: Int) {
                val cb = utteranceId?.let { utteranceCallbacks.remove(it) }
                if (cb != null) mainHandler.post { cb() }
            }
        })
        refreshVoices()
        pendingAfterInitSpeech?.let { (text, cb) ->
            pendingAfterInitSpeech = null
            speakInternal(text, onDone = cb)
        }
    }

    fun refreshVoices() {
        val engine = tts ?: return
        if (!ttsReady) return
        val voices = runCatching { engine.voices.orEmpty() }.getOrDefault(emptySet())
        // Surface up to 8 genuinely curated, deduplicated voices across languages instead of 50+ noisy TTS model IDs.
        val mapped = voices
            .filter { v ->
                val lang = v.locale?.language?.lowercase(Locale.ROOT).orEmpty()
                lang in SUPPORTED_TTS_LANGS &&
                    !v.features.contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
            }
            .sortedWith(
                compareBy<Voice>(
                    {
                        when (it.locale?.language?.lowercase(Locale.ROOT)) {
                            "ta" -> 0
                            "en" -> 1
                            "hi" -> 2
                            else -> 3
                        }
                    },
                    { it.isNetworkConnectionRequired },
                    { it.name },
                ),
            )
            .distinctBy { "${it.locale?.toLanguageTag()}_${it.isNetworkConnectionRequired}" }
            .take(8)
            .mapIndexed { idx, voice ->
                val locTag = voice.locale?.toLanguageTag().orEmpty()
                val langName = voice.locale?.displayLanguage?.takeIf { it.isNotBlank() } ?: locTag
                val qualityTag = if (voice.isNetworkConnectionRequired) "HD" else "On-device"
                AiTtsVoiceInfo(
                    name = voice.name,
                    localeTag = locTag,
                    displayLabel = "${CURATED_SYSTEM_ALIASES[idx % CURATED_SYSTEM_ALIASES.size]} · $langName ($qualityTag)",
                    isNetwork = voice.isNetworkConnectionRequired,
                )
            }
        _availableVoices.value = mapped
    }

    fun startInteractiveSession(
        context: Context,
        greetFirst: Boolean,
        fromWakeWord: Boolean = false,
    ) {
        val appCtx = context.applicationContext
        initialize(appCtx)
        if (!AppSettings.aiEnabled.value) {
            _uiState.value = _uiState.value.copy(
                sheetVisible = true,
                phase = VoicePhase.ERROR,
                errorTitle = "Voice AI is disabled",
                errorDetail = "Turn on Built-in Voice AI in Settings to use voice commands.",
                errorAction = null,
            )
            return
        }
        if (!hasMicPermission(appCtx)) {
            val detail = "Microphone permission is required so Kinaavi can hear your voice commands."
            _uiState.value = _uiState.value.copy(
                sheetVisible = true,
                phase = VoicePhase.ERROR,
                errorTitle = "Microphone permission needed",
                errorDetail = detail,
                errorAction = VoiceErrorAction.GRANT_MIC_PERMISSION,
            )
            speakStatusOnly("Please allow microphone access so I can listen to your commands.")
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(appCtx)) {
            _uiState.value = _uiState.value.copy(
                sheetVisible = true,
                phase = VoicePhase.ERROR,
                errorTitle = "Speech recognizer unavailable",
                errorDetail = "Install or enable Google Speech Services / Google app on your phone so offline and multilingual voice recognition can run.",
                errorAction = VoiceErrorAction.OPEN_APP_SETTINGS,
            )
            return
        }

        mainHandler.post {
            stopRecognizerLocked()
            VoiceWakeService.pauseTemporarily()
            requestAudioDuck(appCtx)
            if (greetFirst) {
                val greeting = buildGreetingMessage(fromWakeWord = fromWakeWord)
                _uiState.value = _uiState.value.copy(
                    sheetVisible = true,
                    phase = VoicePhase.GREETING_SPEAKING,
                    partialTranscript = "",
                    finalTranscript = "",
                    assistantMessage = greeting,
                    errorTitle = null,
                    errorDetail = null,
                    errorAction = null,
                )
                speakInternal(greeting) {
                    if (_uiState.value.sheetVisible) {
                        beginListeningLocked(appCtx)
                    } else {
                        finishSessionCleanup(appCtx)
                    }
                }
            } else {
                _uiState.value = _uiState.value.copy(
                    sheetVisible = true,
                    phase = VoicePhase.LISTENING,
                    partialTranscript = "",
                    finalTranscript = "",
                    assistantMessage = "",
                    errorTitle = null,
                    errorDetail = null,
                    errorAction = null,
                )
                beginListeningLocked(appCtx)
            }
        }
    }

    fun submitTextOrWakeCommand(context: Context, rawUtterance: String, alreadyStrippedWake: Boolean = false) {
        val appCtx = context.applicationContext
        initialize(appCtx)
        mainHandler.post {
            stopRecognizerLocked()
            VoiceWakeService.pauseTemporarily()
            requestAudioDuck(appCtx)
            val cleaned = if (alreadyStrippedWake) {
                rawUtterance.trim()
            } else {
                val extracted = VoiceCommandParser.extractAfterWakeWord(
                    rawUtterance,
                    AppSettings.aiAssistantName.value,
                )
                if (extracted != null && extracted.commandAfterWake.isBlank()) {
                    startInteractiveSession(appCtx, greetFirst = true, fromWakeWord = true)
                    return@post
                }
                extracted?.commandAfterWake ?: rawUtterance.trim()
            }
            processTranscript(appCtx, cleaned)
        }
    }

    fun previewVoice(
        context: Context,
        languageCode: String,
        voiceName: String,
        presetId: String,
        assistantName: String,
        userName: String,
    ) {
        initialize(context)
        mainHandler.post {
            val cleanUser = userName.trim().ifBlank { "friend" }
            val cleanAi = assistantName.trim().ifBlank { "Kinaavi" }
            val line = when (languageCode) {
                "ta" -> "வணக்கம் $cleanUser! நான் $cleanAi. எந்த தமிழ் பாட்டு போடட்டும்?"
                "hi" -> "नमस्ते $cleanUser! मैं $cleanAi हूँ। कौन सा गाना चलाऊँ?"
                "ta-en" -> "வணக்கம் $cleanUser! நான் $cleanAi. சொல்லுங்க, என்ன பாடல் போடணும்?"
                else -> "Hi $cleanUser! I'm $cleanAi, ready to play your favorite songs and moods anytime."
            }
            applyTtsSettings(languageCode, voiceName, presetId)
            speakInternal(line, overrideLanguage = languageCode, overrideVoice = voiceName, overridePreset = presetId)
        }
    }

    fun dismissSheet() {
        val ctx = appContext
        mainHandler.post {
            stopRecognizerLocked()
            tts?.stop()
            utteranceCallbacks.clear()
            _uiState.value = _uiState.value.copy(
                sheetVisible = false,
                phase = VoicePhase.IDLE,
                partialTranscript = "",
                rmsDb = 0f,
                errorTitle = null,
                errorDetail = null,
                errorAction = null,
            )
            if (ctx != null) {
                abandonAudioDuck(ctx)
                VoiceWakeService.resumeIfEnabled(ctx)
            }
        }
    }

    fun handleErrorAction(context: Context, action: VoiceErrorAction) {
        when (action) {
            VoiceErrorAction.INSTALL_TTS_DATA -> {
                val intent = Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            }
            VoiceErrorAction.OPEN_BATTERY_SETTINGS -> {
                val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                runCatching { context.startActivity(intent) }
            }
            VoiceErrorAction.OPEN_APP_SETTINGS -> {
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.fromParts("package", context.packageName, null),
                ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
                runCatching { context.startActivity(intent) }
            }
            VoiceErrorAction.GRANT_MIC_PERMISSION -> {
                // Handled directly by Activity permission launcher when tapped from UI.
            }
        }
    }

    private fun beginListeningLocked(ctx: Context) {
        stopRecognizerLocked()
        val recognizer = SpeechRecognizer.createSpeechRecognizer(ctx)
        activeRecognizer = recognizer
        _uiState.value = _uiState.value.copy(
            phase = VoicePhase.LISTENING,
            partialTranscript = "",
            errorTitle = null,
            errorDetail = null,
            errorAction = null,
        )

        recognizer.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                _uiState.value = _uiState.value.copy(rmsDb = rmsdB.coerceIn(0f, 12f))
            }

            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (activeRecognizer !== recognizer) return
                stopRecognizerLocked()
                val (title, detail, action, spokenError) = describeSpeechError(error)
                _uiState.value = _uiState.value.copy(
                    sheetVisible = true,
                    phase = VoicePhase.ERROR,
                    errorTitle = title,
                    errorDetail = detail,
                    errorAction = action,
                    rmsDb = 0f,
                )
                speakInternal(spokenError) {
                    abandonAudioDuck(ctx)
                    VoiceWakeService.resumeIfEnabled(ctx)
                }
            }

            override fun onResults(results: Bundle?) {
                if (activeRecognizer !== recognizer) return
                stopRecognizerLocked()
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val raw = matches.firstOrNull()?.trim().orEmpty()
                if (raw.isBlank()) {
                    _uiState.value = _uiState.value.copy(
                        phase = VoicePhase.ERROR,
                        errorTitle = "Didn't catch that",
                        errorDetail = "Speak a song name, mood (like Relax Tamil), or command (like Pause or Next).",
                        errorAction = null,
                    )
                    speakInternal(noMatchPrompt()) {
                        abandonAudioDuck(ctx)
                        VoiceWakeService.resumeIfEnabled(ctx)
                    }
                    return
                }
                val wakeCheck = VoiceCommandParser.extractAfterWakeWord(raw, AppSettings.aiAssistantName.value)
                val finalUtterance = wakeCheck?.commandAfterWake ?: raw
                processTranscript(ctx, finalUtterance)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (partial.isNotBlank()) {
                    _uiState.value = _uiState.value.copy(partialTranscript = partial)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, sttLocaleFor(AppSettings.aiLanguage.value))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1400L)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1100L)
        }
        runCatching { recognizer.startListening(intent) }.onFailure { err ->
            stopRecognizerLocked()
            _uiState.value = _uiState.value.copy(
                phase = VoicePhase.ERROR,
                errorTitle = "Couldn't start microphone",
                errorDetail = err.message ?: "Speech recognition failed to start on this device.",
                errorAction = VoiceErrorAction.OPEN_APP_SETTINGS,
            )
            abandonAudioDuck(ctx)
        }
    }

    private fun processTranscript(ctx: Context, utterance: String) {
        if (utterance.isBlank()) {
            startInteractiveSession(ctx, greetFirst = true, fromWakeWord = true)
            return
        }
        _uiState.value = _uiState.value.copy(
            sheetVisible = true,
            phase = VoicePhase.PROCESSING,
            finalTranscript = utterance,
            partialTranscript = utterance,
            rmsDb = 0f,
        )
        val cmd = VoiceCommandParser.parse(utterance)
        if (cmd is VoiceCommand.CancelAssistant) {
            speakInternal(cancelReply()) { dismissSheet() }
            return
        }
        val executor = commandExecutor
        if (executor == null) {
            _uiState.value = _uiState.value.copy(
                phase = VoicePhase.ERROR,
                errorTitle = "Player is not active yet",
                errorDetail = "Open Kinaavi once so the audio player is ready, then try your voice command again.",
                errorAction = null,
            )
            speakInternal("Please open Kinaavi once so I can connect to the music player.") {
                abandonAudioDuck(ctx)
            }
            return
        }

        scope.launch {
            val reply = runCatching { executor.executeVoiceCommand(cmd) }.getOrElse { err ->
                val msg = err.message?.takeIf { it.isNotBlank() } ?: "Command failed due to a playback or network error."
                _uiState.value = _uiState.value.copy(
                    phase = VoicePhase.ERROR,
                    errorTitle = "Couldn't complete command",
                    errorDetail = msg,
                )
                msg
            }
            val missingTtsPack = isPreferredTtsPackMissing()
            _uiState.value = _uiState.value.copy(
                phase = VoicePhase.SPEAKING,
                assistantMessage = reply,
                errorTitle = if (missingTtsPack) "Voice language pack not installed" else null,
                errorDetail = if (missingTtsPack) {
                    "Install Google Text-to-Speech data for fluent Tamil / Hindi voice pronunciation."
                } else null,
                errorAction = if (missingTtsPack) VoiceErrorAction.INSTALL_TTS_DATA else null,
            )
            speakInternal(reply) {
                mainHandler.postDelayed({
                    if (_uiState.value.phase == VoicePhase.SPEAKING) {
                        dismissSheet()
                    } else {
                        finishSessionCleanup(ctx)
                    }
                }, 450L)
            }
        }
    }

    private fun stopRecognizerLocked() {
        runCatching {
            activeRecognizer?.cancel()
            activeRecognizer?.destroy()
        }
        activeRecognizer = null
    }

    private fun finishSessionCleanup(ctx: Context) {
        abandonAudioDuck(ctx)
        VoiceWakeService.resumeIfEnabled(ctx)
    }

    private fun requestAudioDuck(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (audioFocusRequest == null) {
                val attrs = AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
                audioFocusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                    .setAudioAttributes(attrs)
                    .setAcceptsDelayedFocusGain(false)
                    .build()
            }
            audioFocusRequest?.let { am.requestAudioFocus(it) }
        } else {
            @Suppress("DEPRECATION")
            am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        }
    }

    private fun abandonAudioDuck(ctx: Context) {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            audioFocusRequest?.let { am.abandonAudioFocusRequest(it) }
        } else {
            @Suppress("DEPRECATION")
            am.abandonAudioFocus(null)
        }
    }

    private fun speakStatusOnly(text: String) {
        speakInternal(text, onDone = null)
    }

    private fun speakInternal(
        text: String,
        overrideLanguage: String? = null,
        overrideVoice: String? = null,
        overridePreset: String? = null,
        onDone: (() -> Unit)? = null,
    ) {
        val engine = tts
        if (engine == null || !ttsReady) {
            pendingAfterInitSpeech = text to onDone
            return
        }
        applyTtsSettings(
            overrideLanguage ?: AppSettings.aiLanguage.value,
            overrideVoice ?: AppSettings.aiVoiceName.value,
            overridePreset ?: AppSettings.aiVoicePreset.value,
        )
        val utteranceId = UUID.randomUUID().toString()
        if (onDone != null) {
            utteranceCallbacks[utteranceId] = onDone
        }
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        val res = engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, utteranceId)
        if (res != TextToSpeech.SUCCESS && onDone != null) {
            utteranceCallbacks.remove(utteranceId)
            mainHandler.post { onDone() }
        }
    }

    private fun applyTtsSettings(languageCode: String, voiceName: String, presetId: String) {
        val engine = tts ?: return
        if (!ttsReady) return
        val preset = VOICE_PRESETS.firstOrNull { it.id == presetId } ?: VOICE_PRESETS.first()
        engine.setPitch(preset.pitch)
        engine.setSpeechRate(preset.rate)

        if (voiceName.isNotBlank()) {
            val picked = runCatching { engine.voices?.firstOrNull { it.name == voiceName } }.getOrNull()
            if (picked != null) {
                engine.voice = picked
                return
            }
        }
        val desiredLocale = ttsLocaleFor(languageCode)
        val avail = engine.isLanguageAvailable(desiredLocale)
        if (avail >= TextToSpeech.LANG_AVAILABLE) {
            engine.language = desiredLocale
        } else {
            val indianEnglish = Locale("en", "IN")
            if (engine.isLanguageAvailable(indianEnglish) >= TextToSpeech.LANG_AVAILABLE) {
                engine.language = indianEnglish
            } else {
                engine.language = Locale.US
            }
        }
    }

    private fun isPreferredTtsPackMissing(): Boolean {
        val engine = tts ?: return false
        if (!ttsReady) return false
        val code = AppSettings.aiLanguage.value
        if (code != "ta" && code != "hi") return false
        return engine.isLanguageAvailable(ttsLocaleFor(code)) < TextToSpeech.LANG_AVAILABLE
    }

    private val SUPPORTED_TTS_LANGS = setOf(
        "ta", "en", "hi", "te", "ml", "kn", "pa", "bn", "mr", "es", "fr", "de", "ja", "ko", "ar",
    )

    private val CURATED_SYSTEM_ALIASES = listOf(
        "Voice 1", "Voice 2", "Voice 3", "Voice 4", "Voice 5", "Voice 6", "Voice 7", "Voice 8",
    )

    private val TTS_LOCALE_MAP = mapOf(
        "ta" to Locale("ta", "IN"),
        "hi" to Locale("hi", "IN"),
        "te" to Locale("te", "IN"),
        "ml" to Locale("ml", "IN"),
        "kn" to Locale("kn", "IN"),
        "pa" to Locale("pa", "IN"),
        "bn" to Locale("bn", "IN"),
        "mr" to Locale("mr", "IN"),
        "ta-en" to Locale("en", "IN"),
        "en" to Locale("en", "IN"),
        "es" to Locale("es", "ES"),
        "fr" to Locale("fr", "FR"),
        "de" to Locale("de", "DE"),
        "ja" to Locale("ja", "JP"),
        "ko" to Locale("ko", "KR"),
        "ar" to Locale("ar", "SA"),
        "tcy" to Locale("tcy", "IN"),
        "tod" to Locale("ta", "IN"),
    )

    private val STT_LOCALE_MAP = mapOf(
        "ta" to "ta-IN",
        "hi" to "hi-IN",
        "te" to "te-IN",
        "ml" to "ml-IN",
        "kn" to "kn-IN",
        "pa" to "pa-IN",
        "bn" to "bn-IN",
        "mr" to "mr-IN",
        "ta-en" to "en-IN",
        "auto" to "en-IN",
        "en" to "en-US",
        "es" to "es-ES",
        "fr" to "fr-FR",
        "de" to "de-DE",
        "ja" to "ja-JP",
        "ko" to "ko-KR",
        "ar" to "ar-SA",
        "tcy" to "tcy-IN",
        "tod" to "ta-IN",
    )

    private fun ttsLocaleFor(code: String): Locale = TTS_LOCALE_MAP[code] ?: Locale.getDefault()

    private fun sttLocaleFor(code: String): String =
        STT_LOCALE_MAP[code] ?: Locale.getDefault().toLanguageTag()

    private fun buildGreetingMessage(fromWakeWord: Boolean): String {
        val name = AppSettings.aiUserName.value.trim().ifBlank { "there" }
        val ai = AppSettings.aiAssistantName.value.trim().ifBlank { "Kinaavi" }
        return when (AppSettings.aiLanguage.value) {
            "ta" -> if (fromWakeWord) {
                "வணக்கம் $name! நான் $ai. எந்த பாட்டு இல்ல எந்த மூட் போடட்டும்?"
            } else {
                "ஹாய் $name! என்ன பாட்டு போடட்டும்?"
            }
            "hi" -> "नमस्ते $name! बताइए, कौन सा गाना या मूड चलाऊँ?"
            "ta-en" -> "Hi $name! What song or mood would you like me to play?"
            else -> "Hi $name! What song or mood would you like to play?"
        }
    }

    private fun noMatchPrompt(): String = when (AppSettings.aiLanguage.value) {
        "ta" -> "மன்னிக்கவும் $userNameOrBlank, தெளிவா கேட்கல. மறுபடியும் சொல்லுங்க."
        "hi" -> "माफ़ कीजिए, समझ नहीं आया। फिर से बोलिए।"
        else -> "Sorry ${userNameOrBlank}, I didn't catch that. Tap try again to ask for a song or mood."
    }

    private fun cancelReply(): String = when (AppSettings.aiLanguage.value) {
        "ta" -> "சரி, எப்ப வேணாலும் கூப்பிடுங்க."
        "hi" -> "ठीक है, जब चाहें बुलाइए।"
        else -> "Okay, call me whenever you need me."
    }

    private val userNameOrBlank: String
        get() = AppSettings.aiUserName.value.trim()

    private data class SpeechErrorDesc(
        val title: String,
        val detail: String,
        val action: VoiceErrorAction?,
        val spoken: String,
    )

    private fun describeSpeechError(code: Int): SpeechErrorDesc = when (code) {
        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> SpeechErrorDesc(
            title = "Microphone permission required",
            detail = "Allow Microphone access in Android Permissions so Kinaavi can listen.",
            action = VoiceErrorAction.GRANT_MIC_PERMISSION,
            spoken = "Microphone permission is missing. Please allow mic access.",
        )
        SpeechRecognizer.ERROR_AUDIO -> SpeechErrorDesc(
            title = "Microphone is busy or blocked",
            detail = "Another app or call may be holding the microphone. Close it or check Android microphone privacy toggles.",
            action = VoiceErrorAction.OPEN_APP_SETTINGS,
            spoken = "The microphone seems busy right now.",
        )
        SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED,
        SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE -> SpeechErrorDesc(
            title = "Voice language pack missing",
            detail = "Download offline/online speech recognition data in Google Speech Services or switch Assistant language.",
            action = VoiceErrorAction.INSTALL_TTS_DATA,
            spoken = "This voice language pack is missing on your device.",
        )
        SpeechRecognizer.ERROR_NETWORK,
        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> SpeechErrorDesc(
            title = "Network connection needed",
            detail = "Connect to Wi-Fi or mobile data, or download the offline speech language pack in Android settings.",
            action = null,
            spoken = "Please check your internet connection for voice recognition.",
        )
        SpeechRecognizer.ERROR_NO_MATCH,
        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> SpeechErrorDesc(
            title = "No speech detected",
            detail = "Speak clearly close to the mic — try saying a song name, 'Play Relax Tamil', 'Pause', or 'Next song'.",
            action = null,
            spoken = "I couldn't hear a command clearly. Tap the mic to try again.",
        )
        else -> SpeechErrorDesc(
            title = "Voice engine error ($code)",
            detail = "Speech recognizer could not complete. Ensure Google app Speech Recognition is enabled and unrestricted.",
            action = VoiceErrorAction.OPEN_APP_SETTINGS,
            spoken = "Voice recognition ran into an error. Please try again.",
        )
    }
}
