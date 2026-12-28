package com.example.smoke

import com.example.i18n.Dictionary
import com.example.i18n.Language
import com.example.i18n.Meanings
import com.example.i18n.Tongue
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TongueTest {
    private val en = Dictionary.read("en")

    @After fun back() = Tongue.choose(Language.ARABIC)

    private fun says(arabic: String, english: String) = assertEquals(english, en.say(arabic))

    @Test
    fun wholeSentences() {
        says("كل المميزات", "All features")
        says("تحديث الآن", "Update now")
        assertEquals(114, en.surahs.size)
    }

    @Test
    fun sentencesWithPlaces() {
        says("سورة الكهف • الآية ٩", "Surah Al-Kahf • Ayah 9")
        says("سورة الليل", "Surah Al-Layl")
        says("الليل", "Night")
        says("صفحة ٥٠ • مكية • ٧ آية", "Page 50 • Makkan • 7 ayat")
        says("الجزء ٣ • البقرة", "Juz 3 • Al-Baqarah")
        says("🎧 كل المميزات", "🎧 All features")
        says("استعد للصلاة وتوضأ — ٤:١٥ م حسب توقيت الرياض", "Get ready and make wudu — 4:15 PM by the time of Riyadh")
        says("٥:٠٧ ص", "5:07 AM")
        says("٨٥٪", "85%")
        says("🤍 الإحرام من الميقات", "🤍 Ihram from the miqat")
        says("كل الجمعة الساعة ١٠:٠٠ ص", "Every Friday at 10:00 AM")
        says("كل يوم بعد الفجر بـ٢٠ دقيقة", "Every day after Fajr by 20 minutes")
        says("🔥 من غير انقطاع: الصلاة ٢ يوم • القيام ٣ ليلة", "🔥 Without a break: Prayer 2 days • Night prayer 3 nights")
        says("الصلاة ١ يوم", "Prayer 1 day")
        says("الحفظ والمراجعة: حوالي ١٩ دقيقة", "Hifz and revision: about 19 minutes")
        says("٤٥ يوم", "45 days")
        says("دقيقة", "One minute")
        // Half a sentence is worse than an Arabic one.
        says("البرتقال والتفاح", "البرتقال والتفاح")
    }

    /** What the page says changes with the hour, so every hour is asked here. */
    @Test
    fun theQiblaBySunAndMoonAtAnyHour() {
        for (sun in listOf(true, false)) for (turn in -180..180) {
            val said = en.say(com.example.ui.sky.qiblaWords(turn.toDouble(), sun))
            assertTrue(said, said.none { Dictionary.isArabicLetter(it) } && (if (sun) "the sun" else "the moon") in said)
        }
    }

    @Test
    fun theQuranAndTheDuasAreNeverTouched() {
        for (s in listOf(
            "قُلْ هُوَ اللَّهُ أَحَدٌ", "مِن شَرِّ مَا خَلَقَ", "وَالْعَصْرِ", "إِنَّا أَعْطَيْنَاكَ الْكَوْثَرَ",
            "اللَّهُمَّ أَنْتَ السَّلَامُ وَمِنْكَ السَّلَامُ",
            "من يعمل عملا صالحا فلنفسه، ومن أساء فعليها، وما ربك بظلام للعبيد",
            "أمر الله نبيه بالصبر على ما يلقاه من أذى قومه، وذكر قصة من قبله من الرسل"
        )) assertEquals(s, en.say(s))
        // The sentence around an ayah is said, and the ayah stays.
        assertTrue("قُلْ هُوَ اللَّهُ أَحَدٌ" in en.say("سورة الإخلاص، الآية ١: ﴿قُلْ هُوَ اللَّهُ أَحَدٌ﴾"))
    }

    @Test
    fun everyEntryHasTheSamePlacesInBothLanguages() {
        val lines = Dictionary::class.java.getResourceAsStream("/noor/en.tsv")!!.bufferedReader().readLines()
        assertTrue(lines.size > 2500)
        lines.forEach { l ->
            val (a, b) = l.split('\t')
            assertEquals(l, a.split("{}").size, b.split("{}").size)
            assertTrue(l, b.isNotBlank())
        }
    }

    @Test
    fun arabicIsTheSentenceItself() {
        Tongue.choose(Language.ARABIC)
        assertEquals("كل المميزات", com.example.i18n.say("كل المميزات"))
        Tongue.choose(Language.ENGLISH)
        assertEquals("All features", com.example.i18n.say("كل المميزات"))
        assertEquals("Al-Layl", Tongue.surah(92, "الليل"))
    }

    @Test
    fun translationsOfTheMeanings() {
        assertEquals("Say, \"He is Allāh, [who is] One,", Meanings.clean("Say, \"He is Allāh, [who is] One,<sup foot_note=197829>1</sup>"))
        assertEquals(listOf("a b", "c & d"), Meanings.parse("""{"translations":[{"text":"a  <i>b</i>"},{"text":"c &amp; d"}]}"""))
        assertEquals(Meanings.all.size, Meanings.all.map { it.id }.toSet().size)
        assertTrue(Meanings.all.map { it.language }.toSet().size >= 50)
        assertNull(Meanings.chosen)
    }
}
