package com.matrix.messenger.call

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.projection.MediaProjection
import com.matrix.messenger.data.call.CallCandidate
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.withDetail
import com.matrix.messenger.platform.ScreenCapturePermission
import com.matrix.messenger.platform.appContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.webrtc.AudioSource
import org.webrtc.AudioTrack
import org.webrtc.Camera2Enumerator
import org.webrtc.CameraVideoCapturer
import org.webrtc.DefaultVideoDecoderFactory
import org.webrtc.DefaultVideoEncoderFactory
import org.webrtc.EglBase
import org.webrtc.IceCandidate
import org.webrtc.MediaConstraints
import org.webrtc.MediaStream
import org.webrtc.PeerConnection
import org.webrtc.PeerConnectionFactory
import org.webrtc.RtpTransceiver
import org.webrtc.ScreenCapturerAndroid
import org.webrtc.SdpObserver
import org.webrtc.SessionDescription
import org.webrtc.SurfaceTextureHelper
import org.webrtc.VideoCapturer
import org.webrtc.VideoSource
import org.webrtc.VideoTrack
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual fun createWebRtcEngine(): WebRtcEngine = AndroidWebRtcEngine()

private class AndroidWebRtcEngine : WebRtcEngine {

    private val _events = MutableSharedFlow<WebRtcEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<WebRtcEvent> = _events

    private val _remoteVideoTrack = MutableStateFlow<Any?>(null)
    override val remoteVideoTrack: StateFlow<Any?> = _remoteVideoTrack

    private val _localVideoTrack = MutableStateFlow<Any?>(null)
    override val localVideoTrack: StateFlow<Any?> = _localVideoTrack

    override var preferredVideoDevice: String? = null
    override var preferredAudioInputDevice: String? = null
override val eglContext: Any?
        get() = eglBase?.eglBaseContext

    private var factory: PeerConnectionFactory? = null
    private var peerConnection: PeerConnection? = null
    private var eglBase: EglBase? = null
    private var audioSource: AudioSource? = null
    /** The noise suppression of the microphone (device preference). */
    private var noiseSuppressionEnabled = true
    private var localAudioTrack: AudioTrack? = null
    private var videoSource: VideoSource? = null
    private var localVideoTrackInternal: VideoTrack? = null
    private var videoCapturer: VideoCapturer? = null
    private var captureSurfaceHelper: SurfaceTextureHelper? = null
    @Volatile
    private var currentCallId: String? = null
    private var remoteDescriptionSet = false
    private val pendingRemoteCandidates = mutableListOf<IceCandidate>()

    private var iceServers: List<PeerConnection.IceServer> = listOf(
        PeerConnection.IceServer.builder("stun:stun.l.google.com:19302").createIceServer()
    )

    override fun initialize() {
        if (factory != null) return
        val context = appContext ?: run {
            _events.tryEmit(WebRtcEvent.Error("Application context not initialized"))
            return
        }
        PeerConnectionFactory.initialize(
            PeerConnectionFactory.InitializationOptions.builder(context).createInitializationOptions()
        )
        val egl = EglBase.create()
        eglBase = egl
        factory = PeerConnectionFactory.builder()
            .setVideoEncoderFactory(DefaultVideoEncoderFactory(egl.eglBaseContext, true, true))
            .setVideoDecoderFactory(DefaultVideoDecoderFactory(egl.eglBaseContext))
            .createPeerConnectionFactory()
    }

    override suspend fun startCall(callId: String, isVideo: Boolean, screenShareSourceId: Long?) {
        withContext(Dispatchers.Main) callContext@{
            runCatching {
                initialize()
                // Android hands out one MediaProjection per consent; take it before connecting.
                val screenShareConsent = if (screenShareSourceId != null) {
                    ScreenCapturePermission.consume() ?: error(currentStrings.screenCaptureNoPermission)
                } else {
                    null
                }
                prepareConnection(callId, isVideo, screenShareConsent)
                val pc = peerConnection ?: error("PeerConnection not created")
                val offer = pc.awaitCreateOffer()
                if (currentCallId != callId || peerConnection !== pc) return@callContext
                pc.awaitSetLocalDescription(offer)
                if (currentCallId != callId || peerConnection !== pc) return@callContext
                _events.emit(WebRtcEvent.Offer(callId, offer.description))
            }.onFailure {
                if (currentCallId == callId) _events.emit(WebRtcEvent.Error(it.message ?: "Failed to start call", callId))
            }
        }
    }

