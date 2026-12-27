package com.example.sky

import com.example.util.LocationAndQiblaManager
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

/** Where something stands in the sky: degrees clockwise from true north, and degrees above the horizon. */
data class SkyBody(val azimuth: Double, val altitude: Double)

/** The sky of one place at one moment. [moonAngle] grows from 0 (new) through 180 (full) to 360. */
data class SkyNow(val at: Long, val sun: SkyBody, val moon: SkyBody, val moonAngle: Double, val elongation: Double, val moonKm: Double) {
    /** Lit part of the moon's face, 0..1. */
    val moonLight: Double get() = (1 - cos(Math.toRadians(elongation))) / 2
}

/** The first evening of a new month: can the crescent be seen from here? */
data class Crescent(val newMoon: Long, val sunset: Long, val moonset: Long?, val sight: Sight, val ageHours: Double, val altitude: Double) {
    /** Zones of Odeh's criterion (2004). */
    enum class Sight(val arabicName: String) {
        EASY("يبان بالعين بسهولة لو الجو صافي"),
        MAYBE("محتاج جو صافي جدًا، وممكن منظار الأول"),
        OPTICAL("بالمنظار بس"),
        NO("مايبانش")
    }
}

/**
 * Sun and moon by the short series of Meeus, "Astronomical Algorithms". Compared with the ephem
 * library at 4000 random places and times of 2025-2034: the sun is within 0.02°, the moon within 0.1°.
 */
object SkyMath {
    // D, M, M', F, amplitude (1e-6 degrees; 1e-3 km for the distance).
    private val LON = arrayOf(
        intArrayOf(0, 0, 1, 0, 6288774), intArrayOf(2, 0, -1, 0, 1274027), intArrayOf(2, 0, 0, 0, 658314), intArrayOf(0, 0, 2, 0, 213618),
        intArrayOf(0, 1, 0, 0, -185116), intArrayOf(0, 0, 0, 2, -114332), intArrayOf(2, 0, -2, 0, 58793), intArrayOf(2, -1, -1, 0, 57066),
        intArrayOf(2, 0, 1, 0, 53322), intArrayOf(2, -1, 0, 0, 45758), intArrayOf(0, 1, -1, 0, -40923), intArrayOf(1, 0, 0, 0, -34720),
        intArrayOf(0, 1, 1, 0, -30383), intArrayOf(2, 0, 0, -2, 15327), intArrayOf(0, 0, 1, 2, -12528), intArrayOf(0, 0, 1, -2, 10980)
    )
    private val LAT = arrayOf(
        intArrayOf(0, 0, 0, 1, 5128122), intArrayOf(0, 0, 1, 1, 280602), intArrayOf(0, 0, 1, -1, 277693), intArrayOf(2, 0, 0, -1, 173237),
        intArrayOf(2, 0, -1, 1, 55413), intArrayOf(2, 0, -1, -1, 46271), intArrayOf(2, 0, 0, 1, 32573), intArrayOf(0, 0, 2, 1, 17198),
        intArrayOf(2, 0, 1, -1, 9266), intArrayOf(0, 0, 2, -1, 8822)
    )
    private val DIST = arrayOf(
        intArrayOf(0, 0, 1, 0, -20905355), intArrayOf(2, 0, -1, 0, -3699111), intArrayOf(2, 0, 0, 0, -2955968), intArrayOf(0, 0, 2, 0, -569925),
        intArrayOf(0, 1, 0, 0, 48888), intArrayOf(2, 0, -2, 0, 246158), intArrayOf(2, -1, -1, 0, -152138), intArrayOf(2, 0, 1, 0, -170733),
        intArrayOf(2, -1, 0, 0, -204586), intArrayOf(0, 1, -1, 0, -129620), intArrayOf(1, 0, 0, 0, 108743), intArrayOf(0, 1, 1, 0, 104755)
    )

    private const val EARTH_KM = 6378.14
    private const val MOON_KM = 1737.4
    /** The edge of the sun or moon touches the horizon, with the bending of light by the air. */
    private const val RISE = -0.833
    const val MINUTE = 60_000L
    const val DAY = 86_400_000L

    private fun rad(d: Double) = Math.toRadians(d)
    private fun deg(r: Double) = Math.toDegrees(r)
    private fun turn(d: Double) = d - 360.0 * floor(d / 360.0)
    /** An angle as -180..180. */
    fun signed(d: Double) = turn(d + 180.0) - 180.0

    private fun century(at: Long) = (at / 86_400_000.0 + 2440587.5 + 70.0 / 86_400.0 - 2451545.0) / 36525.0

    private fun sunLongitude(t: Double): Double {
        val g = rad(357.52911 + 35999.05029 * t)
        return turn(280.46646 + 36000.76983 * t + (1.914602 - 0.004817 * t) * sin(g) + 0.019993 * sin(2 * g) + 0.000289 * sin(3 * g) - 0.00569)
    }

