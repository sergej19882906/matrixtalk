package com.matrix.messenger.call.livekit

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * The protobuf codec and the LiveKit messages against hand-written wire bytes (see
 * protobuf.dev/programming-guides/encoding and livekit_rtc.proto / livekit_models.proto).
 */
class LiveKitProtobufTest {
    /** Hex bytes with quoted ASCII in between: `wire("0A 02 'RM'")`. */
    private fun wire(text: String): ByteArray {
        val out = ArrayList<Byte>()
        for (token in text.trim().split(' ')) {
            when {
                token.startsWith("'") -> token.trim('\'').toByteArray(Charsets.US_ASCII).forEach { out += it }
                token.isNotEmpty() -> out += token.toInt(16).toByte()
            }
        }
        return out.toByteArray()
    }

    // An independent reader, so the tests do not trust the one they check: every value comes
    // back as a Long (varint) or as its raw bytes (length-delimited).

    private fun parse(bytes: ByteArray): List<Pair<Int, Any>> {
        val fields = ArrayList<Pair<Int, Any>>()
        var position = 0
        fun varint(): Long {
            var result = 0L
            var shift = 0
            while (true) {
                val byte = bytes[position++].toInt() and 0xFF
                result = result or ((byte and 0x7F).toLong() shl shift)
                if (byte and 0x80 == 0) return result
                shift += 7
            }
        }

        while (position < bytes.size) {
            val tag = varint()
            val value: Any = when ((tag and 7).toInt()) {
                0 -> varint()
                2 -> {
                    val length = varint().toInt()
                    bytes.copyOfRange(position, position + length).also { position += length }
                }
                5 -> bytes.copyOfRange(position, position + 4).also { position += 4 }
                1 -> bytes.copyOfRange(position, position + 8).also { position += 8 }
                else -> error("Unexpected wire type in test data")
            }
            fields += (tag ushr 3).toInt() to value
        }
        return fields
    }

    private fun List<Pair<Int, Any>>.all(field: Int) = filter { it.first == field }.map { it.second }
    private fun List<Pair<Int, Any>>.long(field: Int) = all(field).single() as Long
    private fun List<Pair<Int, Any>>.text(field: Int) = String(all(field).single() as ByteArray, Charsets.UTF_8)
    private fun List<Pair<Int, Any>>.texts(field: Int) = all(field).map { String(it as ByteArray, Charsets.UTF_8) }
    private fun List<Pair<Int, Any>>.message(field: Int) = parse(all(field).single() as ByteArray)
    private fun List<Pair<Int, Any>>.messages(field: Int) = all(field).map { parse(it as ByteArray) }

    // ---- codec ----

    @Test
    fun varintsTakeAsManyBytesAsTheirMagnitudeNeeds() {
        val lengths = listOf(0L to 1, 1L to 1, 127L to 1, 128L to 2, 300L to 2, 1500L to 2, 16383L to 2, 16384L to 3, 1L shl 32 to 5)
        for ((value, length) in lengths) {
            val bytes = ProtoWriter().also { it.writeVarintField(3, value) }.toByteArray()
            assertEquals(length + 1, bytes.size, "value $value")
            val reader = ProtoReader(bytes)
            assertEquals(3, reader.nextField())
            assertEquals(ProtoReader.WIRE_VARINT, reader.wireType)
            assertEquals(value, reader.readVarint())
            assertTrue(reader.exhausted)
        }
        // The classic example from the protobuf documentation.
        assertContentEquals(wire("08 96 01"), ProtoWriter().also { it.writeVarintField(1, 150) }.toByteArray())
    }

    @Test
    fun negativeNumbersAreTenBytesWide() {
        // A negative int32 is sign-extended to 64 bits on the wire.
        val negativeOne = ProtoWriter().also { it.writeVarint(-1L) }.toByteArray()
        assertContentEquals(wire("FF FF FF FF FF FF FF FF FF 01"), negativeOne)
        val minimum = ProtoWriter().also { it.writeVarint(Int.MIN_VALUE.toLong()) }.toByteArray()
        assertEquals(10, minimum.size)
        assertContentEquals(wire("80 80 80 80 F8 FF FF FF FF 01"), minimum)
        assertEquals(Int.MIN_VALUE.toLong(), ProtoReader(minimum).readVarint())
    }