    override suspend fun acceptCall(callId: String, offerSdp: String, isVideo: Boolean) {
        withContext(Dispatchers.Main) callContext@{
            runCatching {
                initialize()
                prepareConnection(callId, isVideo, null)
                val pc = peerConnection ?: error("PeerConnection not created")
                val offer = SessionDescription(SessionDescription.Type.OFFER, offerSdp)
                pc.awaitSetRemoteDescription(offer)
                if (currentCallId != callId || peerConnection !== pc) return@callContext
                remoteDescriptionSet = true
                flushPendingCandidates()
                val answer = pc.awaitCreateAnswer()
                if (currentCallId != callId || peerConnection !== pc) return@callContext
                pc.awaitSetLocalDescription(answer)
                if (currentCallId != callId || peerConnection !== pc) return@callContext
                _events.emit(WebRtcEvent.Answer(callId, answer.description))
            }.onFailure {
                if (currentCallId == callId) _events.emit(WebRtcEvent.Error(it.message ?: "Failed to accept call", callId))
            }
        }
    }

    override suspend fun setRemoteAnswer(callId: String, answerSdp: String) {
        withContext(Dispatchers.Main) callContext@{
            if (currentCallId != callId) return@callContext
            runCatching {
                val pc = peerConnection ?: return@callContext
                pc.awaitSetRemoteDescription(SessionDescription(SessionDescription.Type.ANSWER, answerSdp))
                if (currentCallId != callId || peerConnection !== pc) return@callContext
                remoteDescriptionSet = true
                flushPendingCandidates()
            }.onFailure {
                if (currentCallId == callId) _events.emit(WebRtcEvent.Error(it.message ?: "Failed to set remote answer", callId))
            }
        }
    }

    override suspend fun addCandidates(callId: String, candidates: List<CallCandidate>) {
        withContext(Dispatchers.Main) callContext@{
            if (currentCallId != callId) return@callContext
            val pc = peerConnection ?: return@callContext
            candidates.forEach { candidate ->
                val iceCandidate = IceCandidate(candidate.sdpMid, candidate.sdpMLineIndex ?: 0, candidate.candidate)
                if (remoteDescriptionSet) pc.addIceCandidate(iceCandidate)
                else pendingRemoteCandidates.add(iceCandidate)
            }
        }
    }

    override suspend fun hangup(callId: String) {
        withContext(Dispatchers.Main) callContext@{
            if (currentCallId != callId) return@callContext
            cleanupCall()
        }
    }

    override fun setIceServers(servers: List<Triple<String, String?, String?>>) {
        iceServers = servers.map { (url, username, password) ->
            val builder = PeerConnection.IceServer.builder(url)
            if (username != null && password != null) {
                builder.setUsername(username).setPassword(password)
            }
            builder.createIceServer()
        }
    }

    override fun setMuted(muted: Boolean) {
        localAudioTrack?.setEnabled(!muted)
    }

    override fun setVideoEnabled(enabled: Boolean) {
        localVideoTrackInternal?.setEnabled(enabled)
    }

    override fun switchCamera() {
        (videoCapturer as? CameraVideoCapturer)?.switchCamera(null)
    }

    override fun setSpeakerOn(speakerOn: Boolean) {
        val context = appContext ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        audioManager.isSpeakerphoneOn = speakerOn
    }

    override fun setNoiseSuppression(enabled: Boolean) {
        noiseSuppressionEnabled = enabled
    }

    override fun release() {
        cleanupCall()
        val context = appContext ?: return
        val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        audioManager.mode = AudioManager.MODE_NORMAL
        audioManager.isSpeakerphoneOn = false
    }

