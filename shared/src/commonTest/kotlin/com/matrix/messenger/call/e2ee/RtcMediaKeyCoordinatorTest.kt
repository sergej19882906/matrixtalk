package com.matrix.messenger.call.e2ee

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The keys of a call, as the coordinator keeps them.
 *
 * The transport of the test keeps what was sent, so the tests can look at the
 * keys the other members would receive.
 */
private class FakeKeyTransport : RtcKeyTransport {
    val sent = mutableListOf<Pair<RtcEncryptionKeyMessage, List<RtcKeyTarget>>>()
    private var handler: (suspend (RtcEncryptionKeyMessage, String) -> Unit)? = null

    override suspend fun send(message: RtcEncryptionKeyMessage, targets: List<RtcKeyTarget>) {
        sent += message to targets
    }

    override fun subscribe(handler: suspend (RtcEncryptionKeyMessage, String) -> Unit): () -> Unit {
        this.handler = handler
        return { this.handler = null }
    }

    /** Hands a key to the coordinator, as if it arrived Olm-encrypted. */
    suspend fun receive(message: RtcEncryptionKeyMessage, senderUserId: String) {
        handler?.invoke(message, senderUserId)
    }
}

class RtcMediaKeyCoordinatorTest {
    private val alice = RtcKeyMember("@alice:example.org", "ALICE", "member-alice", true)
    private val bob = RtcKeyMember("@bob:example.org", "BOB", "member-bob", true)

    private fun coordinator(
        transport: FakeKeyTransport,
        clock: () -> Long = { 1_000L },
        keys: List<ByteArray> = listOf(ByteArray(32) { 1 }, ByteArray(32) { 2 }),
    ): RtcMediaKeyCoordinator {
        var index = 0
        return RtcMediaKeyCoordinator(
            roomId = "!room:example.org",
            userId = "@me:example.org",
            deviceId = "ME",
            memberId = "member-me",
            transport = transport,
            randomKey = { keys[index++ % keys.size] },
            clock = clock,
        )
    }

    @Test
    fun ourKeyIsPublishedToTheOtherMembersOnly() = runTest {
        val transport = FakeKeyTransport()
        val coordinator = coordinator(transport)
        coordinator.start(listOf(alice, bob, RtcKeyMember("@me:example.org", "ME", "member-me", true)))

        assertEquals(1, transport.sent.size)
        val (message, targets) = transport.sent.first()
        assertEquals("!room:example.org", message.roomId)
        assertEquals("member-me", message.memberId)
        assertEquals("ME", message.claimedDeviceId)
        assertEquals(0, message.keyIndex)
        assertEquals(32, message.key.size)
        assertEquals(listOf("@alice:example.org", "@bob:example.org"), targets.map { it.userId })
    }

    @Test
    fun aKeyOfAMemberIsKeptUnderEveryIdentityOfThatMember() = runTest {
        val transport = FakeKeyTransport()
        val coordinator = coordinator(transport)
        coordinator.start(listOf(alice, bob))

        val key = ByteArray(32) { 9 }
        val accepted = coordinator.onKeyReceived(
            RtcEncryptionKeyMessage("!room:example.org", "member-bob", 0, key, "BOB"),
            "@bob:example.org",
        )
        assertTrue(accepted)

        // The media backend knows a member by the legacy and by the hashed identity.
        assertContentEquals(key, coordinator.keyMaterial("@bob:example.org:BOB", 0))
        assertContentEquals(
            key,
            coordinator.keyMaterial(hashedIdentity("@bob:example.org", "BOB", "member-bob"), 0),
        )
        assertNull(coordinator.keyMaterial("@bob:example.org:BOB", 1))
    }

    @Test
    fun aKeyOfAnUnknownMemberWaitsForItsMembership() = runTest {
        val transport = FakeKeyTransport()
        val coordinator = coordinator(transport)
        coordinator.start(listOf(alice))

        val key = ByteArray(32) { 5 }
        assertFalse(
            coordinator.onKeyReceived(
                RtcEncryptionKeyMessage("!room:example.org", "member-bob", 0, key, "BOB"),
                "@bob:example.org",
            ),
        )
        assertNull(coordinator.keyMaterial("@bob:example.org:BOB", 0))

        // The membership of Bob arrives: the key is taken over.
        coordinator.onMembersChanged(listOf(alice, bob))
        assertContentEquals(key, coordinator.keyMaterial("@bob:example.org:BOB", 0))
    }

