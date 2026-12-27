package com.matrix.messenger.data.model

import de.connect2x.trixnity.core.model.events.m.room.EncryptedFile

data class MatrixUser(
    val userId: String,
    val displayName: String?,
    val avatarUrl: String?
) {
    val shortUserId: String = userId.substringBefore(":")
}

data class ChatRoom(
    val roomId: String,
    val name: String?,
    val topic: String?,
    val avatarUrl: String?,
    val lastMessage: LastMessage?,
    val unreadCount: Int,
    val isDirect: Boolean,
    val membersCount: Int,
    val isFavorite: Boolean = false,
    val isLowPriority: Boolean = false,
    val isEncrypted: Boolean = false,
    /** Room manually marked unread via account data (m.marked_unread). */
    val isMarkedUnread: Boolean = false,
    /** Bridged network name from m.bridge room state. */
    val bridge: String? = null,
    /** The bot of the bridge, from the m.bridge room state. */
    val bridgeBot: String? = null
)

/**
 * Trust summary of a chat room for the shield indicator.
 * [verified] = null when unknown (members not loaded yet or room too large).
 */
/**
 * Self-verification state of THIS session (cross-signing trust).
 */
data class SelfVerificationInfo(
    /** true = session cross-signed and verified; false = needs verification; null = unknown. */
    val verified: Boolean?,
    val canVerifyWithRecoveryKey: Boolean = false,
    val canVerifyWithPassphrase: Boolean = false,
)

data class RoomTrust(
    val isEncrypted: Boolean,
    val verified: Boolean?
)

/** Editable room state for the room settings screen. */
data class RoomSettingsInfo(
    val roomId: String,
    val name: String?,
    val topic: String?,
    val avatarUrl: String?,
    val isEncrypted: Boolean,
    val memberCount: Int,
    val canEdit: Boolean,
    /** Power level of the current user in this room (Element X style permissions). */
    val myPowerLevel: Long = 0,
    val canInvite: Boolean = false,
    val canKick: Boolean = false,
    val canBan: Boolean = false,
    val canChangePowerLevels: Boolean = false,
    /** The network of the bridge this room is connected to; null for an ordinary room. */
    val bridgeNetwork: String? = null,
    /** The bot of the bridge of this room; null for an ordinary room. */
    val bridgeBot: String? = null,
    /** Message timer of the room (m.room.retention) in millis; null = no timer. */
    val retentionMaxLifetimeMs: Long? = null
)

/** Outbound proxy for all Matrix traffic (settings → network). */
enum class ProxyType { NONE, HTTP, SOCKS }

data class ProxySettings(
    val type: ProxyType,
    val host: String,
    val port: Int,
    val username: String? = null,
    val password: String? = null
)

/** Status of the server-side key backup (megolm). */
data class KeyBackupStatus(
    val version: String,
    val algorithm: String?
)

/** Presence snapshot of a user (Element X header style). */
data class PresenceInfo(
    val presence: String,
    /** Minutes since the user was last active, null when unknown. */
    val lastActiveAgoMinutes: Long?,
    val statusMessage: String?
)

/** A read receipt resolved to a member for the chat timeline. */
data class ReadReceipt(
    val userId: String,
    val name: String?,
    val avatarUrl: String?
)

/** Room notification level, mirroring Element (all / mentions only / mute). */
enum class RoomNotificationLevel {
    ALL_MESSAGES,
    MENTIONS_ONLY,
    MUTE;

    companion object {
        fun fromStored(value: String?): RoomNotificationLevel =
            entries.firstOrNull { it.name == value } ?: ALL_MESSAGES
    }
}

/** A room member for the participant list. */
data class RoomMemberInfo(
    val userId: String,
    val name: String?,
    val avatarUrl: String?,
    val powerLevel: Long,
    val isSelf: Boolean,
    /** Raw m.room.member membership value: join / ban / leave / invite. */
    val membership: String = "join",
    /** Member is a bot (the bot rules of the account, else the Element-style heuristic). */
    val isBot: Boolean = false,
    /** The badge is shown next to the name of the member. */
    val showBotBadge: Boolean = false
)

