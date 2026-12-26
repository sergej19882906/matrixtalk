package com.matrix.messenger.call.e2ee

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * HKDF-SHA256 (RFC 5869) as MSC4195 uses it for the media keys.
 */
internal object Hkdf {
    private const val HASH_LEN = 32

    fun extract(salt: ByteArray, inputKeyMaterial: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(if (salt.isEmpty()) ByteArray(HASH_LEN) else salt, "HmacSHA256"))
        return mac.doFinal(inputKeyMaterial)
    }

    fun expand(pseudoRandomKey: ByteArray, info: ByteArray, length: Int): ByteArray {
        require(length in 1..(255 * HASH_LEN)) { "length out of range: $length" }
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(pseudoRandomKey, "HmacSHA256"))
        val out = ByteArray(length)
        var previous = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            mac.reset()
            mac.update(previous)
            mac.update(info)
            mac.update(counter.toByte())
            previous = mac.doFinal()
            val take = minOf(previous.size, length - offset)
            previous.copyInto(out, offset, 0, take)
            offset += take
            counter++
        }
        return out
    }

    fun derive(inputKeyMaterial: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray =
        expand(extract(salt, inputKeyMaterial), info, length)
}

/**
 * The media key derivation of a MatrixRTC member (MSC4143 with MSC4195).
 *
 * The member's 32-byte secret is turned into a 128-bit frame key by HKDF-SHA256
 * with the ratchet salt `LKFrameEncryptionKey` and 128 zero bytes of info - the
 * same derivation LiveKit's SDKs use, so the key material is interchangeable.
 */
internal object MediaKeyDerivation {
    /** The salt LiveKit uses by default; MSC4195 requires it. */
    val RATCHET_SALT: ByteArray = "LKFrameEncryptionKey".encodeToByteArray()

    /** The key size of MSC4195; larger sizes are not supported by every SDK. */
    const val FRAME_KEY_BITS = 128

    /** The keyring size of MSC4195: the media key index is one byte. */
    const val KEYRING_SIZE = 256

    private val INFO = ByteArray(128)

    /** The AES key of one media key; the index is carried in the frame, not derived. */
    fun frameKey(secret: ByteArray, salt: ByteArray = RATCHET_SALT): ByteArray =
        Hkdf.derive(secret, salt, INFO, FRAME_KEY_BITS / 8)

    /** The next chain key of the ratchet. */
    fun ratchet(secret: ByteArray, salt: ByteArray = RATCHET_SALT): ByteArray =
        Hkdf.derive(secret, salt, INFO, 32)
}

/**
 * The frame format of LiveKit's frame cryptor.
 *
 * Element Call encrypts its media with exactly this format, so a client that
 * wants to interoperate with it has to produce the same bytes:
 *
 * ```
 * | unencrypted header | AES-GCM ciphertext | IV (12 bytes) | IV length | key index |
 * ```
 *
 * The header is the part of the frame that must stay readable (the VP8 payload
 * descriptor, the Opus TOC byte); it is authenticated as additional data. The
 * IV and the key index travel in the clear: the receiver needs them to pick the
 * key and to check the frame.
 */
internal object LiveKitFrame {
    /** The length of the IV: 96 bits, as AES-GCM wants it. */
    const val IV_LENGTH = 12

    /** The trailer: the IV length and the index of the key the frame was sealed with. */
    const val TRAILER_LENGTH = 2

    /** The bytes of a frame that stay unencrypted, by codec and frame type. */
    const val UNENCRYPTED_KEY_FRAME_BYTES = 10
    const val UNENCRYPTED_DELTA_FRAME_BYTES = 3
    const val UNENCRYPTED_AUDIO_BYTES = 1

    /**
     * The number of bytes that stay unencrypted for a frame of the given codec,
     * or null when the codec cannot be sealed in this format.
     *
     * The H.264 and H.265 frames need their NAL units parsed to find the header
     * the decoder needs; the native cryptor of LiveKit does that, this
     * implementation does not, so such frames are not sealed at all.
     */
    fun unencryptedBytes(mimeType: String?, isKeyFrame: Boolean): Int? = when {
        mimeType == null -> null
        mimeType.startsWith("audio/", ignoreCase = true) -> UNENCRYPTED_AUDIO_BYTES
        mimeType.contains("VP8", ignoreCase = true) ->
            if (isKeyFrame) UNENCRYPTED_KEY_FRAME_BYTES else UNENCRYPTED_DELTA_FRAME_BYTES
        mimeType.contains("VP9", ignoreCase = true) -> 0
        mimeType.contains("AV1", ignoreCase = true) -> 0
        else -> null
    }

    /**
     * The IV of a frame: the synchronization source, the timestamp and a counter
     * that keeps it unique under one key (as LiveKit's SDKs build it).
     */
    fun iv(synchronizationSource: Long, timestamp: Long, sendCount: Int): ByteArray {
        val iv = ByteArray(IV_LENGTH)
        writeUInt32(iv, 0, synchronizationSource)
        writeUInt32(iv, 4, timestamp)
        writeUInt32(iv, 8, timestamp - (sendCount % 0xffff))
        return iv
    }

