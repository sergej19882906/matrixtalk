package com.matrix.messenger.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.matrix.messenger.config.FeatureFlag
import com.matrix.messenger.config.FeatureFlags
import com.matrix.messenger.data.model.ProxySettings
import com.matrix.messenger.data.model.MatrixUser
import com.matrix.messenger.data.repository.DeviceSettings
import com.matrix.messenger.data.repository.MatrixRepository
import com.matrix.messenger.data.repository.SessionStore
import com.matrix.messenger.i18n.AppLanguage
import com.matrix.messenger.i18n.Localization
import com.matrix.messenger.i18n.currentStrings
import com.matrix.messenger.i18n.withDetail
import com.matrix.messenger.platform.MediaDeviceInfo
import com.matrix.messenger.platform.logError
import com.matrix.messenger.platform.listAudioInputDevices
import com.matrix.messenger.platform.listVideoInputDevices
import com.matrix.messenger.ui.chat.ChatDisplayManager
import com.matrix.messenger.ui.chat.MessageFontSize
import com.matrix.messenger.ui.theme.ThemeManager
import com.matrix.messenger.ui.theme.ThemeMode
import com.matrix.messenger.ui.theme.ThemePalette
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val user: MatrixUser? = null,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val themePalette: ThemePalette = ThemePalette.DEFAULT,
    /** The size of the text of the messages. */
    val messageFontSize: MessageFontSize = MessageFontSize.NORMAL,
    /** The messages live in a bubble. */
    val messageBubbles: Boolean = true,
    /** Show unread counter badges in the chat list. */
    val showUnreadCounts: Boolean = true,
    /** Dense chat-list rows. */
    val compactChatList: Boolean = false,
    /** Send public read receipts (Element: send read receipts). */
    val sendReadReceipts: Boolean = true,
    /** Show incoming calls and group-call invitations with sound. */
    val callNotificationsEnabled: Boolean = true,
    /** Play a ringtone for incoming calls. */
    val callRingtoneEnabled: Boolean = true,
    /** Vibrate for incoming calls. */
    val callVibrationEnabled: Boolean = true,
    /** Remove the background noise of the microphone in calls. */
    val noiseSuppressionEnabled: Boolean = true,
    /** The images are compressed before they are sent. */
    val compressImages: Boolean = true,
    /** The account the app works with. */
    val activeAccountId: String? = null,
    /** The muted chats are hidden from the chat list. */
    val hideMutedChats: Boolean = false,
    val language: AppLanguage = AppLanguage.RU,
    val featureFlags: Map<FeatureFlag, Boolean> = emptyMap(),
    val notificationsEnabled: Boolean = true,
    /** Link previews: off until the user consents (links leave the device for them). */
    val urlPreviewsEnabled: Boolean = false,
    val displayNameInput: String = "",
    val isSavingName: Boolean = false,
    val audioInputDevices: List<MediaDeviceInfo> = emptyList(),
    val videoDevices: List<MediaDeviceInfo> = emptyList(),
    val selectedAudioInput: String? = null,
    val selectedVideoDevice: String? = null,
    /** Server-side key backup; null when no backup exists. */
    val keyBackupVersion: String? = null,
    /** Background push status (Android); null on desktop. */
    val pushStatus: String? = null,
    /** App lock configured (PIN). */
    val pinEnabled: Boolean = false,
    /** Default notification level applied to newly joined rooms. */
    val defaultNotificationLevel: com.matrix.messenger.data.model.RoomNotificationLevel =
        com.matrix.messenger.data.model.RoomNotificationLevel.ALL_MESSAGES,
    /** Account-wide notification mode (server rules). */
    val accountMode: com.matrix.messenger.data.repository.AccountNotificationMode =
        com.matrix.messenger.data.repository.AccountNotificationMode.ALL_MESSAGES,
    /** Keyword notification rules (content rules). */
    val keywords: List<de.connect2x.trixnity.core.model.push.PushRule.Content> = emptyList(),
    /** Server push rules (debug list). */
    val pushRules: List<com.matrix.messenger.data.repository.PushRuleView> = emptyList(),
    /** Registered pushers (debug list). */
    val pushers: List<com.matrix.messenger.data.repository.PushersView> = emptyList(),
    val pushRulesExpanded: Boolean = false,
    /** Outbound proxy (applied after an app restart). */
    val proxy: ProxySettings? = null,
    val proxyDirty: Boolean = false,
    /** One-shot confirmation for the proxy save. */
    val proxyMessage: String? = null,
    /** Own presence status (status_msg) input + one-shot save confirmation. */
    val isSavingStatus: Boolean = false,
    val statusMessage: String? = null,
    val isLoggingOut: Boolean = false,
    val isDeactivating: Boolean = false,
    val isChangingPassword: Boolean = false,
    val isRemovingIdentifier: Boolean = false,
    /** Third-party identifiers (email / msisdn) bound to the account. */
    val thirdPartyIds: List<com.matrix.messenger.data.model.ThirdPartyId> = emptyList(),
    /** One-shot confirmation for account actions (password change, identifier removal). */
    val accountMessage: String? = null,
    val isSavingPin: Boolean = false,
    val isSavingProxy: Boolean = false,
    val isSavingNotifications: Boolean = false,
    val isSavingUrlPreviews: Boolean = false,
    val isSavingNotificationRules: Boolean = false,
    val errorMessage: String? = null
)

