package com.matrix.messenger.call.rtc

import com.matrix.messenger.platform.sha256UnpaddedBase64
import kotlinx.serialization.json.JsonObject

/**
 * One member of a MatrixRTC session, as the room state describes it.
 *
 * A member is one device: the same user may be in the call from several devices, and
 * every device writes its own membership.
 */
internal data class RtcMember(
    val userId: String,
    val deviceId: String,
    val memberId: String,
    val slotId: String,
    val intent: String?,
    val transports: List<RtcTransport>,
    val createdTs: Long,
    val expiresAt: Long,
    val eventId: String?,
    val originServerTs: Long,
    val stateKey: String,
    /** Whether the membership is of the MSC4143 form (a sticky member event). */
    val isSticky: Boolean = false,
) {
    /** Whether the membership is still valid at [now]. */
    fun isExpired(now: Long): Boolean = expiresAt <= now

    /** The identity the media backend knows this member by. */
    val backendIdentity: String get() = "$userId:$deviceId"
}

/**
 * The rules of a MatrixRTC session that need no network: how a membership looks, when
 * it expires and whether a notification is meant for us.
 */
internal object MatrixRtcSession {

    /**
     * The state key of our membership: `@user:server_DEVICE_m.call`.
     *
     * The leading underscore is what the older room versions need; the room versions
     * of MSC3757 and MSC3779 take the key as it is.
     */
    fun membershipStateKey(userId: String, deviceId: String, roomVersion: String): String {
        val key = "${userId}_${deviceId}_$APPLICATION_M_CALL"
        return if (usesPlainStateKey(roomVersion)) key else "_$key"
    }

    private fun usesPlainStateKey(roomVersion: String): Boolean =
        roomVersion.startsWith("org.matrix.msc3757") || roomVersion.startsWith("org.matrix.msc3779")

    /** The slot a membership belongs to; the room call keeps the id `m.call#ROOM`. */
    fun slotIdOf(application: String, callId: String): String {
        val id = if (application == APPLICATION_M_CALL && callId.isEmpty()) SLOT_ROOM else callId
        return "$application#$id"
    }

    /**
     * Reads a membership out of a state event.
     *
     * Returns null for everything that is not a membership of a session: an empty
     * content (the leave), an event of another application or a malformed one.
     */
    fun parseMembership(event: JsonObject): RtcMember? {
        val content = event.objectOrNull("content") ?: return null
        val application = content.stringOrNull("application") ?: return null
        val callId = content.stringOrNull("call_id") ?: return null
        val deviceId = content.stringOrNull("device_id") ?: return null
        val focusActive = content.objectOrNull("focus_active") ?: return null
        focusActive.stringOrNull("type") ?: return null
        val foci = content.arrayOrNull("foci_preferred")
        if (foci != null) {
            for (element in foci) {
                val transport = element as? JsonObject ?: return null
                transport.stringOrNull("type") ?: return null
            }
        }
        val sender = event.stringOrNull("sender") ?: return null
        val originServerTs = event.longOrNull("origin_server_ts") ?: 0L
        val createdTs = content.longOrNull("created_ts") ?: originServerTs
        val expires = content.longOrNull("expires") ?: DEFAULT_EXPIRE_DURATION_MS
        return RtcMember(
            userId = sender,
            deviceId = deviceId,
            memberId = content.stringOrNull("membershipID") ?: "$sender:$deviceId",
            slotId = slotIdOf(application, callId),
            intent = content.stringOrNull("m.call.intent"),
            transports = foci?.mapNotNull { element ->
                (element as? JsonObject)?.let { RtcTransport.fromJson(it) }
            } ?: emptyList(),
            createdTs = createdTs,
            expiresAt = createdTs + expires,
            eventId = event.stringOrNull("event_id"),
            originServerTs = originServerTs,
            stateKey = event.stringOrNull("state_key") ?: "",
            isSticky = false,
        )
    }

    /**
     * The members of the room call that are still there.
     *
     * A membership of a user who left the room, of another slot or of another
     * application does not count, and neither does an expired one.
     */
    fun collectMembers(
        events: List<JsonObject>,
        joinedUserIds: Set<String>,
        now: Long,
    ): List<RtcMember> = events.mapNotNull { parseMembership(it) }
        .filter { it.slotId == SLOT_ID_ROOM }
        .filter { it.userId in joinedUserIds }
        .filter { !it.isExpired(now) }
        .sortedBy { it.createdTs }

