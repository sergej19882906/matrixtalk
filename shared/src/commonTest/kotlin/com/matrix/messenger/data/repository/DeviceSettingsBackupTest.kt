package com.matrix.messenger.data.repository

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DeviceSettingsBackupTest {
    @Test
    fun theBackupKeepsTheSettingsOfTheDevice() {
        val backup = DeviceSettingsBackup(
            language = "ru",
            themeMode = "DARK",
            showUnreadCounts = false,
            chatSortMode = "UNREAD",
            archivedRooms = listOf("!room:test"),
            pinnedRooms = listOf("!pinned:test"),
            chatDrafts = mapOf("!room:test" to "hello"),
        )
        val json = Json { encodeDefaults = true; prettyPrint = true }
        val text = json.encodeToString(DeviceSettingsBackup.serializer(), backup)
        val restored = json.decodeFromString(DeviceSettingsBackup.serializer(), text)

        assertEquals("ru", restored.language)
        assertEquals("DARK", restored.themeMode)
        assertEquals(false, restored.showUnreadCounts)
        assertEquals("UNREAD", restored.chatSortMode)
        assertEquals(listOf("!room:test"), restored.archivedRooms)
        assertEquals(listOf("!pinned:test"), restored.pinnedRooms)
        assertEquals("hello", restored.chatDrafts?.get("!room:test"))
        // The values that are not in the backup stay empty.
        assertNull(restored.callRingtoneEnabled)
    }

    @Test
    fun theBackupSurvivesUnknownFields() {
        val json = Json { ignoreUnknownKeys = true }
        val restored = json.decodeFromString(
            DeviceSettingsBackup.serializer(),
            """{"version":1,"language":"en","somethingNew":42}"""
        )
        assertEquals("en", restored.language)
        assertEquals(1, restored.version)
        assertTrue(restored.compactChatList == null)
    }
}
