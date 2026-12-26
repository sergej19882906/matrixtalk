package com.matrix.messenger.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Device-level privacy, call and chat-list preferences.
 *
 * They live in settings.json next to the theme and the message layout: they
 * belong to the device and not to the Matrix account.
 */
object DeviceSettings {
    private val _sendReadReceipts = MutableStateFlow(true)
    /** Send public m.read receipts to the room (Element: send read receipts). */
    val sendReadReceipts: StateFlow<Boolean> = _sendReadReceipts.asStateFlow()

    private val _callNotifications = MutableStateFlow(true)
    /** Show incoming calls and group-call invitations with sound. */
    val callNotifications: StateFlow<Boolean> = _callNotifications.asStateFlow()

    private val _showUnreadCounts = MutableStateFlow(true)
    /** Show the unread counter badges in the chat list. */
    val showUnreadCounts: StateFlow<Boolean> = _showUnreadCounts.asStateFlow()

    private val _compactChatList = MutableStateFlow(false)
    /** Dense chat-list rows: smaller avatars and less vertical space. */
    val compactChatList: StateFlow<Boolean> = _compactChatList.asStateFlow()

    /** Reads the settings of the device. */
    suspend fun load() {
        _sendReadReceipts.value = runCatching { SessionStore.readSendReadReceipts() ?: true }.getOrDefault(true)
        _callNotifications.value = runCatching { SessionStore.readCallNotificationsEnabled() ?: true }.getOrDefault(true)
        _showUnreadCounts.value = runCatching { SessionStore.readShowUnreadCounts() ?: true }.getOrDefault(true)
        _compactChatList.value = runCatching { SessionStore.readCompactChatList() ?: false }.getOrDefault(false)
    }

    suspend fun setSendReadReceipts(enabled: Boolean) {
        SessionStore.saveSendReadReceipts(enabled)
        _sendReadReceipts.value = enabled
    }

    suspend fun setCallNotifications(enabled: Boolean) {
        SessionStore.saveCallNotificationsEnabled(enabled)
        _callNotifications.value = enabled
    }

    suspend fun setShowUnreadCounts(enabled: Boolean) {
        SessionStore.saveShowUnreadCounts(enabled)
        _showUnreadCounts.value = enabled
    }

    suspend fun setCompactChatList(enabled: Boolean) {
        SessionStore.saveCompactChatList(enabled)
        _compactChatList.value = enabled
    }

    /** Updates the in-memory values for tests without touching settings.json. */
    internal fun setForTests(
        sendReadReceipts: Boolean? = null,
        callNotifications: Boolean? = null,
        showUnreadCounts: Boolean? = null,
        compactChatList: Boolean? = null,
    ) {
        sendReadReceipts?.let { _sendReadReceipts.value = it }
        callNotifications?.let { _callNotifications.value = it }
        showUnreadCounts?.let { _showUnreadCounts.value = it }
        compactChatList?.let { _compactChatList.value = it }
    }
}
