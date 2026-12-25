package com.matrix.messenger.call.livekit

import com.matrix.messenger.call.e2ee.RtcMediaKeySource
import dev.onvoid.webrtc.CreateSessionDescriptionObserver
import dev.onvoid.webrtc.PeerConnectionFactory
import dev.onvoid.webrtc.PeerConnectionObserver
import dev.onvoid.webrtc.RTCAnswerOptions
import dev.onvoid.webrtc.RTCConfiguration
import dev.onvoid.webrtc.RTCDataChannel
import dev.onvoid.webrtc.RTCDataChannelBuffer
import dev.onvoid.webrtc.RTCDataChannelInit
import dev.onvoid.webrtc.RTCDataChannelObserver
import dev.onvoid.webrtc.RTCIceCandidate
import dev.onvoid.webrtc.RTCIceServer
import dev.onvoid.webrtc.RTCOfferOptions
import dev.onvoid.webrtc.RTCPeerConnection
import dev.onvoid.webrtc.RTCPeerConnectionState
import dev.onvoid.webrtc.RTCRtpEncodingParameters
import dev.onvoid.webrtc.RTCRtpReceiver
import dev.onvoid.webrtc.RTCRtpTransceiverDirection
import dev.onvoid.webrtc.RTCRtpTransceiverInit
import dev.onvoid.webrtc.RTCSdpType
import dev.onvoid.webrtc.RTCSessionDescription
import dev.onvoid.webrtc.SetSessionDescriptionObserver
import dev.onvoid.webrtc.media.MediaDevices
import dev.onvoid.webrtc.media.MediaStream
import dev.onvoid.webrtc.media.MediaStreamTrack
import dev.onvoid.webrtc.media.audio.AudioDeviceModule
import dev.onvoid.webrtc.media.audio.AudioOptions
import dev.onvoid.webrtc.media.video.CustomVideoSource
import dev.onvoid.webrtc.media.video.NativeI420Buffer
import dev.onvoid.webrtc.media.video.VideoDeviceSource
import dev.onvoid.webrtc.media.video.VideoFrame
import dev.onvoid.webrtc.media.video.VideoTrack
import dev.onvoid.webrtc.media.video.desktop.DesktopCapturer
import dev.onvoid.webrtc.media.video.desktop.ScreenCapturer
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * LiveKit WebRTC on desktop over webrtc-java (JNI bindings to Google WebRTC). The peer
 * connections of a session share one factory and one calling thread.
 */
internal actual fun createLiveKitRtcPlatform(): RtcPlatform = DesktopRtcPlatform()

private class DesktopTrack(
    val nativeTrack: MediaStreamTrack,
    kind: RtcTrackKind,
    /** The frame size while the track is live; null when it is not captured video. */
    private val frameSize: (() -> Pair<Int, Int>?)? = null,
    private val release: () -> Unit = {},
) : RtcTrack(nativeTrack, kind) {
    override val id: String get() = nativeTrack.id
    override val width: Int get() = frameSize?.invoke()?.first ?: 0
    override val height: Int get() = frameSize?.invoke()?.second ?: 0
    override fun setEnabled(enabled: Boolean) {
        runCatching { nativeTrack.setEnabled(enabled) }
    }
    fun dispose() = runCatching { release() }
}

/** A video track whose frames come from the caller instead of a camera or a screen. */
internal class FrameVideoTrack internal constructor(val track: RtcTrack, private val source: CustomVideoSource) {
    /** Sends one plain grey frame of the track's size; [luma] is its brightness, 0..255. */
    fun pushFrame(luma: Int) {
        val buffer = NativeI420Buffer.allocate(track.width, track.height)
        fill(buffer.dataY, luma.toByte())
        fill(buffer.dataU, 128.toByte())
        fill(buffer.dataV, 128.toByte())
        val frame = VideoFrame(buffer, 0, System.nanoTime())
        runCatching {
            frame.retain()
            source.pushFrame(frame)
        }
        runCatching { frame.release() }
    }

    private fun fill(plane: ByteBuffer, value: Byte) {
        plane.rewind()
        while (plane.hasRemaining()) plane.put(value)
    }
}

