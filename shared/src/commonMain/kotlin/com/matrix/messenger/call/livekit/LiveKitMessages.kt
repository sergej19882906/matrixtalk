package com.matrix.messenger.call.livekit

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * LiveKit signalling messages (livekit_rtc.proto / livekit_models.proto), limited to what a
 * call needs. Only the fields that are read or written are modelled; everything else is
 * skipped by [ProtoReader], so a newer server does not break decoding.
 */

internal object LiveKitTrackType {
    const val AUDIO = 0
    const val VIDEO = 1
}

internal object LiveKitTrackSource {
    const val UNKNOWN = 0
    const val CAMERA = 1
    const val MICROPHONE = 2
    const val SCREEN_SHARE = 3
    const val SCREEN_SHARE_AUDIO = 4
}

internal object LiveKitSignalTarget {
    const val PUBLISHER = 0
    const val SUBSCRIBER = 1
}

internal object LiveKitDisconnectReason {
    const val CLIENT_INITIATED = 1
    const val DUPLICATE_IDENTITY = 2
    const val PARTICIPANT_REMOVED = 4
    const val ROOM_DELETED = 5
    const val STATE_MISMATCH = 6
    const val JOIN_FAILURE = 7
    const val ROOM_CLOSED = 10
    const val CONNECTION_TIMEOUT = 14
}

internal object LiveKitLeaveAction {
    const val DISCONNECT = 0
    const val RESUME = 1
    const val RECONNECT = 2
}

internal data class VideoLayerInfo(val quality: Int, val width: Int, val height: Int, val bitrate: Int)

internal data class TrackInfo(
    val sid: String = "",
    val type: Int = LiveKitTrackType.AUDIO,
    val name: String = "",
    val muted: Boolean = false,
    val source: Int = LiveKitTrackSource.UNKNOWN,
    val width: Int = 0,
    val height: Int = 0,
    val mimeType: String = "",
    val stream: String = "",
    val layers: List<VideoLayerInfo> = emptyList(),
) {
    val isVideo: Boolean get() = type == LiveKitTrackType.VIDEO
}

internal data class ParticipantPermission(
    val canSubscribe: Boolean = false,
    val canPublish: Boolean = false,
    val canPublishData: Boolean = false,
)

internal data class ParticipantInfo(
    val sid: String = "",
    val identity: String = "",
    /** JOINING = 0, JOINED = 1, ACTIVE = 2, DISCONNECTED = 3. */
    val state: Int = 0,
    val tracks: List<TrackInfo> = emptyList(),
    val metadata: String = "",
    val name: String = "",
    val isPublisher: Boolean = false,
    val permission: ParticipantPermission = ParticipantPermission(),
)

internal data class IceServerInfo(val urls: List<String> = emptyList(), val username: String = "", val credential: String = "")

internal data class ServerInfo(val version: String = "", val region: String = "", val protocol: Int = 0)

internal data class VideoCodecInfo(val mime: String = "", val fmtp: String = "")

internal data class JoinResponse(
    val roomSid: String = "",
    val roomName: String = "",
    val participant: ParticipantInfo = ParticipantInfo(),
    val otherParticipants: List<ParticipantInfo> = emptyList(),
    val iceServers: List<IceServerInfo> = emptyList(),
    val subscriberPrimary: Boolean = false,
    val fastPublish: Boolean = false,
    val pingTimeoutSeconds: Int = 0,
    val pingIntervalSeconds: Int = 0,
    val serverVersion: String = "",
    val serverInfo: ServerInfo = ServerInfo(),
    val forceRelay: Boolean = false,
    val resumeDisabled: Boolean = false,
    val enabledPublishCodecs: List<VideoCodecInfo> = emptyList(),
)

internal data class ReconnectResponse(
    val iceServers: List<IceServerInfo> = emptyList(),
    val serverInfo: ServerInfo = ServerInfo(),
    val forceRelay: Boolean = false,
)

internal data class SessionDescriptionInfo(val type: String, val sdp: String, val id: Long = 0)

internal data class SpeakerInfo(val sid: String, val level: Float, val active: Boolean)

internal data class ConnectionQualityInfo(val participantSid: String, val quality: Int)

internal data class StreamStateInfo(val participantSid: String, val trackSid: String, val paused: Boolean)

