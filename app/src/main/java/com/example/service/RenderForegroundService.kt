package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity

/**
 * Keeps long-running MP4 rendering alive when the user switches apps and displays
 * live percentage progress in the Android notification bar.
 * Uses foregroundServiceType="dataSync" per Google Play policy compliance.
 */
class RenderForegroundService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "NT Recap Render" }
                val detail = intent?.getStringExtra(EXTRA_DETAIL).orEmpty().ifBlank { "ဗီဒီယို ထုတ်လုပ်နေပါသည်..." }
                val progress = (intent?.getIntExtra(EXTRA_PROGRESS, 0) ?: 0).coerceIn(0, 100)
                val notification = buildNotification(this, title, detail, progress)
                runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                        startForeground(
                            NOTIFICATION_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                        )
                    } else {
                        startForeground(NOTIFICATION_ID, notification)
                    }
                }.onFailure {
                    // Fallback gracefully on restrictive OEMs / test environments
                    runCatching {
                        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        nm?.notify(NOTIFICATION_ID, notification)
                    }
                }
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "nt_recap_render_progress"
        const val NOTIFICATION_ID = 4108
        private const val ACTION_UPDATE = "com.ntrecap.mm.action.RENDER_UPDATE"
        private const val ACTION_STOP = "com.ntrecap.mm.action.RENDER_STOP"
        private const val EXTRA_TITLE = "extra_title"
        private const val EXTRA_DETAIL = "extra_detail"
        private const val EXTRA_PROGRESS = "extra_progress"

        @Volatile
        private var isRunning = false
        private var lastUpdateMs = 0L

        fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
                if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                    val channel = NotificationChannel(
                        CHANNEL_ID,
                        "Video Render Progress",
                        NotificationManager.IMPORTANCE_LOW
                    ).apply {
                        description = "Shows live video rendering percentage while exporting in background"
                        setShowBadge(false)
                    }
                    nm.createNotificationChannel(channel)
                }
            }
        }

        fun buildNotification(
            context: Context,
            title: String,
            detail: String,
            progressPercent: Int
        ): Notification {
            ensureChannel(context)
            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val pendingIntent = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            return NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_notify_sync)
                .setContentTitle("$title • ${progressPercent.coerceIn(0, 100)}%")
                .setContentText(detail)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setProgress(100, progressPercent.coerceIn(0, 100), progressPercent <= 0)
                .setContentIntent(pendingIntent)
                .setCategory(NotificationCompat.CATEGORY_PROGRESS)
                .build()
        }

        fun startOrUpdate(
            context: Context,
            title: String,
            detail: String,
            progressFraction: Float,
            force: Boolean = false
        ) {
            val now = System.currentTimeMillis()
            val percent = (progressFraction.coerceIn(0f, 1f) * 100f).toInt()
            if (!force && isRunning && (now - lastUpdateMs < 450L) && percent in 1..99) {
                return
            }
            lastUpdateMs = now
            val appCtx = context.applicationContext
            val intent = Intent(appCtx, RenderForegroundService::class.java).apply {
                action = ACTION_UPDATE
                putExtra(EXTRA_TITLE, title)
                putExtra(EXTRA_DETAIL, detail)
                putExtra(EXTRA_PROGRESS, percent)
            }
            if (!isRunning) {
                isRunning = true
                runCatching {
                    ContextCompat.startForegroundService(appCtx, intent)
                }.onFailure {
                    isRunning = false
                }
            } else {
                // Fast notification update without hammering startForegroundService
                runCatching {
                    ensureChannel(appCtx)
                    val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                    nm?.notify(NOTIFICATION_ID, buildNotification(appCtx, title, detail, percent))
                }
            }
        }

        fun stop(context: Context, completionTitle: String? = null, completionDetail: String? = null) {
            val appCtx = context.applicationContext
            if (isRunning) {
                isRunning = false
                runCatching {
                    val stopIntent = Intent(appCtx, RenderForegroundService::class.java).apply {
                        action = ACTION_STOP
                    }
                    appCtx.stopService(stopIntent)
                }
            }
            runCatching {
                val nm = appCtx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                nm?.cancel(NOTIFICATION_ID)
                if (!completionTitle.isNullOrBlank() && !completionDetail.isNullOrBlank()) {
                    ensureChannel(appCtx)
                    val openIntent = Intent(appCtx, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    }
                    val pi = PendingIntent.getActivity(
                        appCtx,
                        1,
                        openIntent,
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                    )
                    val doneNotif = NotificationCompat.Builder(appCtx, CHANNEL_ID)
                        .setSmallIcon(android.R.drawable.stat_sys_download_done)
                        .setContentTitle(completionTitle)
                        .setContentText(completionDetail)
                        .setAutoCancel(true)
                        .setContentIntent(pi)
                        .build()
                    nm?.notify(NOTIFICATION_ID + 1, doneNotif)
                }
            }
        }
    }
}
