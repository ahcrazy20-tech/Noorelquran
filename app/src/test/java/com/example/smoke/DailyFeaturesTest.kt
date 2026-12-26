package com.example.smoke

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.daily.DailySettings
import com.example.daily.HifzOrder
import com.example.daily.HifzPart
import com.example.daily.HifzPlanSettings
import com.example.daily.HifzPlanStore
import com.example.daily.HifzPlanner
import com.example.daily.NightTimes
import com.example.daily.QiyamLog
import com.example.daily.QiyamPlanner
import com.example.daily.QiyamRank
import com.example.daily.SalahLog
import com.example.daily.SalahStatus
import com.example.daily.SurahAppointment
import com.example.data.hifz.HifzCard
import com.example.data.hifz.HifzState
import com.example.data.hifz.HifzStore
import com.example.data.khatmah.epochDayOf
import com.example.data.quran.QuranTextStore
import com.example.domain.Prayer
import com.example.notifications.AlertSettingsStore
import com.example.notifications.SalawatReminder
import com.example.ui.daily.Hub
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Calendar

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DailyFeaturesTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun hifzOrderCoversEveryPageOnce() {
        HifzOrder.entries.forEach { o -> assertEquals((1..604).toList(), HifzPlanner.orderedPages(o).sorted()) }
        assertEquals(582, HifzPlanner.orderedPages(HifzOrder.FROM_AMMA).first())
    }

    @Test
    fun newPartMovesInHalvesAndSkipsWhatIsMemorised() {
        val half = HifzPlanSettings(halvesPerDay = 1, order = HifzOrder.FROM_BAQARAH)
        assertEquals(listOf(1 to 1), HifzPlanner.newTasks(half, emptySet(), 0).map { it.page to it.half })
        assertEquals(listOf(1 to 2), HifzPlanner.newTasks(half, emptySet(), 1).map { it.page to it.half })
        val oneAndHalf = half.copy(halvesPerDay = 3)
        assertEquals(listOf(1 to 2, 3 to 0), HifzPlanner.newTasks(oneAndHalf, setOf(2), 1).map { it.page to it.half })
    }

    @Test
    fun dayHasNearAndFarReviewAndRestDaysHaveNoNewPart() {
        val now = 1_000L * 86_400_000L
        val cards = (1..30).associateWith { HifzCard(it, dueAt = now + 1, lastReviewed = it.toLong()) }
        val settings = HifzPlanSettings(active = true, order = HifzOrder.FROM_BAQARAH, farCycleDays = 14, restDays = setOf(Calendar.FRIDAY))
        val day = HifzPlanner.buildDay(1000, Calendar.FRIDAY, settings, HifzState(cards), mapOf(29 to 998L, 30 to 999L, 5 to 900L), 0, now)
        assertTrue(day.of(HifzPart.NEW).isEmpty())
        assertEquals(listOf(29, 30), day.of(HifzPart.NEAR).map { it.page })
        assertEquals(listOf(1, 2), day.of(HifzPart.FAR).map { it.page })
        assertEquals(1, HifzPlanner.buildDay(1000, Calendar.MONDAY, settings, HifzState(cards), emptyMap(), 0, now).of(HifzPart.NEW).size)
    }

    @Test
    fun finishingBothHalvesMemorisesThePage() {
        val store = HifzPlanStore.get(context)
        store.updateSettings { HifzPlanSettings(active = true, halvesPerDay = 2, order = HifzOrder.FROM_AMMA, restDays = emptySet()) }
        val task = store.state.value.today!!.of(HifzPart.NEW).single()
        store.complete(task)
        assertTrue(task.page in HifzStore.get(context).state.value.cards)
        assertTrue(store.state.value.today!!.complete)
        assertEquals(1, store.state.value.streak(epochDayOf(System.currentTimeMillis())))
        // Changing the amount after finishing must not hand out the same work again.
        store.updateSettings { it.copy(halvesPerDay = 2) }
        assertEquals(1, store.state.value.today!!.of(HifzPart.NEW).size)
    }

    @Test
    fun qiyamSplitKeepsEveryAyahInOrder() = runBlocking {
        val store = QuranTextStore.get(context)
        store.ensureLoaded()
        val verses = (5242 until 5342).mapNotNull { store.verseByGlobal(it) }
        assertEquals(67, verses.first().surah)
        for (rakaat in listOf(1, 2, 8, 20)) {
            val plan = QiyamPlanner.split(verses, 0, 100, rakaat)
            assertEquals(rakaat, plan.size)
            assertEquals(verses.map { it.globalNumber }, plan.flatMap { r -> r.verses.map { it.globalNumber } })
            assertTrue(plan.all { it.verses.isNotEmpty() })
        }
        assertEquals(3, QiyamPlanner.split(verses.take(3), 0, 10, 8).size)
        assertEquals(QiyamRank.QANIT, QiyamRank.of(100))
        assertEquals(QiyamRank.NOT_HEEDLESS, QiyamRank.of(99))
    }

    @Test
    fun lastThirdOfTheNight() {
        val n = NightTimes(0L, 1L, 9 * 3_600_000L)
        assertEquals(6 * 3_600_000L, n.lastThird)
        assertEquals(4 * 3_600_000L + 1_800_000L, n.midnight)
        assertEquals(1, runCatching { QiyamLog.get(context).record(10); QiyamLog.get(context).streak() }.getOrThrow())
    }

    @Test
    fun missedPrayersGoToQadaAndBack() {
        val log = SalahLog.get(context)
        log.set(20_000, Prayer.FAJR, SalahStatus.MISSED)
        assertEquals(1, log.state.value.qada[Prayer.FAJR])
        log.set(20_000, Prayer.FAJR, SalahStatus.LATE)
        assertEquals(0, log.state.value.qadaTotal)
        SalahLog.OBLIGATORY.forEach { log.set(20_001, it, SalahStatus.JAMAAH); log.set(20_000, it, SalahStatus.ON_TIME) }
        assertEquals(2, log.state.value.streak(20_001))
        assertEquals(2, log.state.value.streak(20_002))
        log.addQadaDays(30)
        log.madeUp(Prayer.ASR)
        assertEquals(149, log.state.value.qadaTotal)
    }

    @Test
    fun appointmentsFallOnTheRightDays() {
        val kahf = DailySettings.DEFAULT_APPOINTMENTS.first { it.id == "kahf" }
        assertTrue(kahf.isOn(1, Calendar.FRIDAY))
        assertTrue(!kahf.isOn(1, Calendar.SATURDAY))
        val every3 = SurahAppointment("x", 2, everyDays = 3, anchorDay = 100)
        assertEquals(listOf(100L, 103L, 106L), (99L..108L).filter { every3.isOn(it, 1) }.take(3))
    }

    @Test
    fun salawatTimeIsNotPushedBackByOpeningTheApp() {
        AlertSettingsStore.get(context).update { it.copy(salawatEnabled = true, salawatIntervalMinutes = 60, salawatStartHour = 0, salawatEndHour = 24) }
        SalawatReminder.schedule(context)
        val first = SalawatReminder.scheduledAt(context)
        Thread.sleep(30)
        SalawatReminder.schedule(context)
        assertEquals(first, SalawatReminder.scheduledAt(context))
    }

    @Test
    fun hubFindsFeaturesByOtherWords() {
        assertEquals("salah", Hub.search("قضاء").first().key)
        assertTrue(Hub.search("ورش").any { it.key == "riwayat" })
        assertTrue(Hub.search("تهجد").any { it.key == "qiyam" })
        assertEquals(Hub.items.size, Hub.items.map { it.key }.toSet().size)
    }
}
