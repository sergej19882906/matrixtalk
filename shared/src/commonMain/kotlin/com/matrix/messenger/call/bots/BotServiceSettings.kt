package com.matrix.messenger.call.bots

import com.matrix.messenger.platform.encodeUnpaddedBase64Url
import com.matrix.messenger.platform.randomBytes
import kotlinx.serialization.Serializable

/**
 * The settings of the local Matrix API of the bot.
 *
 * The service answers the requests of the program of the bot: the client works
 * as the bot and forwards the calls to the homeserver, so the credentials of the
 * bot never leave the device.
 */
@Serializable
data class BotServiceSettings(
    /** The service listens and answers the requests of the bot. */
    val enabled: Boolean = false,
    /** The port of the local server; it listens on the loopback interface only. */
    val port: Int = DEFAULT_PORT,
    /** The token the bot presents in the `Authorization` header. */
    val token: String = "",
) {
    companion object {
        /** The default port of the local API. */
        const val DEFAULT_PORT = 18080

        /** The port range the local API may use. */
        val PORT_RANGE = 1024..65535

        /** A new random token for the bot; 32 bytes, URL-safe. */
        fun newToken(): String = encodeUnpaddedBase64Url(randomBytes(32))
    }
}