    private fun prepareConnection(callId: String, isVideo: Boolean, screenShareConsent: Intent?) {
        cleanupCall()
        currentCallId = callId
        remoteDescriptionSet = false
        pendingRemoteCandidates.clear()

        val factory = factory ?: error("PeerConnectionFactory not initialized")
        peerConnection = factory.createPeerConnection(iceServers, object : PeerConnection.Observer {
            override fun onSignalingChange(state: PeerConnection.SignalingState?) = Unit

            override fun onIceGatheringChange(state: PeerConnection.IceGatheringState?) = Unit

            override fun onIceConnectionChange(state: PeerConnection.IceConnectionState?) {
                when (state) {
                    PeerConnection.IceConnectionState.CONNECTED,
                    PeerConnection.IceConnectionState.COMPLETED -> if (currentCallId == callId) _events.tryEmit(WebRtcEvent.ConnectionEstablished(callId))

                    PeerConnection.IceConnectionState.FAILED ->
                        if (currentCallId == callId) _events.tryEmit(WebRtcEvent.ConnectionFailed(callId))

                    else -> Unit
                }
            }

            override fun onIceConnectionReceivingChange(receiving: Boolean) = Unit

            override fun onIceCandidate(candidate: IceCandidate) {
                currentCallId?.takeIf { it == callId }?.let { callId ->
                    _events.tryEmit(
                        WebRtcEvent.IceCandidates(callId, listOf(candidate.toCallCandidate()))
                    )
                }
            }

            override fun onIceCandidatesRemoved(candidates: Array<out IceCandidate>?) = Unit

            override fun onAddStream(stream: MediaStream) {
                val track = stream.videoTracks.firstOrNull()
                if (track != null) _remoteVideoTrack.value = track
            }

            override fun onRemoveStream(stream: MediaStream) {
                _remoteVideoTrack.value = null
            }

            override fun onDataChannel(channel: org.webrtc.DataChannel?) = Unit

            override fun onRenegotiationNeeded() = Unit

            override fun onTrack(transceiver: RtpTransceiver) {
                val track = transceiver.receiver?.track()
                if (track is VideoTrack) _remoteVideoTrack.value = track
            }
        })

        addLocalMedia(isVideo, screenShareConsent)
    }

    private fun addLocalMedia(withVideo: Boolean, screenShareConsent: Intent?) {
        val factory = factory ?: return
        val pc = peerConnection ?: return

        // The noise suppression of the microphone is a device preference.
        val constraints = MediaConstraints().apply {
            mandatory.add(
                MediaConstraints.KeyValuePair("googEchoCancellation", noiseSuppressionEnabled.toString())
            )
            mandatory.add(
                MediaConstraints.KeyValuePair("googNoiseSuppression", noiseSuppressionEnabled.toString())
            )
            mandatory.add(
                MediaConstraints.KeyValuePair("googAutoGainControl", noiseSuppressionEnabled.toString())
            )
        }
        val source = factory.createAudioSource(constraints)
        audioSource = source
        val audioTrack = factory.createAudioTrack("ARDAMSa0", source)
        localAudioTrack = audioTrack
        pc.addTransceiver(
            audioTrack,
            RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
        )

        if (withVideo) {
            val screenShare = screenShareConsent != null
            val capturer = if (screenShareConsent != null) {
                createScreenCapturer(screenShareConsent)
            } else {
                createCameraCapturer()
            }
            if (capturer == null) {
                if (screenShare) {
                    _events.tryEmit(WebRtcEvent.Error(currentStrings.failedToStartScreenShare, currentCallId))
                }
                return
            }
            val eglContext = eglBase?.eglBaseContext ?: return
            val surfaceHelper = SurfaceTextureHelper.create(
                if (screenShare) "ScreenCaptureThread" else "CaptureThread",
                eglContext
            )
            // isScreencast keeps screen content sharp instead of treating it as a camera feed.
            val videoSource = factory.createVideoSource(screenShare)
            val started = runCatching {
                capturer.initialize(surfaceHelper, appContext, videoSource.capturerObserver)
                capturer.startCapture(1280, 720, 30)
            }
            if (started.isFailure) {
                runCatching { capturer.dispose() }
                runCatching { surfaceHelper.dispose() }
                runCatching { videoSource.dispose() }
                if (screenShare) {
                    _events.tryEmit(
                        WebRtcEvent.Error(
                            currentStrings.withDetail(currentStrings.failedToStartScreenShare, started.exceptionOrNull()?.message),
                            currentCallId
                        )
                    )
                }
                return
            }
            val videoTrack = factory.createVideoTrack("ARDAMSv0", videoSource)
            this.videoSource = videoSource
            videoCapturer = capturer
            captureSurfaceHelper = surfaceHelper
            localVideoTrackInternal = videoTrack
            _localVideoTrack.value = videoTrack
            pc.addTransceiver(
                videoTrack,
                RtpTransceiver.RtpTransceiverInit(RtpTransceiver.RtpTransceiverDirection.SEND_RECV)
            )
        }
    }

