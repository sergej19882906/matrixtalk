package com.matrix.messenger.call

import com.matrix.messenger.data.call.CallCandidate
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.withDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import dev.onvoid.webrtc.CreateSessionDescriptionObserver
import dev.onvoid.webrtc.PeerConnectionFactory
import dev.onvoid.webrtc.PeerConnectionObserver
import dev.onvoid.webrtc.RTCAnswerOptions
import dev.onvoid.webrtc.RTCConfiguration
import dev.onvoid.webrtc.RTCIceCandidate
import dev.onvoid.webrtc.RTCIceConnectionState
import dev.onvoid.webrtc.RTCIceServer
import dev.onvoid.webrtc.RTCOfferOptions
import dev.onvoid.webrtc.RTCPeerConnection
import dev.onvoid.webrtc.RTCPeerConnectionState
import dev.onvoid.webrtc.RTCSdpType
import dev.onvoid.webrtc.RTCSessionDescription
import dev.onvoid.webrtc.RTCRtpTransceiverDirection
import dev.onvoid.webrtc.RTCRtpTransceiverInit
import dev.onvoid.webrtc.SetSessionDescriptionObserver
import dev.onvoid.webrtc.media.MediaStream
import dev.onvoid.webrtc.media.MediaStreamTrack
import dev.onvoid.webrtc.media.MediaDevices
import dev.onvoid.webrtc.media.audio.AudioDeviceModule
import dev.onvoid.webrtc.media.audio.AudioOptions
import dev.onvoid.webrtc.media.audio.AudioTrack
import dev.onvoid.webrtc.media.audio.AudioTrackSource
import dev.onvoid.webrtc.media.video.VideoDeviceSource
import dev.onvoid.webrtc.media.video.VideoTrack
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

actual fun createWebRtcEngine(): WebRtcEngine = DesktopWebRtcEngine()

/**
 * Desktop WebRTC engine backed by webrtc-java (JNI bindings to Google WebRTC).
 * Mirrors AndroidWebRtcEngine logic: Unified Plan transceivers, ICE candidate
 * buffering until the remote description is set, suspend SDP helpers.
 */
private class DesktopWebRtcEngine : WebRtcEngine {

    private val _events = MutableSharedFlow<WebRtcEvent>(extraBufferCapacity = 64)
    override val events: SharedFlow<WebRtcEvent> = _events

    private val _remoteVideoTrack = MutableStateFlow<Any?>(null)
    override val remoteVideoTrack: StateFlow<Any?> = _remoteVideoTrack

    private val _localVideoTrack = MutableStateFlow<Any?>(null)
    override val localVideoTrack: StateFlow<Any?> = _localVideoTrack

    override val eglContext: Any? = null

    override var preferredVideoDevice: String? = null
    override var preferredAudioInputDevice: String? = null

    private var audioDeviceModule: AudioDeviceModule? = null
    private var factory: PeerConnectionFactory? = null
    private var peerConnection: RTCPeerConnection? = null
    private var audioTrackSource: AudioTrackSource? = null
    /** The noise suppression of the microphone (device preference). */
    private var noiseSuppressionEnabled = true
    private var localAudioTrack: AudioTrack? = null
    private var videoDeviceSource: VideoDeviceSource? = null
    private var screenCapturer: dev.onvoid.webrtc.media.video.desktop.ScreenCapturer? = null
    private var screenShareSource: dev.onvoid.webrtc.media.video.CustomVideoSource? = null
    private var localVideoTrackInternal: VideoTrack? = null
    @Volatile
    private var currentCallId: String? = null
    private var remoteDescriptionSet = false
    private var pendingRemoteCandidates = mutableListOf<RTCIceCandidate>()

    private var iceServers: List<RTCIceServer> = listOf(
        RTCIceServer().apply { urls = listOf("stun:stun.l.google.com:19302") }
    )

    override fun initialize() {
        if (factory != null) return
        try {
            val adm = AudioDeviceModule()
            audioDeviceModule = adm
            // Apply the persisted microphone selection (descriptor lookup).
            preferredAudioInputDevice?.let { descriptor ->
                runCatching {
                    MediaDevices.getAudioCaptureDevices().firstOrNull { it.descriptor == descriptor }
                        ?.let { adm.setRecordingDevice(it) }
                }
            }
            factory = PeerConnectionFactory(adm)
        } catch (t: Throwable) {
            _events.tryEmit(WebRtcEvent.Error(currentStrings.withDetail(currentStrings.failedToInitAudio, t.message ?: t::class.simpleName)))
        }
    }

