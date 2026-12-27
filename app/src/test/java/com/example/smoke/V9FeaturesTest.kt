package com.example.smoke

import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentTools
import com.example.daily.HomeCard
import com.example.daily.HomeLayout
import com.example.haram.HaramEvent
import com.example.haram.HaramGround
import com.example.haram.HaramHour
import com.example.haram.HaramLight
import com.example.haram.HaramRenderer
import com.example.haram.HaramStage
import com.example.haram.HaramWalk
import com.example.haram.Pilgrims
import com.example.sky.SkyMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V9FeaturesTest {

    /** Walks until the stage changes; returns everything that happened. */
    private fun through(w: HaramWalk, pace: Float): List<HaramEvent> {
        val from = w.stage
        val all = ArrayList<HaramEvent>()
        var guard = 0
        while (w.stage == from) { all += w.walk(pace); assertTrue("never arrives", guard++ < 200_000) }
        return all
    }

    @Test
    fun theUmrahIsWalkedInItsOrder() {
        for (pace in listOf(0.02f, 0.65f, 5f)) {
            val w = HaramWalk()
            assertEquals(listOf(HaramEvent.STONE), through(w, pace))
            assertEquals(HaramStage.TAWAF, w.stage)
            val tawaf = through(w, pace)
            assertEquals(6, tawaf.count { it == HaramEvent.LAP })
            assertEquals(7, tawaf.count { it == HaramEvent.CORNER })
            assertEquals(HaramEvent.TAWAF_DONE, tawaf.last { it != HaramEvent.STONE })
            assertEquals(HaramStage.MAQAM, w.stage)
            assertTrue(!w.moves && w.walk(100f).isEmpty())
            w.next(); assertEquals(HaramStage.SAFA, w.stage)
            w.next(); assertEquals(HaramStage.SAI, w.stage)
            val sai = through(w, pace)
            assertEquals(6, sai.count { it == HaramEvent.HILL })
            assertEquals(7, sai.count { it == HaramEvent.GREEN })
            assertEquals(HaramEvent.SAI_DONE, sai.last())
            // Seven rounds from Safa end at Marwa.
            assertEquals(HaramStage.DONE, w.stage)
            assertEquals(HaramGround.MARWA_Z, w.stand().z, 0.01f)
        }
    }

    @Test
    fun theHouseStaysOnTheLeftAndTheHijrInside() {
        val w = HaramWalk(HaramStage.TAWAF)
        var last = w.stand()
        repeat(2000) {
            w.walk(0.25f)
            if (w.stage != HaramStage.TAWAF) return@repeat
            val s = w.stand()
            // The way to the middle of the House is to the left of the way ahead.
            val left = sin(s.yaw) * s.z - cos(s.yaw) * s.x
            assertTrue("the House is not on the left at ${s.x}, ${s.z}", left > 0)
            assertTrue("inside the House", abs(s.x) > 5.6f || abs(s.z) > 6.5f)
            // The wall of the Hijr ends 5.95 m from the point it curves around.
            assertTrue("inside the Hijr at ${s.x}, ${s.z}", s.z > -5.9f || hypot(s.x, minOf(s.z + 9.94f, 0f)) > 6.2f)
            // One faces the way one moves.
            assertEquals(0f, hypot(s.x - last.x - 0.25f * sin(s.yaw), s.z - last.z - 0.25f * cos(s.yaw)), 0.02f)
            last = s
        }
        // It resumes at the Stone with the rounds that were counted.
        val again = HaramWalk(HaramStage.TAWAF, 3)
        assertEquals(0f, HaramGround.pastStone(again.stand()), 0.01f)
        assertEquals(0f, again.part, 0.001f)
        again.walk(1f)
        assertEquals(3, again.laps)
    }

    @Test
    fun theWayBetweenTheHillsHasNoJumps() {
        val w = HaramWalk(HaramStage.SAI)
        var last = w.stand()
        while (w.stage == HaramStage.SAI) {
            w.walk(0.25f)
            if (w.stage != HaramStage.SAI) break
            val s = w.stand()
            assertTrue("a jump at ${last.x}, ${last.z} to ${s.x}, ${s.z}", hypot(s.x - last.x, s.z - last.z) < 0.3f)
            last = s
        }
    }

    @Test
    fun thePilgrimsWalkWithTheOthers() {
        val p = Pilgrims(60, masaa = false)
        val before = p.data.copyOf()
        p.move(1f)
        for (i in 0 until p.size) {
            val o = i * Pilgrims.STRIDE
            val x = before[o]; val z = before[o + 1]
            assertTrue("someone walks the wrong way", x * (p.data[o + 1] - z) - z * (p.data[o] - x) < 0)
        }
        val sorted = FloatArray(p.data.size)
        p.farFirst(12f, 12f, sorted, 40)
        val d = (0 until 40).map { hypot(sorted[it * Pilgrims.STRIDE] - 12f, sorted[it * Pilgrims.STRIDE + 1] - 12f) }
        assertEquals(d.sortedDescending(), d)
        val m = Pilgrims(40, masaa = true)
        repeat(4000) { m.move(0.1f) }
        assertTrue((0 until 40).all { m.data[it * Pilgrims.STRIDE + 1] in 1f..119f && abs(m.data[it * Pilgrims.STRIDE]) < 7.2f })
    }

    @Test
    fun theLightIsThatOfMakkah() {
        val now = 1_798_383_600_000L // 27 December 2026, 15:00 in Makkah
        val here = HaramLight.MAKKAH
        for (h in HaramHour.entries.filter { it != HaramHour.NOW }) {
            val sun = SkyMath.at(HaramLight.time(h, now), here.latitude, here.longitude).sun
            assertEquals(h.name, h.altitude, sun.altitude, 1.6)
            assertEquals(h.name, h.rising, sun.azimuth < 180)
            val l = HaramLight.at(HaramLight.time(h, now))
            assertTrue(HaramLight.exposure(l) in 0.3f..1.3f)
            assertEquals(1.0, l.trueSun.sumOf { (it * it).toDouble() }, 1e-3)
        }
        assertTrue(HaramLight.lamps(HaramLight.at(HaramLight.time(HaramHour.NIGHT, now))) > 0.9f)
        assertEquals(0f, HaramLight.lamps(HaramLight.at(HaramLight.time(HaramHour.MORNING, now))), 1e-4f)
        // The morning sun shines on the side with the door, the evening sun on the one behind it.
        assertTrue(HaramLight.at(HaramLight.time(HaramHour.MORNING, now)).trueSun[0] > 0)
        assertTrue(HaramLight.at(HaramLight.time(HaramHour.SUNSET, now)).trueSun[0] < 0)
    }

    @Test
    fun theClothIsStitchedWithAyat() {
        val b = HaramRenderer.embroidery(ApplicationProvider.getApplicationContext())
        assertEquals(2048, b.width)
    }

    @Test
    fun theHaramIsFound() {
        assertTrue("haram" in AgentTools.PAGES)
        assertEquals(2, HomeLayout().order.indexOf(HomeCard.HARAM))
        val old = HomeLayout.parse("PRAYER,MOSQUE,WIRD,HIFZ", null, null)
        assertEquals(1, old.order.indexOf(HomeCard.MOSQUE))
        assertEquals(2, old.order.indexOf(HomeCard.HARAM))
        val older = HomeLayout.parse("PRAYER,WIRD,HIFZ", null, null)
        assertEquals(2, older.order.indexOf(HomeCard.MOSQUE))
        assertEquals(3, older.order.indexOf(HomeCard.HARAM))
    }
}
