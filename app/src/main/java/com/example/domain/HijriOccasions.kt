package com.example.domain

import java.util.Calendar
import java.util.TimeZone

/** Umm al-Qura Hijri date for a moment, with the user's ±days adjustment. */
object HijriUtil {
    fun hijriFor(millis: Long, tz: TimeZone, adjustment: Int = 0): HijriDate {
        val cal = Calendar.getInstance(tz)
        cal.timeInMillis = millis
        cal.add(Calendar.DAY_OF_YEAR, adjustment)
        return try {
            val icu = android.icu.util.Calendar.getInstance(android.icu.util.ULocale("ar@calendar=islamic-umalqura"))
            icu.timeZone = android.icu.util.TimeZone.getTimeZone(tz.id)
            icu.timeInMillis = cal.timeInMillis
            HijriDate(
                year = icu.get(android.icu.util.Calendar.YEAR),
                month = icu.get(android.icu.util.Calendar.MONTH) + 1,
                day = icu.get(android.icu.util.Calendar.DAY_OF_MONTH)
            )
        } catch (e: Throwable) {
            HijriCalendarMath.fromGregorian(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH))
        }
    }
}

data class Occasion(val month: Int, val day: Int, val name: String, val note: String, val fasting: Boolean = false)

data class UpcomingOccasion(val occasion: Occasion, val daysAway: Int, val millis: Long, val hijri: HijriDate)

object HijriOccasions {

    val all = listOf(
        Occasion(1, 1, "رأس السنة الهجرية", "بداية عام هجري جديد"),
        Occasion(1, 9, "تاسوعاء", "«لئن بقيت إلى قابل لأصومن التاسع» رواه مسلم", fasting = true),
        Occasion(1, 10, "يوم عاشوراء", "صيامه يكفّر السنة الماضية (رواه مسلم)", fasting = true),
        Occasion(3, 12, "ذكرى المولد النبوي", "على المشهور عند كثير من المؤرخين"),
        Occasion(7, 27, "ذكرى الإسراء والمعراج", "على المشهور، والتاريخ مختلف فيه"),
        Occasion(8, 15, "ليلة النصف من شعبان", "كان النبي ﷺ يكثر الصيام في شعبان"),
        Occasion(9, 1, "أول أيام رمضان", "«من صام رمضان إيماناً واحتساباً غُفر له ما تقدّم من ذنبه» متفق عليه", fasting = true),
        Occasion(9, 21, "بداية العشر الأواخر (الليالي الوترية)", "«تحرّوا ليلة القدر في الوتر من العشر الأواخر» رواه البخاري"),
        Occasion(9, 27, "ليلة السابع والعشرين", "من أرجى ليالي القدر: «اللهم إنك عفوّ تحب العفو فاعفُ عني»"),
        Occasion(10, 1, "عيد الفطر", "تقبّل الله منا ومنكم، ويحرم صيام يوم العيد"),
        Occasion(10, 2, "بداية صيام الست من شوال", "«كان كصيام الدهر» رواه مسلم", fasting = true),
        Occasion(12, 1, "العشر الأوائل من ذي الحجة", "«ما من أيام العمل الصالح فيها أحب إلى الله من هذه الأيام» رواه البخاري"),
        Occasion(12, 8, "يوم التروية", "بداية مناسك الحج"),
        Occasion(12, 9, "يوم عرفة", "صيامه يكفّر السنة الماضية والباقية (رواه مسلم)", fasting = true),
        Occasion(12, 10, "عيد الأضحى", "يوم النحر، تقبّل الله منا ومنكم"),
        Occasion(12, 11, "أيام التشريق", "«أيام أكل وشرب وذكر لله» رواه مسلم")
    )

    /** The next [count] occasions starting today (today included), scanning about one Hijri year ahead. */
    fun upcoming(now: Long, tz: TimeZone, adjustment: Int, count: Int = 6): List<UpcomingOccasion> {
        val out = mutableListOf<UpcomingOccasion>()
        val cal = Calendar.getInstance(tz).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        for (d in 0..360) {
            val h = HijriUtil.hijriFor(cal.timeInMillis, tz, adjustment)
            all.filter { it.month == h.month && it.day == h.day }.forEach { out += UpcomingOccasion(it, d, cal.timeInMillis, h) }
            if (out.size >= count) break
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return out
    }
}

object FastingCalendar {

    const val RAMADAN = 9

    /**
     * Why the given day is a recommended (sunnah) fast, or null. Ramadan and the forbidden days
     * (both Eids and the days of tashreeq) return null.
     */
    fun sunnahReason(dayOfWeek: Int, h: HijriDate): String? {
        if (h.month == RAMADAN) return null
        if (h.month == 10 && h.day == 1) return null
        if (h.month == 12 && h.day in 10..13) return null
        return when {
            h.month == 12 && h.day == 9 -> "صيام يوم عرفة: يكفّر السنة الماضية والباقية"
            h.month == 1 && h.day == 10 -> "صيام يوم عاشوراء: يكفّر السنة الماضية"
            h.month == 1 && h.day == 9 -> "صيام تاسوعاء مع عاشوراء"
            h.month == 10 && h.day in 2..7 -> "صيام الست من شوال: كصيام الدهر"
            h.day in 13..15 -> "صيام الأيام البيض (${ArabicText.toArabicDigits(h.day.toString())} ${h.monthNameArabic})"
            dayOfWeek == Calendar.MONDAY -> "صيام يوم الاثنين: «ذاك يوم وُلدت فيه» وتُعرض فيه الأعمال"
            dayOfWeek == Calendar.THURSDAY -> "صيام يوم الخميس: تُعرض فيه الأعمال على الله"
            h.month == 12 && h.day in 1..8 -> "صيام من العشر الأوائل من ذي الحجة"
            else -> null
        }
    }

    /** Daily Ramadan khatmah plan: page range for the given Ramadan day (1..30). */
    fun ramadanPages(day: Int, totalPages: Int = 604, days: Int = 30): IntRange {
        val d = day.coerceIn(1, days)
        val start = ((d - 1) * totalPages) / days + 1
        val end = (d * totalPages) / days
        return start..end
    }
}
