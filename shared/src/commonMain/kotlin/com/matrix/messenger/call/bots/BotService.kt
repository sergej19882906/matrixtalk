package com.matrix.messenger.call.bots

import com.matrix.messenger.data.repository.MatrixRepository
import io.ktor.server.routing.routing

/**
 * The local Matrix API of the bot.
 *
 * The client works as the bot and the program of the bot talks to this server
 * instead of the homeserver, so the credentials of the bot never leave the
 * device. The server speaks the part of the client-server API a bot needs:
 * who it is, the rooms it is in, the messages of a room, sending a message and
 * a simplified sync.
 *
 * The server listens on the loopback interface only, and every request needs the
 * token of the settings.
 */
internal class BotService(
    private val repository: MatrixRepository,
    private val settings: BotServiceSettings,
    private val log: (String, Throwable?) -> Unit,
) {
    /** The events of the bot: the stream and the transactions of the API. */
    private val hub = BotEventHub(repository.asBotTimelineSource())

    /** Stops the server of the service; null while it does not listen. */
    private var stopServer: (() -> Unit)? = null

    /** Whether the service listens. */
    val running: Boolean get() = stopServer != null

    /** Starts the service; a failure (a busy port) is only logged. */
    fun start() {
        if (running) return
        val token = settings.token
        if (token.isEmpty()) {
            log("The local API of the bot needs a token", null)
            return
        }
        runCatching {
            stopServer = startBotServer(settings.port) {
                routing { botApi(repository, token, hub) }
            }
            hub.start()
            log("The local API of the bot listens on $LOOPBACK:${settings.port}", null)
        }.onFailure { failure ->
            log("The local API of the bot could not be started", failure)
            stop()
        }
    }

    /** Stops the service. */
    fun stop() {
        stopServer?.let { stop -> runCatching { stop() } }
        stopServer = null
        hub.stop()
    }

    private companion object {
        /** The service is not reachable from the network. */
        const val LOOPBACK = "127.0.0.1"
    }
}
