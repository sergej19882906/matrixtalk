package com.matrix.messenger.call.bots

import com.matrix.messenger.data.repository.MatrixRepository
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.server.application.ApplicationCall
import io.ktor.server.application.call
import io.ktor.server.request.receiveText
import io.ktor.server.response.respond
import io.ktor.server.response.respondText
import io.ktor.server.routing.Route
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.route
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * The routes of the local Matrix API of the bot.
 *
 * They speak the part of the client-server API a bot needs: who it is, the rooms
 * it is in, the messages of a room, sending a message and a simplified sync.
 */
internal fun Route.botApi(repository: MatrixRepository, token: String) {
    route("/_matrix/client/v3") {
        get("/account/whoami") {
            if (!call.authorized(token)) return@get
            val user = repository.currentUser.first()
            call.respondJson(buildJsonObject { put("user_id", user?.userId.orEmpty()) })
        }

        get("/joined_rooms") {
            if (!call.authorized(token)) return@get
            val rooms = repository.getRoomsFlow().first()
            call.respondJson(
                buildJsonObject {
                    put("joined_rooms", buildJsonArray { rooms.forEach { add(JsonPrimitive(it.roomId)) } })
                },
            )
        }

        get("/rooms") {
            if (!call.authorized(token)) return@get
            val rooms = repository.getRoomsFlow().first()
            call.respondJson(
                buildJsonObject {
                    put(
                        "chunk",
                        buildJsonArray {
                            rooms.forEach { room ->
                                add(
                                    buildJsonObject {
                                        put("room_id", room.roomId)
                                        room.name?.let { put("name", it) }
                                        room.topic?.let { put("topic", it) }
                                        room.avatarUrl?.let { put("avatar_url", it) }
                                        put("num_joined_members", room.membersCount)
                                    },
                                )
                            }
                        },
                    )
                },
            )
        }

        get("/rooms/{roomId}/messages") {
            if (!call.authorized(token)) return@get
            val roomId = call.parameters["roomId"].orEmpty()
            val limit = call.request.queryParameters["limit"]?.toIntOrNull()?.coerceIn(1, 200) ?: 50
            val messages = repository.getMessagesFlow(roomId).first()
            call.respondJson(
                buildJsonObject {
                    // The homeserver sends the newest first; the bot reads them so.
                    put(
                        "chunk",
                        buildJsonArray {
                            messages.takeLast(limit).asReversed().forEach { add(it.toMatrixEvent()) }
                        },
                    )
                },
            )
        }

        post("/rooms/{roomId}/send/m.room.message/{txnId}") {
            if (!call.authorized(token)) return@post
            val roomId = call.parameters["roomId"].orEmpty()
            val text = call.receiveText().let { body ->
                runCatching {
                    json.parseToJsonElement(body).jsonObject["body"]?.jsonPrimitive?.contentOrNull
                }.getOrNull().orEmpty()
            }
            if (text.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, "The message has no body")
                return@post
            }
            val transactionId = runCatching { repository.sendTextMessage(roomId, text) }
                .getOrElse { failure ->
                    call.respond(HttpStatusCode.InternalServerError, "The message was not sent")
                    throw failure
                }
            // The event id appears in the timeline when the message is delivered.
            val eventId = repository.sentEventId(roomId, text) ?: ""
            call.respondJson(
                buildJsonObject {
                    put("event_id", eventId)
                    put("txn_id", transactionId)
                },
            )
        }

        get("/sync") {
            if (!call.authorized(token)) return@get
            // The cursor of the simplified sync is the timestamp of the last event.
            val since = call.request.queryParameters["since"]?.toLongOrNull() ?: 0L
            val rooms = repository.getRoomsFlow().first()
            var newest = since
            val joined = buildJsonObject {
                for (room in rooms) {
                    val messages = repository.getMessagesFlow(room.roomId).first()
                        .filter { it.timestamp > since }
                    if (messages.isEmpty()) continue
                    newest = maxOf(newest, messages.maxOf { it.timestamp })
                    put(
                        room.roomId,
                        buildJsonObject {
                            put(
                                "timeline",
                                buildJsonObject {
                                    put("events", buildJsonArray { messages.forEach { add(it.toMatrixEvent()) } })
                                    put("limited", false)
                                    put("prev_batch", "")
                                },
                            )
                            put("state", buildJsonObject { put("events", buildJsonArray { }) })
                            put("ephemeral", buildJsonObject { put("events", buildJsonArray { }) })
                            put(
                                "unread_notifications",
                                buildJsonObject {
                                    put("notification_count", 0)
                                    put("highlight_count", 0)
                                },
                            )
                        },
                    )
                }
            }
            call.respondJson(
                buildJsonObject {
                    put("next_batch", newest.toString())
                    put("rooms", buildJsonObject { put("join", joined) })
                    put("presence", buildJsonObject { put("events", buildJsonArray { }) })
                    put("account_data", buildJsonObject { put("events", buildJsonArray { }) })
                    put("to_device", buildJsonObject { put("events", buildJsonArray { }) })
                },
            )
        }
    }
}

private val json = Json { ignoreUnknownKeys = true }

/**
 * The id of the event a sent message got.
 *
 * The message goes through the outbox of the client, so its event id is only
 * known when the timeline shows it. The wait is short: the homeserver answers
 * the send quickly.
 */
private suspend fun MatrixRepository.sentEventId(roomId: String, text: String): String? {
    repeat(20) {
        val sent = getMessagesFlow(roomId).first()
            .firstOrNull { it.isMine && it.body == text }
        if (sent != null) return sent.eventId
        delay(150)
    }
    return null
}

/** Whether the request carries the token of the service. */
private suspend fun ApplicationCall.authorized(token: String): Boolean {
    val header = request.headers[HttpHeaders.Authorization].orEmpty()
    if (token.isNotEmpty() && header.removePrefix("Bearer ").trim() == token) return true
    respond(HttpStatusCode.Unauthorized, "The token of the bot is missing or wrong")
    return false
}

/** Answers with a JSON body. */
private suspend fun ApplicationCall.respondJson(body: JsonObject) {
    respondText(Json.encodeToString(JsonObject.serializer(), body), ContentType.Application.Json)
}
