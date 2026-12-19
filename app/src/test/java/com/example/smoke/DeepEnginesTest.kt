package com.example.smoke

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.hifz.HifzCard
import com.example.data.hifz.HifzStore
import com.example.data.hifz.ReviewGrade
import com.example.deep.AyahRecognizer
import com.example.deep.Fsrs
import com.example.deep.GalaxyMap
import com.example.deep.GroundedAssistant
import com.example.deep.MutashabihatEngine
import com.example.deep.QuranCorpus
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The v3.4 on-device engines: mutashabihat, ayah recognition, FSRS, grounding and the galaxy data. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeepEnginesTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun mutashabihatFindsKnownLookAlikes() = runBlocking {
        val corpus = QuranCorpus.get(context)
        val engine = MutashabihatEngine.get(context)
        fun sib(s: Int, a: Int) = engine.siblings(corpus.indexOf(s, a), 30).map { it.verse.surah to it.verse.ayah }
        assertTrue((7 to 19) in sib(2, 35))
        assertTrue((7 to 161) in sib(2, 58))
        assertTrue((3 to 2) in sib(2, 255))
        assertEquals(30, sib(55, 13).size)
        // The biggest family is "فبأي آلاء ربكما تكذبان" (31 times).
        val top = engine.groups().first()
        assertEquals(31, top.size)
        assertTrue(top.members.all { it.surah == 55 })
        // Differences are marked on the right words: 2:35 "وكلا" vs 7:19 "فكلا".
        val s = engine.siblings(corpus.indexOf(7, 19)).first { it.verse.surah == 2 && it.verse.ayah == 35 }
        assertTrue(s.siblingSame.contains(false))
    }

    @Test
    fun recognizesRecitationFromHeardWords() = runBlocking {
        val rec = AyahRecognizer.get(context)
        fun top(h: String) = rec.recognize(h).firstOrNull()?.let { it.verse.surah to it.verse.ayah }
        assertEquals(1 to 2, top("الحمد لله رب العالمين الرحمن الرحيم مالك يوم الدين"))
        assertEquals(2 to 2, top("ذلك الكتاب لا ريب فيه هدى للمتقين الذين يؤمنون بالغيب ويقيمون الصلاة"))
        assertEquals(2 to 183, top("يا ايها الذين امنوا كتب عليكم الصيام كما كتب على الذين من قبلكم لعلكم تتقون"))
        assertEquals(108 to 1, top("انا اعطيناك الكوثر فصل لربك وانحر"))
        assertEquals(2 to 255, top("الله لا اله الا هو الحي القيوم لا تاخذه سنه ولا نوم"))
        assertTrue(rec.recognize("مرحبا كيف حالك اليوم").isEmpty() || rec.recognize("مرحبا كيف حالك اليوم").first().confidence < 0.3)
    }

    @Test
    fun fsrsGrowsIntervalsAndShrinksOnLapse() {
        var m = Fsrs.initial(3)
        val first = Fsrs.interval(m.stability)
        m = Fsrs.next(m, 3, first.toDouble())
        val second = Fsrs.interval(m.stability)
        assertTrue(second > first)
        val lapsed = Fsrs.next(m, 1, second.toDouble())
        assertTrue(lapsed.stability < m.stability)
        // Old SM-2 cards keep working and get FSRS memory on their next review.
        val old = HifzCard(page = 5, intervalDays = 20, repetitions = 4, lastReviewed = 1_000_000_000_000L, dueAt = 1_000_000_000_000L + 20 * 86_400_000L)
        val next = HifzStore.schedule(old, ReviewGrade.GOOD, old.dueAt)
        assertTrue(next.stability > 20.0)
        assertTrue(next.intervalDays > 20)
        assertEquals(1, Fsrs.gradeFromStumbles(30, 100))
        assertEquals(4, Fsrs.gradeFromStumbles(0, 100))
    }

    @Test
    fun groundingAnswersMutashabihatAndChecksQuotes() = runBlocking {
        assertEquals(2 to 255, GroundedAssistant.parseRef("فسر سورة البقرة آية ٢٥٥"))
        assertNull(GroundedAssistant.parseRef("ما معنى الصبر"))
        val g = GroundedAssistant.prepare(context, "اكتر الايات المتشابه في القران", null, null)
        assertNotNull(g.directAnswer)
        // The first family listed is فبأي آلاء ربكما تكذبان (surah 55).
        assertEquals(55, g.sources.first().surah)
        val bad = GroundedAssistant.unverifiedQuotes(
            context,
            "قال تعالى ﴿ٱللَّهُ لَاۤ إِلَـٰهَ إِلَّا هُوَ ٱلۡحَیُّ ٱلۡقَیُّومُ﴾ وقال ﴿إن الله يحب الصابرين في كل وقت وحين﴾"
        )
        assertEquals(1, bad.size)
        assertTrue(bad.first().contains("وحين"))
    }

    @Test
    fun galaxyCoversEveryAyah() = runBlocking {
        val g = GalaxyMap.load(context)
        assertEquals(6236, g.size)
        assertEquals(28, g.topicNames.size)
        assertTrue((0 until g.size).all { g.x[it] in 0f..1f && g.y[it] in 0f..1f && g.topic[it].toInt() in 0..27 })
    }
}