/** Element-style bot detection: bridge bots and appservice users carry "bot" in id/name. */
fun isBotUser(userId: String, displayName: String?): Boolean {
    val localpart = userId.substringBefore(':').removePrefix("@").lowercase()
    return localpart.contains("bot") || displayName?.lowercase()?.contains("bot") == true
}

data class LastMessage(
    val senderId: String,
    val senderName: String?,
    val body: String,
    val timestamp: Long,
    val messageType: MessageType
)

enum class MessageType {
    TEXT,
    IMAGE,
    STICKER,
    VOICE_BROADCAST,
    LOCATION,
    /** Room state event rendered as a centered system row (joins, renames, ...). */
    SYSTEM,
    VIDEO,
    AUDIO,
    FILE,
    EMOTE,
    POLL,
    CALL,
    VERIFICATION_REQUEST,
    UNKNOWN
}

data class Message(
    val eventId: String,
    val senderId: String,
    val senderName: String?,
    val body: String,
    val timestamp: Long,
    val messageType: MessageType,
    val isMine: Boolean,
    val isEdited: Boolean,
    val isDeleted: Boolean,
    /** Resolved https avatar of the sender (room member), null when unavailable. */
    val senderAvatarUrl: String? = null,
    /** Requesting device id for in-room key verification requests (m.key.verification.request). */
    val verificationDeviceId: String? = null,
    val reactions: Map<String, Int> = emptyMap(),
    /** Reaction keys the current user has added to this message (toggle support). */
    val myReactions: Set<String> = emptySet(),
    /** Parsed geo point for m.location messages. */
    val location: GeoLocation? = null,
    /** Sender is a bot (the bot rules of the account, else the Element-style heuristic). */
    val isBot: Boolean = false,
    /** The badge is shown next to the name of the sender. */
    val showBotBadge: Boolean = false,
    /** For CALL messages: true = video call, false = voice call. */
    val callIsVideo: Boolean? = null,
    /** Video preview frame (mxc) from Element senders / server thumbnails. */
    val videoThumbnailUrl: String? = null,
    /** Encrypted preview frame for E2EE rooms. */
    val videoThumbnailFile: EncryptedFile? = null,
    /** Media duration in ms (video and audio). */
    val mediaDurationMs: Long? = null,
    /** Voice message waveform (MSC3245, 0..1024 per ~100ms bucket). */
    val voiceWaveform: List<Int>? = null,
    /** Poll in this message has been closed (m.poll.end received). */
    val pollEnded: Boolean = false,
    val mediaUrl: String? = null,
    val encryptedFile: EncryptedFile? = null,
    val replyTo: ReplyInfo? = null,
    /** HTML body (org.matrix.custom.html) when the sender used rich formatting. */
    val formattedBody: String? = null,
    /** Root event id when the message belongs to a thread (m.thread). */
    val threadRootId: String? = null,
    /** MSC3381 poll payload when this message is a poll. */
    val poll: com.matrix.messenger.data.poll.PollInfo? = null,
    /** Aggregated poll votes: answerId -> number of voters. */
    val pollVotes: Map<String, Int> = emptyMap(),
    val pollTotalVoters: Int = 0,
    val pollMyAnswers: List<String> = emptyList(),
    /** MSC3488 live location beacon payload when this message is an m.beacon. */
    val liveBeacon: LiveLocationBeacon? = null,
    /** MSC3401 voice broadcast state summary when this message is m.voice_broadcast_info. */
    val broadcastInfo: VoiceBroadcastInfo? = null,
    /** Info event id when this voice message is a chunk of an MSC3401 broadcast. */
    val broadcastChunkRef: String? = null
)

