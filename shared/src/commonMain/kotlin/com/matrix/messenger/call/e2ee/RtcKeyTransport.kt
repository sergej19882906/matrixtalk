package com.matrix.messenger.call.e2ee

/**
 * One member of the call, as the key distribution sees it.
 */
internal data class RtcKeyMember(
    val userId: String,
    val deviceId: String,
    val memberId: String,
    /** Whether the membership is of the MSC4143 form, which reads the stable key event. */
    val isStickyMember: Boolean,
)

/**
 * One device a media key is sent to.
 *
 * The device is a member of the call, so it is known to the room state; the
 * sticky flag tells whether it is a member of the MSC4143 form (which reads the
 * stable key event) or of the legacy form (which reads the unstable one).
 */
internal data class RtcKeyTarget(
    val userId: String,
    val deviceId: String,
    val isStickyMember: Boolean,
)

/**
 * How the media keys of a call travel.
 *
 * The transport sends the keys Olm-encrypted (MSC4143 requires it) and reports
 * only the keys that arrived Olm-encrypted as well: a key in the clear is not
 * a key.
 */
internal interface RtcKeyTransport {
    /**
     * Sends [message] to [targets]; the stable event type goes to the sticky
     * members, the unstable one to the others.
     */
    suspend fun send(message: RtcEncryptionKeyMessage, targets: List<RtcKeyTarget>)

    /**
     * Reports every key message that arrived Olm-encrypted. The sender is the
     * user the Olm session belongs to.
     */
    fun subscribe(handler: suspend (message: RtcEncryptionKeyMessage, senderUserId: String) -> Unit): () -> Unit
}
