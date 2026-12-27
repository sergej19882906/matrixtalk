package com.matrix.messenger.data.model

import kotlinx.serialization.Serializable

/**
 * One finished or missed call in the call history of the device.
 *
 * The history is a device-level list (like the drafts): it belongs to the
 * installation, not to the Matrix account, so it never leaves the device.
 */
@Serializable
data class CallHistoryEntry(
    /** Id of the call session (unique per call). */
    val callId: String,
    /** Room the call happened in. */
    val roomId: String,
    /** The other party of the call (empty for a group call). */
    val peerUserId: String = "",
    /** Display name of the other party at the moment of the call. */
    val peerName: String = "",
    /** True for a video call. */
    val isVideo: Boolean = false,
    /** True when we called, false when the call came to us. */
    val isOutgoing: Boolean = false,
    /** When the call started (epoch millis). */
    val timestamp: Long = 0L,
    /** How long the call lasted (epoch millis); zero for a missed call. */
    val durationMs: Long = 0L,
    /** True when nobody answered the call. */
    val missed: Boolean = false,
)
