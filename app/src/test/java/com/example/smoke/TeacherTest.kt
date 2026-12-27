package com.example.smoke

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.daily.HifzDay
import com.example.daily.HifzOrder
import com.example.daily.HifzPart
import com.example.daily.HifzPlanSettings
import com.example.daily.HifzPlanStore
import com.example.daily.HifzPlanner
import com.example.daily.HifzTask
import com.example.daily.HomeCard
import com.example.daily.HomeLayout
import com.example.data.hifz.HifzCard
import com.example.data.hifz.HifzState
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.epochDayOf
import com.example.teacher.DayRecord
import com.example.teacher.Dose
import com.example.teacher.GradeRecord
import com.example.teacher.Pace
import com.example.teacher.Progress
import com.example.teacher.StepKind
import com.example.teacher.Teacher
import com.example.teacher.TeacherState
import com.example.teacher.TeacherStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TeacherTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val today = 1000L

    private fun full(n: Int) = (n downTo 1).map { DayRecord(today - it, 4, 4) }

    @After
    fun leaveNothingBehind() {
        TeacherStore.get(context).update { TeacherState() }
        HifzPlanStore.get(context).updateSettings { HifzPlanSettings() }
    }

    @Test
    fun aNewUserGetsWhatFitsTheirTime() {
        val d = Teacher.dose(planHalves = 4, minutes = 20, Progress(today, emptyList(), emptyList(), null))
        assertEquals(Pace.START, d.pace)
        assertEquals(1, d.newHalves)
    }

    @Test
    fun comingBackAfterDaysAwayIsReviewOnly() {
        val d = Teacher.dose(2, 60, Progress(today, full(3), emptyList(), today - 4))
        assertEquals(Pace.RETURN, d.pace)
        assertEquals(0, d.newHalves)
        assertTrue(d.reviews <= 3)
        assertTrue("٤ أيام" in d.why)
    }

    @Test
    fun forgottenPagesComeBeforeNewOnes() {
        val grades = listOf(GradeRecord(today - 1, 1, 1), GradeRecord(today - 1, 2, 1), GradeRecord(today - 2, 3, 3), GradeRecord(today - 2, 4, 3))
        assertEquals(Pace.FIRM, Teacher.dose(1, 30, Progress(today, full(6), grades, today - 1)).pace)
        // A page that was forgotten and then remembered no longer counts as forgotten.
        val better = grades + GradeRecord(today - 1, 1, 3) + GradeRecord(today - 1, 2, 3)
        assertEquals(Pace.MORE, Teacher.dose(1, 30, Progress(today, full(6), better, today - 1)).pace)
    }

    @Test
    fun missedWorkMakesTheDayLighterAndNeverHeavier() {
        val days = listOf(DayRecord(today - 3, 8, 3), DayRecord(today - 2, 8, 2), DayRecord(today - 1, 8, 2))
        val d = Teacher.dose(4, 60, Progress(today, days, emptyList(), today - 1))
        assertEquals(Pace.LIGHT, d.pace)
        assertEquals(2, d.newHalves)
        assertTrue(d.reviews in 2..8)
    }

    @Test
    fun aGoodWeekAddsHalfAPageOnlyWhenThereIsTime() {
        val good = Progress(today, full(6), emptyList(), today - 1)
        assertEquals(2, Teacher.dose(1, 20, good).newHalves)
        assertEquals(Pace.STEADY, Teacher.dose(2, 20, good).pace)
        assertEquals(1, Teacher.dose(1, 10, good).newHalves)
    }

    @Test
    fun theWeakestPagesStayWhenReviewIsCut() {
        val now = 1_000L * 86_400_000L
        val cards = (1..28).associateWith { HifzCard(it, dueAt = now + 1, lastReviewed = now - 86_400_000L * (if (it == 9) 60 else 1), stability = 20.0) }
        val plan = HifzPlanSettings(active = true, order = HifzOrder.FROM_BAQARAH, farCycleDays = 7, restDays = emptySet())
        val day = HifzPlanner.buildDay(1000, Calendar.MONDAY, plan, HifzState(cards), emptyMap(), 0, now, Dose(Pace.RETURN, 0, 1, ""))
        assertEquals(listOf(9), day.tasks.map { it.page })
    }

    @Test
    fun theLessonBeginsWithThePageClosestToBeingForgotten() {
        val day = HifzDay(today, listOf(HifzTask(HifzPart.NEW, 582, 1), HifzTask(HifzPart.NEAR, 583), HifzTask(HifzPart.FAR, 590)))
        val lesson = Teacher.lesson(day, null, today, 5, 0, 30) { if (it == 590) 0.7 else 0.95 }
        assertEquals(listOf(590, 583, 582, 5), lesson.steps.map { it.page })
        assertEquals(listOf(StepKind.REVIEW, StepKind.REVIEW, StepKind.NEW, StepKind.READ), lesson.steps.map { it.kind })
        assertFalse(lesson.finished)
        assertTrue(Teacher.lesson(null, null, today, 5, 10, 20) { null }.finished)
    }

    @Test
    fun aKhatmahThatRunsAwayGetsADateThatCanBeKept() {
        val k = Khatmah("k", "ختمة", KhatmahKind.READING, today - 10, today + 9, pages = "1".repeat(50) + "0".repeat(554), log = (today - 10 until today).associateWith { 5 })
        val days = Teacher.betterKhatmahDays(k, today)!!
        assertEquals(111, days)
        assertTrue(k.copy(targetDay = today + days - 1).todayTarget(today) <= 5)
        assertNull(Teacher.betterKhatmahDays(k.copy(targetDay = today + 120), today))
    }

    @Test
    fun theUsualTimeGoesRoundMidnight() {
        assertNull(Teacher.usualStart(listOf(300, 310)))
        assertEquals(1435, Teacher.usualStart(listOf(1430, 1435, 5, 700)))
    }

    @Test
    fun theNotebookKeepsTheDaysAndTheUsersOwnPlanStays() {
        val teacher = TeacherStore.get(context)
        val plans = HifzPlanStore.get(context)
        plans.updateSettings { HifzPlanSettings(active = true, halvesPerDay = 6, order = HifzOrder.FROM_AMMA, restDays = emptySet()) }
        teacher.update { TeacherState(on = true, minutes = 20) }
        val now = System.currentTimeMillis()
        assertTrue(plans.state.value.today!!.of(HifzPart.NEW).filter { !it.done }.sumOf { if (it.half == 0) 2.0 else 1.0 } <= 2.0)
        assertEquals(6, plans.state.value.settings.halvesPerDay)
        teacher.update { it.copy(asPlanned = epochDayOf(now)) }
        assertNull(teacher.dose(6, now))
        plans.refresh(now + 86_400_000L)
        assertTrue(teacher.days.any { it.day == epochDayOf(now) && it.planned > 0 })
        assertTrue(teacher.summary(now + 86_400_000L).isNotBlank())
    }

    @Test
    fun theCardComesRightBeforeTheHifz() {
        val l = HomeLayout.parse("PRAYER,MOSQUE,WIRD,HIFZ", null, null)
        assertEquals(l.order.indexOf(HomeCard.HIFZ) - 1, l.order.indexOf(HomeCard.TEACHER))
        assertEquals(HomeCard.entries.size, l.order.size)
    }
}