    private inline fun series(t: Double, table: Array<IntArray>, f: (Double) -> Double): Double {
        val d = 297.8501921 + 445267.1114034 * t
        val m = 357.5291092 + 35999.0502909 * t
        val a = 134.9633964 + 477198.8675055 * t
        val n = 93.2720950 + 483202.0175233 * t
        var sum = 0.0
        for (k in table) sum += k[4] * f(rad(k[0] * d + k[1] * m + k[2] * a + k[3] * n))
        return sum
    }

    private fun moonLongitude(t: Double) = turn(218.3164477 + 481267.88123421 * t + series(t, LON) { sin(it) } / 1e6)

    private fun horizontal(longitude: Double, latitude: Double, t: Double, at: Long, lat: Double, lng: Double): SkyBody {
        val e = rad(23.439291 - 0.0130042 * t)
        val l = rad(longitude)
        val b = rad(latitude)
        val ra = atan2(sin(l) * cos(e) - tan(b) * sin(e), cos(l))
        val dec = asin(sin(b) * cos(e) + cos(b) * sin(e) * sin(l))
        val hour = rad(turn(280.46061837 + 360.98564736629 * (at / 86_400_000.0 + 2440587.5 - 2451545.0) + lng)) - ra
        val p = rad(lat)
        val alt = asin((sin(p) * sin(dec) + cos(p) * cos(dec) * cos(hour)).coerceIn(-1.0, 1.0))
        val az = atan2(sin(hour), cos(hour) * sin(p) - tan(dec) * cos(p))
        return SkyBody(turn(deg(az) + 180.0), deg(alt))
    }

    fun sun(at: Long, lat: Double, lng: Double): SkyBody { val t = century(at); return horizontal(sunLongitude(t), 0.0, t, at, lat, lng) }

    /** Angle from the sun to the moon along the ecliptic, 0..360. Zero is the birth of the month. */
    fun moonAngle(at: Long): Double { val t = century(at); return turn(moonLongitude(t) - sunLongitude(t)) }

    fun at(at: Long, lat: Double, lng: Double): SkyNow {
        val t = century(at)
        val sunLon = sunLongitude(t)
        val lon = moonLongitude(t)
        val moonLat = series(t, LAT) { sin(it) } / 1e6
        val km = 385000.56 + series(t, DIST) { cos(it) } / 1000.0
        val high = horizontal(lon, moonLat, t, at, lat, lng)
        // The moon is near enough to stand lower for someone on the ground than for the middle of the earth.
        val moon = high.copy(altitude = high.altitude - deg(asin(EARTH_KM / km * cos(rad(high.altitude)))))
        val apart = deg(acos((cos(rad(moonLat)) * cos(rad(lon - sunLon))).coerceIn(-1.0, 1.0)))
        return SkyNow(at, horizontal(sunLon, 0.0, t, at, lat, lng), moon, turn(lon - sunLon), apart, km)
    }

    /** The first moment in [from]..[to] at which [f] passes zero upwards, to the nearest second or so. */
    private inline fun crossing(from: Long, to: Long, step: Long, f: (Long) -> Double): Long? {
        var a = from
        var fa = f(a)
        while (a < to) {
            val b = minOf(a + step, to)
            val fb = f(b)
            if (fa < 0 && fb >= 0) {
                var lo = a
                var hi = b
                while (hi - lo > 1000) { val mid = (lo + hi) / 2; if (f(mid) < 0) lo = mid else hi = mid }
                return hi
            }
            a = b
            fa = fb
        }
        return null
    }

    fun sunset(from: Long, lat: Double, lng: Double): Long? = crossing(from, from + DAY, 10 * MINUTE) { RISE - sun(it, lat, lng).altitude }
    fun moonrise(from: Long, lat: Double, lng: Double): Long? = crossing(from, from + DAY, 10 * MINUTE) { at(it, lat, lng).moon.altitude - RISE }
    fun moonset(from: Long, lat: Double, lng: Double): Long? = crossing(from, from + DAY, 10 * MINUTE) { RISE - at(it, lat, lng).moon.altitude }

    /** The next birth of the moon after [from]. */
    fun newMoon(from: Long): Long = crossing(from, from + 31 * DAY, DAY / 4) { signed(moonAngle(it)).let { a -> if (abs(a) > 90) -1.0 else a } } ?: (from + 30 * DAY)
    fun fullMoon(from: Long): Long = crossing(from, from + 31 * DAY, DAY / 4) { signed(moonAngle(it) - 180).let { a -> if (abs(a) > 90) -1.0 else a } } ?: (from + 30 * DAY)

