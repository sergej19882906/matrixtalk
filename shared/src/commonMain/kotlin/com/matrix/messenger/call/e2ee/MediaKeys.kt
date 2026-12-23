package com.matrix.messenger.call.e2ee

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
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

    /** The AES key of one media key; the index is carried in the frame header, not derived. */
    fun frameKey(secret: ByteArray, salt: ByteArray = RATCHET_SALT): ByteArray =
        Hkdf.derive(secret, salt, INFO, FRAME_KEY_BITS / 8)

    /** The next chain key of the ratchet. */
    fun ratchet(secret: ByteArray, salt: ByteArray = RATCHET_SALT): ByteArray =
        Hkdf.derive(secret, salt, INFO, 32)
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

    fun clear() {
        for (i in keys.indices) keys[i] = null
    }
}

/**
 * One `m.rtc.encryption_key` to-device message (MSC4143): the sender's media key of a slot.
 *
 * The reference implementation still sends the unstable type
 * `io.element.call.encryption_keys` with extra fields; both shapes are read here.
 * A message MUST only be trusted when it arrived Olm-encrypted AND its [memberId]
 * matches the member event of the sending device - the caller checks the latter.
 */
internal data class RtcEncryptionKeyMessage(
    val roomId: String,
    val memberId: String,
    val keyIndex: Int,
    val key: ByteArray,
    val claimedDeviceId: String? = null,
) {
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
        claimedDeviceId?.let { put("claimed_device_id", it) }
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
            val mediaKey = (content["media_key"] as? JsonObject) ?: return null
            val index = mediaKey["index"]?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: return null
            val key = mediaKey["key"]?.jsonPrimitive?.contentOrNull?.let { base64Decode(it) } ?: return null
            val claimed = (content["claimed_device_id"] as? JsonPrimitive)?.contentOrNull
                ?: ((content["member"] as? JsonObject)?.get("claimed_device_id") as? JsonPrimitive)?.contentOrNull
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

/**
 * Frame-level encryption proof of concept.
 *
 * A frame is sealed with AES-GCM under the frame key of its key id; the header
 * (key id and a per-sender counter) is authenticated as additional data. This is
 * the shape of an SFrame frame, but NOT yet the exact SFrame wire format, so it is
 * not interoperable with Element Call - see docs/STAGE-0-CAPABILITIES.md.
 */
internal object FrameCipher {
    const val HEADER_BYTES = 9
    private const val TAG_BITS = 128

    /** Encrypts one frame; the counter must never repeat under the same key. */
    fun seal(frame: ByteArray, keyId: Int, counter: Long, key: ByteArray): ByteArray {
        val header = header(keyId, counter)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(
            Cipher.ENCRYPT_MODE,
            SecretKeySpec(key, "AES"),
            GCMParameterSpec(TAG_BITS, iv(header)),
        )
        cipher.updateAAD(header)
        return header + cipher.doFinal(frame)
    }

    /** Decrypts one frame; null when it was tampered with or the key is wrong. */
    fun open(sealed: ByteArray, key: ByteArray): ByteArray? {
        if (sealed.size <= HEADER_BYTES) return null
        val header = sealed.copyOfRange(0, HEADER_BYTES)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        return runCatching {
            cipher.init(
                Cipher.DECRYPT_MODE,
                SecretKeySpec(key, "AES"),
                GCMParameterSpec(TAG_BITS, iv(header)),
            )
            cipher.updateAAD(header)
            cipher.doFinal(sealed, HEADER_BYTES, sealed.size - HEADER_BYTES)
        }.getOrNull()
    }

    fun keyIdOf(sealed: ByteArray): Int? =
        if (sealed.size <= HEADER_BYTES) null else sealed[0].toInt() and 0xff

    fun counterOf(sealed: ByteArray): Long? {
        if (sealed.size <= HEADER_BYTES) return null
        var value = 0L
        for (i in 1..8) value = (value shl 8) or (sealed[i].toLong() and 0xff)
        return value
    }

    private fun header(keyId: Int, counter: Long): ByteArray {
        val bytes = ByteArray(HEADER_BYTES)
        bytes[0] = (keyId and 0xff).toByte()
        for (i in 0 until 8) {
            bytes[1 + i] = ((counter ushr (56 - 8 * i)) and 0xff).toByte()
        }
        return bytes
    }

    /** A nonce that never repeats for one key: the header is unique per sender and counter. */
    private fun iv(header: ByteArray): ByteArray =
        ByteArray(12).also { header.copyInto(it, startIndex = 0, endIndex = minOf(12, header.size)) }
}
