package com.matrix.messenger.call.e2ee

import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MediaKeysTest {

    private fun hex(text: String): ByteArray =
        text.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    private fun ByteArray.toHex(): String =
        joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }

    @Test
    fun hkdfMatchesRfc5869TestVectors() {
        // Test case 1: salt and info present.
        val ikm = ByteArray(22) { 0x0b }
        val prk = Hkdf.extract(hex("000102030405060708090a0b0c"), ikm)
        assertEquals(
            "077709362c2e32df0ddc3f0dc47bba6390b6c73bb50f9c3122ec844ad7c2b3e5",
            prk.toHex(),
        )
        assertEquals(
            "3cb25f25faacd57a90434f64d0362f2a2d2d0a90cf1a5a4c5db02d56ecc4c5bf34007208d5b887185865",
            Hkdf.expand(prk, hex("f0f1f2f3f4f5f6f7f8f9"), 42).toHex(),
        )
        // Test case 3: empty salt and info.
        val prk3 = Hkdf.extract(ByteArray(0), ikm)
        assertEquals(
            "19ef24a32c717b167f33a91d6f648bdf96596776afdb6377ac434c1c293ccb04",
            prk3.toHex(),
        )
        assertEquals(
            "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d9d201395faa4b61a96c8",
            Hkdf.expand(prk3, ByteArray(0), 42).toHex(),
        )
    }

    @Test
    fun frameKeyIs128BitsAndSaltDependent() {
        val secret = ByteArray(32) { it.toByte() }
        val key = MediaKeyDerivation.frameKey(secret)
        assertEquals(16, key.size)
        assertContentEquals(key, MediaKeyDerivation.frameKey(secret))
        assertFalse(key.contentEquals(MediaKeyDerivation.frameKey(secret, "OtherSalt".encodeToByteArray())))
        assertEquals(32, MediaKeyDerivation.ratchet(secret).size)
    }

    /**
     * The frame key has to be the one LiveKit's SDKs derive, or the media of the
     * call cannot be read by Element Call. The values come from the JavaScript
     * SDK of LiveKit (HKDF-SHA256 over the salt `LKFrameEncryptionKey`).
     */
    @Test
    fun frameKeyMatchesTheLiveKitDerivation() {
        val secret = hex("030a11181f262d343b424950575e656c737a81888f969da4abb2b9c0c7ced5dc")
        assertEquals("f857fcb20990f07a1f0f41bee7f659f0", MediaKeyDerivation.frameKey(secret).toHex())
    }

    @Test
    fun keyringWrapsAtTheKeyringSize() {
        val ring = MediaKeyring()
        val secret = ByteArray(32) { 7 }
        ring.setKey(0, secret)
        assertContentEquals(ring.keyAt(0), ring.keyAt(256))
        assertNull(ring.keyAt(1))
        // An index past the ring wraps, like the native key provider.
        ring.setKey(300, secret)
        assertNotNull(ring.keyAt(44))
        ring.clear()
        assertNull(ring.keyAt(0))
    }

    @Test
    fun encryptionKeyMessageRoundTripsBothShapes() {
        val key = ByteArray(32) { (it * 7).toByte() }
        val message = RtcEncryptionKeyMessage("!room:test", "member1", 3, key, "DEVICE")
        assertEquals(message, RtcEncryptionKeyMessage.fromJson(message.toJson()))

        // The reference implementation nests the member and its claimed device id.
        val legacy = buildJsonObject {
            put("room_id", "!room:test")
            put(
                "member",
                buildJsonObject {
                    put("id", "member1")
                    put("claimed_device_id", "DEVICE")
                },
            )
            put(
                "media_key",
                buildJsonObject {
                    put("index", 3)
                    put("key", base64Encode(key))
                },
            )
        }
        assertEquals(message, RtcEncryptionKeyMessage.fromJson(legacy))
        assertNull(RtcEncryptionKeyMessage.fromJson(buildJsonObject { put("room_id", "!r:t") }))
    }

    @Test
    fun frameIvCarriesTheSourceTheTimestampAndTheCounter() {
        val iv = LiveKitFrame.iv(0x11223344, 0x55667788, 0x1234)
        assertEquals("112233445566778855666554", iv.toHex())
    }

    /**
     * The frame has to be the one LiveKit's SDKs build, or Element Call cannot
     * read our media. The sealed frame comes from the JavaScript SDK.
     */
    @Test
    fun sealedFrameMatchesTheLiveKitFormat() {
        val secret = hex("030a11181f262d343b424950575e656c737a81888f969da4abb2b9c0c7ced5dc")
        val key = MediaKeyDerivation.frameKey(secret)
        val payload = ByteArray(64) { ((it * 11 + 5) and 0xff).toByte() }
        val iv = hex("112233445566778855666554")
        val sealed = LiveKitFrame.seal(
            payload = payload,
            unencryptedBytes = LiveKitFrame.UNENCRYPTED_KEY_FRAME_BYTES,
            key = key,
            keyIndex = 7,
            iv = iv,
        )
        assertEquals(
            "05101b26313c47525d68f5fa61a485acb8d88843d278586b99bd25d7a04aeeb2e3af75ef0c5d6a4792354" +
                "30f1fd285287196a37661fbdd334145e23e97744e31a9c78f8ec2f6bfad408af275d5b6e77a11223344" +
                "55667788556665540c07",
            sealed.toHex(),
        )
        // The trailer names the key and the length of the IV.
        assertEquals(LiveKitFrame.IV_LENGTH, sealed[sealed.size - 2].toInt())
        assertEquals(7, sealed[sealed.size - 1].toInt())
        assertEquals(7, LiveKitFrame.keyIndexOf(sealed))
    }

    @Test
    fun frameRoundTripsAndRejectsTampering() {
        val key = ByteArray(16) { it.toByte() }
        val frame = "a video frame of the call".encodeToByteArray()
        val iv = LiveKitFrame.iv(1, 2, 3)
        val sealed = LiveKitFrame.seal(frame, 3, key, 5, iv)

        val opened = assertNotNull(LiveKitFrame.open(sealed, 3, key))
        assertContentEquals(frame, opened.payload)
        assertEquals(5, opened.keyIndex)

        // A changed byte of the cipher text breaks the authentication tag.
        val tampered = sealed.copyOf().also { it[3] = (it[3] + 1).toByte() }
        assertNull(LiveKitFrame.open(tampered, 3, key))
        // The index of the key travels in the clear; it is not part of the cipher text.
        val reindexed = sealed.copyOf().also { it[it.size - 1] = 6 }
        assertEquals(6, assertNotNull(LiveKitFrame.open(reindexed, 3, key)).keyIndex)
        // A wrong key does not decrypt.
        assertNull(LiveKitFrame.open(sealed, 3, ByteArray(16) { 9 }))
        // A different IV gives a different ciphertext: no nonce reuse.
        assertFalse(sealed.contentEquals(LiveKitFrame.seal(frame, 3, key, 5, LiveKitFrame.iv(1, 2, 4))))
        // The header of the frame stays readable.
        assertContentEquals(frame.copyOfRange(0, 3), sealed.copyOfRange(0, 3))
    }

    @Test
    fun unencryptedBytesFollowTheCodec() {
        assertEquals(1, LiveKitFrame.unencryptedBytes("audio/opus", false))
        assertEquals(10, LiveKitFrame.unencryptedBytes("video/VP8", true))
        assertEquals(3, LiveKitFrame.unencryptedBytes("video/VP8", false))
        assertEquals(0, LiveKitFrame.unencryptedBytes("video/VP9", true))
        assertEquals(0, LiveKitFrame.unencryptedBytes("video/AV1", true))
        // The H.264 frames need their NAL units parsed; this implementation does
        // not seal them, so it says so instead of producing an unreadable frame.
        assertNull(LiveKitFrame.unencryptedBytes("video/H264", true))
        assertNull(LiveKitFrame.unencryptedBytes("video/H265", true))
        assertNull(LiveKitFrame.unencryptedBytes(null, true))
    }

    @Test
    fun base64IsStandardAndUnpadded() {
        assertEquals("", base64Encode(ByteArray(0)))
        assertEquals("Zg", base64Encode("f".encodeToByteArray()))
        assertEquals("Zm8", base64Encode("fo".encodeToByteArray()))
        assertEquals("Zm9v", base64Encode("foo".encodeToByteArray()))
        assertEquals("+/8", base64Encode(byteArrayOf(0xfb.toByte(), 0xff.toByte())))
        assertContentEquals("foo".encodeToByteArray(), base64Decode("Zm9v"))
        assertContentEquals(byteArrayOf(0xfb.toByte(), 0xff.toByte()), base64Decode("+/8"))
        assertNull(base64Decode("!!"))
        assertTrue(assertNotNull(base64Decode("")).isEmpty())
    }
}