    @Test
    fun fixedAndLengthDelimitedValuesRoundTrip() {
        val bytes = ProtoWriter().apply {
            writeFixed32Field(1, 0x3FC00000)
            writeFixed64Field(2, -1234567890123L)
            writeBytesField(3, byteArrayOf(0, -1, 7))
            writeStringField(4, "привет 😀")
            writeMessageField(5) {
                writeVarintField(1, 7)
                writeStringField(2, "inner")
            }
        }.toByteArray()
        // 1.5f as a fixed32: tag 0x0D, then the bits little-endian.
        assertContentEquals(wire("0D 00 00 C0 3F"), bytes.copyOfRange(0, 5))

        val reader = ProtoReader(bytes)
        assertEquals(1, reader.nextField())
        assertEquals(ProtoReader.WIRE_FIXED32, reader.wireType)
        assertEquals(1.5f, Float.fromBits(reader.readFixed32()))
        assertEquals(2, reader.nextField())
        assertEquals(ProtoReader.WIRE_FIXED64, reader.wireType)
        assertEquals(-1234567890123L, reader.readFixed64())
        assertEquals(3, reader.nextField())
        assertContentEquals(byteArrayOf(0, -1, 7), reader.readBytes())
        assertEquals(4, reader.nextField())
        assertEquals("привет 😀", reader.readString())
        assertEquals(5, reader.nextField())
        val nested = reader.readMessage()
        assertEquals(1, nested.nextField())
        assertEquals(7L, nested.readVarint())
        assertEquals(2, nested.nextField())
        assertEquals("inner", nested.readString())
        assertEquals(-1, nested.nextField())
        assertEquals(-1, reader.nextField())
    }

    @Test
    fun utf8CoversEveryPlane() {
        for (text in listOf("", "ascii", "Ünïcödé — кириллица", "日本語", "emoji 😀🧪")) {
            assertContentEquals(text.toByteArray(Charsets.UTF_8), ProtoReader.encodeUtf8(text), text)
            assertEquals(text, ProtoReader.decodeUtf8(text.toByteArray(Charsets.UTF_8)), text)
        }
    }

    @Test
    fun truncatedInputIsRejected() {
        // A nested message that claims more bytes than there are.
        val reader = ProtoReader(wire("0A 10 01"))
        assertEquals(1, reader.nextField())
        assertFailsWith<IllegalStateException> { reader.readMessage() }
        // A varint that never ends.
        assertFailsWith<IllegalStateException> { ProtoReader(wire("80 80")).readVarint() }
    }

    @Test
    fun unknownFieldsOfEveryWireTypeAreSkipped() {
        // field 1007 varint, 1008 fixed64, 1009 fixed32, 1010 bytes, then field 1 varint = 5
        val bytes = wire("F8 3E 01 81 3F 01 02 03 04 05 06 07 08 8D 3F 09 06 01 02 92 3F 02 CA FE 08 05")
        assertEquals(listOf(1007, 1008, 1009, 1010, 1), parse(bytes).map { it.first })
        val reader = ProtoReader(bytes)
        assertEquals(1007, reader.nextField())
        reader.skip()
        assertEquals(1008, reader.nextField())
        reader.skip()
        assertEquals(1009, reader.nextField())
        reader.skip()
        assertEquals(1010, reader.nextField())
        reader.skip()
        assertEquals(1, reader.nextField())
        assertEquals(5L, reader.readVarint())
    }

    // ---- requests: client -> server ----

    @Test
    fun pingIsAVarintInField14() {
        assertContentEquals(wire("70 DC 0B"), encodeSignalRequest(SignalRequest.Ping(1500)))
    }

    @Test
    fun muteNamesTheTrackAndTheNewState() {
        assertContentEquals(wire("2A 09 0A 05 'TRabc' 10 01"), encodeSignalRequest(SignalRequest.Mute("TRabc", true)))
        // An unmute sends false explicitly; the field is not left out.
        assertContentEquals(wire("2A 09 0A 05 'TRabc' 10 00"), encodeSignalRequest(SignalRequest.Mute("TRabc", false)))
    }

    @Test
    fun leaveIsAnEmptyMessageInField8() {
        assertContentEquals(wire("42 00"), encodeSignalRequest(SignalRequest.Leave))
    }

