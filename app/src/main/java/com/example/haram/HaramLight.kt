package com.example.haram

import com.example.data.prefs.SavedPlace
import com.example.mosque.MosqueLight
import com.example.sky.SkyBody
import com.example.sky.SkyMath
import kotlin.math.cos
import kotlin.math.sin

/** When to visit: now, or a moment found from where the sun stands over Makkah. */
enum class HaramHour(val arabicName: String, val altitude: Double, val rising: Boolean) {
    NOW("دلوقتي في مكة", 0.0, true), DAWN("الفجر", -7.0, true), MORNING("الضحى", 32.0, true), SUNSET("قبل المغرب", 9.0, false), NIGHT("الليل", -28.0, false)
}

object HaramLight {
    val MAKKAH = SavedPlace(21.4225, 39.8262, "مكة المكرمة", "SA", "Asia/Riyadh")
    /** The compass direction out of the side with the door: about north-east. */
    private const val DOOR = 55.0

    /** A direction in the sky in the axes of [HaramGround]. */
    fun direction(b: SkyBody): FloatArray {
        val a = Math.toRadians(b.azimuth - DOOR)
        val e = Math.toRadians(b.altitude)
        return floatArrayOf((cos(a) * cos(e)).toFloat(), sin(e).toFloat(), (sin(a) * cos(e)).toFloat())
    }

    fun time(hour: HaramHour, now: Long): Long {
        if (hour == HaramHour.NOW) return now
        val day = 24 * 60 * SkyMath.MINUTE
        val shift = 3 * 60 * SkyMath.MINUTE
        val midnight = Math.floorDiv(now + shift, day) * day - shift
        fun height(t: Long) = SkyMath.at(t, MAKKAH.latitude, MAKKAH.longitude).sun.altitude
        val from = midnight + if (hour.rising) 0 else 12 * 60 * SkyMath.MINUTE
        return (0 until 72).map { from + it * 10 * SkyMath.MINUTE }.minBy { kotlin.math.abs(height(it) - hour.altitude) }
    }

    fun at(time: Long): MosqueLight = MosqueLight.at(time, MAKKAH, ::direction)

    /** The floodlights come on as the day goes. */
    fun lamps(l: MosqueLight): Float = (1.15f - 1.15f * l.day).coerceIn(0f, 1f)

    fun exposure(l: MosqueLight): Float {
        // White stone: measure the light that falls on it and open the eye to match.
        val up = l.sun[1].coerceAtLeast(0f)
        val e = 0.30f * (l.sunColor[0] + l.sunColor[1] + l.sunColor[2]) / 3 * (up + 0.35f) + 0.5f * (l.skyTop[1] + l.skyLow[1]) * 0.5f + lamps(l) * 0.62f + 0.05f
        return (0.62f / e).coerceIn(0.30f, 1.3f)
    }
}