    private fun createScreenCapturer(consent: Intent): VideoCapturer = ScreenCapturerAndroid(
        consent,
        object : MediaProjection.Callback() {
            override fun onStop() {
                // The user ended the cast from the system UI; the track simply stops.
                localVideoTrackInternal?.setEnabled(false)
            }
        }
    )

    private fun createCameraCapturer(): VideoCapturer? {
        val context = appContext ?: return null
        val enumerator = Camera2Enumerator(context)
        val deviceNames = enumerator.deviceNames
        // Persisted camera selection wins; otherwise front camera (Element-style default).
        val selected = preferredVideoDevice?.takeIf { it in deviceNames }
            ?: deviceNames.firstOrNull { enumerator.isFrontFacing(it) }
            ?: deviceNames.firstOrNull { enumerator.isBackFacing(it) }
            ?: return null
        return enumerator.createCapturer(selected, null)
    }

    private fun flushPendingCandidates() {
        val pc = peerConnection ?: return
        pendingRemoteCandidates.forEach { pc.addIceCandidate(it) }
        pendingRemoteCandidates.clear()
    }

    private fun cleanupCall() {
        currentCallId = null
        runCatching { videoCapturer?.stopCapture() }
        runCatching { videoCapturer?.dispose() }
        videoCapturer = null
        runCatching { captureSurfaceHelper?.dispose() }
        captureSurfaceHelper = null
        runCatching { localVideoTrackInternal?.dispose() }
        localVideoTrackInternal = null
        _localVideoTrack.value = null
        runCatching { videoSource?.dispose() }
        videoSource = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioSource?.dispose() }
        audioSource = null
        runCatching { peerConnection?.close() }
        peerConnection = null
        _remoteVideoTrack.value = null
        currentCallId = null
        remoteDescriptionSet = false
        pendingRemoteCandidates.clear()
    }

    private fun IceCandidate.toCallCandidate() = CallCandidate(
        candidate = sdp,
        sdpMid = sdpMid,
        sdpMLineIndex = sdpMLineIndex
    )

    private suspend fun PeerConnection.awaitCreateOffer(): SessionDescription =
        awaitSdp { observer -> createOffer(observer, MediaConstraints()) }

    private suspend fun PeerConnection.awaitCreateAnswer(): SessionDescription =
        awaitSdp { observer -> createAnswer(observer, MediaConstraints()) }

    private suspend fun PeerConnection.awaitSetLocalDescription(sdp: SessionDescription): Unit =
        awaitSdpSet { observer -> setLocalDescription(observer, sdp) }

    private suspend fun PeerConnection.awaitSetRemoteDescription(sdp: SessionDescription): Unit =
        awaitSdpSet { observer -> setRemoteDescription(observer, sdp) }

    private suspend fun PeerConnection.awaitSdp(
        action: PeerConnection.(SdpObserver) -> Unit
    ): SessionDescription = suspendCancellableCoroutine { cont ->
        action(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) {
                if (cont.isActive) cont.resume(sdp)
            }

            override fun onSetSuccess() = Unit

            override fun onCreateFailure(error: String) {
                if (cont.isActive) cont.resumeWithException(RuntimeException(error))
            }

            override fun onSetFailure(error: String) {
                if (cont.isActive) cont.resumeWithException(RuntimeException(error))
            }
        })
    }

    private suspend fun PeerConnection.awaitSdpSet(
        action: PeerConnection.(SdpObserver) -> Unit
    ): Unit = suspendCancellableCoroutine { cont ->
        action(object : SdpObserver {
            override fun onCreateSuccess(sdp: SessionDescription) = Unit

            override fun onSetSuccess() {
                if (cont.isActive) cont.resume(Unit)
            }

            override fun onCreateFailure(error: String) = Unit

            override fun onSetFailure(error: String) {
                if (cont.isActive) cont.resumeWithException(RuntimeException(error))
            }
        })
    }
}
