package com.matrix.messenger.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.ChatRoom
import com.matrix.messenger.data.model.SearchResultItem
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.data.repository.MatrixRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The period of the search results (the date filter of the search). */
enum class SearchDateRange {
    /** Every message. */
    ANY,

    /** The messages of today. */
    TODAY,

    /** The messages of the last seven days. */
    WEEK,

    /** The messages of the last thirty days. */
    MONTH;

    /** The oldest timestamp of the range (null = no limit). */
    fun minimumTimestamp(now: Long): Long? = when (this) {
        ANY -> null
        TODAY -> now - 24L * 60L * 60L * 1000L
        WEEK -> now - 7L * 24L * 60L * 60L * 1000L
        MONTH -> now - 30L * 24L * 60L * 60L * 1000L
    }
}

data class SearchUiState(
    val query: String = "",
    val results: List<SearchResultItem> = emptyList(),
    /** The results after the filters of the chat, the sender and the date. */
    val visibleResults: List<SearchResultItem> = emptyList(),
    val isSearching: Boolean = false,
    val searched: Boolean = false,
    val error: String? = null,
    /** The rooms the user can filter the results by. */
    val rooms: List<ChatRoom> = emptyList(),
    /** The chat the results are limited to; null = every chat. */
    val roomId: String? = null,
    /** The name of the sender the results are limited to (empty = every sender). */
    val senderQuery: String = "",
    /** The period of the results. */
    val dateRange: SearchDateRange = SearchDateRange.ANY,
)

class SearchViewModel(
    private val matrixRepository: MatrixRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    private var searchJob: Job? = null

    init {
        viewModelScope.launch {
            matrixRepository.getRoomsFlow().collect { rooms ->
                _uiState.value = _uiState.value.copy(rooms = rooms)
            }
        }
    }

    fun onQueryChange(query: String) {
        _uiState.value = _uiState.value.copy(query = query, searched = false)
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _uiState.value = _uiState.value.copy(results = emptyList(), visibleResults = emptyList(), isSearching = false)
            return
        }
        searchJob = viewModelScope.launch {
            delay(350) // debounce
            _uiState.value = _uiState.value.copy(isSearching = true, error = null)
            try {
                val results = matrixRepository.searchMessages(query.trim())
                _uiState.value = _uiState.value.copy(
                    results = results,
                    isSearching = false,
                    searched = true
                )
                applyFilters()
            } catch (e: Exception) {
                _uiState.value = _uiState.value.copy(
                    isSearching = false,
                    searched = true,
                    error = e.message ?: currentStrings.searchFailed
                )
            }
        }
    }

    /** Limits the results to one chat. */
    fun setRoomFilter(roomId: String?) {
        _uiState.value = _uiState.value.copy(roomId = roomId)
        applyFilters()
    }

    /** Limits the results to the messages of one sender. */
    fun setSenderFilter(sender: String) {
        _uiState.value = _uiState.value.copy(senderQuery = sender)
        applyFilters()
    }

    /** Limits the results to a period of time. */
    fun setDateRange(range: SearchDateRange) {
        _uiState.value = _uiState.value.copy(dateRange = range)
        applyFilters()
    }

    /** Removes every filter. */
    fun clearFilters() {
        _uiState.value = _uiState.value.copy(
            roomId = null,
            senderQuery = "",
            dateRange = SearchDateRange.ANY
        )
        applyFilters()
    }

    /** Applies the filters to the results of the server. */
    private fun applyFilters() {
        val state = _uiState.value
        val now = kotlinx.datetime.Clock.System.now().toEpochMilliseconds()
        val minimum = state.dateRange.minimumTimestamp(now)
        val sender = state.senderQuery.trim()
        val visible = state.results.filter { item ->
            if (state.roomId != null && item.roomId != state.roomId) return@filter false
            if (minimum != null && item.timestamp < minimum) return@filter false
            if (sender.isNotEmpty()) {
                val name = item.senderName ?: ""
                if (!name.contains(sender, ignoreCase = true)) return@filter false
            }
            true
        }
        _uiState.value = _uiState.value.copy(visibleResults = visible)
    }
}
