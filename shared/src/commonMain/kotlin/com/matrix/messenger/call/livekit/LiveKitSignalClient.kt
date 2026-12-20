package com.matrix.messenger.call.livekit

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import okio.ByteString.Companion.toByteString
import java.net.URLEncoder

internal interface SignalSocketListener {
    fun onOpen()
    fun onMessage(bytes: ByteArray)
    fun onText(text: String)
    fun onClosed(code: Int, reason: String)
    /** [httpStatus] is the code of the handshake response, when the server gave one. */
    fun onFailure(error: Throwable, httpStatus: Int?)
}

internal interface SignalSocket {
    fun send(bytes: ByteArray): Boolean
    fun close(code: Int, reason: String)
}

internal fun interface SignalSocketFactory {
    fun create(url: String, headers: Map<String, String>, listener: SignalSocketListener): SignalSocket
}

/** WebSocket over OkHttp, the engine the rest of the app uses, so the proxy settings apply. */
internal class OkHttpSignalSocketFactory(private val client: OkHttpClient) : SignalSocketFactory {
    override fun create(url: String, headers: Map<String, String>, listener: SignalSocketListener): SignalSocket {
        val request = Request.Builder().url(url).apply { headers.forEach { (name, value) -> header(name, value) } }.build()
        val socket = OkHttpSignalSocket()
        socket.websocket = client.newWebSocket(
            request,
            object : WebSocketListener() {
                override fun onOpen(webSocket: WebSocket, response: Response) = listener.onOpen()

                override fun onMessage(webSocket: WebSocket, bytes: ByteString) = listener.onMessage(bytes.toByteArray())

                override fun onMessage(webSocket: WebSocket, text: String) = listener.onText(text)

                override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                    webSocket.close(code, reason)
                }

                override fun onClosed(webSocket: WebSocket, code: Int, reason: String) = listener.onClosed(code, reason)

                override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) =
                    listener.onFailure(t, response?.code)
            },
        )
        return socket
    }

    private class OkHttpSignalSocket : SignalSocket {
        var websocket: WebSocket? = null

        override fun send(bytes: ByteArray): Boolean = websocket?.send(bytes.toByteString()) == true

        override fun close(code: Int, reason: String) {
            websocket?.close(code, reason)
        }
    }
}

/** What the server learns about this client from the websocket URL (`ParseClientInfo`). */
internal data class LiveKitClientInfo(
    val sdk: String,
    val version: String,
    val os: String,
    val osVersion: String,
    val deviceModel: String,
    val network: String,
)

internal expect fun liveKitClientInfo(): LiveKitClientInfo

/** How a signalling connection ended. */
internal data class SignalClosure(val code: Int, val reason: String, val byClient: Boolean, val error: Throwable?) {
    val unexpected: Boolean get() = !byClient
    /** The handshake was rejected; the token or the URL is the problem. */
    val httpStatus: Int? get() = (error as? SignalHandshakeException)?.status
}