    /**
     * Seals a frame: the header stays readable, the rest is encrypted with
     * [key] under [iv] and the key index is written into the trailer.
     */
    fun seal(
        payload: ByteArray,
        unencryptedBytes: Int,
        key: ByteArray,
        keyIndex: Int,
        iv: ByteArray,
    ): ByteArray {
        val headerLength = minOf(unencryptedBytes, payload.size)
        val header = payload.copyOfRange(0, headerLength)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(128, iv),
        )
        cipher.updateAAD(header)
        val ciphertext = cipher.doFinal(payload, headerLength, payload.size - headerLength)
        val out = ByteArray(headerLength + ciphertext.size + IV_LENGTH + TRAILER_LENGTH)
        header.copyInto(out, 0)
        ciphertext.copyInto(out, headerLength)
        iv.copyInto(out, headerLength + ciphertext.size)
        out[out.size - 2] = IV_LENGTH.toByte()
        out[out.size - 1] = keyIndex.toByte()
        return out
    }

    /** The result of opening a frame. */
    internal data class Opened(
        val payload: ByteArray,
        val keyIndex: Int,
    )

    /**
     * Opens a frame: the trailer names the key and the IV, the header is the
     * additional data of the authentication. Null when the frame was tampered
     * with or the key is the wrong one.
     */
    fun open(frame: ByteArray, unencryptedBytes: Int, key: ByteArray): Opened? {
        if (frame.size <= TRAILER_LENGTH + IV_LENGTH) return null
        val ivLength = frame[frame.size - 2].toInt() and 0xff
        if (ivLength != IV_LENGTH || frame.size <= TRAILER_LENGTH + ivLength) return null
        val keyIndex = frame[frame.size - 1].toInt() and 0xff
        val ivStart = frame.size - TRAILER_LENGTH - ivLength
        val headerLength = minOf(unencryptedBytes, frame.size)
        val ciphertextLength = ivStart - headerLength
        if (ciphertextLength <= 16) return null
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        return runCatching {
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                // The IV is copied out: the constructor that takes an offset is newer than API 24.
                GCMParameterSpec(128, frame.copyOfRange(ivStart, ivStart + ivLength)),
            )
            cipher.updateAAD(frame, 0, headerLength)
            val plaintext = cipher.doFinal(frame, headerLength, ciphertextLength)
            Opened(ByteArray(headerLength + plaintext.size).also { out ->
                frame.copyInto(out, 0, 0, headerLength)
                plaintext.copyInto(out, headerLength)
            }, keyIndex)
        }.getOrNull()
    }

    /** The index of the key a frame was sealed with. */
    fun keyIndexOf(frame: ByteArray): Int? =
        if (frame.size <= TRAILER_LENGTH) null else frame[frame.size - 1].toInt() and 0xff

    private fun writeUInt32(target: ByteArray, offset: Int, value: Long) {
        val number = value.toInt()
        target[offset] = (number ushr 24).toByte()
        target[offset + 1] = (number ushr 16).toByte()
        target[offset + 2] = (number ushr 8).toByte()
        target[offset + 3] = number.toByte()
    }
}

/**
 * The keys one member published, by index (the keyring of MSC4195).
 *
 * A member rotates its key when the member list changes; the index distinguishes
 * the keys of one sender, so old frames stay decryptable for a while.
 */
internal class MediaKeyring {
    private val keys = arrayOfNulls<ByteArray>(MediaKeyDerivation.KEYRING_SIZE)

    /** Installs [secret] at [index] (wrapping like the native key provider) and returns the frame key. */
    fun setKey(index: Int, secret: ByteArray): ByteArray {
        val slot = index.mod(MediaKeyDerivation.KEYRING_SIZE)
        val frameKey = MediaKeyDerivation.frameKey(secret)
        keys[slot] = frameKey
        return frameKey
    }

    /** The frame key at [index], null when that key never arrived. */
    fun keyAt(index: Int): ByteArray? = keys[index.mod(MediaKeyDerivation.KEYRING_SIZE)]

    /** The indices that hold a frame key. */
    fun indices(): List<Int> = keys.indices.filter { keys[it] != null }

    fun clear() {
        for (i in keys.indices) keys[i] = null
    }
}

/**
 * One `m.rtc.encryption_key` to-device message (MSC4143): the sender's media key.
 *
 * The reference implementation still sends the unstable type
 * `io.element.call.encryption_keys` with extra fields; both shapes are read here.
 * A message MUST only be trusted when it arrived Olm-encrypted AND its [memberId]
 * matches the member event of the sending device - the caller checks the latter.
 */
