package com.matrix.messenger.call.livekit

import android.media.AudioManager
import com.matrix.messenger.call.e2ee.RtcMediaKeySource
import com.matrix.messenger.platform.appContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.webrtc.AudioSource
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DataChannel
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.FrameCryptor
import org.webrtc.FrameCryptorAlgorithm
import org.webrtc.FrameCryptorFactory
import org.webrtc.FrameCryptorKeyDerivationAlgorithm
import org.webrtc.FrameCryptorKeyProvider
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.MediaStreamTrack
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpParameters
import org.webrtc.RtpReceiver
import org.webrtc.RtpSender
import org.webrtc.RtpTransceiver
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoTrack
import java.nio.ByteBuffer
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * LiveKit WebRTC on Android over the Stream build of libwebrtc, the same native stack the
 * 1:1 engine uses. Every peer connection call runs on the main thread, as libwebrtc expects.
 */
internal actual fun createLiveKitRtcPlatform(): RtcPlatform = AndroidRtcPlatform()

/** The salt of the key derivation of the media keys (MSC4195 names it). */
private const val RATCHET_SALT = "LKFrameEncryptionKey"

/** The marker of a frame that was not encrypted; LiveKit's SDKs use the same one. */
private const val MAGIC_BYTES = "LK-ROCKS"

/** The size of the key ring: the index of a media key is one byte (MSC4195). */
private const val KEY_RING_SIZE = 256

/** The size of a frame key; it is the size every LiveKit SDK supports. */
private const val KEY_SIZE_BITS = 128

private class AndroidTrack(
    val nativeTrack: MediaStreamTrack,
    kind: RtcTrackKind,
    override val width: Int = 0,
    override val height: Int = 0,
    private val release: () -> Unit = {},
) : RtcTrack(nativeTrack, kind) {
    override val id: String get() = nativeTrack.id()
    override fun setEnabled(enabled: Boolean) {
        runCatching { nativeTrack.setEnabled(enabled) }
    }
    fun dispose() = runCatching { release() }
}

private class AndroidDataChannel(private val channel: DataChannel) : RtcDataChannel {
    override val label: String get() = channel.label()
    override fun send(bytes: ByteArray): Boolean =
        runCatching { channel.send(DataChannel.Buffer(ByteBuffer.wrap(bytes), true)) }.getOrDefault(false)

    override fun close() {
        runCatching { channel.close() }
    }

    override fun observe(onMessage: (ByteArray) -> Unit) {
        channel.registerObserver(object : DataChannel.Observer {
            override fun onBufferedAmountChange(previousAmount: Long) = Unit
            override fun onStateChange() = Unit
            override fun onMessage(buffer: DataChannel.Buffer) {
                val bytes = ByteArray(buffer.data.remaining()).also { buffer.data.get(it) }
                onMessage(bytes)
            }
        })
    }
}

