package com.matrix.messenger.ui.components

import com.matrix.messenger.i18n.Localization
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime

/**
 * Date-aware time labels replacing the old `formatTime()` (which rendered
 * the time-of-day of the epoch second, ignoring the date entirely).
 */
object TimeFormat {

    private fun toLocalDate(timestamp: Long): LocalDate =
        Instant.fromEpochMilliseconds(timestamp)
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date

    private fun todayDate(): LocalDate =
        kotlin.time.Clock.System.now()
            .toLocalDateTime(TimeZone.currentSystemDefault())
            .date

    private fun two(v: Int): String = v.toString().padStart(2, '0')

    /** HH:MM for bubble timestamps. */
    fun timeOnly(timestamp: Long): String {
        val dt = Instant.fromEpochMilliseconds(timestamp)
            .toLocalDateTime(TimeZone.currentSystemDefault())
        return "${two(dt.hour)}:${two(dt.minute)}"
    }

    /**
     * Room-list row label: today -> HH:MM, yesterday -> "Вчера",
     * within the last 7 days -> weekday ("Понедельник"), else dd.MM.yy.
     */
    fun listLabel(timestamp: Long): String {
        val date = toLocalDate(timestamp)
        val today = todayDate()
        val strings = Localization.strings.value
        return when (date.daysUntil(today)) {
            0 -> timeOnly(timestamp)
            1 -> strings.yesterday
            in 2..6 -> strings.weekdayName(date.dayOfWeek.isoDayNumber)
            else -> "${two(date.day)}.${two(date.month.number)}.${two(date.year % 100)}"
        }
    }

    /**
     * Centered chat separator: "Сегодня" / "Вчера" / "12 октября" / "12 октября 2025".
     */
    fun separatorLabel(timestamp: Long): String {
        val date = toLocalDate(timestamp)
        val today = todayDate()
        val strings = Localization.strings.value
        return when (date.daysUntil(today)) {
            0 -> strings.today
            1 -> strings.yesterday
            else -> {
                val base = "${date.day} ${strings.monthName(date.month.number)}"
                if (date.year == today.year) base else "$base ${date.year}"
            }
        }
    }

    /** Stable per-calendar-day key for grouping messages under one separator. */
    fun epochDay(timestamp: Long): Long =
        toLocalDate(timestamp).toEpochDays().toLong()
}
