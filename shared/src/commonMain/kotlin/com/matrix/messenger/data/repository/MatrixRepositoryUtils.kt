package com.matrix.messenger.data.repository

import com.matrix.messenger.data.model.MessageType
import com.matrix.messenger.data.model.PublicRoomItem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import de.connect2x.trixnity.client.MatrixClient
import de.connect2x.trixnity.client.room
import de.connect2x.trixnity.client.serverDiscovery
import de.connect2x.trixnity.client.store.RoomUser
import de.connect2x.trixnity.client.user
import de.connect2x.trixnity.clientserverapi.client.LogoutInfo
import de.connect2x.trixnity.core.model.RoomId
import de.connect2x.trixnity.core.model.UserId
import de.connect2x.trixnity.core.model.events.RoomEventContent
import de.connect2x.trixnity.core.model.events.m.room.CreateEventContent
import de.connect2x.trixnity.core.model.events.m.room.Membership
import de.connect2x.trixnity.core.model.events.m.room.RoomMessageEventContent

/**
 * Pure helpers extracted from [MatrixRepositoryImpl] as part of the god-class
 * decomposition. Nothing here touches repository state, so every helper is
 * independently testable and reusable by the per-domain delegations.
 */

/** Raw API DTOs for endpoints Trixnity does not model yet. */
@Serializable
internal data class TurnServerResponse(
    val username: String? = null,
    val password: String? = null,
    val uris: List<String> = emptyList(),
    val ttl: Long = 0,
)

@Serializable
internal data class UserDirectorySearchRequest(
    val search_term: String,
    val limit: Int = 20
)

@Serializable
internal data class UserDirectorySearchResponse(
    val results: List<UserDirectoryEntry> = emptyList()
)

@Serializable
internal data class UserDirectoryEntry(
    val user_id: String,
    val display_name: String? = null,
    val avatar_url: String? = null
)

internal fun de.connect2x.trixnity.clientserverapi.model.room.GetHierarchy.Response.SpaceHierarchyRoomsChunk.toPublicRoomItem() =
    PublicRoomItem(
        roomId = roomId.full,
        name = name,
        alias = canonicalAlias?.full,
        topic = topic,
        avatarUrl = avatarUrl,
        joinedMembers = joinedMembersCount,
        joinRule = joinRule.name,
        isSpace = roomType is CreateEventContent.RoomType.Space,
        roomTypeKnown = roomType != null,
    )

internal fun de.connect2x.trixnity.clientserverapi.model.room.GetPublicRoomsResponse.PublicRoomsChunk.toPublicRoomItem() =
    PublicRoomItem(
        roomId = roomId.full,
        name = name,
        alias = canonicalAlias?.full,
        topic = topic,
        avatarUrl = avatarUrl,
        joinedMembers = joinedMembersCount,
        joinRule = joinRule.name,
        isSpace = roomType is CreateEventContent.RoomType.Space,
        roomTypeKnown = roomType != null,
    )

/** A random id for the sticky map: it names us on the SFU and is never reused. */
internal fun randomMemberId(): String =
    de.connect2x.trixnity.crypto.core.SecureRandom.nextBytes(16)
        .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

internal fun rtcTxnId(): String = "mtx" + de.connect2x.trixnity.crypto.core.SecureRandom.nextBytes(12)
    .joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

/** The users that are in the room; the membership of somebody else does not count. */
internal suspend fun joinedUserIds(c: MatrixClient, roomId: String): Set<String> {
    val rId = RoomId(roomId)
    runCatching { c.user.loadMembers(rId, wait = false) }
    val members: Map<UserId, Flow<RoomUser?>> =
        runCatching { c.user.getAll(rId).first() }.getOrNull() ?: return emptySet()
    return members.mapNotNull { (userId, flow) ->
        val membership = runCatching { flow.first()?.event?.content?.membership }.getOrNull()
        if (membership == Membership.JOIN) userId.full else null
    }.toSet()
}

/** The version of the room, which decides how the state key of a membership looks. */
internal suspend fun roomVersionOf(c: MatrixClient, roomId: String): String {
    val room = runCatching { c.room.getById(RoomId(roomId)).firstOrNull() }.getOrNull()
    return room?.createEventContent?.roomVersion ?: "1"
}

/** Rich replies carry a "> <@user> quoted" fallback above the real body; keep only the real part. */
internal fun String.stripReplyFallback(): String =
    if (startsWith("> ")) substringAfter("\n\n", missingDelimiterValue = this) else this

internal fun RoomEventContent.toMessageType(): MessageType = when (this) {
    is RoomMessageEventContent.TextBased.Emote -> MessageType.EMOTE
    is RoomMessageEventContent.VerificationRequest -> MessageType.VERIFICATION_REQUEST
    is RoomMessageEventContent.FileBased.Image -> MessageType.IMAGE
    is RoomMessageEventContent.FileBased.Video -> MessageType.VIDEO
    is RoomMessageEventContent.FileBased.Audio -> MessageType.AUDIO
    is RoomMessageEventContent.FileBased.File -> MessageType.FILE
    is RoomMessageEventContent.Location -> MessageType.LOCATION
    is RoomMessageEventContent -> MessageType.TEXT
    else -> MessageType.UNKNOWN
}

/** Mirrors Trixnity's loginState mapping: soft logout wins over the temporary locked state. */
internal fun LogoutInfo.isTerminalLogout(): Boolean = isSoft || !isLocked

/**
 * Whether a 401 proves that logout needs no server request. A refresh token or soft_logout
 * means the session may still be recoverable, so local removal must not treat it as revoked.
 */
internal fun unknownTokenProvesRevoked(body: String, hasRefreshToken: Boolean): Boolean {
    if (hasRefreshToken ||
        (!body.contains("M_UNKNOWN_TOKEN") && !body.contains("token is not active"))
    ) return false
    val softLogout = runCatching {
        Json.parseToJsonElement(body).jsonObject["soft_logout"]?.jsonPrimitive?.booleanOrNull == true
    }.getOrDefault(false)
    return !softLogout
}

/** Extracts the server name from a bare domain or a full Matrix user ID, preserving ports. */
internal fun matrixServerDomain(input: String): String =
    if (input.startsWith("@")) input.substringAfter('@').substringAfter(':') else input

/**
 * Resolves the homeserver base URL. A bare domain or user ID goes through
 * Matrix server discovery (.well-known) first; explicit http(s) URLs and
 * discovery failures fall back to https://<domain>.
 */
internal suspend fun normalizeHomeServer(homeServer: String): String {
    val input = homeServer.trim().trimEnd('/')
    if (input.startsWith("http://") || input.startsWith("https://")) return input
    val domain = matrixServerDomain(input)
    val discovered = runCatching {
        val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
        val engine = createProxyHttpClientEngine(proxy)
        try {
            domain.serverDiscovery(
                httpClientEngine = engine,
                httpClientConfig = createProxyHttpClientConfig(),
            ).getOrNull()
        } finally {
            engine.close()
        }
    }.getOrNull()
    return discovered?.toString()?.trimEnd('/') ?: "https://$domain"
}