private class AndroidPeerConnection(
    private val pc: PeerConnection,
    private val factory: PeerConnectionFactory,
) : RtcPeerConnection {
    private val state = MutableStateFlow(RtcConnectionState.NEW)
    override val connectionState: StateFlow<RtcConnectionState> = state.asStateFlow()
    override val signalingState: RtcSignalingState
        get() = when (pc.signalingState()) {
            PeerConnection.SignalingState.STABLE -> RtcSignalingState.STABLE
            PeerConnection.SignalingState.HAVE_LOCAL_OFFER -> RtcSignalingState.HAVE_LOCAL_OFFER
            PeerConnection.SignalingState.HAVE_REMOTE_OFFER -> RtcSignalingState.HAVE_REMOTE_OFFER
            else -> RtcSignalingState.CLOSED
        }

    fun updateState(value: RtcConnectionState) {
        state.value = value
    }

    override val localDescription: SessionDescriptionInfo?
        get() = pc.localDescription?.let { SessionDescriptionInfo(it.type.canonicalForm(), it.description) }
    override val remoteDescription: SessionDescriptionInfo?
        get() = pc.remoteDescription?.let { SessionDescriptionInfo(it.type.canonicalForm(), it.description) }
    private var remoteDescriptionSet = false
    private val pendingCandidates = mutableListOf<IceCandidate>()

    /**
     * The key provider of the native cryptors.
     *
     * The keys are the media keys of the participants (MSC4195); the native
     * cryptor derives the frame key of every participant from them with HKDF,
     * exactly as the LiveKit SDKs do.
     */
    private val keyProvider: FrameCryptorKeyProvider = FrameCryptorFactory.createFrameCryptorKeyProvider(
        // The keys belong to the participants, not to the room.
        false,
        RATCHET_SALT.toByteArray(),
        // MSC4195 rotates the key with its index; a ratchet would only make the
        // two sides disagree about the key.
        0,
        MAGIC_BYTES.toByteArray(),
        // A key is never dropped because a few frames failed to decrypt.
        -1,
        // The index of a media key is one byte.
        KEY_RING_SIZE,
        // A frame without a key is dropped, not sent in the clear.
        true,
        // The derivation MSC4195 asks for.
        FrameCryptorKeyDerivationAlgorithm.HKDF,
        // The key size every LiveKit SDK supports.
        KEY_SIZE_BITS,
    )

    /** The keys of the call; null while the call is not encrypted. */
    private var mediaKeys: RtcMediaKeySource? = null

    /** The identities of the participants, by the id the server gave them. */
    private val participantIdentities = mutableMapOf<String, String>()

    /** The receivers of the call, by the id of the receiver. */
    private val receivers = mutableMapOf<String, RtpReceiver>()

    /** The participant of a receiver, by the id of the receiver. */
    private val receiverParticipants = mutableMapOf<String, String>()

    /** The cryptors of the tracks we receive, by the id of the receiver. */
    private val receiveCryptors = mutableMapOf<String, FrameCryptor>()

    /** The cryptors of the tracks we send, by the id of the sender. */
    private val sendCryptors = mutableMapOf<String, FrameCryptor>()

    override fun createDataChannel(label: String, ordered: Boolean, maxRetransmits: Int?): RtcDataChannel? =
        pc.createDataChannel(
            label,
            DataChannel.Init().apply {
                this.ordered = ordered
                if (maxRetransmits != null) this.maxRetransmits = maxRetransmits
            },
        )?.let(::AndroidDataChannel)

    override fun addTrack(track: RtcTrack, streamIds: List<String>, encodings: List<RtcEncoding>) {
        val native = (track as? AndroidTrack)?.nativeTrack ?: return
        pc.addTransceiver(
            native,
            RtpTransceiver.RtpTransceiverInit(
                RtpTransceiver.RtpTransceiverDirection.SEND_ONLY,
                streamIds,
                encodings.map { encoding ->
                    RtpParameters.Encoding(encoding.rid, encoding.active, 1.0).apply {
                        encoding.maxBitrateBps?.let { maxBitrateBps = it }
                        encoding.maxFramerate?.let { maxFramerate = it }
                        encoding.scaleResolutionDownBy?.let { scaleResolutionDownBy = it }
                    }
                },
            ),
        )
        // The frames we send are sealed with the key of the call.
        val sender = pc.senders.firstOrNull { it.track()?.id() == native.id() } ?: return
        installSenderCryptor(sender)
    }

    /**
     * The keys of the call.
     *
     * The keys arrive over the course of the call, so they are handed over again
     * whenever they change: the media is always sealed with the current key.
     */
    override fun setMediaKeys(keys: RtcMediaKeySource?) {
        mediaKeys = keys
        // Our own key: the frames we send are sealed with it.
        keys?.localKey?.let { keyProvider.setKey(keys.localIdentity, keys.localKeyIndex, it) }
        // The keys of the participants: their frames are opened with them.
        keys?.keys?.forEach { (identity, byIndex) ->
            byIndex.forEach { (index, material) -> keyProvider.setKey(identity, index, material) }
        }
        // The cryptors seal with the index of our own key.
        val index = keys?.localKeyIndex ?: 0
        sendCryptors.values.forEach { it.setKeyIndex(index) }
        installReceiverCryptors()
    }

    /** The identity of a participant, by the id the server gave it. */
    override fun setParticipantIdentity(participantSid: String, identity: String) {
        participantIdentities[participantSid] = identity
        installReceiverCryptors()
    }

    /**
     * A track of another participant arrived.
     *
     * The cryptor of the receiver needs the identity of the participant, so it is
     * installed as soon as the identity is known.
     */
    fun onRemoteTrackAdded(receiver: RtpReceiver, streamIds: List<String>) {
        val participantSid = streamIds.firstOrNull().orEmpty().substringBefore('|')
        receivers[receiver.id()] = receiver
        receiverParticipants[receiver.id()] = participantSid
        installReceiverCryptors()
    }

    /** Seals the frames of a track we send with the key of the call. */
    private fun installSenderCryptor(sender: RtpSender) {
        val identity = mediaKeys?.localIdentity?.takeIf { it.isNotEmpty() } ?: return
        if (sendCryptors.containsKey(sender.id())) return
        val cryptor = FrameCryptorFactory.createFrameCryptorForRtpSender(
            factory,
            sender,
            identity,
            FrameCryptorAlgorithm.AES_GCM,
            keyProvider,
        )
        cryptor.setKeyIndex(mediaKeys?.localKeyIndex ?: 0)
        cryptor.setEnabled(true)
        sendCryptors[sender.id()] = cryptor
    }

    /** Opens the frames of the participants with the key of each of them. */
    private fun installReceiverCryptors() {
        for ((receiverId, receiver) in receivers) {
            if (receiveCryptors.containsKey(receiverId)) continue
            val participantSid = receiverParticipants[receiverId] ?: continue
            val identity = participantIdentities[participantSid] ?: continue
            val cryptor = FrameCryptorFactory.createFrameCryptorForRtpReceiver(
                factory,
                receiver,
                identity,
                FrameCryptorAlgorithm.AES_GCM,
                keyProvider,
            )
            cryptor.setEnabled(true)
            receiveCryptors[receiverId] = cryptor
        }
    }

    override fun removeTrack(track: RtcTrack) {
        pc.senders.firstOrNull { it.track()?.id() == track.id }?.let { pc.removeTrack(it) }
    }

    override suspend fun createOffer(iceRestart: Boolean): SessionDescriptionInfo {
        val constraints = MediaConstraints()
        if (iceRestart) constraints.mandatory.add(MediaConstraints.KeyValuePair("IceRestart", "true"))
        // A publisher offers to send only; nothing is received on it.
        constraints.mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveAudio", "false"))
        constraints.mandatory.add(MediaConstraints.KeyValuePair("OfferToReceiveVideo", "false"))
        val offer = pc.awaitSdp { observer -> createOffer(observer, constraints) }
        return SessionDescriptionInfo("offer", offer.description)
    }

    override suspend fun createAnswer(): SessionDescriptionInfo {
        val answer = pc.awaitSdp { observer -> createAnswer(observer, MediaConstraints()) }
        return SessionDescriptionInfo("answer", answer.description)
    }

    override suspend fun setLocalDescription(description: SessionDescriptionInfo) {
        val type = if (description.type == "answer") SessionDescription.Type.ANSWER else SessionDescription.Type.OFFER
        pc.awaitSdpSet { observer -> setLocalDescription(observer, SessionDescription(type, description.sdp)) }
    }

    override suspend fun setRemoteDescription(description: SessionDescriptionInfo) {
        val type = if (description.type == "offer") SessionDescription.Type.OFFER else SessionDescription.Type.ANSWER
        pc.awaitSdpSet { observer -> setRemoteDescription(observer, SessionDescription(type, description.sdp)) }
        remoteDescriptionSet = true
        pendingCandidates.forEach { runCatching { pc.addIceCandidate(it) } }
        pendingCandidates.clear()
    }

    override fun addIceCandidate(candidate: IceCandidateJson) {
        val ice = IceCandidate(candidate.sdpMid, candidate.sdpMLineIndex, candidate.candidate)
        if (remoteDescriptionSet) runCatching { pc.addIceCandidate(ice) } else pendingCandidates.add(ice)
    }

    override fun restartIce() {
        runCatching { pc.restartIce() }
    }

    override fun close() {
        sendCryptors.values.forEach { runCatching { it.dispose() } }
        sendCryptors.clear()
        receiveCryptors.values.forEach { runCatching { it.dispose() } }
        receiveCryptors.clear()
        runCatching { keyProvider.dispose() }
        runCatching { pc.close() }
    }

    /** Creates a session description; resolves when libwebrtc reports success or failure. */
    private suspend fun PeerConnection.awaitSdp(action: PeerConnection.(SdpObserver) -> Unit): SessionDescription =
        suspendCancellableCoroutine { continuation ->
            action(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription) {
                    if (continuation.isActive) continuation.resume(sdp)
                }

                override fun onSetSuccess() = Unit

                override fun onCreateFailure(error: String) {
                    if (continuation.isActive) continuation.resumeWithException(RuntimeException(error))
                }

                override fun onSetFailure(error: String) {
                    if (continuation.isActive) continuation.resumeWithException(RuntimeException(error))
                }
            })
        }

    private suspend fun PeerConnection.awaitSdpSet(action: PeerConnection.(SdpObserver) -> Unit) {
        suspendCancellableCoroutine { continuation ->
            action(object : SdpObserver {
                override fun onCreateSuccess(sdp: SessionDescription) = Unit

                override fun onSetSuccess() {
                    if (continuation.isActive) continuation.resume(Unit)
                }

                override fun onCreateFailure(error: String) {
                    if (continuation.isActive) continuation.resumeWithException(RuntimeException(error))
                }

                override fun onSetFailure(error: String) {
                    if (continuation.isActive) continuation.resumeWithException(RuntimeException(error))
                }
            })
        }
    }
}