    @Test
    fun addTrackCarriesTheClientIdAndTheSimulcastLayers() {
        val bytes = encodeSignalRequest(
            SignalRequest.AddTrack(
                cid = "c1",
                name = "camera",
                type = LiveKitTrackType.VIDEO,
                source = LiveKitTrackSource.CAMERA,
                width = 640,
                height = 360,
                layers = listOf(VideoLayerInfo(quality = 0, width = 160, height = 90, bitrate = 150_000)),
            ),
        )
        val request = parse(bytes).also { assertEquals(listOf(4), it.map { pair -> pair.first }) }.message(4)
        assertEquals("c1", request.text(1))
        assertEquals("camera", request.text(2))
        assertEquals(listOf(1L, 640L, 360L), listOf(request.long(3), request.long(4), request.long(5)))
        assertEquals(1L, request.long(8))
        val layer = request.messages(9).single()
        assertEquals(listOf(0L, 160L, 90L, 150_000L), listOf(layer.long(1), layer.long(2), layer.long(3), layer.long(4)))
    }

    @Test
    fun sessionDescriptionsKeepTheirId() {
        val request = parse(encodeSignalRequest(SignalRequest.Offer(SessionDescriptionInfo("offer", "v=0", id = 3))))
        val description = request.single().second.let { parse(it as ByteArray) }
        assertEquals(1, request.single().first)
        assertEquals("offer", description.text(1))
        assertEquals("v=0", description.text(2))
        assertEquals(3L, description.long(3))
    }

    @Test
    fun trickleIsJsonWithItsTarget() {
        val json = """{"candidate":"candidate:1 1 udp 1 1.2.3.4 5 typ host","sdpMLineIndex":1,"sdpMid":"1"}"""
        val trickle = parse(encodeSignalRequest(SignalRequest.Trickle(json, LiveKitSignalTarget.SUBSCRIBER)))
            .also { assertEquals(3, it.single().first) }
            .message(3)
        assertEquals(json, trickle.text(1))
        assertEquals(1L, trickle.long(2))
    }

    @Test
    fun subscriptionListsEveryTrackSidOnce() {
        val subscription = parse(encodeSignalRequest(SignalRequest.Subscription(listOf("TRA", "TRB"), subscribe = false)))
            .also { assertEquals(6, it.single().first) }
            .message(6)
        assertEquals(listOf("TRA", "TRB"), subscription.texts(1))
        assertEquals(0L, subscription.long(2))
    }

    @Test
    fun syncStateReplaysTheSubscriberDescriptionsAndThePublishedTracks() {
        val published = TrackInfo(sid = "TRX", type = LiveKitTrackType.AUDIO, name = "microphone", source = LiveKitTrackSource.MICROPHONE)
        val bytes = encodeSignalRequest(
            SignalRequest.SyncState(
                answer = SessionDescriptionInfo("answer", "a"),
                offer = SessionDescriptionInfo("offer", "o", id = 2),
                subscription = SignalRequest.Subscription(listOf("TRY"), subscribe = true),
                publishedTracks = listOf("c9" to published),
                dataChannels = emptyList(),
                disabledTrackSids = emptyList(),
            ),
        )
        val state = parse(bytes).also { assertEquals(12, it.single().first) }.message(12)
        assertEquals("a", state.message(1).text(2))
        assertEquals(listOf("TRY"), state.message(2).texts(1))
        val track = state.messages(3).single()
        assertEquals("c9", track.text(1))
        val info = track.message(2)
        assertEquals("TRX", info.text(1))
        assertEquals(2L, info.long(9))
        assertEquals("o", state.message(5).text(2))
        assertEquals(2L, state.message(5).long(3))
    }

    @Test
    fun pingRequestCarriesTheTimestampAndTheLastRtt() {
        val ping = parse(encodeSignalRequest(SignalRequest.PingRequest(5000, 42))).also { assertEquals(16, it.single().first) }.message(16)
        assertEquals(5000L, ping.long(1))
        assertEquals(42L, ping.long(2))
        // Without an RTT only the timestamp is sent.
        assertContentEquals(wire("82 01 02 08 10"), encodeSignalRequest(SignalRequest.PingRequest(16)))
    }

    // ---- responses: server -> client ----

