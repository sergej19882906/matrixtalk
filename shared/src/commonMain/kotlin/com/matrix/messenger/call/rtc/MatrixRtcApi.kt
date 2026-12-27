package com.matrix.messenger.call.rtc

import io.ktor.client.HttpClient
import io.ktor.client.plugins.ClientRequestException
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import de.connect2x.trixnity.core.MatrixServerException
import io.ktor.http.encodeURLPathPart
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import de.connect2x.trixnity.crypto.core.SecureRandom

/** A MatrixRTC request failed: the homeserver or the focus refused it. */
internal class MatrixRtcException(
    message: String,
    val status: Int = 0,
    val errcode: String = "",
) : Exception(message)

/**
 * The MatrixRTC requests of a session: the memberships in the room state, the delayed
 * leave of MSC4140, the transports the homeserver offers and the tokens of the focus.
 */
internal class MatrixRtcApi(
    /** The client of the homeserver: it carries the access token and the server address. */
    private val homeserver: HttpClient,
    /** The client of the focus, which is not the homeserver and must not see its token. */
    private val focus: HttpClient,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ---- the room state ----

    /**
     * The state events of one type in the room, as the server has them.
     *
     * A room without a call has no such event: the server answers 404
     * ("Event not found"), which is not an error but an empty room state.
     * The Ktor client throws on it, so it is caught here.
     */
    suspend fun stateEvents(roomId: String, eventType: String): List<JsonObject> {
        val path = "/_matrix/client/v3/rooms/${roomId.encodeURLPathPart()}/state/${eventType.encodeURLPathPart()}"
        try {
            val response = homeserver.get(path)
            // The same answer, when the client passes it through.
            if (response.status.value == 404) return emptyList()
            if (!response.status.isSuccess()) throw response.readError()
            val element = runCatching { json.parseToJsonElement(response.bodyAsText()) }.getOrNull()
            return (element as? JsonArray)?.mapNotNull { it as? JsonObject } ?: emptyList()
        } catch (failure: MatrixServerException) {
            // Trixnity 5 decodes error responses itself and throws MatrixServerException,
            // sometimes only when the response body is consumed.
            if (failure.statusCode == HttpStatusCode.NotFound) return emptyList()
            throw failure
        } catch (failure: ClientRequestException) {
            // Plain Ktor clients (including the focus) throw ClientRequestException instead.
            if (failure.response.status == HttpStatusCode.NotFound) return emptyList()
            throw failure
        }
    }

    /** Writes a state event and returns its event id. */
    suspend fun sendStateEvent(roomId: String, eventType: String, stateKey: String, content: JsonObject): String {
        val path = "/_matrix/client/v3/rooms/${roomId.encodeURLPathPart()}/state/" +
            "${eventType.encodeURLPathPart()}/${stateKey.encodeURLPathPart()}"
        val response = homeserver.put(path) {
            contentType(ContentType.Application.Json)
            setBody(content.toString())
        }
        return response.readEventId()
    }

    /** Sends a room message event and returns its event id. */
    suspend fun sendRoomEvent(roomId: String, eventType: String, txnId: String, content: JsonObject): String {
        val path = "/_matrix/client/v3/rooms/${roomId.encodeURLPathPart()}/send/" +
            "${eventType.encodeURLPathPart()}/${txnId.encodeURLPathPart()}"
        val response = homeserver.put(path) {
            contentType(ContentType.Application.Json)
            setBody(content.toString())
        }
        return response.readEventId()
    }

    // ---- the delayed leave (MSC4140) ----

    /**
     * Schedules the leave of our membership.
     *
     * The server answers with the id of the delayed event; null when it does not
     * support delayed events at all.
     */
    suspend fun scheduleDelayedLeave(
        roomId: String,
        eventType: String,
        stateKey: String,
        content: JsonObject,
        delayMs: Long,
    ): String? {
        // The unstable endpoint of MSC4140 is the one that carries the content of the
        // delayed event; the stable one only delays a state event that is sent anyway.
        val unstablePath = "/_matrix/client/unstable/org.matrix.msc4140/rooms/" +
            "${roomId.encodeURLPathPart()}/delayed_event/${eventType.encodeURLPathPart()}/${txnId()}"
        val body = buildJsonObject {
            put("delay_ms", delayMs)
            put("state_key", stateKey)
            put("content", content)
        }
        val unstable = runCatching {
            homeserver.put(unstablePath) {
                contentType(ContentType.Application.Json)
                setBody(body.toString())
            }
        }.getOrNull()
        if (unstable != null) {
            if (unstable.status.isSuccess()) {
                return unstable.readJson()["delay_id"]?.jsonPrimitive?.content
            }
            // The server does not know the unstable endpoint; the stable one may still work.
            if (unstable.status.value != 404 && unstable.status.value != 400) {
                throw unstable.readError()
            }
        }
        val stablePath = "/_matrix/client/v3/rooms/${roomId.encodeURLPathPart()}/state/" +
            "${eventType.encodeURLPathPart()}/${stateKey.encodeURLPathPart()}" +
            "?org.matrix.msc4140.delay=$delayMs"
        val stable = runCatching {
            homeserver.put(stablePath) {
                contentType(ContentType.Application.Json)
                setBody(content.toString())
            }
        }.getOrNull() ?: return null
        if (!stable.status.isSuccess()) return null
        return stable.readJson()["delay_id"]?.jsonPrimitive?.content
    }

    /** Whether the homeserver may schedule delayed events, and how long they may live. */
    suspend fun delayedEventsLimit(): Long? {
        val response = runCatching { homeserver.get("/_matrix/client/v3/capabilities") }.getOrNull()
            ?: return null
        if (!response.status.isSuccess()) return null
        val capabilities = response.readJson()["capabilities"] as? JsonObject ?: return null
        val delayed = capabilities["org.matrix.msc4140.delayed_events"] as? JsonObject ?: return null
        val maxDelay = delayed["max_delay_ms"]?.jsonPrimitive?.content?.toLongOrNull() ?: return null
        return if (maxDelay > 0) maxDelay else null
    }

    /** Restarts the delayed leave, so that it outlives the next membership update. */
    suspend fun restartDelayedEvent(delayId: String): Boolean = manageDelayedEvent(delayId, "restart")

    /** Drops the delayed leave; the membership is left without it. */
    suspend fun cancelDelayedEvent(delayId: String): Boolean = manageDelayedEvent(delayId, "cancel")

    /** Asks the server to send the delayed leave now. */
    suspend fun sendDelayedEvent(delayId: String): Boolean = manageDelayedEvent(delayId, "send")

    private suspend fun manageDelayedEvent(delayId: String, action: String): Boolean {
        val paths = listOf(
            "/_matrix/client/v1/delayed_events/${delayId.encodeURLPathPart()}/$action",
            "/_matrix/client/unstable/org.matrix.msc4140/delayed_events/${delayId.encodeURLPathPart()}/$action",
        )
        for (path in paths) {
            val response = runCatching {
                homeserver.post(path) {
                    contentType(ContentType.Application.Json)
                    setBody("{}")
                }
            }.getOrNull() ?: continue
            if (response.status.isSuccess()) return true
            // The endpoint is unknown; the next form may know it.
            if (response.status.value != 404) return false
        }
        return false
    }

    // ---- sticky events (MSC4354) ----

    /**
     * Whether the homeserver implements sticky events. Servers ignore the query
     * parameter otherwise, which would leave never-expiring events behind, so the
     * feature is only used when it is advertised.
     */
    suspend fun supportsStickyEvents(): Boolean {
        val response = runCatching { homeserver.get("/_matrix/client/v3/versions") }.getOrNull() ?: return false
        if (!response.status.isSuccess()) return false
        val unstable = response.readJson()["unstable_features"] as? JsonObject ?: return false
        return unstable["org.matrix.msc4354"]?.jsonPrimitive?.content?.toBoolean() == true
    }

    /**
     * Sends a sticky room event (MSC4354): the server keeps it deliverable to the
     * joined members for [stickyDurationMs], regardless of the timeline window,
     * and the event expires afterwards.
     */
    suspend fun sendStickyRoomEvent(
        roomId: String,
        eventType: String,
        txnId: String,
        content: JsonObject,
        stickyDurationMs: Long,
    ): String {
        val path = "/_matrix/client/v3/rooms/${roomId.encodeURLPathPart()}/send/" +
            "${eventType.encodeURLPathPart()}/${txnId.encodeURLPathPart()}?$STICKY_DURATION_PARAM=$stickyDurationMs"
        val response = homeserver.put(path) {
            contentType(ContentType.Application.Json)
            setBody(content.toString())
        }
        return response.readEventId()
    }

    /**
     * Schedules the sticky leave as a delayed event (MSC4140 + MSC4354): the body
     * carries the content and the sticky duration instead of a state key.
     */
    suspend fun scheduleDelayedStickyLeave(
        roomId: String,
        eventType: String,
        content: JsonObject,
        delayMs: Long,
        stickyDurationMs: Long,
    ): String? {
        val body = buildJsonObject {
            put("delay_ms", delayMs)
            put("content", content)
            put(STICKY_DURATION_PARAM, stickyDurationMs)
        }
        val paths = listOf(
            "/_matrix/client/unstable/org.matrix.msc4140/rooms/${roomId.encodeURLPathPart()}/delayed_event/" +
                "${eventType.encodeURLPathPart()}/${txnId()}",
            "/_matrix/client/v3/rooms/${roomId.encodeURLPathPart()}/delayed_event/" +
                "${eventType.encodeURLPathPart()}/${txnId()}",
        )
        for (path in paths) {
            val response = runCatching {
                homeserver.put(path) {
                    contentType(ContentType.Application.Json)
                    setBody(body.toString())
                }
            }.getOrNull() ?: continue
            if (response.status.isSuccess()) {
                return response.readJson()["delay_id"]?.jsonPrimitive?.content
            }
            if (response.status.value != 404 && response.status.value != 400) return null
        }
        return null
    }

    // ---- the transports ----

    /** The transports the homeserver offers for MatrixRTC sessions. */
    suspend fun transports(): List<RtcTransport> {
        val response = runCatching { homeserver.get("/_matrix/client/v1/rtc/transports") }.getOrNull()
            ?: return emptyList()
        if (!response.status.isSuccess()) return emptyList()
        val body = response.readJson()
        val list = body["transports"] as? JsonArray ?: body["rtc_transports"] as? JsonArray ?: return emptyList()
        return list.mapNotNull { element -> (element as? JsonObject)?.let { RtcTransport.fromJson(it) } }
    }

    // ---- the tokens ----

    /** An OpenID token of our user, which the focus service verifies. */
    suspend fun openIdToken(userId: String): OpenIdToken {
        val path = "/_matrix/client/v3/user/${userId.encodeURLPathPart()}/openid/request_token"
        val response = homeserver.post(path) {
            contentType(ContentType.Application.Json)
            setBody("{}")
        }
        val body = response.readJson()
        val accessToken = body["access_token"]?.jsonPrimitive?.content
            ?: throw MatrixRtcException("The homeserver did not return an OpenID token")
        return OpenIdToken(
            accessToken = accessToken,
            tokenType = body["token_type"]?.jsonPrimitive?.content ?: "Bearer",
            matrixServerName = body["matrix_server_name"]?.jsonPrimitive?.content ?: "",
        )
    }

    /** The token of the MSC4195 flow: the homeserver asks the LiveKit server for it. */
    suspend fun livekitToken(
        url: String,
        serverName: String?,
        roomId: String,
        slotId: String,
        memberId: String,
    ): String {
        val body = buildJsonObject {
            put("url", url)
            put("room_id", roomId)
            put("slot_id", slotId)
            put("member_id", memberId)
            serverName?.takeIf { it.isNotBlank() }?.let { put("server_name", it) }
        }
        val response = homeserver.post("/_matrix/client/v1/rtc/livekit/get_token") {
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val jwt = response.readJson()["jwt"]?.jsonPrimitive?.content
            ?: throw MatrixRtcException("The homeserver did not return a LiveKit token")
        return jwt
    }

    /** The token of the legacy flow: the focus service mints it for our OpenID token. */
    suspend fun jwtServiceToken(
        serviceUrl: String,
        roomId: String,
        deviceId: String,
        openIdToken: OpenIdToken,
    ): SfuToken {
        val base = serviceUrl.trimEnd('/')
        val body = buildJsonObject {
            put("room", roomId)
            put(
                "openid_token",
                buildJsonObject {
                    put("access_token", openIdToken.accessToken)
                    put("token_type", openIdToken.tokenType)
                    put("matrix_server_name", openIdToken.matrixServerName)
                },
            )
            put("device_id", deviceId)
        }
        val response = focus.post("$base/sfu/get") {
            contentType(ContentType.Application.Json)
            setBody(body.toString())
        }
        val answer = response.readJson()
        val url = answer["url"]?.jsonPrimitive?.content
            ?: throw MatrixRtcException("The focus did not return a LiveKit address")
        val jwt = answer["jwt"]?.jsonPrimitive?.content
            ?: throw MatrixRtcException("The focus did not return a LiveKit token")
        return SfuToken(url, jwt)
    }

    // ---- helpers ----

    private suspend fun HttpResponse.readJson(): JsonObject {
        if (!status.isSuccess()) throw readError()
        val text = bodyAsText()
        val element = runCatching { json.parseToJsonElement(text) }.getOrNull()
        return element as? JsonObject ?: JsonObject(emptyMap())
    }

    private suspend fun HttpResponse.readEventId(): String {
        val body = readJson()
        return body["event_id"]?.jsonPrimitive?.content.orEmpty()
    }

    private suspend fun HttpResponse.readError(): MatrixRtcException {
        val text = runCatching { bodyAsText() }.getOrDefault("")
        val errcode = runCatching {
            json.parseToJsonElement(text).let { element ->
                (element as? JsonObject)?.get("errcode")?.jsonPrimitive?.content
            }
        }.getOrNull().orEmpty()
        return MatrixRtcException(
            message = "The request failed with ${status.value} ${status.description}" +
                if (errcode.isNotEmpty()) " ($errcode)" else "",
            status = status.value,
            errcode = errcode,
        )
    }

    private fun txnId(): String = "mtx" + SecureRandom.nextBytes(12).joinToString("") {
        (it.toInt() and 0xff).toString(16).padStart(2, '0')
    }
}