internal class SignalHandshakeException(val status: Int?, message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * The signalling websocket of one LiveKit session: protobuf binary frames in both directions
 * (`/rtc`, protocol 13). The server sends the join (or reconnect) response first; everything
 * after it goes to [onResponse].
 */
internal class LiveKitSignalClient(
    private val socketFactory: SignalSocketFactory,
    private val clientInfo: LiveKitClientInfo,
) {
    companion object {
        const val PROTOCOL = 13
        const val CLOSE_NORMAL = 1000
        const val CLOSE_PING_TIMEOUT = 3000
        const val CLOSE_SIGNAL_FAILURE = 3500
        private const val CONNECT_TIMEOUT_MS = 10_000L
    }

    private var socket: SignalSocket? = null

    /** Distinguishes callbacks of a connection that has already been replaced. */
    private var generation = 0

    /** Serializes handing responses to the handler against registering one. */
    private val delivery = Any()
    private var responseHandler: ((SignalResponse) -> Unit)? = null

    /** What arrived before anyone could take it: the server does not wait for the client. */
    private val undelivered = ArrayDeque<SignalResponse>()

    private val _closure = MutableStateFlow<SignalClosure?>(null)

    /** Set once the connection ended; null while it is open or was never opened. */
    val closure: StateFlow<SignalClosure?> = _closure.asStateFlow()

    fun onResponse(handler: (SignalResponse) -> Unit) {
        // The offer for the subscriber connection follows the join response at once, so
        // everything that arrived earlier is handed over now, in order.
        synchronized(delivery) {
            responseHandler = handler
            while (undelivered.isNotEmpty()) handler(undelivered.removeFirst())
        }
    }

    private fun deliver(response: SignalResponse) {
        synchronized(delivery) {
            val handler = responseHandler
            if (handler == null) undelivered += response else handler(response)
        }
    }

    /**
     * Opens the websocket and suspends until the server's first message, which it returns.
     * With [reconnect] the server resumes the session of [participantSid] instead.
     */
    suspend fun connect(
        url: String,
        token: String,
        reconnect: Boolean = false,
        participantSid: String? = null,
    ): SignalResponse {
        close(CLOSE_NORMAL, "Reconnecting")
        val myGeneration = ++generation
        _closure.value = null
        // Messages of the previous connection belong to the session it had.
        synchronized(delivery) { undelivered.clear() }
        // The token travels in the Authorization header; servers that insist on the
        // query parameter get a second attempt with it.
        val attempts = listOf(false, true)
        var lastError: Throwable? = null
        for (tokenInQuery in attempts) {
            val target = buildSignalUrl(url, token, reconnect, participantSid, tokenInQuery, clientInfo)
            val headers = if (tokenInQuery) emptyMap() else mapOf("Authorization" to "Bearer $token")
            val result = open(myGeneration, target, headers)
            when {
                result.first != null -> return result.first
                result.handshakeRejected -> {
                    lastError = result.error
                    // A second attempt only makes sense when the token was not in the URL yet.
                    if (tokenInQuery) break
                }
                else -> throw result.error ?: SignalHandshakeException(null, "Signalling connection failed")
            }
        }
        throw lastError ?: SignalHandshakeException(null, "Signalling connection was rejected")
    }

    private class OpenAttempt(val first: SignalResponse?, val error: Throwable?, val handshakeRejected: Boolean)

    private suspend fun open(myGeneration: Int, url: String, headers: Map<String, String>): OpenAttempt {
        val first = CompletableDeferred<SignalResponse>()
        val failed = CompletableDeferred<OpenAttempt>()
        val socket = socketFactory.create(
            url,
            headers,
            object : SignalSocketListener {
                var delivered = false

                override fun onOpen() = Unit

                override fun onMessage(bytes: ByteArray) {
                    val response = runCatching { decodeSignalResponse(bytes) }.getOrElse { error ->
                        failed.complete(OpenAttempt(null, error, false))
                        return
                    }
                    if (!delivered) {
                        delivered = true
                        first.complete(response)
                    } else if (this@LiveKitSignalClient.generation == myGeneration) {
                        deliver(response)
                    }
                }

                override fun onText(text: String) {
                    // The server answers in JSON only to clients that asked for it; this one never does.
                    failed.complete(OpenAttempt(null, SignalHandshakeException(null, "Unexpected text frame"), false))
                }

                override fun onClosed(code: Int, reason: String) {
                    ended(myGeneration, SignalClosure(code, reason, byClient = false, error = null))
                    failed.complete(OpenAttempt(null, SignalHandshakeException(null, "Connection closed: $reason"), false))
                }

                override fun onFailure(error: Throwable, httpStatus: Int?) {
                    ended(
                        myGeneration,
                        SignalClosure(-1, error.message ?: "signal failure", byClient = false, error = error),
                    )
                    failed.complete(
                        OpenAttempt(null, SignalHandshakeException(httpStatus, error.message ?: "signal failure", error), httpStatus != null),
                    )
                }
            },
        )
        this.socket = socket
        val outcome = withTimeoutOrNull(CONNECT_TIMEOUT_MS) {
            OpenAttempt(first.await(), null, false)
        } ?: run {
            val error = failed.getCompletedOrNull() ?: OpenAttempt(null, SignalHandshakeException(null, "Signalling connection timed out"), false)
            // Callbacks of this attempt must not look like a lost connection of the session.
            this.generation++
            this.socket = null
            socket.close(CLOSE_SIGNAL_FAILURE, "connect timeout")
            error
        }
        return outcome
    }

    /** Records the end of a connection that is still the current one. */
    private fun ended(generation: Int, closure: SignalClosure) {
        if (this.generation != generation) return
        socket = null
        _closure.value = closure
    }

    private suspend fun <T> CompletableDeferred<T>.getCompletedOrNull(): T? =
        if (isCompleted) runCatching { await() }.getOrNull() else null

    fun send(request: SignalRequest): Boolean = socket?.send(encodeSignalRequest(request)) == true

    fun close(code: Int, reason: String) {
        val current = socket
        socket = null
        if (_closure.value == null) _closure.value = SignalClosure(code, reason, byClient = true, error = null)
        current?.close(code, reason)
    }
}

/**
 * Builds the `/rtc` websocket URL from what the focus returned: a bare LiveKit address, a
 * websocket URL, or an address that already carries an `access_token`.
 */
internal fun buildSignalUrl(
    serverUrl: String,
    token: String,
    reconnect: Boolean,
    participantSid: String?,
    tokenInQuery: Boolean,
    clientInfo: LiveKitClientInfo,
): String {
    val base = serverUrl.trim()
    val queryStart = base.indexOf('?')
    val beforeQuery = if (queryStart >= 0) base.substring(0, queryStart) else base
    val scheme = beforeQuery.substringBefore("://", "").lowercase()
    val rest = beforeQuery.substringAfter("://")
    val websocketScheme = when (scheme) {
        "http", "ws" -> "ws"
        "https", "wss" -> "wss"
        else -> throw IllegalArgumentException("Unsupported LiveKit URL: ${serverUrl.substringBefore("?")}")
    }
    val authority = rest.substringBefore('/')
    // Only the endpoint is cut; a deployment behind a path prefix keeps it.
    val path = rest.substringAfter('/', "").trimEnd('/').let { existing ->
        when {
            existing.isEmpty() -> ""
            existing.endsWith("/rtc/validate") -> existing.removeSuffix("/rtc/validate")
            existing.endsWith("/rtc") -> existing.removeSuffix("/rtc")
            else -> existing
        }.let { if (it.isEmpty()) "" else "/$it" }
    }
    val params = linkedMapOf<String, String>()
    if (tokenInQuery) params["access_token"] = token
    params["protocol"] = LiveKitSignalClient.PROTOCOL.toString()
    if (reconnect) {
        params["reconnect"] = "1"
        participantSid?.takeIf { it.isNotEmpty() }?.let { params["sid"] = it }
    }
    params["auto_subscribe"] = "1"
    // Adaptive stream picks layers by the size of the element a track is attached to; the
    // call UI attaches no elements, so the server is asked for the full stream.
    params["adaptive_stream"] = "0"
    params["sdk"] = clientInfo.sdk
    params["version"] = clientInfo.version
    params["os"] = clientInfo.os
    params["os_version"] = clientInfo.osVersion
    clientInfo.deviceModel.takeIf { it.isNotBlank() }?.let { params["device_model"] = it }
    params["network"] = clientInfo.network
    val query = params.entries.joinToString("&") { (name, value) -> "${encode(name)}=${encode(value)}" }
    return "$websocketScheme://$authority$path/rtc?$query"}

private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
