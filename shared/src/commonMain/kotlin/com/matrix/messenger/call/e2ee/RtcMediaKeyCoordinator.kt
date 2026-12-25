package com.matrix.messenger.call.e2ee

import com.matrix.messenger.call.rtc.MatrixRtcSession
import com.matrix.messenger.data.model.RtcMediaKeyState
import kotlinx.coroutines.delay

/**
 * The media keys of a call (MSC4143 over MSC4195).
 *
 * Every member generates a key of its own, publishes it to the other members as
 * an Olm-encrypted to-device event and keeps the keys of the others. The frames
 * of a member are encrypted with the key of that member, so the key of a member
 * has to be found by the identity the media backend knows the member by.
 *
 * The key is rotated when a member leaves the call and when a member joins a
 * call whose key is older than the grace period; a member that joins a call
 * with a fresh key is given the key that is already in use. A rotated key is
 * only used for our own media after the members had the time to receive it.
 */
internal class RtcMediaKeyCoordinator(
    private val roomId: String,
    private val userId: String,
    private val deviceId: String,
    /** The member id of this device; it names us in the key events. */
    private val memberId: String,
    private val transport: RtcKeyTransport,
    /** The keys of the members, by member id and key index. */
    private val memberKeys: MutableMap<String, MutableMap<Int, ByteArray>> = mutableMapOf(),
    /** The keys that arrived before the membership of their sender was known. */
    private val pendingKeys: MutableMap<String, MutableMap<Int, ByteArray>> = mutableMapOf(),
    private val randomKey: () -> ByteArray = { net.folivo.trixnity.crypto.core.SecureRandom.nextBytes(32) },
    /** The clock of the call; the grace period of the key rotation depends on it. */
    private val clock: () -> Long = { kotlinx.datetime.Clock.System.now().toEpochMilliseconds() },
) {
    private companion object {
        /** How long a key may be used before a member that joins forces a rotation. */
        const val KEY_ROTATION_GRACE_PERIOD_MS = 10_000L

        /**
         * How long a new key is published before our own media is sealed with it.
         *
         * The key has to reach the other members first: they cannot read the media
         * of a key they do not know yet. The reference implementation waits a
         * second for the same reason.
         */
        const val KEY_USE_DELAY_MS = 1_000L

        /** The key index is one byte, as MSC4195 says. */
        const val KEY_INDEX_COUNT = 256
    }

    private var members: List<RtcKeyMember> = emptyList()
    private var ownKey: ByteArray? = null
    private var ownKeyIndex: Int = 0
    private var ownKeyCreatedAt: Long = 0L

    /** The index our own media is encrypted with. */
    val localKeyIndex: Int get() = ownKeyIndex

    /** The key material of our own media, with the index it is used under. */
    val localKey: Pair<Int, ByteArray>? get() = ownKey?.let { ownKeyIndex to it }

    /**
     * Joins the call: generates our key and publishes it to the members that are
     * already there.
     */
    suspend fun start(members: List<RtcKeyMember>) {
        this.members = members
        ownKey = randomKey()
        ownKeyIndex = 0
        ownKeyCreatedAt = now()
        publish(ownKeyIndex, ownKey!!, members)
    }

    /**
     * A new membership list: a member that left makes the key rotate, a member
     * that joins gets the current key if it is still fresh.
     */
    suspend fun onMembersChanged(members: List<RtcKeyMember>) {
        val previous = this.members
        this.members = members
        val left = previous.any { old -> members.none { it.memberId == old.memberId } }
        val joined = members.filter { member -> previous.none { it.memberId == member.memberId } }
        drainPending()
        if (left) {
            rotate(members)
            return
        }
        if (joined.isEmpty()) return
        val age = now() - ownKeyCreatedAt
        if (age >= KEY_ROTATION_GRACE_PERIOD_MS) {
            rotate(members)
        } else {
            // The key is still fresh: the new member is given it as it is.
            publish(ownKeyIndex, ownKey ?: return, joined)
        }
    }

    /** Rotates our key and publishes it to everybody. */
    private suspend fun rotate(members: List<RtcKeyMember>) {
        val index = (ownKeyIndex + 1) % KEY_INDEX_COUNT
        val key = randomKey()
        val createdAt = now()
        publish(index, key, members)
        // The new key is used only after it had the time to reach the other members.
        delay(KEY_USE_DELAY_MS)
        ownKey = key
        ownKeyIndex = index
        ownKeyCreatedAt = createdAt
    }

    /** Publishes our key to the given members. */
    private suspend fun publish(index: Int, key: ByteArray, targets: List<RtcKeyMember>) {
        val recipients = targets.filter { !(it.userId == userId && it.deviceId == deviceId) }
        if (recipients.isEmpty()) return
        val message = RtcEncryptionKeyMessage(roomId, memberId, index, key, deviceId)
        transport.send(message, recipients.map { RtcKeyTarget(it.userId, it.deviceId, it.isStickyMember) })
    }

    /**
     * A key that arrived: it is kept when it names this room, a member of the
     * call and the device that member published its membership with.
     */
    fun onKeyReceived(message: RtcEncryptionKeyMessage, senderUserId: String): Boolean {
        if (message.roomId != roomId) return false
        if (message.memberId == memberId && senderUserId == userId) return false
        if (message.key.size != 32) return false
        val member = members.firstOrNull { it.memberId == message.memberId }
        if (member == null) {
            // The membership of the sender is not known yet; keep the key until it is.
            pendingKeys.getOrPut(message.memberId) { mutableMapOf() }[message.keyIndex] = message.key
            return false
        }
        if (member.userId != senderUserId) return false
        // The unstable form of the message names the device the sender claims to be;
        // the stable form has no such field. A claim that contradicts the membership
        // of the sender is not a key of that member.
        val claimed = message.claimedDeviceId
        if (claimed != null && member.deviceId.isNotEmpty() && claimed != member.deviceId) return false
        memberKeys.getOrPut(member.memberId) { mutableMapOf() }[message.keyIndex] = message.key
        return true
    }

    /** The keys that waited for the membership of their sender. */
    private fun drainPending() {
        if (pendingKeys.isEmpty()) return
        val stillPending = mutableMapOf<String, MutableMap<Int, ByteArray>>()
        for ((memberId, keys) in pendingKeys) {
            val member = members.firstOrNull { it.memberId == memberId }
            if (member == null) {
                // The membership of the sender is still unknown; the key waits.
                stillPending[memberId] = keys
                continue
            }
            keys.forEach { (index, key) ->
                memberKeys.getOrPut(memberId) { mutableMapOf() }[index] = key
            }
        }
        pendingKeys.clear()
        pendingKeys.putAll(stillPending)
    }

    /** The key material of a participant, by the identity it is known by. */
    fun keyMaterial(identity: String, index: Int): ByteArray? =
        allKeys()[identity]?.get(index)

    /** The state of the keys, as the media layer sees it. */
    val state: RtcMediaKeyState
        get() = RtcMediaKeyState(
            localIndex = ownKeyIndex,
            localKey = ownKey?.let { ownKeyIndex to it },
            keys = allKeys(),
        )

    /** The keys of every member, by the identities the media backend may know them by. */
    fun allKeys(): Map<String, Map<Int, ByteArray>> {
        val result = mutableMapOf<String, MutableMap<Int, ByteArray>>()
        for (member in members) {
            val keys = memberKeys[member.memberId] ?: continue
            for (identity in identitiesOf(member)) {
                val target = result.getOrPut(identity) { mutableMapOf() }
                keys.forEach { (index, key) -> target[index] = key }
            }
        }
        return result
    }

    /** The identities the media backend may know a member by. */
    private fun identitiesOf(member: RtcKeyMember): List<String> =
        MatrixRtcSession.mediaIdentities(member.userId, member.deviceId, member.memberId)

    private fun now(): Long = clock()
}