data class RtcEncryptionKeyMessage(
    val roomId: String,
    val memberId: String,
    val keyIndex: Int,
    val key: ByteArray,
    val claimedDeviceId: String? = null,
) {
    /** The stable content (MSC4143): only the media key and the claimed device. */
    fun toJson(): JsonObject = kotlinx.serialization.json.buildJsonObject {
        put("room_id", roomId)
        put("member_id", memberId)
        put(
            "media_key",
            kotlinx.serialization.json.buildJsonObject {
                put("index", keyIndex)
                put("key", base64Encode(key))
            },
        )
        put(
            "member",
            kotlinx.serialization.json.buildJsonObject {
                claimedDeviceId?.let { put("claimed_device_id", it) }
            },
        )
    }

    /** The legacy content (`io.element.call.encryption_keys`): the key is named twice. */
    fun toLegacyJson(): JsonObject = kotlinx.serialization.json.buildJsonObject {
        put("room_id", roomId)
        put("member_id", memberId)
        val mediaKey = kotlinx.serialization.json.buildJsonObject {
            put("index", keyIndex)
            put("key", base64Encode(key))
        }
        put("media_key", mediaKey)
        // Deprecated, but still sent for the clients of the compatibility mode.
        put("keys", mediaKey)
        put(
            "member",
            kotlinx.serialization.json.buildJsonObject {
                claimedDeviceId?.let { put("claimed_device_id", it) }
                put("id", memberId)
            },
        )
    }

    override fun equals(other: Any?): Boolean =
        other is RtcEncryptionKeyMessage &&
            roomId == other.roomId && memberId == other.memberId &&
            keyIndex == other.keyIndex && key.contentEquals(other.key) &&
            claimedDeviceId == other.claimedDeviceId

    override fun hashCode(): Int = 31 * (31 * memberId.hashCode() + keyIndex) + key.contentHashCode()

    companion object {
        const val EVENT_TYPE = "m.rtc.encryption_key"
        const val EVENT_TYPE_UNSTABLE = "io.element.call.encryption_keys"

        fun fromJson(content: JsonObject): RtcEncryptionKeyMessage? {
            val roomId = (content["room_id"] as? JsonPrimitive)?.contentOrNull ?: return null
            // The stable form names it member_id; the reference implementation nests `member`.
            val memberId = (content["member_id"] as? JsonPrimitive)?.contentOrNull
                ?: ((content["member"] as? JsonObject)?.get("id") as? JsonPrimitive)?.contentOrNull
                ?: return null
            // The legacy form names the key `keys` as well.
            val mediaKey = (content["media_key"] as? JsonObject)
                ?: (content["keys"] as? JsonObject)
                ?: return null
            val index = mediaKey["index"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return null
            val key = mediaKey["key"]?.jsonPrimitive?.contentOrNull?.let { base64Decode(it) } ?: return null
            val claimed = (content["member"] as? JsonObject)?.get("claimed_device_id")
                ?.let { (it as? JsonPrimitive)?.contentOrNull }
                ?: (content["claimed_device_id"] as? JsonPrimitive)?.contentOrNull
            return RtcEncryptionKeyMessage(roomId, memberId, index, key, claimed)
        }
    }
}

private const val BASE64_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"

/** Standard unpadded base64, as the Matrix spec encodes keys (no java.util.Base64: API 26). */
internal fun base64Encode(bytes: ByteArray): String {
    val out = StringBuilder((bytes.size * 4 + 2) / 3)
    var i = 0
    while (i + 2 < bytes.size) {
        val n = ((bytes[i].toInt() and 0xff) shl 16) or
            ((bytes[i + 1].toInt() and 0xff) shl 8) or
            (bytes[i + 2].toInt() and 0xff)
        out.append(BASE64_ALPHABET[n ushr 18 and 63])
            .append(BASE64_ALPHABET[n ushr 12 and 63])
            .append(BASE64_ALPHABET[n ushr 6 and 63])
            .append(BASE64_ALPHABET[n and 63])
        i += 3
    }
    when (bytes.size - i) {
        1 -> {
            val n = (bytes[i].toInt() and 0xff) shl 16
            out.append(BASE64_ALPHABET[n ushr 18 and 63]).append(BASE64_ALPHABET[n ushr 12 and 63])
        }
        2 -> {
            val n = ((bytes[i].toInt() and 0xff) shl 16) or ((bytes[i + 1].toInt() and 0xff) shl 8)
            out.append(BASE64_ALPHABET[n ushr 18 and 63])
                .append(BASE64_ALPHABET[n ushr 12 and 63])
                .append(BASE64_ALPHABET[n ushr 6 and 63])
        }
    }
    return out.toString()
}

/** Inverse of [base64Encode]; null for invalid input. */
internal fun base64Decode(text: String): ByteArray? {
    val clean = text.trim().trimEnd('=')
    if (clean.isEmpty()) return ByteArray(0)
    val out = ByteArray(clean.length * 3 / 4)
    var buffer = 0
    var bits = 0
    var index = 0
    for (char in clean) {
        val value = BASE64_ALPHABET.indexOf(char)
        if (value < 0) return null
        buffer = (buffer shl 6) or value
        bits += 6
        if (bits >= 8) {
            bits -= 8
            out[index++] = (buffer ushr bits and 0xff).toByte()
        }
    }
    return out.copyOf(index)
}
