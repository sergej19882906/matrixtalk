package com.matrix.messenger.data.share

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShareInboxTest {
    @Test
    fun offerPublishesTheContentAndConsumeRemovesIt() {
        try {
            ShareInbox.consume()
            assertNull(ShareInbox.payload.value)

            ShareInbox.offer(
                SharedPayload(
                    text = "hello",
                    files = listOf(SharedFile(path = "/tmp/a.png", name = "a.png", mimeType = "image/png"))
                )
            )
            val payload = ShareInbox.payload.value
            assertTrue(payload != null)
            assertEquals("hello", payload!!.text)
            assertEquals(1, payload.files.size)
            assertEquals("image/png", payload.files.first().mimeType)

            ShareInbox.consume()
            assertNull(ShareInbox.payload.value)
        } finally {
            ShareInbox.consume()
        }
    }

    @Test
    fun anEmptyPayloadIsRecognized() {
        assertTrue(SharedPayload().isEmpty)
        assertTrue(!SharedPayload(text = "x").isEmpty)
        assertTrue(!SharedPayload(files = listOf(SharedFile("/tmp/a", "a", "image/png"))).isEmpty)
    }
}
