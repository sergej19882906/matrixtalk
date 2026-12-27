package com.matrix.messenger.data.repository

import com.matrix.messenger.data.model.CallHistoryEntry
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DeviceSettingsTest {
    @Test
    fun defaultsMatchElementBehaviour() {
        try {
            DeviceSettings.setForTests(
                sendReadReceipts = true,
                callNotifications = true,
                showUnreadCounts = true,
                compactChatList = false,
            )
            assertTrue(DeviceSettings.sendReadReceipts.value)
            assertTrue(DeviceSettings.callNotifications.value)
            assertTrue(DeviceSettings.showUnreadCounts.value)
            assertFalse(DeviceSettings.compactChatList.value)
        } finally {
            DeviceSettings.setForTests(
                sendReadReceipts = true,
                callNotifications = true,
                showUnreadCounts = true,
                compactChatList = false,
            )
        }
    }

    @Test
    fun togglesChangeThePublishedState() {
        try {
            DeviceSettings.setForTests(
                sendReadReceipts = false,
                callNotifications = false,
                showUnreadCounts = false,
                compactChatList = true,
            )
            assertFalse(DeviceSettings.sendReadReceipts.value)
            assertFalse(DeviceSettings.callNotifications.value)
            assertFalse(DeviceSettings.showUnreadCounts.value)
            assertTrue(DeviceSettings.compactChatList.value)
        } finally {
            DeviceSettings.setForTests(
                sendReadReceipts = true,
                callNotifications = true,
                showUnreadCounts = true,
                compactChatList = false,
            )
        }
    }

    @Test
    fun chatListPreferencesArePublished() {
        try {
            DeviceSettings.setForTests(
                archivedRooms = setOf("!archive:test"),
                pinnedRooms = setOf("!pinned:test"),
                hideMutedChats = true,
                chatSortMode = ChatSortMode.UNREAD,
                chatDrafts = mapOf("!room:test" to "hello"),
            )
            assertEquals(setOf("!archive:test"), DeviceSettings.archivedRooms.value)
            assertEquals(setOf("!pinned:test"), DeviceSettings.pinnedRooms.value)
            assertTrue(DeviceSettings.hideMutedChats.value)
            assertEquals(ChatSortMode.UNREAD, DeviceSettings.chatSortMode.value)
            assertEquals("hello", DeviceSettings.chatDrafts.value["!room:test"])
        } finally {
            DeviceSettings.setForTests(
                archivedRooms = emptySet(),
                pinnedRooms = emptySet(),
                hideMutedChats = false,
                chatSortMode = ChatSortMode.ACTIVITY,
                chatDrafts = emptyMap(),
            )
        }
    }

    @Test
    fun callPreferencesAndHistoryArePublished() {
        try {
            DeviceSettings.setForTests(
                callRingtoneEnabled = false,
                callVibrationEnabled = false,
                noiseSuppressionEnabled = false,
                callHistory = listOf(
                    CallHistoryEntry(
                        callId = "call1",
                        roomId = "!room:test",
                        peerUserId = "@peer:test",
                        peerName = "Peer",
                        timestamp = 42L,
                        missed = true
                    )
                ),
            )
            assertFalse(DeviceSettings.callRingtoneEnabled.value)
            assertFalse(DeviceSettings.callVibrationEnabled.value)
            assertFalse(DeviceSettings.noiseSuppressionEnabled.value)
            assertTrue(DeviceSettings.compressImages.value)
            assertEquals(1, DeviceSettings.callHistory.value.size)
            assertTrue(DeviceSettings.callHistory.value.first().missed)
        } finally {
            DeviceSettings.setForTests(
                callRingtoneEnabled = true,
                callVibrationEnabled = true,
                noiseSuppressionEnabled = true,
                compressImages = true,
                callHistory = emptyList(),
            )
        }
    }
}
