package com.matrix.messenger.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.data.model.AccountNotificationSettings
import com.matrix.messenger.data.repository.AccountStorage
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.StoredAccount
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The notification settings of one account: the notifications of every account
 * of the app are configured on their own.
 */
class AccountNotificationsViewModel(
    private val matrixRepository: MatrixRepository,
    private val accountId: String
) : ViewModel() {

    private val _settings = MutableStateFlow(AccountNotificationSettings())
    val settings: StateFlow<AccountNotificationSettings> = _settings.asStateFlow()

    private val _account = MutableStateFlow<StoredAccount?>(null)
    val account: StateFlow<StoredAccount?> = _account.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    init {
        viewModelScope.launch {
            _settings.value = runCatching {
                AccountStorage.preferences(accountId).readNotificationSettings()
            }.getOrDefault(AccountNotificationSettings())
        }
        viewModelScope.launch {
            matrixRepository.accounts.collect { snapshot ->
                _account.value = snapshot?.account(accountId)
            }
        }
    }

    /** The notifications of this account are on or off. */
    fun setEnabled(enabled: Boolean) = update { it.copy(enabled = enabled) }

    /** The sound of the notifications of this account. */
    fun setSoundEnabled(enabled: Boolean) = update { it.copy(soundEnabled = enabled) }

    /** The quiet hours of this account are on or off. */
    fun setQuietHoursEnabled(enabled: Boolean) = update { it.copy(quietHoursEnabled = enabled) }

    /** The hour of the day the quiet hours begin (0..23). */
    fun setQuietHoursStart(hour: Int) = update { it.copy(quietHoursStart = hour.coerceIn(0, 23)) }

    /** The hour of the day the quiet hours end (0..23). */
    fun setQuietHoursEnd(hour: Int) = update { it.copy(quietHoursEnd = hour.coerceIn(0, 23)) }

    fun consumeMessage() {
        _message.value = null
    }

    /** Stores the new settings of the account. */
    private fun update(block: (AccountNotificationSettings) -> AccountNotificationSettings) {
        val updated = block(_settings.value)
        _settings.value = updated
        viewModelScope.launch {
            runCatching { AccountStorage.preferences(accountId).saveNotificationSettings(updated) }
        }
    }
}
