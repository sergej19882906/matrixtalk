package com.matrix.messenger.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.Message
import com.matrix.messenger.data.repository.MatrixRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One thread of the account: the root message and the replies to it. */
data class ThreadSummary(
    /** Room the thread belongs to. */
    val roomId: String,
    /** Name of the room. */
    val roomName: String?,
    /** Event id of the root message of the thread. */
    val rootEventId: String,
    /** Body of the root message (empty when it was not loaded). */
    val rootBody: String,
    /** Sender of the root message. */
    val rootSenderName: String?,
    /** When the root message was sent. */
    val rootTimestamp: Long,
    /** Number of the replies in the thread. */
    val replyCount: Int,
    /** When the newest reply was sent. */
    val lastReplyTimestamp: Long,
    /** Body of the newest reply. */
    val lastReplyBody: String,
)

/**
 * Every thread of the account in one list (Element X style).
 *
 * The threads are not stored by the server as a separate collection: they are
 * the replies of the timelines, so the ViewModel watches the timeline of every
 * room and groups the replies by their root message.
 */
class ThreadsViewModel(
    private val matrixRepository: MatrixRepository
) : ViewModel() {

    private val _threads = MutableStateFlow<List<ThreadSummary>>(emptyList())
    val threads: StateFlow<List<ThreadSummary>> = _threads.asStateFlow()

    private val _isLoading = MutableStateFlow(true)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    /** The messages of every room we watch. */
    private val messagesByRoom = mutableMapOf<String, List<Message>>()

    /** The collectors of the timelines of the rooms. */
    private val roomJobs = mutableMapOf<String, Job>()

    /** The names of the rooms (the room list may change). */
    private var roomNames: Map<String, String?> = emptyMap()

    private val lock = Mutex()

    init {
        viewModelScope.launch {
            try {
                matrixRepository.getRoomsFlow().collect { rooms ->
                    roomNames = rooms.associate { it.roomId to it.name }
                    watchRooms(rooms.map { it.roomId })
                    rebuild()
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                _isLoading.value = false
            }
        }
    }

    /** Starts the collectors of the timelines of the rooms we do not watch yet. */
    private suspend fun watchRooms(roomIds: List<String>) {
        lock.withLock {
            val wanted = roomIds.toSet()
            roomJobs.keys.filter { it !in wanted }.forEach { id ->
                roomJobs.remove(id)?.cancel()
            }
            roomIds.forEach { roomId ->
                if (roomJobs.containsKey(roomId)) return@forEach
                roomJobs[roomId] = viewModelScope.launch {
                    runCatching {
                        matrixRepository.getMessagesFlow(roomId).collect { messages ->
                            lock.withLock { messagesByRoom[roomId] = messages }
                            rebuild()
                        }
                    }
                }
            }
        }
    }

    /** Groups the replies of every timeline by their root message. */
    private suspend fun rebuild() {
        val summaries = lock.withLock { buildSummaries() }
        _threads.value = summaries
        _isLoading.value = false
    }

    /** The summaries of the threads (the caller holds the lock). */
    private fun buildSummaries(): List<ThreadSummary> {
        val names = roomNames
        val result = mutableListOf<ThreadSummary>()
        messagesByRoom.forEach { (roomId, messages) ->
            val replies = messages
                .filter { it.threadRootId != null && !it.isDeleted }
                .groupBy { it.threadRootId!! }
            replies.forEach { (rootId, threadReplies) ->
                val root = messages.firstOrNull { it.eventId == rootId }
                val last = threadReplies.maxByOrNull { it.timestamp }
                result.add(
                    ThreadSummary(
                        roomId = roomId,
                        roomName = names[roomId],
                        rootEventId = rootId,
                        rootBody = root?.body ?: last?.body.orEmpty(),
                        rootSenderName = root?.senderName ?: last?.senderName,
                        rootTimestamp = root?.timestamp ?: last?.timestamp ?: 0L,
                        replyCount = threadReplies.size,
                        lastReplyTimestamp = last?.timestamp ?: 0L,
                        lastReplyBody = last?.body.orEmpty(),
                    )
                )
            }
        }
        return result.sortedByDescending { it.lastReplyTimestamp }
    }

    override fun onCleared() {
        super.onCleared()
        roomJobs.values.forEach { it.cancel() }
        roomJobs.clear()
    }
}
