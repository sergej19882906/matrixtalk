package com.matrix.messenger.call.livekit

import com.matrix.messenger.call.e2ee.RtcCallMediaKeys
import com.matrix.messenger.data.model.RtcMediaKeyState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.ConcurrentHashMap

internal class LiveKitException(message: String, cause: Throwable? = null) : Exception(message, cause)

internal enum class LiveKitConnectionState { CONNECTING, CONNECTED, RECONNECTING, DISCONNECTED }

internal interface LiveKitEngineListener {
    fun onConnectionStateChanged(state: LiveKitConnectionState)

    /** A media track of another participant arrived; [trackSid] is its id in the participant info. */
    fun onRemoteTrackAdded(participantSid: String, trackSid: String, track: RtcTrack)

    /** The participants that changed; one with state DISCONNECTED has left the session. */
    fun onParticipantsChanged(participants: List<ParticipantInfo>)

    /** What the server sees of our own published tracks (mute state). */
    fun onLocalParticipantChanged(participant: ParticipantInfo)

    /** [speakers] lists the participants whose speaking state changed. */
    fun onSpeakersChanged(speakers: List<SpeakerInfo>)

    /** The server revoked one of our published tracks (a moderator or a permission change). */
    fun onLocalTrackUnpublished(trackSid: String)

    /** The server muted or unmuted one of our tracks. */
    fun onLocalTrackMuted(trackSid: String, muted: Boolean)

    /** A subscribed track stopped delivering media (congestion) or resumed. */
    fun onTrackPaused(participantSid: String, trackSid: String, paused: Boolean)

    /** The session ended for good; the reason is a [LiveKitDisconnectReason] or 0. */
    fun onDisconnected(reason: Int)

    /**
     * The session was joined again from scratch: nobody told us that the earlier participants
     * left, so what was known of them belongs to the session the SFU forgot.
     */
    fun onSessionReplaced() = Unit
}

/** One track this client publishes. */
internal class LocalPublishedTrack(
    val track: RtcTrack,
    val source: Int,
    val name: String,
    val width: Int,
    val height: Int,
    val encodings: List<RtcEncoding>,
    /** The client id the server knows the track by: the track id in the SDP. */
    val clientTrackId: String = track.id,
    var info: TrackInfo? = null,
) {
    val type: Int get() = if (track.isVideo) LiveKitTrackType.VIDEO else LiveKitTrackType.AUDIO
    val trackSid: String? get() = info?.sid
}

/**
 * Port of the LiveKit RTC engine for the two-peer-connection mode every LiveKit server
 * supports: the server offers the subscriber connection, the client offers the publisher one.
 * In subscriber-primary mode (the default) our media leaves on the subscriber connection too
 * and the publisher is only opened once something is published.
 *
 * One instance is one session: [join] once, [leave] once.
 */
