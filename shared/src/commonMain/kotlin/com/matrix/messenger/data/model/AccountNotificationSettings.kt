package com.matrix.messenger.data.model

import kotlinx.datetime.Clock
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable

/**
 * The notification settings of one account.
 *
 * Every account of the app has its own settings: the notifications of one
 * account must not disturb the notifications of another one.
 */
@Serializable
data class AccountNotificationSettings(
    /** null = never configured (the notifications are on). */
    val enabled: Boolean? = null,
    /** The sound of the notifications; null = never configured (the sound is on). */
    val soundEnabled: Boolean? = null,
    /** null = never configured (there are no quiet hours). */
    val quietHoursEnabled: Boolean? = null,
    /** The hour of the day the quiet hours begin (0..23). */
    val quietHoursStart: Int? = null,
    /** The hour of the day the quiet hours end (0..23). */
    val quietHoursEnd: Int? = null,
) {
    /** Whether the notifications of this account are on. */
    val notificationsOn: Boolean get() = enabled != false

    /** Whether the sound of the notifications is on. */
    val soundOn: Boolean get() = soundEnabled != false

    /** Whether the quiet hours are on. */
    val quietHoursOn: Boolean get() = quietHoursEnabled == true

    /**
     * Whether the hour of the day (0..23) is inside the quiet hours.
     *
     * The quiet hours may run over midnight (22:00 - 7:00): then the hours
     * before the start and after the end belong to them.
     */
    fun isQuiet(hour: Int): Boolean {
        if (!quietHoursOn) return false
        val start = quietHoursStart ?: return false
        val end = quietHoursEnd ?: return false
        val current = hour.coerceIn(0, 23)
        return if (start <= end) {
            current >= start && current < end
        } else {
            current >= start || current < end
        }
    }
}

/** The hour of the day on this device (0..23, the local time). */
fun currentHourOfDay(): Int =
    Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).hour
