package com.matrix.messenger.data.repository

import com.matrix.messenger.call.rtc.EVENT_MEMBERSHIP
import com.matrix.messenger.call.rtc.EVENT_STICKY_MEMBER
import com.matrix.messenger.call.rtc.MatrixRtcApi
import com.matrix.messenger.call.rtc.MatrixRtcSession
import com.matrix.messenger.call.rtc.RtcMember
import com.matrix.messenger.call.rtc.STICKY_DURATION_MS
import com.matrix.messenger.call.rtc.StickyMemberMap
import com.matrix.messenger.call.rtc.TRANSPORT_LIVEKIT
import com.matrix.messenger.call.rtc.TRANSPORT_M_LIVEKIT
import com.matrix.messenger.data.call.StickyMemberEventContent
import com.matrix.messenger.data.model.IceServer
import com.matrix.messenger.data.model.RtcTransportInfo
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import net.folivo.trixnity.client.MatrixClient
import net.folivo.trixnity.client.room.toFlowList
import net.folivo.trixnity.core.model.RoomId
import kotlin.coroutines.cancellation.CancellationException

/**
 * MatrixRTC domain of [MatrixRepositoryImpl], extracted as part of the god-class
 * decomposition: TURN discovery, session member reading (legacy + MSC4143
 * sticky) and transport resolution. All client access goes through the
 * [client] provider so the delegate follows account switches automatically.
 */
internal class RtcDomain(
    private val client: () -> MatrixClient?,
    private val pageSizeFor: (String) -> kotlinx.coroutines.flow.MutableStateFlow<Int>,
) {

    private var turnServersCache: Pair<Long, List<IceServer>>? = null

    /** The focus: it is not the homeserver and must not see the access token. */
    private var focusHttpClient: io.ktor.client.HttpClient? = null

    suspend fun getTurnServers(): List<IceServer> {
        val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
        turnServersCache?.let { (expiry, servers) -> if (now < expiry) return servers }
        val c = client() ?: return emptyList()
        // Trixnity does not model /turn yet; ask the homeserver directly.
        val response: TurnServerResponse =
            runCatching {
                val apiJson = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }
                apiJson.decodeFromString(
                    c.api.httpClient.baseClient
                        .get("${c.homeserverUrl.toString().trimEnd('/')}/_matrix/client/v1/turn") {
                            bearerAuth(c.authenticatedApiClient.accessToken.value)
                        }.body()
                )
            }.getOrNull() ?: return emptyList()
        val servers = if (response.uris.isEmpty()) {
            emptyList()
        } else {
            listOf(IceServer(urls = response.uris, username = response.username, credential = response.password))
        }
        val ttlMs = (if (response.ttl > 0) response.ttl else DEFAULT_TURN_TTL_SECONDS) * 1000
        turnServersCache = (now + ttlMs - TURN_REFRESH_MARGIN_MS) to servers
        return servers
    }

    suspend fun rtcApi(c: MatrixClient): MatrixRtcApi {
        val focus = focusHttpClient ?: run {
            val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
            createProxyHttpClientFactory(proxy).invoke {}.also { focusHttpClient = it }
        }
        return MatrixRtcApi(c.api.httpClient.baseClient, focus)
    }

    fun closeFocusClient() {
        runCatching { focusHttpClient?.close() }
        focusHttpClient = null
    }

    /** The transport the session uses: the one of the homeserver, else the one of the members. */
    suspend fun resolveRtcTransport(
        api: MatrixRtcApi,
        roomId: String,
        c: MatrixClient,
    ): RtcTransportInfo? {
        MatrixRtcSession.preferredTransport(api.transports())?.let { return it.published().toInfo() }
        val fromMembers = readRtcMembers(api, roomId, c).flatMap { it.transports }
        return MatrixRtcSession.preferredTransport(fromMembers)?.published()?.toInfo()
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
        val events = runCatching {
            c.room.getLastTimelineEvents(rId)
                .toFlowList(pageSizeFor(roomId)).firstOrNull().orEmpty()
                .mapNotNull { it.firstOrNull() }
        }.getOrNull() ?: return emptyList()
        val raw = events.mapNotNull { timelineEvent ->
            val content = timelineEvent.content?.getOrNull() as? StickyMemberEventContent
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
        const val TURN_REFRESH_MARGIN_MS = 15_000L
    }
}

/** Re-throws cancellation, keeps everything else as a failed [Result]. */
internal inline fun <T> attempt(block: () -> T): Result<T> =
    try {
        Result.success(block())
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (throwable: Throwable) {
        Result.failure(throwable)
    }
