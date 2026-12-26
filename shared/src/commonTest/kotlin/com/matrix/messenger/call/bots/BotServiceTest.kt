package com.matrix.messenger.call.bots

import com.matrix.messenger.data.model.Message
import com.matrix.messenger.data.model.MessageType
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BotServiceTest {

    private fun message(
        type: MessageType = MessageType.TEXT,
        body: String = "hello",
        isMine: Boolean = true,
    ) = Message(
        eventId = "\$event1",
        senderId = "@bot:example.org",
        senderName = "Bot",
        body = body,
        timestamp = 1_700_000_000_000,
        messageType = type,
        isMine = isMine,
        isEdited = false,
        isDeleted = false,
    )

    @Test
    fun aMessageBecomesAMatrixEvent() {
        val event = message().toMatrixEvent().jsonObject
        assertEquals("\$event1", event["event_id"]?.jsonPrimitive?.content)
        assertEquals("m.room.message", event["type"]?.jsonPrimitive?.content)
        assertEquals("@bot:example.org", event["sender"]?.jsonPrimitive?.content)
        assertEquals(1_700_000_000_000, event["origin_server_ts"]?.jsonPrimitive?.content?.toLong())
        val content = event["content"]!!.jsonObject
        assertEquals("m.text", content["msgtype"]?.jsonPrimitive?.content)
        assertEquals("hello", content["body"]?.jsonPrimitive?.content)
    }

    @Test
    fun everyKindOfMessageHasItsType() {
        assertEquals("m.image", MessageType.IMAGE.matrixMsgType())
        assertEquals("m.audio", MessageType.AUDIO.matrixMsgType())
        assertEquals("m.file", MessageType.FILE.matrixMsgType())
        assertEquals("m.sticker", MessageType.STICKER.matrixMsgType())
        assertEquals("m.emote", MessageType.EMOTE.matrixMsgType())
        assertEquals("m.text", MessageType.TEXT.matrixMsgType())
        assertEquals("m.room.message", MessageType.TEXT.matrixEventType())
        assertEquals("m.sticker", MessageType.STICKER.matrixEventType())
        assertEquals("m.key.verification.request", MessageType.VERIFICATION_REQUEST.matrixEventType())
    }

    @Test
    fun theTokenIsLongAndUrlSafe() {
        val token = BotServiceSettings.newToken()
        assertTrue(token.length >= 40, "the token is too short: $token")
        assertFalse(token.contains('='), "the token must be unpadded: $token")
        assertTrue(
            token.all { it.isLetterOrDigit() || it == '-' || it == '_' },
            "the token must be URL-safe: $token",
        )
        assertFalse(token == BotServiceSettings.newToken(), "two tokens must differ")
    }

    @Test
    fun theServiceIsOffByDefault() {
        val settings = BotServiceSettings()
        assertFalse(settings.enabled)
        assertEquals(BotServiceSettings.DEFAULT_PORT, settings.port)
        assertEquals("", settings.token)
    }
}
