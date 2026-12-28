package com.example.smoke

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.snapshots.Snapshot
import androidx.test.core.app.ApplicationProvider
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.KhatmahKind
import com.example.data.remote.SurahTimings
import com.example.data.remote.VerseTiming
import com.example.data.stats.Heard
import com.example.data.stats.ListeningLog
import com.example.data.stats.ReadingStats
import com.example.i18n.Language
import com.example.i18n.Tongue
import com.example.journey.Act
import com.example.journey.Journey
import com.example.journey.JourneyCaptions
import com.example.journey.JourneyFilm
import com.example.journey.JourneyPainter
import com.example.journey.JourneyWords
import com.example.journey.Passage
import com.example.journey.Records
import com.example.journey.Span
import com.example.mushaf.Quran
import com.example.studio.AudioTranscoder
import com.example.studio.AyahTimeline
import com.example.studio.Caption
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
class JourneyFilmTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val today = 20_000L

    @After fun back() = speak(Language.ARABIC)

    /** The language is Compose state: with no app running to announce the change, the next screen test waits for it for ever. */
    private fun speak(to: Language) { Tongue.choose(to); Snapshot.sendApplyNotifications() }

    /** Pages 1-9 are surahs 1-9 here, page 10 holds three short ones. */
    private fun surahsOf(page: Int) = if (page == 10) listOf(112, 113, 114) else listOf(page)
    private fun journey(r: Records, span: Span = Span.ALL) = Journey.of(r, span, today, ::surahsOf)

    private val full = Records(
        pageDays = mapOf(today to setOf(1, 2), today - 1 to setOf(2), today - 2 to setOf(2, 10), today - 9 to setOf(3), today - 100 to setOf(4)),
        opened = setOf(1, 2, 3, 4, 10, 77),
        heard = listOf(Heard(today, 5, "a", 20 * 60_000L), Heard(today - 5, 5, "b", 5 * 60_000L), Heard(today - 5, 6, "b", 5_000L), Heard(today - 200, 2, "b", 3 * 3_600_000L)),
        recited = listOf(today - 5 to 114),
        hifz = setOf(603, 604),
        khatmat = listOf(Khatmah("k", "", KhatmahKind.LISTENING, today - 300, today, log = mapOf(today - 5 to 4), finishedAt = (today - 50) * 86_400_000L))
    )

    @Test
    fun theNumbersComeFromTheLogs() {
        val j = journey(full)
        assertEquals(setOf(1, 2, 3, 4, 10, 77), j.pages)
        assertEquals(listOf(today, today - 1, today - 2, today - 5, today - 9, today - 100, today - 200).size, j.days)
        assertEquals(3, j.run)
        assertEquals(today - 200, j.from)
        assertEquals("b", j.reciterId)
        assertEquals(2, j.surahs.first().surah)
        assertEquals(4, j.surahs.first().days)
        // Five seconds of a surah are not a day with it.
        assertFalse(j.surahs.any { it.surah == 6 })
        assertEquals(2, j.surahs.first { it.surah == 114 }.days)
        assertEquals(listOf(Act.PAGES, Act.DAYS, Act.HEARD, Act.HIFZ, Act.KHATMAH), j.cards)
    }

    @Test
    fun aSpanLeavesOutWhatWasBefore() {
        val j = journey(full, Span.MONTH)
        assertEquals(setOf(1, 2, 3, 10), j.pages)
        assertEquals(5, j.days)
        assertEquals(25 * 60_000L + 5_000L, j.heardMs)
        assertEquals("a", j.reciterId)
        assertEquals(0, j.khatmat)
        assertEquals(30, j.calendar.size)
        assertTrue(j.calendar.last() && j.calendar[27] && !j.calendar[26])
    }

    @Test
    fun nothingIsMadeUp() {
        val none = journey(Records())
        assertTrue(none.isEmpty)
        assertTrue(none.surahs.isEmpty())
        assertNull(none.reciterId)
        assertEquals(listOf(Act.PAGES), journey(Records(pageDays = mapOf(today to setOf(1)))).cards)
        // No listening was logged: the film does not speak of it.
        assertFalse(Act.HEARD in journey(Records(pageDays = full.pageDays, heard = listOf(Heard(today, 1, "a", 50_000L)))).cards)
    }

    @Test
    fun wordsFollowTheNumber() {
        assertEquals("ساعتين و١٠ دقايق", JourneyWords.time(130 * 60_000L))
        assertEquals("١١ ساعة", JourneyWords.time(11 * 3_600_000L))
        assertEquals("دقيقة", JourneyWords.time(60_000L))
        assertEquals("٣ أيام", JourneyWords.days(3))
        assertEquals("١٠٠ يوم", JourneyWords.days(100))
        assertEquals("١٠٣ أيام", JourneyWords.days(103))
        val j = journey(full)
        assertEquals("ساعات و٢٥ دقيقة", JourneyWords.of(Act.HEARD, j, "", null, null).below)
        assertEquals("صفحات", JourneyWords.of(Act.PAGES, j, "", null, null).below)
    }

    private fun timings(surah: Int, ayahMs: Long) = SurahTimings(7, surah, "https://x/1.mp3", 300 * ayahMs, Quran.ayahsOfSurah(context, surah).map { VerseTiming(it.number, (it.number - 1) * ayahMs, it.number * ayahMs, LongArray(0)) })
    private fun line(surah: Int, from: Int, to: Int, ayahMs: Long) =
        AyahTimeline.build(timings(surah, ayahMs), from, Quran.ayahsOfSurah(context, surah).filter { it.number in from..to }.map { it.text })!!

    private fun film(j: Journey = journey(full)) = JourneyFilm(j, 2, line(10, 57, 58, 20_000), line(2, 1, 2, 9_000))

    @Test
    fun theFilmHasNoHolesAndCutsNoAyah() {
        val f = film()
        assertEquals(0L, f.shots.first().startMs)
        f.shots.zipWithNext().forEach { (a, b) -> assertEquals(a.endMs, b.startMs) }
        assertEquals(listOf(Act.TITLE, Act.PAGES, Act.DAYS, Act.HEARD, Act.HIFZ, Act.KHATMAH, Act.SURAH, Act.AYAT, Act.END), f.shots.map { it.act })
        assertTrue(f.shots.all { it.lengthMs >= 4_500 })
        // The first recitation is over before the surah is named, and the second fills its own part.
        assertTrue(f.underAt + f.under.lengthMs < f.shots.first { it.act == Act.SURAH }.startMs)
        assertEquals(f.last.lengthMs, f.shots.first { it.act == Act.AYAT }.lengthMs)
        assertNull(f.underMs(f.underAt - 1)); assertEquals(f.under.startMs, f.underMs(f.underAt)); assertNull(f.underMs(f.underAt + f.under.lengthMs))
        assertEquals(f.last.endMs - 1, f.lastMs(f.lastAt + f.last.lengthMs - 1))
        // Without days with any surah, none is named.
        assertFalse(film(journey(Records(hifz = setOf(1)))).shots.any { it.act == Act.SURAH })
    }

    @Test
    fun passagesFitTheNumbers() {
        assertEquals(2, Passage.opening(listOf(8_000L, 17_000L, 30_000L), 0L))
        assertEquals(1, Passage.opening(listOf(9_000L, 60_000L), 0L))
        assertEquals(1, Passage.opening(listOf(120_000L), 0L))
        assertEquals(3, Passage.opening(listOf(2_000L, 5_000L, 9_000L), 0L))
        assertTrue(Passage.suits(40_000, 5)); assertFalse(Passage.suits(12_000, 5)); assertFalse(Passage.suits(90_000, 5))
        for (n in 1..5) Passage.candidates(n).forEach { p -> assertEquals(p.to - p.from + 1, Quran.ayahsOfSurah(context, p.surah).count { it.number in p.from..p.to }) }
        assertTrue("موعظ" in Quran.ayahsOfSurah(context, 10)[56].text.filter { it.isLetter() })
    }

    private fun captions() = JourneyCaptions("سورة يونس", Caption("سورة البقرة", "بصوت القارئ"), "محمود خليل الحصري", "سورة البقرة") { "١٢ مارس ٢٠٢٦" }

    @Test
    fun everyMomentDraws() {
        val f = film()
        for ((w, h) in listOf(270 to 480, 480 to 270)) {
            val painter = JourneyPainter(context, f, captions(), w, h, true)
            val c = Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))
            for (ms in 0..f.lengthMs step 700) { f.look(ms); painter.draw(c, ms) }
        }
        assertEquals(0, JourneyPainter.counted(210, 0, 8_000)); assertEquals(210, JourneyPainter.counted(210, 4_000, 8_000))
    }

    @Test
    fun theFilmSpeaksEnglish() {
        speak(Language.ENGLISH)
        val d = Tongue.dictionary!!
        val f = film()
        val short = journey(full, Span.MONTH)
        val said = (f.shots.map { it.act }.map { JourneyWords.of(it, f.journey, "سورة البقرة", f.life, "محمود خليل الحصري") } +
            JourneyWords.of(Act.HEARD, short, "", null, null) + Span.entries.map { s -> JourneyWords.title(journey(full, s)) { "١٢ مارس ٢٠٢٦" } } +
            JourneyWords.of(Act.SURAH, short, "سورة الكهف", com.example.journey.SurahLife(18, 12, 130 * 60_000L), null))
            .flatMap { listOf(it.top, it.big, it.below, it.extra) }.filter { it.isNotBlank() && "الحصري" !in it }.map { it to d.say(it) }
        said.forEach { (a, e) -> assertTrue("$a -> $e", e.none { it in '\u0621'..'\u064A' }) }
        assertTrue(said.any { it.second == "It began on 12 March 2026" })
        assertTrue(said.any { it.second.equals("hours and 25 minutes", ignoreCase = true) })
        assertTrue(said.toString(), said.any { it.second == "And you listened to it for 2 hours and 10 minutes" })
    }

    @Test
    fun listeningIsKeptByDaySurahAndReciter() {
        val log = ListeningLog.get(context)
        val noon = 1_797_508_800_000L
        log.heard(18, "qdc7", 400, noon); log.heard(18, "qdc7", 600, noon); log.heard(18, "mp3-5", 90, noon); log.heard(0, "x", 90, noon); log.heard(1, "", 90, noon)
        val first = log.all().filter { it.day == com.example.data.khatmah.epochDayOf(noon) }
        assertEquals(setOf(Triple(18, "qdc7", 1_000L), Triple(18, "mp3-5", 90L)), first.map { Triple(it.surah, it.reciterId, it.ms) }.toSet())
        log.heard(18, "qdc7", 50, noon)
        assertEquals(1_050L, log.all().first { it.reciterId == "qdc7" && it.surah == 18 }.ms)
        assertTrue(ListeningLog.read(1, "broken;5|a").isEmpty())
        assertEquals(20_454L, ReadingStats.epochDay("20260101")); assertNull(ReadingStats.epochDay("2026"))
    }

    @Test
    fun soundsOfTwoRecordingsJoinWithoutASeam() {
        val fit = AudioTranscoder.Fit(22_050, 1, 44_100, 2)
        val ramp = ShortArray(4_000) { it.toShort() }
        val out = ramp.toList().chunked(333).flatMap { fit.of(it.toShortArray()).toList() }
        assertTrue(out.size / 2 in 7_990..8_000)
        out.chunked(2).forEachIndexed { i, (l, r) -> assertEquals(l, r); assertEquals(i / 2f, l.toFloat(), 1f) }
        val same = shortArrayOf(1, 2, 3, 4)
        assertEquals(listOf<Short>(1, 3), AudioTranscoder.Fit(44_100, 2, 44_100, 1).of(same).toList().map { it })
    }
}
