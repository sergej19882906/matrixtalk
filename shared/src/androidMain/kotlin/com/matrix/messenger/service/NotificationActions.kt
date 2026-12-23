package com.matrix.messenger.service

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

const val ACTION_NOTIFICATION_REPLY = "com.matrix.messenger.action.REPLY"
const val ACTION_NOTIFICATION_MARK_READ = "com.matrix.messenger.action.MARK_READ"
const val EXTRA_ACCOUNT_USER_ID = "account_user_id"
const val EXTRA_REPLY_TEXT = "reply_text"

/** Fixed id of the per-account group summary inside the account's notification tag. */
const val SUMMARY_NOTIFICATION_ID = 0x53554D4D

/** Notification id of one room inside the account's notification tag (account.userId). */
fun roomNotificationId(accountUserId: String, roomId: String): Int = "$accountUserId|$roomId".hashCode()

/**
 * Removes one room notification and refreshes the account summary. The summary is
 * dropped only when no other notification of that account remains.
 */
fun cancelRoomNotification(context: Context, accountUserId: String?, roomId: String) {
    if (accountUserId.isNullOrBlank()) return
    val manager = NotificationManagerCompat.from(context)
    manager.cancel(accountUserId, roomNotificationId(accountUserId, roomId))
    val remaining = NotificationManagerCompat.from(context).activeNotifications
        .any { it.tag == accountUserId && it.id != SUMMARY_NOTIFICATION_ID }
    if (!remaining) manager.cancel(accountUserId, SUMMARY_NOTIFICATION_ID)
}

internal fun notificationActionIntent(
    context: Context,
    action: String,
    accountId: String?,
    accountUserId: String,
    roomId: String,
    eventId: String,
): Intent = Intent(context, NotificationActionReceiver::class.java).apply {
    setAction(action)
    putExtra(MessageNotificationWorker.KEY_ACCOUNT, accountId)
    putExtra(EXTRA_ACCOUNT_USER_ID, accountUserId)
    putExtra(MessageNotificationWorker.KEY_ROOM, roomId)
    putExtra(MessageNotificationWorker.KEY_EVENT, eventId)
}
