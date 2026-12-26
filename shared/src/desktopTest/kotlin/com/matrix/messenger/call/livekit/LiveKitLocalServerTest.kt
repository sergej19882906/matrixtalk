package com.matrix.messenger.call.livekit

import dev.onvoid.webrtc.media.video.VideoTrack
import dev.onvoid.webrtc.media.video.VideoTrackSink
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import org.junit.Assume.assumeTrue
import java.io.File
import java.io.IOException
import java.net.DatagramSocket
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.test.fail

/**
 * The LiveKit client against a real SFU: a `livekit-server` this test starts on loopback and
 * stops afterwards. Two sessions in this process play the callers; the "camera" of one is a
 * track the test paints frames into, so the test needs no camera, microphone or network
 * beyond the machine itself.
 *
 * The test runs only when the binary is given, otherwise it is skipped:
 * `./gradlew :shared:desktopTest -Dmatrixtalk.livekitServer=<path to livekit-server>`
 */
class LiveKitLocalServerTest {
    private companion object {
        const val BINARY_PROPERTY = "matrixtalk.livekitServer"
        const val ROOM = "matrixtalk-test"
        const val TIMEOUT_MS = 25_000L
        const val FRAME_WIDTH = 320
        const val FRAME_HEIGHT = 240
        const val FRAME_INTERVAL_MS = 50L
        const val FRAMES_EXPECTED = 10
    }

    /** One caller: its platform, its session and what the test observed of it. */
    private inner class Client(val identity: String) {
        val platform = DesktopRtcPlatform()

        /** Every signalling socket the session opened, the current one last. */
        val sockets = CopyOnWriteArrayList<SignalSocket>()
        val states = CopyOnWriteArrayList<LiveKitConnectionState>()

        val room = LiveKitRoom(
            scope,
            platform,
            SignalSocketFactory { url, headers, listener ->
                socketsOverHttp.create(url, headers, listener).also { sockets += it }
            },
            log = { message, error -> println("[$identity] $message ${error?.toString() ?: ""}") },
            trace = { step -> println("[$identity] $step") },
        )

        val observation: Job = scope.launch { room.state.collect { states += it } }

        suspend fun join() = room.join("http://127.0.0.1:$port", accessToken(identity, ROOM))

        /** The info of the [source] track that [other] publishes, or null. */
        fun remoteTrack(other: String, source: Int) =
            room.participants.value.firstOrNull { it.identity == other }?.tracks?.firstOrNull { it.source == source }
    }

    /** The camera of a client, replaced by tracks the test paints frames into. */
    private inner class PaintedCamera(private val client: Client) {
        private val tracks = CopyOnWriteArrayList<FrameVideoTrack>()
        private val latest: FrameVideoTrack get() = tracks.last()

        fun install() {
            // A new track each time the camera is switched on: a stopped one is released.
            // The frames keep the test's size whatever resolution the session asks for.
            client.platform.syntheticCamera = { _, _ ->
                client.platform.createFrameVideoTrack(FRAME_WIDTH, FRAME_HEIGHT).also { tracks += it }.track
            }
        }

        fun pump(): Job = scope.launch {
            var frame = 0
            while (isActive) {
                runCatching { latest.pushFrame((frame++ * 9) % 256) }
                delay(FRAME_INTERVAL_MS)
            }
        }
    }

    private val binary = System.getProperty(BINARY_PROPERTY)?.trim()?.takeIf { it.isNotEmpty() }?.let(::File)
    private val socketsOverHttp = OkHttpSignalSocketFactory(OkHttpClient())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val clients = ArrayList<Client>()

    private lateinit var apiKey: String
    private lateinit var apiSecret: String
    private var port = 0
    private var rtcTcpPort = 0
    private var rtcUdpPort = 0
    private var server: Process? = null
    private val serverLog = StringBuilder()

