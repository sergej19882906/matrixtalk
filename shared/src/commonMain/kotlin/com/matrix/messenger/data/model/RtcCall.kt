package com.matrix.messenger.data.model

/** The way a call is meant: with a camera or without one. */
enum class RtcCallIntent {
    AUDIO,
    VIDEO;

    /** The identifier the MatrixRTC events carry for this intent. */
    val eventValue: String
        get() = when (this) {
            AUDIO -> "audio"
            VIDEO -> "video"
        }
}

/** A member of a MatrixRTC session, as the app sees it. */
data class RtcMemberInfo(
    val userId: String,
    val deviceId: String,
    val memberId: String,
    val intent: String?,
    val expiresAt: Long,
    /** Whether the membership is of the MSC4143 form (a sticky member event). */
    val isSticky: Boolean = false,
)

/**
 * The media keys of a call (MSC4143 over MSC4195).
 *
 * [localIndex] is the index our own media is encrypted with, [keys] holds the
 * key material of every participant, named by the identity the media backend
 * knows it by and by the index of the key.
 */
class RtcMediaKeyState(
    val localIndex: Int,
    /** The key material of our own media, with the index it is used under. */
    val localKey: Pair<Int, ByteArray>?,
    val keys: Map<String, Map<Int, ByteArray>>,
)

/** The way to the media of a MatrixRTC session: the address of the SFU and the token. */
data class RtcSessionAccess(
    val url: String,
    val token: String,
    val memberId: String,
)

/**
 * A transport of a MatrixRTC session: where the media of the session flows.
 *
 * The legacy form names the focus service, the MSC4195 form the LiveKit server.
 */
data class RtcTransportInfo(
    val type: String,
    val livekitServiceUrl: String? = null,
    val url: String? = null,
    val serverName: String? = null,
)

/** How the call we are in stands. */
enum class GroupCallStatus {
    /** No call. */
    IDLE,

    /** The session is being set up. */
    CONNECTING,

    /** The call runs. */
    CONNECTED,

    /** The call was lost and is being restored. */
    RECONNECTING,

    /** The call could not be set up or ended in an error. */
    FAILED,
}

/**
 * A call notification: somebody asks the members of a room to join a call.
 */
data class RtcNotificationInfo(
    /** The room the call is in. */
    val roomId: String,
    /** The event that carries the notification; a decline refers to it. */
    val eventId: String,
    /** Who asks for the call. */
    val senderUserId: String,
    /** The intent of the call: "audio" or "video". */
    val intent: String?,
    /** How long the notification is valid, in milliseconds. */
    val lifetimeMs: Long,
)

/** One participant of the call, as the grid of the call shows it. */data class GroupCallParticipant(
    /** The Matrix user, when the media identity could be matched to one. */
    val userId: String?,
    /** The name to show; the Matrix display name when it is known. */
    val displayName: String,
    /** The identity of the participant on the SFU. */
    val identity: String,
    /** Whether the participant is speaking right now. */
    val isSpeaking: Boolean,
    /** Whether the participant publishes a video track. */
    val hasVideo: Boolean,
)

/** A video tile of the call: the picture of one participant. */
data class GroupCallVideoTile(
    /** The id of the tile. */
    val id: String,
    /** The participant the tile belongs to. */
    val identity: String,
    /** The platform video track; the video view takes it as it is. */
    val track: Any,
    /** Whether the tile shows our own camera. */
    val isLocal: Boolean,
)
