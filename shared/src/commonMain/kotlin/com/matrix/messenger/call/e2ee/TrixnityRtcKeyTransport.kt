package com.matrix.messenger.call.e2ee

import com.matrix.messenger.data.call.RtcEncryptionKeyEventContent
import com.matrix.messenger.data.call.RtcEncryptionKeysEventContent
import de.connect2x.trixnity.client.MatrixClient
import de.connect2x.trixnity.core.model.UserId
import de.connect2x.trixnity.crypto.olm.OlmEventHandler
import de.connect2x.trixnity.crypto.olm.OlmEncryptionService

/**
 * The key transport over the Matrix to-device API (MSC4143).
 *
 * The keys travel Olm-encrypted: a key in the clear is not a key, and the
 * receiving side only accepts the keys that came out of an Olm session. The
 * stable event type goes to the members whose membership is of the MSC4143
 * form, the unstable one to the members of the legacy form.
 */
internal class TrixnityRtcKeyTransport(
    private val client: MatrixClient,
) : RtcKeyTransport {
    private val olmEncryptionService: OlmEncryptionService
        get() = client.di.get()

    private val olmEventHandler: OlmEventHandler
        get() = client.di.get()

    override suspend fun send(message: RtcEncryptionKeyMessage, targets: List<RtcKeyTarget>) {
        if (targets.isEmpty()) return
        // The stable event and the unstable one differ, so they are two requests.
        val stable = targets.filter { it.isStickyMember }
        val legacy = targets.filter { !it.isStickyMember }
        if (stable.isNotEmpty()) {
            sendTo(RtcEncryptionKeyEventContent(message.toJson()), stable)
        }
        if (legacy.isNotEmpty()) {
            sendTo(RtcEncryptionKeysEventContent(message.toLegacyJson()), legacy)
        }
    }

    /** Encrypts the content for every target and sends it in one request per user. */
    private suspend fun sendTo(content: de.connect2x.trixnity.core.model.events.ToDeviceEventContent, targets: List<RtcKeyTarget>) {
        val byUser = mutableMapOf<UserId, MutableMap<String, de.connect2x.trixnity.core.model.events.ToDeviceEventContent>>()
        for (target in targets) {
            val encrypted = olmEncryptionService
                .encryptOlm(content, UserId(target.userId), target.deviceId)
                .getOrNull()
                ?: continue
            byUser.getOrPut(UserId(target.userId)) { mutableMapOf() }[target.deviceId] = encrypted
        }
        if (byUser.isEmpty()) return
        client.api.user.sendToDevice(byUser)
    }

    override fun subscribe(handler: suspend (message: RtcEncryptionKeyMessage, senderUserId: String) -> Unit): () -> Unit =
        olmEventHandler.subscribe { container ->
            val content = container.decrypted.content
            val message = when (content) {
                is RtcEncryptionKeyEventContent -> content.message
                is RtcEncryptionKeysEventContent -> content.message
                else -> null
            } ?: return@subscribe
            handler(message, container.decrypted.sender.full)
        }
}