    /**
     * When a notification stops being valid.
     *
     * The lifetime runs from the sender's clock, unless that clock runs more than 20
     * seconds ahead of the server, in which case it runs from the server's time. Either
     * way the notification lives at most two minutes.
     */
    fun notificationExpiry(notification: NotificationContent, originServerTs: Long, now: Long): Long {
        val basis = if (notification.senderTs - originServerTs > MAX_SENDER_TS_AHEAD_MS) {
            originServerTs
        } else {
            notification.senderTs
        }
        return minOf(basis + notification.lifetime, now + MAX_NOTIFICATION_LIFETIME_MS)
    }

    /** The reasons a notification may be ignored. */
    internal enum class NotificationVerdict {
        /** The notification invites us into the call. */
        ACTIONABLE,

        /** We sent it ourselves. */
        OWN_NOTIFICATION,

        /** The notification is for another slot. */
        OTHER_SLOT,

        /** The slot of the notification is closed. */
        SLOT_CLOSED,

        /** The notification has run out. */
        EXPIRED,

        /** The notification does not mention us. */
        NOT_MENTIONED,

        /** We are already in the call. */
        ALREADY_JOINED,

        /** We left the call after the notification was sent. */
        LEFT_AFTER,

        /** We declined the notification. */
        DECLINED,

        /** The notification is malformed. */
        MALFORMED,
    }

    /** What we know about the call when a notification arrives. */
    internal data class NotificationContext(
        /** Our own user id. */
        val ourUserId: String,
        /** The time the notification is checked at. */
        val now: Long,
        /** The `origin_server_ts` of the notification event. */
        val originServerTs: Long,
        /** Whether we are already a member of the slot. */
        val alreadyJoined: Boolean,
        /** Whether we left the slot after the notification was sent. */
        val leftAfter: Boolean,
        /** Whether we declined this notification. */
        val declined: Boolean,
        /** Whether the slot of the call is closed; null when the room has no slot event. */
        val slotClosed: Boolean? = null,
    )

    /**
     * Whether a notification invites us into the call, and why not when it does not.
     *
     * The rules are those of MSC4075: the notification must be meant for us, must not
     * have run out and must not be one we have already answered.
     */
    fun judgeNotification(
        notification: NotificationContent,
        sender: String,
        context: NotificationContext,
    ): NotificationVerdict {
        if (sender == context.ourUserId) return NotificationVerdict.OWN_NOTIFICATION
        if (notification.slotId != SLOT_ID_ROOM) return NotificationVerdict.OTHER_SLOT
        if (context.slotClosed == true) return NotificationVerdict.SLOT_CLOSED
        if (context.now >= notificationExpiry(notification, context.originServerTs, context.now)) {
            return NotificationVerdict.EXPIRED
        }
        val mentionsUser = context.ourUserId in notification.mentionedUserIds
        if (!mentionsUser && !notification.mentionsRoom) return NotificationVerdict.NOT_MENTIONED
        if (context.alreadyJoined) return NotificationVerdict.ALREADY_JOINED
        if (context.leftAfter) return NotificationVerdict.LEFT_AFTER
        if (context.declined) return NotificationVerdict.DECLINED
        return NotificationVerdict.ACTIONABLE
    }

    /**
     * The identities a member may have on the media backend.
     *
     * The legacy focus names the participant `user:device`; the MSC4195 focus names it
     * after the hash of the user and the member id.
     */
    fun mediaIdentities(userId: String, deviceId: String, memberId: String): List<String> {
        val legacy = "$userId:$deviceId"
        val hashed = runCatching {
            sha256UnpaddedBase64("[\"$userId\",\"$memberId\"]".encodeToByteArray())
        }.getOrNull()
        return listOfNotNull(legacy, hashed)
    }

    /**
     * The transport a session uses, as the members name it.
     *
     * The MSC4195 form is preferred: it names the LiveKit server and lets the homeserver
     * hand out the token, while the legacy form needs a focus service of its own.
     */
    fun preferredTransport(transports: List<RtcTransport>): RtcTransport? =
        transports.firstOrNull { it.isLivekit && !it.url.isNullOrBlank() }
            ?: transports.firstOrNull { it.isLivekit && !it.livekitServiceUrl.isNullOrBlank() }
}

