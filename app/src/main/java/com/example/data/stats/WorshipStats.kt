package com.example.data.stats

import com.example.daily.HifzPlanState
import com.example.daily.SalahState
import com.example.daily.SalahStatus
import com.example.domain.Prayer
import com.example.ramadan.FastKind
import com.example.ramadan.FastState

/** Worship beyond reading, counted from the user's own logs. */
data class WorshipStats(
    /** Share of the logged prayers that were prayed in the last 30 days, 0..1. */
    val salahRate: Float,
    /** Share of the prayed ones that were in congregation. */
    val jamaahRate: Float,
    val salahStreak: Int,
    /** Prayers prayed on each of the last 28 days, oldest first; null where nothing was logged. */
    val salahDays: List<Int?>,
    val fasts30: Int,
    val fastsAll: Int,
    val qiyam30: Int,
    val qiyamStreak: Int,
    val qiyamAyat30: Int,
    val hifzStreak: Int,
    val hifzDays30: Int,
    val badges: List<Badge>
) {
    companion object {
        private val FASTED = setOf(FastKind.RAMADAN, FastKind.SUNNAH, FastKind.QADA)

        /** [night] is the running night of qiyam, which starts the evening before its fajr. */
        fun of(salah: SalahState, fasts: FastState, nights: Map<Long, Int>, qiyamStreak: Int, hifz: HifzPlanState, today: Long, night: Long): WorshipStats {
            val month = today - 29..today
            val prayed = month.flatMap { d -> Prayer.entries.filter { it.isObligatory }.map { p -> salah.day(d).of(p) } }.filter { it.prayed }
            val salahStreak = salah.streak(today)
            val fasted = fasts.days.filterValues { it in FASTED }.keys
            val qiyam = nights.filter { it.value > 0 }
            val recentNights = qiyam.filterKeys { it in night - 29..night }
            val hifzStreak = hifz.streak(today)
            fun badge(id: String, title: String, description: String, emoji: String, progress: Float) = Badge(id, title, description, emoji, progress >= 1f, progress.coerceIn(0f, 1f))
            return WorshipStats(
                salahRate = salah.rate(today, 30),
                jamaahRate = if (prayed.isEmpty()) 0f else prayed.count { it == SalahStatus.JAMAAH } / prayed.size.toFloat(),
                salahStreak = salahStreak,
                salahDays = (today - 27..today).map { d -> salah.day(d).let { day -> if (day.statuses.values.all { it == SalahStatus.NONE }) null else day.prayedCount + day.excusedCount } },
                fasts30 = fasted.count { it in month },
                fastsAll = fasted.size,
                qiyam30 = recentNights.size,
                qiyamStreak = qiyamStreak,
                qiyamAyat30 = recentNights.values.sum(),
                hifzStreak = hifzStreak,
                hifzDays30 = hifz.completedDays.count { it in month },
                badges = listOf(
                    badge("salah7", "محافظ على الصلاة", "٧ أيام ورا بعض بالخمس صلوات", "🕌", salahStreak / 7f),
                    badge("salah40", "أربعين يوم", "٤٠ يوم ورا بعض بالخمس صلوات", "🌟", salahStreak / 40f),
                    badge("fast6", "صائم", "صُم ٦ أيام", "🌙", fasted.size / 6f),
                    badge("qiyam10", "من أهل القيام", "قُم ١٠ ليالي", "🌌", qiyam.size / 10f),
                    badge("hifz7", "حافظ مجتهد", "٧ أيام كمّلت فيها خطة الحفظ", "🎯", hifz.completedDays.size / 7f)
                )
            )
        }
    }
}