/** One message of the server -> client direction. */
internal sealed interface SignalResponse {
    data class Joined(val join: JoinResponse) : SignalResponse
    data class Answer(val description: SessionDescriptionInfo) : SignalResponse
    data class Offer(val description: SessionDescriptionInfo) : SignalResponse
    data class Trickle(val candidateJson: String, val target: Int) : SignalResponse
    data class Participants(val participants: List<ParticipantInfo>) : SignalResponse
    data class TrackPublished(val cid: String, val track: TrackInfo?) : SignalResponse
    data class TrackUnpublished(val trackSid: String) : SignalResponse
    data class Mute(val trackSid: String, val muted: Boolean) : SignalResponse
    data class Speakers(val speakers: List<SpeakerInfo>) : SignalResponse
    data class Room(val sid: String, val name: String, val metadata: String, val numParticipants: Int) : SignalResponse
    data class ConnectionQuality(val updates: List<ConnectionQualityInfo>) : SignalResponse
    data class StreamState(val updates: List<StreamStateInfo>) : SignalResponse
    data class SubscriptionPermission(val participantSid: String, val trackSid: String, val allowed: Boolean) : SignalResponse
    data class SubscriptionResult(val trackSid: String, val error: Int) : SignalResponse
    data class RefreshToken(val token: String) : SignalResponse
    data class Leave(val reason: Int, val action: Int, val canReconnect: Boolean) : SignalResponse
    data class Pong(val timestamp: Long) : SignalResponse
    data class Reconnected(val reconnect: ReconnectResponse) : SignalResponse
    data class PongResponse(val lastPingTimestamp: Long, val timestamp: Long) : SignalResponse

    /** The outcome of an asynchronous request; [addTrackCid] is set when it answered an `add_track`. */
    data class RequestResult(val requestId: Long, val reason: Int, val message: String, val addTrackCid: String = "") :
        SignalResponse

    /** A field this client does not read. */
    data class Unknown(val field: Int) : SignalResponse
}

/** One message of the client -> server direction. */
internal sealed interface SignalRequest {
    data class Offer(val description: SessionDescriptionInfo) : SignalRequest
    data class Answer(val description: SessionDescriptionInfo) : SignalRequest
    data class Trickle(val candidateJson: String, val target: Int) : SignalRequest
    data class AddTrack(
        val cid: String,
        val name: String,
        val type: Int,
        val source: Int,
        val width: Int = 0,
        val height: Int = 0,
        val muted: Boolean = false,
        val layers: List<VideoLayerInfo> = emptyList(),
        val stream: String = "",
    ) : SignalRequest
    data class Mute(val trackSid: String, val muted: Boolean) : SignalRequest
    data class Subscription(val trackSids: List<String>, val subscribe: Boolean) : SignalRequest
    data class TrackSetting(val trackSids: List<String>, val disabled: Boolean, val width: Int, val height: Int) : SignalRequest
    data object Leave : SignalRequest
    data class SyncState(
        val answer: SessionDescriptionInfo?,
        val offer: SessionDescriptionInfo?,
        val subscription: Subscription?,
        val publishedTracks: List<Pair<String, TrackInfo>>,
        val dataChannels: List<Triple<String, Long, Int>>,
        val disabledTrackSids: List<String>,
    ) : SignalRequest
    data class Ping(val timestamp: Long) : SignalRequest
    data class PingRequest(val timestamp: Long, val rtt: Long = 0) : SignalRequest
}

/** Wire form of an ICE candidate in [SignalRequest.Trickle] / [SignalResponse.Trickle]. */
@Serializable
internal data class IceCandidateJson(val candidate: String, val sdpMLineIndex: Int = 0, val sdpMid: String? = null)

private val trickleJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    encodeDefaults = false
    explicitNulls = false
}

internal fun encodeIceCandidate(candidate: IceCandidateJson): String = trickleJson.encodeToString(IceCandidateJson.serializer(), candidate)

internal fun decodeIceCandidate(json: String): IceCandidateJson? =
    runCatching { trickleJson.decodeFromString(IceCandidateJson.serializer(), json) }.getOrNull()

// ---- reading: one pass over a message collects its fields, the decoders pick what they know ----

/**
 * The fields of one protobuf message in wire order. Varints and fixed64 values are Longs,
 * fixed32 values Ints, and every length-delimited payload its bytes, so a field can be read
 * as often as it is needed and one that arrives with another type than expected cannot
 * corrupt the ones after it.
 */
