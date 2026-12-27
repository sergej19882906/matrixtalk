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
import io.ktor.server.response.respondTextWriter
import io.ktor.server.routing.Route
import io.ktor.server.routing.delete
import io.ktor.server.routing.get
import io.ktor.server.routing.post
import io.ktor.server.routing.put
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
 * it is in, the members of a room, the messages of a room, sending a message (as
 * text or as media), reacting, editing, deleting, inviting and a simplified sync.
 *
 * The events of the bot come as a stream (Server-Sent Events) or as the
 * transactions of the Application Service API, so a program does not have to
 * poll the sync.
 */
internal fun Route.botApi(repository: MatrixRepository, token: String, hub: BotEventHub) {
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

        get("/rooms/{roomId}/members") {
            if (!call.authorized(token)) return@get
            val roomId = call.parameters["roomId"].orEmpty()
            val members = repository.getRoomMembersFlow(roomId).first()
            call.respondJson(
                buildJsonObject {
                    put(
                        "chunk",
                        buildJsonArray {
                            members.forEach { member ->
                                add(
                                    buildJsonObject {
                                        put("user_id", member.userId)
                                        member.name?.let { put("displayname", it) }
                                        member.avatarUrl?.let { put("avatar_url", it) }
                                        put("membership", member.membership)
                                        put("power_level", member.powerLevel)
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
            val transactionId = call.parameters["txnId"].orEmpty()
            val content = runCatching {
                json.parseToJsonElement(call.receiveText()).jsonObject
            }.getOrNull()
            val text = content?.get("body")?.jsonPrimitive?.contentOrNull.orEmpty()
            val url = content?.get("url")?.jsonPrimitive?.contentOrNull
            val mimeType = content?.get("mime_type")?.jsonPrimitive?.contentOrNull
            if (text.isBlank() && url == null) {
                call.respond(HttpStatusCode.BadRequest, "The message has no body")
                return@post
            }
            val sent = if (url != null) {
                // A media file that is already uploaded (mxc://).
                repository.sendMediaMessage(
                    roomId = roomId,
                    mxcUrl = url,
                    body = text.ifBlank { "file" },
                    mimeType = mimeType ?: mimeTypeOf(text),
                )
                ""
            } else {
                repository.sendTextMessage(roomId, text)
            }
            // The event id appears in the timeline when the message is delivered.
            val eventId = repository.sentEventId(roomId, text) ?: ""
            call.respondJson(
                buildJsonObject {
                    put("event_id", eventId)
                    put("txn_id", sent.ifBlank { transactionId })
                },
            )
        }

        put("/rooms/{roomId}/send/m.room.message/{txnId}") {
            if (!call.authorized(token)) return@put
            val roomId = call.parameters["roomId"].orEmpty()
            val content = runCatching {
                json.parseToJsonElement(call.receiveText()).jsonObject
            }.getOrNull()
            val eventId = content?.get("event_id")?.jsonPrimitive?.contentOrNull.orEmpty()
            val text = content?.get("body")?.jsonPrimitive?.contentOrNull
                ?: content?.get("m.new_content")?.jsonObject?.get("body")?.jsonPrimitive?.contentOrNull
                .orEmpty()
            if (eventId.isBlank() || text.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, "The edit needs the event and the new body")
                return@put
            }
            repository.editMessage(eventId = eventId, roomId = roomId, newText = text)
            call.respondJson(buildJsonObject { put("event_id", eventId) })
        }

        delete("/rooms/{roomId}/event/{eventId}") {
            if (!call.authorized(token)) return@delete
            val roomId = call.parameters["roomId"].orEmpty()
            val eventId = call.parameters["eventId"].orEmpty()
            if (eventId.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, "The event id is missing")
                return@delete
            }
            repository.deleteMessage(eventId = eventId, roomId = roomId)
            call.respondJson(buildJsonObject { put("event_id", eventId) })
        }

        put("/rooms/{roomId}/send/m.reaction/{txnId}") {
            if (!call.authorized(token)) return@put
            val roomId = call.parameters["roomId"].orEmpty()
            val content = runCatching {
                json.parseToJsonElement(call.receiveText()).jsonObject
            }.getOrNull()
            val relation = content?.get("m.relates_to")?.jsonObject
            val eventId = relation?.get("event_id")?.jsonPrimitive?.contentOrNull.orEmpty()
            val key = relation?.get("key")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (eventId.isBlank() || key.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, "The reaction needs the event and the key")
                return@put
            }
            repository.sendReactionInRoom(roomId = roomId, eventId = eventId, reaction = key)
            call.respondJson(buildJsonObject { put("event_id", eventId) })
        }

        post("/rooms/{roomId}/invite") {
            if (!call.authorized(token)) return@post
            val roomId = call.parameters["roomId"].orEmpty()
            val content = runCatching {
                json.parseToJsonElement(call.receiveText()).jsonObject
            }.getOrNull()
            val userId = content?.get("user_id")?.jsonPrimitive?.contentOrNull.orEmpty()
            if (userId.isBlank()) {
                call.respond(HttpStatusCode.BadRequest, "The user id is missing")
                return@post
            }
            repository.inviteUserToRoom(roomId, userId)
            call.respondJson(buildJsonObject { put("room_id", roomId) })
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

    // The events of the bot as a stream (Server-Sent Events): a program reads
    // them instead of polling the sync.
    get("/_matrix/local/bot/events") {
        if (!call.authorized(token)) return@get
        call.respondTextWriter(contentType = ContentType.Text.EventStream) {
            hub.events.collect { event ->
                append("event: ${event.type}\n")
                append("data: ${event.toJson()}\n")
                append("\n")
                flush()
            }
        }
    }

    // The transactions of the Application Service API: the same events, but as
    // the queue of a homeserver would hand them out.
    get("/_matrix/app/v1/transactions") {
        if (!call.authorized(token)) return@get
        val since = call.request.queryParameters["since"]?.toLongOrNull() ?: 0L
        val timeout = call.request.queryParameters["timeout"]?.toLongOrNull()?.coerceIn(0, 30_000) ?: 0L
        val events = hub.transactionsSince(since, timeout)
        call.respondJson(
            buildJsonObject {
                put("events", buildJsonArray { events.forEach { add(it.content) } })
                put("next_batch", (events.lastOrNull()?.transactionId ?: since).toString())
            },
        )
    }

    // The schema of the API and its documentation.
    get("/_matrix/local/bot/openapi.json") {
        if (!call.authorized(token)) return@get
        call.respondText(BotApiDocs.openApiJson(), ContentType.Application.Json)
    }

    get("/_matrix/local/bot/docs") {
        if (!call.authorized(token)) return@get
        call.respondText(BotApiDocs.docsHtml(), ContentType.Text.Html)
    }
}

private val json = Json { ignoreUnknownKeys = true }

/** The mime type of a file name (the bots name their media). */
private fun mimeTypeOf(name: String): String =
    when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        "mp4" -> "video/mp4"
        "webm" -> "video/webm"
        "mp3" -> "audio/mpeg"
        "ogg" -> "audio/ogg"
        "pdf" -> "application/pdf"
        else -> "application/octet-stream"
    }

/**
 * The id of the event a sent message got.
 *
 * The message goes through the outbox of the client, so its event id is only
 * known when the timeline shows it. The wait is short: the homeserver answers
 * with the send quickly.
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
