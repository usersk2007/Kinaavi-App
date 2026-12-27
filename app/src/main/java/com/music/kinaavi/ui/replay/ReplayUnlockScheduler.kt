package com.music.kinaavi.ui.replay

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.music.kinaavi.MainActivity
import com.music.kinaavi.data.replay.Replay2026Analytics
import com.music.kinaavi.notification.KinaaviCustomNotificationManager

object ReplayUnlockScheduler {

    internal const val PREFS = "kinaavi_replay_unlock"
    internal const val KEY_POSTED_2026 = "posted_2026"
    private const val REQUEST_CODE = 2027

    fun schedule(context: Context) {
        // Replay is available immediately — the 2027-01-01 unlock gate is removed.
        maybeNotifyOnLaunch(context)
    }

    fun maybeNotifyOnLaunch(context: Context) {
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