    override suspend fun startCall(callId: String, isVideo: Boolean, screenShareSourceId: Long?) {
        withContext(Dispatchers.Default) {
            runCatching {
                initialize()
                prepareConnection(callId, isVideo, screenShareSourceId)
                val pc = peerConnection ?: error("PeerConnection not created")
                val offer = pc.awaitCreateOffer()
                pc.awaitSetLocalDescription(offer)
                _events.emit(WebRtcEvent.Offer(callId, offer.sdp))
            }.onFailure { _events.emit(WebRtcEvent.Error(it.message ?: "Failed to start call")) }
        }
    }

    override suspend fun acceptCall(callId: String, offerSdp: String, isVideo: Boolean) {
        withContext(Dispatchers.Default) {
            runCatching {
                initialize()
                prepareConnection(callId, isVideo, null)
                val pc = peerConnection ?: error("PeerConnection not created")
                pc.awaitSetRemoteDescription(RTCSessionDescription(RTCSdpType.OFFER, offerSdp))
                remoteDescriptionSet = true
                flushPendingCandidates()
                val answer = pc.awaitCreateAnswer()
                pc.awaitSetLocalDescription(answer)
                _events.emit(WebRtcEvent.Answer(callId, answer.sdp))
            }.onFailure { _events.emit(WebRtcEvent.Error(it.message ?: "Failed to accept call")) }
        }
    }

    override suspend fun setRemoteAnswer(callId: String, answerSdp: String) =
        withContext(Dispatchers.Default) {
            if (currentCallId != callId) return@withContext
            runCatching {
                val pc = peerConnection ?: return@withContext
                pc.awaitSetRemoteDescription(RTCSessionDescription(RTCSdpType.ANSWER, answerSdp))
                remoteDescriptionSet = true
                flushPendingCandidates()
            }.onFailure { _events.emit(WebRtcEvent.Error(it.message ?: "Failed to set remote answer")) }
        }

    override suspend fun addCandidates(callId: String, candidates: List<CallCandidate>) =
        withContext(Dispatchers.Default) {
            if (currentCallId != callId) return@withContext
            val pc = peerConnection ?: return@withContext
            candidates.forEach { candidate ->
                val iceCandidate = RTCIceCandidate(candidate.sdpMid, candidate.sdpMLineIndex ?: 0, candidate.candidate)
                if (remoteDescriptionSet) {
                    pc.addIceCandidate(iceCandidate)
                } else {
                    synchronized(pendingRemoteCandidates) { pendingRemoteCandidates.add(iceCandidate) }
                }
            }
        }

    override suspend fun hangup(callId: String) = withContext(Dispatchers.Default) {
            if (currentCallId != callId) return@withContext
        cleanupCall()
    }

    override fun setIceServers(servers: List<Triple<String, String?, String?>>) {
        iceServers = servers.map { (url, username, password) ->
            RTCIceServer().apply {
                urls = listOf(url)
                if (username != null) this.username = username
                if (password != null) this.password = password
            }
        }
    }

    override fun setMuted(muted: Boolean) {
        runCatching { localAudioTrack?.setEnabled(!muted) }
    }

    override fun setVideoEnabled(enabled: Boolean) {
        runCatching { localVideoTrackInternal?.setEnabled(enabled) }
    }

    override fun switchCamera() = Unit

    override fun setSpeakerOn(speakerOn: Boolean) {
        // webrtc-java uses the default output device; per-device selection is a Phase 2.2/2.5 item.
    }

    override fun setNoiseSuppression(enabled: Boolean) {
        noiseSuppressionEnabled = enabled
    }

    override fun release() {
        cleanupCall()
        runCatching { audioDeviceModule?.dispose() }
        audioDeviceModule = null
        factory = null
    }

