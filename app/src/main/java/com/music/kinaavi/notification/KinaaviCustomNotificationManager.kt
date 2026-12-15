package com.music.kinaavi.notification

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.media.app.NotificationCompat as MediaNotificationCompat
import com.music.kinaavi.R

class KinaaviCustomNotificationManager(private val context: Context) {

    companion object {
        const val CHANNEL_MEDIA = "kinaavi_media"
        const val CHANNEL_DOWNLOAD = "kinaavi_download"
        const val CHANNEL_REPLAY = "kinaavi_replay"
        const val NOTIFICATION_MEDIA = 1001
        const val NOTIFICATION_DOWNLOAD = 1002
        const val NOTIFICATION_REPLAY = 1003
        const val NOTIFICATION_BATCH = 1004

        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_MEDIA, "Media Playback", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Kinaavi media playback controls"
                        setShowBadge(false)
                    }
                )
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_DOWNLOAD, "Downloads", NotificationManager.IMPORTANCE_LOW).apply {
                        description = "Kinaavi download progress"
                        setShowBadge(false)
                    }
                )
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL_REPLAY, "Kinaavi Replay", NotificationManager.IMPORTANCE_DEFAULT).apply {
                        description = "Monthly and yearly listening Replay unlocks"
                        setShowBadge(true)
                    }
                )
            }
        }
    }

    fun buildMediaNotification(
        title: String,
        subtitle: String,
        quality: String?,
        artwork: android.graphics.Bitmap?,
        isPlaying: Boolean,
        mediaSessionToken: android.support.v4.media.session.MediaSessionCompat.Token?,
        previousIntent: PendingIntent? = null,
        playPauseIntent: PendingIntent? = null,
        nextIntent: PendingIntent? = null,
        contentIntent: PendingIntent? = null,
    ): Notification {
        val compact = RemoteViews(context.packageName, R.layout.notification_player_compact)
        val expanded = RemoteViews(context.packageName, R.layout.notification_player_expanded)

        compact.setTextViewText(R.id.notification_title, title)
        compact.setTextViewText(R.id.notification_subtitle, subtitle)
        expanded.setTextViewText(R.id.notification_title, title)
        expanded.setTextViewText(R.id.notification_subtitle, subtitle)
        if (quality != null) {
            expanded.setTextViewText(R.id.notification_quality, quality)
        }
        if (artwork != null) {
            compact.setImageViewBitmap(R.id.notification_artwork, artwork)
            expanded.setImageViewBitmap(R.id.notification_artwork, artwork)
        }

        val playPauseIcon = if (isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
        compact.setImageViewResource(R.id.notification_play_pause, playPauseIcon)
        expanded.setImageViewResource(R.id.notification_play_pause, playPauseIcon)

        if (previousIntent != null) {
            compact.setOnClickPendingIntent(R.id.notification_prev, previousIntent)
            expanded.setOnClickPendingIntent(R.id.notification_prev, previousIntent)
        }
        if (playPauseIntent != null) {
            compact.setOnClickPendingIntent(R.id.notification_play_pause, playPauseIntent)
            expanded.setOnClickPendingIntent(R.id.notification_play_pause, playPauseIntent)
        }
        if (nextIntent != null) {
            compact.setOnClickPendingIntent(R.id.notification_next, nextIntent)
            expanded.setOnClickPendingIntent(R.id.notification_next, nextIntent)
        }

        val style = MediaNotificationCompat.DecoratedMediaCustomViewStyle()
        if (mediaSessionToken != null) {
            style.setMediaSession(mediaSessionToken)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_MEDIA)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setCustomContentView(compact)
            .setCustomBigContentView(expanded)
            .setStyle(style)
            .setOngoing(isPlaying)
            .setOnlyAlertOnce(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)

        if (contentIntent != null) {
            builder.setContentIntent(contentIntent)
        }

        return builder.build()
    }

    fun buildDownloadNotification(
        title: String,
        progress: Int,
        status: String
    ): Notification {
        val views = RemoteViews(context.packageName, R.layout.notification_download_progress)
        views.setTextViewText(R.id.notification_download_title, title)
        views.setProgressBar(R.id.notification_download_progress, 100, progress, false)
        views.setTextViewText(R.id.notification_download_status, status)

        return NotificationCompat.Builder(context, CHANNEL_DOWNLOAD)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setCustomContentView(views)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    fun buildBatchDownloadNotification(
        playlistTitle: String,
        currentIndex: Int,
        total: Int,
        status: String,
    ): Notification {
        val safeTotal = total.coerceAtLeast(1)
        val views = RemoteViews(context.packageName, R.layout.notification_download_progress)
        views.setTextViewText(R.id.notification_download_title, "$playlistTitle — $currentIndex/$safeTotal")
        views.setProgressBar(R.id.notification_download_progress, 100, (currentIndex * 100 / safeTotal).coerceIn(0, 100), false)
        views.setTextViewText(R.id.notification_download_status, status)

        return NotificationCompat.Builder(context, CHANNEL_DOWNLOAD)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setCustomContentView(views)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    fun buildReplayUnlockNotification(openIntent: PendingIntent?): Notification {
        val views = RemoteViews(context.packageName, R.layout.notification_replay_unlock)
        views.setTextViewText(R.id.notification_replay_title, context.getString(R.string.replay_unlock_title))
        views.setTextViewText(R.id.notification_replay_body, context.getString(R.string.replay_unlock_body))
        views.setTextViewText(R.id.notification_replay_action, context.getString(R.string.replay_unlock_action))
        if (openIntent != null) {
            views.setOnClickPendingIntent(R.id.notification_replay_action, openIntent)
        }

        return NotificationCompat.Builder(context, CHANNEL_REPLAY)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setCustomContentView(views)
            .setStyle(NotificationCompat.DecoratedCustomViewStyle())
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .apply { if (openIntent != null) setContentIntent(openIntent) }
            .build()
    }

    fun showReplayUnlock(openIntent: PendingIntent? = null) {
        createChannels(context)
        notifyReplay(buildReplayUnlockNotification(openIntent))
    }

    fun notifyReplay(notification: Notification) {
        NotificationManagerCompat.from(context).notify(NOTIFICATION_REPLAY, notification)
    }

    fun notifyBatch(notification: Notification) {
        NotificationManagerCompat.from(context).notify(NOTIFICATION_BATCH, notification)
    }

    fun cancelBatch() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_BATCH)
    }

    fun notifyMedia(notification: Notification) {
        NotificationManagerCompat.from(context).notify(NOTIFICATION_MEDIA, notification)
    }

    fun notifyDownload(notification: Notification) {
        NotificationManagerCompat.from(context).notify(NOTIFICATION_DOWNLOAD, notification)
    }

    fun cancelMedia() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_MEDIA)
    }

    fun cancelDownload() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_DOWNLOAD)
    }
}