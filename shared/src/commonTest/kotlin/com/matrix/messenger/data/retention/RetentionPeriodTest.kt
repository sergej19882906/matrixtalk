package com.matrix.messenger.data.retention

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RetentionPeriodTest {
    @Test
    fun thePresetsHaveTheExpectedLength() {
        assertNull(RetentionPeriod.OFF.millis)
        assertEquals(3_600_000L, RetentionPeriod.ONE_HOUR.millis)
        assertEquals(86_400_000L, RetentionPeriod.ONE_DAY.millis)
        assertEquals(604_800_000L, RetentionPeriod.ONE_WEEK.millis)
        assertEquals(2_592_000_000L, RetentionPeriod.ONE_MONTH.millis)
    }

    @Test
    fun theClosestPeriodIsFound() {
        assertEquals(RetentionPeriod.OFF, RetentionPeriod.forLifetime(null))
        assertEquals(RetentionPeriod.ONE_HOUR, RetentionPeriod.forLifetime(3_600_000L))
        assertEquals(RetentionPeriod.ONE_DAY, RetentionPeriod.forLifetime(86_400_000L))
        assertEquals(RetentionPeriod.ONE_WEEK, RetentionPeriod.forLifetime(604_800_000L))
        assertEquals(RetentionPeriod.ONE_MONTH, RetentionPeriod.forLifetime(2_592_000_000L))
    }
}
