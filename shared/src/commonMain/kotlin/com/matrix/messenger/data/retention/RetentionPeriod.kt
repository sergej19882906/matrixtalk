package com.matrix.messenger.data.retention

/**
 * The message timer of a room (m.room.retention): the periods the user can
 * pick in the room settings.
 */
enum class RetentionPeriod(val millis: Long?) {
    /** The timer is off: the messages stay in the room. */
    OFF(null),

    /** The messages live one hour. */
    ONE_HOUR(3_600_000L),

    /** The messages live one day. */
    ONE_DAY(86_400_000L),

    /** The messages live seven days. */
    ONE_WEEK(604_800_000L),

    /** The messages live thirty days. */
    ONE_MONTH(2_592_000_000L);

    companion object {
        /** The period that matches the lifetime of a room (the closest one). */
        fun forLifetime(maxLifetimeMs: Long?): RetentionPeriod {
            if (maxLifetimeMs == null) return OFF
            return entries
                .filter { it.millis != null }
                .minByOrNull { kotlin.math.abs(it.millis!! - maxLifetimeMs) }
                ?: OFF
        }
    }
}