private class Fields(private val entries: List<Pair<Int, Any>>) {
    private fun last(field: Int): Any? = entries.lastOrNull { it.first == field }?.second
    private fun payloadBytes(field: Int): ByteArray? = last(field) as? ByteArray
    private fun payloads(field: Int): List<ByteArray> = entries.filter { it.first == field }.map { it.second as ByteArray }

    fun long(field: Int): Long? = last(field) as? Long
    fun int(field: Int): Int = long(field)?.toInt() ?: 0
    fun bool(field: Int): Boolean = long(field)?.let { it != 0L } ?: false
    fun float(field: Int): Float = (last(field) as? Int)?.let(Float::fromBits) ?: 0f
    fun string(field: Int): String = payloadBytes(field)?.let(ProtoReader::decodeUtf8) ?: ""
    fun strings(field: Int): List<String> = payloads(field).map(ProtoReader::decodeUtf8)

    /** The nested message [field] read with [decode], or null when it is absent. */
    fun <T> message(field: Int, decode: (Fields) -> T): T? =
        payloadBytes(field)?.let { decode(ProtoReader(it).readFields()) }

    fun <T> messages(field: Int, decode: (Fields) -> T): List<T> = payloads(field).map { decode(ProtoReader(it).readFields()) }
}

private fun ProtoReader.readFields(): Fields {
    val entries = ArrayList<Pair<Int, Any>>()
    while (true) {
        val field = nextField()
        if (field == -1) break
        val value: Any? = when (wireType) {
            ProtoReader.WIRE_VARINT -> readVarint()
            ProtoReader.WIRE_FIXED64 -> readFixed64()
            ProtoReader.WIRE_FIXED32 -> readFixed32()
            ProtoReader.WIRE_LENGTH -> readBytes()
            else -> {
                skip()
                null
            }
        }
        if (value != null) entries += field to value
    }
    return Fields(entries)
}

// ---- decoding: server -> client ----

private fun decodeIceServer(f: Fields) = IceServerInfo(urls = f.strings(1), username = f.string(2), credential = f.string(3))

private fun decodeServerInfo(f: Fields) = ServerInfo(version = f.string(2), region = f.string(4), protocol = f.int(3))

private fun decodeVideoLayer(f: Fields) = VideoLayerInfo(
    quality = f.int(1),
    width = f.int(2),
    height = f.int(3),
    bitrate = f.int(4),
)

private fun decodeTrackInfo(f: Fields) = TrackInfo(
    sid = f.string(1),
    type = f.int(2),
    name = f.string(3),
    muted = f.bool(4),
    width = f.int(5),
    height = f.int(6),
    source = f.int(9),
    mimeType = f.string(11),
    stream = f.string(17),
    layers = f.messages(10, ::decodeVideoLayer),
)

private fun decodePermission(f: Fields) = ParticipantPermission(
    canSubscribe = f.bool(1),
    canPublish = f.bool(2),
    canPublishData = f.bool(3),
)

private fun decodeParticipant(f: Fields) = ParticipantInfo(
    sid = f.string(1),
    identity = f.string(2),
    state = f.int(3),
    tracks = f.messages(4, ::decodeTrackInfo),
    metadata = f.string(5),
    name = f.string(9),
    isPublisher = f.bool(13),
    permission = f.message(11, ::decodePermission) ?: ParticipantPermission(),
)

/** A ClientConfigSetting: 0 = enabled, 1 = disabled. */
private fun Fields.settingEnabled(field: Int): Boolean = long(field)?.let { it == 0L } ?: false

internal fun decodeJoinResponse(reader: ProtoReader): JoinResponse = reader.readFields().let { f ->
    JoinResponse(
        roomSid = f.message(1) { it.string(1) } ?: "",
        roomName = f.message(1) { it.string(2) } ?: "",
        participant = f.message(2, ::decodeParticipant) ?: ParticipantInfo(),
        otherParticipants = f.messages(3, ::decodeParticipant),
        iceServers = f.messages(5, ::decodeIceServer),
        subscriberPrimary = f.bool(6),
        fastPublish = f.bool(15),
        pingTimeoutSeconds = f.int(10),
        pingIntervalSeconds = f.int(11),
        serverVersion = f.string(4),
        serverInfo = f.message(12, ::decodeServerInfo) ?: ServerInfo(),
        forceRelay = f.message(8) { it.settingEnabled(5) } ?: false,
        resumeDisabled = f.message(8) { !it.settingEnabled(3) } ?: false,
        enabledPublishCodecs = f.messages(14) { VideoCodecInfo(it.string(1), it.string(2)) },
    )
}

