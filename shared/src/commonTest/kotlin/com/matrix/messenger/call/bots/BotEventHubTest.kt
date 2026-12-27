package com.matrix.messenger.call.bots

import com.matrix.messenger.data.model.Message
import com.matrix.messenger.data.model.MessageType
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BotEventHubTest {

    /** The timelines of a fake account. */
    private class FakeTimelineSource : BotTimelineSource {
        val rooms = MutableStateFlow<List<String>>(listOf("!room:test"))
        val timelines = mutableMapOf<String, MutableStateFlow<List<Message>>>()

        override fun roomIds(): Flow<List<String>> = rooms

        override fun messages(roomId: String): Flow<List<Message>> = timeline(roomId)

        /** The timeline of a room (it is created when it is asked for). */
        fun timeline(roomId: String): MutableStateFlow<List<Message>> =
            timelines.getOrPut(roomId) { MutableStateFlow(emptyList()) }
    }

    private fun message(
        eventId: String,
        body: String,
        timestamp: Long = 1000L,
        isEdited: Boolean = false,
        isDeleted: Boolean = false,
        reactions: Map<String, Int> = emptyMap(),
    ) = Message(
        eventId = eventId,
        senderId = "@sender:test",
        senderName = "Sender",
        body = body,
        timestamp = timestamp,
        messageType = MessageType.TEXT,
        isMine = false,
        isEdited = isEdited,
        isDeleted = isDeleted,
        reactions = reactions,
    )

    @Test
    fun newMessagesBecomeEvents() = runBlocking {
        val source = FakeTimelineSource()
        val hub = BotEventHub(source)
        val received = mutableListOf<BotEvent>()
        val job = launch { hub.events.collect { received.add(it) } }
        hub.start()

        source.timeline("!room:test").value = listOf(message("$1", "hello"))

        val deadline = System.currentTimeMillis() + 3000
        while (received.isEmpty() && System.currentTimeMillis() < deadline) {
            kotlinx.coroutines.delay(20)
        }
        job.cancel()

        assertTrue(received.isNotEmpty(), "The message did not become an event")
        assertEquals("m.room.message", received.first().type)
        assertEquals("!room:test", received.first().roomId)
        assertEquals(1L, received.first().transactionId)
    }

    @Test
    fun theTransactionsCarryTheEventsOfTheRooms() = runBlocking {
        val source = FakeTimelineSource()
        val hub = BotEventHub(source)
        hub.start()
        source.timeline("!room:test").value = listOf(message("$1", "hello"))
        // The hub needs a moment to see the timeline.
        kotlinx.coroutines.delay(300)

        val transactions = hub.transactionsSince(0, 1000)
        assertTrue(transactions.isNotEmpty())
        assertEquals("m.room.message", transactions.first().type)

        // The cursor of the appservice API: the same events are not repeated.
        val again = hub.transactionsSince(transactions.first().transactionId, 100)
        assertTrue(again.isEmpty())
    }
}