sealed interface SettingsEvent {
    data object LoggedOut : SettingsEvent
    data object PinSaved : SettingsEvent
}

private val proxySavedMessage: String get() = currentStrings.proxySavedRestart

class SettingsViewModel(
    private val matrixRepository: MatrixRepository
) : ViewModel() {

    private val appLock: AppLockController = AppLockManager

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()
    private val eventChannel = Channel<SettingsEvent>(Channel.BUFFERED)
    val events = eventChannel.receiveAsFlow()

    init {
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                keyBackupVersion = runCatching { matrixRepository.getKeyBackupStatus() }.getOrNull()?.version
            )
        }
        viewModelScope.launch {
            _uiState.value = _uiState.value.copy(
                pushStatus = runCatching { com.matrix.messenger.platform.pushServiceStatusText() }.getOrNull()
            )
        }
        viewModelScope.launch { loadPushRules() }
        viewModelScope.launch {
            appLock.initialize()
            appLock.state.collect { lock ->
                _uiState.update { it.copy(pinEnabled = lock.enabled) }
                if (lock.error != null) reportError(lock.error)
            }
        }
        viewModelScope.launch {
            attempt(currentStrings.failedToLoadNotificationSettings) {
                val level = matrixRepository.getDefaultNotificationLevel()
                _uiState.update { it.copy(defaultNotificationLevel = level) }
            }
        }
        viewModelScope.launch {
            attempt(currentStrings.failedToLoadProxySettings) {
                val proxy = SessionStore.readProxySettings()
                _uiState.update { it.copy(proxy = proxy) }
            }
        }
        viewModelScope.launch {
            matrixRepository.currentUser.collect { user ->
                _uiState.value = _uiState.value.copy(
                    user = user,
                    displayNameInput = user?.displayName ?: ""
                )
            }
        }
        viewModelScope.launch {
            matrixRepository.accounts.collect { snapshot ->
                _uiState.update { it.copy(activeAccountId = snapshot?.activeAccountId) }
            }
        }
        viewModelScope.launch {
            ThemeManager.mode.collect { mode ->
                _uiState.value = _uiState.value.copy(themeMode = mode)
            }
        }
        viewModelScope.launch {
            ThemeManager.palette.collect { palette ->
                _uiState.value = _uiState.value.copy(themePalette = palette)
            }
        }
        viewModelScope.launch {
            ChatDisplayManager.fontSize.collect { size ->
                _uiState.value = _uiState.value.copy(messageFontSize = size)
            }
        }
        viewModelScope.launch {
            ChatDisplayManager.bubbles.collect { bubbles ->
                _uiState.value = _uiState.value.copy(messageBubbles = bubbles)
            }
        }
        viewModelScope.launch {
            DeviceSettings.showUnreadCounts.collect { enabled ->
                _uiState.update { it.copy(showUnreadCounts = enabled) }
            }
        }
        viewModelScope.launch {
            DeviceSettings.compactChatList.collect { enabled ->
                _uiState.update { it.copy(compactChatList = enabled) }
            }
        }
        viewModelScope.launch {
            DeviceSettings.sendReadReceipts.collect { enabled ->
                _uiState.update { it.copy(sendReadReceipts = enabled) }
            }
        }
        viewModelScope.launch {
            DeviceSettings.callNotifications.collect { enabled ->
                _uiState.update { it.copy(callNotificationsEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            DeviceSettings.callRingtoneEnabled.collect { enabled ->
                _uiState.update { it.copy(callRingtoneEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            DeviceSettings.callVibrationEnabled.collect { enabled ->
                _uiState.update { it.copy(callVibrationEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            DeviceSettings.noiseSuppressionEnabled.collect { enabled ->
                _uiState.update { it.copy(noiseSuppressionEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            DeviceSettings.compressImages.collect { enabled ->
                _uiState.update { it.copy(compressImages = enabled) }
            }
        }
        viewModelScope.launch {
            DeviceSettings.hideMutedChats.collect { enabled ->
                _uiState.update { it.copy(hideMutedChats = enabled) }
            }
        }
        viewModelScope.launch {
            Localization.language.collect { language ->
                _uiState.value = _uiState.value.copy(language = language)
            }
        }
        viewModelScope.launch {
            FeatureFlags.flags.collect { flags ->
                _uiState.value = _uiState.value.copy(featureFlags = flags)
            }
        }
        viewModelScope.launch {
            attempt(currentStrings.failedToLoadNotificationSettings) {
                val enabled = SessionStore.readNotificationsEnabled() ?: true
                _uiState.update { it.copy(notificationsEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            attempt(currentStrings.failedToLoadLinkPreviewSetting) {
                val enabled = SessionStore.readUrlPreviewsEnabled() ?: false
                _uiState.update { it.copy(urlPreviewsEnabled = enabled) }
            }
        }
        viewModelScope.launch {
            // Media devices (desktop: real enumeration; Android: cameras only).
            // A missing/broken camera or camera permission must not crash the whole settings screen.
            attempt(currentStrings.failedToLoadDevices) {
                val audio = listAudioInputDevices()
                val video = listVideoInputDevices()
                val savedAudio = SessionStore.readAudioInputDevice()
                val savedVideo = SessionStore.readVideoDevice()
                _uiState.value = _uiState.value.copy(
                    audioInputDevices = audio,
                    videoDevices = video,
                    // keep the saved selection only if the device is still present
                    selectedAudioInput = savedAudio?.takeIf { saved -> audio.any { it.id == saved } },
                    selectedVideoDevice = savedVideo?.takeIf { saved -> video.any { it.id == saved } }
                )
            }
        }
    }

    fun selectAudioInputDevice(deviceId: String) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveAudioInput) {
                SessionStore.saveAudioInputDevice(deviceId)
                _uiState.update { it.copy(selectedAudioInput = deviceId) }
            }
        }
    }

    fun selectVideoDevice(deviceId: String) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveCamera) {
                SessionStore.saveVideoDevice(deviceId)
                _uiState.update { it.copy(selectedVideoDevice = deviceId) }
            }
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveTheme) { ThemeManager.set(mode) }
        }
    }

    /** Sets the size of the text of the messages. */
    fun setMessageFontSize(size: MessageFontSize) {
        viewModelScope.launch {
            runCatching { ChatDisplayManager.setFontSize(size) }
                .onFailure { _uiState.value = _uiState.value.copy(errorMessage = it.message) }
        }
    }

    /** Sets the layout of the messages: bubbles or plain text. */
    fun setMessageBubbles(enabled: Boolean) {
        viewModelScope.launch {
            runCatching { ChatDisplayManager.setBubbles(enabled) }
                .onFailure { _uiState.value = _uiState.value.copy(errorMessage = it.message) }
        }
    }

    /** Shows or hides the unread counter badges of the chat list. */
    fun setShowUnreadCounts(enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveDeviceSettings) { DeviceSettings.setShowUnreadCounts(enabled) }
        }
    }

    /** Switches the chat list between the usual and the compact rows. */
    fun setCompactChatList(enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveDeviceSettings) { DeviceSettings.setCompactChatList(enabled) }
        }
    }

    /** Turns public read receipts on or off on this device. */
    fun setSendReadReceipts(enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveDeviceSettings) { DeviceSettings.setSendReadReceipts(enabled) }
        }
    }

    /** Turns incoming call notifications (ringing and call invitations) on or off. */
    fun setCallNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveNotificationSettings) { DeviceSettings.setCallNotifications(enabled) }
        }
    }

    /** The ringtone of incoming calls. */
    fun setCallRingtoneEnabled(enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveDeviceSettings) { DeviceSettings.setCallRingtoneEnabled(enabled) }
        }
    }

    /** The vibration of incoming calls. */
    fun setCallVibrationEnabled(enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveDeviceSettings) { DeviceSettings.setCallVibrationEnabled(enabled) }
        }
    }

    /** The noise suppression of the microphone in calls. */
    fun setNoiseSuppressionEnabled(enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveDeviceSettings) { DeviceSettings.setNoiseSuppressionEnabled(enabled) }
        }
    }

    /** The images are compressed before they are sent. */
    fun setCompressImages(enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveDeviceSettings) { DeviceSettings.setCompressImages(enabled) }
        }
    }

    /** The muted chats leave the chat list. */
    fun setHideMutedChats(enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveDeviceSettings) { DeviceSettings.setHideMutedChats(enabled) }
        }
    }

    /** Writes the settings of the device into a file the user can keep. */
    fun exportDeviceSettings() {
        viewModelScope.launch {
            attempt(currentStrings.failedToExportDeviceSettings) {
                val bytes = DeviceSettings.exportBackup()
                check(com.matrix.messenger.platform.exportFile("matrixtalk-settings.json", bytes)) {
                    currentStrings.failedToExportDeviceSettings
                }
                _uiState.update { it.copy(accountMessage = currentStrings.exportReady) }
            }
        }
    }

    /** Applies a backup of the settings of the device to this device. */
    fun importDeviceSettings(filePath: String) {
        viewModelScope.launch {
            attempt(currentStrings.failedToImportDeviceSettings) {
                val bytes = com.matrix.messenger.platform.readFileBytes(filePath)
                val backup = DeviceSettings.importBackup(bytes)
                // The theme and the language own their part of the settings.
                backup.themeMode?.let { mode ->
                    runCatching { ThemeManager.set(ThemeMode.valueOf(mode)) }
                }
                backup.themePalette?.let { palette ->
                    runCatching { ThemeManager.set(ThemePalette.valueOf(palette)) }
                }
                backup.language?.let { code ->
                    runCatching { Localization.setLanguage(AppLanguage.fromCode(code)) }
                }
                backup.messageFontSize?.let { size ->
                    runCatching { ChatDisplayManager.setFontSize(MessageFontSize.valueOf(size)) }
                }
                backup.messageBubbles?.let { bubbles ->
                    runCatching { ChatDisplayManager.setBubbles(bubbles) }
                }
                _uiState.update { it.copy(accountMessage = currentStrings.deviceSettingsImported) }
            }
        }
    }

    fun setThemePalette(palette: ThemePalette) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSavePalette) {
                ThemeManager.set(palette)
                // AMOLED is a dark-only variant: picking it switches the mode to
                // dark, exactly like Telegram's own AMOLED setting.
                if (palette == ThemePalette.TELEGRAM_AMOLED) ThemeManager.set(ThemeMode.DARK)
            }
        }
    }

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveLanguage) { Localization.setLanguage(language) }
        }
    }

    fun setFeatureFlag(flag: FeatureFlag, enabled: Boolean) {
        viewModelScope.launch {
            attempt(currentStrings.failedToSaveFlag) { FeatureFlags.set(flag, enabled) }
        }
    }

    fun updateProxy(proxy: ProxySettings?) {
        _uiState.value = _uiState.value.copy(proxy = proxy, proxyDirty = true)
    }

    fun saveProxy() {
        if (_uiState.value.isSavingProxy) return
        val current = _uiState.value.proxy
        _uiState.update { it.copy(isSavingProxy = true, proxyMessage = null, errorMessage = null) }
        viewModelScope.launch {
            try {
                attempt(currentStrings.failedToSaveProxy) {
                    SessionStore.saveProxySettings(current)
                    _uiState.update {
                        it.copy(proxyDirty = it.proxy != current, proxyMessage = proxySavedMessage)
                    }
                }
            } finally {
                _uiState.update { it.copy(isSavingProxy = false) }
            }
        }
    }

    private suspend fun loadPushRules() {
        attempt(currentStrings.failedToLoadPushRules) {
            val mode = matrixRepository.getAccountNotificationMode()
            val keywords = matrixRepository.getKeywords()
            val rules = matrixRepository.getPushRulesDebug()
            val pushers = matrixRepository.getPushersDebug()
            _uiState.update {
                it.copy(accountMode = mode, keywords = keywords, pushRules = rules, pushers = pushers)
            }
        }
    }

    private fun changeNotificationRule(block: suspend () -> Unit) {
        if (_uiState.value.isSavingNotificationRules) return
        _uiState.update { it.copy(isSavingNotificationRules = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                attempt(currentStrings.failedToChangeNotificationSettings) { block() }
            } finally {
                _uiState.update { it.copy(isSavingNotificationRules = false) }
            }
        }
    }

    fun setAccountMode(mode: com.matrix.messenger.data.repository.AccountNotificationMode) {
        changeNotificationRule {
            matrixRepository.setAccountNotificationMode(mode)
            _uiState.update { it.copy(accountMode = mode) }
            loadPushRules()
        }
    }

    fun addKeyword(keyword: String) {
        if (keyword.isBlank()) return
        changeNotificationRule {
            matrixRepository.addKeyword(keyword.trim())
            loadPushRules()
        }
    }

    fun removeKeyword(ruleId: String) {
        changeNotificationRule {
            matrixRepository.removeKeyword(ruleId)
            loadPushRules()
        }
    }

    fun toggleRule(kind: de.connect2x.trixnity.core.model.push.PushRuleKind, ruleId: String, enabled: Boolean) {
        changeNotificationRule {
            matrixRepository.setRuleEnabled(kind, ruleId, enabled)
            loadPushRules()
        }
    }

    fun togglePushRulesExpanded() {
        _uiState.update { it.copy(pushRulesExpanded = !it.pushRulesExpanded) }
    }

    fun setDefaultNotificationLevel(level: com.matrix.messenger.data.model.RoomNotificationLevel) {
        changeNotificationRule {
            matrixRepository.setDefaultNotificationLevel(level)
            _uiState.update { it.copy(defaultNotificationLevel = level) }
        }
    }

    fun setPin(pin: String, oldPin: String? = null) = changePinSettings { appLock.setPin(pin, oldPin) }
    fun changePin(oldPin: String, newPin: String) = changePinSettings { appLock.changePin(oldPin, newPin) }
    fun clearPin(oldPin: String) = changePinSettings { appLock.disablePin(oldPin) }

    private fun changePinSettings(block: suspend () -> PinOperationResult) {
        if (_uiState.value.isSavingPin) return
        _uiState.update { it.copy(isSavingPin = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                when (val result = block()) {
                    PinOperationResult.Success -> eventChannel.send(SettingsEvent.PinSaved)
                    PinOperationResult.WrongPin -> reportError(currentStrings.wrongPin)
                    is PinOperationResult.Throttled -> reportError(currentStrings.tooManyAttempts)
                    is PinOperationResult.Error -> reportError(result.message)
                }
            } finally {
                _uiState.update { it.copy(isSavingPin = false) }
            }
        }
    }

    fun logout() {
        if (_uiState.value.isLoggingOut) return
        _uiState.update { it.copy(isLoggingOut = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                attempt(currentStrings.failedToLogoutTryAgain) {
                    matrixRepository.logout()
                    eventChannel.send(SettingsEvent.LoggedOut)
                }
            } finally {
                _uiState.update { it.copy(isLoggingOut = false) }
            }
        }
    }

    /**
     * Permanently deactivates the account (irreversible, POST /account/deactivate).
     * On success emits the same [SettingsEvent.LoggedOut] as the logout flow so
     * navigation resets to the login screen.
     */
    fun deactivateAccount(eraseData: Boolean, password: String) {
        if (_uiState.value.isDeactivating) return
        _uiState.update { it.copy(isDeactivating = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                attempt(currentStrings.failedToDeactivateTryAgain) {
                    matrixRepository.deactivateAccount(eraseData) { password }
                    eventChannel.send(SettingsEvent.LoggedOut)
                }
            } finally {
                _uiState.update { it.copy(isDeactivating = false) }
            }
        }
    }

    /**
     * Changes the account password (UIA walks with the current password).
     * With [logoutDevices] the session is invalidated server-side: emits the
     * same [SettingsEvent.LoggedOut] as the logout flow so navigation resets.
     */
    fun changePassword(newPassword: String, currentPassword: String, logoutDevices: Boolean) {
        if (_uiState.value.isChangingPassword) return
        _uiState.update { it.copy(isChangingPassword = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                attempt(currentStrings.failedToChangePasswordTryAgain) {
                    matrixRepository.changePassword(
                        newPassword = newPassword,
                        currentPasswordProvider = { currentPassword },
                        logoutDevices = logoutDevices
                    )
                    if (logoutDevices) {
                        eventChannel.send(SettingsEvent.LoggedOut)
                    } else {
                        _uiState.update { it.copy(accountMessage = currentStrings.passwordChanged) }
                    }
                }
            } finally {
                _uiState.update { it.copy(isChangingPassword = false) }
            }
        }
    }

    /** Loads the account's third-party identifiers (for the Email и телефон dialog). */
    fun loadThirdPartyIdentifiers() {
        viewModelScope.launch {
            attempt(currentStrings.failedToLoadLinkedAddresses) {
                val ids = matrixRepository.getThirdPartyIdentifiers()
                _uiState.update { it.copy(thirdPartyIds = ids) }
            }
        }
    }

    fun removeThirdPartyIdentifier(address: String) {
        if (_uiState.value.isRemovingIdentifier) return
        _uiState.update { it.copy(isRemovingIdentifier = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                attempt(currentStrings.failedToUnlinkAddress) {
                    matrixRepository.removeThirdPartyIdentifier(address)
                    val ids = matrixRepository.getThirdPartyIdentifiers()
                    _uiState.update { it.copy(thirdPartyIds = ids, accountMessage = currentStrings.redactionReason) }
                }
            } finally {
                _uiState.update { it.copy(isRemovingIdentifier = false) }
            }
        }
    }

    fun consumeAccountMessage() {
        if (_uiState.value.accountMessage != null) {
            _uiState.value = _uiState.value.copy(accountMessage = null)
        }
    }

    fun consumeProxyMessage() {
        if (_uiState.value.proxyMessage != null) {
            _uiState.value = _uiState.value.copy(proxyMessage = null)
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        if (_uiState.value.isSavingNotifications) return
        _uiState.update { it.copy(isSavingNotifications = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                attempt(currentStrings.failedToSaveNotificationSettings) {
                    matrixRepository.setNotificationsEnabled(enabled)
                    _uiState.update { it.copy(notificationsEnabled = enabled) }
                }
            } finally {
                _uiState.update { it.copy(isSavingNotifications = false) }
            }
        }
    }

    /** The privacy switch of link previews: off means no link leaves the device. */
    fun setUrlPreviewsEnabled(enabled: Boolean) {
        if (_uiState.value.isSavingUrlPreviews) return
        _uiState.update { it.copy(isSavingUrlPreviews = true, errorMessage = null) }
        viewModelScope.launch {
            try {
                attempt(currentStrings.failedToSaveLinkPreviewSetting) {
                    SessionStore.saveUrlPreviewsEnabled(enabled)
                    _uiState.update { it.copy(urlPreviewsEnabled = enabled) }
                }
            } finally {
                _uiState.update { it.copy(isSavingUrlPreviews = false) }
            }
        }
    }

    fun consumeError() { _uiState.update { it.copy(errorMessage = null) } }

    private fun reportError(message: String) { _uiState.update { it.copy(errorMessage = message) } }

    private suspend fun attempt(message: String, block: suspend () -> Unit): Boolean = try {
        block()
        true
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (t: Exception) {
        logError("Settings", message, t)
        reportError(message)
        false
    }

    fun onDisplayNameChange(value: String) {
        _uiState.value = _uiState.value.copy(displayNameInput = value)
    }

    fun saveDisplayName() {
        val name = _uiState.value.displayNameInput.trim()
        if (name.isBlank()) return
        _uiState.value = _uiState.value.copy(isSavingName = true)
        viewModelScope.launch {
            try {
                attempt(currentStrings.failedToSaveName) { matrixRepository.setDisplayName(name) }
            } finally {
                _uiState.update { it.copy(isSavingName = false) }
            }
        }
    }

    /** Sets the own presence status_msg (empty string clears it). */
    fun setOwnStatus(text: String) {
        if (_uiState.value.isSavingStatus) return
        _uiState.update { it.copy(isSavingStatus = true, statusMessage = null) }
        viewModelScope.launch {
            try {
                runCatching { matrixRepository.setOwnStatus(text.ifBlank { null }) }
                    .onSuccess { _uiState.update { it.copy(statusMessage = currentStrings.statusUpdated) } }
                    .onFailure { e ->
                        _uiState.update {
                            it.copy(statusMessage = currentStrings.withDetail(currentStrings.failedToSaveStatusPrefix, e.message))
                        }
                    }
            } finally {
                _uiState.update { it.copy(isSavingStatus = false) }
            }
        }
    }

    fun consumeStatusMessage() {
        if (_uiState.value.statusMessage != null) {
            _uiState.value = _uiState.value.copy(statusMessage = null)
        }
    }

    fun uploadAvatar(filePath: String, mimeType: String) {
        viewModelScope.launch {
            attempt(currentStrings.failedToUploadAvatar) { matrixRepository.uploadAvatar(filePath, mimeType) }
        }
    }
}
