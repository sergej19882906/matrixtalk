package com.matrix.messenger.data.repository

import com.matrix.messenger.call.rtc.EVENT_MEMBERSHIP
import com.matrix.messenger.call.rtc.EVENT_STICKY_MEMBER
import com.matrix.messenger.call.rtc.MatrixRtcApi
import com.matrix.messenger.call.rtc.MatrixRtcSession
import com.matrix.messenger.call.rtc.RtcMember
import com.matrix.messenger.call.rtc.RtcTransport
import com.matrix.messenger.call.rtc.STICKY_DURATION_MS
import com.matrix.messenger.call.rtc.StickyMemberMap
import com.matrix.messenger.call.rtc.TRANSPORT_LIVEKIT
import com.matrix.messenger.call.rtc.TRANSPORT_M_LIVEKIT
import com.matrix.messenger.data.call.StickyMemberEventContent
import com.matrix.messenger.data.model.IceServer
import net.folivo.trixnity.client.store.TimelineEvent
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.folivo.trixnity.client.MatrixClient
import net.folivo.trixnity.client.room
import net.folivo.trixnity.client.room.toFlowList
import net.folivo.trixnity.core.model.RoomId

/**
 * MatrixRTC domain of [MatrixRepositoryImpl], extracted as part of the god-class
 * decomposition: TURN discovery, the focus HTTP client, session member reading
 * (legacy + MSC4143 sticky) and transport resolution. All client access goes
 * through the [client] provider so the delegate follows account switches; the
 * repository keeps owning the live session itself (join/leave bookkeeping).
 */
internal class RtcDomain(
    private val client: () -> MatrixClient?,
    private val pageSizeFor: (String) -> MutableStateFlow<Int>,
) {

    private var turnServersCache: Pair<Long, List<IceServer>>? = null

    /** The client of the focus: it is not the homeserver and must not see the access token. */
    private var focusHttpClient: HttpClient? = null

    /** Trixnity 4.9.2 has no VoIP API client; baseClient already carries base URL and auth. */
    suspend fun getTurnServers(): List<IceServer> {
        val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
        turnServersCache?.let { (expiresAt, servers) ->
            if (now < expiresAt) return servers
        }
        val c = client() ?: return emptyList()
        return runCatching {
            val response: TurnServerResponse =
                c.api.httpClient.baseClient.get("/_matrix/client/v3/voip/turnServer").body()
            val servers = if (response.uris.isEmpty()) {
                emptyList()
            } else {
                listOf(IceServer(response.uris, response.username, response.password))
            }
            val ttlMs = (if (response.ttl > 0) response.ttl else DEFAULT_TURN_TTL_SECONDS) * 1000
            turnServersCache = (now + ttlMs) to servers
            servers
        }.getOrDefault(emptyList())
    }

    /** The requests of a MatrixRTC session, for the running account. */
    suspend fun api(c: MatrixClient): MatrixRtcApi {
        val focus = focusHttpClient ?: run {
            val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
            createProxyHttpClientFactory(proxy).invoke {}.also { focusHttpClient = it }
        }
        return MatrixRtcApi(c.api.httpClient.baseClient, focus)
    }

    fun clearCaches() {
        turnServersCache = null
    }

    /** The transport the session uses: the one of the homeserver, else the one of the members. */
    suspend fun resolveRtcTransport(
        api: MatrixRtcApi,
        roomId: String,
        c: MatrixClient,
    ): RtcTransport? {
        MatrixRtcSession.preferredTransport(api.transports())?.let { return it }
        val fromMembers = readRtcMembers(api, roomId, c).flatMap { it.transports }
        return MatrixRtcSession.preferredTransport(fromMembers)
    }

    /** The members of the room call, from the room state and the sticky map. */
    suspend fun readRtcMembers(api: MatrixRtcApi, roomId: String, c: MatrixClient): List<RtcMember> {
        val joined = joinedUserIds(c, roomId)
        val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
        val legacy = MatrixRtcSession.collectMembers(
            events = api.stateEvents(roomId, EVENT_MEMBERSHIP),
            joinedUserIds = joined,
            now = now,
        )
        val sticky = readStickyMembers(c, roomId, joined, now)
        // One device may be listed by both forms: the newer event wins.
        return (legacy + sticky)
            .groupBy { it.userId to it.deviceId }
            .map { (_, sameDevice) -> sameDevice.maxBy { it.originServerTs } }
            .sortedBy { it.createdTs }
    }

    /**
     * The sticky memberships (MSC4143) found in the room timeline.
     *
     * Trixnity 4.9.2 does not expose the sticky section of the sync response, so
     * only events that reached the timeline are seen; the sticky object is not part
     * of the event model either, hence the recommended one-hour lifetime is assumed.
     */
    private suspend fun readStickyMembers(
        c: MatrixClient,
        roomId: String,
        joined: Set<String>,
        now: Long,
    ): List<RtcMember> {
        val rId = RoomId(roomId)
        val events: List<TimelineEvent> = runCatching {
            c.room.getLastTimelineEvents(rId)
                .toFlowList(pageSizeFor(roomId)).firstOrNull().orEmpty()
                .mapNotNull { it.firstOrNull() }
        }.getOrNull() ?: return emptyList()
        val raw = events.mapNotNull { timelineEvent ->
            val content = timelineEvent.content as? StickyMemberEventContent
                ?: return@mapNotNull null
            buildJsonObject {
                put("event_id", timelineEvent.event.id.full)
                put("sender", timelineEvent.event.sender.full)
                put("type", EVENT_STICKY_MEMBER)
                put("origin_server_ts", timelineEvent.event.originTimestamp)
                put("content", content.raw)
                put("sticky", buildJsonObject { put("duration_ms", STICKY_DURATION_MS) })
            }
        }
        return StickyMemberMap.members(raw, joined, now)
    }

    /**
     * The transport as it goes into our membership.
     *
     * The LiveKit transports are published under the legacy type, so that the clients
     * that only know it can read our membership.
     */
    fun publishedTransport(transport: RtcTransport): RtcTransport =
        if (transport.type == TRANSPORT_M_LIVEKIT) transport.copy(type = TRANSPORT_LIVEKIT) else transport

    companion object {
        const val DEFAULT_TURN_TTL_SECONDS = 300L
    }
}
