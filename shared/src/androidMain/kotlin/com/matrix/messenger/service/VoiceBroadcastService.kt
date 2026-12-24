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
import android.util.Log
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.i18n.currentStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * Foreground service (type=microphone) that keeps the MSC3401 voice broadcast
 * recording allowed while the app is backgrounded. The chunk recorder/sender
 * lives in MatrixRepositoryImpl; this service only holds the foreground state.
 */
class VoiceBroadcastService : Service() {

    /** Room of the running broadcast, so the notification action can end it in the repository. */
    private var activeRoomId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val roomId = activeRoomId ?: intent.getStringExtra(EXTRA_ROOM_ID)
            activeRoomId = null
            // Clear before stopping so the repository's own foreground-stop is a no-op.
            isRunning = false
            if (!intent.getBooleanExtra(EXTRA_FROM_REPOSITORY, false) && roomId != null) {
                stopInRepository(roomId)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        activeRoomId = intent?.getStringExtra(EXTRA_ROOM_ID)
        isRunning = true
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, currentStrings.voiceBroadcastChannel, NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, VoiceBroadcastService::class.java).setAction(ACTION_STOP)
                .putExtra(EXTRA_ROOM_ID, activeRoomId)
                .putExtra(EXTRA_FROM_REPOSITORY, false),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(currentStrings.voiceBroadcastOngoingTitle)
            .setContentText(currentStrings.voiceBroadcastOngoingText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, currentStrings.stop, stopIntent).build())
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_NOT_STICKY
    }

    /** The user tapped «Остановить»: end the broadcast and emit live=false, not only hide the notification. */
    private fun stopInRepository(roomId: String) {
        runCatching {
            val repository = GlobalContext.get().get<MatrixRepository>()
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                runCatching { repository.stopVoiceBroadcast(roomId) }
                    .onFailure { Log.w(TAG, "Could not stop voice broadcast", it) }
            }
        }.onFailure { Log.w(TAG, "Could not resolve repository for voice broadcast stop", it) }
    }

    override fun onDestroy() {
        isRunning = false
        activeRoomId = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "VoiceBroadcastService"
        private const val CHANNEL_ID = "voice_broadcast"
        private const val NOTIFICATION_ID = 4713
        private const val ACTION_STOP = "com.matrix.messenger.action.STOP_VOICE_BROADCAST"
        private const val EXTRA_ROOM_ID = "roomId"
        private const val EXTRA_FROM_REPOSITORY = "fromRepository"

        @Volatile
        private var isRunning = false

        fun start(context: Context, description: String?, roomId: String?) {
            val intent = Intent(context, VoiceBroadcastService::class.java)
                .putExtra("description", description)
                .putExtra(EXTRA_ROOM_ID, roomId)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            if (!isRunning) return
            context.startService(
                Intent(context, VoiceBroadcastService::class.java)
                    .setAction(ACTION_STOP)
                    .putExtra(EXTRA_FROM_REPOSITORY, true)
            )
        }
    }
}
