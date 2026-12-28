package com.example.domain

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.tan

/**
 * Offline astronomical prayer-times calculator (based on the well known PrayTimes.org algorithm).
 * Works fully without internet, for any coordinates and any date.
 */
enum class CalculationMethod(
    val arabicName: String,
    val fajrAngle: Double,
    val ishaAngle: Double? = null,
    val ishaMinutesAfterMaghrib: Int? = null
) {
    EGYPT("الهيئة المصرية العامة للمساحة", 19.5, 17.5),
    UMM_AL_QURA("أم القرى (مكة المكرمة)", 18.5, ishaMinutesAfterMaghrib = 90),
    MWL("رابطة العالم الإسلامي", 18.0, 17.0),
    ISNA("أمريكا الشمالية (ISNA)", 15.0, 15.0),
    KARACHI("جامعة العلوم الإسلامية بكراتشي", 18.0, 18.0),
    GULF("منطقة الخليج", 19.5, ishaMinutesAfterMaghrib = 90),
    KUWAIT("الكويت", 18.0, 17.5),
    QATAR("قطر", 18.0, ishaMinutesAfterMaghrib = 90),
    DUBAI("دبي (الإمارات)", 18.2, 18.2),
    JORDAN("الأردن", 18.0, 18.0),
    MOROCCO("المملكة المغربية", 19.0, 17.0),
    ALGERIA("الجزائر", 18.0, 17.0),
    TUNISIA("تونس", 18.0, 18.0),
    TURKEY("تركيا (ديانت)", 18.0, 17.0),
    SINGAPORE("سنغافورة وماليزيا وإندونيسيا", 20.0, 18.0),
    FRANCE("فرنسا (UOIF)", 12.0, 12.0);

    companion object {
        /** Picks the officially used method for an ISO-3166 country code. */
        fun forCountry(countryCode: String?): CalculationMethod = when (countryCode?.uppercase()) {
            "EG", "SD", "LY", "SY", "LB", "IQ", "PS", "YE" -> EGYPT
            "SA" -> UMM_AL_QURA
            "AE" -> DUBAI
            "KW" -> KUWAIT
            "QA" -> QATAR
            "BH", "OM" -> GULF
            "JO" -> JORDAN
            "MA" -> MOROCCO
            "DZ" -> ALGERIA
            "TN" -> TUNISIA
            "TR" -> TURKEY
            "PK", "IN", "BD", "AF" -> KARACHI
            "MY", "SG", "ID", "BN" -> SINGAPORE
            "US", "CA" -> ISNA
            "FR" -> FRANCE
            else -> MWL
        }
    }
}

enum class AsrSchool(val arabicName: String, val shadowFactor: Int) {
    STANDARD("الجمهور (شافعي، مالكي، حنبلي)", 1),
    HANAFI("الحنفي", 2)
}

enum class Prayer(val arabicName: String) {
    FAJR("الفجر"),
    SUNRISE("الشروق"),
    DHUHR("الظهر"),
    ASR("العصر"),
    MAGHRIB("المغرب"),
    ISHA("العشاء");

    val isObligatory: Boolean get() = this != SUNRISE
}

/** Prayer times of one day, as minutes after local midnight. */
data class DailyPrayerTimes(
    val year: Int,
    val month: Int,
    val day: Int,
    val minutes: Map<Prayer, Int>,
    val timeZoneId: String
) {
    /** "4:05 ص": the 12-hour clock, as in the rest of the app. */
    fun formatted(prayer: Prayer): String = formatMinutes(minutes.getValue(prayer))

    /** Epoch millis of the given prayer on this day. */
    fun epochMillis(prayer: Prayer): Long {
        val cal = Calendar.getInstance(TimeZone.getTimeZone(timeZoneId))
        cal.clear()
        cal.set(year, month - 1, day, 0, 0, 0)
        return cal.timeInMillis + minutes.getValue(prayer) * 60_000L
    }

    companion object {
        fun formatMinutes(total: Int): String {
            val m = ((total % 1440) + 1440) % 1440
            return String.format(java.util.Locale.US, "%d:%02d %s", (m / 60 + 11) % 12 + 1, m % 60, if (m < 720) "ص" else "م")
        }
    }
}

object PrayerTimesCalculator {

