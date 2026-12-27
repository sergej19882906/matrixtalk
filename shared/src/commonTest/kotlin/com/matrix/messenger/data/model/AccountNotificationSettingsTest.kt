package com.matrix.messenger.data.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AccountNotificationSettingsTest {
    @Test
    fun withoutQuietHoursThereIsNoQuietTime() {
        val settings = AccountNotificationSettings()
        assertFalse(settings.quietHoursOn)
        assertFalse(settings.isQuiet(3))
        assertTrue(settings.notificationsOn)
        assertTrue(settings.soundOn)
    }

    @Test
    fun theQuietHoursInsideTheDay() {
        val settings = AccountNotificationSettings(
            quietHoursEnabled = true,
            quietHoursStart = 22,
            quietHoursEnd = 7,
        )
        assertTrue(settings.quietHoursOn)
        assertTrue(settings.isQuiet(23))
        assertTrue(settings.isQuiet(3))
        assertFalse(settings.isQuiet(12))
        assertFalse(settings.isQuiet(7))
    }

    @Test
    fun theQuietHoursOverMidnight() {
        val settings = AccountNotificationSettings(
            quietHoursEnabled = true,
            quietHoursStart = 22,
            quietHoursEnd = 7,
        )
        assertTrue(settings.isQuiet(22))
        assertTrue(settings.isQuiet(6))
        assertFalse(settings.isQuiet(21))
        assertFalse(settings.isQuiet(8))
    }

    @Test
    fun theQuietHoursInsideTheDayWithoutMidnight() {
        val settings = AccountNotificationSettings(
            quietHoursEnabled = true,
            quietHoursStart = 9,
            quietHoursEnd = 17,
        )
        assertTrue(settings.isQuiet(9))
        assertTrue(settings.isQuiet(16))
        assertFalse(settings.isQuiet(8))
        assertFalse(settings.isQuiet(17))
    }

    @Test
    fun theNotificationsOfAnAccountCanBeTurnedOff() {
        val settings = AccountNotificationSettings(enabled = false, soundEnabled = false)
        assertFalse(settings.notificationsOn)
        assertFalse(settings.soundOn)
    }
}
