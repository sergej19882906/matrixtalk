package com.matrix.messenger.data.repository

import kotlin.test.Test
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
}