    fun calculate(
        latitude: Double,
        longitude: Double,
        year: Int,
        month: Int,
        day: Int,
        timeZone: TimeZone,
        method: CalculationMethod,
        asrSchool: AsrSchool = AsrSchool.STANDARD
    ): DailyPrayerTimes {
        val cal = Calendar.getInstance(timeZone)
        cal.clear()
        cal.set(year, month - 1, day, 12, 0, 0)
        val tzHours = timeZone.getOffset(cal.timeInMillis) / 3_600_000.0
        val jDate = julian(year, month, day) - longitude / (15.0 * 24.0)

        // Initial guesses (in hours / 24), then refine once with the computed values.
        var t = doubleArrayOf(5.0, 6.0, 12.0, 13.0, 18.0, 18.0, 18.0)
        repeat(2) {
            t = computeOnce(t.map { it / 24.0 }.toDoubleArray(), jDate, latitude, method, asrSchool)
        }

        // Timezone adjustment.
        for (i in t.indices) t[i] += tzHours - longitude / 15.0

        // High latitude safety (angle-based method).
        val sunrise = t[1]
        val sunset = t[4]
        val night = timeDiff(sunset, sunrise)
        val fajrPortion = method.fajrAngle / 60.0 * night
        if (t[0].isNaN() || timeDiff(t[0], sunrise) > fajrPortion) t[0] = sunrise - fajrPortion
        if (method.ishaAngle != null) {
            val ishaPortion = method.ishaAngle / 60.0 * night
            if (t[6].isNaN() || timeDiff(sunset, t[6]) > ishaPortion) t[6] = sunset + ishaPortion
        }

        // Maghrib = sunset; Isha by minutes for some methods.
        t[5] = t[4]
        method.ishaMinutesAfterMaghrib?.let { minutes ->
            val ramadanExtra = if (method == CalculationMethod.UMM_AL_QURA && isRamadan(year, month, day)) 30 else 0
            t[6] = t[5] + (minutes + ramadanExtra) / 60.0
        }
        // Small precautionary offset used by most official calendars.
        t[2] += 1.0 / 60.0

        fun toMinutes(h: Double): Int = (fixHour(h) * 60.0).roundToInt()
        return DailyPrayerTimes(
            year = year,
            month = month,
            day = day,
            minutes = mapOf(
                Prayer.FAJR to toMinutes(t[0]),
                Prayer.SUNRISE to toMinutes(t[1]),
                Prayer.DHUHR to toMinutes(t[2]),
                Prayer.ASR to toMinutes(t[3]),
                Prayer.MAGHRIB to toMinutes(t[5]),
                Prayer.ISHA to toMinutes(t[6])
            ),
            timeZoneId = timeZone.id
        )
    }

