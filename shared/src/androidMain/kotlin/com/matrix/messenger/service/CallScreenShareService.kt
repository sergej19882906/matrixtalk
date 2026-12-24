package com.matrix.messenger.service

import com.matrix.messenger.i18n.currentStrings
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
import android.util.Log

/**
 * Foreground state for a 1:1 call screen share. Android only hands out a
 * MediaProjection while a foreground service of type mediaProjection is running;
 * the capture itself lives in the WebRTC engine.
 */
class CallScreenShareService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra(EXTRA_TITLE)
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, currentStrings.screenShareChannel, NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_share)
            .setContentTitle(currentStrings.screenShareOngoingTitle)
            .setContentText(title?.takeIf { it.isNotBlank() } ?: currentStrings.personalCall)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        packageManager.getLaunchIntentForPackage(packageName)?.let { launch ->
            launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            builder.setContentIntent(
                PendingIntent.getActivity(
                    this,
                    0,
                    launch,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            )
        }
        val notification = builder.build()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (problem: RuntimeException) {
            Log.e(TAG, "Could not start the screen share foreground service", problem)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    companion object {
        private const val TAG = "CallScreenShareService"
        private const val CHANNEL_ID = "call_screen_share"
        private const val NOTIFICATION_ID = 4715
        private const val EXTRA_TITLE = "title"

        fun start(context: Context, title: String?) {
            runCatching {
                val intent = Intent(context, CallScreenShareService::class.java)
                    .putExtra(EXTRA_TITLE, title)
                context.startForegroundService(intent)
            }
        }

        fun stop(context: Context) {
            // stopService also cancels a start request that has not run onStartCommand yet.
            runCatching { context.stopService(Intent(context, CallScreenShareService::class.java)) }
        }
    }
}