private class DesktopDataChannel(private val channel: RTCDataChannel) : RtcDataChannel {
    override val label: String get() = channel.label

    override fun send(bytes: ByteArray): Boolean = try {
        channel.send(RTCDataChannelBuffer(ByteBuffer.wrap(bytes), true))
        true
    } catch (failure: Exception) {
        false
    }

    override fun close() {
        runCatching { channel.close() }
    }

    override fun observe(onMessage: (ByteArray) -> Unit) {
        channel.registerObserver(object : RTCDataChannelObserver {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onStateChange() = Unit
            override fun onMessage(buffer: RTCDataChannelBuffer) {
                val bytes = ByteArray(buffer.data.remaining()).also { buffer.data.get(it) }
                onMessage(bytes)
            }
        })
    }
}

private class DesktopPeerConnection(private val pc: RTCPeerConnection) : RtcPeerConnection {
    private val state = MutableStateFlow(RtcConnectionState.NEW)
    override val connectionState: StateFlow<RtcConnectionState> = state.asStateFlow()
    override val signalingState: RtcSignalingState
        get() = when (pc.signalingState) {
            dev.onvoid.webrtc.RTCSignalingState.STABLE -> RtcSignalingState.STABLE
            dev.onvoid.webrtc.RTCSignalingState.HAVE_LOCAL_OFFER -> RtcSignalingState.HAVE_LOCAL_OFFER
            dev.onvoid.webrtc.RTCSignalingState.HAVE_REMOTE_OFFER -> RtcSignalingState.HAVE_REMOTE_OFFER
            else -> RtcSignalingState.CLOSED
        }

    override val localDescription: SessionDescriptionInfo?
        get() = pc.localDescription?.let { SessionDescriptionInfo(it.sdpType.name.lowercase(), it.sdp) }
    override val remoteDescription: SessionDescriptionInfo?
        get() = pc.remoteDescription?.let { SessionDescriptionInfo(it.sdpType.name.lowercase(), it.sdp) }
    private var remoteDescriptionSet = false
    private val pendingCandidates = mutableListOf<RTCIceCandidate>()
    private val closed = AtomicBoolean(false)

    /** The keys of the call; null while the call is not encrypted. */
    @Volatile
    private var mediaKeys: RtcMediaKeySource? = null

    /** The identities of the participants, by the id the server gave them. */
    private val participantIdentities = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** The identity of a participant, by the id the server gave it. */
    fun identityOf(participantSid: String): String? = participantIdentities[participantSid]

    /** The keys of the call. */
    fun keys(): RtcMediaKeySource? = mediaKeys

    fun updateState(value: RTCPeerConnectionState) {
        state.value = when (value) {
            RTCPeerConnectionState.NEW -> RtcConnectionState.NEW
            RTCPeerConnectionState.CONNECTING -> RtcConnectionState.CONNECTING
            RTCPeerConnectionState.CONNECTED -> RtcConnectionState.CONNECTED
            RTCPeerConnectionState.DISCONNECTED -> RtcConnectionState.DISCONNECTED
            RTCPeerConnectionState.FAILED -> RtcConnectionState.FAILED
            RTCPeerConnectionState.CLOSED -> RtcConnectionState.CLOSED
        }
    }

    override fun createDataChannel(label: String, ordered: Boolean, maxRetransmits: Int?): RtcDataChannel? =
        pc.createDataChannel(
            label,
            RTCDataChannelInit().apply {
                this.ordered = ordered
                if (maxRetransmits != null) this.maxRetransmits = maxRetransmits
            },
        )?.let(::DesktopDataChannel)

    override fun addTrack(track: RtcTrack, streamIds: List<String>, encodings: List<RtcEncoding>) {
        val native = (track as? DesktopTrack)?.nativeTrack ?: return
        pc.addTransceiver(
            native,
            RTCRtpTransceiverInit().apply {
                direction = RTCRtpTransceiverDirection.SEND_ONLY
                this.streamIds = streamIds
                sendEncodings = encodings.map { encoding ->
                    RTCRtpEncodingParameters().apply {
                        rid = encoding.rid
                        active = encoding.active
                        if (encoding.maxBitrateBps != null) maxBitrate = encoding.maxBitrateBps
                        if (encoding.maxFramerate != null) maxFramerate = encoding.maxFramerate.toDouble()
                        if (encoding.scaleResolutionDownBy != null) scaleResolutionDownBy = encoding.scaleResolutionDownBy
                    }
                }
            },
        )
        // The frames we send are sealed with the key of the call.
        val sender = pc.senders.firstOrNull { it.track?.id == native.id } ?: return
        sender.setTransform(
            DesktopFrameCipher(
                direction = RtcCipherDirection.SEND,
                participantIdentity = { null },
                keySource = { mediaKeys },
            ),
        )
    }

