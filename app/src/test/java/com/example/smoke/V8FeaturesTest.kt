package com.example.smoke

import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import com.example.daily.HomeCard
import com.example.daily.HomeLayout
import com.example.data.prefs.SavedPlace
import com.example.mosque.HallEcho
import com.example.mosque.HeadPose
import com.example.mosque.MosqueAudioProcessor
import com.example.mosque.MosqueLight
import com.example.mosque.MosqueSound
import com.example.sky.SkyBody
import com.example.sky.SkyMath
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class V8FeaturesTest {
    private val rate = 44_100

    @After
    fun close() { MosqueSound.open = false; MosqueSound.side = 0f; MosqueSound.outdoors = false }

    private fun rms(a: FloatArray, from: Int, to: Int): Double { var s = 0.0; for (i in from until to) s += a[i] * a[i]; return sqrt(s / (to - from)) }

    @Test
    fun theHallAnswersAndFallsSilent() {
        for (court in listOf(false, true)) {
            val hall = HallEcho(rate).apply { room(court) }
            val out = FloatArray(rate * 5)
            for (i in out.indices) { hall.step(if (i < rate / 2) 0.4f * sin(2 * PI * 440 * i / rate).toFloat() else 0f); out[i] = hall.left }
            assertTrue(out.all { it.isFinite() && abs(it) < 2f })
            val during = rms(out, rate / 4, rate / 2)
            val after = rms(out, rate * 3 / 4, rate)
            val end = rms(out, rate * 4, rate * 5)
            assertTrue("the hall is silent: $during", during > 0.02)
            assertTrue("no echo stays: $after", if (court) after < during else after > during * 0.03)
            assertTrue("the echo never ends: $end", end < during * 0.001)
        }
    }

    private fun samples(n: Int, channels: Int): ByteBuffer {
        val b = ByteBuffer.allocateDirect(n * channels * 2).order(ByteOrder.nativeOrder())
        for (i in 0 until n) for (c in 0 until channels) b.putShort((9000 * sin(2 * PI * (300 + 90 * c) * i / rate)).toInt().toShort())
        b.flip()
        return b
    }

    private fun processor(channels: Int) = MosqueAudioProcessor().apply {
        assertEquals(2, configure(AudioProcessor.AudioFormat(rate, channels, C.ENCODING_PCM_16BIT)).channelCount)
        assertTrue(isActive)
        flush()
    }

    @Test
    fun closedMosqueLeavesTheSoundAlone() {
        MosqueSound.open = false
        val stereo = processor(2)
        stereo.queueInput(AudioProcessor.EMPTY_BUFFER) // the player starts with this
        assertEquals(0, stereo.output.remaining())
        val a = samples(2000, 2)
        val want = ShortArray(4000).also { a.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer().get(it) }
        stereo.queueInput(a)
        assertEquals(0, a.remaining())
        assertArrayEquals(want, ShortArray(4000).also { stereo.output.asShortBuffer().get(it) })
        // A mono recording comes out of both sides.
        val mono = processor(1)
        val m = samples(1000, 1)
        val one = ShortArray(1000).also { m.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer().get(it) }
        mono.queueInput(m)
        val two = ShortArray(2000).also { mono.output.asShortBuffer().get(it) }
        for (i in 0 until 1000) { assertEquals(one[i], two[2 * i]); assertEquals(one[i], two[2 * i + 1]) }
    }

    @Test
    fun theVoiceComesFromTheMihrab() {
        MosqueSound.open = true
        MosqueSound.side = (PI / 2).toFloat() // the listener looked left: the mihrab is on the right
        val p = processor(1)
        var left = 0.0
        var right = 0.0
        repeat(30) { k ->
            p.queueInput(samples(rate / 10, 1))
            val o = p.output.asShortBuffer()
            assertEquals(rate / 10 * 2, o.remaining())
            while (o.hasRemaining()) { val l = o.get().toDouble(); val r = o.get().toDouble(); if (k > 15) { left += l * l; right += r * r } }
        }
        assertTrue("left $left right $right", right > left * 1.5)
        assertTrue(MosqueSound.voice() > 0.1f)
    }

    @Test
    fun theLightFollowsTheSun() {
        val cairo = SavedPlace(30.0444, 31.2357, "القاهرة", "EG", "Africa/Cairo")
        val noon = 1_798_364_400_000L // 27 Dec 2026, 11:40 in Cairo
        val day = MosqueLight.at(noon, cairo)
        val night = MosqueLight.at(noon + 12 * 3_600_000L, cairo)
        assertTrue(day.day > 0.9f && day.stars == 0f && day.sunColor[0] > 5f && day.sun[1] > 0.4f)
        assertTrue(night.day == 0f && night.stars > 0.9f && night.lamps > day.lamps && night.skyTop[2] < 0.05f)
        // Cairo prays towards the south-east: before noon the sun stands nearly ahead.
        assertTrue(day.sun[2] > 0.5f)
        for (h in 0 until 48) { val l = MosqueLight.at(noon + h * 1_800_000L, cairo); assertTrue((l.sunColor + l.ambient + l.skyLow).all { it.isFinite() && it >= 0f }) }
        assertArrayEquals(floatArrayOf(0f, 0f, 1f), MosqueLight.direction(SkyBody(136.0, 0.0), 136.0), 1e-5f)
        assertArrayEquals(floatArrayOf(1f, 0f, 0f), MosqueLight.direction(SkyBody(226.0, 0.0), 136.0), 1e-5f)
        assertTrue(SkyMath.at(noon, 30.0, 31.0).sun.altitude > 20)
    }

    /** The matrix of an upright phone that looks to [yaw] degrees and is tilted up by [pitch]. */
    private fun held(yaw: Double, pitch: Double): FloatArray {
        val a = Math.toRadians(yaw); val e = Math.toRadians(pitch)
        val x = doubleArrayOf(cos(a), -sin(a), 0.0)
        val f = doubleArrayOf(sin(a) * cos(e), cos(a) * cos(e), sin(e))
        val y = doubleArrayOf(-sin(a) * sin(e), -cos(a) * sin(e), cos(e))
        return FloatArray(9) { i -> when (i % 3) { 0 -> x[i / 3]; 1 -> y[i / 3]; else -> -f[i / 3] }.toFloat() }
    }

    @Test
    fun thePhoneTurnsTheHead() {
        for (yaw in listOf(-170, -60, 0, 45, 130)) for (pitch in listOf(-89, -45, 0, 30, 80)) {
            val (a, e) = HeadPose.of(held(yaw.toDouble(), pitch.toDouble()))
            assertEquals("yaw of $yaw/$pitch", yaw.toDouble(), Math.toDegrees(a.toDouble()), 0.05)
            assertEquals("pitch of $yaw/$pitch", pitch.toDouble(), Math.toDegrees(e.toDouble()), 0.05)
        }
        assertEquals(-0.1f, HeadPose.wrap((2 * PI - 0.1).toFloat()), 1e-4f)
    }

    @Test
    fun theMosqueCardComesNearTheTop() {
        assertEquals(1, HomeLayout().order.indexOf(HomeCard.MOSQUE))
        val old = HomeLayout.parse("WIRD,PRAYER,HIFZ,AYAH", null, null)
        assertEquals(2, old.order.indexOf(HomeCard.MOSQUE))
        val moved = HomeLayout.parse("WIRD,PRAYER,HIFZ,MOSQUE", null, null)
        assertEquals(moved.order.indexOf(HomeCard.HIFZ) + 1, moved.order.indexOf(HomeCard.MOSQUE))
    }
}
