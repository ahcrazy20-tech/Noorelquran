package com.example.smoke

import com.example.notifications.AlertSettings
import com.example.notifications.SalawatReminder
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class SalawatScheduleTest {
    private fun at(dayOfMonth: Int, hour: Int, minute: Int = 0): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, dayOfMonth, hour, minute, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun hourOf(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.HOUR_OF_DAY)
    private fun dayOf(t: Long) = Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.DAY_OF_MONTH)

    @Test
    fun inActiveHoursAddsInterval() {
        // 16 Dec 2026 is a Wednesday.
        val next = SalawatReminder.nextTime(AlertSettings(salawatIntervalMinutes = 60), at(16, 10))
        assertEquals(11, hourOf(next))
    }

    @Test
    fun afterEndHourMovesToNextMorning() {
        val next = SalawatReminder.nextTime(AlertSettings(salawatIntervalMinutes = 60, salawatStartHour = 8, salawatEndHour = 22), at(16, 21, 30))
        assertEquals(17, dayOf(next))
        assertEquals(8, hourOf(next))
    }

    @Test
    fun fridayDoublesFrequency() {
        // 18 Dec 2026 is a Friday.
        val next = SalawatReminder.nextTime(AlertSettings(salawatIntervalMinutes = 60), at(18, 10))
        assertEquals(at(18, 10, 30), next)
    }
}
