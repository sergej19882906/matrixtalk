package com.matrix.messenger.receiver

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import com.matrix.messenger.i18n.Localization

object NotificationChannels {

    const val CALLS = "call_channel"
    const val MESSAGES = "message_channel"
    /** The messages of an account whose sound is turned off. */
    const val MESSAGES_SILENT = "message_channel_silent"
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

        // The messages of an account with the sound turned off: the notification
        // shows up, but it stays silent.
        val silentMessageChannel = NotificationChannel(
            MESSAGES_SILENT,
            strings.channelMessagesSilent,
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = strings.channelMessagesDesc
            enableVibration(false)
            setSound(null, null)
            setShowBadge(true)
        }

        manager.createNotificationChannels(
            listOf(callChannel, messageChannel, silentMessageChannel, syncChannel)
        )
    }
}