    private fun prepareConnection(callId: String, isVideo: Boolean, screenShareSourceId: Long?) {
        cleanupCall()
        currentCallId = callId
        remoteDescriptionSet = false
        synchronized(pendingRemoteCandidates) { pendingRemoteCandidates.clear() }

        val factory = factory ?: error("PeerConnectionFactory not initialized")
        val config = RTCConfiguration().apply { iceServers = this@DesktopWebRtcEngine.iceServers }
        peerConnection = factory.createPeerConnection(config, object : PeerConnectionObserver {
            override fun onIceCandidate(candidate: RTCIceCandidate) {
                currentCallId?.takeIf { it == callId }?.let { callId ->
                    _events.tryEmit(
                        WebRtcEvent.IceCandidates(callId, listOf(candidate.toCallCandidate()))
                    )
                }
            }

            override fun onConnectionChange(state: RTCPeerConnectionState) {
                when (state) {
                    RTCPeerConnectionState.CONNECTED -> if (currentCallId == callId) _events.tryEmit(WebRtcEvent.ConnectionEstablished(callId))
                    RTCPeerConnectionState.FAILED -> currentCallId?.takeIf { it == callId }?.let {
                        _events.tryEmit(WebRtcEvent.ConnectionFailed(it))
                    }
                    else -> Unit
                }
            }

            override fun onIceConnectionChange(state: RTCIceConnectionState) {
                // Fallback for stacks not reporting the standardized state.
                when (state) {
                    RTCIceConnectionState.CONNECTED, RTCIceConnectionState.COMPLETED ->
                        if (currentCallId == callId) _events.tryEmit(WebRtcEvent.ConnectionEstablished(callId))

                    RTCIceConnectionState.FAILED ->
                        if (currentCallId == callId) _events.tryEmit(WebRtcEvent.ConnectionFailed(callId))

                    else -> Unit
                }
            }

            override fun onAddStream(stream: MediaStream) {
                val track = stream.videoTracks.firstOrNull()
                if (track != null) _remoteVideoTrack.value = track
            }

            override fun onTrack(transceiver: dev.onvoid.webrtc.RTCRtpTransceiver) {
                val track = transceiver.receiver?.track
                if (track != null && track.kind == MediaStreamTrack.VIDEO_TRACK_KIND) {
                    _remoteVideoTrack.value = track
                }
            }
        })

        addLocalMedia(isVideo, screenShareSourceId)
    }

    private fun addLocalMedia(withVideo: Boolean, screenShareSourceId: Long?) {
        val factory = factory ?: return
        val pc = peerConnection ?: return

        val source = factory.createAudioSource(AudioOptions().apply {
            echoCancellation = noiseSuppressionEnabled
            noiseSuppression = noiseSuppressionEnabled
            autoGainControl = noiseSuppressionEnabled
        })
        audioTrackSource = source
        val audioTrack = factory.createAudioTrack("matrixtalk-audio", source)
        localAudioTrack = audioTrack
        pc.addTransceiver(
            audioTrack,
            RTCRtpTransceiverInit().apply { direction = RTCRtpTransceiverDirection.SEND_RECV }
        )

        if (withVideo) {
            if (screenShareSourceId != null) {
                runCatching { addScreenShare(screenShareSourceId) }
                    .onFailure {
                        _events.tryEmit(WebRtcEvent.Error(currentStrings.withDetail(currentStrings.failedToStartScreenShare, it.message)))
                    }
            } else {
                runCatching { addLocalVideo() }
            }
        }
    }

    /** Shares a screen/window via ScreenCapturer bridged into the call as a video track. */
    private fun addScreenShare(sourceId: Long) {
        val factory = factory ?: return
        val pc = peerConnection ?: return
        val capturer = dev.onvoid.webrtc.media.video.desktop.ScreenCapturer()
        val desktopSource = capturer.getDesktopSources().firstOrNull { it.id == sourceId } ?: run {
            capturer.dispose()
            return
        }
        screenCapturer = capturer

        val customSource = dev.onvoid.webrtc.media.video.CustomVideoSource()
        screenShareSource = customSource
        capturer.selectSource(desktopSource)
        capturer.setMaxFrameRate(15)
        capturer.start { result, frame ->
            if (result == dev.onvoid.webrtc.media.video.desktop.DesktopCapturer.Result.SUCCESS && frame != null) {
                runCatching {
                    frame.retain()
                    customSource.pushFrame(frame)
                }
                runCatching { frame.release() }
            }
        }

        val videoTrack = factory.createVideoTrack("matrixtalk-screenshare", customSource)
        localVideoTrackInternal = videoTrack
        _localVideoTrack.value = videoTrack
        pc.addTransceiver(
            videoTrack,
            RTCRtpTransceiverInit().apply { direction = RTCRtpTransceiverDirection.SEND_RECV }
        )
    }

