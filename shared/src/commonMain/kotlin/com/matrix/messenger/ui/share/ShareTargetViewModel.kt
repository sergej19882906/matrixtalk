package com.matrix.messenger.ui.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.ChatRoom
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.share.ShareInbox
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.withDetail
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ShareUiState(
    /** The rooms the user can send into. */
    val rooms: List<ChatRoom> = emptyList(),
    /** The search text of the room list. */
    val query: String = "",
    /** True while the content is sent. */
    val isSending: Boolean = false,
    /** The room the content was sent into. */
    val sentToRoomId: String? = null,
    val error: String? = null,
)

/**
 * The share target: the user picked a file (or a text) in another app and
 * chooses the chat the content belongs to.
 */
class ShareTargetViewModel(
    private val matrixRepository: MatrixRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ShareUiState())
    val uiState: StateFlow<ShareUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            matrixRepository.getRoomsFlow().collect { rooms ->
                _uiState.value = _uiState.value.copy(rooms = rooms)
            }
        }
    }

    /** Filters the rooms by the search text. */
    fun onQueryChange(query: String) {
        _uiState.value = _uiState.value.copy(query = query)
    }

    /** The rooms matching the search text. */
    fun visibleRooms(): List<ChatRoom> {
        val state = _uiState.value
        val query = state.query.trim()
        if (query.isEmpty()) return state.rooms
        return state.rooms.filter {
            it.name?.contains(query, ignoreCase = true) == true ||
                it.topic?.contains(query, ignoreCase = true) == true
        }
    }

    /** Sends the shared content into the room. */
    fun sendTo(roomId: String) {
        val payload = ShareInbox.payload.value ?: return
        if (_uiState.value.isSending) return
        _uiState.value = _uiState.value.copy(isSending = true, error = null)
        viewModelScope.launch {
            try {
                if (payload.text.isNotBlank()) {
                    matrixRepository.sendTextMessage(roomId, payload.text)
                }
                payload.files.forEach { file ->
                    matrixRepository.sendFileMessage(roomId, file.path, file.mimeType)
                }
                ShareInbox.consume()
                _uiState.value = _uiState.value.copy(isSending = false, sentToRoomId = roomId)
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSending = false,
                    error = currentStrings.withDetail(currentStrings.shareFailed, e.message)
                )
            }
        }
    }

    /** The user left the screen without sending anything. */
    fun cancel() {
        ShareInbox.consume()
    }
}
