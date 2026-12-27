package com.matrix.messenger.data.repository

import com.matrix.messenger.data.model.CallHistoryEntry
import com.matrix.messenger.data.model.ProxySettings
import com.matrix.messenger.platform.readFileBytesIfExists
import com.matrix.messenger.platform.sessionStorePath
import com.matrix.messenger.platform.writeFileBytesAtomic
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Production preferences. PIN locking protects the UI, not this unencrypted JSON file. */
object SessionStore : SessionPreferencesStore(
    path = { sessionStorePath().removeSuffix("session.preferences_pb") + "settings.json" },
    reader = ::readFileBytesIfExists,
    atomicWriter = ::writeFileBytesAtomic,
    legacyReader = {
        try {
            LegacyDataStore.readSession()?.let {
                Session(it.homeServer, it.userId, it.deviceId, it.accessToken)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Throwable) {
            // Read-only, best-effort migration also tolerates missing desktop Unsafe.
            null
        }
    }
) {
    data class Session(
        val homeServer: String,
        val userId: String,
        val deviceId: String,
        val accessToken: String
    )
}

@Serializable
data class StoredPinState(
    val credential: String? = null,
    val failedAttempts: Int = 0,
    val retryAtEpochMillis: Long = 0
)

/** Injectable storage for tests; all reads and read-modify-writes share one mutex. */
open class SessionPreferencesStore(
    private val path: () -> String,
    private val reader: (String) -> ByteArray?,
    private val atomicWriter: (String, ByteArray) -> Unit,
    private val legacyReader: suspend () -> SessionStore.Session? = { null },
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {
    @Serializable
    private data class StoredPrefs(
        val homeServer: String? = null,
        val userId: String? = null,
        val deviceId: String? = null,
        val accessToken: String? = null,
        val themeMode: String? = null,
        val themePalette: String? = null,
        val notificationsEnabled: Boolean? = null,
        val videoDevice: String? = null,
        val audioInputDevice: String? = null,
        val mutedRooms: List<String>? = null,
        val roomNotificationLevels: Map<String, String>? = null,
        val recentReactions: List<String>? = null,
        // Keep the legacy field name so existing SHA-256 credentials still load.
        val pinHash: String? = null,
        val pinFailedAttempts: Int = 0,
        val pinRetryAtEpochMillis: Long = 0,
        val defaultNotificationLevel: String? = null,
        val proxyType: String? = null,
        val proxyHost: String? = null,
        val proxyPort: Int? = null,
        val proxyUsername: String? = null,
        val proxyPassword: String? = null,
        val language: String? = null,
        val featureFlags: Map<String, Boolean>? = null,
        val urlPreviewsEnabled: Boolean? = null,
        val messageFontSize: String? = null,
        val messageBubbles: Boolean? = null,
        val sendReadReceipts: Boolean? = null,
        val callNotificationsEnabled: Boolean? = null,
        val showUnreadCounts: Boolean? = null,
        val compactChatList: Boolean? = null,
        /** Unsent message drafts per room id. */
        val chatDrafts: Map<String, String>? = null,
        /** Rooms archived by the user (hidden from the main chat list). */
        val archivedRooms: List<String>? = null,
        /** Rooms pinned to the top of the chat list. */
        val pinnedRooms: List<String>? = null,
        /** Muted rooms are hidden from the chat list. */
        val hideMutedChats: Boolean? = null,
        /** Sort mode of the chat list (activity / unread / name). */
        val chatSortMode: String? = null,
        /** Finished and missed calls of this device. */
        val callHistory: List<CallHistoryEntry>? = null,
        /** Ringtone of incoming calls. */
        val callRingtoneEnabled: Boolean? = null,
        /** Vibration of incoming calls. */
        val callVibrationEnabled: Boolean? = null,
        /** Noise suppression of the microphone in calls. */
        val noiseSuppressionEnabled: Boolean? = null,
        /** The images are compressed before they are sent. */
        val compressImages: Boolean? = null
    ) {
        fun pinState() = StoredPinState(pinHash, pinFailedAttempts, pinRetryAtEpochMillis)

        fun session(): SessionStore.Session? =
            if (homeServer != null && userId != null && deviceId != null && accessToken != null) {
                SessionStore.Session(homeServer, userId, deviceId, accessToken)
            } else null
    }

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private var cache: StoredPrefs? = null
    private val _pinState = MutableStateFlow<StoredPinState?>(null)
    /** null means not loaded yet, not "PIN disabled". Published only after successful I/O. */
    val pinState: StateFlow<StoredPinState?> = _pinState.asStateFlow()

    // These helpers are only called with mutex held. A corrupt/unreadable current file
    // must never silently become empty preferences and overwrite the saved session/PIN.
    private suspend fun load(): StoredPrefs {
        cache?.let { return it }
        val bytes = withContext(ioDispatcher) { reader(path()) }
        val prefs = if (bytes != null) {
            json.decodeFromString<StoredPrefs>(bytes.decodeToString())
        } else {
            legacyReader()?.let {
                StoredPrefs(it.homeServer, it.userId, it.deviceId, it.accessToken)
            } ?: StoredPrefs()
        }
        cache = prefs
        _pinState.value = prefs.pinState()
        return prefs
    }

    private suspend fun save(prefs: StoredPrefs) {
        val bytes = json.encodeToString(StoredPrefs.serializer(), prefs).encodeToByteArray()
        // The writer commits by atomic replacement or throws, leaving the old file intact.
        // Once replacement begins, finish the commit and cache publication even if
        // the caller is cancelled; otherwise disk and the in-process snapshot diverge.
        withContext(ioDispatcher + NonCancellable) {
            atomicWriter(path(), bytes)
            cache = prefs
            _pinState.value = prefs.pinState()
        }
    }

    /**
     * Session written by versions before multi-account, null after the migration: credentials
     * live in [AccountRegistry]. The pre-v1.14.4 DataStore is consulted only when this file
     * does not exist.
     */
    suspend fun readLegacySession(): SessionStore.Session? = mutex.withLock { load().session() }

    // Notification preferences of the single-account era; AccountsMigration copies them
    // into the per-account AccountPreferencesStore.
    suspend fun readLegacyMutedRooms(): List<String> = mutex.withLock { load().mutedRooms.orEmpty() }
    suspend fun readLegacyRoomNotificationLevels(): Map<String, String> =
        mutex.withLock { load().roomNotificationLevels.orEmpty() }
    suspend fun readLegacyDefaultNotificationLevel(): String? =
        mutex.withLock { load().defaultNotificationLevel }

    /** Drops what moved into the account registry; preferences and app-lock configuration stay. */
    suspend fun clearLegacyAccountData() = mutex.withLock {
        save(load().copy(homeServer = null, deviceId = null, userId = null, accessToken = null,
            mutedRooms = null, roomNotificationLevels = null, defaultNotificationLevel = null))
    }

    suspend fun clear() = mutex.withLock { save(StoredPrefs()) }
    suspend fun readThemeMode(): String? = mutex.withLock { load().themeMode }
    suspend fun saveThemeMode(mode: String) = mutex.withLock { save(load().copy(themeMode = mode)) }
    suspend fun readThemePalette(): String? = mutex.withLock { load().themePalette }
    suspend fun saveThemePalette(palette: String) = mutex.withLock { save(load().copy(themePalette = palette)) }
    /** null = never configured (treated as enabled). */
    suspend fun readNotificationsEnabled(): Boolean? = mutex.withLock { load().notificationsEnabled }
    suspend fun saveNotificationsEnabled(enabled: Boolean) = mutex.withLock {
        save(load().copy(notificationsEnabled = enabled))
    }
    /**
     * Whether links may be sent to the homeserver for a preview. null = never
     * configured, treated as off: a link leaves the device only with consent.
     */
    suspend fun readUrlPreviewsEnabled(): Boolean? = mutex.withLock { load().urlPreviewsEnabled }
    suspend fun saveUrlPreviewsEnabled(enabled: Boolean) = mutex.withLock {
        save(load().copy(urlPreviewsEnabled = enabled))
    }
    suspend fun readVideoDevice(): String? = mutex.withLock { load().videoDevice }
    suspend fun saveVideoDevice(device: String) = mutex.withLock { save(load().copy(videoDevice = device)) }
    suspend fun readAudioInputDevice(): String? = mutex.withLock { load().audioInputDevice }
    suspend fun saveAudioInputDevice(device: String) = mutex.withLock {
        save(load().copy(audioInputDevice = device))
    }
    suspend fun readPinHash(): String? = mutex.withLock { load().pinHash }
    suspend fun readPinState(): StoredPinState = mutex.withLock { load().pinState() }
    suspend fun savePinHash(hash: String?) = mutex.withLock {
        save(load().copy(pinHash = hash, pinFailedAttempts = 0, pinRetryAtEpochMillis = 0))
    }
    suspend fun savePinState(state: StoredPinState) = mutex.withLock {
        require(state.failedAttempts >= 0 && state.retryAtEpochMillis >= 0)
        save(load().copy(pinHash = state.credential, pinFailedAttempts = state.failedAttempts,
            pinRetryAtEpochMillis = state.retryAtEpochMillis))
    }
    suspend fun readProxySettings(): ProxySettings? = mutex.withLock {
        val prefs = load()
        val type = prefs.proxyType?.let { t ->
            com.matrix.messenger.data.model.ProxyType.entries.firstOrNull { it.name == t }
        }
        if (type == null || prefs.proxyHost == null || prefs.proxyPort == null) null
        else ProxySettings(type, prefs.proxyHost, prefs.proxyPort, prefs.proxyUsername, prefs.proxyPassword)
    }
    suspend fun saveProxySettings(settings: ProxySettings?) = mutex.withLock {
        save(load().copy(proxyType = settings?.type?.name, proxyHost = settings?.host,
            proxyPort = settings?.port, proxyUsername = settings?.username, proxyPassword = settings?.password))
    }
    suspend fun readRecentReactions(): List<String> = mutex.withLock { load().recentReactions.orEmpty() }
    suspend fun saveRecentReactions(reactions: List<String>) = mutex.withLock {
        save(load().copy(recentReactions = reactions))
    }
    /** The size of the text of the messages; null = the usual one. */
    suspend fun readMessageFontSize(): String? = mutex.withLock { load().messageFontSize }
    suspend fun saveMessageFontSize(size: String) = mutex.withLock {
        save(load().copy(messageFontSize = size))
    }

    /** Whether the messages live in a bubble; null = they do. */
    suspend fun readMessageBubbles(): Boolean? = mutex.withLock { load().messageBubbles }
    suspend fun saveMessageBubbles(enabled: Boolean) = mutex.withLock {
        save(load().copy(messageBubbles = enabled))
    }

    /** Public read receipts; null = never configured (treated as enabled). */
    suspend fun readSendReadReceipts(): Boolean? = mutex.withLock { load().sendReadReceipts }
    suspend fun saveSendReadReceipts(enabled: Boolean) = mutex.withLock {
        save(load().copy(sendReadReceipts = enabled))
    }

    /** Incoming call notifications; null = never configured (treated as enabled). */
    suspend fun readCallNotificationsEnabled(): Boolean? = mutex.withLock { load().callNotificationsEnabled }
    suspend fun saveCallNotificationsEnabled(enabled: Boolean) = mutex.withLock {
        save(load().copy(callNotificationsEnabled = enabled))
    }

    /** Unread counters in the chat list; null = never configured (treated as enabled). */
    suspend fun readShowUnreadCounts(): Boolean? = mutex.withLock { load().showUnreadCounts }
    suspend fun saveShowUnreadCounts(enabled: Boolean) = mutex.withLock {
        save(load().copy(showUnreadCounts = enabled))
    }

    /** Compact chat list layout; null = never configured (treated as off). */
    suspend fun readCompactChatList(): Boolean? = mutex.withLock { load().compactChatList }
    suspend fun saveCompactChatList(enabled: Boolean) = mutex.withLock {
        save(load().copy(compactChatList = enabled))
    }

    /** Unsent drafts of the composer per room id. */
    suspend fun readChatDrafts(): Map<String, String> = mutex.withLock { load().chatDrafts.orEmpty() }
    suspend fun saveChatDrafts(drafts: Map<String, String>) = mutex.withLock {
        save(load().copy(chatDrafts = drafts.ifEmpty { null }))
    }

    /** Rooms the user archived. */
    suspend fun readArchivedRooms(): List<String> = mutex.withLock { load().archivedRooms.orEmpty() }
    suspend fun saveArchivedRooms(rooms: List<String>) = mutex.withLock {
        save(load().copy(archivedRooms = rooms.ifEmpty { null }))
    }

    /** Rooms the user pinned to the top of the chat list. */
    suspend fun readPinnedRooms(): List<String> = mutex.withLock { load().pinnedRooms.orEmpty() }
    suspend fun savePinnedRooms(rooms: List<String>) = mutex.withLock {
        save(load().copy(pinnedRooms = rooms.ifEmpty { null }))
    }

    /** Muted rooms are hidden from the chat list; null = never configured (shown). */
    suspend fun readHideMutedChats(): Boolean? = mutex.withLock { load().hideMutedChats }
    suspend fun saveHideMutedChats(enabled: Boolean) = mutex.withLock {
        save(load().copy(hideMutedChats = enabled))
    }

    /** Sort mode of the chat list; null = the default one. */
    suspend fun readChatSortMode(): String? = mutex.withLock { load().chatSortMode }
    suspend fun saveChatSortMode(mode: String) = mutex.withLock { save(load().copy(chatSortMode = mode)) }

    /** Finished and missed calls of this device (newest first). */
    suspend fun readCallHistory(): List<CallHistoryEntry> = mutex.withLock { load().callHistory.orEmpty() }
    suspend fun saveCallHistory(entries: List<CallHistoryEntry>) = mutex.withLock {
        save(load().copy(callHistory = entries.ifEmpty { null }))
    }

    /** Ringtone of incoming calls; null = never configured (played). */
    suspend fun readCallRingtoneEnabled(): Boolean? = mutex.withLock { load().callRingtoneEnabled }
    suspend fun saveCallRingtoneEnabled(enabled: Boolean) = mutex.withLock {
        save(load().copy(callRingtoneEnabled = enabled))
    }

    /** Vibration of incoming calls; null = never configured (vibrated). */
    suspend fun readCallVibrationEnabled(): Boolean? = mutex.withLock { load().callVibrationEnabled }
    suspend fun saveCallVibrationEnabled(enabled: Boolean) = mutex.withLock {
        save(load().copy(callVibrationEnabled = enabled))
    }

    /** Noise suppression of the microphone; null = never configured (on). */
    suspend fun readNoiseSuppressionEnabled(): Boolean? = mutex.withLock { load().noiseSuppressionEnabled }
    suspend fun saveNoiseSuppressionEnabled(enabled: Boolean) = mutex.withLock {
        save(load().copy(noiseSuppressionEnabled = enabled))
    }

    /** The images are compressed before they are sent; null = never configured (on). */
    suspend fun readCompressImages(): Boolean? = mutex.withLock { load().compressImages }
    suspend fun saveCompressImages(enabled: Boolean) = mutex.withLock {
        save(load().copy(compressImages = enabled))
    }

    suspend fun readLanguage(): String? = mutex.withLock { load().language }
    suspend fun saveLanguage(code: String) = mutex.withLock { save(load().copy(language = code)) }
    suspend fun readFeatureFlags(): Map<String, Boolean> = mutex.withLock { load().featureFlags.orEmpty() }
    suspend fun saveFeatureFlag(key: String, enabled: Boolean) = mutex.withLock {
        val current = load().featureFlags.orEmpty()
        save(load().copy(featureFlags = current + (key to enabled)))
    }
}
