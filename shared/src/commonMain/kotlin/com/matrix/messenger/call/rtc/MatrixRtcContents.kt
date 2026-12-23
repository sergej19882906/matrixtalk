package com.matrix.messenger.call.rtc

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** The event type of a MatrixRTC membership in the legacy (state event) form. */
internal const val EVENT_MEMBERSHIP = "org.matrix.msc3401.call.member"

/** The event type of a sticky MatrixRTC membership (MSC4143). */
internal const val EVENT_STICKY_MEMBER = "m.rtc.member"

/** The event type of a sticky membership before MSC4143 was stabilised. */
internal const val EVENT_STICKY_MEMBER_UNSTABLE = "org.matrix.msc4143.rtc.member"

/** The key of the ephemeral map entry inside a sticky membership (MSC4354 addendum). */
internal const val STICKY_KEY = "sticky_key"

/** The query parameter that makes a sent event sticky (MSC4354). */
internal const val STICKY_DURATION_PARAM = "org.matrix.msc4354.sticky_duration_ms"

/** The unstable top-level key of the stickiness in an event (MSC4354). */
internal const val STICKY_EVENT_KEY = "msc4354_sticky"

/** The unstable key of the remaining stickiness in `unsigned` (MSC4354). */
internal const val STICKY_TTL_KEY = "msc4354_sticky_duration_ttl_ms"

/** The recommended stickiness of a MatrixRTC membership: one hour. */
internal const val STICKY_DURATION_MS = 60L * 60 * 1000

/** How often the sticky membership is written again, well ahead of its expiry. */
internal const val STICKY_REFRESH_MS = 30L * 60 * 1000

/** The event type of a call notification (MSC4075). */
internal const val EVENT_NOTIFICATION = "org.matrix.msc4075.rtc.notification"

/** The event type of a call decline (MSC4310). */
internal const val EVENT_DECLINE = "org.matrix.msc4310.rtc.decline"

/** The event type of the slot state event (MSC4143). */
internal const val EVENT_SLOT = "org.matrix.msc4143.rtc.slot"

/** The application of a room wide call. */
internal const val APPLICATION_M_CALL = "m.call"

/** The id of the room wide slot. The state events carry an empty call id instead. */
internal const val SLOT_ROOM = "ROOM"

/** The id of the room wide slot as the other clients name it. */
internal const val SLOT_ID_ROOM = "$APPLICATION_M_CALL#$SLOT_ROOM"

/** The transport type of the legacy LiveKit focus. */
internal const val TRANSPORT_LIVEKIT = "livekit"

/** The transport type of the MSC4195 LiveKit focus. */
internal const val TRANSPORT_M_LIVEKIT = "m.livekit"

/** How long a membership is valid when it does not say otherwise. */
internal const val DEFAULT_EXPIRE_DURATION_MS = 4L * 60 * 60 * 1000

/** The longest lifetime a notification may have (MSC4075). */
internal const val MAX_NOTIFICATION_LIFETIME_MS = 2L * 60 * 1000

/** How far the sender clock may run ahead before the lifetime is measured from the server. */
internal const val MAX_SENDER_TS_AHEAD_MS = 20_000L

/** The lifetime of the notification we send. */
internal const val DEFAULT_NOTIFICATION_LIFETIME_MS = 90_000L

/** How long the server waits before it sends our leave, when it supports delayed events. */
internal const val DELAYED_LEAVE_DELAY_MS = 8_000L

/** How often the delayed leave is restarted, so that it outlives the membership. */
internal const val DELAYED_LEAVE_RESTART_MS = 5_000L

/** How long a restart of the delayed leave may take before it counts as failed. */
internal const val DELAYED_LEAVE_RESTART_TIMEOUT_MS = 2_000L

/** A string of a JSON object, or null when it is missing or not a primitive. */
internal fun JsonObject.stringOrNull(key: String): String? {
    val element = this[key] ?: return null
    if (element is JsonNull || element !is JsonPrimitive) return null
    return element.content
}

