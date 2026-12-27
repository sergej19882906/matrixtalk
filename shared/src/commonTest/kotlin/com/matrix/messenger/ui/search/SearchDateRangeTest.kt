package com.matrix.messenger.ui.search

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchDateRangeTest {
    @Test
    fun everyRangeHasItsOwnLimit() {
        val now = 1_000_000_000L
        assertNull(SearchDateRange.ANY.minimumTimestamp(now))
        assertTrue(SearchDateRange.TODAY.minimumTimestamp(now)!! < now)
        assertTrue(
            SearchDateRange.WEEK.minimumTimestamp(now)!! <
                SearchDateRange.TODAY.minimumTimestamp(now)!!
        )
        assertTrue(
            SearchDateRange.MONTH.minimumTimestamp(now)!! <
                SearchDateRange.WEEK.minimumTimestamp(now)!!
        )
    }

    @Test
    fun theRangesCoverTheExpectedTime() {
        val now = 10L * 24L * 60L * 60L * 1000L
        assertEquals(now - 24L * 60L * 60L * 1000L, SearchDateRange.TODAY.minimumTimestamp(now))
        assertEquals(now - 7L * 24L * 60L * 60L * 1000L, SearchDateRange.WEEK.minimumTimestamp(now))
        assertEquals(now - 30L * 24L * 60L * 60L * 1000L, SearchDateRange.MONTH.minimumTimestamp(now))
    }
}
