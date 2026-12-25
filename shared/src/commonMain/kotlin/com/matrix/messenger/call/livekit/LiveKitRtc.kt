package com.matrix.messenger.call.livekit

import kotlinx.coroutines.CoroutineDispatcher
import com.matrix.messenger.call.e2ee.RtcMediaKeySource
import kotlinx.coroutines.flow.StateFlow

/**
 * Platform-independent view of the WebRTC objects a LiveKit session needs. The two
 * platform bindings (org.webrtc on Android, webrtc-java on desktop) differ in package
 * names only; both keep Unified Plan semantics, so the signalling code stays common.
 */

internal enum class RtcTrackKind { AUDIO, VIDEO }

internal enum class RtcConnectionState { NEW, CONNECTING, CONNECTED, DISCONNECTED, FAILED, CLOSED }

internal enum class RtcSignalingState { STABLE, HAVE_LOCAL_OFFER, HAVE_REMOTE_OFFER, CLOSED }

/** An encoding of a published video track; one per simulcast layer, lowest quality first. */
internal data class RtcEncoding(
    val rid: String? = null,
    val active: Boolean = true,
    val maxBitrateBps: Int? = null,
    val maxFramerate: Int? = null,
    val scaleResolutionDownBy: Double? = null,
)

/**
 * A local or remote media track.
 *
 * [native] is the platform track (`org.webrtc.VideoTrack` / `dev.onvoid.webrtc.media.video.VideoTrack`);
 * the video views take it as `Any`, as they do for 1:1 calls.
 */
internal abstract class RtcTrack(val native: Any, val kind: RtcTrackKind) {
    abstract val id: String

    /** Frame size of a local video track when the platform knows it; 0 otherwise. */
    open val width: Int get() = 0
    open val height: Int get() = 0

    abstract fun setEnabled(enabled: Boolean)

    val isVideo: Boolean get() = kind == RtcTrackKind.VIDEO
}

internal interface RtcDataChannel {
    val label: String
    fun send(bytes: ByteArray): Boolean
    fun close()
    /** Delivers the incoming binary payloads of the channel. */
    fun observe(onMessage: (ByteArray) -> Unit)
}

internal interface RtcPeerConnectionObserver {
    fun onIceCandidate(candidate: IceCandidateJson)
    fun onConnectionChange(state: RtcConnectionState)
    fun onRenegotiationNeeded()
    fun onDataChannel(channel: RtcDataChannel)
    /** A remote track arrived; [streamIds] are the `a=msid` stream ids of its description. */
    fun onTrack(track: RtcTrack, streamIds: List<String>)
}

internal interface RtcPeerConnection {
    val connectionState: StateFlow<RtcConnectionState>
    val signalingState: RtcSignalingState
    /** The description that is currently applied locally / remotely, for a session resume. */
    val localDescription: SessionDescriptionInfo?
    val remoteDescription: SessionDescriptionInfo?
    fun createDataChannel(label: String, ordered: Boolean, maxRetransmits: Int?): RtcDataChannel?
    /** Adds a sending transceiver for [track]; the track id becomes the client id the server matches. */
    fun addTrack(track: RtcTrack, streamIds: List<String>, encodings: List<RtcEncoding>)
    /**
     * The media keys of the call; null when the call is not encrypted.
     *
     * The keys arrive over the course of the call, so the platform is told
     * about them again whenever they change.
     */
    fun setMediaKeys(keys: RtcMediaKeySource?)

    /**
     * The identity the media backend knows a participant by.
     *
     * The identity can arrive after the track of that participant, so it is
     * reported separately: the media of a participant can only be decrypted
     * once its identity is known.
     */
    fun setParticipantIdentity(participantSid: String, identity: String)
    /** Stops sending [track] and releases its m-section on the next negotiation. */
    fun removeTrack(track: RtcTrack)
    suspend fun createOffer(iceRestart: Boolean = false): SessionDescriptionInfo
    suspend fun createAnswer(): SessionDescriptionInfo
    suspend fun setLocalDescription(description: SessionDescriptionInfo)
    suspend fun setRemoteDescription(description: SessionDescriptionInfo)
    fun addIceCandidate(candidate: IceCandidateJson)
    fun restartIce()
    fun close()
}

/**
 * The factories of one platform. One instance owns the peer connection factory, so
 * audio and video tracks of a session belong to the same native context.
 */
internal interface RtcPlatform {
    /** EGL context for video views; null where the platform renders without one. */
    val eglContext: Any?

    /** Every [RtcPeerConnection] method is called on this dispatcher. */
    val dispatcher: CoroutineDispatcher

    var preferredVideoDevice: String?
    var preferredAudioInputDevice: String?

    /** When set, a camera track comes from here instead of a device; tests feed it frames. */
    var syntheticCamera: ((width: Int, height: Int) -> RtcTrack?)?

    fun createPeerConnection(iceServers: List<IceServerInfo>, observer: RtcPeerConnectionObserver): RtcPeerConnection
    fun createAudioTrack(): RtcTrack
    /** The camera track, or null when there is no camera or it cannot be opened. */
    fun createCameraTrack(width: Int, height: Int, framerate: Int): RtcTrack?
    /** The selected screen or window, or null when nothing was selected or sharing is unavailable. */
    fun createScreenShareTrack(sourceId: Long?): RtcTrack?
    fun switchCamera(track: RtcTrack)
    fun setSpeakerphone(enabled: Boolean)
    fun disposeTrack(track: RtcTrack)
    fun dispose()
}

internal expect fun createLiveKitRtcPlatform(): RtcPlatform

private val trackCounter = java.util.concurrent.atomic.AtomicLong()

/**
 * Track ids are what the server matches an `add_track` request against (the client id is the
 * track id in the SDP), so they must stay unique per device for the life of a room session.
 */
internal fun newTrackId(kind: String): String = "mt-$kind-${trackCounter.incrementAndGet()}"

/** The camera resolutions a call may publish, lowest first. */
internal object VideoPresets {
    val camera = listOf(1280 to 720, 960 to 540, 640 to 480, 640 to 360, 320 to 240)
    val framerate = 24

/**
 * Three simulcast layers as Element Call publishes them: 180p, 360p and the full frame
 * ([width] and [height] are the captured size; the layers follow its shorter side).
 */
fun cameraEncodings(width: Int, height: Int): List<RtcEncoding> {
    val short = maxOf(1, minOf(width, height))
    return listOf(
        RtcEncoding(rid = "q", active = true, maxBitrateBps = 150_000, maxFramerate = 15, scaleResolutionDownBy = scaleFor(short, 180)),
        RtcEncoding(rid = "h", active = true, maxBitrateBps = 500_000, maxFramerate = framerate, scaleResolutionDownBy = scaleFor(short, 360)),
        RtcEncoding(rid = "f", active = true, maxBitrateBps = 1_700_000, maxFramerate = framerate),
    )
}

/** A screen share gets two layers so that small tiles do not pay for the full frame. */
fun screenShareEncodings(width: Int, height: Int): List<RtcEncoding> {
    val short = maxOf(1, minOf(width, height))
    return listOf(
        RtcEncoding(rid = "h", active = true, maxBitrateBps = 1_500_000, maxFramerate = framerate, scaleResolutionDownBy = scaleFor(short, 540)),
        RtcEncoding(rid = "f", active = true, maxBitrateBps = 3_000_000, maxFramerate = framerate),
    )
}

/** How much a layer has to be scaled down to reach [target] pixels on the short side; never below 1. */
private fun scaleFor(short: Int, target: Int): Double = maxOf(1.0, short.toDouble() / target)
}