private fun decodeReconnectResponse(f: Fields) = ReconnectResponse(
    iceServers = f.messages(1, ::decodeIceServer),
    serverInfo = f.message(3, ::decodeServerInfo) ?: ServerInfo(),
    forceRelay = f.message(2) { it.settingEnabled(5) } ?: false,
)

private fun decodeSessionDescription(f: Fields) = SessionDescriptionInfo(
    type = f.string(1),
    sdp = f.string(2),
    id = f.long(3) ?: 0L,
)

private fun decodeSpeaker(f: Fields) = SpeakerInfo(sid = f.string(1), level = f.float(2), active = f.bool(3))

private fun decodeLeave(f: Fields) = SignalResponse.Leave(reason = f.int(2), action = f.int(3), canReconnect = f.bool(1))

internal fun decodeSignalResponse(bytes: ByteArray): SignalResponse {
    // Servers of 2022 and earlier prefixed protobuf frames with a zero byte; a valid
    // message never starts with one because field number 0 does not exist.
    val payload = if (bytes.size > 1 && bytes[0] == 0.toByte()) bytes.copyOfRange(1, bytes.size) else bytes
    val reader = ProtoReader(payload)
    var result: SignalResponse = SignalResponse.Unknown(-1)
    while (true) {
        val field = reader.nextField()
        result = when (field) {
            -1 -> return result
            1 -> SignalResponse.Joined(decodeJoinResponse(reader.readMessage()))
            2 -> SignalResponse.Answer(decodeSessionDescription(reader.readMessage().readFields()))
            3 -> SignalResponse.Offer(decodeSessionDescription(reader.readMessage().readFields()))
            4 -> reader.readMessage().readFields().let { SignalResponse.Trickle(it.string(1), it.int(2)) }
            5 -> reader.readMessage().readFields().let { SignalResponse.Participants(it.messages(1, ::decodeParticipant)) }
            6 -> reader.readMessage().readFields().let { SignalResponse.TrackPublished(it.string(1), it.message(2, ::decodeTrackInfo)) }
            8 -> decodeLeave(reader.readMessage().readFields())
            9 -> reader.readMessage().readFields().let { SignalResponse.Mute(it.string(1), it.bool(2)) }
            10 -> reader.readMessage().readFields().let { SignalResponse.Speakers(it.messages(1, ::decodeSpeaker)) }
            11 -> reader.readMessage().readFields().message(1) { room ->
                SignalResponse.Room(room.string(1), room.string(2), room.string(8), room.int(9))
            } ?: result
            12 -> reader.readMessage().readFields().let { f ->
                SignalResponse.ConnectionQuality(f.messages(1) { ConnectionQualityInfo(it.string(1), it.int(2)) })
            }
            13 -> reader.readMessage().readFields().let { f ->
                // StreamState: PAUSED = 0, ACTIVE = 1.
                SignalResponse.StreamState(f.messages(1) { StreamStateInfo(it.string(1), it.string(2), it.int(3) == 0) })
            }
            15 -> reader.readMessage().readFields().let {
                SignalResponse.SubscriptionPermission(it.string(1), it.string(2), it.bool(3))
            }
            16 -> SignalResponse.RefreshToken(reader.readString())
            17 -> SignalResponse.TrackUnpublished(reader.readMessage().readFields().string(1))
            18 -> SignalResponse.Pong(reader.readVarint())
            19 -> SignalResponse.Reconnected(decodeReconnectResponse(reader.readMessage().readFields()))
            20 -> reader.readMessage().readFields().let { SignalResponse.PongResponse(it.long(1) ?: 0L, it.long(2) ?: 0L) }
            21 -> reader.readMessage().readFields().let { SignalResponse.SubscriptionResult(it.string(1), it.int(2)) }
            22 -> reader.readMessage().readFields().let { f ->
                // The request the answer is about is echoed back; only the track id of it is needed.
                SignalResponse.RequestResult(f.long(1) ?: 0L, f.int(2), f.string(3), f.message(5) { it.string(1) } ?: "")
            }
            else -> {
                reader.skip()
                // A known field wins; the oneof carries a single message anyway.
                if (result is SignalResponse.Unknown) SignalResponse.Unknown(field) else result
            }
        }
    }
}