    /** Convenience: times for a given epoch day in the given time zone. */
    fun calculateFor(
        latitude: Double,
        longitude: Double,
        timeMillis: Long,
        timeZone: TimeZone,
        method: CalculationMethod,
        asrSchool: AsrSchool
    ): DailyPrayerTimes {
        val cal = Calendar.getInstance(timeZone)
        cal.timeInMillis = timeMillis
        return calculate(
            latitude, longitude,
            cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH),
            timeZone, method, asrSchool
        )
    }

    private fun computeOnce(
        dayPortions: DoubleArray,
        jDate: Double,
        lat: Double,
        method: CalculationMethod,
        asrSchool: AsrSchool
    ): DoubleArray {
        val fajr = sunAngleTime(method.fajrAngle, dayPortions[0], jDate, lat, ccw = true)
        val sunrise = sunAngleTime(RISE_SET_ANGLE, dayPortions[1], jDate, lat, ccw = true)
        val dhuhr = midDay(dayPortions[2], jDate)
        val asr = asrTime(asrSchool.shadowFactor.toDouble(), dayPortions[3], jDate, lat)
        val sunset = sunAngleTime(RISE_SET_ANGLE, dayPortions[4], jDate, lat, ccw = false)
        val maghrib = sunset
        val isha = method.ishaAngle?.let { sunAngleTime(it, dayPortions[6], jDate, lat, ccw = false) } ?: sunset
        return doubleArrayOf(fajr, sunrise, dhuhr, asr, sunset, maghrib, isha)
    }

    private const val RISE_SET_ANGLE = 0.833

    private fun midDay(time: Double, jDate: Double): Double {
        val eqt = sunPosition(jDate + time).second
        return fixHour(12.0 - eqt)
    }

    private fun sunAngleTime(angle: Double, time: Double, jDate: Double, lat: Double, ccw: Boolean): Double {
        val decl = sunPosition(jDate + time).first
        val noon = midDay(time, jDate)
        val t = 1.0 / 15.0 * dArcCos(
            (-dSin(angle) - dSin(decl) * dSin(lat)) / (dCos(decl) * dCos(lat))
        )
        return noon + if (ccw) -t else t
    }

    private fun asrTime(factor: Double, time: Double, jDate: Double, lat: Double): Double {
        val decl = sunPosition(jDate + time).first
        val angle = -dArcCot(factor + dTan(abs(lat - decl)))
        return sunAngleTime(angle, time, jDate, lat, ccw = false)
    }

    /** Returns (declination, equation of time). */
    private fun sunPosition(jd: Double): Pair<Double, Double> {
        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * dSin(g) + 0.020 * dSin(2 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = dArcTan2(dCos(e) * dSin(l), dCos(l)) / 15.0
        val eqt = q / 15.0 - fixHour(ra)
        val decl = dArcSin(dSin(e) * dSin(l))
        return decl to eqt
    }

    private fun julian(year: Int, month: Int, day: Int): Double {
        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2 - a + floor(a / 4.0)
        return floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5
    }

    private fun isRamadan(year: Int, month: Int, day: Int): Boolean =
        HijriCalendarMath.fromGregorian(year, month, day).month == 9

    private fun timeDiff(t1: Double, t2: Double) = fixHour(t2 - t1)
    private fun fixAngle(a: Double) = fix(a, 360.0)
    private fun fixHour(a: Double) = fix(a, 24.0)
    private fun fix(a: Double, b: Double): Double {
        val r = a - b * floor(a / b)
        return if (r < 0) r + b else r
    }

    private fun dtr(d: Double) = d * Math.PI / 180.0
    private fun rtd(r: Double) = r * 180.0 / Math.PI
    private fun dSin(d: Double) = sin(dtr(d))
    private fun dCos(d: Double) = cos(dtr(d))
    private fun dTan(d: Double) = tan(dtr(d))
    private fun dArcSin(x: Double) = rtd(asin(x))
    private fun dArcCos(x: Double) = rtd(acos(x))
    private fun dArcTan2(y: Double, x: Double) = rtd(atan2(y, x))
    private fun dArcCot(x: Double) = rtd(atan(1.0 / x))
}

data class HijriDate(val year: Int, val month: Int, val day: Int) {
    val monthNameArabic: String get() = HijriCalendarMath.MONTH_NAMES[(month - 1).coerceIn(0, 11)]
    fun formatArabic(): String =
        "${ArabicText.toArabicDigits(day.toString())} $monthNameArabic ${ArabicText.toArabicDigits(year.toString())} هـ"
}

/** Tabular (Kuwaiti) Hijri calendar: deterministic, offline, ±1 day vs. moon sighting. */
object HijriCalendarMath {
    val MONTH_NAMES = listOf(
        "محرم", "صفر", "ربيع الأول", "ربيع الآخر", "جمادى الأولى", "جمادى الآخرة",
        "رجب", "شعبان", "رمضان", "شوال", "ذو القعدة", "ذو الحجة"
    )

    fun fromGregorian(year: Int, month: Int, day: Int, dayAdjustment: Int = 0): HijriDate {
        var y = year
        var m = month
        if (m < 3) {
            y -= 1
            m += 12
        }
        var a = floor(y / 100.0)
        var b = 2 - a + floor(a / 4.0)
        if (y < 1583) b = 0.0
        if (y == 1582) {
            if (m > 10) b = -10.0
            if (m == 10) {
                b = 0.0
                if (day > 4) b = -10.0
            }
        }
        val jd = floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524 + dayAdjustment
        val iyear = 10631.0 / 30.0
        val epochAstro = 1948084.0
        val shift1 = 8.01 / 60.0
        var z = jd - epochAstro
        val cyc = floor(z / 10631.0)
        z -= 10631 * cyc
        val j = floor((z - shift1) / iyear)
        val iy = 30 * cyc + j
        z -= floor(j * iyear + shift1)
        var im = floor((z + 28.5001) / 29.5).toInt()
        if (im == 13) im = 12
        val id = (z - floor(29.5001 * im - 29)).toInt()
        return HijriDate(iy.toInt(), im, id)
    }
}