    override fun setMediaKeys(keys: RtcMediaKeySource?) {
        mediaKeys = keys
    }

    override fun setParticipantIdentity(participantSid: String, identity: String) {
        participantIdentities[participantSid] = identity
    }

    override fun removeTrack(track: RtcTrack) {
        pc.senders.firstOrNull { it.track?.id == track.id }?.let { pc.removeTrack(it) }
    }

    override suspend fun createOffer(iceRestart: Boolean): SessionDescriptionInfo {
        val offer = awaitCreated { callback -> pc.createOffer(RTCOfferOptions().apply { this.iceRestart = iceRestart }, callback) }
        return SessionDescriptionInfo("offer", offer.sdp)
    }

    override suspend fun createAnswer(): SessionDescriptionInfo {
        val answer = awaitCreated { callback -> pc.createAnswer(RTCAnswerOptions(), callback) }
        return SessionDescriptionInfo("answer", answer.sdp)
    }

    override suspend fun setLocalDescription(description: SessionDescriptionInfo) {
        val type = if (description.type == "answer") RTCSdpType.ANSWER else RTCSdpType.OFFER
        awaitSet { callback -> pc.setLocalDescription(RTCSessionDescription(type, description.sdp), callback) }
    }

    override suspend fun setRemoteDescription(description: SessionDescriptionInfo) {
        val type = if (description.type == "offer") RTCSdpType.OFFER else RTCSdpType.ANSWER
        awaitSet { callback -> pc.setRemoteDescription(RTCSessionDescription(type, description.sdp), callback) }
        remoteDescriptionSet = true
        pendingCandidates.forEach { runCatching { pc.addIceCandidate(it) } }
        pendingCandidates.clear()
    }

    override fun addIceCandidate(candidate: IceCandidateJson) {
        val ice = RTCIceCandidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.candidate)
        if (remoteDescriptionSet) runCatching { pc.addIceCandidate(ice) } else pendingCandidates.add(ice)
    }

    override fun restartIce() {
        runCatching { pc.restartIce() }
    }

    override fun close() {
        if (!closed.compareAndSet(false, true)) return
        // Not the audio device: the factory behind it is shared by the other connection of the
        // session and by the connections a rejoin creates.
        runCatching { pc.close() }
    }

    private suspend fun awaitCreated(action: (CreateSessionDescriptionObserver) -> Unit): RTCSessionDescription =
        suspendCancellableCoroutine { continuation ->
            action(object : CreateSessionDescriptionObserver {
                override fun onSuccess(description: RTCSessionDescription) {
                    if (continuation.isActive) continuation.resume(description)
                }

                override fun onFailure(error: String) {
                    if (continuation.isActive) continuation.resumeWithException(RuntimeException(error))
                }
            })
        }

    private suspend fun awaitSet(action: (SetSessionDescriptionObserver) -> Unit) {
        suspendCancellableCoroutine { continuation ->
            action(object : SetSessionDescriptionObserver {
                override fun onSuccess() {
                    if (continuation.isActive) continuation.resume(Unit)
                }

                override fun onFailure(error: String) {
                    if (continuation.isActive) continuation.resumeWithException(RuntimeException(error))
                }
            })
        }
    }
}