/** One peer connection factory and EGL context per platform, owned by the session that created it. */
private class AndroidRtcPlatform : RtcPlatform {
    private var factory: PeerConnectionFactory? = null
    private var eglBase: EglBase? = null
    private val cameraCapturers = mutableMapOf<String, CameraVideoCapturer>()

    override val eglContext: Any?
        get() = eglBase?.eglBaseContext

    /** Peer connection calls are made on the main thread only. */
    override val dispatcher: CoroutineDispatcher = Dispatchers.Main

    override var preferredVideoDevice: String? = null
    override var preferredAudioInputDevice: String? = null
    override var syntheticCamera: ((width: Int, height: Int) -> RtcTrack?)? = null

    private fun initialize(): Boolean {
        if (factory != null) return true
        val context = appContext ?: return false
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
        )
        val egl = EglBase.create()
        eglBase = egl
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
        return factory != null
    }

    override fun createPeerConnection(iceServers: List<IceServerInfo>, observer: RtcPeerConnectionObserver): RtcPeerConnection {
        val factory = requireFactory()
        val servers = iceServers.flatMap { server ->
            server.urls.map { url ->
                PeerConnection.IceServer.builder(url).apply {
                    if (server.username.isNotEmpty()) setUsername(server.username).setPassword(server.credential)
                }.createIceServer()
            }
        }.ifEmpty { listOf(PeerConnection.IceServer.builder(DEFAULT_STUN).createIceServer()) }
        val config = PeerConnection.RTCConfiguration(servers).apply {
            sdpSemantics = PeerConnection.SdpSemantics.UNIFIED_PLAN
            continualGatheringPolicy = PeerConnection.ContinualGatheringPolicy.GATHER_CONTINUALLY
        }
        // The wrapper exists only once the native connection does; the observer keeps its state current from then on.
        var session: AndroidPeerConnection? = null
        val connection = factory.createPeerConnection(
            config,
            object : PeerConnection.Observer {
                override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit
                override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit
                override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit
                override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit
                override fun onAddStream(stream: MediaStream?) = Unit
                override fun onRemoveStream(stream: MediaStream?) = Unit
                override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) = Unit

                override fun onConnectionChange(newState: PeerConnection.PeerConnectionState) {
                    val mapped = when (newState) {
                        PeerConnection.PeerConnectionState.NEW -> RtcConnectionState.NEW
                        PeerConnection.PeerConnectionState.CONNECTING -> RtcConnectionState.CONNECTING
                        PeerConnection.PeerConnectionState.CONNECTED -> RtcConnectionState.CONNECTED
                        PeerConnection.PeerConnectionState.DISCONNECTED -> RtcConnectionState.DISCONNECTED
                        PeerConnection.PeerConnectionState.FAILED -> RtcConnectionState.FAILED
                        PeerConnection.PeerConnectionState.CLOSED -> RtcConnectionState.CLOSED
                    }
                    session?.updateState(mapped)
                    observer.onConnectionChange(mapped)
                }

                override fun onIceCandidate(candidate: IceCandidate) {
                    observer.onIceCandidate(IceCandidateJson(candidate.sdp, candidate.sdpMLineIndex, candidate.sdpMid))
                }

                override fun onRenegotiationNeeded() = observer.onRenegotiationNeeded()

                override fun onDataChannel(channel: DataChannel?) {
                    channel ?: return
                    observer.onDataChannel(AndroidDataChannel(channel))
                }

                override fun onTrack(transceiver: RtpTransceiver?) = Unit

                override fun onAddTrack(receiver: RtpReceiver?, streams: Array<out MediaStream>?) {
                    val track = receiver?.track() ?: return
                    val kind = if (track is VideoTrack) RtcTrackKind.VIDEO else RtcTrackKind.AUDIO
                    val streamIds = streams?.map { it.id }.orEmpty()
                    // The cryptor of the receiver is installed as soon as the identity
                    // of the participant is known.
                    session?.onRemoteTrackAdded(receiver, streamIds)
                    // The track is not released here: it stays alive for as long as the connection.
                    observer.onTrack(AndroidTrack(track, kind), streamIds)
                }
            },
        ) ?: error("PeerConnection could not be created")
        return AndroidPeerConnection(connection, factory).also { session = it }
    }

    private fun requireFactory(): PeerConnectionFactory {
        check(initialize()) { "PeerConnectionFactory could not be initialized" }
        return factory!!
    }

    override fun createAudioTrack(): RtcTrack {
        val factory = requireFactory()
        val source = factory.createAudioSource(MediaConstraints())
        val track = factory.createAudioTrack(newTrackId("audio"), source)
        return AndroidTrack(track, RtcTrackKind.AUDIO) {
            runCatching { track.dispose() }
            runCatching { source.dispose() }
        }
    }

    override fun createCameraTrack(width: Int, height: Int, framerate: Int): RtcTrack? {
        syntheticCamera?.let { return it(width, height) }
        val factory = requireFactory()
        val context = appContext ?: return null
        val egl = eglBase ?: return null
        val enumerator = Camera2Enumerator(context)
        val deviceNames = enumerator.deviceNames
        // The persisted camera wins, otherwise the front camera as Element does.
        val selected = preferredVideoDevice?.takeIf { it in deviceNames }
            ?: deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: deviceNames.firstOrNull { enumerator.isBackFacing(it) }
            ?: return null
        val capturer = runCatching { enumerator.createCapturer(selected, null) }.getOrNull() ?: return null
        val surfaceHelper = SurfaceTextureHelper.create("LiveKitCapture", egl.eglBaseContext)
        val source = factory.createVideoSource(false)
        val track = factory.createVideoTrack(newTrackId("camera"), source)
        val started = runCatching {
            capturer.initialize(surfaceHelper, context, source.capturerObserver)
            capturer.startCapture(width, height, framerate)
        }
        if (started.isFailure) {
            runCatching { capturer.dispose() }
            runCatching { surfaceHelper.dispose() }
            runCatching { source.dispose() }
            runCatching { track.dispose() }
            return null
        }
        cameraCapturers[track.id()] = capturer
        return AndroidTrack(track, RtcTrackKind.VIDEO, width, height) {
            cameraCapturers.remove(track.id())
            runCatching { capturer.stopCapture() }
            runCatching { capturer.dispose() }
            runCatching { surfaceHelper.dispose() }
            runCatching { track.dispose() }
            runCatching { source.dispose() }
        }
    }

    override fun createScreenShareTrack(sourceId: Long?): RtcTrack? {
        val factory = requireFactory()
        val context = appContext ?: return null
        val egl = eglBase ?: return null
        // The consent of the system dialog; one capture session per consent.
        val consent = com.matrix.messenger.platform.ScreenCapturePermission.consume() ?: return null
        val surfaceHelper = SurfaceTextureHelper.create("LiveKitScreen", egl.eglBaseContext)
        // isScreencast: the encoder keeps the content sharp instead of treating it as camera.
        val source = factory.createVideoSource(true)
        val track = factory.createVideoTrack(newTrackId("screen"), source)
        val capturer = org.webrtc.ScreenCapturerAndroid(
            consent,
            object : android.media.projection.MediaProjection.Callback() {
                override fun onStop() {
                    // The user revoked the capture from the system UI; the track simply ends.
                    track.setEnabled(false)
                }
            },
        )
        val started = runCatching {
            capturer.initialize(surfaceHelper, context, source.capturerObserver)
            capturer.startCapture(1280, 720, VideoPresets.framerate)
        }
        if (started.isFailure) {
            runCatching { capturer.dispose() }
            runCatching { surfaceHelper.dispose() }
            runCatching { track.dispose() }
            runCatching { source.dispose() }
            return null
        }
        return AndroidTrack(track, RtcTrackKind.VIDEO, 1280, 720) {
            // stopCapture also ends the MediaProjection (virtual display and callback).
            runCatching { capturer.stopCapture() }
            runCatching { capturer.dispose() }
            runCatching { surfaceHelper.dispose() }
            runCatching { track.dispose() }
            runCatching { source.dispose() }
        }
    }

    override fun switchCamera(track: RtcTrack) {
        cameraCapturers[track.id]?.switchCamera(null)
    }

    override fun setSpeakerphone(enabled: Boolean) {
        val audioManager = appContext?.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager ?: return
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isSpeakerphoneOn = enabled
    }

    override fun disposeTrack(track: RtcTrack) {
        (track as? AndroidTrack)?.dispose()
    }

    override fun dispose() {
        factory = null
        runCatching { eglBase?.release() }
        eglBase = null
        val audioManager = appContext?.getSystemService(android.content.Context.AUDIO_SERVICE) as? AudioManager
        audioManager?.mode = AudioManager.MODE_NORMAL
        audioManager?.isSpeakerphoneOn = false
    }

    private companion object {
        const val DEFAULT_STUN = "stun:stun.l.google.com:19302"
    }
}