    @BeforeTest
    fun startServer() {
        assumeTrue("Set -D$BINARY_PROPERTY to run the LiveKit integration test", binary != null && binary!!.isFile)
        port = ServerSocket(0).use { it.localPort }
        rtcTcpPort = ServerSocket(0).use { it.localPort }
        rtcUdpPort = DatagramSocket(0).use { it.localPort }
        // A fresh key pair per run; the server insists on a long secret.
        apiKey = "testkey" + randomToken(24)
        apiSecret = randomToken(40)
        startServerProcess()
        assertTrue(await("livekit-server to accept connections") { portIsOpen() }, "livekit-server did not start")
    }

    @AfterTest
    fun stopEverything() {
        if (server == null) return
        runBlocking { clients.forEach { runCatching { it.room.close() } } }
        scope.cancel()
        stopServer()
    }

    @Test
    fun twoCallersExchangeAudioVideoAndSeeEachOther() = runBlocking {
        val alice = client("alice")
        val bob = client("bob")
        alice.join()
        assertTrue(await("alice to connect ${alice.states}") { alice.room.state.value == LiveKitConnectionState.CONNECTED })
        assertEquals("alice", alice.room.localIdentity)
        assertTrue(alice.room.participants.value.isEmpty())

        assertTrue(alice.room.setMicrophoneEnabled(true), "the microphone was not switched on")
        assertTrue(alice.room.isMicrophoneEnabled.value)
        val camera = paintedCamera(alice)
        val frames = camera.pump()
        assertTrue(alice.room.setCameraEnabled(true), "the camera was not switched on")
        assertTrue(alice.room.isCameraEnabled.value)

        bob.join()
        assertTrue(await("bob to connect") { bob.room.state.value == LiveKitConnectionState.CONNECTED })
        val microphone = awaitValue("bob to see alice's microphone") {
            bob.remoteTrack("alice", LiveKitTrackSource.MICROPHONE)
        }
        assertFalse(microphone.isVideo)
        val cameraInfo = awaitValue("bob to see alice's camera") { bob.remoteTrack("alice", LiveKitTrackSource.CAMERA) }
        assertTrue(cameraInfo.isVideo)
        assertEquals(FRAME_WIDTH, cameraInfo.width)
        assertEquals(FRAME_HEIGHT, cameraInfo.height)
        assertTrue(await("alice to see bob") { alice.room.participants.value.any { it.identity == "bob" } })

        val video = awaitValue("bob to receive alice's video stream") { bob.room.remoteTracks.value.firstOrNull { it.isVideo } }
        assertEquals(cameraInfo.sid, video.trackSid)
        awaitValue("bob to receive alice's audio stream") { bob.room.remoteTracks.value.firstOrNull { !it.isVideo } }
        val received = countFrames(video)
        assertTrue(await("video frames to arrive") { received.get() >= FRAMES_EXPECTED }, "no video arrived at bob")

        // Muting reaches the other side as a flag on the track; the stream itself stays.
        alice.room.setMicrophoneEnabled(false)
        alice.room.setCameraEnabled(false)
        assertTrue(await("bob to see both muted") {
            bob.remoteTrack("alice", LiveKitTrackSource.MICROPHONE)?.muted == true &&
                bob.remoteTrack("alice", LiveKitTrackSource.CAMERA)?.muted == true
        })
        alice.room.setMicrophoneEnabled(true)
        alice.room.setCameraEnabled(true)
        assertTrue(await("bob to see both live again") {
            bob.remoteTrack("alice", LiveKitTrackSource.MICROPHONE)?.muted == false &&
                bob.remoteTrack("alice", LiveKitTrackSource.CAMERA)?.muted == false
        })

        // Switching the camera publishes a new track in place of the old one.
        alice.room.setCameraDevice("other camera")
        val replaced = awaitValue("bob to see the republished camera") {
            bob.remoteTrack("alice", LiveKitTrackSource.CAMERA)?.takeIf { it.sid != cameraInfo.sid }
        }
        assertFalse(replaced.muted)
        awaitValue("bob to receive the republished video stream") {
            bob.room.remoteTracks.value.firstOrNull { it.isVideo && it.trackSid == replaced.sid }
        }
        frames.cancel()

        alice.room.close()
        assertEquals(LiveKitDisconnectReason.CLIENT_INITIATED, alice.room.disconnected.value)
        assertFalse(alice.room.isMicrophoneEnabled.value)
        assertTrue(await("bob to see alice leave") { bob.room.participants.value.none { it.identity == "alice" } })
        assertTrue(await("bob to drop alice's streams") { bob.room.remoteTracks.value.isEmpty() })
        bob.room.close()
        assertEquals(LiveKitDisconnectReason.CLIENT_INITIATED, bob.room.disconnected.value)
    }

