package com.example.smoke

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.check.CheckJson
import com.example.check.CheckMath
import com.example.check.CheckRecord
import com.example.check.CheckReport
import com.example.check.FrameStats
import com.example.check.Grade
import com.example.check.PhoneCheck
import com.example.check.PhoneFacts
import com.example.check.SceneStats
import com.example.check.StepResult
import com.example.data.khatmah.KhatmahTracker
import com.example.data.prefs.NoorPreferences
import com.example.data.stats.ReadingStats
import com.example.i18n.Dictionary
import com.example.ui.check.CheckGuard
import com.example.ui.check.CheckSteps
import com.example.ui.daily.Hub
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PhoneCheckTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private val facts = PhoneFacts("9.9 (400)", "samsung SM-S928B", "16 (SDK 36)", "QTI SM8650", 120, "1080x2340", 11_000, 5_000, false, false, 120, 80, 30f, 77, 34f)
    private val good = FrameStats(200, 4, 9, 30, 0)

    private fun page(
        key: String, title: String = key, long: Boolean = false, voice: Boolean = false, open: FrameStats = good, moving: FrameStats = good, rest: Float? = 0f,
        scene: SceneStats? = null, temp: Float? = 31f, thermal: Int = 0, ma: Int? = null, heard: Boolean? = null, stall: String? = null
    ) = StepResult(key, title, long, voice, open, moving, rest, scene, 20, 1, 300, temp, 0.4f, thermal, ma, heard, stall)

    @After fun back() { PhoneCheck.running = false }

    @Test
    fun aSamsungThatAnswersInMilliamperesIsUnderstood() {
        assertEquals(450, CheckMath.milliAmps(-450_000))
        assertEquals(450, CheckMath.milliAmps(-450))
        assertEquals(1_200, CheckMath.milliAmps(1_200_000))
        listOf(0L, Long.MIN_VALUE, Int.MIN_VALUE.toLong()).forEach { assertNull(CheckMath.milliAmps(it)) }
        assertEquals(5_000, CheckMath.capacity(4_000_000, 80))
        assertNull(CheckMath.capacity(4_000, 80))
    }

    @Test
    fun picturesAndScenesAreCounted() {
        val f = CheckMath.frames(LongArray(100) { if (it == 50) 90_000_000L else 8_000_000L }, 1)
        assertEquals(FrameStats(100, 1, 8, 90, 1), f)
        assertEquals(FrameStats(), CheckMath.frames(LongArray(0), 0))
        // Two empty pictures, three seconds of building, then sixty a second.
        val times = longArrayOf(1_000, 1_016) + LongArray(121) { 4_000L + it * 1000 / 60 }
        assertEquals(3_100, CheckMath.ready(times, 900))
        val s = CheckMath.scene(times.drop(2).toLongArray(), 3_100)!!
        assertEquals(60f, s.perSecond, 0.5f)
        assertNull(CheckMath.scene(longArrayOf(1, 2), 0))
    }

    @Test
    fun theReportNamesWhatIsWrongWorstFirst() {
        val r = CheckRecord(1, facts, listOf(
            page(CheckReport.STILL, long = true, rest = null, ma = 300), page("hub", "كل المميزات"),
            page("galaxy", "مجرة القرآن", open = FrameStats(20, 5, 300, 900, 2), rest = 58f, stall = "880ms deep.Galaxy.build:40"),
            page("MUSHAF", "المصحف مع الشيخ", long = true, voice = true, rest = null, ma = 500, heard = true),
            page("haram", "في رحاب الحرم", long = true, rest = null, scene = SceneStats(31f, 40, 120, 2_000), temp = 34f, ma = 1_500)
        ), end = CheckRecord.End.DONE)
        val t = CheckReport.troubles(r)
        assertTrue(t.none { it.title == "كل المميزات" || it.title == "المصحف مع الشيخ" })
        assertEquals(t.sortedByDescending { it.weight }, t)
        assertTrue(t.any { it.title == "مجرة القرآن" && "وهي ساكنة" in it.what })
        assertTrue(t.any { it.title == "في رحاب الحرم" && "31" in it.what && "60" in it.what })
        assertEquals(10f, CheckReport.batteryPerHour(r)!!, 0.01f)
        assertEquals(Grade.FAIR, CheckReport.smooth(r))
        assertNull(CheckReport.smooth(r.copy(results = emptyList())))
        assertEquals(Grade.GOOD, CheckReport.heat(r))
        val text = CheckReport.text(r)
        assertTrue(text, "SM-S928B" in text && "stall 880ms deep.Galaxy.build:40" in text && text.lines().count { " | open " in it } == 5)
        // Every sentence of it can be said in English.
        val english = Dictionary.read("en")
        t.forEach { x -> assertFalse(x.what, english.say(x.what).any { it in 'ا'..'ي' }) }
    }

    @Test
    fun aHotOrSavingPhoneIsNotBlamedForThirtyPictures() {
        val scene = SceneStats(30f, 34, 40, 900)
        assertTrue(CheckReport.troubles(CheckRecord(1, facts.copy(powerSave = true), listOf(page("haram", long = true, scene = scene, temp = 30f)))).isEmpty())
        assertTrue(CheckReport.troubles(CheckRecord(1, facts, listOf(page("story", long = true, scene = scene, temp = 30f)))).isEmpty())
        assertFalse(CheckReport.troubles(CheckRecord(1, facts, listOf(page("haram", long = true, scene = scene, temp = 30f)))).isEmpty())
    }

    @Test
    fun aRecordIsReadBackAsItWasWritten() {
        val r = CheckRecord(5, facts.copy(capacityMah = null, temp = null), listOf(page("hub"), page("mosque", long = true, voice = true, rest = null, scene = SceneStats(59.5f, 17, 60, 1_200), temp = null, heard = false, stall = "x")), reached = "haram")
        assertEquals(r, CheckJson.read(CheckJson.write(r)))
        val done = r.copy(reached = null, end = CheckRecord.End.HOT)
        assertEquals(done, CheckJson.read(CheckJson.write(done)))
    }

    @Test
    fun theCheckIsNotCountedAsReading() {
        val prefs = NoorPreferences.get(context)
        // The store lives on from the tests before, with the file it opened then: read that one.
        val written = NoorPreferences::class.java.getDeclaredField("prefs").apply { isAccessible = true }.get(prefs) as android.content.SharedPreferences
        prefs.update { it.copy(lastPage = 49) }
        prefs.update { it.copy(lastPage = 50) }
        val pages = ReadingStats.get(context).snapshot.value.pagesEverRead
        PhoneCheck.running = true
        ReadingStats.get(context).recordPage(333)
        assertEquals(0L, KhatmahTracker.get(context).addDwell(333, 60_000))
        prefs.update { it.copy(lastPage = 333) }
        assertEquals(50, written.getInt("last_page", 0))
        assertTrue(CheckGuard.blocks(500f, 1500f))
        PhoneCheck.running = false
        prefs.update { it.copy(lastPage = 50) }
        assertEquals(0L, KhatmahTracker.get(context).dwellOf(333))
        assertEquals(pages, ReadingStats.get(context).snapshot.value.pagesEverRead)
        assertFalse(CheckGuard.blocks(500f, 1500f))
    }

    @Test
    fun pagesThatAskForSomethingAreLeftOut() {
        val keys = CheckSteps.all(Hub.items.map { it.key }.toSet() - setOf("cinema", "mosque", "live", "seerah", "haram", "khushu", "briefing")).map { it.key }
        assertTrue(keys.none { it in setOf("camera", "arqibla", "shazam", "live", "journey", "topics", "phonecheck", "khushu", "briefing") })
        assertTrue(keys.containsAll(listOf("hisn", "galaxy", "MUSHAF", "mosque", "haram", "seerah", "story", "cinema")))
        assertEquals(CheckReport.STILL, keys.first())
    }
}