    @Test
    fun joinResponseIsReadWithRoomParticipantIceAndPingSettings() {
        val join = wire(
            "0A 08 0A 02 'RM' 12 02 'rm' " +                       // room { sid, name }
                "12 0D 0A 02 'PA' 12 05 'u:dev' 18 02 " +           // participant { sid, identity, state ACTIVE }
                "1A 1A 0A 02 'PB' 12 01 'b' 18 02 " +               // other participant { sid, identity, state }
                "22 0F 0A 03 'TR1' 10 01 20 01 28 80 05 30 E8 02 " + // its track: video, muted, 640x360
                "2A 16 0A 0A 'stun:a:b:1' 12 02 'us' 1A 04 'turn' " + // ice server { urls, username, credential }
                "30 01 " +                                           // subscriber_primary
                "50 0A 58 05 " +                                     // ping timeout 10 s, interval 5 s
                "78 01",                                             // fast_publish
        )
        // The fixture says what it claims: room, participant, another participant, ICE, three
        // scalars and fast_publish.
        assertEquals(listOf(1, 2, 3, 5, 6, 10, 11, 15), parse(join).map { it.first })
        val joined = assertIs<SignalResponse.Joined>(decodeSignalResponse(wire("0A") + byteArrayOf(join.size.toByte()) + join))
        val info = joined.join
        assertEquals("RM", info.roomSid)
        assertEquals("rm", info.roomName)
        assertEquals("PA", info.participant.sid)
        assertEquals("u:dev", info.participant.identity)
        assertEquals(2, info.participant.state)
        assertEquals(1, info.otherParticipants.size)
        val other = info.otherParticipants.single()
        assertEquals("PB", other.sid)
        val track = other.tracks.single()
        assertEquals("TR1", track.sid)
        assertTrue(track.isVideo)
        assertTrue(track.muted)
        assertEquals(640, track.width)
        assertEquals(360, track.height)
        val ice = info.iceServers.single()
        assertEquals(listOf("stun:a:b:1"), ice.urls)
        assertEquals("us", ice.username)
        assertEquals("turn", ice.credential)
        assertTrue(info.subscriberPrimary)
        assertEquals(10, info.pingTimeoutSeconds)
        assertEquals(5, info.pingIntervalSeconds)
        assertTrue(info.fastPublish)
    }

    @Test
    fun aMessageWithUnknownFieldsStillDecodes() {
        // A field this client does not read before the room (1007, varint), a subscriber_primary
        // of false that the last value overrides, and an unknown wrapper (field 100) around.
        val join = wire("F8 3E 01 30 00 0A 08 0A 02 'RM' 12 02 'rm' 30 01")
        val response = decodeSignalResponse(wire("A2 06 00 0A") + byteArrayOf(join.size.toByte()) + join)
        val joined = assertIs<SignalResponse.Joined>(response)
        assertEquals("RM", joined.join.roomSid)
        assertTrue(joined.join.subscriberPrimary)
    }

    @Test
    fun trackPublishedAnswersAnAddTrackRequest() {
        val response = decodeSignalResponse(wire("32 0C 0A 02 'c1' 12 06 0A 02 'T1' 48 02"))
        val published = assertIs<SignalResponse.TrackPublished>(response)
        assertEquals("c1", published.cid)
        assertEquals("T1", published.track?.sid)
        assertEquals(LiveKitTrackSource.MICROPHONE, published.track?.source)
    }

    @Test
    fun leaveNamesTheReasonAndWhatToDoNext() {
        val leave = assertIs<SignalResponse.Leave>(decodeSignalResponse(wire("42 06 08 01 10 04 18 01")))
        assertTrue(leave.canReconnect)
        assertEquals(LiveKitDisconnectReason.PARTICIPANT_REMOVED, leave.reason)
        assertEquals(LiveKitLeaveAction.RESUME, leave.action)
    }

    @Test
    fun aRejectedRequestNamesTheTrackItWasAbout() {
        val response = decodeSignalResponse(wire("B2 01 12 08 07 10 02 1A 04 'nope' 2A 06 0A 04 'cid1'"))
        val result = assertIs<SignalResponse.RequestResult>(response)
        assertEquals(7L, result.requestId)
        assertEquals(2, result.reason)
        assertEquals("nope", result.message)
        assertEquals("cid1", result.addTrackCid)
    }