internal class DesktopRtcPlatform : RtcPlatform {
    private val thread = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MatrixTalk LiveKit RTC").apply { isDaemon = true }
    }

    /** All peer connection calls are serialized on one thread, as the native bindings expect. */
    override val dispatcher: CoroutineDispatcher = thread.asCoroutineDispatcher()

    override val eglContext: Any? = null

    override var preferredVideoDevice: String? = null
    override var preferredAudioInputDevice: String? = null
    override var syntheticCamera: ((width: Int, height: Int) -> RtcTrack?)? = null

    private var audioDeviceModule: AudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null
    private var disposed = false

    private fun requireFactory(): PeerConnectionFactory {
        factory?.let { return it }
        val adm = AudioDeviceModule()
        audioDeviceModule = adm
        // The persisted microphone selection, by device descriptor.
        preferredAudioInputDevice?.let { descriptor ->
            runCatching {
                MediaDevices.getAudioCaptureDevices().firstOrNull { it.descriptor == descriptor }
                    ?.let { adm.setRecordingDevice(it) }
            }
        }
        return PeerConnectionFactory(adm).also { factory = it }
    }

    override fun createPeerConnection(iceServers: List<IceServerInfo>, observer: RtcPeerConnectionObserver): RtcPeerConnection {
        val factory = requireFactory()
        val servers = iceServers.flatMap { server ->
            server.urls.map { url ->
                RTCIceServer().apply {
                    urls = listOf(url)
                    if (server.username.isNotEmpty()) username = server.username
                    if (server.credential.isNotEmpty()) password = server.credential
                }
            }
        }.ifEmpty { listOf(RTCIceServer().apply { urls = listOf(DEFAULT_STUN) }) }
        val config = RTCConfiguration().apply { this.iceServers = servers }
        // The wrapper exists only once the native connection does; the observer keeps its state current from then on.
        var session: DesktopPeerConnection? = null
        val wrapper = object : PeerConnectionObserver {
            override fun onIceCandidate(candidate: RTCIceCandidate) {
                observer.onIceCandidate(IceCandidateJson(candidate.sdp, candidate.sdpMLineIndex, candidate.sdpMid))
            }

            override fun onConnectionChange(state: RTCPeerConnectionState) {
                session?.updateState(state)
                observer.onConnectionChange(
                    when (state) {
                        RTCPeerConnectionState.NEW -> RtcConnectionState.NEW
                        RTCPeerConnectionState.CONNECTING -> RtcConnectionState.CONNECTING
                        RTCPeerConnectionState.CONNECTED -> RtcConnectionState.CONNECTED
                        RTCPeerConnectionState.DISCONNECTED -> RtcConnectionState.DISCONNECTED
                        RTCPeerConnectionState.FAILED -> RtcConnectionState.FAILED
                        RTCPeerConnectionState.CLOSED -> RtcConnectionState.CLOSED
                    },
                )
            }

            override fun onRenegotiationNeeded() = observer.onRenegotiationNeeded()

            override fun onDataChannel(channel: RTCDataChannel) = observer.onDataChannel(DesktopDataChannel(channel))

            override fun onAddTrack(receiver: RTCRtpReceiver, streams: Array<out MediaStream>) {
                val track = receiver.track ?: return
                val kind = if (track is VideoTrack) RtcTrackKind.VIDEO else RtcTrackKind.AUDIO
                val streamIds = streams.map { it.id() }
                // The server labels the stream of a participant `<participant sid>|<track sid>`.
                val participantSid = streamIds.firstOrNull().orEmpty().substringBefore('|')
                // The frames we get are opened with the key of the participant they belong to.
                receiver.setTransform(
                    DesktopFrameCipher(
                        direction = RtcCipherDirection.RECEIVE,
                        participantIdentity = { session?.identityOf(participantSid) },
                        keySource = { session?.keys() },
                    ),
                )
                observer.onTrack(DesktopTrack(track, kind), streamIds)
            }
        }
        val connection = factory.createPeerConnection(config, wrapper)
            ?: error("PeerConnection could not be created")
        // The device switches belong to the factory, and a connection that was closed may have
        // turned them off: every connection of a session carries sound in both directions.
        runCatching { connection.setAudioPlayout(true) }
        runCatching { connection.setAudioRecording(true) }
        return DesktopPeerConnection(connection).also { session = it }
    }

    override fun createAudioTrack(): RtcTrack {
        val factory = requireFactory()
        val source = factory.createAudioSource(
            AudioOptions().apply {
                echoCancellation = true
                noiseSuppression = true
                autoGainControl = true
            },
        )
        val track = factory.createAudioTrack(newTrackId("audio"), source)
        return DesktopTrack(track, RtcTrackKind.AUDIO) {
            runCatching { track.dispose() }
            runCatching { source.dispose() }
        }
    }

    override fun createCameraTrack(width: Int, height: Int, framerate: Int): RtcTrack? {
        syntheticCamera?.let { return it(width, height) }
        val factory = requireFactory()
        return runCatching {
            val devices = MediaDevices.getVideoCaptureDevices()
            val device = devices.firstOrNull { it.descriptor == preferredVideoDevice }
                ?: devices.firstOrNull { it.name == preferredVideoDevice }
                ?: devices.firstOrNull() ?: return null
            // The capability closest to the requested size, in 640..1280 width as the 1:1 engine does.
            val capabilities = MediaDevices.getVideoCaptureCapabilities(device)
            val capability = capabilities.filter { it.width in 640..width && it.width <= 1280 }
                .minByOrNull { kotlin.math.abs(it.height - height) }
                ?: capabilities.firstOrNull { it.width >= 640 && it.width <= 1280 }
                ?: capabilities.firstOrNull() ?: return null
            val source = VideoDeviceSource()
            source.setVideoCaptureDevice(device)
            source.setVideoCaptureCapability(capability)
            source.start()
            val track = factory.createVideoTrack(newTrackId("camera"), source)
            DesktopTrack(track, RtcTrackKind.VIDEO, { capability.width to capability.height }) {
                runCatching { source.stop() }
                runCatching { source.dispose() }
                runCatching { track.dispose() }
            }
        }.getOrNull()
    }

    override fun createScreenShareTrack(sourceId: Long?): RtcTrack? {
        val factory = requireFactory()
        if (sourceId == null) return null
        return runCatching {
            val capturer = ScreenCapturer()
            val source = capturer.desktopSources.firstOrNull { it.id == sourceId } ?: run {
                capturer.dispose()
                return null
            }
            val customSource = CustomVideoSource()
            // The frame size is the screen's, known once the first frame arrived.
            var capturedSize: Pair<Int, Int>? = null
            capturer.selectSource(source)
            capturer.setMaxFrameRate(framerate)
            capturer.start { result, frame ->
                if (result == DesktopCapturer.Result.SUCCESS && frame != null) {
                    if (capturedSize == null) capturedSize = frame.buffer.width to frame.buffer.height
                    runCatching {
                        frame.retain()
                        customSource.pushFrame(frame)
                    }
                    runCatching { frame.release() }
                }
            }
            val track = factory.createVideoTrack(newTrackId("screen"), customSource)
            DesktopTrack(track, RtcTrackKind.VIDEO, { capturedSize }) {
                runCatching { capturer.dispose() }
                runCatching { track.dispose() }
                runCatching { customSource.dispose() }
            }
        }.getOrNull()
    }

    /** A track fed by the caller with plain frames; the caller pushes them through the result. */
    internal fun createFrameVideoTrack(width: Int, height: Int): FrameVideoTrack {
        val factory = requireFactory()
        val source = CustomVideoSource()
        val track = factory.createVideoTrack(newTrackId("frame"), source)
        return FrameVideoTrack(
            DesktopTrack(track, RtcTrackKind.VIDEO, { width to height }) {
                runCatching { source.dispose() }
                runCatching { track.dispose() }
            },
            source,
        )
    }

    override fun switchCamera(track: RtcTrack) = Unit

    override fun setSpeakerphone(enabled: Boolean) = Unit

    override fun disposeTrack(track: RtcTrack) {
        (track as? DesktopTrack)?.dispose()
    }

    override fun dispose() {
        if (disposed) return
        disposed = true
        // The microphone and the speaker are released with the session, not with a connection.
        runCatching { audioDeviceModule?.stopRecording() }
        runCatching { audioDeviceModule?.stopPlayout() }
        runCatching { factory?.dispose() }
        factory = null
        runCatching { audioDeviceModule?.dispose() }
        audioDeviceModule = null
        thread.shutdown()
    }

    private companion object {
        const val DEFAULT_STUN = "stun:stun.l.google.com:19302"
        const val framerate = 15
    }
}
