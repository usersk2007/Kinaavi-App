package com.music.kinaavi.ui.replay

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.music.kinaavi.MainActivity
import com.music.kinaavi.data.replay.Replay2026Analytics
import com.music.kinaavi.notification.KinaaviCustomNotificationManager
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalDate
import java.util.Calendar

/**
 * Process-level relay so a Replay notification tap (cold or warm start) can ask
 * the Compose layer to open the full-screen year story. The Activity parses the
 * intent extra and calls [consume]; composition observes [pending].
 */
object ReplayOpenLink {
    const val EXTRA_OPEN_REPLAY = "open_replay"
    const val ACTION_OPEN_REPLAY = "com.music.kinaavi.OPEN_REPLAY"

    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending.asStateFlow()

    /** Reads the launch/onNewIntent [intent]; when it carries the Replay extra, arms the relay. */
    fun consume(intent: Intent?) {
        if (intent?.getBooleanExtra(EXTRA_OPEN_REPLAY, false) != true) return
        intent.removeExtra(EXTRA_OPEN_REPLAY)
        _pending.value = true
    }

    /** Called by the UI once the Replay story has been requested to open. */
    fun handled() {
        _pending.value = false
    }
}

object ReplayUnlockScheduler {

    internal const val PREFS = "kinaavi_replay_unlock"
    internal const val KEY_POSTED_2026 = "posted_2026"
    private const val REQUEST_CODE = 2027

    /**
     * The 2026 year-in-review unlocks at local midnight on January 1st, 2027.
     * Before that the launch notification is suppressed (the story itself is
     * gated by [com.music.kinaavi.ui.replay.year.ReplayYear.yearShown]).
     */
    private val UNLOCK_DATE: LocalDate = LocalDate.of(2027, 1, 1)

    /** Midnight (00:00:00.000 local) of [UNLOCK_DATE], as an epoch millis. */
    private fun unlockAtMillis(): Long = Calendar.getInstance().apply {
        clear()
        set(2027, Calendar.JANUARY, 1, 0, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun schedule(context: Context) {
        scheduleMidnightAlarm(context)
        maybeNotifyOnLaunch(context)
    }

    /**
     * Arms the Jan-1 midnight unlock. Uses an exact idle alarm when the app is
     * allowed to, and falls back to an inexact idle alarm otherwise (the story
     * gate itself is date-based, so a few minutes' alarm slack is harmless).
     */
    private fun scheduleMidnightAlarm(context: Context) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pending = unlockPendingIntent(context)
        val triggerAt = unlockAtMillis()
        runCatching {
            val canExact = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                alarmManager.canScheduleExactAlarms()
            if (canExact) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }.onFailure {
            runCatching {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pending)
            }
        }
    }

    fun maybeNotifyOnLaunch(context: Context) {
        // Do not post the "Replay is here" notification before the unlock date.
        if (LocalDate.now().isBefore(UNLOCK_DATE)) return
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (prefs.getBoolean(KEY_POSTED_2026, false)) return
        notifyNow(context)
        prefs.edit().putBoolean(KEY_POSTED_2026, true).apply()
    }

    fun notifyNow(context: Context) {
        KinaaviCustomNotificationManager(context).showReplayUnlock(openActivityIntent(context))
    }

    private fun unlockPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, ReplayUnlockReceiver::class.java).apply {
            action = "com.music.kinaavi.REPLAY_2026_UNLOCK"
        }
        return PendingIntent.getBroadcast(
            context,
            REQUEST_CODE,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun openActivityIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ReplayOpenLink.ACTION_OPEN_REPLAY
            putExtra(ReplayOpenLink.EXTRA_OPEN_REPLAY, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            REQUEST_CODE + 1,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}

class ReplayUnlockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        ReplayUnlockScheduler.notifyNow(context)
        val prefs = context.getSharedPreferences(ReplayUnlockScheduler.PREFS, Context.MODE_PRIVATE)
        prefs.edit().putBoolean(ReplayUnlockScheduler.KEY_POSTED_2026, true).apply()
        ReplayUnlockScheduler.schedule(context)
    }
}
