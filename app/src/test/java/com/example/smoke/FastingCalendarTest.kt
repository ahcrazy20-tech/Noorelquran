package com.example.smoke

import com.example.domain.FastingCalendar
import com.example.domain.HijriDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar

class FastingCalendarTest {
    @Test
    fun sunnahFasts() {
        assertTrue(FastingCalendar.sunnahReason(Calendar.SATURDAY, HijriDate(1447, 12, 9))!!.contains("عرفة"))
        assertTrue(FastingCalendar.sunnahReason(Calendar.SATURDAY, HijriDate(1447, 1, 10))!!.contains("عاشوراء"))
        assertTrue(FastingCalendar.sunnahReason(Calendar.SATURDAY, HijriDate(1447, 5, 14))!!.contains("البيض"))
        assertNotNull(FastingCalendar.sunnahReason(Calendar.MONDAY, HijriDate(1447, 5, 3)))
        // Forbidden or obligatory days give no sunnah reminder.
        assertNull(FastingCalendar.sunnahReason(Calendar.MONDAY, HijriDate(1447, 10, 1)))
        assertNull(FastingCalendar.sunnahReason(Calendar.THURSDAY, HijriDate(1447, 12, 13)))
        assertNull(FastingCalendar.sunnahReason(Calendar.MONDAY, HijriDate(1447, 9, 5)))
        assertNull(FastingCalendar.sunnahReason(Calendar.SATURDAY, HijriDate(1447, 5, 3)))
    }

    @Test
    fun ramadanKhatmahCoversWholeMushaf() {
        assertEquals(1, FastingCalendar.ramadanPages(1).first)
        assertEquals(604, FastingCalendar.ramadanPages(30).last)
        for (d in 1..29) assertEquals(FastingCalendar.ramadanPages(d).last + 1, FastingCalendar.ramadanPages(d + 1).first)
    }
}
