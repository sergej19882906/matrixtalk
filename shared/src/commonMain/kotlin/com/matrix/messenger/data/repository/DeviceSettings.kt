package com.matrix.messenger.data.repository

import com.matrix.messenger.data.model.CallHistoryEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.Json

/** Sort mode of the chat list (Element style). */
enum class ChatSortMode {
    /** Newest message first. */
    ACTIVITY,

    /** Rooms with unread messages first. */
    UNREAD,

    /** Alphabetically by the display name. */
    NAME;

    companion object {
        fun fromStored(value: String?): ChatSortMode =
            entries.firstOrNull { it.name == value } ?: ACTIVITY
    }
}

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

    /** Unsent composer drafts per room id. */
    private val _chatDrafts = MutableStateFlow<Map<String, String>>(emptyMap())
    val chatDrafts: StateFlow<Map<String, String>> = _chatDrafts.asStateFlow()

    /** Rooms the user archived (hidden from the main chat list). */
    private val _archivedRooms = MutableStateFlow<Set<String>>(emptySet())
    val archivedRooms: StateFlow<Set<String>> = _archivedRooms.asStateFlow()

    /** Rooms the user pinned to the top of the chat list. */
    private val _pinnedRooms = MutableStateFlow<Set<String>>(emptySet())
    val pinnedRooms: StateFlow<Set<String>> = _pinnedRooms.asStateFlow()

    /** Muted rooms are hidden from the chat list. */
    private val _hideMutedChats = MutableStateFlow(false)
    val hideMutedChats: StateFlow<Boolean> = _hideMutedChats.asStateFlow()

    /** Sort mode of the chat list. */
    private val _chatSortMode = MutableStateFlow(ChatSortMode.ACTIVITY)
    val chatSortMode: StateFlow<ChatSortMode> = _chatSortMode.asStateFlow()

    /** Finished and missed calls of this device (newest first). */
    private val _callHistory = MutableStateFlow<List<CallHistoryEntry>>(emptyList())
    val callHistory: StateFlow<List<CallHistoryEntry>> = _callHistory.asStateFlow()

    /** Ringtone of incoming calls. */
    private val _callRingtone = MutableStateFlow(true)
    val callRingtoneEnabled: StateFlow<Boolean> = _callRingtone.asStateFlow()

    /** Vibration of incoming calls. */
    private val _callVibration = MutableStateFlow(true)
    val callVibrationEnabled: StateFlow<Boolean> = _callVibration.asStateFlow()

    /** Noise suppression of the microphone in calls. */
    private val _noiseSuppression = MutableStateFlow(true)
    val noiseSuppressionEnabled: StateFlow<Boolean> = _noiseSuppression.asStateFlow()

    /** The images are compressed before they are sent. */
    private val _compressImages = MutableStateFlow(true)
    val compressImages: StateFlow<Boolean> = _compressImages.asStateFlow()

    /** Reads the settings of the device. */
    suspend fun load() {
        _sendReadReceipts.value = runCatching { SessionStore.readSendReadReceipts() ?: true }.getOrDefault(true)
        _callNotifications.value = runCatching { SessionStore.readCallNotificationsEnabled() ?: true }.getOrDefault(true)
        _showUnreadCounts.value = runCatching { SessionStore.readShowUnreadCounts() ?: true }.getOrDefault(true)
        _compactChatList.value = runCatching { SessionStore.readCompactChatList() ?: false }.getOrDefault(false)
        _chatDrafts.value = runCatching { SessionStore.readChatDrafts() }.getOrDefault(emptyMap())
        _archivedRooms.value = runCatching { SessionStore.readArchivedRooms() }.getOrDefault(emptyList()).toSet()
        _pinnedRooms.value = runCatching { SessionStore.readPinnedRooms() }.getOrDefault(emptyList()).toSet()
        _hideMutedChats.value = runCatching { SessionStore.readHideMutedChats() ?: false }.getOrDefault(false)
        _chatSortMode.value = runCatching { ChatSortMode.fromStored(SessionStore.readChatSortMode()) }
            .getOrDefault(ChatSortMode.ACTIVITY)
        _callHistory.value = runCatching { SessionStore.readCallHistory() }.getOrDefault(emptyList())
        _callRingtone.value = runCatching { SessionStore.readCallRingtoneEnabled() ?: true }.getOrDefault(true)
        _callVibration.value = runCatching { SessionStore.readCallVibrationEnabled() ?: true }.getOrDefault(true)
        _noiseSuppression.value = runCatching { SessionStore.readNoiseSuppressionEnabled() ?: true }
            .getOrDefault(true)
        _compressImages.value = runCatching { SessionStore.readCompressImages() ?: true }.getOrDefault(true)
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

    /** Stores the unsent text of the composer of a room (empty text = no draft). */
    suspend fun setChatDraft(roomId: String, text: String) {
        val trimmed = text.take(4000)
        val current = _chatDrafts.value.toMutableMap()
        if (trimmed.isBlank()) current.remove(roomId) else current[roomId] = trimmed
        _chatDrafts.value = current
        runCatching { SessionStore.saveChatDrafts(current) }
    }

    /** Removes the draft of a room (the message was sent). */
    suspend fun clearChatDraft(roomId: String) {
        if (roomId !in _chatDrafts.value) return
        setChatDraft(roomId, "")
    }

    /** Archives a room or brings it back to the chat list. */
    suspend fun setRoomArchived(roomId: String, archived: Boolean) {
        val current = _archivedRooms.value.toMutableSet()
        if (archived) current.add(roomId) else current.remove(roomId)
        _archivedRooms.value = current
        runCatching { SessionStore.saveArchivedRooms(current.toList()) }
    }

    /** Pins a room to the top of the chat list or unpins it. */
    suspend fun setRoomPinned(roomId: String, pinned: Boolean) {
        val current = _pinnedRooms.value.toMutableSet()
        if (pinned) current.add(roomId) else current.remove(roomId)
        _pinnedRooms.value = current
        runCatching { SessionStore.savePinnedRooms(current.toList()) }
    }

    suspend fun setHideMutedChats(enabled: Boolean) {
        SessionStore.saveHideMutedChats(enabled)
        _hideMutedChats.value = enabled
    }

    suspend fun setChatSortMode(mode: ChatSortMode) {
        SessionStore.saveChatSortMode(mode.name)
        _chatSortMode.value = mode
    }

    /** Adds a finished (or missed) call to the history of the device. */
    suspend fun addCallHistory(entry: CallHistoryEntry) {
        val updated = (listOf(entry) + _callHistory.value.filterNot { it.callId == entry.callId })
            .take(CALL_HISTORY_LIMIT)
        _callHistory.value = updated
        runCatching { SessionStore.saveCallHistory(updated) }
    }

    /** Removes every call of the history. */
    suspend fun clearCallHistory() {
        _callHistory.value = emptyList()
        runCatching { SessionStore.saveCallHistory(emptyList()) }
    }

    suspend fun setCallRingtoneEnabled(enabled: Boolean) {
        SessionStore.saveCallRingtoneEnabled(enabled)
        _callRingtone.value = enabled
    }

    suspend fun setCallVibrationEnabled(enabled: Boolean) {
        SessionStore.saveCallVibrationEnabled(enabled)
        _callVibration.value = enabled
    }

    suspend fun setNoiseSuppressionEnabled(enabled: Boolean) {
        SessionStore.saveNoiseSuppressionEnabled(enabled)
        _noiseSuppression.value = enabled
    }

    suspend fun setCompressImages(enabled: Boolean) {
        SessionStore.saveCompressImages(enabled)
        _compressImages.value = enabled
    }

    /**
     * The settings of the device as a backup: the user can move them to another
     * device (the file holds no credentials of an account).
     */
    suspend fun exportBackup(): ByteArray {
        val backup = DeviceSettingsBackup(
            language = SessionStore.readLanguage(),
            themeMode = SessionStore.readThemeMode(),
            themePalette = SessionStore.readThemePalette(),
            messageFontSize = SessionStore.readMessageFontSize(),
            messageBubbles = SessionStore.readMessageBubbles(),
            sendReadReceipts = SessionStore.readSendReadReceipts(),
            callNotificationsEnabled = SessionStore.readCallNotificationsEnabled(),
            showUnreadCounts = SessionStore.readShowUnreadCounts(),
            compactChatList = SessionStore.readCompactChatList(),
            hideMutedChats = SessionStore.readHideMutedChats(),
            chatSortMode = SessionStore.readChatSortMode(),
            callRingtoneEnabled = SessionStore.readCallRingtoneEnabled(),
            callVibrationEnabled = SessionStore.readCallVibrationEnabled(),
            noiseSuppressionEnabled = SessionStore.readNoiseSuppressionEnabled(),
            compressImages = SessionStore.readCompressImages(),
            urlPreviewsEnabled = SessionStore.readUrlPreviewsEnabled(),
            notificationsEnabled = SessionStore.readNotificationsEnabled(),
            archivedRooms = SessionStore.readArchivedRooms(),
            pinnedRooms = SessionStore.readPinnedRooms(),
            chatDrafts = SessionStore.readChatDrafts(),
        )
        return backupJson.encodeToString(DeviceSettingsBackup.serializer(), backup).encodeToByteArray()
    }

    /**
     * Applies a backup to the settings of the device and returns it.
     *
     * The theme, the palette, the language and the size of the text are applied
     * by their managers (they own their part of the settings), so the caller
     * has to hand them over to them.
     */
    suspend fun importBackup(bytes: ByteArray): DeviceSettingsBackup {
        val backup = backupJson.decodeFromString(
            DeviceSettingsBackup.serializer(),
            bytes.decodeToString()
        )
        backup.sendReadReceipts?.let { SessionStore.saveSendReadReceipts(it) }
        backup.callNotificationsEnabled?.let { SessionStore.saveCallNotificationsEnabled(it) }
        backup.showUnreadCounts?.let { SessionStore.saveShowUnreadCounts(it) }
        backup.compactChatList?.let { SessionStore.saveCompactChatList(it) }
        backup.hideMutedChats?.let { SessionStore.saveHideMutedChats(it) }
        backup.chatSortMode?.let { SessionStore.saveChatSortMode(it) }
        backup.callRingtoneEnabled?.let { SessionStore.saveCallRingtoneEnabled(it) }
        backup.callVibrationEnabled?.let { SessionStore.saveCallVibrationEnabled(it) }
        backup.noiseSuppressionEnabled?.let { SessionStore.saveNoiseSuppressionEnabled(it) }
        backup.compressImages?.let { SessionStore.saveCompressImages(it) }
        backup.urlPreviewsEnabled?.let { SessionStore.saveUrlPreviewsEnabled(it) }
        backup.notificationsEnabled?.let { SessionStore.saveNotificationsEnabled(it) }
        backup.archivedRooms?.let { SessionStore.saveArchivedRooms(it) }
        backup.pinnedRooms?.let { SessionStore.savePinnedRooms(it) }
        backup.chatDrafts?.let { SessionStore.saveChatDrafts(it) }
        // The values that are shown by the app are updated at once.
        _sendReadReceipts.value = backup.sendReadReceipts ?: _sendReadReceipts.value
        _callNotifications.value = backup.callNotificationsEnabled ?: _callNotifications.value
        _showUnreadCounts.value = backup.showUnreadCounts ?: _showUnreadCounts.value
        _compactChatList.value = backup.compactChatList ?: _compactChatList.value
        _hideMutedChats.value = backup.hideMutedChats ?: _hideMutedChats.value
        _chatSortMode.value = ChatSortMode.fromStored(backup.chatSortMode ?: _chatSortMode.value.name)
        _callRingtone.value = backup.callRingtoneEnabled ?: _callRingtone.value
        _callVibration.value = backup.callVibrationEnabled ?: _callVibration.value
        _noiseSuppression.value = backup.noiseSuppressionEnabled ?: _noiseSuppression.value
        _compressImages.value = backup.compressImages ?: _compressImages.value
        _archivedRooms.value = backup.archivedRooms?.toSet() ?: _archivedRooms.value
        _pinnedRooms.value = backup.pinnedRooms?.toSet() ?: _pinnedRooms.value
        _chatDrafts.value = backup.chatDrafts ?: _chatDrafts.value
        return backup
    }

    /** The JSON of the backups (stable, so the files stay comparable). */
    private val backupJson = Json { prettyPrint = true; ignoreUnknownKeys = true }

    /** Updates the in-memory values for tests without touching settings.json. */
    internal fun setForTests(
        sendReadReceipts: Boolean? = null,
        callNotifications: Boolean? = null,
        showUnreadCounts: Boolean? = null,
        compactChatList: Boolean? = null,
        chatDrafts: Map<String, String>? = null,
        archivedRooms: Set<String>? = null,
        pinnedRooms: Set<String>? = null,
        hideMutedChats: Boolean? = null,
        chatSortMode: ChatSortMode? = null,
        callHistory: List<CallHistoryEntry>? = null,
        callRingtoneEnabled: Boolean? = null,
        callVibrationEnabled: Boolean? = null,
        noiseSuppressionEnabled: Boolean? = null,
        compressImages: Boolean? = null,
    ) {
        sendReadReceipts?.let { _sendReadReceipts.value = it }
        callNotifications?.let { _callNotifications.value = it }
        showUnreadCounts?.let { _showUnreadCounts.value = it }
        compactChatList?.let { _compactChatList.value = it }
        chatDrafts?.let { _chatDrafts.value = it }
        archivedRooms?.let { _archivedRooms.value = it }
        pinnedRooms?.let { _pinnedRooms.value = it }
        hideMutedChats?.let { _hideMutedChats.value = it }
        chatSortMode?.let { _chatSortMode.value = it }
        callHistory?.let { _callHistory.value = it }
        callRingtoneEnabled?.let { _callRingtone.value = it }
        callVibrationEnabled?.let { _callVibration.value = it }
        noiseSuppressionEnabled?.let { _noiseSuppression.value = it }
        compressImages?.let { _compressImages.value = it }
    }

    /** The history of the calls is capped: an old device must not grow forever. */
    private const val CALL_HISTORY_LIMIT = 100
}
