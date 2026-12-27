package com.matrix.messenger.service

import android.app.PendingIntent
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.matrix.messenger.data.model.RoomNotificationLevel
import com.matrix.messenger.data.model.currentHourOfDay
import com.matrix.messenger.data.push.AccountNotifications
import com.matrix.messenger.data.push.AndroidPushStateStore
import com.matrix.messenger.data.push.BackgroundNotification
import com.matrix.messenger.data.push.PushTarget
import com.matrix.messenger.data.push.StoredNotificationMessage
import com.matrix.messenger.data.push.shouldNotify
import com.matrix.messenger.data.repository.AccountRegistry
import com.matrix.messenger.data.repository.AccountStorage
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.SessionStore
import com.matrix.messenger.i18n.Localization
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.withLock
import org.koin.core.context.GlobalContext
import java.util.concurrent.TimeUnit

private const val CHANNEL_MESSAGES = "message_channel"
/** The channel of the messages of an account whose sound is turned off. */
private const val CHANNEL_MESSAGES_SILENT = "message_channel_silent"
const val MESSAGE_SYNC_WORK = "push_background_sync"
private const val PERIODIC_WORK = "message_notifications"
private const val GROUP_KEY_PREFIX = "com.matrix.messenger.account."
private const val MAX_MESSAGES_PER_ROOM = 8

internal fun accountGroupKey(userId: String): String = GROUP_KEY_PREFIX + userId

/**
 * Syncs every signed-in account and posts the notifications of each one with its own
 * muted rooms and levels. A notification carries the room and its account, so tapping
 * it opens the room in the right account. Notifications use MessagingStyle history,
 * are grouped per account and offer inline reply / mark-as-read.
 */
class MessageNotificationWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        // Periodic work only feeds the same unique chain as UnifiedPush; it never opens a client.
        if (inputData.getBoolean(KEY_TICK, false)) {
            enqueueMessageSync(applicationContext)
            return Result.success()
        }
        try {
            if (!notificationsAllowed(applicationContext)) return Result.success()
            val roomId = inputData.getString(KEY_ROOM)
            val eventId = inputData.getString(KEY_EVENT)
            val target = if (roomId != null && eventId != null) PushTarget(roomId, eventId) else null
            val repository = GlobalContext.get().get<MatrixRepository>()
            val results = repository.syncAccountsForNotifications(roomId, eventId).getOrThrow()
            for (result in results) {
                notifyAccount(result, target)
            }
            return Result.success()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: SecurityException) {
            return Result.success()
        } catch (_: Exception) {
            return if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    private suspend fun notifyAccount(result: AccountNotifications, target: PushTarget?) {
        val account = result.account
        // The token may have been rejected during this very pass.
        if (AccountRegistry.read().account(account.id)?.needsAuth != false) return
        val preferences = AccountStorage.preferences(account.id)
        // Every account has its own notification settings: one account can be
        // silent while the others still speak.
        val notificationSettings = preferences.readNotificationSettings()
        if (!notificationSettings.notificationsOn) return
        // The quiet hours of the account: the messages wait for the morning.
        val quiet = notificationSettings.isQuiet(currentHourOfDay())
        val muted = preferences.readMutedRooms().toSet()
        val levels = preferences.readRoomNotificationLevels()
        val defaultLevel = preferences.readDefaultNotificationLevel()
        for (event in result.notifications) {
            if (quiet) continue
            val level = RoomNotificationLevel.fromStored(levels[event.roomId] ?: defaultLevel)
            if (!shouldNotify(event, account.userId, notificationsAllowed(applicationContext), level,
                    event.roomId in muted, target)) continue
            AndroidPushStateStore.mutex.withLock {
                if (!notificationsAllowed(applicationContext)) return@withLock
                val currentLevel = RoomNotificationLevel.fromStored(
                    preferences.readRoomNotificationLevels()[event.roomId] ?: preferences.readDefaultNotificationLevel())
                if (!shouldNotify(event, account.userId, true, currentLevel,
                        event.roomId in preferences.readMutedRooms(), target)) return@withLock
                val state = AndroidPushStateStore.read(applicationContext)
                val dedupKey = "${account.userId}|${event.roomId}|${event.eventId}"
                if (dedupKey in state.delivered) return@withLock
                val id = roomNotificationId(account.userId, event.roomId)
                val timestamp = event.timestamp.takeIf { it > 0 } ?: System.currentTimeMillis()
                val historyKey = "${account.userId}|${event.roomId}"
                val history = (state.roomMessages[historyKey].orEmpty() +
                    StoredNotificationMessage(
                        eventId = event.eventId,
                        senderId = event.senderId,
                        senderName = event.title,
                        body = event.body,
                        timestamp = timestamp,
                        roomName = event.roomName,
                    )).takeLast(MAX_MESSAGES_PER_ROOM)
                val updatedState = state.copy(
                    delivered = (state.delivered + dedupKey).takeLast(512),
                    roomMessages = state.roomMessages + (historyKey to history),
                )
                val accountRooms = updatedState.roomMessages.filterKeys {
                    it.startsWith("${account.userId}|")
                }
                // Do not advance dedup on notification posting failure.
                postNotification(account, event, id, history, timestamp, accountRooms, notificationSettings.soundOn)
                AndroidPushStateStore.save(applicationContext, updatedState)
            }
        }
    }

    private fun postNotification(
        account: com.matrix.messenger.data.repository.StoredAccount,
        event: BackgroundNotification,
        id: Int,
        history: List<StoredNotificationMessage>,
        timestamp: Long,
        accountRooms: Map<String, List<StoredNotificationMessage>>,
        soundOn: Boolean = true,
    ) {
        val strings = Localization.strings.value
        val context = applicationContext
        val manager = NotificationManagerCompat.from(context)
        val accountLabel = account.displayName ?: account.userId
        val groupKey = accountGroupKey(account.userId)
        val roomLabel = event.roomName?.takeIf { it.isNotBlank() } ?: event.roomId

        val launchIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName) ?: return
        launchIntent.putExtra(KEY_ROOM, event.roomId)
        // A room id may exist for several accounts: say which one to open.
        launchIntent.putExtra(KEY_ACCOUNT, account.id)
        launchIntent.putExtra(EXTRA_ACCOUNT_USER_ID, account.userId)
        val contentIntent = PendingIntent.getActivity(context, id, launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        val replyIntent = notificationActionIntent(context, ACTION_NOTIFICATION_REPLY,
            account.id, account.userId, event.roomId, event.eventId)
        val replyPending = PendingIntent.getBroadcast(context, id, replyIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
        val remoteInput = RemoteInput.Builder(EXTRA_REPLY_TEXT).setLabel(strings.actionReply).build()
        val replyAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_send, strings.actionReply, replyPending
        ).addRemoteInput(remoteInput).setAllowGeneratedReplies(true).build()

        val markReadIntent = notificationActionIntent(context, ACTION_NOTIFICATION_MARK_READ,
            account.id, account.userId, event.roomId, event.eventId)
        val markReadPending = PendingIntent.getBroadcast(context, id, markReadIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val markReadAction = NotificationCompat.Action.Builder(
            android.R.drawable.ic_menu_close_clear_cancel, strings.actionMarkRead, markReadPending
        ).build()

        val messagingStyle = NotificationCompat.MessagingStyle(Person.Builder().setName(accountLabel).build())
            .setConversationTitle(roomLabel)
        history.forEach { stored ->
            val person = Person.Builder().setName(stored.senderName).setKey(stored.senderId).build()
            messagingStyle.addMessage(stored.body, stored.timestamp, person)
        }

        // The account may have turned the sound of its notifications off.
        val channel = if (soundOn) CHANNEL_MESSAGES else CHANNEL_MESSAGES_SILENT
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setSubText(accountLabel)
            .setContentTitle(roomLabel)
            .setContentText(event.body)
            .setStyle(messagingStyle)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setGroup(groupKey)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .addAction(replyAction)
            .addAction(markReadAction)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        manager.notify(account.userId, id, notification)

        // Account group summary: several accounts share the shade, and one account can
        // have several room notifications. List the latest message of every room.
        val summaryStyle = NotificationCompat.InboxStyle()
        val summaryLines = accountRooms
            .mapNotNull { (key, messages) ->
                messages.lastOrNull()?.let { last -> (last.roomName?.takeIf { it.isNotBlank() }
                    ?: key.substringAfter('|', event.roomId)) to last }
            }
            .sortedByDescending { it.second.timestamp }
            .take(5)
        summaryLines.forEach { (label, message) -> summaryStyle.addLine("$label: ${message.body}") }
        val summary = NotificationCompat.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(accountLabel)
            .setContentText(summaryLines.firstOrNull()?.let { "${it.first}: ${it.second.body}" } ?: roomLabel)
            .setStyle(summaryStyle)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setGroup(groupKey)
            .setGroupSummary(true)
            .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
            .build()
        manager.notify(account.userId, SUMMARY_NOTIFICATION_ID, summary)
    }

    companion object {
        const val KEY_ROOM = "room_id"
        const val KEY_EVENT = "event_id"
        /** Account the notification belongs to (absent for notifications of older versions). */
        const val KEY_ACCOUNT = "account_id"
        private const val KEY_TICK = "periodic_tick"
        fun tickData(): Data = Data.Builder().putBoolean(KEY_TICK, true).build()
    }
}

suspend fun notificationsAllowed(context: Context): Boolean =
    (SessionStore.readNotificationsEnabled() ?: true) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()

fun enqueueMessageSync(context: Context, target: PushTarget? = null) {
    val request = OneTimeWorkRequestBuilder<MessageNotificationWorker>()
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        .setInputData(Data.Builder().putString(MessageNotificationWorker.KEY_ROOM, target?.roomId)
            .putString(MessageNotificationWorker.KEY_EVENT, target?.eventId).build()).build()
    WorkManager.getInstance(context).enqueueUniqueWork(MESSAGE_SYNC_WORK, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
}

fun enqueueMessageNotifications(context: Context) {
    val request = PeriodicWorkRequestBuilder<MessageNotificationWorker>(15, TimeUnit.MINUTES)
        .setInputData(MessageNotificationWorker.tickData())
        .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build()
    WorkManager.getInstance(context).enqueueUniquePeriodicWork(PERIODIC_WORK, ExistingPeriodicWorkPolicy.UPDATE, request)
}

fun cancelMessageNotifications(context: Context) {
    WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK)
    WorkManager.getInstance(context).cancelUniqueWork(MESSAGE_SYNC_WORK)
    NotificationManagerCompat.from(context).cancelAll()
}
