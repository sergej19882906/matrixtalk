package com.matrix.messenger.call.bots

import io.ktor.server.application.Application
import io.ktor.server.cio.CIO
import io.ktor.server.engine.embeddedServer

/**
 * Starts the local server of the API of the bot.
 *
 * The server listens on the loopback interface only, so it is not reachable from
 * the network. The returned function stops it.
 */
internal actual fun startBotServer(port: Int, module: Application.() -> Unit): () -> Unit {
    val server = embeddedServer(CIO, port = port, host = "127.0.0.1", module = module)
    server.start(wait = false)
    return { server.stop(500, 1000) }
}