/**
 * The ephemeral map of sticky memberships (the addendum of MSC4354, used by MSC4143).
 *
 * Every sticky event carries a `sticky_key` in its content and lives for a bounded
 * time. The current value of a key is the event with the highest intended expiry
 * (`origin_server_ts + sticky duration`), ties broken by the event id. A leave is an
 * ordinary update with the same key, so it overwrites the join.
 */
internal object StickyMemberMap {
    /** Servers clamp the stickiness of an event to one hour. */
    const val MAX_STICKY_MS = 3_600_000L

    /** One sticky event reduced to what the map needs. */
    data class Entry(
        val eventId: String,
        val sender: String,
        val type: String,
        val stickyKey: String,
        val originServerTs: Long,
        val expiresAt: Long,
        val content: JsonObject,
    )

    /**
     * Reads a room event. The server's remaining lifetime wins over the event's own
     * duration when present (it accounts for clock skew); otherwise the duration is
     * clamped to [MAX_STICKY_MS].
     */
    fun entryOf(event: JsonObject, now: Long): Entry? {
        val sender = event.stringOrNull("sender") ?: return null
        val type = event.stringOrNull("type") ?: return null
        val content = event.objectOrNull("content") ?: return null
        val stickyKey = content.stringOrNull("sticky_key")
            ?: content.stringOrNull("org.matrix.msc4354.sticky_key") ?: return null
        val originServerTs = event.longOrNull("origin_server_ts") ?: 0L
        val remaining = event.objectOrNull("unsigned")?.longOrNull("msc4354_sticky_duration_ttl_ms")
        val duration = event.objectOrNull("sticky")?.longOrNull("duration_ms")
            ?: event.objectOrNull("msc4354_sticky")?.longOrNull("duration_ms")
        val expiresAt = when {
            remaining != null -> now + remaining
            duration != null && duration > 0 -> originServerTs + minOf(duration, MAX_STICKY_MS)
            else -> return null
        }
        return Entry(
            eventId = event.stringOrNull("event_id").orEmpty(),
            sender = sender,
            type = type,
            stickyKey = stickyKey,
            originServerTs = originServerTs,
            expiresAt = expiresAt,
            content = content,
        )
    }

    /** The current entries: per (sender, type, key) one winner, expired entries dropped. */
    fun reduce(events: List<JsonObject>, now: Long): Map<String, Entry> {
        val best = mutableMapOf<String, Entry>()
        for (event in events) {
            val entry = entryOf(event, now) ?: continue
            if (entry.expiresAt <= now) continue
            val key = "${entry.sender}|${entry.type}|${entry.stickyKey}"
            val current = best[key]
            if (current == null ||
                entry.expiresAt > current.expiresAt ||
                (entry.expiresAt == current.expiresAt && entry.eventId > current.eventId)
            ) {
                best[key] = entry
            }
        }
        return best
    }

    /** The joined members of the reduced map. */
    fun members(events: List<JsonObject>, joinedUserIds: Set<String>, now: Long): List<RtcMember> =
        reduce(events, now).values.mapNotNull { it.toMember() }
            .filter { it.userId in joinedUserIds }
            .sortedBy { it.createdTs }

    private fun Entry.toMember(): RtcMember? {
        val member = content.objectOrNull("member") ?: return null
        if (member.stringOrNull("membership") != "join") return null
        val memberId = member.stringOrNull("id") ?: return null
        val application = content.objectOrNull("application")?.stringOrNull("type") ?: APPLICATION_M_CALL
        val slotId = content.stringOrNull("slot_id") ?: return null
        if (application != APPLICATION_M_CALL || slotId != SLOT_ID_ROOM) return null
        val transports = content.objectOrNull("transports")?.arrayOrNull("published")
            ?.mapNotNull { (it as? JsonObject)?.let(RtcTransport::fromJson) }
            .orEmpty()
        return RtcMember(
            userId = sender,
            deviceId = member.stringOrNull("device_id").orEmpty(),
            memberId = memberId,
            slotId = slotId,
            intent = content.stringOrNull("m.call.intent"),
            transports = transports,
            createdTs = originServerTs,
            expiresAt = expiresAt,
            eventId = eventId,
            originServerTs = originServerTs,
            stateKey = "",
            isSticky = true,
        )
    }
}
