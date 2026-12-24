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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.i18n.currentStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * Foreground service (type=location) that keeps the process alive — and location
 * access allowed — while an MSC3488 live location share is running in the background.
 * The beacons themselves are broadcast by [com.matrix.messenger.data.repository.MatrixRepositoryImpl];
 * this service only holds the foreground state and shows the persistent notification.
 */
class LiveLocationService : Service() {

    private val handler = Handler(Looper.getMainLooper())
    private val stopTask = Runnable { stopSelf() }

    /** Room of the running share, so the notification action can end it in the repository. */
    private var activeRoomId: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            handler.removeCallbacks(stopTask)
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
        val durationMs = intent?.getLongExtra(EXTRA_DURATION_MS, DEFAULT_DURATION_MS) ?: DEFAULT_DURATION_MS
        val description = intent?.getStringExtra(EXTRA_DESCRIPTION)
        startInForeground(description)
        // Match the repository broadcaster deadline: stop the service when the share expires.
        handler.removeCallbacks(stopTask)
        handler.postDelayed(stopTask, durationMs)
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(stopTask)
        isRunning = false
        activeRoomId = null
        super.onDestroy()
    }

    /** The user tapped «Остановить»: end the share and emit live=false, not only hide the notification. */
    private fun stopInRepository(roomId: String) {
        runCatching {
            val repository = GlobalContext.get().get<MatrixRepository>()
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                runCatching { repository.stopLiveLocationShare(roomId) }
                    .onFailure { Log.w(TAG, "Could not stop live location share", it) }
            }
        }.onFailure { Log.w(TAG, "Could not resolve repository for live location stop", it) }
    }

    private fun startInForeground(description: String?) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                currentStrings.liveLocationChannel,
                NotificationManager.IMPORTANCE_LOW,
            ).apply { setShowBadge(false) }
        )
        val notification = buildNotification(description)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(description: String?): Notification {
        val contentText = description?.takeIf { it.isNotBlank() }
            ?: currentStrings.liveLocationOngoingText
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, LiveLocationService::class.java).setAction(ACTION_STOP)
                .putExtra(EXTRA_ROOM_ID, activeRoomId)
                .putExtra(EXTRA_FROM_REPOSITORY, false),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(currentStrings.liveLocationActiveTitle)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    null,
                    currentStrings.stop,
                    stopIntent,
                ).build()
            )
            .build()
    }

    companion object {
        private const val TAG = "LiveLocationService"
        private const val CHANNEL_ID = "live_location"
        private const val NOTIFICATION_ID = 4712
        private const val ACTION_STOP = "com.matrix.messenger.action.STOP_LIVE_LOCATION"
        private const val EXTRA_DURATION_MS = "durationMs"
        private const val EXTRA_DESCRIPTION = "description"
        private const val EXTRA_ROOM_ID = "roomId"
        private const val EXTRA_FROM_REPOSITORY = "fromRepository"
        private const val DEFAULT_DURATION_MS = 15 * 60_000L

        @Volatile
        private var isRunning = false

        fun start(context: Context, durationMs: Long, description: String?, roomId: String?) {
            val intent = Intent(context, LiveLocationService::class.java)
                .putExtra(EXTRA_DURATION_MS, durationMs)
                .putExtra(EXTRA_DESCRIPTION, description)
                .putExtra(EXTRA_ROOM_ID, roomId)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            // Skip when nothing is running: startService would spawn-and-stop an idle service.
            if (!isRunning) return
            context.startService(
                Intent(context, LiveLocationService::class.java)
                    .setAction(ACTION_STOP)
                    .putExtra(EXTRA_FROM_REPOSITORY, true)
            )
        }
    }
}