    @Test
    fun aDroppedSignalConnectionIsResumedWithoutLeavingTheRoom() = runBlocking {
        val alice = client("alice")
        val bob = client("bob")
        alice.join()
        assertTrue(await("alice to connect") { alice.room.state.value == LiveKitConnectionState.CONNECTED })
        assertTrue(alice.room.setMicrophoneEnabled(true))
        bob.join()
        awaitValue("bob to see alice's microphone") { bob.remoteTrack("alice", LiveKitTrackSource.MICROPHONE) }

        // From here on bob must never see alice leave.
        val sawAliceLeave = AtomicBoolean()
        val watch = scope.launch {
            bob.room.participants.collect { list -> if (list.none { it.identity == "alice" }) sawAliceLeave.set(true) }
        }
        val sid = alice.room.localParticipantSid

        // The connection ends with a close frame the server does not count as leaving.
        alice.sockets.last().close(LiveKitSignalClient.CLOSE_SIGNAL_FAILURE, "test drop")
        assertTrue(await("alice to notice the dropped connection") { LiveKitConnectionState.RECONNECTING in alice.states })
        assertTrue(await("alice to be connected again") { alice.room.state.value == LiveKitConnectionState.CONNECTED })
        assertEquals(sid, alice.room.localParticipantSid)
        // A leave the server reported for alice would have arrived by now.
        delay(2_000)
        watch.cancel()
        assertFalse(sawAliceLeave.get(), "bob saw alice leave during the reconnect")
        assertTrue(alice.room.isMicrophoneEnabled.value)
        awaitValue("bob to still see alice's microphone live") {
            bob.remoteTrack("alice", LiveKitTrackSource.MICROPHONE)?.takeUnless { it.muted }
        }
        alice.room.close()
        bob.room.close()
    }

    @Test
    fun sessionsOfAServerThatRestartedAreJoinedAgain() = runBlocking {
        val alice = client("alice")
        val bob = client("bob")
        alice.join()
        assertTrue(await("alice to connect") { alice.room.state.value == LiveKitConnectionState.CONNECTED })
        assertTrue(alice.room.setMicrophoneEnabled(true))
        bob.join()
        val microphone = awaitValue("bob to see alice's microphone") {
            bob.remoteTrack("alice", LiveKitTrackSource.MICROPHONE)
        }
        val oldSid = alice.room.localParticipantSid

        restartServer()

        assertTrue(await("alice to be back on the new server") {
            alice.room.state.value == LiveKitConnectionState.CONNECTED && alice.room.localParticipantSid != oldSid
        })
        assertTrue(await("bob to be back on the new server") { bob.room.state.value == LiveKitConnectionState.CONNECTED })
        assertTrue(LiveKitConnectionState.RECONNECTING in alice.states)
        assertTrue(alice.room.isMicrophoneEnabled.value, "the microphone was not published again")
        val again = awaitValue("bob to see the microphone published again") {
            bob.remoteTrack("alice", LiveKitTrackSource.MICROPHONE)?.takeIf { it.sid != microphone.sid && !it.muted }
        }
        awaitValue("bob to receive the audio stream again") {
            bob.room.remoteTracks.value.firstOrNull { !it.isVideo && it.trackSid == again.sid }
        }
        alice.room.close()
        bob.room.close()
    }

    // ---- helpers ----

    private fun client(identity: String) = Client(identity).also { clients += it }

    private fun paintedCamera(client: Client) = PaintedCamera(client).also { it.install() }