internal class LiveKitEngine(
    private val scope: CoroutineScope,
    private val platform: RtcPlatform,
    socketFactory: SignalSocketFactory,
    private val listener: LiveKitEngineListener,
    private val log: (String, Throwable?) -> Unit,
    /** Step by step account of the session, for diagnostics; silent unless someone listens. */
    private val trace: (String) -> Unit = {},
) {
    private companion object {
        const val PUBLISH_TIMEOUT_MS = 20_000L
        const val MEDIA_TIMEOUT_MS = 12_000L
        const val MAX_RECONNECT_ATTEMPTS = 12
        val RECONNECT_DELAYS_MS = longArrayOf(200, 500, 1_000, 2_000, 3_000, 3_000, 5_000, 5_000, 5_000, 10_000, 10_000, 15_000)
        const val RENEGOTIATE_DEBOUNCE_MS = 40L
    }

    private val signal = LiveKitSignalClient(socketFactory, liveKitClientInfo())
    private val responses = Channel<SignalResponse>(Channel.UNLIMITED)
    private val renegotiate = Channel<Unit>(Channel.CONFLATED)
    private val lifecycle = Mutex()
    private val publisherNegotiation = Mutex()
    private val rtc get() = platform.dispatcher

    @Volatile
    private var subscriber: RtcPeerConnection? = null
    @Volatile
    private var publisher: RtcPeerConnection? = null
    @Volatile
    private var subscriberPrimary = false
    private var iceServers: List<IceServerInfo> = emptyList()
    @Volatile
    private var participantSid = ""
    private var localIdentity = ""
    private var serverUrl = ""
    @Volatile
    private var token = ""
    private var pingIntervalMs = 0L
    private var pingTimeoutMs = 0L
    private var offerCounter = 0L
    private var renegotiateAfterAnswer = false
    private var jobs: List<Job> = emptyList()
    private var reconnectJob: Job? = null
    @Volatile
    private var closed = true

    /** Completed once the connections exist that the session's first messages are meant for. */
    @Volatile
    private var sessionReady: CompletableDeferred<Unit> = CompletableDeferred(Unit)

    @Volatile
    private var lastPongTimestamp = 0L
    @Volatile
    private var lastRtt = 0L

    /** The media keys of the call; null while the call is not encrypted. */
    @Volatile
    private var mediaKeys: RtcMediaKeyState? = null

    /** The identities of the participants, by the id the server gave them. */
    private val participantIdentities = ConcurrentHashMap<String, String>()

    /** Published tracks by track sid; the engine scope has several threads, hence concurrent maps. */
    private val published = ConcurrentHashMap<String, LocalPublishedTrack>()
    private val publishWaiters = ConcurrentHashMap<String, CompletableDeferred<TrackInfo>>()
    private val remoteTracks = ConcurrentHashMap<String, RtcTrack>()

    private val _state = MutableStateFlow(LiveKitConnectionState.DISCONNECTED)
    val state: StateFlow<LiveKitConnectionState> = _state.asStateFlow()

    val localParticipantSid: String get() = participantSid
    val publishedTracks: List<LocalPublishedTrack> get() = published.values.toList()

    // ---- peer connection observers: called on WebRTC threads, handed to the session scope ----

    private val subscriberObserver = object : RtcPeerConnectionObserver {
        override fun onIceCandidate(candidate: IceCandidateJson) {
            scope.launch { signal.send(SignalRequest.Trickle(encodeIceCandidate(candidate), LiveKitSignalTarget.SUBSCRIBER)) }
        }

        override fun onConnectionChange(state: RtcConnectionState) {
            scope.launch { onPeerConnectionState(primary = subscriberPrimary, state) }
        }

        override fun onRenegotiationNeeded() = Unit

        override fun onDataChannel(channel: RtcDataChannel) {
            // The server opens `_reliable` and `_lossy` for data packets beside the media.
            channel.observe { bytes -> onDataPacket(bytes) }
        }

        override fun onTrack(track: RtcTrack, streamIds: List<String>) {
            scope.launch { onRemoteTrack(track, streamIds) }
        }
    }

    private val publisherObserver = object : RtcPeerConnectionObserver {
        override fun onIceCandidate(candidate: IceCandidateJson) {
            scope.launch { signal.send(SignalRequest.Trickle(encodeIceCandidate(candidate), LiveKitSignalTarget.PUBLISHER)) }
        }

        override fun onConnectionChange(state: RtcConnectionState) {
            scope.launch { onPeerConnectionState(primary = !subscriberPrimary, state) }
        }

        override fun onRenegotiationNeeded() {
            renegotiate.trySend(Unit)
        }

        override fun onDataChannel(channel: RtcDataChannel) = Unit

        override fun onTrack(track: RtcTrack, streamIds: List<String>) = Unit
    }

    // ---- lifecycle ----

    /**
     * Connects to the SFU and returns once the session is joined and its media connection is up;
     * a session whose media does not come up is left again and reported as a failure.
     */
    suspend fun join(url: String, accessToken: String): JoinResponse = lifecycle.withLock {
        closed = false
        serverUrl = url
        token = accessToken
        setState(LiveKitConnectionState.CONNECTING)
        trace("joining $url")
        // The SFU offers the subscriber connection right after accepting the join.
        sessionReady = CompletableDeferred()
        val first = signal.connect(url, token)
        val join = (first as? SignalResponse.Joined)?.join
            ?: throw liveKitFailure("The SFU did not accept the join request", first)
        trace("joined room ${join.roomName} as ${join.participant.sid}, others ${join.otherParticipants.size}")
        configureSession(join)
        sessionReady.complete(Unit)
        startJobs()
        listener.onParticipantsChanged(join.otherParticipants)
        listener.onLocalParticipantChanged(join.participant)
        if (!awaitMediaConnection()) {
            disconnect(LiveKitDisconnectReason.JOIN_FAILURE)
            throw LiveKitException("The media connection to the SFU was not established")
        }
        join
    }

    /** Joins as a new participant after the session could not be resumed; our tracks are published again. */
    private suspend fun rejoin(): JoinResponse {
        val toRepublish = published.values.toList()
        published.clear()
        toRepublish.forEach { it.info = null }
        remoteTracks.clear()
        closePeerConnections()
        closed = false
        setState(LiveKitConnectionState.CONNECTING)
        trace("joining again as a new participant")
        sessionReady = CompletableDeferred()
        val first = signal.connect(serverUrl, token)
        val join = (first as? SignalResponse.Joined)?.join
            ?: throw liveKitFailure("The SFU did not accept the rejoin request", first)
        configureSession(join)
        sessionReady.complete(Unit)
        listener.onSessionReplaced()
        listener.onParticipantsChanged(join.otherParticipants)
        listener.onLocalParticipantChanged(join.participant)
        for (entry in toRepublish) {
            publish(entry).onFailure { log("Could not publish ${entry.name} again", it) }
        }
        return join
    }

    private fun liveKitFailure(message: String, response: SignalResponse): LiveKitException =
        LiveKitException("$message (${response::class.simpleName})")

    private suspend fun configureSession(join: JoinResponse) {
        participantSid = join.participant.sid
        localIdentity = join.participant.identity
        iceServers = join.iceServers
        subscriberPrimary = join.subscriberPrimary
        pingIntervalMs = join.pingIntervalSeconds * 1000L
        pingTimeoutMs = join.pingTimeoutSeconds * 1000L
        closePeerConnections()
        withContext(rtc) {
            subscriber = platform.createPeerConnection(iceServers, subscriberObserver)
            // With a fast-publish server the publisher exists from the start, so the first
            // media does not wait for a second connection to be set up.
            publisher = if (subscriberPrimary && !join.fastPublish) null else createPublisher()
        }
        // The media layer needs the identity we are known by and the keys of the call;
        // both are needed as soon as the first frame is sent or received.
        applyMediaKeys()
        for (info in join.otherParticipants) reportParticipantIdentity(info.sid, info.identity)
        offerCounter = 0
        renegotiateAfterAnswer = false
        lastPongTimestamp = 0
        lastRtt = 0
        trace(
            "session configured: subscriber primary $subscriberPrimary, fast publish ${join.fastPublish}, " +
                "publisher at start ${publisher != null}, ${iceServers.size} ICE servers, " +
                "ping every ${pingIntervalMs} ms, timeout ${pingTimeoutMs} ms",
        )
    }

    private fun createPublisher(): RtcPeerConnection = platform.createPeerConnection(iceServers, publisherObserver)

    private fun startJobs() {
        signal.onResponse { responses.trySend(it) }
        jobs = listOf(
            scope.launch { for (response in responses) handleResponse(response) },
            scope.launch { for (ignored in renegotiate) renegotiateDebounced() },
            scope.launch { signal.closure.collect { closure -> if (closure != null && !closed) onSignalClosed(closure) } },
            scope.launch { pingLoop() },
        )
    }

    suspend fun leave() = lifecycle.withLock {
        if (closed) return@withLock
        runCatching { signal.send(SignalRequest.Leave) }
        disconnect(LiveKitDisconnectReason.CLIENT_INITIATED)
    }

    private suspend fun disconnect(reason: Int) {
        if (closed) return
        closed = true
        reconnectJob?.cancel()
        reconnectJob = null
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        closePeerConnections()
        signal.close(LiveKitSignalClient.CLOSE_NORMAL, "leave")
        publishWaiters.values.forEach { it.completeExceptionally(LiveKitException("The call ended")) }
        publishWaiters.clear()
        setState(LiveKitConnectionState.DISCONNECTED)
        listener.onDisconnected(reason)
    }

    private suspend fun closePeerConnections() {
        withContext(rtc) {
            publisher?.close()
            subscriber?.close()
            publisher = null
            subscriber = null
        }
    }

    private fun setState(state: LiveKitConnectionState) {
        if (_state.value == state) return
        _state.value = state
        listener.onConnectionStateChanged(state)
    }

    // ---- signalling ----

    private suspend fun handleResponse(response: SignalResponse) {
        if (closed) return
        if (response !is SignalResponse.Trickle) trace("received ${response.toTrace()}")
        // Descriptions and candidates are for connections that may still be set up.
        if (response is SignalResponse.Offer || response is SignalResponse.Answer || response is SignalResponse.Trickle) {
            sessionReady.await()
        }
        when (response) {
            is SignalResponse.Offer -> runCatching { answerServerOffer(response.description) }
                .onFailure { log("Failed to answer the SFU offer", it); startReconnect() }
            is SignalResponse.Answer -> runCatching { applyServerAnswer(response.description) }
                .onFailure { log("Failed to apply the SFU answer", it); startReconnect() }
            is SignalResponse.Trickle -> {
                val candidate = decodeIceCandidate(response.candidateJson) ?: return
                val connection = if (response.target == LiveKitSignalTarget.SUBSCRIBER) subscriber else publisher
                withContext(rtc) { connection?.addIceCandidate(candidate) }
            }
            is SignalResponse.Participants -> onParticipants(response.participants)
            is SignalResponse.TrackPublished -> publishWaiters.remove(response.cid)?.complete(
                response.track ?: TrackInfo(type = LiveKitTrackType.AUDIO),
            )
            is SignalResponse.TrackUnpublished -> {
                published.remove(response.trackSid)
                listener.onLocalTrackUnpublished(response.trackSid)
            }
            is SignalResponse.Mute -> {
                published[response.trackSid]?.let { entry -> withContext(rtc) { entry.track.setEnabled(!response.muted) } }
                listener.onLocalTrackMuted(response.trackSid, response.muted)
            }
            is SignalResponse.Speakers -> listener.onSpeakersChanged(response.speakers)
            is SignalResponse.StreamState -> response.updates.forEach {
                listener.onTrackPaused(it.participantSid, it.trackSid, it.paused)
            }
            is SignalResponse.RefreshToken -> token = response.token
            is SignalResponse.Pong -> lastPongTimestamp = response.timestamp
            is SignalResponse.PongResponse -> {
                lastPongTimestamp = response.lastPingTimestamp
                lastRtt = (response.timestamp - response.lastPingTimestamp).coerceAtLeast(0)
            }
            is SignalResponse.Leave -> onServerLeave(response)
            is SignalResponse.RequestResult -> if (response.reason != 0) {
                val message = "The SFU rejected a request: ${response.reason} ${response.message}"
                log(message, null)
                // A track the server did not accept is answered here, not with track_published.
                if (response.addTrackCid.isNotEmpty()) {
                    publishWaiters.remove(response.addTrackCid)?.completeExceptionally(LiveKitException(message))
                }
            }
            is SignalResponse.SubscriptionResult -> if (response.error != 0) {
                log("Subscription of ${response.trackSid} failed with ${response.error}", null)
            }
            is SignalResponse.Room, is SignalResponse.ConnectionQuality, is SignalResponse.SubscriptionPermission,
            is SignalResponse.Unknown,
            -> Unit
            // The first message of a connection is returned from connect(); a repeat has no meaning.
            is SignalResponse.Joined, is SignalResponse.Reconnected -> Unit
        }
    }

    /**
     * An update lists the participants whose info changed. Our own entry only carries the mute
     * flags the server sees; the others go to the session as a delta of the participant list.
     */
    private suspend fun onParticipants(participants: List<ParticipantInfo>) {
        for (info in participants) reportParticipantIdentity(info.sid, info.identity)
        val local = participants.firstOrNull { it.sid == participantSid || it.identity == localIdentity }
        if (local != null) listener.onLocalParticipantChanged(local)
        val others = participants.filter { it !== local }
        if (others.isNotEmpty()) listener.onParticipantsChanged(others)
    }

    private fun onDataPacket(bytes: ByteArray) {
        // Active speaker updates of servers that send them as data packets.
        val speakers = runCatching { decodeSpeakerUpdatePacket(bytes) }.getOrNull() ?: return
        scope.launch { if (!closed) listener.onSpeakersChanged(speakers) }
    }

    private suspend fun onRemoteTrack(track: RtcTrack, streamIds: List<String>) {
        if (closed) return
        // The server labels a subscribed track `<participant sid>|<track sid>`.
        val stream = streamIds.firstOrNull().orEmpty()
        val packed = stream.split('|', limit = 2)
        val trackSid = packed.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: track.id
        remoteTracks[trackSid] = track
        listener.onRemoteTrackAdded(packed.first(), trackSid, track)
    }

    /**
     * The identity a participant is known by.
     *
     * The media backend names a participant after its Matrix identity, and the
     * media keys are named the same way, so the media layer needs both.
     */
    private suspend fun reportParticipantIdentity(participantSid: String, identity: String) {
        if (identity.isEmpty()) return
        if (participantIdentities.put(participantSid, identity) == identity) return
        withContext(rtc) { subscriber?.setParticipantIdentity(participantSid, identity) }
    }

    /**
     * The media keys of the call.
     *
     * The keys arrive over the course of the call: a member that joins publishes
     * its key later, and a member that leaves makes the keys rotate. Every change
     * is handed to the connections, so the media is encrypted with the current key.
     */
    suspend fun setMediaKeys(keys: RtcMediaKeyState?) {
        mediaKeys = keys
        applyMediaKeys()
    }

    /** Hands the keys of the call and the identity we are known by to the connections. */
    private suspend fun applyMediaKeys() {
        // Without the identity of the session the media layer cannot seal the frames.
        if (localIdentity.isEmpty()) return
        val source = RtcCallMediaKeys(localIdentity, mediaKeys)
        withContext(rtc) {
            subscriber?.setMediaKeys(source)
            publisher?.setMediaKeys(source)
        }
    }

    private fun onPeerConnectionState(primary: Boolean, state: RtcConnectionState) {
        trace("${if (primary) "primary" else "secondary"} connection $state")
        if (closed) return
        when (state) {
            RtcConnectionState.CONNECTED -> if (primary) setState(LiveKitConnectionState.CONNECTED)
            RtcConnectionState.DISCONNECTED, RtcConnectionState.FAILED -> startReconnect()
            else -> Unit
        }
    }

    private fun onSignalClosed(closure: SignalClosure) {
        log("Signalling connection closed (${closure.code}: ${closure.reason})", closure.error)
        startReconnect()
    }

    /** One line per message, short enough to read a whole session. */
    private fun SignalResponse.toTrace(): String = when (this) {
        is SignalResponse.Joined -> "join"
        is SignalResponse.Answer -> "answer for our offer"
        is SignalResponse.Offer -> "offer from the SFU, ${description.sdp.length} bytes"
        is SignalResponse.Participants -> "participants ${participants.map { it.identity }}"
        is SignalResponse.TrackPublished -> "track published: ${track?.sid} (${track?.mimeType})"
        is SignalResponse.TrackUnpublished -> "track $trackSid unpublished by the SFU"
        is SignalResponse.Mute -> "mute $trackSid = $muted by the SFU"
        is SignalResponse.Speakers -> "speakers ${speakers.filter { it.active }.map { it.sid }}"
        is SignalResponse.Leave -> "leave, reason $reason, action $action"
        is SignalResponse.PongResponse -> "pong, rtt ${timestamp - lastPingTimestamp} ms"
        else -> this::class.simpleName.orEmpty().lowercase()
    }

    private suspend fun onServerLeave(leave: SignalResponse.Leave) {
        when (leave.action) {
            LiveKitLeaveAction.RESUME, LiveKitLeaveAction.RECONNECT -> {
                log("The SFU asked to reconnect (${leave.reason})", null)
                // A resume is tried first; the rejoin follows when the server no longer knows us.
                startReconnect()
            }
            else -> disconnect(leave.reason)
        }
    }

    private suspend fun answerServerOffer(offer: SessionDescriptionInfo) {
        val connection = subscriber ?: return
        withContext(rtc) {
            connection.setRemoteDescription(offer.copy(type = "offer"))
            val answer = connection.createAnswer()
            connection.setLocalDescription(answer)
            signal.send(SignalRequest.Answer(answer))
            trace("answered the SFU offer with ${answer.sdp.length} bytes")
        }
    }

    private suspend fun applyServerAnswer(answer: SessionDescriptionInfo) {
        val again = withContext(rtc) {
            publisher?.setRemoteDescription(answer.copy(type = "answer"))
            renegotiateAfterAnswer.also { renegotiateAfterAnswer = false }
        }
        trace("applied the SFU answer${if (again) ", another offer follows" else ""}")
        if (again) renegotiate.trySend(Unit)
    }

    private suspend fun renegotiateDebounced() {
        // Adding a transceiver fires the callback once per change; one offer carries them all.
        delay(RENEGOTIATE_DEBOUNCE_MS)
        while (renegotiate.tryReceive().isSuccess) Unit
        negotiatePublisher().onFailure { log("Publisher negotiation failed", it) }
    }

    private suspend fun negotiatePublisher(iceRestart: Boolean = false): Result<Unit> = runCatching {
        val connection = publisher ?: return@runCatching
        publisherNegotiation.withLock {
            if (closed) return@withLock
            withContext(rtc) {
                // Another offer is still waiting for its answer; run again once it arrived.
                if (connection.signalingState == RtcSignalingState.HAVE_LOCAL_OFFER) {
                    renegotiateAfterAnswer = true
                    return@withContext
                }
                val description = connection.createOffer(iceRestart).copy(id = ++offerCounter)
                connection.setLocalDescription(description)
                check(signal.send(SignalRequest.Offer(description))) { "The signalling connection is closed" }
                trace("sent offer ${description.id}${if (iceRestart) " with ICE restart" else ""}, ${description.sdp.length} bytes")
            }
        }
    }

    // ---- reconnecting ----

    private fun startReconnect() {
        if (closed || reconnectJob?.isActive == true) return
        setState(LiveKitConnectionState.RECONNECTING)
        trace("reconnecting")
        reconnectJob = scope.launch {
            var attempt = 0
            var fullReconnect = false
            try {
                while (isActive && attempt < MAX_RECONNECT_ATTEMPTS) {
                    delay(RECONNECT_DELAYS_MS[attempt])
                    attempt++
                    try {
                        if (fullReconnect) rejoin() else resume()
                        // A resumed session whose media stays silent is as good as lost.
                        if (!awaitMediaConnection()) throw LiveKitException("The media connection did not come back")
                        trace("reconnect attempt $attempt succeeded")
                        return@launch
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (failure: Exception) {
                        log("Reconnect attempt $attempt failed (${if (fullReconnect) "rejoin" else "resume"})", failure)
                        // A session the server no longer knows cannot be resumed at all.
                        if (attempt == 2) fullReconnect = true
                    }
                }
                disconnect(LiveKitDisconnectReason.CONNECTION_TIMEOUT)
            } finally {
                reconnectJob = null
            }
        }
    }

    /** The primary connection reporting CONNECTED, or false when it stays silent for [MEDIA_TIMEOUT_MS]. */
    private suspend fun awaitMediaConnection(): Boolean {
        val primary = (if (subscriberPrimary) subscriber else publisher) ?: return true
        // An ICE restart does not have to pass through another state: an unchanged CONNECTED counts.
        val connected = primary.connectionState.value == RtcConnectionState.CONNECTED ||
            withTimeoutOrNull(MEDIA_TIMEOUT_MS) { primary.connectionState.first { it == RtcConnectionState.CONNECTED } } != null
        if (connected) setState(LiveKitConnectionState.CONNECTED) else trace("the primary connection stayed ${primary.connectionState.value}")
        return connected
    }

    /** Resumes the session: the server keeps the participant and its tracks, the connections restart ICE. */
    private suspend fun resume() {
        val first = signal.connect(serverUrl, token, reconnect = true, participantSid = participantSid)
        val resumed = (first as? SignalResponse.Reconnected)?.reconnect
            ?: throw liveKitFailure("The SFU did not resume the session", first)
        trace("the SFU resumed the session")
        if (resumed.iceServers.isNotEmpty()) iceServers = resumed.iceServers
        withContext(rtc) {
            subscriber?.restartIce()
            publisher?.restartIce()
        }
        val connection = subscriber
        signal.send(
            SignalRequest.SyncState(
                answer = connection?.localDescription,
                offer = connection?.remoteDescription,
                subscription = SignalRequest.Subscription(remoteTracks.keys.toList(), subscribe = true),
                publishedTracks = published.values.mapNotNull { entry -> entry.info?.let { entry.clientTrackId to it } },
                dataChannels = emptyList(),
                disabledTrackSids = emptyList(),
            ),
        )
        trace("sync state sent: ${published.size} published, ${remoteTracks.size} subscribed")
        if (publisher != null) {
            // ICE on the publisher restarts with our next offer.
            renegotiateAfterAnswer = false
            negotiatePublisher(iceRestart = true).onFailure { log("Publisher restart failed", it) }
        }
    }

    private suspend fun pingLoop() {
        if (pingIntervalMs <= 0L) return
        while (scope.isActive && !closed) {
            delay(pingIntervalMs)
            if (closed) return
            val sentAt = System.currentTimeMillis()
            lastPongTimestamp = 0
            if (!signal.send(SignalRequest.PingRequest(sentAt, lastRtt))) return
            delay(pingTimeoutMs)
            if (lastPongTimestamp < sentAt) {
                log("Signalling ping timed out", null)
                signal.close(LiveKitSignalClient.CLOSE_PING_TIMEOUT, "ping timeout")
                return
            }
        }
    }

    // ---- media ----

    private suspend fun ensurePublisher(): RtcPeerConnection {
        publisher?.let { return it }
        val connection = withContext(rtc) { createPublisher().also { publisher = it } }
        // The publisher was made after the keys arrived; it needs them too.
        applyMediaKeys()
        return connection
    }

    /** Publishes [track] and returns once the server confirmed it. */
    suspend fun publishTrack(
        track: RtcTrack,
        source: Int,
        name: String,
        width: Int = 0,
        height: Int = 0,
        encodings: List<RtcEncoding> = emptyList(),
    ): LocalPublishedTrack {
        val entry = LocalPublishedTrack(track, source, name, width, height, encodings)
        publish(entry).getOrThrow()
        return entry
    }

    private suspend fun publish(entry: LocalPublishedTrack): Result<LocalPublishedTrack> = runCatching {
        if (closed) throw LiveKitException("The call has ended")
        val connection = ensurePublisher()
        val waiter = CompletableDeferred<TrackInfo>()
        publishWaiters[entry.clientTrackId] = waiter
        try {
            withContext(rtc) { connection.addTrack(entry.track, listOf(participantSid), entry.encodings) }
            check(
                signal.send(
                    SignalRequest.AddTrack(
                        cid = entry.clientTrackId,
                        name = entry.name,
                        type = entry.type,
                        source = entry.source,
                        width = entry.width,
                        height = entry.height,
                        layers = layersOf(entry),
                    ),
                ),
            ) { "The signalling connection is closed" }
            val info = withTimeoutOrNull(PUBLISH_TIMEOUT_MS) { waiter.await() }
                ?: throw LiveKitException("The SFU did not confirm the track")
            entry.info = info
            published[info.sid] = entry
            entry
        } catch (failure: Throwable) {
            publishWaiters.remove(entry.clientTrackId)
            withContext(rtc) { runCatching { connection.removeTrack(entry.track) } }
            throw failure
        }
    }

    /** One layer per simulcast encoding, as the server expects for a simulcast track. */
    private fun layersOf(entry: LocalPublishedTrack): List<VideoLayerInfo> {
        if (entry.width <= 0 || entry.height <= 0 || entry.encodings.isEmpty()) return emptyList()
        return entry.encodings.mapIndexed { index, encoding ->
            val scale = encoding.scaleResolutionDownBy ?: 1.0
            VideoLayerInfo(
                quality = index,
                width = (entry.width / scale).toInt(),
                height = (entry.height / scale).toInt(),
                bitrate = encoding.maxBitrateBps ?: 0,
            )
        }
    }

    /** Mutes a published track: silence on the wire and the mute flag for every subscriber. */
    suspend fun setMuted(entry: LocalPublishedTrack, muted: Boolean) {
        val sid = entry.trackSid ?: return
        withContext(rtc) { entry.track.setEnabled(!muted) }
        signal.send(SignalRequest.Mute(sid, muted))
    }

    suspend fun unpublish(entry: LocalPublishedTrack) {
        published.remove(entry.trackSid)
        withContext(rtc) { publisher?.removeTrack(entry.track) }
        renegotiate.trySend(Unit)
    }
}
