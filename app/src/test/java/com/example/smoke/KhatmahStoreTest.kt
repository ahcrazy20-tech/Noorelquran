package com.example.smoke

import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.MUSHAF_PAGES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KhatmahStoreTest {
    private fun k(done: Int, start: Long, target: Long, log: Map<Long, Int> = emptyMap()) = Khatmah(
        id = "t", title = "t", kind = KhatmahKind.READING, startDay = start, targetDay = target,
        pages = CharArray(MUSHAF_PAGES) { if (it < done) '1' else '0' }.concatToString(), log = log
    )

    @Test
    fun dailyTargetReplansAfterMissedDays() {
        // 30-day plan, day 1: about 21 pages.
        assertEquals(21, k(0, 100, 129).todayTarget(100))
        // Missed the first 10 days: 604 pages over the 20 days left.
        assertEquals(31, k(0, 100, 129).todayTarget(110))
        assertTrue(k(0, 100, 129).aheadBy(110) < 0)
    }

    @Test
    fun readingExtraLowersTomorrow() {
        val ahead = k(300, 100, 129)
        assertTrue(ahead.todayTarget(110) < 21)
        assertTrue(ahead.aheadBy(110) > 0)
        assertEquals(301, ahead.nextPage)
    }
}
