package com.matrix.messenger.service

import android.Manifest
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.telecom.TelecomManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.matrix.messenger.R
import com.matrix.messenger.receiver.NotificationChannels

class CallService : Service() {

    companion object {
        private const val TAG = "CallService"
        const val NOTIFICATION_ID = 1001

        fun startOutgoingCall(context: Context, callId: String, roomId: String, peerName: String, isVideo: Boolean) {
            val intent = Intent(context, CallService::class.java).apply {
                putExtra("peerName", peerName)
                putExtra("isVideo", isVideo)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun endCall(context: Context) {
            context.stopService(Intent(context, CallService::class.java))
        }
    }

    override fun onCreate() {
        super.onCreate()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val peerName = intent?.getStringExtra("peerName") ?: "Звонок"
        val isVideo = intent?.getBooleanExtra("isVideo", false) ?: false

        val notification = NotificationCompat.Builder(this, NotificationChannels.CALLS)
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentTitle(if (isVideo) "Видеозвонок" else "Аудиозвонок")
            .setContentText(peerName)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setOngoing(true)
            .build()

        val foregroundServiceType = computeForegroundServiceType()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && foregroundServiceType == 0) {
            Log.e(TAG, "No permission for any foreground service type of the call")
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                foregroundServiceType
            )
        } catch (e: RuntimeException) {
            // Android 14+ enforces the per-type permission inside startForeground.
            Log.e(TAG, "Failed to start foreground service", e)
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun computeForegroundServiceType(): Int {
        var type = 0
        // phoneCall requires MANAGE_OWN_CALLS (or the default-dialer role) on Android 14+.
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q || canUsePhoneCallType()) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED
        ) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA)
            == PackageManager.PERMISSION_GRANTED
        ) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
        }
        return type
    }

    private fun canUsePhoneCallType(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return true
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.MANAGE_OWN_CALLS)
            == PackageManager.PERMISSION_GRANTED
        ) return true
        val telecom = getSystemService(TelecomManager::class.java)
        return telecom?.defaultDialerPackage == packageName
    }
}
