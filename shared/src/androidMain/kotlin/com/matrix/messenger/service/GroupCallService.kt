package com.matrix.messenger.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import com.matrix.messenger.data.repository.GroupCallRepository
import com.matrix.messenger.i18n.currentStrings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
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
            isRunning = false
            // The notification ends the call itself, not only the foreground state.
            if (!intent.getBooleanExtra(EXTRA_FROM_REPOSITORY, false)) {
                endCallInRepository()
            }
            stopSelf()
            return START_NOT_STICKY
        }
        isRunning = true
        val title = intent?.getStringExtra("title") ?: currentStrings.groupCallTitle
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, currentStrings.groupCallsChannel, NotificationManager.IMPORTANCE_LOW)
                .apply { setShowBadge(false) }
        )
        val stopIntent = PendingIntent.getService(
            this,
            0,
            Intent(this, GroupCallService::class.java).setAction(ACTION_STOP)
                .putExtra(EXTRA_FROM_REPOSITORY, false),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle(currentStrings.groupCallOngoingTitle)
            .setContentText(title)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(Notification.Action.Builder(null, currentStrings.callEnd, stopIntent).build())
        // Tapping the notification returns to the app while the call keeps running behind it.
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
        val type = foregroundServiceType()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && type == 0) {
            // No microphone or camera permission: there is no valid FGS type to start with.
            Log.w(TAG, "No microphone/camera permission for a foreground group call")
            failCall()
            return START_NOT_STICKY
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(NOTIFICATION_ID, notification, type)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (problem: RuntimeException) {
            // Android 14+ throws SecurityException when a type's permission is missing.
            Log.e(TAG, "Could not start the group call foreground service", problem)
            failCall()
            return START_NOT_STICKY
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    /** The types the call needs: only the ones whose runtime permission is granted. */
    private fun foregroundServiceType(): Int {
        var type = 0
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        }
        // Screen sharing takes a MediaProjection, which Android only hands out while
        // a foreground service of this type runs. Declaring it from the start of the
        // call (there is no runtime permission for it) lets the share begin later
        // without having to restart the foreground state at that moment.
        type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        return type
    }

    /** A call that cannot hold its foreground state must not stay marked as connected. */
    private fun failCall() {
        isRunning = false
        endCallInRepository()
        stopSelf()
    }

    private fun endCallInRepository() {
        runCatching {
            val repository = GlobalContext.get().get<GroupCallRepository>()
            CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                runCatching { repository.endCall() }
                    .onFailure { Log.w(TAG, "Could not end the group call", it) }
            }
        }.onFailure { Log.w(TAG, "Could not resolve the group call repository", it) }
    }

    companion object {
        private const val TAG = "GroupCallService"
        private const val CHANNEL_ID = "group_call"
        private const val NOTIFICATION_ID = 4714
        private const val ACTION_STOP = "com.matrix.messenger.action.STOP_GROUP_CALL"
        private const val EXTRA_FROM_REPOSITORY = "fromRepository"

        @Volatile
        private var isRunning = false

        fun start(context: Context, title: String?) {
            val intent = Intent(context, GroupCallService::class.java)
                .putExtra("title", title ?: currentStrings.groupCallTitle)
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            if (!isRunning) return
            context.startService(
                Intent(context, GroupCallService::class.java)
                    .setAction(ACTION_STOP)
                    .putExtra(EXTRA_FROM_REPOSITORY, true)
            )
        }
    }
}
