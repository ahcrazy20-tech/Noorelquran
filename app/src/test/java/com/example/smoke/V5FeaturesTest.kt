package com.example.smoke

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentAction
import com.example.agent.AgentExecutor
import com.example.agent.AgentParser
import com.example.agent.AgentTools
import com.example.agent.DayBrief
import com.example.daily.DailySettingsStore
import com.example.daily.HifzOrder
import com.example.daily.QiyamAlarm
import com.example.daily.SalahLog
import com.example.daily.SalahStatus
import com.example.data.khatmah.epochDayOf
import com.example.data.prefs.NoorSettings
import com.example.data.prefs.SavedPlace
import com.example.data.remote.SurahTimings
import com.example.data.remote.VerseTiming
import com.example.domain.Prayer
import com.example.mushaf.Quran
import com.example.ramadan.FastKind
import com.example.ramadan.FastLog
import com.example.ramadan.RamadanCalendar
import com.example.ramadan.Zakat
import com.example.ramadan.ZakatInput
import com.example.studio.AyahPainter
import com.example.studio.AyahTimeline
import com.example.studio.Caption
import com.example.studio.Mp3Cutter
import com.example.studio.Scene
import com.example.studio.SceneRenderer
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayInputStream
import java.util.Calendar
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V5FeaturesTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // ---------------------------------------------------------------- studio

    /** 128 kbps, 44.1 kHz: 417 bytes a frame, 418 when padded; each frame carries its own number. */
    private fun mp3(frames: Int): ByteArray {
        val out = java.io.ByteArrayOutputStream()
        for (i in 0 until frames) {
            val pad = i % 2
            val f = ByteArray(417 + pad)
            f[0] = 0xFF.toByte(); f[1] = 0xFB.toByte(); f[2] = (0x90 or (pad shl 1)).toByte(); f[3] = 0
            f[4] = (i shr 8).toByte(); f[5] = i.toByte()
            out.write(f)
        }
        return out.toByteArray()
    }

    @Test
    fun mp3IsCutAtTheRightFrame() {
        val h = Mp3Cutter.header(mp3(1), 0)!!
        assertEquals(128, h.kbps); assertEquals(44_100, h.sampleRate); assertEquals(417, h.bytes)
        val data = mp3(400)
        val part = Mp3Cutter.cut(ByteArrayInputStream(data), 2_000_000.0, 3_000_000.0)!!
        val first = ((part.bytes[4].toInt() and 255) shl 8) or (part.bytes[5].toInt() and 255)
        assertEquals(first * h.durationUs, part.firstFrameUs, 1.0)
        assertTrue(part.firstFrameUs in 1_800_000.0..1_900_000.0)
        assertTrue(part.firstFrameUs + part.bytes.size / 417.5 * h.durationUs >= 3_000_000.0)
        // Starting in the middle of a frame finds the next one.
        val offset = 100 * 417.5 + 50
        val mid = Mp3Cutter.cut(ByteArrayInputStream(data.copyOfRange(offset.toInt(), data.size)), 0.0, 5_000_000.0, timeOfFirst = { skipped -> Math.round((offset + skipped) / 417.96) * h.durationUs })!!
        assertEquals(101, ((mid.bytes[4].toInt() and 255) shl 8) or (mid.bytes[5].toInt() and 255))
        assertEquals(101 * h.durationUs, mid.firstFrameUs, 1.0)
    }

    private fun timings(surah: Int, ayat: Int, words: (Int) -> Int) = SurahTimings(7, surah, "https://x/1.mp3", ayat * 10_000L, (1..ayat).map { a ->
        val n = words(a)
        val from = (a - 1) * 10_000L
        VerseTiming(a, from, a * 10_000L, (0 until n).flatMap { listOf(it + 1L, from + it * 10_000L / n, from + (it + 1) * 10_000L / n) }.toLongArray())
    })

    @Test
    fun everyWordIsOnASlideAtItsTime() {
        val texts = Quran.ayahsOfSurah(context, 2).filter { it.number in 1..286 }.map { it.text }
        val counts = texts.map { t -> t.split(' ').count { w -> w.any { Character.isLetter(it) } } }
        val line = AyahTimeline.build(timings(2, 286) { counts[it - 1] }, 1, texts)!!
        assertEquals(counts.sum(), line.slides.sumOf { it.words.size })
        assertEquals(0L, line.startMs); assertEquals(2_860_000L, line.endMs)
        line.slides.zipWithNext().forEach { (a, b) -> assertEquals(a.endMs, b.startMs); assertTrue(a.endMs > a.startMs) }
        // Ayat al-Kursi is broken up, and nothing on a slide is too long to read.
        assertTrue(line.slides.count { it.ayah == 255 } in 3..6)
        assertTrue(line.slides.all { s -> s.words.sumOf { w -> w.text.count { Character.isLetter(it) } } <= 75 })
        val kursi = line.slides.first { it.ayah == 255 }
        assertEquals(-1, kursi.wordAt(kursi.startMs - 1)); assertEquals(0, kursi.wordAt(kursi.startMs))
    }

    @Test
    fun wordsWithoutTimesAreSpreadOverTheAyah() {
        val texts = Quran.ayahsOfSurah(context, 112).map { it.text }
        val line = AyahTimeline.build(timings(112, 4) { 0 }, 1, texts)!!
        assertEquals(4, line.slides.size)
        line.slides.forEach { s -> assertEquals(s.startMs, s.words.first().startMs); assertTrue(s.words.zipWithNext().all { (a, b) -> a.startMs < b.startMs }) }
    }

    @Test
    fun pausedWordsRestInFullLight() {
        val line = AyahTimeline.build(timings(112, 4) { 3 }, 1, Quran.ayahsOfSurah(context, 112).map { it.text })!!
        line.slides.forEachIndexed { i, s ->
            for (ms in listOf(s.startMs, (s.startMs + s.endMs) / 2, s.endMs - 1)) {
                val at = line.settled(ms)
                assertEquals(i, line.indexAt(at))
                assertTrue(at - s.startMs >= 260 && s.endMs - at >= 260)
            }
        }
    }

    @Test
    fun everySceneDrawsWithTheAyah() {
        val texts = Quran.ayahsOfSurah(context, 112).map { it.text }
        val line = AyahTimeline.build(timings(112, 4) { 3 }, 1, texts)!!
        val b = Bitmap.createBitmap(270, 480, Bitmap.Config.ARGB_8888)
        val painter = AyahPainter(context, 270, 480)
        Scene.entries.forEach { s ->
            val r = SceneRenderer(s, 270, 480, if (s == Scene.PHOTO) Bitmap.createBitmap(40, 30, Bitmap.Config.ARGB_8888) else null)
            for (ms in listOf(0L, 2_500L, 9_990L, 39_999L)) { r.draw(Canvas(b), ms); painter.draw(Canvas(b), line, ms, Caption("سورة الإخلاص", "بصوت القارئ")) }
        }
    }

    // ---------------------------------------------------------------- Ramadan

    private fun cairo(y: Int, m: Int, d: Int, h: Int = 12): Long = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo")).apply { clear(); set(y, m - 1, d, h, 0) }.timeInMillis
    private val settings = NoorSettings(place = SavedPlace(30.0444, 31.2357, "القاهرة", "EG", "Africa/Cairo"))

    @Test
    fun ramadanIsFoundBeforeDuringAndAfter() {
        val before = RamadanCalendar.info(settings, cairo(2026, 12, 27))
        assertTrue(!before.inside && before.daysLeft in 42..44)
        assertEquals(before.today + before.daysLeft, before.firstDay)
        val during = RamadanCalendar.info(settings, cairo(2027, 2, 20))
        assertTrue(during.inside && during.dayNumber in 12..14)
        assertEquals(before.firstDay, during.firstDay)
        assertTrue(during.length in 29..30)
        val after = RamadanCalendar.info(settings, cairo(2027, 4, 1))
        assertTrue(!after.inside && after.daysLeft in 290..315)
        assertEquals(before.hijriYear + 1, after.hijriYear)
        // One day earlier when the moon is seen earlier.
        assertEquals(before.firstDay - 1, RamadanCalendar.info(settings.copy(hijriAdjustment = 1), cairo(2026, 12, 27)).firstDay)
    }

    @Test
    fun imsakiyahHasADayPerRowAndLaterSunsets() {
        val info = RamadanCalendar.info(settings, cairo(2026, 12, 27))
        val rows = RamadanCalendar.imsakiyah(info, settings)
        assertEquals(info.length, rows.size)
        assertTrue(rows.last().times.minutes.getValue(Prayer.MAGHRIB) > rows.first().times.minutes.getValue(Prayer.MAGHRIB))
        assertTrue(rows.last().times.minutes.getValue(Prayer.FAJR) < rows.first().times.minutes.getValue(Prayer.FAJR))
        assertEquals(1, RamadanCalendar.night(RamadanCalendar.info(settings, info.firstNoon - 86_400_000L), info.firstNoon - 86_400_000L, null))
        assertNull(RamadanCalendar.night(info, cairo(2026, 12, 27), null))
        assertEquals(2, RamadanCalendar.night(RamadanCalendar.info(settings, info.firstNoon), info.firstNoon, rows.first().times))
        assertEquals(21, RamadanCalendar.pagesPerDay(1, 30)); assertEquals(41, RamadanCalendar.pagesPerDay(2, 30))
    }

    @Test
    fun owedFastsAreCounted() {
        val log = FastLog.get(context)
        log.setOwed(5)
        log.set(20_000, FastKind.BROKEN); assertEquals(6, log.state.value.owed)
        log.set(20_001, FastKind.QADA); log.set(20_002, FastKind.QADA); assertEquals(4, log.state.value.owed)
        log.set(20_001, FastKind.NONE); assertEquals(5, log.state.value.owed)
        log.setOwed(2); assertEquals(2, log.state.value.owed)
    }

    @Test
    fun zakatIsAFortiethAboveTheNisab() {
        val below = Zakat.of(ZakatInput(cash = 84_000.0, goldPrice = 1_000.0))
        assertTrue(!below.reached); assertEquals(0.0, below.due, 0.0)
        val r = Zakat.of(ZakatInput(cash = 100_000.0, gold21 = 80.0, debts = 10_000.0, goldPrice = 1_000.0))
        assertEquals(160_000.0, r.total, 0.01); assertEquals(4_000.0, r.due, 0.01)
        assertEquals(1234.5, Zakat.number("١٬٢٣٤٫٥"), 0.0)
    }

    // ---------------------------------------------------------------- assistant

    @Test
    fun everydayRequestsAreUnderstoodOffline() {
        assertEquals(listOf(AgentAction.LogPrayer(Prayer.ASR, SalahStatus.JAMAAH)), AgentParser.parse("سجّل إني صليت العصر جماعة"))
        assertEquals(listOf(AgentAction.LogPrayer(Prayer.MAGHRIB, SalahStatus.ON_TIME), AgentAction.LogPrayer(Prayer.ISHA, SalahStatus.ON_TIME)), AgentParser.parse("صليت المغرب والعشا"))
        assertEquals(listOf(AgentAction.LogPrayer(Prayer.FAJR, SalahStatus.MISSED, yesterday = true)), AgentParser.parse("فاتتني صلاة الفجر امبارح"))
        assertEquals(listOf(AgentAction.LogPrayer(Prayer.FAJR, SalahStatus.MISSED)), AgentParser.parse("أنا ما صليتش الفجر"))
        assertEquals(listOf(AgentAction.SetQiyamAlarm(QiyamAlarm.LAST_THIRD)), AgentParser.parse("صحيني للقيام"))
        assertEquals(listOf(AgentAction.SetQiyamAlarm(QiyamAlarm.OFF)), AgentParser.parse("الغي منبه القيام"))
        assertEquals(listOf(AgentAction.AddAppointment(67, emptySet(), 22, 30)), AgentParser.parse("فكرني بسورة الملك كل يوم الساعة ١٠ ونص بالليل"))
        assertEquals(listOf(AgentAction.AddAppointment(18, setOf(Calendar.FRIDAY), 9, 0)), AgentParser.parse("نبهني أقرأ سورة الكهف كل جمعة الساعة 9 الصبح"))
        assertEquals(listOf(AgentAction.StartKhatmah(30)), AgentParser.parse("عايز أختم القرآن في شهر"))
        assertEquals(listOf(AgentAction.StartHifz(1, HifzOrder.FROM_AMMA)), AgentParser.parse("عايز احفظ نص صفحة كل يوم"))
        assertEquals(listOf(AgentAction.SetFastsOwed(5)), AgentParser.parse("عليا ٥ أيام صيام قضاء"))
        assertEquals(listOf(AgentAction.LogFast(FastKind.QADA)), AgentParser.parse("أنا صايم قضاء النهارده"))
        assertEquals(listOf(AgentAction.LogFast(FastKind.RAMADAN)), AgentParser.parse("أنا صايم النهارده", isRamadan = true))
        assertEquals(listOf(AgentAction.MakeVideo(2, 255, 255)), AgentParser.parse("اعمل فيديو سورة البقرة آية ٢٥٥"))
        assertEquals(listOf(AgentAction.SetPrayerReminder(15)), AgentParser.parse("نبهني قبل الصلاة بـ 15 دقيقة"))
        assertEquals(listOf(AgentAction.Open("ramadan", "رمضان")), AgentParser.parse("افتح رمضان"))
        assertEquals(18, (AgentParser.parse("شغل سورة الكهف بصوت المنشاوي").single() as AgentAction.Play).surah)
    }

    @Test
    fun questionsAreLeftToTheModel() {
        listOf(
            "ما حكم صلاة العصر جماعة", "لو صليت العصر متأخر أعمل إيه", "هل صيام القضاء لازم متتابع", "اقترح لي خطة حفظ لجزء عمّ في شهر",
            "ما فضل سورة الملك؟", "إيه تفسير سورة الكهف", "فسّر لي الآية التي أقرؤها الآن", "عايز اصلي الفجر في وقته"
        ).forEach { assertTrue(it, AgentParser.parse(it).isEmpty()) }
        assertTrue(DayBrief.isAsked("فاضلي إيه النهارده؟"))
    }

    @Test
    fun modelCallsAreChecked() {
        val d = AgentTools.declarations()
        assertTrue(d.length() >= 12)
        assertEquals(AgentAction.LogPrayer(Prayer.ASR, SalahStatus.JAMAAH), AgentTools.fromCall("log_prayer", JSONObject("""{"prayer":"ASR","status":"JAMAAH"}""")))
        assertNull(AgentTools.fromCall("log_prayer", JSONObject("""{"prayer":"SUNRISE","status":"JAMAAH"}""")))
        assertNull(AgentTools.fromCall("play_surah", JSONObject("""{"surah":115}""")))
        assertNull(AgentTools.fromCall("delete_everything", JSONObject()))
        assertEquals(
            AgentAction.AddAppointment(18, setOf(Calendar.FRIDAY), 10, 0),
            AgentTools.fromCall("add_surah_reminder", JSONObject().put("surah", 18).put("hour", 10).put("week_days", JSONArray(listOf("FRIDAY"))))
        )
        AgentTools.PAGES.keys.forEach { assertNotNull(AgentTools.fromCall("open_page", JSONObject().put("page", it))) }
    }

    @Test
    fun agreedActionsChangeTheData() {
        val now = System.currentTimeMillis()
        AgentExecutor.run(context, AgentAction.LogPrayer(Prayer.DHUHR, SalahStatus.JAMAAH), null, now)
        assertEquals(SalahStatus.JAMAAH, SalahLog.get(context).state.value.day(epochDayOf(now)).of(Prayer.DHUHR))
        AgentExecutor.run(context, AgentAction.AddAppointment(67, emptySet(), 23, 15), null, now)
        val mulk = DailySettingsStore.get(context).current.appointments.filter { it.surah == 67 }
        assertEquals(1, mulk.size); assertTrue(mulk.single().enabled && mulk.single().hour == 23)
        assertTrue(DayBrief.text(context, now).contains("الظهر"))
    }
}
