package com.matrix.messenger.call.bots

import com.matrix.messenger.data.model.Message
import com.matrix.messenger.data.model.MessageType
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * The Matrix event of a message, as the local API of the bot returns it.
 *
 * The bot program reads the same shape as the homeserver sends, so a program
 * written against the client-server API works with it unchanged.
 */
internal fun Message.toMatrixEvent(): JsonObject = buildJsonObject {
    put("event_id", eventId)
    put("type", messageType.matrixEventType())
    put("sender", senderId)
    put("origin_server_ts", timestamp)
    put(
        "content",
        buildJsonObject {
            put("msgtype", messageType.matrixMsgType())
            put("body", body)
            mediaUrl?.let { put("url", it) }
            formattedBody?.let { put("formatted_body", it) }
            // The edits of a message travel as a relation to the original one.
            if (isEdited) {
                put(
                    "m.relates_to",
                    buildJsonObject {
                        put("rel_type", "m.replace")
                        put("event_id", eventId)
                    },
                )
            }
        },
    )
}

/** The event of an edited message (m.replace). */
internal fun Message.toEditEvent(): JsonObject = buildJsonObject {
    put("event_id", "$eventId-edit")
    put("type", "m.room.message")
    put("sender", senderId)
    put("origin_server_ts", timestamp)
    put(
        "content",
        buildJsonObject {
            put("msgtype", messageType.matrixMsgType())
            put("body", body)
            put(
                "m.new_content",
                buildJsonObject {
                    put("msgtype", messageType.matrixMsgType())
                    put("body", body)
                },
            )
            put(
                "m.relates_to",
                buildJsonObject {
                    put("rel_type", "m.replace")
                    put("event_id", eventId)
                },
            )
        },
    )
}

/** The event of a deleted message (the redaction of the original one). */
internal fun Message.toRedactionEvent(): JsonObject = buildJsonObject {
    put("event_id", "$eventId-redaction")
    put("type", "m.room.redaction")
    put("sender", senderId)
    put("origin_server_ts", timestamp)
    put(
        "content",
        buildJsonObject {
            put("redacts", eventId)
            put("reason", "deleted")
        },
    )
}

/** The event of a reaction to a message (m.reaction). */
internal fun Message.toReactionEvent(reaction: String): JsonObject = buildJsonObject {
    put("event_id", "$eventId-reaction-$reaction")
    put("type", "m.reaction")
    put("sender", senderId)
    put("origin_server_ts", timestamp)
    put(
        "content",
        buildJsonObject {
            put(
                "m.relates_to",
                buildJsonObject {
                    put("rel_type", "m.annotation")
                    put("event_id", eventId)
                    put("key", reaction)
                },
            )
        },
    )
}

/** The event type of a message of the client. */
internal fun MessageType.matrixEventType(): String = when (this) {
    MessageType.STICKER -> "m.sticker"
    MessageType.VERIFICATION_REQUEST -> "m.key.verification.request"
    MessageType.CALL -> "m.call.invite"
    else -> "m.room.message"
}

/** The msgtype of a message of the client. */
internal fun MessageType.matrixMsgType(): String = when (this) {
    MessageType.EMOTE -> "m.emote"
    MessageType.IMAGE -> "m.image"
    MessageType.VIDEO -> "m.video"
    MessageType.AUDIO -> "m.audio"
    MessageType.VOICE_BROADCAST -> "m.audio"
    MessageType.FILE -> "m.file"
    MessageType.STICKER -> "m.sticker"
    MessageType.LOCATION -> "m.location"
    else -> "m.text"
}