    /** Adds the default camera as a local video track; audio-only on failure (no camera etc.). */
    private fun addLocalVideo() {
        val factory = factory ?: return
        val pc = peerConnection ?: return
        val devices = MediaDevices.getVideoCaptureDevices()
        val device = devices.firstOrNull { it.descriptor == preferredVideoDevice }
            ?: devices.firstOrNull { it.name == preferredVideoDevice }
            ?: devices.firstOrNull()
            ?: return
        val capabilities = MediaDevices.getVideoCaptureCapabilities(device)
        val capability = capabilities.firstOrNull { it.width >= 640 && it.width <= 1280 }
            ?: capabilities.firstOrNull() ?: return

        val source = VideoDeviceSource()
        source.setVideoCaptureDevice(device)
        source.setVideoCaptureCapability(capability)
        source.start()
        videoDeviceSource = source

        val videoTrack = factory.createVideoTrack("matrixtalk-video", source)
        localVideoTrackInternal = videoTrack
        _localVideoTrack.value = videoTrack
        pc.addTransceiver(
            videoTrack,
            RTCRtpTransceiverInit().apply { direction = RTCRtpTransceiverDirection.SEND_RECV }
        )
    }

    private fun flushPendingCandidates() {
        val pc = peerConnection ?: return
        synchronized(pendingRemoteCandidates) {
            pendingRemoteCandidates.forEach { pc.addIceCandidate(it) }
            pendingRemoteCandidates.clear()
        }
    }

    private fun cleanupCall() {
        currentCallId = null
        runCatching { peerConnection?.setAudioRecording(false) }
        runCatching { peerConnection?.setAudioPlayout(false) }
        runCatching { screenCapturer?.dispose() }
        screenCapturer = null
        runCatching { localVideoTrackInternal?.dispose() }
        localVideoTrackInternal = null
        runCatching { screenShareSource?.dispose() }
        screenShareSource = null
        runCatching { videoDeviceSource?.stop() }
        runCatching { videoDeviceSource?.dispose() }
        videoDeviceSource = null
        _localVideoTrack.value = null
        runCatching { localAudioTrack?.dispose() }
        localAudioTrack = null
        runCatching { audioTrackSource?.dispose() }
        audioTrackSource = null
        runCatching { peerConnection?.close() }
        peerConnection = null
        _remoteVideoTrack.value = null
        currentCallId = null
        remoteDescriptionSet = false
        synchronized(pendingRemoteCandidates) { pendingRemoteCandidates.clear() }
    }

    private fun RTCIceCandidate.toCallCandidate() = CallCandidate(
        candidate = sdp,
        sdpMid = sdpMid,
        sdpMLineIndex = sdpMLineIndex
    )

    private suspend fun RTCPeerConnection.awaitCreateOffer(): RTCSessionDescription =
        awaitSdpCreate { observer -> createOffer(RTCOfferOptions(), observer) }

    private suspend fun RTCPeerConnection.awaitCreateAnswer(): RTCSessionDescription =
        awaitSdpCreate { observer -> createAnswer(RTCAnswerOptions(), observer) }

    private suspend fun RTCPeerConnection.awaitSetLocalDescription(sdp: RTCSessionDescription): Unit =
        awaitSdpSet { observer -> setLocalDescription(sdp, observer) }

    private suspend fun RTCPeerConnection.awaitSetRemoteDescription(sdp: RTCSessionDescription): Unit =
        awaitSdpSet { observer -> setRemoteDescription(sdp, observer) }

    private suspend fun awaitSdpCreate(
        action: (CreateSessionDescriptionObserver) -> Unit
    ): RTCSessionDescription = suspendCancellableCoroutine { cont ->
        action(object : CreateSessionDescriptionObserver {
            override fun onSuccess(description: RTCSessionDescription) {
                if (cont.isActive) cont.resume(description)
            }

            override fun onFailure(error: String) {
                if (cont.isActive) cont.resumeWithException(RuntimeException(error))
            }
        })
    }

    private suspend fun awaitSdpSet(
        action: (SetSessionDescriptionObserver) -> Unit
    ): Unit = suspendCancellableCoroutine { cont ->
        action(object : SetSessionDescriptionObserver {
            override fun onSuccess() {
                if (cont.isActive) cont.resume(Unit)
            }

            override fun onFailure(error: String) {
                if (cont.isActive) cont.resumeWithException(RuntimeException(error))
            }
        })
    }
}
