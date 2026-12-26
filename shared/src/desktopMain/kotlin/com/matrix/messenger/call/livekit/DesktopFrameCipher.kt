package com.matrix.messenger.call.livekit

import com.matrix.messenger.call.e2ee.LiveKitFrame
import com.matrix.messenger.call.e2ee.MediaKeyDerivation
import com.matrix.messenger.call.e2ee.RtcMediaKeySource
import dev.onvoid.webrtc.RTCEncodedFrame
import dev.onvoid.webrtc.RTCEncodedFrameTransformer
import dev.onvoid.webrtc.RTCEncodedVideoFrame
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/** Which way the frames of a track travel. */
internal enum class RtcCipherDirection {
    /** Our own media: the frames are sealed with our key. */
    SEND,

    /** The media of another participant: the frames are opened with their key. */
    RECEIVE,
}

/**
 * The cipher of one track of a call.
 *
 * The frames are sealed in the format of LiveKit's frame cryptor, the one
 * MSC4195 asks for: the header of the frame stays readable, the rest is sealed
 * with AES-GCM under the key of the participant, and the index of the key travels
 * in the clear. A client that does the same - Element Call for instance - can
 * read our media, and we can read theirs.
 *
 * The key of the frame is derived from the media key of the participant with
 * HKDF-SHA256, exactly as the LiveKit SDKs do it, so the keys are interchangeable.
 */
internal class DesktopFrameCipher(
    private val direction: RtcCipherDirection,
    /** The identity of the participant the frames belong to; null while it is unknown. */
    private val participantIdentity: () -> String?,
    /** The keys of the call. */
    private val keySource: () -> RtcMediaKeySource?,
) : RTCEncodedFrameTransformer {
    /** How many frames we sent per synchronization source; the IV counts with them. */
    private val sendCounts = ConcurrentHashMap<Long, AtomicInteger>()

    override fun transform(frame: RTCEncodedFrame) {
        when (direction) {
            RtcCipherDirection.SEND -> seal(frame)
            RtcCipherDirection.RECEIVE -> open(frame)
        }
    }

    /** Seals a frame of our own media. */
    private fun seal(frame: RTCEncodedFrame) {
        val keys = keySource()
        val material = keys?.localKey
        if (material == null) {
            // Without a key the media must not leave the device in the clear.
            frame.drop()
            return
        }
        val bytes = frameBytes(frame)
        if (bytes.isEmpty()) return
        val unencrypted = LiveKitFrame.unencryptedBytes(frame.mimeType, isKeyFrame(frame))
        if (unencrypted == null) {
            // The codec cannot be sealed in this format (H.264 needs its NAL units
            // parsed); a frame the other side cannot read is of no use.
            frame.drop()
            return
        }
        val key = MediaKeyDerivation.frameKey(material)
        val iv = LiveKitFrame.iv(frame.ssrc, frame.timestamp, nextSendCount(frame.ssrc))
        val sealed = LiveKitFrame.seal(
            payload = bytes,
            unencryptedBytes = unencrypted,
            key = key,
            keyIndex = keys.localKeyIndex,
            iv = iv,
        )
        frame.setData(sealed)
    }

    /** Opens a frame of another participant. */
    private fun open(frame: RTCEncodedFrame) {
        val keys = keySource()
        val identity = participantIdentity()
        if (keys == null || identity == null) {
            // The frame cannot be read without the key of its sender.
            frame.drop()
            return
        }
        val bytes = frameBytes(frame)
        val keyIndex = LiveKitFrame.keyIndexOf(bytes)
        val material = keyIndex?.let { keys.keyMaterial(identity, it) }
        if (material == null) {
            frame.drop()
            return
        }
        val unencrypted = LiveKitFrame.unencryptedBytes(frame.mimeType, isKeyFrame(frame))
        if (unencrypted == null) {
            frame.drop()
            return
        }
        val opened = LiveKitFrame.open(
            frame = bytes,
            unencryptedBytes = unencrypted,
            key = MediaKeyDerivation.frameKey(material),
        )
        if (opened == null) {
            // The frame was sealed with another key or it was tampered with.
            frame.drop()
            return
        }
        frame.setData(opened.payload)
    }

    /** The number of frames sent with this synchronization source so far. */
    private fun nextSendCount(ssrc: Long): Int {
        val counter = sendCounts.computeIfAbsent(ssrc) { AtomicInteger(Random.nextInt(0, 0xffff)) }
        return counter.getAndIncrement()
    }

    private companion object {
        /** The bytes of the frame; the buffer of the frame is reused by the binding. */
        fun frameBytes(frame: RTCEncodedFrame): ByteArray {
            val buffer = frame.data ?: return ByteArray(0)
            val copy = buffer.duplicate()
            val bytes = ByteArray(copy.remaining())
            copy.get(bytes)
            return bytes
        }

        /** Whether the frame is a key frame; the audio frames never are. */
        fun isKeyFrame(frame: RTCEncodedFrame): Boolean =
            (frame as? RTCEncodedVideoFrame)?.isKeyFrame == true
    }
}
