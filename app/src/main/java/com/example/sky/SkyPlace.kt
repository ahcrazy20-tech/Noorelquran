package com.example.sky

import android.content.Context
import com.example.data.prefs.NoorPreferences
import com.example.data.prefs.NoorSettings
import com.example.data.prefs.SavedPlace
import com.example.domain.DailyPrayerTimes
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import java.util.TimeZone

/** The city whose sky is shown; Makkah until the user picks one. */
object SkyPlace {
    private val MAKKAH = SavedPlace(SkyMath.KAABA_LAT, SkyMath.KAABA_LNG, "مكة المكرمة", "SA", "Asia/Riyadh")

    fun of(settings: NoorSettings): SavedPlace = settings.place ?: MAKKAH
    fun of(context: Context): SavedPlace = of(NoorPreferences.get(context).current)

    fun now(context: Context, at: Long = System.currentTimeMillis()): SkyNow = of(context).let { SkyMath.at(at, it.latitude, it.longitude) }

    fun times(settings: NoorSettings, at: Long): DailyPrayerTimes = of(settings).let {
        PrayerTimesCalculator.calculateFor(it.latitude, it.longitude, at, TimeZone.getTimeZone(it.timeZoneId), settings.effectiveMethod, settings.asrSchool)
    }

    /** The next of the five prayers after [at], with its time. */
    fun nextPrayer(settings: NoorSettings, at: Long): Pair<Prayer, Long> {
        for (day in 0..1) {
            val t = times(settings, at + day * SkyMath.DAY)
            Prayer.entries.firstOrNull { it.isObligatory && t.epochMillis(it) > at }?.let { return it to t.epochMillis(it) }
        }
        return Prayer.FAJR to at + SkyMath.DAY
    }

    /** What the sky is doing at [at], in the words of the prayer times. */
    fun moment(settings: NoorSettings, at: Long): String {
        val t = times(settings, at)
        fun p(x: Prayer) = t.epochMillis(x)
        return when {
            at < p(Prayer.FAJR) -> "ليل"
            at < p(Prayer.SUNRISE) -> "وقت الفجر"
            at < p(Prayer.SUNRISE) + 15 * SkyMath.MINUTE -> "الشروق"
            at < p(Prayer.DHUHR) - 10 * SkyMath.MINUTE -> "الضحى"
            at < p(Prayer.DHUHR) -> "قبيل الزوال"
            at < p(Prayer.ASR) -> "وقت الظهر"
            at < p(Prayer.MAGHRIB) -> "وقت العصر"
            at < p(Prayer.ISHA) -> "وقت المغرب"
            else -> "وقت العشاء"
        }
    }
}