/** MSC3401 voice broadcast state summary. */
data class VoiceBroadcastInfo(
    val infoEventId: String,
    val live: Boolean,
    val timeoutMs: Long,
    val isMine: Boolean
)

/** Live location beacon state attached to m.beacon messages. */
data class LiveLocationBeacon(
    /** m.beacon_info state event id this beacon belongs to. */
    val infoEventId: String,
    val location: GeoLocation,
    /** Beacon broadcast end (origin_server_ts of beacon_info + timeout), null when unknown. */
    val endTimestamp: Long? = null,
    /** live flag of the referenced beacon_info (false = broadcast stopped). */
    val live: Boolean = true,
    val description: String? = null
)

/** MSC2545 sticker/emote pack for the picker. */
data class StickerPack(
    val id: String,
    val name: String,
    val avatarUrl: String? = null,
    val isStickerOnly: Boolean = false,
    val stickers: List<StickerItem> = emptyList()
)

data class StickerItem(
    val shortcode: String,
    val url: String,
    val body: String,
    val isSticker: Boolean = true,
    /** Usable as custom emoji in reactions (MSC2545 usage "emoticon"). */
    val isEmoticon: Boolean = true
)

/** Entry of the room media panel (Element «Файлы и медиа»). */
data class RoomMediaItem(
    val eventId: String,
    val senderId: String,
    val senderName: String?,
    val body: String,
    val timestamp: Long,
    val url: String,
    val encryptedFile: EncryptedFile? = null,
    val mimeType: String?,
    val isVoice: Boolean = false,
)

/** One page of the room media panel; null [nextFrom] means history exhausted. */
data class RoomMediaPage(
    val items: List<RoomMediaItem>,
    val nextFrom: String?
)

/** Third-party identifier (email / msisdn) of the account. */
data class ThirdPartyId(
    val address: String,
    val isEmail: Boolean,
    val addedAt: Long,
    val validatedAt: Long
)

/** m.space.child state of a space (order/suggested for the tree editor). */
data class SpaceChildState(
    val roomId: String,
    val order: String?,
    val suggested: Boolean
)

/** Quoted original of a reply (m.in_reply_to). */
data class ReplyInfo(
    val eventId: String,
    val senderName: String?,
    val body: String,
    val messageType: MessageType
)

/** A session/device of the user's account (GET /devices). */
data class DeviceInfo(
    val deviceId: String,
    val displayName: String?,
    val lastSeenIp: String?,
    val lastSeenTs: Long?
)

/** UI states of an interactive device verification (emoji SAS). */
sealed interface VerificationUiState {
    data object Idle : VerificationUiState
    data object Waiting : VerificationUiState
    data class Compare(
        val theirUserId: String,
        val theirDeviceId: String?,
        val emojis: List<Pair<Int, String>>,
        val decimal: List<Int>
    ) : VerificationUiState
    data object Done : VerificationUiState
    data class Cancelled(val reason: String?) : VerificationUiState
}

/** A single hit from server-side message search. */
data class SearchResultItem(
    val eventId: String,
    val roomId: String,
    val roomName: String?,
    val senderName: String?,
    val body: String,
    val timestamp: Long
)

/** A public room from the server directory. */
data class PublicRoomItem(
    val roomId: String,
    val name: String?,
    val alias: String?,
    val topic: String?,
    val avatarUrl: String?,
    val joinedMembers: Long,
    val joinRule: String,
    /** True when this child is itself a space (MSC1772 room type). */
    val isSpace: Boolean = false,
    /** Membership known to the repository; previews must join before opening a chat. */
    val isJoined: Boolean = false,
    /** True only when the room type has actually been resolved. */
    val roomTypeKnown: Boolean = false
)

sealed class LoginResult {
    data class Success(val userId: String) : LoginResult()
    data class Error(val message: String) : LoginResult()
}

sealed class ConnectionState {
    object Connected : ConnectionState()
    object Connecting : ConnectionState()
    data class Disconnected(val reason: String) : ConnectionState()
}
