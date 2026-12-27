package com.matrix.messenger.call.bots

import com.matrix.messenger.data.model.Message
import com.matrix.messenger.data.repository.MatrixRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * One event of the local API of the bot.
 *
 * The transaction id counts the events: the Application Service API
 * (`/_matrix/app/v1/transactions`) hands them out in that order, so a bot
 * program knows where it stopped.
 */
data class BotEvent(
    /** The id of the transaction the event belongs to. */
    val transactionId: Long,
    /** The type of the event ("m.room.message", "m.reaction", ...). */
    val type: String,
    /** The room the event belongs to. */
    val roomId: String,
    /** The event as the client-server API sends it. */
    val content: JsonObject,
)

/**
 * The timelines the hub of the events watches.
 *
 * The interface is narrow on purpose: the hub needs the rooms and their
 * messages, nothing else.
 */
interface BotTimelineSource {
    /** The ids of the rooms of the account. */
    fun roomIds(): Flow<List<String>>

    /** The messages of a room (the newest last). */
    fun messages(roomId: String): Flow<List<Message>>
}

/** The timelines of the client. */
internal fun MatrixRepository.asBotTimelineSource(): BotTimelineSource =
    object : BotTimelineSource {
        override fun roomIds(): Flow<List<String>> =
            getRoomsFlow().map { rooms -> rooms.map { it.roomId } }

        override fun messages(roomId: String): Flow<List<Message>> = getMessagesFlow(roomId)
    }

/**
 * The events of the local API of the bot.
 *
 * The hub watches the timelines of the rooms of the account and publishes every
 * new message, every edit, every deletion and every reaction. A bot program
 * can subscribe to them (Server-Sent Events) or read them as the transactions
 * of the Application Service API, so it does not have to poll the sync.
 */
class BotEventHub(
    private val source: BotTimelineSource
) {
    /** The scope of the watchers (it lives as long as the service listens). */
    private var scope: CoroutineScope? = null

    /**
     * The events as they happen.
     *
     * The buffer keeps the last events: a bot program that connects a moment
     * late does not miss what happened in between.
     */
    private val _events = MutableSharedFlow<BotEvent>(extraBufferCapacity = 512, replay = 64)

    /** The events as they happen. */
    val events: SharedFlow<BotEvent> = _events.asSharedFlow()

    /** The events of the last transactions (the queue of the appservice API). */
    private val transactions = ArrayDeque<BotEvent>()

    /** The last known state of every message (to detect the changes). */
    private val seen = mutableMapOf<String, Message>()

    private val roomJobs = mutableMapOf<String, Job>()
    private val lock = Mutex()
    private var nextTransactionId = 1L

    /** How many transactions the queue keeps. */
    private val transactionLimit = 512

    /** Starts watching the rooms of the account. */
    fun start() {
        if (scope != null) return
        val newScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        scope = newScope
        newScope.launch {
            runCatching {
                source.roomIds().collect { rooms ->
                    watch(rooms)
                }
            }
        }
    }

    /** Stops watching the rooms. */
    fun stop() {
        scope?.cancel()
        scope = null
        roomJobs.values.forEach { it.cancel() }
        roomJobs.clear()
    }

    /** Starts the collector of the timeline of a room. */
    private suspend fun watch(roomIds: List<String>) {
        lock.withLock {
            roomJobs.keys.filter { it !in roomIds }.forEach { id ->
                roomJobs.remove(id)?.cancel()
            }
            roomIds.forEach { roomId ->
                if (roomJobs.containsKey(roomId)) return@forEach
                roomJobs[roomId] = scope?.launch {
                    runCatching {
                        source.messages(roomId).collect { messages ->
                            publish(roomId, messages)
                        }
                    }
                } ?: return@forEach
            }
        }
    }

    /** Turns the changes of a timeline into the events of the bot. */
    private suspend fun publish(roomId: String, messages: List<Message>) {
        val fresh = lock.withLock {
            val result = mutableListOf<BotEvent>()
            messages.forEach { message ->
                val key = roomId + "|" + message.eventId
                val previous = seen[key]
                seen[key] = message
                if (previous == null) {
                    result.add(newEvent(roomId, "m.room.message", message.toMatrixEvent()))
                } else {
                    if (message.isEdited && !previous.isEdited) {
                        result.add(newEvent(roomId, "m.room.message", message.toEditEvent()))
                    }
                    if (message.isDeleted && !previous.isDeleted) {
                        result.add(newEvent(roomId, "m.room.redaction", message.toRedactionEvent()))
                    }
                    val added = message.reactions.keys - previous.reactions.keys
                    added.forEach { reaction ->
                        result.add(newEvent(roomId, "m.reaction", message.toReactionEvent(reaction)))
                    }
                }
            }
            result
        }
        if (fresh.isEmpty()) return
        lock.withLock {
            transactions.addAll(fresh)
            while (transactions.size > transactionLimit) transactions.removeFirst()
        }
        fresh.forEach { _events.tryEmit(it) }
    }

    /** A new event with the next transaction id. */
    private fun newEvent(roomId: String, type: String, content: JsonObject): BotEvent =
        BotEvent(nextTransactionId++, type, roomId, content)

    /**
     * The events of the transactions after [since].
     *
     * The call waits up to [timeoutMs] for new events, like the homeserver does
     * for an Application Service.
     */
    suspend fun transactionsSince(since: Long, timeoutMs: Long): List<BotEvent> {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (true) {
            val pending = lock.withLock { transactions.filter { it.transactionId > since } }
            if (pending.isNotEmpty()) return pending
            if (System.currentTimeMillis() >= deadline) return emptyList()
            delay(100)
        }
    }

    /** The id of the last transaction (the cursor of the appservice API). */
    suspend fun lastTransactionId(): Long = lock.withLock { nextTransactionId - 1 }
}

/** The event as the stream sends it (the bot program reads it as JSON). */
internal fun BotEvent.toJson(): String = buildJsonObject {
    put("type", type)
    put("room_id", roomId)
    put("transaction_id", transactionId)
    put("event", content)
}.toString()
