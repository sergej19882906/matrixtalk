package com.matrix.messenger.data.repository

import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.call.livekit.LiveKitRoom
import com.matrix.messenger.call.rtc.MatrixRtcSession
import com.matrix.messenger.call.livekit.OkHttpSignalSocketFactory
import com.matrix.messenger.call.livekit.createLiveKitRtcPlatform
import com.matrix.messenger.data.model.GroupCallParticipant
import com.matrix.messenger.data.model.GroupCallStatus
import com.matrix.messenger.data.model.GroupCallVideoTile
import com.matrix.messenger.data.model.RtcCallIntent
import com.matrix.messenger.data.model.RtcMemberInfo
import com.matrix.messenger.platform.startGroupCallForeground
import com.matrix.messenger.platform.stopGroupCallForeground
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * A group call of a room: the MatrixRTC session on the Matrix side and the media that
 * flows over LiveKit.
 *
 * The Matrix side tells the other members that we are there; the LiveKit side carries
 * the audio and the video. Both are needed for a call, so they are started and stopped
 * together.
 */
class GroupCallRepository(
    private val matrixRepository: MatrixRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val mutex = Mutex()
    private var room: LiveKitRoom? = null
    private var currentRoomId: String? = null
    private var followers: Job? = null

    /** How the media session is made; the tests replace it. */
    internal var roomFactory: suspend (CoroutineScope, (String, Throwable?) -> Unit) -> LiveKitRoom = { sc, log ->
        val proxy = runCatching { SessionStore.readProxySettings() }.getOrNull()
        LiveKitRoom(
            scope = sc,
            platform = createLiveKitRtcPlatform(),
            socketFactory = OkHttpSignalSocketFactory(createProxyOkHttpClient(proxy)),
            log = log,
        )
    }

    private val _status = MutableStateFlow(GroupCallStatus.IDLE)
    val status: StateFlow<GroupCallStatus> = _status.asStateFlow()

    private val _participants = MutableStateFlow<List<GroupCallParticipant>>(emptyList())
    val participants: StateFlow<List<GroupCallParticipant>> = _participants.asStateFlow()

    private val _videoTiles = MutableStateFlow<List<GroupCallVideoTile>>(emptyList())
    val videoTiles: StateFlow<List<GroupCallVideoTile>> = _videoTiles.asStateFlow()

    private val _isMuted = MutableStateFlow(false)
    val isMuted: StateFlow<Boolean> = _isMuted.asStateFlow()

    private val _isCameraEnabled = MutableStateFlow(false)
    val isCameraEnabled: StateFlow<Boolean> = _isCameraEnabled.asStateFlow()

    private val _isScreenSharing = MutableStateFlow(false)
    val isScreenSharing: StateFlow<Boolean> = _isScreenSharing.asStateFlow()

    private val _isSpeakerOn = MutableStateFlow(true)
    val isSpeakerOn: StateFlow<Boolean> = _isSpeakerOn.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    /** The room the call runs in. */
    val roomId: String? get() = currentRoomId

    /** The EGL context the video views need; null where the platform renders without one. */
    val eglContext: Any? get() = room?.eglContext

    /**
     * Starts the call in [roomId].
     *
     * The membership is written first, so that the other members see us even when the
     * media fails to come up.
     */
    suspend fun startCall(roomId: String, isVideo: Boolean): Result<Unit> {
        val started = mutex.withLock {
            if (room != null) {
                // Already connected to this very room (e.g. the screen was recreated): keep it.
                if (currentRoomId == roomId && _status.value != GroupCallStatus.FAILED) {
                    return@withLock Result.success(Unit)
                }
                // A failed session or a call of another room must be torn down, not reused.
                teardownLocked()
            }
            _status.value = GroupCallStatus.CONNECTING
            _error.value = null
            try {
                val intent = if (isVideo) RtcCallIntent.VIDEO else RtcCallIntent.AUDIO
                val access = matrixRepository.joinRtcSession(roomId, intent).getOrThrow()
                val liveRoom = roomFactory(scope, { message, problem -> logCall(message, problem) })
                // Own the room before join so any failure below closes it and leaves the session.
                room = liveRoom
                currentRoomId = roomId
                liveRoom.join(access.url, access.token)
                liveRoom.setMicrophoneEnabled(true)
                if (isVideo) liveRoom.setCameraEnabled(true)
                _isMuted.value = false
                _isCameraEnabled.value = isVideo
                // The call must survive the app going into the background.
                val roomName = runCatching { matrixRepository.getRoomInfo(roomId)?.name }.getOrNull()
                startGroupCallForeground(roomName)
                followRoom(liveRoom, roomId)
                _status.value = GroupCallStatus.CONNECTED
                Result.success(Unit)
            } catch (cancelled: CancellationException) {
                withContext(NonCancellable) { runCatching { failCallLocked(null, roomId) } }
                throw cancelled
            } catch (problem: Throwable) {
                runCatching { failCallLocked(problem.message, roomId) }
                Result.failure(problem)
            }
        }
        return started
    }

    /** Leaves the call: the media and the membership both go. */
    suspend fun endCall() {
        mutex.withLock {
            teardownLocked()
            _status.value = GroupCallStatus.IDLE
            _error.value = null
        }
    }

    /**
     * Releases every resource of the call; the caller sets the terminal status.
     * [extraLeaveRoomId] covers a failure after joining MatrixRTC but before the room was stored.
     */
    private suspend fun teardownLocked(extraLeaveRoomId: String? = null) {
        val liveRoom = room
        val roomId = currentRoomId
        room = null
        currentRoomId = null
        followers?.cancel()
        followers = null
        _participants.value = emptyList()
        _videoTiles.value = emptyList()
        _isMuted.value = false
        _isCameraEnabled.value = false
        _isScreenSharing.value = false
        _isSpeakerOn.value = true
        liveRoom?.let { runCatching { it.close() } }
        listOfNotNull(roomId, extraLeaveRoomId).distinct().forEach { id ->
            runCatching { matrixRepository.leaveRtcSession(id) }
        }
        runCatching { stopGroupCallForeground() }
    }

    /** Tears the call down and leaves it in [GroupCallStatus.FAILED] for the UI to report. */
    private suspend fun failCallLocked(message: String?, extraLeaveRoomId: String? = null) {
        _status.value = GroupCallStatus.FAILED
        _error.value = message
        teardownLocked(extraLeaveRoomId)
        _status.value = GroupCallStatus.FAILED
        _error.value = message
    }

    /** A lost connection ends the call: media, membership and foreground state must not linger. */
    private fun scheduleFailure(liveRoom: LiveKitRoom, message: String) {
        if (room !== liveRoom) return
        scope.launch {
            mutex.withLock {
                if (room === liveRoom) failCallLocked(message)
            }
        }
    }

    /** Mutes or unmutes the microphone. */
    suspend fun setMicrophoneEnabled(enabled: Boolean): Boolean {
        val liveRoom = room ?: return false
        val changed = runCatching { liveRoom.setMicrophoneEnabled(enabled) }.getOrDefault(false)
        if (changed) _isMuted.value = !enabled
        return changed
    }

    /** Turns the camera on or off. */
    suspend fun setCameraEnabled(enabled: Boolean): Boolean {
        val liveRoom = room ?: return false
        val changed = runCatching { liveRoom.setCameraEnabled(enabled) }.getOrDefault(false)
        if (changed) _isCameraEnabled.value = enabled
        return changed
    }

    /** Starts or stops the share of the screen. */
    suspend fun setScreenSharing(enabled: Boolean, sourceId: Long? = null): Boolean {
        val liveRoom = room ?: return false
        val changed = if (enabled) {
            runCatching { liveRoom.startScreenShare(sourceId) }.getOrDefault(false)
        } else {
            runCatching { liveRoom.stopScreenShare() }.getOrDefault(false)
        }
        if (changed) {
            _isScreenSharing.value = enabled
            _error.value = null
        }
        return changed
    }

    /** Sets (or clears) the error banner of the call UI. */
    fun setError(message: String?) {
        _error.value = message
    }

    /** The loudspeaker of the device; on desktop it changes nothing. */
    fun setSpeakerOn(enabled: Boolean) {
        _isSpeakerOn.value = enabled
        room?.setSpeakerphone(enabled)
    }

    /** Swaps between the front and the back camera. */
    fun switchCamera() {
        room?.switchCamera()
    }

    /** Releases everything; the call is over. */
    suspend fun release() {
        endCall()
        scope.cancel()
    }

    // ---- the state of the call ----

    /**
     * Follows the media session: the participants, their video and the state of the
     * connection.
     */
    private fun followRoom(liveRoom: LiveKitRoom, roomId: String) {
        followers?.cancel()
        followers = scope.launch {
            // The members of the session tell us who the media identities belong to.
            val members = mutableMapOf<String, RtcMemberInfo>()
            val names = mutableMapOf<String, String>()
            launch {
                matrixRepository.getRoomMembersFlow(roomId).collect { list ->
                    synchronized(names) {
                        names.clear()
                        list.forEach { member -> member.name?.let { names[member.userId] = it } }
                    }
                    publishParticipants(liveRoom, members, names)
                }
            }
            launch {
                matrixRepository.getRtcMembersFlow(roomId).collect { list ->
                    synchronized(members) {
                        members.clear()
                        list.forEach { member -> identitiesOf(member).forEach { members[it] = member } }
                    }
                    publishParticipants(liveRoom, members, names)
                }
            }
            launch {
                liveRoom.participants.collect { publishParticipants(liveRoom, members, names) }
            }
            // The media keys of the call: the media layer needs them to encrypt the frames.
            launch {
                matrixRepository.rtcMediaKeys.collect { keys -> liveRoom.setMediaKeys(keys) }
            }
            launch {
                liveRoom.remoteTracks.collect { publishTiles(liveRoom) }
            }
            launch {
                liveRoom.state.collect { state ->
                    when (state) {
                        com.matrix.messenger.call.livekit.LiveKitConnectionState.CONNECTED ->
                            _status.value = GroupCallStatus.CONNECTED
                        com.matrix.messenger.call.livekit.LiveKitConnectionState.CONNECTING ->
                            _status.value = GroupCallStatus.CONNECTING
                        com.matrix.messenger.call.livekit.LiveKitConnectionState.RECONNECTING ->
                            _status.value = GroupCallStatus.RECONNECTING
                        com.matrix.messenger.call.livekit.LiveKitConnectionState.DISCONNECTED ->
                            scheduleFailure(liveRoom, currentStrings.groupCallConnectionLost)
                    }
                }
            }
            launch {
                liveRoom.disconnected.collect { reason ->
                    if (reason != null) {
                        scheduleFailure(liveRoom, currentStrings.groupCallConnectionLost)
                    }
                }
            }
            launch {
                liveRoom.isMicrophoneEnabled.collect { _isMuted.value = !it }
            }
            launch {
                liveRoom.isCameraEnabled.collect { _isCameraEnabled.value = it }
            }
            launch {
                liveRoom.isScreenSharing.collect { _isScreenSharing.value = it }
            }
        }
    }

    /** The participants of the call, with the names the Matrix members have. */
    private fun publishParticipants(
        liveRoom: LiveKitRoom,
        members: Map<String, RtcMemberInfo>,
        names: Map<String, String>,
    ) {
        val known = synchronized(members) { members.toMap() }
        val displayNames = synchronized(names) { names.toMap() }
        val remote = liveRoom.participants.value.map { participant ->
            val member = known[participant.identity]
            GroupCallParticipant(
                userId = member?.userId,
                displayName = displayNameOf(member, participant.name, participant.identity, displayNames),
                identity = participant.identity,
                isSpeaking = participant.isSpeaking,
                hasVideo = participant.tracks.any { it.isVideo },
            )
        }
        // We are in the call as well, and our own camera is a tile of our own.
        val localIdentity = liveRoom.localIdentity
        val local = if (localIdentity.isBlank()) {
            null
        } else {
            val member = known[localIdentity]
            GroupCallParticipant(
                userId = member?.userId,
                displayName = currentStrings.callYou,
                identity = localIdentity,
                isSpeaking = false,
                hasVideo = _isCameraEnabled.value,
            )
        }
        _participants.value = listOfNotNull(local) + remote
    }

    /** The name to show for a participant. */
    private fun displayNameOf(
        member: RtcMemberInfo?,
        participantName: String,
        identity: String,
        names: Map<String, String>,
    ): String {
        val userId = member?.userId
        if (userId != null) {
            names[userId]?.let { return it }
            return userId
        }
        return participantName.ifBlank { identity }
    }

    /** The video tiles of the call: the pictures of the participants. */
    private fun publishTiles(liveRoom: LiveKitRoom) {
        val tiles = liveRoom.remoteTracks.value.mapNotNull { remote ->
            if (!remote.isVideo) return@mapNotNull null
            GroupCallVideoTile(
                id = remote.trackSid,
                identity = remote.participantIdentity,
                track = remote.track.native,
                isLocal = false,
            )
        }
        _videoTiles.value = tiles + localCameraTile(liveRoom)
    }

    /** Our own camera, when it is on. */
    private fun localCameraTile(liveRoom: LiveKitRoom): List<GroupCallVideoTile> {
        val track = liveRoom.localVideoTrack.value ?: return emptyList()
        return listOf(
            GroupCallVideoTile(
                id = "local",
                identity = liveRoom.localIdentity,
                track = track,
                isLocal = true,
            )
        )
    }

    /** The identities a Matrix member may have on the SFU. */
    private fun identitiesOf(member: RtcMemberInfo): List<String> =
        MatrixRtcSession.mediaIdentities(member.userId, member.deviceId, member.memberId)

    private fun logCall(message: String, problem: Throwable?) {
        com.matrix.messenger.platform.logError("GroupCall", message, problem)
    }
}