/** A number of a JSON object, or null when it is missing or not a number. */
internal fun JsonObject.longOrNull(key: String): Long? {
    val element = this[key] ?: return null
    if (element !is JsonPrimitive) return null
    return element.longOrNull
}

/** A boolean of a JSON object, or null when it is missing or not a boolean. */
internal fun JsonObject.boolOrNull(key: String): Boolean? {
    val element = this[key] ?: return null
    if (element !is JsonPrimitive) return null
    return element.booleanOrNull
}

/** The JSON object at [key], or null when it is missing or not an object. */
internal fun JsonObject.objectOrNull(key: String): JsonObject? = this[key] as? JsonObject

/** The JSON array at [key], or null when it is missing or not an array. */
internal fun JsonObject.arrayOrNull(key: String): JsonArray? = this[key] as? JsonArray

/**
 * A transport of a MatrixRTC session: where the media of the session flows.
 *
 * The legacy form names the focus service (`livekit_service_url`), the MSC4195 form the
 * LiveKit server itself (`url` plus the `server_name` that owns it).
 */
internal data class RtcTransport(
    val type: String,
    val livekitServiceUrl: String? = null,
    val url: String? = null,
    val serverName: String? = null,
) {
    val isLivekit: Boolean get() = type == TRANSPORT_LIVEKIT || type == TRANSPORT_M_LIVEKIT

    /** Whether this transport needs the OpenID token flow of the legacy focus. */
    val usesJwtService: Boolean get() = !livekitServiceUrl.isNullOrBlank()

    companion object {
        fun fromJson(json: JsonObject): RtcTransport? {
            val type = json.stringOrNull("type") ?: return null
            return RtcTransport(
                type = type,
                livekitServiceUrl = json.stringOrNull("livekit_service_url"),
                url = json.stringOrNull("url"),
                serverName = json.stringOrNull("server_name"),
            )
        }

        fun toJson(transport: RtcTransport): JsonObject = buildJsonObject {
            put("type", transport.type)
            transport.livekitServiceUrl?.let { put("livekit_service_url", it) }
            transport.url?.let { put("url", it) }
            transport.serverName?.let { put("server_name", it) }
        }
    }
}

/**
 * The membership of one device in a MatrixRTC session, as it goes on the wire.
 *
 * The fields are the ones of the legacy (MSC3401/4143) state event, which is what the
 * other clients of the compatibility mode read.
 */
internal data class MembershipContent(
    val deviceId: String,
    val membershipId: String,
    val expires: Long,
    val application: String = APPLICATION_M_CALL,
    val callId: String = "",
    val scope: String = "m.room",
    val intent: String? = null,
    val createdTs: Long? = null,
    val transports: List<RtcTransport> = emptyList(),
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("application", application)
        put("call_id", callId)
        put("scope", scope)
        put("device_id", deviceId)
        put("membershipID", membershipId)
        put("expires", expires)
        intent?.let { put("m.call.intent", it) }
        createdTs?.let { put("created_ts", it) }
        put(
            "focus_active",
            buildJsonObject {
                put("type", TRANSPORT_LIVEKIT)
                put("focus_selection", "multi_sfu")
            },
        )
        put("foci_preferred", JsonArray(transports.map { RtcTransport.toJson(it) }))
    }
}

/**
 * A sticky MatrixRTC membership (MSC4143 over MSC4354).
 *
 * Unlike the legacy state event, this is a room message event with a `sticky_key`
 * that forms an ephemeral per-user map: the newest event per key wins, and an event
 * stops counting when its stickiness runs out. [memberId] is random per join and is
 * also the key the media backend's identity is derived from.
 */
