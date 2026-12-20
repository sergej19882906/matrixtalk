package com.matrix.messenger.call.rtc

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.Clock
import kotlinx.serialization.json.JsonObject
import net.folivo.trixnity.crypto.core.SecureRandom

/** How often the membership is written again, so that it does not expire. */
internal const val EXPIRY_REFRESH_MS = 55L * 60 * 1000

/**
 * Our side of a MatrixRTC session: the membership of this device in the room state,
 * the delayed leave that takes us out of the call when the app dies, and the expiry
 * that keeps the membership alive.
 */
internal class MatrixRtcSessionManager(
    private val api: MatrixRtcApi,
    private val roomId: String,
    private val userId: String,
    private val deviceId: String,
    private val roomVersion: String,
    private val log: (String, Throwable?) -> Unit,
) {
    /** The state key of our membership. */
    val stateKey: String = MatrixRtcSession.membershipStateKey(userId, deviceId, roomVersion)

    /** The identity the media backend knows us by. */
    val memberId: String = "$userId:$deviceId"

    /** The event id of our membership; the notification refers to it. */
    var membershipEventId: String? = null
        private set

    /** The id of the delayed leave, when the homeserver has delayed events. */
    var delayId: String? = null
        private set

    private var createdTs: Long? = null
    private var expiresIteration = 1
    private var transport: RtcTransport? = null
    private var intent: String? = null
    private var left = false

    /** Whether our membership is still on the server. */
    val isJoined: Boolean get() = membershipEventId != null && !left

    /**
     * Writes our membership into the room state.
     *
     * The delayed leave is scheduled first, so that the call ends for us even when the
     * app dies right after this call.
     */
    suspend fun join(transport: RtcTransport, intent: String): String {
        this.transport = transport
        this.intent = intent
        this.left = false
        this.createdTs = null
        this.expiresIteration = 1
        scheduleDelayedLeave()
        val eventId = api.sendStateEvent(
            roomId = roomId,
            eventType = EVENT_MEMBERSHIP,
            stateKey = stateKey,
            content = membershipContent(DEFAULT_EXPIRE_DURATION_MS).toJson(),
        )
        membershipEventId = eventId
        // The membership counts from the moment we wrote it; the server time is a little
        // later, which only makes our membership a little shorter.
        createdTs = Clock.System.now().toEpochMilliseconds()
        // The state event we just sent may have replaced the delayed leave, so it is
        // started again to be sure it is still there.
        restartDelayedLeave()
        log("Joined the MatrixRTC session of $roomId", null)
        return eventId
    }

    /**
     * The membership of this device, as it goes on the wire.
     *
     * The expiry grows with every update, so that the membership stays valid for
     * longer than the next update needs.
     */
    private fun membershipContent(expires: Long): MembershipContent = MembershipContent(
        deviceId = deviceId,
        membershipId = memberId,
        expires = expires,
        intent = intent,
        createdTs = createdTs,
        transports = listOfNotNull(transport),
    )

    /** Writes the membership again with a longer expiry. */
    suspend fun refreshExpiry() {
        if (left || membershipEventId == null) return
        // The delayed leave must outlive this update, otherwise the membership would
        // come back to life without a leave that could take it down again.
        restartDelayedLeave()
        expiresIteration++
        val content = membershipContent(DEFAULT_EXPIRE_DURATION_MS * expiresIteration)
        runCatching {
            api.sendStateEvent(roomId, EVENT_MEMBERSHIP, stateKey, content.toJson())
        }.onFailure { log("Could not refresh the membership", it) }
    }

    /** Schedules the leave that ends our membership when we stop renewing it. */
    suspend fun scheduleDelayedLeave(): Boolean {
        val limit = runCatching { api.delayedEventsLimit() }.getOrNull()
        if (limit == null) {
            delayId = null
            return false
        }
        val delay = minOf(DELAYED_LEAVE_DELAY_MS, limit)
        val id = runCatching {
            api.scheduleDelayedLeave(roomId, EVENT_MEMBERSHIP, stateKey, JsonObject(emptyMap()), delay)
        }.onFailure { log("Could not schedule the delayed leave", it) }.getOrNull()
        delayId = id
        return id != null
    }

    /** Pushes the delayed leave further into the future. */
    suspend fun restartDelayedLeave(): Boolean {
        val id = delayId ?: return false
        val restarted = runCatching { api.restartDelayedEvent(id) }
            .onFailure { log("Could not restart the delayed leave", it) }
            .getOrDefault(false)
        if (!restarted) {
            // The delayed leave is gone: either the server sent it already or it was
            // dropped. A new one is scheduled, unless we have left the call already.
            if (!left) scheduleDelayedLeave()
        }
        return restarted
    }

    /** Leaves the session: the delayed leave is sent, or the membership is emptied. */
    suspend fun leave() {
        if (left) return
        left = true
        val id = delayId
        var sent = false
        if (id != null) {
            sent = runCatching { api.sendDelayedEvent(id) }
                .onFailure { log("Could not send the delayed leave", it) }
                .getOrDefault(false)
        }
        if (!sent) {
            // Without the delayed leave the membership has to go now.
            runCatching {
                api.sendStateEvent(roomId, EVENT_MEMBERSHIP, stateKey, JsonObject(emptyMap()))
            }.onFailure { log("Could not leave the MatrixRTC session", it) }
        }
        delayId = null
        membershipEventId = null
        log("Left the MatrixRTC session of $roomId", null)
    }

    /**
     * Sends the notification of the call, unless somebody else is already in it.
     *
     * The first member of a call tells the others about it; the ones that join later
     * only write their membership.
     */
    suspend fun sendNotificationIfFirst(
        otherMembers: List<RtcMember>,
        notificationType: String?,
    ): String? {
        if (otherMembers.isNotEmpty()) return null
        val eventId = membershipEventId ?: return null
        val content = NotificationContent(
            slotId = SLOT_ID_ROOM,
            senderTs = Clock.System.now().toEpochMilliseconds(),
            lifetime = DEFAULT_NOTIFICATION_LIFETIME_MS,
            notificationType = notificationType,
            intent = intent,
            mentionsRoom = true,
            mentionedUserIds = emptyList(),
            relatesToEventId = eventId,
        )
        return runCatching {
            api.sendRoomEvent(roomId, EVENT_NOTIFICATION, txnId(), content.toJson())
        }.onFailure { log("Could not send the call notification", it) }.getOrNull()
    }

    /** Declines a call notification. */
    suspend fun decline(notificationEventId: String): Boolean = runCatching {
        api.sendRoomEvent(roomId, EVENT_DECLINE, txnId(), declineContent(notificationEventId))
        true
    }.onFailure { log("Could not decline the call", it) }.getOrDefault(false)

    /**
     * Keeps the membership alive: the delayed leave is restarted and the expiry is
     * written again now and then.
     */
    fun startKeepingAlive(scope: CoroutineScope): Job = scope.launch {
        while (isActive) {
            delay(DELAYED_LEAVE_RESTART_MS)
            restartDelayedLeave()
        }
    }

    /** Writes the membership again now and then, so that it does not expire. */
    fun startExpiryRefresh(scope: CoroutineScope): Job = scope.launch {
        while (isActive) {
            delay(EXPIRY_REFRESH_MS)
            refreshExpiry()
        }
    }

    private fun txnId(): String = "mtx" + SecureRandom.nextBytes(12).joinToString("") {
        (it.toInt() and 0xff).toString(16).padStart(2, '0')
    }
}