    /** An access token as the RTC focus issues it: a JWT whose `video` claim grants the room. */
    private fun accessToken(identity: String, room: String): String {
        val now = System.currentTimeMillis() / 1000
        val payload = """{"iss":"$apiKey","sub":"$identity","jti":"$identity","nbf":$now,"exp":${now + 600}""" +
            ""","video":{"roomJoin":true,"room":"$room"}}"""
        val signingInput = base64("""{"alg":"HS256","typ":"JWT"}""".toByteArray(StandardCharsets.UTF_8)) + "." +
            base64(payload.toByteArray(StandardCharsets.UTF_8))
        val mac = Mac.getInstance("HmacSHA256").apply {
            init(SecretKeySpec(apiSecret.toByteArray(StandardCharsets.UTF_8), "HmacSHA256"))
        }
        val signature = mac.doFinal(signingInput.toByteArray(StandardCharsets.UTF_8))
        return "$signingInput.${base64(signature)}"
    }

    private fun base64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun randomToken(length: Int): String {
        val alphabet = ('a'..'z') + ('0'..'9')
        return (0 until length).map { alphabet[Random.nextInt(alphabet.size)] }.joinToString("")
    }

    /** Counts the frames a remote video track delivers. */
    private fun countFrames(track: RemoteTrack): AtomicInteger {
        val counter = AtomicInteger()
        (track.track.native as VideoTrack).addSink(VideoTrackSink { counter.incrementAndGet() })
        return counter
    }

    /** Polls [condition] on the test thread; the sessions work on their own dispatchers. */
    private fun await(what: String, timeoutMs: Long = TIMEOUT_MS, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            val process = server
            if (process != null && !process.isAlive) fail("livekit-server exited while waiting for $what\n${serverLogTail()}")
            Thread.sleep(50)
        }
        clients.forEach { client ->
            println(
                "[${client.identity}] sees ${client.room.participants.value.joinToString { p -> "${p.identity}:${p.tracks.joinToString { "${it.sid}:${it.name}:${if (it.muted) "muted" else "live"}" }}" }}" +
                    " | streams ${client.room.remoteTracks.value.size}",
            )
        }
        println("Timed out waiting for $what\n${serverLogTail()}")
        return false
    }

    private fun <T> awaitValue(what: String, timeoutMs: Long = TIMEOUT_MS, read: () -> T?): T {
        var found: T? = null
        assertTrue(await(what, timeoutMs) { read().also { found = it } != null }, "Did not get $what")
        return found ?: fail("Did not get $what")
    }

    private fun startServerProcess() {
        val process = ProcessBuilder(
            binary!!.absolutePath,
            "--bind", "127.0.0.1",
            "--port", "$port",
            "--rtc.tcp_port", "$rtcTcpPort",
            "--udp-port", "$rtcUdpPort",
            "--keys", "$apiKey: $apiSecret",
            "--room.departure_timeout", "5",
            // A candidate on 127.0.0.1 keeps the media on loopback, whatever the network allows.
            "--rtc.enable_loopback_candidate",
            "--log_level", "info",
        ).redirectErrorStream(true).start()
        server = process
        Thread({
            // A plain try instead of runCatching: the inline call of runCatching
            // inside this lambda makes the compiler of some dependency sets fail.
            try {
                process.inputStream.bufferedReader().forEachLine { line ->
                    synchronized(serverLog) { serverLog.appendLine(line) }
                }
            } catch (_: Exception) {
                // The stream ends when the server dies.
            }
        }, "livekit-server output").apply { isDaemon = true }.start()
    }

    private fun stopServer() {
        val process = server ?: return
        server = null
        runCatching { process.destroyForcibly() }
        runCatching { process.waitFor(10, TimeUnit.SECONDS) }
    }

    /** Restarts the SFU at the same address with the same keys: every session it knew is gone. */
    private fun restartServer() {
        stopServer()
        startServerProcess()
        assertTrue(await("the restarted livekit-server to accept connections") { portIsOpen() }, "livekit-server did not restart")
    }

    private fun portIsOpen(): Boolean = try {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 1_000) }
        true
    } catch (closed: IOException) {
        false
    }

    private fun serverLogTail(): String = synchronized(serverLog) {
        serverLog.lines().filter { it.isNotEmpty() && ".go:" !in it }.takeLast(120).joinToString("\n")
    }
}