internal data class StickyMembership(
    val memberId: String,
    val joined: Boolean,
    val deviceId: String? = null,
    val userId: String? = null,
    val intent: String? = null,
    val transports: List<RtcTransport> = emptyList(),
    val leaveReason: String? = null,
    val slotId: String = SLOT_ID_ROOM,
    val applicationType: String = APPLICATION_M_CALL,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("slot_id", slotId)
        put(
            "member",
            buildJsonObject {
                put("id", memberId)
                put("membership", if (joined) "join" else "leave")
                // The reference implementation keeps these for older clients.
                deviceId?.let { put("device_id", it) }
                userId?.let { put("user_id", it) }
            },
        )
        if (joined) {
            put("application", buildJsonObject { put("type", applicationType) })
            if (transports.isNotEmpty()) {
                put(
                    "transports",
                    buildJsonObject {
                        put("published", JsonArray(transports.map { RtcTransport.toJson(it) }))
                        put("can_subscribe", JsonArray(listOf(JsonPrimitive(TRANSPORT_M_LIVEKIT))))
                    },
                )
            }
            intent?.let { put("m.call.intent", it) }
        } else {
            leaveReason?.let {
                put("leave_reason", buildJsonObject { put("code", it) })
            }
        }
        put(STICKY_KEY, memberId)
    }
}

/** The content of a call notification (MSC4075). */
internal data class NotificationContent(
    val slotId: String,
    val senderTs: Long,
    val lifetime: Long,
    val notificationType: String? = null,
    val intent: String? = null,
    val mentionsRoom: Boolean = true,
    val mentionedUserIds: List<String> = emptyList(),
    val relatesToEventId: String? = null,
) {
    fun toJson(): JsonObject = buildJsonObject {
        put("slot_id", slotId)
        put(
            "m.mentions",
            buildJsonObject {
                put(
                    "user_ids",
                    JsonArray(mentionedUserIds.map { kotlinx.serialization.json.JsonPrimitive(it) }),
                )
                put("room", mentionsRoom)
            },
        )
        notificationType?.let { put("notification_type", it) }
        intent?.let { put("m.call.intent", it) }
        put("sender_ts", senderTs)
        put("lifetime", lifetime)
        relatesToEventId?.let {
            put(
                "m.relates_to",
                buildJsonObject {
                    put("rel_type", "m.reference")
                    put("event_id", it)
                },
            )
        }
    }

    companion object {
        fun fromJson(content: JsonObject): NotificationContent? {
            val slotId = content.stringOrNull("slot_id") ?: return null
            val senderTs = content.longOrNull("sender_ts") ?: return null
            val lifetime = content.longOrNull("lifetime") ?: return null
            val mentions = content.objectOrNull("m.mentions") ?: return null
            val userIds = mentions.arrayOrNull("user_ids")
                ?.mapNotNull { (it as? JsonPrimitive)?.content }
                ?: emptyList()
            return NotificationContent(
                slotId = slotId,
                senderTs = senderTs,
                lifetime = lifetime,
                notificationType = content.stringOrNull("notification_type"),
                intent = content.stringOrNull("m.call.intent"),
                mentionsRoom = mentions.boolOrNull("room") ?: false,
                mentionedUserIds = userIds,
                relatesToEventId = content.objectOrNull("m.relates_to")?.stringOrNull("event_id"),
            )
        }
    }
}

/** The content of a decline (MSC4310): a reference to the notification it declines. */
internal fun declineContent(notificationEventId: String): JsonObject = buildJsonObject {
    put(
        "m.relates_to",
        buildJsonObject {
            put("rel_type", "m.reference")
            put("event_id", notificationEventId)
        },
    )
}

/** The OpenID token of a session, as the focus expects it. */
internal data class OpenIdToken(
    val accessToken: String,
    val tokenType: String,
    val matrixServerName: String,
)

/** What the focus answered: where to connect and with which token. */
internal data class SfuToken(val url: String, val jwt: String)

/** A JSON element as a string, or null when it is not a primitive. */
internal fun JsonElement.asStringOrNull(): String? = (this as? JsonPrimitive)?.content
