package com.matrix.messenger.service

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
import com.matrix.messenger.data.repository.GroupCallRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * Foreground service that keeps the group call running while the app is backgrounded.
 *
 * The media and the MatrixRTC membership live in the shared code; this service only
 * holds the foreground state, so that Android does not stop the microphone and the
 * camera when the chat goes into the background.
 */
class GroupCallService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // The notification ends the call itself, not only the foreground state.
            runCatching {
                val repository = GlobalContext.get().get<GroupCallRepository>()
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch {
                    repository.endCall()
                }
            }
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        val title = intent?.getStringExtra("title") ?: "Групповой звонок"
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Групповые звонки", NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, GroupCallService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle("Идёт групповой звонок")
            .setContentText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, "Завершить", stopIntent).build())
            .build()
        val type = foregroundServiceType()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, type)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    /** The types the call needs: the microphone always, the camera while it is on. */
    private fun foregroundServiceType(): Int {
        var type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (checkSelfPermission(android.Manifest.permission.CAMERA) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            ) {
                type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            }
        }
        return type
    }

    companion object {
        private const val CHANNEL_ID = "group_call"
        private const val NOTIFICATION_ID = 4714
        private const val ACTION_STOP = "com.matrix.messenger.action.STOP_GROUP_CALL"

        @Volatile
        private var isRunning = false

        fun start(context: Context, title: String?) {
            val intent = Intent(context, GroupCallService::class.java)
                .putExtra("title", title ?: "Групповой звонок")
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            if (!isRunning) return
            context.startService(
                Intent(context, GroupCallService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