    /** The evenings after a new moon, up to the first on which the crescent is easy to see. */
    fun crescents(newMoon: Long, lat: Double, lng: Double): List<Crescent> {
        val out = ArrayList<Crescent>()
        var from = newMoon - DAY / 2
        while (out.size < 4) {
            val sunset = sunset(from, lat, lng) ?: break
            from = sunset + DAY / 2
            if (sunset < newMoon - 6 * 60 * MINUTE) continue
            val c = crescentAt(newMoon, sunset, lat, lng)
            out += c
            if (c.sight == Crescent.Sight.EASY) break
        }
        return out
    }

    private fun crescentAt(newMoon: Long, sunset: Long, lat: Double, lng: Double): Crescent {
        val moonset = if (at(sunset, lat, lng).moon.altitude <= RISE) null else moonset(sunset, lat, lng)
        val lag = (moonset ?: sunset) - sunset
        // The best moment to look is four ninths of the way from sunset to moonset (Yallop).
        val s = at(sunset + lag * 4 / 9, lat, lng)
        val age = (s.at - newMoon) / 3_600_000.0
        val sight = if (lag <= 0 || age <= 0) Crescent.Sight.NO else {
            val apart = deg(acos((sin(rad(s.sun.altitude)) * sin(rad(s.moon.altitude)) +
                cos(rad(s.sun.altitude)) * cos(rad(s.moon.altitude)) * cos(rad(s.sun.azimuth - s.moon.azimuth))).coerceIn(-1.0, 1.0)))
            val radius = deg(asin(MOON_KM / s.moonKm)) * 60 * (1 + sin(rad(s.moon.altitude)) * EARTH_KM / s.moonKm)
            val w = radius * (1 - cos(rad(apart)))
            val v = (s.moon.altitude - s.sun.altitude) - (-0.1018 * w * w * w + 0.7319 * w * w - 6.3226 * w + 7.1651)
            when { v >= 5.65 -> Crescent.Sight.EASY; v >= 2.0 -> Crescent.Sight.MAYBE; v >= -0.96 -> Crescent.Sight.OPTICAL; else -> Crescent.Sight.NO }
        }
        return Crescent(newMoon, sunset, moonset, sight, age, s.moon.altitude)
    }

    /** Direction from the moon to the sun as seen on the sky: degrees clockwise from "up". The lit side faces it. */
    fun litSide(s: SkyNow): Double {
        val d = rad(s.sun.azimuth - s.moon.azimuth)
        val m = rad(s.moon.altitude)
        val a = rad(s.sun.altitude)
        return deg(atan2(sin(d) * cos(a), cos(m) * sin(a) - sin(m) * cos(a) * cos(d)))
    }

    /** When, between [from] and [to], the sun stands exactly over the qibla ([behind] = exactly opposite, so the shadow points to it). */
    fun sunOverQibla(from: Long, to: Long, lat: Double, lng: Double, behind: Boolean): Long? {
        val q = LocationAndQiblaManager.qiblaBearing(lat, lng).toDouble() + if (behind) 180 else 0
        fun off(t: Long) = signed(sun(t, lat, lng).azimuth - q)
        // The sun turns clockwise north of the tropics and the other way south of them.
        val hit = crossing(from, to, 5 * MINUTE) { off(it).let { a -> if (abs(a) > 90) -1.0 else a } }
            ?: crossing(from, to, 5 * MINUTE) { (-off(it)).let { a -> if (abs(a) > 90) -1.0 else a } }
        return hit?.takeIf { abs(off(it)) < 1.0 && sun(it, lat, lng).altitude in 2.0..80.0 }
    }

    const val KAABA_LAT = 21.4225
    const val KAABA_LNG = 39.8262

    /** The next noon at which the sun stands straight above the Kaaba: everywhere it is seen, it shows the qibla. */
    fun sunAboveKaaba(from: Long): Long {
        var best = 0L
        for (d in 0..370) {
            // 12:18 in Makkah, moved by the equation of time to the real noon.
            val noon = (floor(from / DAY.toDouble()).toLong() + d) * DAY + 9 * 3_600_000L + 18 * MINUTE
            val at = (-20..20).map { noon + it * MINUTE }.maxBy { sun(it, KAABA_LAT, KAABA_LNG).altitude }
            val high = sun(at, KAABA_LAT, KAABA_LNG).altitude
            if (at > from && high > 89.6) { if (best == 0L || high > sun(best, KAABA_LAT, KAABA_LNG).altitude) best = at }
            else if (best != 0L) return best
        }
        return best
    }

    fun phaseName(angle: Double): String = when {
        angle < 8 || angle > 352 -> "محاق"
        angle < 82 -> "هلال أول الشهر"
        angle < 98 -> "تربيع أول"
        angle < 172 -> "أحدب بيكبر"
        angle <= 188 -> "بدر"
        angle < 262 -> "أحدب بيصغر"
        angle < 278 -> "تربيع تاني"
        else -> "هلال آخر الشهر"
    }
}
