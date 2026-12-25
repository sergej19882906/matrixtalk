package com.matrix.messenger.call.livekit

import com.matrix.messenger.data.model.RtcMediaKeyState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/** Another participant of the session, as the server currently sees it. */
internal data class RemoteParticipant(
    val sid: String,
    val identity: String,
    val name: String,
    val tracks: List<TrackInfo>,
    val isSpeaking: Boolean,
)

/** A remote media track whose stream has arrived; [track] is what a video view renders. */
internal data class RemoteTrack(
    val participantSid: String,
    val participantIdentity: String,
    val trackSid: String,
    val track: RtcTrack,
) {
    val isVideo: Boolean get() = track.isVideo
}

/** One of our published media tracks and whether we muted it. */
private class LocalMedia(var entry: LocalPublishedTrack? = null, var muted: Boolean = false) {
    val isEnabled: Boolean get() = entry != null && !muted
}

/** What we publish right now: the flags of the call and our own camera picture. */
private data class LocalState(
    val microphone: Boolean,
    val camera: Boolean,
    val screen: Boolean,
    val cameraTrack: Any?,
)

/**
 * One LiveKit session as the call UI sees it: the connection state, who is in the room with
 * which tracks, and our own microphone, camera and screen share. The participant updates the
 * engine reports are deltas; this is where they become one list.
 *
 * The instance owns the [platform]: [close] releases the media and the native factory.
 */
