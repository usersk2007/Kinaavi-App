package com.music.bitchord.voice

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.music.bitchord.MainActivity
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import java.util.Locale

/**
 * Background / lock-screen wake listener ("Hey Kinaavi" or user-chosen AI name).
 *
 * Runs as an explicit [FOREGROUND_SERVICE_MICROPHONE] foreground service while
 * the device is powered on and [AppSettings.aiBackgroundWake] is enabled.
 * Hardware limit note: when a phone is completely powered off, Android does not
 * run apps or listen to the microphone.
 */
class VoiceWakeService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var restartPending = false
    private var destroyed = false
    private var consecutiveFailures = 0

    override fun onCreate() {
        super.onCreate()
        instance = this
        createNotificationChannel()
        acquireWakeLock()
        VoiceAiEngine.initialize(this)
        VoiceAiEngine.setWakeServiceRunning(true)
        startInForeground()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                AppSettings.setAiBackgroundWake(false)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_LISTENING -> {
                stopWakeRecognizer()
                return START_STICKY
            }
            ACTION_RESUME_LISTENING -> {
                if (!temporarilyPaused && AppSettings.aiEnabled.value && AppSettings.aiBackgroundWake.value) {
                    scheduleNextListen(350L)
                }
                return START_STICKY
            }
            ACTION_ASK_NOW -> {
                stopWakeRecognizer()
                launchInteractiveUi(wakeWordHit = false)
                return START_STICKY
            }
        }
        startInForeground()
        if (!AppSettings.aiEnabled.value || !AppSettings.aiBackgroundWake.value || !VoiceAiEngine.hasMicPermission(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!temporarilyPaused) {
            scheduleNextListen(250L)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        destroyed = true
        if (instance === this) instance = null
        handler.removeCallbacksAndMessages(null)
        stopWakeRecognizer()
        releaseWakeLock()
        VoiceAiEngine.setWakeServiceRunning(false)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startInForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(): Notification {
        val assistant = AppSettings.aiAssistantName.value.ifBlank { "Kinaavi" }
        val openIntent = PendingIntent.getActivity(
            this,
            10,
            Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                putExtra(EXTRA_START_VOICE_AI, true)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            11,
            Intent(this, VoiceWakeService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_logo)
            .setContentTitle("Hey $assistant is listening")
            .setContentText("Say \"Hey $assistant\" or tap to give a voice command")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openIntent)
            .addAction(0, "Ask $assistant", openIntent)
            .addAction(0, "Pause Wake", stopIntent)
            .build()
    }

    private fun scheduleNextListen(delayMs: Long) {
        if (destroyed || temporarilyPaused || restartPending) return
        if (!AppSettings.aiEnabled.value || !AppSettings.aiBackgroundWake.value) return
        restartPending = true
        handler.postDelayed({
            restartPending = false
            if (!destroyed && !temporarilyPaused) {
                startWakeRecognizer()
            }
        }, delayMs)
    }

    private fun startWakeRecognizer() {
        if (destroyed || temporarilyPaused) return
        if (!VoiceAiEngine.hasMicPermission(this) || !SpeechRecognizer.isRecognitionAvailable(this)) {
            stopSelf()
            return
        }
        stopWakeRecognizer()
        val sr = SpeechRecognizer.createSpeechRecognizer(this)
        recognizer = sr
        sr.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() {}

            override fun onError(error: Int) {
                if (recognizer !== sr) return
                stopWakeRecognizer()
                if (error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS) {
                    AppSettings.setAiBackgroundWake(false)
                    stopSelf()
                    return
                }
                consecutiveFailures = (consecutiveFailures + 1).coerceAtMost(6)
                val backoff = when (error) {
                    SpeechRecognizer.ERROR_NO_MATCH,
                    SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> 600L
                    SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> 1500L
                    else -> 1200L + (consecutiveFailures * 400L)
                }
                scheduleNextListen(backoff)
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val best = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull().orEmpty()
                if (best.isBlank()) return
                val extracted = VoiceCommandParser.extractAfterWakeWord(best, AppSettings.aiAssistantName.value)
                if (extracted != null && extracted.commandAfterWake.isEmpty() && best.split(' ').size <= 3) {
                    // Immediate wake response when only "Hey Kinaavi" is heard.
                    consecutiveFailures = 0
                    stopWakeRecognizer()
                    launchInteractiveUi(wakeWordHit = true)
                }
            }

            override fun onResults(results: Bundle?) {
                if (recognizer !== sr) return
                stopWakeRecognizer()
                consecutiveFailures = 0
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty()
                val assistant = AppSettings.aiAssistantName.value
                val hit = matches.firstNotNullOfOrNull { candidate ->
                    VoiceCommandParser.extractAfterWakeWord(candidate, assistant)
                }
                if (hit != null) {
                    if (hit.commandAfterWake.isBlank()) {
                        launchInteractiveUi(wakeWordHit = true)
                    } else {
                        launchCommandExecution(hit.commandAfterWake)
                    }
                } else {
                    scheduleNextListen(550L)
                }
            }

            override fun onEvent(eventType: Int, params: Bundle?) {}
        })

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, sttTag(AppSettings.aiLanguage.value))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, 1500L)
        }
        runCatching { sr.startListening(intent) }.onFailure {
            stopWakeRecognizer()
            scheduleNextListen(2000L)
        }
    }

    private fun stopWakeRecognizer() {
        runCatching {
            recognizer?.cancel()
            recognizer?.destroy()
        }
        recognizer = null
    }

    private fun launchInteractiveUi(wakeWordHit: Boolean) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_START_VOICE_AI, true)
            putExtra(EXTRA_WAKE_WORD_HIT, wakeWordHit)
        }
        runCatching { startActivity(intent) }
        VoiceAiEngine.startInteractiveSession(this, greetFirst = true, fromWakeWord = wakeWordHit)
    }

    private fun launchCommandExecution(commandText: String) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(EXTRA_VOICE_COMMAND_TEXT, commandText)
        }
        runCatching { startActivity(intent) }
        VoiceAiEngine.submitTextOrWakeCommand(this, commandText, alreadyStrippedWake = true)
    }

    private fun acquireWakeLock() {
        val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kinaavi:VoiceWake").apply {
            setReferenceCounted(false)
            acquire(60 * 60 * 1000L)
        }
    }

    private fun releaseWakeLock() {
        runCatching {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        }
        wakeLock = null
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Voice AI Wake Assistant",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "Background and lock-screen wake word listener for Hey Kinaavi"
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun sttTag(code: String): String = when (code) {
        "ta" -> "ta-IN"
        "hi" -> "hi-IN"
        "en" -> "en-US"
        else -> "en-IN"
    }

    companion object {
        const val CHANNEL_ID = "kinaavi_voice_ai"
        const val NOTIFICATION_ID = 4109
        const val ACTION_START = "com.music.bitchord.voice.ACTION_START"
        const val ACTION_STOP = "com.music.bitchord.voice.ACTION_STOP"
        const val ACTION_ASK_NOW = "com.music.bitchord.voice.ACTION_ASK_NOW"
        const val ACTION_PAUSE_LISTENING = "com.music.bitchord.voice.ACTION_PAUSE"
        const val ACTION_RESUME_LISTENING = "com.music.bitchord.voice.ACTION_RESUME"

        const val EXTRA_START_VOICE_AI = "kinaavi_extra_start_voice_ai"
        const val EXTRA_WAKE_WORD_HIT = "kinaavi_extra_wake_word_hit"
        const val EXTRA_VOICE_COMMAND_TEXT = "kinaavi_extra_voice_command_text"

        @Volatile
        private var instance: VoiceWakeService? = null

        @Volatile
        private var temporarilyPaused = false

        fun sync(context: Context) {
            val appCtx = context.applicationContext
            val shouldRun = AppSettings.aiEnabled.value &&
                AppSettings.aiBackgroundWake.value &&
                VoiceAiEngine.hasMicPermission(appCtx) &&
                SpeechRecognizer.isRecognitionAvailable(appCtx)
            if (shouldRun) {
                temporarilyPaused = false
                val intent = Intent(appCtx, VoiceWakeService::class.java).setAction(ACTION_START)
                runCatching { ContextCompat.startForegroundService(appCtx, intent) }
            } else {
                stop(appCtx)
            }
        }

        fun stop(context: Context) {
            temporarilyPaused = false
            val appCtx = context.applicationContext
            runCatching { appCtx.stopService(Intent(appCtx, VoiceWakeService::class.java)) }
            VoiceAiEngine.setWakeServiceRunning(false)
        }

        fun pauseTemporarily() {
            temporarilyPaused = true
            val svc = instance ?: return
            svc.handler.post { svc.stopWakeRecognizer() }
        }

        fun resumeIfEnabled(context: Context) {
            temporarilyPaused = false
            if (AppSettings.aiEnabled.value && AppSettings.aiBackgroundWake.value && VoiceAiEngine.hasMicPermission(context)) {
                val svc = instance
                if (svc != null) {
                    svc.handler.post { svc.scheduleNextListen(500L) }
                } else {
                    sync(context)
                }
            }
        }
    }
}
