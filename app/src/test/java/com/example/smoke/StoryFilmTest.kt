package com.example.smoke

import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.SurahTimings
import com.example.data.remote.VerseTiming
import com.example.mushaf.Quran
import com.example.stories.FilmReel
import com.example.stories.Stories
import com.example.stories.StoryFilm
import com.example.stories.StoryRenderer
import com.example.stories.World
import com.example.studio.AyahTimeline
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StoryFilmTest {
    private val context = ApplicationProvider.getApplicationContext<android.app.Application>()
    private fun words(surah: Int, ayah: Int) = AyahTimeline.words(Quran.ayahsOfSurah(context, surah).first { it.number == ayah }.text)

    @Test
    fun everySceneOfEveryStoryHasAPlaceOfItsOwn() {
        Stories.all.forEach { s ->
            context.assets.open("story/cards/${s.key}.webp").close()
            s.parts.forEach { p ->
                assertTrue("${s.key} ${p.surah}:${p.from}", StoryFilm.cuesOf(p.surah).any { it.ayah == p.from && it.word == 1 })
                assertTrue(StoryFilm.covers(p.surah, p.from, p.to))
            }
        }
        assertFalse(StoryFilm.covers(112, 1, 4))
        World.entries.forEach { w -> context.assets.open("story/${w.file}.glsl").close() }
    }

    @Test
    fun cuesAreInOrderAndTheirWordsExist() {
        Stories.all.flatMap { it.parts }.map { it.surah }.distinct().forEach { surah ->
            val cues = StoryFilm.cuesOf(surah)
            cues.zipWithNext().forEach { (a, b) -> assertTrue("$surah:${b.ayah}", a.ayah < b.ayah || (a.ayah == b.ayah && a.word < b.word)) }
            cues.filter { it.word > 1 }.forEach { assertTrue("$surah:${it.ayah}", it.word <= words(surah, it.ayah).size) }
        }
    }

    @Test
    fun theSeaPartsWithItsWord() {
        assertTrue("فَٱنفَلَقَ" in words(26, 63)[7])
        assertEquals(0f, StoryFilm.at(26, 63, 7).b)
        assertEquals(1f, StoryFilm.at(26, 63, 8).b)
        // The fire is a fire until it is told to be cool.
        assertEquals(1f, StoryFilm.at(21, 69, 2).a)
        assertEquals(0f, StoryFilm.at(21, 69, 3).a)
        assertEquals(World.ARK, StoryFilm.at(11, 44, 10).world)
        assertEquals(World.JUDI, StoryFilm.at(11, 44, 11).world)
    }

    @Test
    fun aWordIsFoundAcrossTheSlidesOfALongAyah() {
        val n = words(11, 44).size
        val timings = SurahTimings(7, 11, "", n * 1000L, listOf(VerseTiming(44, 0, n * 1000L, LongArray(n * 3) { i -> when (i % 3) { 0 -> i / 3 + 1L; 1 -> i / 3 * 1000L; else -> i / 3 * 1000L + 900 } })))
        val line = AyahTimeline.build(timings, 44, listOf(Quran.ayahsOfSurah(context, 11).first { it.number == 44 }.text), 30)!!
        assertTrue(line.slides.size > 1)
        for (w in 1..n) assertEquals(44 to w, line.wordAt((w - 1) * 1000L + 500))
    }

    @Test
    fun theReelFadesBetweenWorldsAndGlidesWithinOne() {
        val reel = FilmReel()
        reel.aim(StoryFilm.at(26, 62)); assertTrue(reel.step(0f))
        repeat(60) { assertFalse(reel.step(1 / 30f)) }
        assertEquals(1f, reel.fade)
        reel.aim(StoryFilm.at(26, 63, 8))
        var before = reel.now[8]
        repeat(400) { assertFalse(reel.step(1 / 30f)); assertTrue(reel.now[8] >= before); before = reel.now[8] }
        assertTrue(before > 0.9f)
        reel.aim(StoryFilm.at(28, 3))
        var frames = 0
        while (!reel.step(1 / 30f)) { frames++; assertTrue(frames < 40) }
        assertEquals(World.NILE, reel.look!!.world)
        assertEquals(0f, reel.fade)
    }

    @Test
    fun everyPhoneSettlesOnASizeItCanDraw() {
        // What a picture with a short side of 300 takes, from the newest phones to one that draws in software.
        for (at300 in listOf(.3f, 1f, 3f, 12f, 40f, 1500f)) {
            fun ms(size: Int) = .4f + at300 * size * size / 90_000f
            var size = 300
            repeat(4) { size = StoryRenderer.fit(size, ms(size)) }
            assertEquals("still changing at $at300", size, StoryRenderer.fit(size, ms(size)))
            assertTrue(size == 160 || ms(size) <= 16f)
        }
        assertEquals(900, StoryRenderer.fit(300, .5f))
    }
}