internal class LiveKitRoom(
    scope: CoroutineScope,
    private val platform: RtcPlatform,
    socketFactory: SignalSocketFactory,
    private val log: (String, Throwable?) -> Unit,
    /** Step by step account of the session for diagnostics; silent by default. */
    trace: (String) -> Unit = {},
) : LiveKitEngineListener {
    private companion object {
        const val MICROPHONE = "microphone"
        const val CAMERA = "camera"
        const val SCREEN_SHARE = "screen_share"
        const val CAMERA_WIDTH = 1280
        const val CAMERA_HEIGHT = 720
        const val PARTICIPANT_DISCONNECTED = 3
        const val FRAME_SIZE_TIMEOUT_MS = 1_500L
    }

    private val engine = LiveKitEngine(scope, platform, socketFactory, this, log, trace)

    /** Releases tracks the server dropped; the listener callbacks cannot suspend. */
    private val sessionScope = scope

    /** Guards the maps below; the engine calls back on its own threads. */
    private val lock = Any()
    private val participantInfos = LinkedHashMap<String, ParticipantInfo>()
    private val speaking = HashSet<String>()
    private val remoteTrackMap = LinkedHashMap<String, RemoteTrack>()
    private var knownTrackSids: Set<String> = emptySet()
    private val local = mapOf(MICROPHONE to LocalMedia(), CAMERA to LocalMedia(), SCREEN_SHARE to LocalMedia())

    @Volatile
    private var closed = false

    private val _state = MutableStateFlow(LiveKitConnectionState.DISCONNECTED)
    val state: StateFlow<LiveKitConnectionState> = _state.asStateFlow()

    /** The others in the room, in the order they joined. */
    private val _participants = MutableStateFlow<List<RemoteParticipant>>(emptyList())
    val participants: StateFlow<List<RemoteParticipant>> = _participants.asStateFlow()

    private val _remoteTracks = MutableStateFlow<List<RemoteTrack>>(emptyList())
    val remoteTracks: StateFlow<List<RemoteTrack>> = _remoteTracks.asStateFlow()

    /** Set once the session ended for good; the value is a [LiveKitDisconnectReason]. */
    private val _disconnected = MutableStateFlow<Int?>(null)
    val disconnected: StateFlow<Int?> = _disconnected.asStateFlow()

    private val _isMicrophoneEnabled = MutableStateFlow(false)
    val isMicrophoneEnabled: StateFlow<Boolean> = _isMicrophoneEnabled.asStateFlow()

    private val _isCameraEnabled = MutableStateFlow(false)
    val isCameraEnabled: StateFlow<Boolean> = _isCameraEnabled.asStateFlow()

    private val _isScreenSharing = MutableStateFlow(false)
    val isScreenSharing: StateFlow<Boolean> = _isScreenSharing.asStateFlow()

    /** Our own camera picture, as the platform track the video view takes. */
    private val _localVideoTrack = MutableStateFlow<Any?>(null)
    val localVideoTrack: StateFlow<Any?> = _localVideoTrack.asStateFlow()

    /** The identity the server knows us by: `user:device` when the token comes from the RTC focus. */
    var localIdentity: String = ""
        private set

    val localParticipantSid: String get() = engine.localParticipantSid

    /** Video views need it on Android. */
    val eglContext: Any? get() = platform.eglContext

    suspend fun join(url: String, token: String) {
        localIdentity = engine.join(url, token).participant.identity
    }

    /**
     * The media keys of the call; null when the call is not encrypted.
     *
     * The keys arrive over the course of the call, so they are handed over again
     * whenever they change: the media layer encrypts with the current key.
     */
    fun setMediaKeys(keys: RtcMediaKeyState?) {
        sessionScope.launch { engine.setMediaKeys(keys) }
    }

    /** Leaves the room, releases the media and the native factory. */
    suspend fun close() {
        closed = true
        runCatching { engine.leave() }.onFailure { log("Leaving the session failed", it) }
        releaseLocalMedia()
        withContext(platform.dispatcher) { runCatching { platform.dispose() } }
    }

    fun setSpeakerphone(enabled: Boolean) {
        platform.setSpeakerphone(enabled)
    }

    // ---- our own media ----

    /** Mutes or unmutes the microphone; false when the device has none. */
    suspend fun setMicrophoneEnabled(enabled: Boolean): Boolean = mediaChange("microphone", !enabled) {
        val media = local.getValue(MICROPHONE)
        val entry = media.entry ?: if (enabled) publishMicrophone(media) else return@mediaChange true
        setMuted(media, entry, !enabled)
        enabled
    }

    /** Turns the camera on or off; off means muted, the track stays published. */
    suspend fun setCameraEnabled(enabled: Boolean): Boolean = mediaChange("camera", !enabled) {
        val media = local.getValue(CAMERA)
        val entry = media.entry ?: if (enabled) {
            publishCamera(media) ?: return@mediaChange false
        } else {
            return@mediaChange true
        }
        setMuted(media, entry, !enabled)
        enabled
    }

    /** Starts sharing the screen or window [sourceId]; null where the platform picks itself. */
    suspend fun startScreenShare(sourceId: Long?): Boolean = mediaChange("screen share", false) {
        val media = local.getValue(SCREEN_SHARE)
        if (media.entry == null) {
            val track = withContext(platform.dispatcher) { platform.createScreenShareTrack(sourceId) }
                ?: return@mediaChange false
            // A desktop capturer learns the size of the screen from its first frame.
            withTimeoutOrNull(FRAME_SIZE_TIMEOUT_MS) { while (track.width == 0) delay(50) }
            val entry = engine.publishTrack(
                track,
                LiveKitTrackSource.SCREEN_SHARE,
                SCREEN_SHARE,
                track.width,
                track.height,
                VideoPresets.screenShareEncodings(track.width, track.height),
            )
            synchronized(lock) { media.entry = entry; media.muted = false }
        }
        true
    }

    suspend fun stopScreenShare(): Boolean = unpublish(SCREEN_SHARE)

    /** Swaps the camera for [device] (its descriptor or name): a new track replaces the published one. */
    suspend fun setCameraDevice(device: String?) = replaceDevice(CAMERA) { platform.preferredVideoDevice = device }

    suspend fun setMicrophoneDevice(device: String?) = replaceDevice(MICROPHONE) { platform.preferredAudioInputDevice = device }

    /** Flips between the front and the back camera where the device has both. */
    fun switchCamera() {
        local.getValue(CAMERA).entry?.let { platform.switchCamera(it.track) }
    }

    /**
     * Runs one media change. The flags are derived afterwards from what is really published,
     * so a failed switch leaves them truthful; [failure] is what the caller gets then.
     */
    private suspend fun mediaChange(what: String, failure: Boolean, change: suspend () -> Boolean): Boolean {
        val outcome = try {
            change()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (problem: Exception) {
            log("Could not switch the $what", problem)
            failure
        }
        publishLocalState()
        return outcome
    }

    private suspend fun publishMicrophone(media: LocalMedia): LocalPublishedTrack {
        val track = withContext(platform.dispatcher) { platform.createAudioTrack() }
        return engine.publishTrack(track, LiveKitTrackSource.MICROPHONE, MICROPHONE)
            .also { entry -> synchronized(lock) { media.entry = entry; media.muted = false } }
    }

    private suspend fun publishCamera(media: LocalMedia): LocalPublishedTrack? {
        val track = withContext(platform.dispatcher) {
            platform.createCameraTrack(CAMERA_WIDTH, CAMERA_HEIGHT, VideoPresets.framerate)
        } ?: return null
        return engine.publishTrack(
            track,
            LiveKitTrackSource.CAMERA,
            CAMERA,
            track.width,
            track.height,
            VideoPresets.cameraEncodings(track.width, track.height),
        ).also { entry -> synchronized(lock) { media.entry = entry; media.muted = false } }
    }

    private suspend fun setMuted(media: LocalMedia, entry: LocalPublishedTrack, muted: Boolean) {
        engine.setMuted(entry, muted)
        synchronized(lock) { media.muted = muted }
    }

    /** Drops the published track of [role] and publishes it again through the newly preferred device. */
    private suspend fun replaceDevice(role: String, prefer: () -> Unit) {
        prefer()
        val wasEnabled = synchronized(lock) { local.getValue(role).isEnabled }
        unpublish(role)
        if (!wasEnabled) return
        if (role == CAMERA) setCameraEnabled(true) else setMicrophoneEnabled(true)
    }

    private suspend fun unpublish(role: String): Boolean {
        val entry = takeLocalEntry(role) ?: return true
        val unpublished = runCatching { engine.unpublish(entry) }.isSuccess
        releaseEntry(entry)
        publishLocalState()
        return unpublished
    }

    private fun takeLocalEntry(role: String): LocalPublishedTrack? = synchronized(lock) {
        local.getValue(role).let { media -> media.entry.also { media.entry = null; media.muted = false } }
    }

    /** Track objects are released on the platform's own thread, as they were created there. */
    private suspend fun releaseEntry(entry: LocalPublishedTrack) {
        withContext(platform.dispatcher) { runCatching { platform.disposeTrack(entry.track) } }
    }

    private suspend fun releaseLocalMedia() {
        local.keys.mapNotNull { takeLocalEntry(it) }.forEach { releaseEntry(it) }
        publishLocalState()
        clearRemoteState()
    }

    /** Derives the flags from what is published. */
    private fun publishLocalState() {
        val state = synchronized(lock) {
            val cameraMedia = local.getValue(CAMERA)
            LocalState(
                microphone = local.getValue(MICROPHONE).isEnabled,
                camera = cameraMedia.isEnabled,
                screen = local.getValue(SCREEN_SHARE).entry != null,
                cameraTrack = if (cameraMedia.isEnabled) cameraMedia.entry?.track?.native else null,
            )
        }
        _isMicrophoneEnabled.value = state.microphone
        _isCameraEnabled.value = state.camera
        _isScreenSharing.value = state.screen
        _localVideoTrack.value = state.cameraTrack
    }

    private fun clearRemoteState() {
        synchronized(lock) {
            participantInfos.clear()
            speaking.clear()
            remoteTrackMap.clear()
            knownTrackSids = emptySet()
        }
        _participants.value = emptyList()
        _remoteTracks.value = emptyList()
    }

    /** Writes the participant list and the tracks that belong to participants still in the room. */
    private fun publishRemoteState() {
        val (list, tracks) = synchronized(lock) {
            val liveTrackSids = participantInfos.values.flatMap { it.tracks }.map { it.sid }.toHashSet()
            // Media can arrive before the info that lists it, so only a track that was known goes.
            remoteTrackMap.entries.removeAll { (sid, _) -> sid !in liveTrackSids && sid in knownTrackSids }
            knownTrackSids = liveTrackSids
            participantInfos.values.map { info ->
                RemoteParticipant(info.sid, info.identity, info.name, info.tracks, info.sid in speaking)
            } to remoteTrackMap.values.map { remote ->
                // The identity of the participant may arrive after the track itself.
                remote.copy(
                    participantIdentity = participantInfos[remote.participantSid]?.identity
                        ?: remote.participantIdentity,
                )
            }
        }
        _participants.value = list
        _remoteTracks.value = tracks
    }

    private fun removeParticipant(sid: String) {
        synchronized(lock) {
            participantInfos.remove(sid)
            speaking.remove(sid)
            remoteTrackMap.values.removeAll { it.participantSid == sid }
        }
    }

    // ---- LiveKitEngineListener ----

    override fun onConnectionStateChanged(state: LiveKitConnectionState) {
        _state.value = state
    }

    override fun onRemoteTrackAdded(participantSid: String, trackSid: String, track: RtcTrack) {
        if (closed) return
        synchronized(lock) { remoteTrackMap[trackSid] = RemoteTrack(participantSid, "", trackSid, track) }
        publishRemoteState()
    }

    override fun onParticipantsChanged(participants: List<ParticipantInfo>) {
        if (closed) return
        synchronized(lock) {
            for (info in participants) {
                if (info.state == PARTICIPANT_DISCONNECTED) removeParticipant(info.sid) else participantInfos[info.sid] = info
            }
        }
        publishRemoteState()
    }

    override fun onLocalParticipantChanged(participant: ParticipantInfo) = Unit

    override fun onSpeakersChanged(speakers: List<SpeakerInfo>) {
        if (closed) return
        synchronized(lock) {
            speakers.forEach { if (it.active) speaking.add(it.sid) else speaking.remove(it.sid) }
        }
        publishRemoteState()
    }

    override fun onLocalTrackUnpublished(trackSid: String) {
        // The server dropped the track; its capture is released apart from the listener thread.
        val entry = synchronized(lock) {
            local.values.firstOrNull { it.entry?.trackSid == trackSid }?.let { media -> media.entry.also { media.entry = null } }
        } ?: return
        sessionScope.launch { releaseEntry(entry) }
        publishLocalState()
    }

    override fun onLocalTrackMuted(trackSid: String, muted: Boolean) {
        synchronized(lock) { local.values.firstOrNull { it.entry?.trackSid == trackSid }?.muted = muted }
        publishLocalState()
    }

    override fun onTrackPaused(participantSid: String, trackSid: String, paused: Boolean) = Unit

    override fun onSessionReplaced() = clearRemoteState()

    override fun onDisconnected(reason: Int) {
        // The media is released by [close], which the owner of the session calls.
        closed = true
        clearRemoteState()
        _disconnected.value = reason
    }
}
