package com.example.mosque

import com.example.data.prefs.SavedPlace
import com.example.sky.SkyBody
import com.example.sky.SkyMath
import com.example.util.LocationAndQiblaManager
import kotlin.math.cos
import kotlin.math.sin

/** Where the listener sits. Metres; z grows towards the qibla, whose wall is at 6. */
enum class MosqueSpot(val arabicName: String, val glyph: String, val eye: FloatArray, val panel: FloatArray, /** How far up one looks at rest, radians. */ val rest: Float, val outdoors: Boolean) {
    FIRST_ROW("الصف الأول", "🕌", floatArrayOf(0f, 1.3f, -3.6f), floatArrayOf(0f, 2.75f, 3.6f, 2.75f), 0.12f, false),
    COURT("الصحن", "🌌", floatArrayOf(0f, 1.3f, -47f), floatArrayOf(0f, 6.6f, -39.4f, 2.9f), 0.24f, true),
    NAVE("وسط المسجد", "✨", floatArrayOf(0f, 1.3f, -13.5f), floatArrayOf(0f, 2.8f, -6.2f, 2.8f), 0.12f, false),
    COLUMNS("بين الأعمدة", "🪟", floatArrayOf(6f, 1.3f, -17f), floatArrayOf(6f, 2.8f, -9.8f, 2.7f), 0.12f, false)
}

/** The light in the mosque at one moment, in the units of assets/mosque/scene.glsl. */
class MosqueLight(
    val sun: FloatArray, val sunColor: FloatArray, val skyTop: FloatArray, val skyLow: FloatArray, val ambient: FloatArray,
    val lamps: Float, val stars: Float, val moon: FloatArray, val moonLit: Float, val trueSun: FloatArray,
    /** 0 at night, 1 by day. */
    val day: Float
) {
    fun exposure(outdoors: Boolean): Float = if (outdoors) lerp(1.2f, 0.42f, day) else lerp(1.05f, 0.8f, day)

    /** Sunbeams show the dust; lamps hardly do. */
    val dust: Float get() = lerp(0.35f, 1f, day)

    companion object {
        private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
        private fun smooth(from: Double, to: Double, x: Double): Float { val t = ((x - from) / (to - from)).coerceIn(0.0, 1.0); return (t * t * (3 - 2 * t)).toFloat() }
        private fun mix(a: FloatArray, b: FloatArray, t: Float) = FloatArray(3) { lerp(a[it], b[it], t) }

        /** A direction in the sky, seen by someone who faces the qibla at [qibla] degrees: right, up, forward. */
        fun direction(b: SkyBody, qibla: Double): FloatArray {
            val a = Math.toRadians(b.azimuth - qibla)
            val e = Math.toRadians(b.altitude)
            return floatArrayOf((sin(a) * cos(e)).toFloat(), sin(e).toFloat(), (cos(a) * cos(e)).toFloat())
        }

        fun at(at: Long, place: SavedPlace): MosqueLight {
            val qibla = LocationAndQiblaManager.qiblaBearing(place.latitude, place.longitude).toDouble()
            return at(at, place) { direction(it, qibla) }
        }

        /** [axes] turns a place in the sky into a direction in the scene that is drawn. */
        fun at(at: Long, place: SavedPlace, axes: (SkyBody) -> FloatArray): MosqueLight {
            val sky = SkyMath.at(at, place.latitude, place.longitude)
            val h = sky.sun.altitude
            val night = 1 - smooth(-16.0, -2.0, h)
            val high = smooth(0.0, 18.0, h)
            fun ofDay(dark: FloatArray, dusk: FloatArray, noon: FloatArray) = mix(mix(dusk, dark, night), noon, high)
            val trueSun = axes(sky.sun)
            val moon = axes(sky.moon)
            val stars = 1 - smooth(-14.0, -5.0, h)
            val moonUp = smooth(1.0, 6.0, sky.moon.altitude) * sky.moonLight.toFloat()
            val bySun = h > -3
            val shine = smooth(-0.5, 3.0, h)
            val rich = mix(floatArrayOf(9f, 3.7f, 1.3f), floatArrayOf(9f, 7.6f, 5.6f), smooth(3.0, 28.0, h))
            return MosqueLight(
                sun = if (bySun) trueSun else moon,
                sunColor = if (bySun) FloatArray(3) { rich[it] * shine } else FloatArray(3) { floatArrayOf(0.11f, 0.14f, 0.21f)[it] * moonUp * smooth(3.0, 8.0, -h) },
                skyTop = ofDay(floatArrayOf(0.004f, 0.008f, 0.022f), floatArrayOf(0.10f, 0.15f, 0.38f), floatArrayOf(0.16f, 0.36f, 0.85f)),
                skyLow = ofDay(floatArrayOf(0.014f, 0.020f, 0.045f), floatArrayOf(0.85f, 0.42f, 0.22f), floatArrayOf(0.62f, 0.78f, 1.0f)),
                ambient = ofDay(floatArrayOf(0.016f, 0.024f, 0.050f), floatArrayOf(0.15f, 0.115f, 0.105f), floatArrayOf(0.30f, 0.27f, 0.23f)),
                lamps = lerp(0.55f, 0.25f, smooth(-4.0, 10.0, h)),
                stars = stars,
                moon = moon,
                moonLit = if (sky.moon.altitude > -2 && stars > 0.05f) stars * sky.moonLight.toFloat().coerceAtLeast(0.02f) else 0f,
                trueSun = trueSun,
                day = smooth(-6.0, 12.0, h)
            )
        }
    }
}
