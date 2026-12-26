package com.matrix.messenger.data.repository

import com.matrix.messenger.data.model.ProxySettings
import com.matrix.messenger.data.model.ProxyType
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/** settings.json as versions before multi-account wrote it: session and notification preferences inside it. */
private val LEGACY_SETTINGS = """
    {"homeServer":"https://example.org","userId":"@user:example.org","deviceId":"DEVICE",
     "accessToken":"TOKEN","mutedRooms":["!muted"],
     "roomNotificationLevels":{"!room":"MENTIONS_ONLY"},"defaultNotificationLevel":"MENTIONS_ONLY"}
""".trimIndent()

class SessionStoreTest {
    private val session = SessionStore.Session("https://example.org", "@user:example.org", "DEVICE", "TOKEN")

    @Test
    fun legacyAccountDataIsReadUntilTheMigrationClearsIt() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        disk.committed = LEGACY_SETTINGS.encodeToByteArray()
        val store = disk.open()
        assertEquals(session, store.readLegacySession())
        assertEquals(listOf("!muted"), store.readLegacyMutedRooms())
        assertEquals(mapOf("!room" to "MENTIONS_ONLY"), store.readLegacyRoomNotificationLevels())
        assertEquals("MENTIONS_ONLY", store.readLegacyDefaultNotificationLevel())
        store.saveThemeMode("dark")
        store.savePinHash("legacy-hash")
        // Credentials and notification preferences move to the account registry and
        // the per-account file; app preferences and the app lock stay where they are.
        store.clearLegacyAccountData()
        val reloaded = disk.open()
        assertNull(reloaded.readLegacySession())
        assertEquals(emptyList(), reloaded.readLegacyMutedRooms())
        assertEquals(emptyMap(), reloaded.readLegacyRoomNotificationLevels())
        assertNull(reloaded.readLegacyDefaultNotificationLevel())
        assertEquals("dark", reloaded.readThemeMode())
        assertEquals("legacy-hash", reloaded.readPinHash())
    }

    @Test
    fun allConcurrentMutatorsPreserveOtherFields() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val store = disk.open()
        val proxy = ProxySettings(ProxyType.HTTP, "localhost", 8080, null, null)
        val jobs = listOf(
            launch { store.saveThemeMode("dark") },
            launch { store.saveNotificationsEnabled(false) },
            launch { store.saveVideoDevice("camera") },
            launch { store.saveAudioInputDevice("microphone") },
            launch { store.saveRecentReactions(listOf("reaction")) },
            launch { store.savePinHash("credential") },
            launch { store.saveProxySettings(proxy) },
            launch { store.saveSendReadReceipts(false) },
            launch { store.saveCallNotificationsEnabled(false) },
            launch { store.saveShowUnreadCounts(false) },
            launch { store.saveCompactChatList(true) }
        )
        jobs.forEach { it.join() }
        val reloaded = disk.open()
        assertNull(reloaded.readLegacySession())
        assertEquals("dark", reloaded.readThemeMode())
        assertEquals(false, reloaded.readNotificationsEnabled())
        assertEquals("camera", reloaded.readVideoDevice())
        assertEquals("microphone", reloaded.readAudioInputDevice())
        assertEquals(listOf("reaction"), reloaded.readRecentReactions())
        assertEquals("credential", reloaded.readPinHash())
        assertEquals(proxy, reloaded.readProxySettings())
        assertEquals(false, reloaded.readSendReadReceipts())
        assertEquals(false, reloaded.readCallNotificationsEnabled())
        assertEquals(false, reloaded.readShowUnreadCounts())
        assertEquals(true, reloaded.readCompactChatList())
    }

    @Test
    fun deviceSettingsAreUnsetUntilSaved() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        val store = disk.open()
        assertNull(store.readSendReadReceipts())
        assertNull(store.readCallNotificationsEnabled())
        assertNull(store.readShowUnreadCounts())
        assertNull(store.readCompactChatList())
    }

    @Test
    fun failedReplacementPreservesCacheFlowAndReload() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        disk.committed = LEGACY_SETTINGS.encodeToByteArray()
        val store = disk.open()
        store.savePinHash("old")
        val before = disk.committed?.decodeToString()
        disk.failWrites = true
        assertFailsWith<IllegalStateException> { store.savePinHash("new") }
        // A failed migration step must not lose the only copy of the session.
        assertFailsWith<IllegalStateException> { store.clearLegacyAccountData() }
        assertFailsWith<IllegalStateException> { store.saveNotificationsEnabled(false) }
        assertEquals(before, disk.committed?.decodeToString())
        assertEquals(session, store.readLegacySession())
        assertEquals("old", store.pinState.value?.credential)
        assertEquals("old", disk.open().readPinHash())
        disk.failWrites = false
        store.saveThemeMode("light")
        assertEquals(session, disk.open().readLegacySession())
    }

    @Test
    fun legacyOnlyWhenCurrentFileAbsent() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        disk.legacy = session
        val store = disk.open()
        assertEquals(session, store.readLegacySession())
        store.saveThemeMode("light")
        store.clearLegacyAccountData()
        assertNull(disk.open().readLegacySession()) // persisted logout must not resurrect legacy credentials
        disk.committed = "not-json".encodeToByteArray()
        val corrupted = disk.open()
        assertFailsWith<Exception> { corrupted.readLegacySession() }
        assertFailsWith<Exception> { corrupted.saveThemeMode("dark") }
        assertNull(corrupted.pinState.value)
        assertEquals("not-json", disk.committed?.decodeToString())
    }

    @Test
    fun readFailureIsNotCachedAsEmptyPreferences() = runTest {
        val disk = TempStore(StandardTestDispatcher(testScheduler))
        disk.committed = LEGACY_SETTINGS.encodeToByteArray()
        disk.open().saveThemeMode("dark")
        disk.failReads = true
        val store = disk.open()
        assertFailsWith<IllegalStateException> { store.readLegacySession() }
        assertNull(store.pinState.value)
        disk.failReads = false
        assertEquals(session, store.readLegacySession())
        assertNotNull(store.pinState.value)
    }
}
