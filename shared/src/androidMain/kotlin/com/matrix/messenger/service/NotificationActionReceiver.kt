package com.matrix.messenger.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.RemoteInput
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.platform.logError
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.context.GlobalContext

/**
 * Handles inline reply and "mark as read" from message notifications. The account the
 * notification belongs to is activated first, because repository writes target the
 * active account.
 */
class NotificationActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        val appContext = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                handle(appContext, intent)
            } catch (t: Throwable) {
                logError("NotificationActionReceiver", "Notification action failed", t)
            } finally {
                pending.finish()
            }
        }
    }

    private suspend fun handle(context: Context, intent: Intent) {
        val roomId = intent.getStringExtra(MessageNotificationWorker.KEY_ROOM) ?: return
        val eventId = intent.getStringExtra(MessageNotificationWorker.KEY_EVENT).orEmpty()
        val accountId = intent.getStringExtra(MessageNotificationWorker.KEY_ACCOUNT)
        val accountUserId = intent.getStringExtra(EXTRA_ACCOUNT_USER_ID)
        val action = intent.action
        val repository = GlobalContext.get().get<MatrixRepository>()

        if (accountId != null && repository.accounts.value?.activeAccountId != accountId) {
            runCatching { repository.switchAccount(accountId) }
                .onFailure {
                    cancelRoomNotification(context, accountUserId, roomId)
                    return
                }
        }
        when (action) {
            ACTION_NOTIFICATION_REPLY -> {
                val text = RemoteInput.getResultsFromIntent(intent)
                    ?.getCharSequence(EXTRA_REPLY_TEXT)?.toString()?.trim()
                if (text.isNullOrEmpty()) return
                runCatching {
                    repository.replyToMessage(roomId, eventId, text)
                    repository.markRoomAsRead(roomId)
                }.onFailure {
                    logError("NotificationActionReceiver", "Inline reply failed", it)
                    return
                }
            }
            ACTION_NOTIFICATION_MARK_READ -> {
                runCatching { repository.markRoomAsRead(roomId) }
                    .onFailure {
                        logError("NotificationActionReceiver", "Mark as read failed", it)
                        return
                    }
            }
        }
        cancelRoomNotification(context, accountUserId, roomId)
    }
}
