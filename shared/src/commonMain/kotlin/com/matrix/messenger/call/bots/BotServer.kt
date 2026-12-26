package com.matrix.messenger.call.bots

import io.ktor.server.application.Application

/**
 * Starts the local server of the API of the bot.
 *
 * The server listens on the loopback interface only, so it is not reachable from
 * the network. The returned function stops it.
 */
internal expect fun startBotServer(port: Int, module: Application.() -> Unit): () -> Unit