    @Test
    fun aFramePrefixedWithAZeroByteIsRead() {
        val leave = assertIs<SignalResponse.Leave>(decodeSignalResponse(byteArrayOf(0) + wire("42 06 08 00 10 01 18 00")))
        assertEquals(LiveKitDisconnectReason.CLIENT_INITIATED, leave.reason)
        assertEquals(LiveKitLeaveAction.DISCONNECT, leave.action)
    }

    @Test
    fun trickleResponsesAndSpeakerDeltasAreDecoded() {
        val json = """{"candidate":"candidate:1","sdpMLineIndex":0,"sdpMid":"0"}""".toByteArray()
        val trickle = assertIs<SignalResponse.Trickle>(
            decodeSignalResponse(byteArrayOf(0x22, (json.size + 4).toByte(), 0x0A, json.size.toByte()) + json + byteArrayOf(0x10, 0x01)),
        )
        assertEquals("""{"candidate":"candidate:1","sdpMLineIndex":0,"sdpMid":"0"}""", trickle.candidateJson)
        assertEquals(LiveKitSignalTarget.SUBSCRIBER, trickle.target)

        val speakers = assertIs<SignalResponse.Speakers>(decodeSignalResponse(wire("52 0D 0A 0B 0A 02 'PA' 15 00 00 80 3F 18 01")))
        val speaker = speakers.speakers.single()
        assertEquals("PA", speaker.sid)
        assertEquals(1f, speaker.level)
        assertTrue(speaker.active)
    }

    @Test
    fun aSpeakerPacketOverTheDataChannelIsRead() {
        val speaker = decodeSpeakerUpdatePacket(wire("1A 08 0A 06 0A 02 'PB' 18 00"))?.single() ?: error("no speakers")
        assertEquals("PB", speaker.sid)
        assertEquals(false, speaker.active)
        assertNull(decodeSpeakerUpdatePacket(wire("08 01")))
    }

    @Test
    fun anUnknownResponseIsReportedWithItsFieldNumber() {
        val unknown = assertIs<SignalResponse.Unknown>(decodeSignalResponse(wire("F0 3E 05")))
        assertEquals(1006, unknown.field)
    }

    // ---- ice candidates and the signal url ----

    @Test
    fun iceCandidatesRoundTripAsTheJsonTheServerExpects() {
        val candidate = IceCandidateJson("candidate:1 1 udp 1 1.2.3.4 5 typ host", sdpMLineIndex = 1, sdpMid = "1")
        assertEquals(
            """{"candidate":"candidate:1 1 udp 1 1.2.3.4 5 typ host","sdpMLineIndex":1,"sdpMid":"1"}""",
            encodeIceCandidate(candidate),
        )
        assertEquals(candidate, decodeIceCandidate(encodeIceCandidate(candidate)))
        // A candidate without a mid is the end-of-candidates notice.
        assertEquals(IceCandidateJson("", 0, null), decodeIceCandidate("""{"candidate":"","sdpMLineIndex":0}"""))
        assertNull(decodeIceCandidate("not json"))
    }

    @Test
    fun theSignalUrlUpgradesTheSchemeAndKeepsThePath() {
        val info = LiveKitClientInfo(sdk = "android", version = "1.52.0", os = "android", osVersion = "15", deviceModel = "Google Pixel", network = "")
        val client = "&sdk=android&version=1.52.0&os=android&os_version=15&device_model=Google+Pixel&network="
        assertEquals(
            "ws://127.0.0.1:7880/rtc?protocol=13&auto_subscribe=1&adaptive_stream=0$client",
            buildSignalUrl("http://127.0.0.1:7880", "t0k", reconnect = false, participantSid = null, tokenInQuery = false, clientInfo = info),
        )
        assertEquals(
            "wss://sfu.example.net/prefix/rtc?access_token=t0k&protocol=13&reconnect=1&sid=PA_x&auto_subscribe=1&adaptive_stream=0$client",
            buildSignalUrl(
                "https://sfu.example.net/prefix/rtc?access_token=old",
                "t0k",
                reconnect = true,
                participantSid = "PA_x",
                tokenInQuery = true,
                clientInfo = info,
            ),
        )
    }
}
