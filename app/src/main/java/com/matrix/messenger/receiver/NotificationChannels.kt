package com.matrix.messenger.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.matrix.messenger.i18n.Localization

object NotificationChannels {

    const val CALLS = "call_channel"
    const val MESSAGES = "message_channel"
    const val SYNC = "sync_channel"

    fun createAll(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val strings = Localization.strings.value

        val callChannel = NotificationChannel(
            CALLS,
            strings.channelCalls,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = strings.channelCallsDesc
            enableVibration(true)
            setShowBadge(true)
        }

        val messageChannel = NotificationChannel(
            MESSAGES,
            strings.channelMessages,
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = strings.channelMessagesDesc
            enableVibration(true)
            setShowBadge(true)
        }

        val syncChannel = NotificationChannel(
            SYNC,
            strings.channelSync,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = strings.channelSyncDesc
            setShowBadge(false)
        }

        manager.createNotificationChannels(listOf(callChannel, messageChannel, syncChannel))
    }
}