    @Test
    fun aKeyWithoutAClaimedDeviceIsAccepted() = runTest {
        val transport = FakeKeyTransport()
        val coordinator = coordinator(transport)
        coordinator.start(listOf(alice, bob))

        // The stable form of the message has no `claimed_device_id`.
        val key = ByteArray(32) { 3 }
        assertTrue(
            coordinator.onKeyReceived(
                RtcEncryptionKeyMessage("!room:example.org", "member-bob", 0, key),
                "@bob:example.org",
            ),
        )
        assertContentEquals(key, coordinator.keyMaterial("@bob:example.org:BOB", 0))
    }

    @Test
    fun aKeyOfAnotherRoomOrOfAnotherDeviceIsRejected() = runTest {
        val transport = FakeKeyTransport()
        val coordinator = coordinator(transport)
        coordinator.start(listOf(alice, bob))

        // Another room.
        assertFalse(
            coordinator.onKeyReceived(
                RtcEncryptionKeyMessage("!other:example.org", "member-bob", 0, ByteArray(32), "BOB"),
                "@bob:example.org",
            ),
        )
        // Another device than the one Bob published his membership with.
        assertFalse(
            coordinator.onKeyReceived(
                RtcEncryptionKeyMessage("!room:example.org", "member-bob", 0, ByteArray(32), "OTHER"),
                "@bob:example.org",
            ),
        )
        // Another user than the one the membership names.
        assertFalse(
            coordinator.onKeyReceived(
                RtcEncryptionKeyMessage("!room:example.org", "member-bob", 0, ByteArray(32), "BOB"),
                "@mallory:example.org",
            ),
        )
        // A key of the wrong size.
        assertFalse(
            coordinator.onKeyReceived(
                RtcEncryptionKeyMessage("!room:example.org", "member-bob", 0, ByteArray(16), "BOB"),
                "@bob:example.org",
            ),
        )
        assertTrue(coordinator.allKeys().isEmpty())
    }

    @Test
    fun aMemberThatLeavesMakesTheKeyRotate() = runTest {
        val transport = FakeKeyTransport()
        val coordinator = coordinator(transport)
        coordinator.start(listOf(alice, bob))
        val first = coordinator.localKey

        coordinator.onMembersChanged(listOf(alice))
        assertEquals(1, coordinator.localKeyIndex)
        assertFalse(first?.second?.contentEquals(coordinator.localKey?.second) == true)
        // The new key is published to the members that are still there.
        assertEquals(2, transport.sent.size)
        assertEquals(listOf("@alice:example.org"), transport.sent.last().second.map { it.userId })
        assertEquals(1, transport.sent.last().first.keyIndex)
    }

    @Test
    fun aMemberThatJoinsGetsTheCurrentKeyWhileItIsFresh() = runTest {
        var now = 1_000L
        val transport = FakeKeyTransport()
        val coordinator = coordinator(transport, clock = { now })
        coordinator.start(listOf(alice))

        // The key is still fresh: the new member is given it as it is.
        coordinator.onMembersChanged(listOf(alice, bob))
        assertEquals(0, coordinator.localKeyIndex)
        assertEquals(2, transport.sent.size)
        assertEquals(0, transport.sent.last().first.keyIndex)

        // The key is old: a member that joins makes it rotate.
        now += 60_000L
        coordinator.onMembersChanged(listOf(alice, bob, RtcKeyMember("@carol:example.org", "C", "m", true)))
        assertEquals(1, coordinator.localKeyIndex)
        assertEquals(3, transport.sent.size)
    }

    @Test
    fun theStateCarriesOurOwnKeyAndTheKeysOfTheMembers() = runTest {
        val transport = FakeKeyTransport()
        val coordinator = coordinator(transport)
        coordinator.start(listOf(alice, bob))

        val key = ByteArray(32) { 4 }
        coordinator.onKeyReceived(
            RtcEncryptionKeyMessage("!room:example.org", "member-bob", 0, key, "BOB"),
            "@bob:example.org",
        )
        val state = coordinator.state
        assertEquals(0, state.localIndex)
        assertNotNull(state.localKey)
        assertContentEquals(state.localKey.second, coordinator.localKey!!.second)
        assertContentEquals(key, state.keys["@bob:example.org:BOB"]?.get(0))
    }

    /** The identity the MSC4195 focus knows a member by. */
    private fun hashedIdentity(userId: String, deviceId: String, memberId: String): String =
        com.matrix.messenger.call.rtc.MatrixRtcSession
            .mediaIdentities(userId, deviceId, memberId)
            .first { it != "$userId:$deviceId" }
}
