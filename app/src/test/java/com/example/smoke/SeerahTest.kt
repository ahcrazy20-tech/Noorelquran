package com.example.smoke

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentTools
import com.example.seerah.Land
import com.example.seerah.LandHeights
import com.example.seerah.Seerah
import com.example.seerah.SeerahCamera
import com.example.seerah.SeerahRenderer
import com.example.ui.daily.Hub
import com.example.ui.seerah.between
import com.example.ui.seerah.stand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.abs
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SeerahTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** A hill in the middle of a plain, so that the drawing rules do not depend on the picture decoder of the test. */
    private fun hill(land: Land) = LandHeights(land, 64, 64, FloatArray(64 * 64) { i ->
        val x = i % 64 - 32; val y = i / 64 - 32
        (0.8f - 0.05f * kotlin.math.sqrt((x * x + y * y).toFloat())).coerceAtLeast(0.1f)
    })

    @Test
    fun everyStopHasItsWordsAndTheirNumber() {
        val words = Seerah.hadith(context)
        assertEquals(Seerah.stops.size, Seerah.stops.map { it.key }.toSet().size)
        Seerah.stops.forEach { s ->
            assertTrue(s.key, s.hadith.isNotEmpty())
            s.hadith.forEach { k -> assertTrue("$k is missing", words.getValue(k).let { it.number in 1..7563 && it.text.length > 20 }) }
        }
        assertEquals(words.keys, Seerah.stops.flatMap { it.hadith }.toSet())
        assertEquals(3905, words.getValue("cave").number)
    }

    @Test
    fun theRoadGoesFromMakkahToTheMosqueAndStaysOnTheMap() {
        assertEquals(21.4225, Seerah.road(0f).first, 1e-6)
        assertEquals(24.4672, Seerah.road(1f).first, 1e-6)
        assertEquals(39.849, Seerah.road(Seerah.THAWR).second, 1e-3)
        for (i in 0..200) Seerah.road(i / 200f).let { (lat, lon) -> assertTrue(lat in Land.ROAD.south..Land.ROAD.north && lon in Land.ROAD.west..Land.ROAD.east) }
        Seerah.stops.forEach { s -> s.land?.let { l -> val (lat, lon) = Seerah.road(s.camera.at); assertTrue(s.key, lat in l.south..l.north && lon in l.west..l.east) } }
    }

    @Test
    fun theEyeStaysAboveTheGroundAndLooksAtTheRoad() {
        Seerah.stops.filter { it.land != null }.forEach { s ->
            val h = hill(s.land!!)
            for (turn in listOf(0f, 90f, 200f)) {
                val v = stand(s.land, h, s.camera, turn, 60f)!!
                assertTrue(s.key, v.y > h.ground(v.x, v.z))
            }
        }
    }

    @Test
    fun theHeadTurnsTheShortWay() {
        val a = SeerahCamera(head = 350f, pitch = 0f); val b = SeerahCamera(head = 10f, pitch = 0f)
        assertEquals(360f, between(a, b, 0.5f).head, 1f)
        assertEquals(10f, between(a, b, 1f).head, 0f)
    }

    @Test
    fun mountainsHideTheSunBehindThem() {
        val h = hill(Land.THAWR)
        val r = h.relief
        // The evening sun stands in the south-west, so the north-east foot of the hill is in the shade.
        fun lit(x: Int, y: Int) = r.get((y * 64 + x) * 4 + 3).toInt() and 0xFF
        assertTrue(lit(44, 24) < lit(20, 40))
        val ribbon = SeerahRenderer.roadOn(h)
        assertTrue(ribbon.isNotEmpty() && ribbon.size % 14 == 0)
        for (i in ribbon.indices step 7) assertTrue(abs(ribbon[i]) <= Land.THAWR.wide / 2 && ribbon[i + 1] >= 0f)
    }

    @Test
    fun northIsNorthAndEastIsEast() {
        SeerahRenderer.look(0f, 0f).let { assertEquals(-1f, it[8], 1e-5f); assertEquals(1f, it[0], 1e-5f) }
        SeerahRenderer.look(90f, 30f).let { assertEquals(sin(Math.PI / 6).toFloat(), it[7], 1e-5f); assertTrue(it[6] > 0.8f) }
        assertTrue(Land.ROAD.z(24.0) < Land.ROAD.z(22.0))
    }

    @Test
    fun itIsFound() {
        assertTrue("seerah" in AgentTools.PAGES)
        assertTrue(Hub.items.any { it.key == "seerah" })
    }
}