/** Decodes a data-channel packet far enough to read active speaker updates (deprecated upstream, still sent by older servers). */
internal fun decodeSpeakerUpdatePacket(bytes: ByteArray): List<SpeakerInfo>? =
    ProtoReader(bytes).readFields().message(3) { it.messages(1, ::decodeSpeaker) }

// ---- encoding: client -> server ----

private fun ProtoWriter.writeString(field: Int, value: String) {
    if (value.isNotEmpty()) writeStringField(field, value)
}

private fun ProtoWriter.writeSessionDescription(description: SessionDescriptionInfo) {
    writeString(1, description.type)
    writeStringField(2, description.sdp)
    if (description.id != 0L) writeVarintField(3, description.id)
}

private fun ProtoWriter.writeSubscription(subscription: SignalRequest.Subscription) {
    subscription.trackSids.forEach { writeStringField(1, it) }
    writeBoolField(2, subscription.subscribe)
}

internal fun encodeSignalRequest(request: SignalRequest): ByteArray {
    val writer = ProtoWriter()
    when (request) {
        is SignalRequest.Offer -> writer.writeMessageField(1) { writeSessionDescription(request.description) }
        is SignalRequest.Answer -> writer.writeMessageField(2) { writeSessionDescription(request.description) }
        is SignalRequest.Trickle -> writer.writeMessageField(3) {
            writeStringField(1, request.candidateJson)
            writeVarintField(2, request.target.toLong())
        }
        is SignalRequest.AddTrack -> writer.writeMessageField(4) {
            writeStringField(1, request.cid)
            writeString(2, request.name)
            writeVarintField(3, request.type.toLong())
            if (request.width > 0) writeVarintField(4, request.width.toLong())
            if (request.height > 0) writeVarintField(5, request.height.toLong())
            if (request.muted) writeBoolField(6, true)
            writeVarintField(8, request.source.toLong())
            request.layers.forEach { layer ->
                writeMessageField(9) {
                    writeVarintField(1, layer.quality.toLong())
                    writeVarintField(2, layer.width.toLong())
                    writeVarintField(3, layer.height.toLong())
                    writeVarintField(4, layer.bitrate.toLong())
                }
            }
            writeString(15, request.stream)
        }
        is SignalRequest.Mute -> writer.writeMessageField(5) {
            writeStringField(1, request.trackSid)
            writeBoolField(2, request.muted)
        }
        is SignalRequest.Subscription -> writer.writeMessageField(6) { writeSubscription(request) }
        is SignalRequest.TrackSetting -> writer.writeMessageField(7) {
            request.trackSids.forEach { writeStringField(1, it) }
            if (request.disabled) writeBoolField(3, true)
            if (request.width > 0) writeVarintField(5, request.width.toLong())
            if (request.height > 0) writeVarintField(6, request.height.toLong())
        }
        SignalRequest.Leave -> writer.writeMessageField(8) {}
        is SignalRequest.SyncState -> writer.writeMessageField(12) {
            request.answer?.let { writeMessageField(1) { writeSessionDescription(it) } }
            request.subscription?.let { writeMessageField(2) { writeSubscription(it) } }
            request.publishedTracks.forEach { (cid, track) ->
                writeMessageField(3) {
                    writeStringField(1, cid)
                    writeMessageField(2) {
                        writeStringField(1, track.sid)
                        writeVarintField(2, track.type.toLong())
                        writeString(3, track.name)
                        if (track.muted) writeBoolField(4, true)
                        writeVarintField(9, track.source.toLong())
                    }
                }
            }
            request.dataChannels.forEach { (label, id, target) ->
                writeMessageField(4) {
                    writeStringField(1, label)
                    writeVarintField(2, id)
                    writeVarintField(3, target.toLong())
                }
            }
            request.offer?.let { writeMessageField(5) { writeSessionDescription(it) } }
            request.disabledTrackSids.forEach { writeStringField(6, it) }
        }
        is SignalRequest.Ping -> writer.writeVarintField(14, request.timestamp)
        is SignalRequest.PingRequest -> writer.writeMessageField(16) {
            writeVarintField(1, request.timestamp)
            if (request.rtt != 0L) writeVarintField(2, request.rtt)
        }
    }
    return writer.toByteArray()
}
