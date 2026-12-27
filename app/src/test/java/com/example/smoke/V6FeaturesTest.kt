package com.example.smoke

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.daily.HifzPlanState
import com.example.daily.HomeCard
import com.example.daily.HomeLayout
import com.example.daily.SalahDay
import com.example.daily.SalahState
import com.example.daily.SalahStatus
import com.example.data.local.QuranStaticCatalog
import com.example.data.local.Reciters
import com.example.data.remote.RecitationTimings
import com.example.data.stats.WorshipStats
import com.example.domain.DailyPrayerTimes
import com.example.domain.Prayer
import com.example.domain.VoiceCommand
import com.example.domain.VoiceCommandParser
import com.example.kids.Kids
import com.example.kids.KidsMode
import com.example.kids.KidsStore
import com.example.library.Hisn
import com.example.ramadan.FastKind
import com.example.ramadan.FastState
import com.example.ui.daily.GlobalSearch
import com.example.ui.daily.Hub
import com.example.umrah.Umrah
import com.example.umrah.UmrahStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V6FeaturesTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // ---------------------------------------------------------------- reciters

    @Test
    fun reciterListIsWholeAndUnique() {
        assertTrue(Reciters.more.size > 200)
        assertEquals(Reciters.all.size, Reciters.all.map { it.id }.toSet().size)
        Reciters.more.forEach { r ->
            assertTrue(r.id, r.nameArabic.isNotBlank() && r.surahAudioBaseUrl.startsWith("https://cdn.mp3quran.net/audio/"))
            assertTrue(r.id, r.surahs == null || r.surahs!!.isNotEmpty() && r.surahs!!.all { it in 1..114 })
            assertEquals(r, Reciters.byId(r.id))
        }
        Kids.teachers.forEach { (id, _) -> assertNotNull(id, Reciters.byId(id)) }
    }

    @Test
    fun surahRangesAreRead() {
        assertEquals(setOf(1, 5, 27, 28, 29), Reciters.ranges("1,5,27-29"))
    }

    @Test
    fun aReciterIsFoundByNameAndByVoice() {
        val r = Reciters.more.first { it.style == "مرتل" && it.surahs == null && it.nameArabic.split(' ').size == 2 }
        assertTrue(Reciters.search(r.nameArabic).any { it.id == r.id })
        val cmd = VoiceCommandParser(QuranStaticCatalog.allSurahs.associate { it.number to it.nameArabic }, QuranStaticCatalog.worldReciters.associate { it.id to it.nameArabic }).parse("شغل سورة الملك بصوت ${r.nameArabic}")
        assertTrue("$cmd", cmd is VoiceCommand.PlaySurah && cmd.surah == 67 && cmd.reciterId == r.id)
    }

    private fun timing(vararg ayat: Triple<Int, Int, Int>) =
        ayat.joinToString(",", "[", "]") { (a, s, e) -> """{"ayah":$a,"start_time":$s,"end_time":$e}""" }

    @Test
    fun timingsWithAMissingAyahAreRefused() {
        val whole = timing(Triple(0, 0, 900), Triple(1, 900, 3000), Triple(2, 3000, 6000), Triple(3, 6000, 9000))
        val t = RecitationTimings.parse(1, 108, RecitationTimings.fromMp3quran(whole, 108, "https://x/108.mp3")!!)
        assertEquals(3, t!!.verses.size)
        assertEquals(3000L, t.verses[1].fromMs)
        assertEquals("https://x/108.mp3", t.audioUrl)
        assertNull(RecitationTimings.fromMp3quran(timing(Triple(1, 0, 3000), Triple(3, 6000, 9000)), 108, "https://x/108.mp3"))
    }

    // ---------------------------------------------------------------- hisn al-muslim

    @Test
    fun hisnIsWholeAndItsAyatAreTheMushafText() = kotlinx.coroutines.runBlocking {
        val all = Hisn.load(context)
        assertEquals(133, all.size)
        assertEquals(302, all.sumOf { it.items.size })
        val keys = all.flatMap { c -> c.items.map { it.key } }
        assertEquals(keys.size, keys.toSet().size)
        assertTrue(all.all { c -> c.title.isNotBlank() && c.items.isNotEmpty() && c.items.all { it.text.isNotBlank() && it.count >= 1 && it.source.isNotBlank() } })
        listOf(Hisn.MORNING to "الصباح", Hisn.EVENING to "المساء", Hisn.SLEEP to "النوم", Hisn.AFTER_PRAYER to "السلام من الصلاه").forEach { (id, word) ->
            assertTrue(id, word in com.example.domain.ArabicText.normalize(all.first { it.id == id }.title))
        }
        // Every word between the ornate brackets is a word of the bundled mushaf.
        val store = com.example.data.quran.QuranTextStore.get(context)
        store.ensureLoaded()
        fun clean(s: String) = java.text.Normalizer.normalize(s.replace("۞", "").replace(Regex("۝[٠-٩]+"), "").replace(Regex("\\s+"), " ").trim(), java.text.Normalizer.Form.NFC)
        val mushaf = clean((1..store.totalVerses).joinToString(" ") { store.verseByGlobal(it)!!.text })
        val quotes = all.flatMap { it.items }.flatMap { Regex("﴿([^﴾]*)﴾").findAll(it.text).map { m -> clean(m.groupValues[1]) } }
        assertTrue(quotes.size > 20)
        quotes.forEach { assertTrue(it, it in mushaf) }
        assertTrue(Hisn.search(all, "السفر").first().title.isNotBlank())
        assertEquals(Hisn.MORNING, Hisn.forNow(6))
        assertEquals(Hisn.EVENING, Hisn.forNow(17))
    }

    // ---------------------------------------------------------------- umrah

    @Test
    fun lapsAreCounted() {
        val store = UmrahStore.get(context)
        store.start()
        val tawaf = Umrah.steps.first { it.key == Umrah.TAWAF }
        assertFalse(store.state.value.canLeave(tawaf))
        repeat(9) { store.lap(tawaf, 1) }
        assertEquals("never more than seven", 7, store.state.value.lapsOf(tawaf))
        assertTrue(store.state.value.canLeave(tawaf))
        store.lap(tawaf, -1)
        assertEquals(6, store.state.value.lapsOf(tawaf))
        store.goTo(3)
        store.start()
        assertEquals("a new umrah starts from zero", 0, store.state.value.step + store.state.value.lapsOf(tawaf))
        assertEquals(listOf("ihram", "haram", Umrah.TAWAF, "maqam", Umrah.SAI, "halq"), Umrah.steps.map { it.key })
        assertTrue(Umrah.steps.flatMap { it.words }.all { it.source.isNotBlank() })
    }

    // ---------------------------------------------------------------- kids

    @Test
    fun aStarIsGivenOncePerWayOfLearning() {
        val store = KidsStore.get(context)
        assertTrue(store.finish(112, KidsMode.LISTEN))
        assertFalse(store.finish(112, KidsMode.LISTEN))
        assertTrue(store.finish(112, KidsMode.REPEAT))
        assertEquals(2, store.state.value.done[112]?.size)
        assertEquals(1, Kids.next(emptyMap()))
        assertEquals(114, Kids.next(mapOf(1 to KidsMode.entries.toSet())))
        assertEquals(38, Kids.surahs.toSet().size)
    }

    // ---------------------------------------------------------------- search

    @Test
    fun searchUnderstandsPlaces() {
        assertEquals(GlobalSearch.Place(2, 255), GlobalSearch.place("البقرة ٢٥٥"))
        assertEquals(GlobalSearch.Place(2, 255), GlobalSearch.place("سورة البقرة آية 255"))
        assertEquals(GlobalSearch.Place(3, 8), GlobalSearch.place("آل عمران 8"))
        assertEquals(GlobalSearch.Place(18, 10), GlobalSearch.place("18:10"))
        assertNull("no such ayah", GlobalSearch.place("الإخلاص 9"))
        assertEquals(50, GlobalSearch.page("صفحة ٥٠"))
        assertNull(GlobalSearch.page("صفحة ٧٠٠"))
        assertEquals(18, GlobalSearch.surahs("كهف").first().number)
        assertEquals(38, GlobalSearch.surahs("ص").single().number)
        assertTrue(GlobalSearch.surahs("القبلة").isEmpty())
        assertTrue(Hub.search("طواف").any { it.key == "umrah" })
    }

    // ---------------------------------------------------------------- the Today page

    @Test
    fun homeCardsMoveHideAndSurviveAnUpdate() {
        val l = HomeLayout().move(HomeCard.AYAH, -1).toggle(HomeCard.QIYAM)
        assertEquals(HomeCard.SHORTCUTS, l.order.last())
        assertFalse(HomeCard.QIYAM in l.visible)
        assertEquals(l.order, l.move(l.order.first(), -1).order)
        // A list saved before some cards existed.
        val old = HomeLayout.parse("AYAH,PRAYER,GONE", "WIRD", null)
        assertEquals(listOf(HomeCard.AYAH, HomeCard.PRAYER), old.order.take(2))
        assertEquals(HomeCard.entries.toSet(), old.order.toSet())
        assertEquals(setOf(HomeCard.WIRD), old.hidden)
        assertEquals(listOf("studio", "kids", "zakat"), HomeLayout().pickShortcut("zakat").shortcuts)
    }

    // ---------------------------------------------------------------- stats

    @Test
    fun worshipIsCountedFromTheLogs() {
        val today = 20_000L
        val five = Prayer.entries.filter { it.isObligatory }
        val salah = SalahState(mapOf(
            today - 1 to SalahDay(five.associateWith { SalahStatus.JAMAAH }),
            today - 2 to SalahDay(five.associateWith { SalahStatus.ON_TIME })
        ))
        val w = WorshipStats.of(
            salah, FastState(mapOf(today - 3 to FastKind.SUNNAH, today - 4 to FastKind.BROKEN, today - 90 to FastKind.RAMADAN)),
            mapOf(today - 1 to 100, today - 5 to 0, today - 60 to 10), 1, HifzPlanState(completedDays = setOf(today - 1, today)), today, today
        )
        assertEquals(1f, w.salahRate, 0.001f)
        assertEquals(0.5f, w.jamaahRate, 0.001f)
        assertEquals(2, w.salahStreak)
        assertEquals(28, w.salahDays.size)
        assertEquals(5, w.salahDays[26])
        assertNull(w.salahDays[0])
        assertEquals("a broken fast is not a fast", 1, w.fasts30)
        assertEquals(2, w.fastsAll)
        assertEquals(1, w.qiyam30)
        assertEquals(100, w.qiyamAyat30)
        assertEquals(2, w.hifzStreak)
    }

    @Test
    fun timesUseTheTwelveHourClock() {
        assertEquals("4:05 ص", DailyPrayerTimes.formatMinutes(245))
        assertEquals("12:00 م", DailyPrayerTimes.formatMinutes(720))
        assertEquals("12:30 ص", DailyPrayerTimes.formatMinutes(30))
        assertEquals("7:15 م", DailyPrayerTimes.formatMinutes(19 * 60 + 15))
    }
}
