package com.example.smoke

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentAction
import com.example.agent.AgentExecutor
import com.example.agent.AgentParser
import com.example.agent.AgentTools
import com.example.data.local.Reciters
import com.example.data.quran.QuranTextStore
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import com.example.notifications.AdhanScheduler
import com.example.routines.Routine
import com.example.routines.RoutineStore
import com.example.sky.Crescent
import com.example.sky.SkyMath
import com.example.sky.SkyPainter
import com.example.stories.Stories
import com.example.stories.verses
import com.example.umrah.Hajj
import com.example.umrah.Umrah
import com.example.umrah.UmrahStore
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V7FeaturesTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun utc(s: String): Long = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }.parse(s)!!.time
    private fun near(expected: String, actual: Long?, seconds: Int) = assertTrue("$expected but was ${actual?.let { java.util.Date(it) }}", actual != null && abs(actual - utc(expected)) <= seconds * 1000L)

    // ---------------------------------------------------------------- the sky (expected values: the ephem library)

    @Test
    fun sunAndMoonAreWhereAstronomersPutThem() {
        val feb = utc("2027-02-01 00:00:00")
        near("2027-02-06 15:56:03", SkyMath.newMoon(feb), 240)
        near("2027-02-20 23:23:34", SkyMath.fullMoon(feb), 240)
        near("2027-02-07 15:38:13", SkyMath.sunset(utc("2027-02-07 10:00:00"), 30.0444, 31.2357), 60)
        near("2027-02-07 16:27:33", SkyMath.moonset(utc("2027-02-07 15:38:13"), 30.0444, 31.2357), 90)
        near("2027-05-28 09:17:57", SkyMath.sunAboveKaaba(utc("2027-01-01 00:00:00")), 120)
        near("2027-07-16 09:26:47", SkyMath.sunAboveKaaba(utc("2027-06-01 00:00:00")), 120)
        // The app's own prayer times agree about the sunset.
        val t = PrayerTimesCalculator.calculate(30.0444, 31.2357, 2027, 2, 7, TimeZone.getTimeZone("Africa/Cairo"), com.example.domain.CalculationMethod.EGYPT)
        assertTrue(abs(t.epochMillis(Prayer.MAGHRIB) - utc("2027-02-07 15:38:13")) < 90_000)
    }

    @Test
    fun crescentGrowsEasierByTheEvening() {
        val list = SkyMath.crescents(SkyMath.newMoon(utc("2027-02-01 00:00:00")), 30.0444, 31.2357)
        assertEquals("not on the evening of the new moon itself", Crescent.Sight.NO, list.first().sight)
        assertEquals(Crescent.Sight.EASY, list.last().sight)
        assertEquals(list.map { it.sunset }.sorted(), list.map { it.sunset })
        assertTrue(list.last().ageHours in 20.0..60.0)
    }

    @Test
    fun theSunShowsTheQibla() {
        // In Cairo the qibla is about 136° and the sun gets there before noon.
        val day = utc("2027-02-07 01:00:00")
        val at = SkyMath.sunOverQibla(day, day + 20 * 3_600_000L, 30.0444, 31.2357, behind = false)!!
        assertEquals(136.1, SkyMath.sun(at, 30.0444, 31.2357).azimuth, 1.0)
        assertTrue(at < utc("2027-02-07 10:10:00"))
        assertEquals("واجه الشمس، ولفّ يمين ٩٠° (ربع لفة).", com.example.ui.sky.qiblaWords(90.0, true))
        assertEquals("خلّي القمر في ضهرك، تبقى مستقبل القبلة.", com.example.ui.sky.qiblaWords(-178.0, false))
    }

    @Test
    fun theSkyIsPaintedAtEveryHour() {
        val b = Bitmap.createBitmap(216, 468, Bitmap.Config.ARGB_8888)
        val p = SkyPainter(216, 468)
        for (h in 0 until 24) {
            val s = SkyMath.at(utc("2027-02-10 00:00:00") + h * 3_600_000L, 30.0444, 31.2357)
            p.draw(Canvas(b), s, h.toFloat())
            val (x, y) = p.place(s.sun)
            assertTrue(x in 0f..216f && y.isFinite())
        }
        assertEquals("بدر", SkyMath.phaseName(180.0))
        assertEquals("محاق", SkyMath.phaseName(359.0))
    }

    // ---------------------------------------------------------------- routines

    private fun routine(s: String): Routine? = (AgentParser.parse(s).singleOrNull() as? AgentAction.SetRoutine)?.routine

    @Test
    fun routinesAreUnderstood() {
        routine("كل يوم بعد الفجر شغّل سورة يس")!!.let { assertEquals(listOf(36), it.surahs); assertEquals(Prayer.FAJR, it.prayer); assertEquals(20, it.offset); assertTrue(it.weekDays.isEmpty()); assertNull(it.reciterId) }
        routine("كل يوم بعد الفجر بنص ساعة شغّل سورة يس بصوت المنشاوي")!!.let { assertEquals(30, it.offset); assertTrue(Reciters.byId(it.reciterId!!)!!.nameArabic.contains("المنشاوي")) }
        routine("شغلي سورة الكهف كل جمعة الساعة ١٠ الصبح")!!.let { assertEquals(listOf(18), it.surahs); assertNull(it.prayer); assertEquals(10, it.hour); assertEquals(setOf(Calendar.FRIDAY), it.weekDays) }
        routine("كل يوم قبل المغرب بربع ساعة سمعني سورة الواقعة وسورة الملك")!!.let { assertEquals(listOf(56, 67), it.surahs); assertEquals(-15, it.offset) }
        routine("شغل سورة البقرة كل يوم بعد العصر ووقفها بعد نص ساعة")!!.let { assertEquals(Prayer.ASR, it.prayer); assertEquals(20, it.offset); assertEquals(30, it.stopAfter) }
        routine("كل يوم بعد العشا بـ ٤٥ دقيقة شغل سورة الملك لمدة ١٠ دقايق")!!.let { assertEquals(Prayer.ISHA, it.prayer); assertEquals(45, it.offset); assertEquals(10, it.stopAfter) }
        // Not a routine: played now, asked about, or only a reminder.
        assertTrue(AgentParser.parse("شغل سورة يس").single() is AgentAction.Play)
        assertNull(routine("هل قراءة سورة يس كل يوم سنة؟"))
        assertTrue(AgentParser.parse("فكرني بسورة الملك كل يوم الساعة ٩ بالليل").single() is AgentAction.AddAppointment)
    }

    @Test
    fun routineCallsOfAModelAreChecked() {
        fun call(vararg p: Pair<String, Any>) = AgentTools.fromCall("set_routine", JSONObject().apply { p.forEach { put(it.first, it.second) } }) as AgentAction.SetRoutine?
        assertEquals(Prayer.ISHA, call("surahs" to JSONArray(listOf(67)), "prayer" to "ISHA", "offset_minutes" to 30)!!.routine.prayer)
        assertNull(call("surahs" to JSONArray(listOf(115)), "prayer" to "ISHA"))
        assertNull(call("surahs" to JSONArray(listOf(67))))
        assertNull(call("surahs" to JSONArray(listOf(67)), "prayer" to "ISHA", "offset_minutes" to 900))
    }

    @Test
    fun aRoutineIsSavedAndPlanned() {
        val store = RoutineStore.get(context)
        store.all.value.forEach { store.remove(it.id) }
        AgentExecutor.run(context, AgentAction.SetRoutine(Routine("", listOf(67), null, 0, 22, 30)), null, now = 5)
        AgentExecutor.run(context, AgentAction.SetRoutine(Routine("", listOf(36), null, 0, 22, 30)), null, now = 6)
        val saved = store.all.value.single()
        assertEquals("the same moment is one routine", listOf(36), saved.surahs)
        assertEquals(saved, Routine.fromJson(saved.toJson()))
        val noon = Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, 12) }.timeInMillis
        val planned = AdhanScheduler.plan(context, noon).filter { it.routine == saved.id }
        assertEquals(3, planned.size)
        assertEquals(22, Calendar.getInstance().apply { timeInMillis = planned.first().at }.get(Calendar.HOUR_OF_DAY))
        assertEquals("alarm codes never collide", planned.size, planned.map { it.code }.toSet().size)
        store.put(saved.copy(enabled = false))
        assertTrue(AdhanScheduler.plan(context, noon).none { it.routine != null })
        store.remove(saved.id)
    }

    // ---------------------------------------------------------------- stories

    @Test
    fun storiesAreMadeOfRealAyat() = runBlocking {
        val store = QuranTextStore.get(context)
        store.ensureLoaded()
        assertEquals(Stories.all.size, Stories.all.map { it.key }.toSet().size)
        Stories.all.forEach { s ->
            s.parts.forEach { p -> assertEquals("${s.key} ${p.title}", p.to - p.from + 1, p.verses(store).size) }
            assertTrue(s.key, s.verses(store).size == s.ayat)
        }
        assertEquals("the 25 prophets named in the Quran; Ishaq and Ya'qub share a page", 24, Stories.all.count { it.prophet })
        assertEquals("yunus", Stories.search("يونس").first().key)
        assertTrue(Stories.search("ي").isEmpty())
    }

    // ---------------------------------------------------------------- hajj

    @Test
    fun hajjKeepsItsOwnPlaceAndCountsPebbles() {
        val umrah = UmrahStore.get(context).apply { start() }
        val hajj = UmrahStore.hajj(context).apply { start() }
        val pebbles = Hajj.steps.first { it.key == "h_11" }
        repeat(25) { hajj.lap(pebbles, 1) }
        assertEquals(21, hajj.state.value.lapsOf(pebbles))
        hajj.goTo(99)
        assertTrue(hajj.state.value.finished(Hajj))
        assertFalse(umrah.state.value.finished(Umrah))
        assertEquals(0, umrah.state.value.step)
        assertEquals(Hajj.steps.size, Hajj.steps.map { it.key }.toSet().size)
        assertTrue(Hajj.steps.flatMap { it.words }.all { it.source.isNotBlank() })
        listOf("h_aqabah", "h_ifadah", "h_wada").forEach { k -> assertNotNull(Hajj.steps.firstOrNull { it.key == k && it.laps == 7 }) }
    }
}
