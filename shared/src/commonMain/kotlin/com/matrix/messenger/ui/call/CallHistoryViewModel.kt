package com.matrix.messenger.ui.call

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.CallHistoryEntry
import com.matrix.messenger.data.repository.DeviceSettings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The calls of this device (finished and missed ones). */
class CallHistoryViewModel : ViewModel() {

    private val _history = MutableStateFlow<List<CallHistoryEntry>>(emptyList())
    val history: StateFlow<List<CallHistoryEntry>> = _history.asStateFlow()

    init {
        viewModelScope.launch {
            DeviceSettings.callHistory.collect { entries -> _history.value = entries }
        }
    }

    /** Removes every call of the history. */
    fun clear() {
        viewModelScope.launch { DeviceSettings.clearCallHistory() }
    }
}
