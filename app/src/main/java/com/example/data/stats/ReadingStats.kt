package com.example.data.stats

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar
import java.util.Locale

data class DayActivity(val dayKey: String, val pages: Int, val recitations: Int, val dhikr: Int) {
    val score: Int get() = pages * 3 + recitations * 2 + (dhikr / 33)
    val active: Boolean get() = pages > 0 || recitations > 0 || dhikr > 0
}

data class Badge(val id: String, val title: String, val description: String, val emoji: String, val earned: Boolean, val progress: Float)

data class StatsSnapshot(
    val today: DayActivity,
    val streak: Int,
    val bestStreak: Int,
    val last84Days: List<DayActivity>,
    val pagesEverRead: Int,
    val juzCompleted: List<Int>,
    val weekPages: Int,
    val weekRecitations: Int,
    val weekDhikr: Int,
    val badges: List<Badge>
)

/** Tracks reading activity locally: daily pages, recitations and dhikr, streaks and achievements. */
class ReadingStats private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("noor_stats", Context.MODE_PRIVATE)
    private val counters = context.getSharedPreferences("noor_settings", Context.MODE_PRIVATE)
    private val _snapshot = MutableStateFlow(compute())
    val snapshot: StateFlow<StatsSnapshot> = _snapshot.asStateFlow()

    fun recordPage(page: Int) {
        if (page !in 1..604 || com.example.check.PhoneCheck.running) return
        com.example.teacher.TeacherStore.get(context).active()
        val key = "pages|${dayKey(0)}"
        val set = prefs.getStringSet(key, emptySet()).orEmpty()
        val p = page.toString()
        val everKey = "ever"
        val ever = prefs.getString(everKey, null)?.toCharArray() ?: CharArray(604) { '0' }
        val newEver = ever[page - 1] == '0'
        if (p in set && !newEver) return
        ever[page - 1] = '1'
        prefs.edit().putStringSet(key, set + p).putString(everKey, String(ever)).apply()
        refresh()
    }

    fun recordRecitation() {
        val key = "rec|${dayKey(0)}"
        prefs.edit().putInt(key, prefs.getInt(key, 0) + 1).apply()
        refresh()
    }

    /** The pages opened on each day (epoch day), and every page ever opened. */
    fun pageDays(): Map<Long, Set<Int>> = prefs.all.entries.mapNotNull { (k, v) ->
        val day = k.takeIf { it.startsWith("pages|") }?.let { epochDay(it.removePrefix("pages|")) } ?: return@mapNotNull null
        day to (v as? Set<*>).orEmpty().mapNotNull { it.toString().toIntOrNull() }.toSet()
    }.toMap()

    fun everOpened(): Set<Int> = prefs.getString("ever", null).orEmpty().mapIndexedNotNull { i, c -> if (c == '1') i + 1 else null }.toSet()

    fun refresh() {
        _snapshot.value = compute()
    }

    private fun dhikrFor(day: String): Int {
        var total = 0
        counters.all.forEach { (k, v) -> if (k.startsWith("cnt|$day|") && v is Int) total += v }
        return total
    }

    private fun activity(offset: Int): DayActivity {
        val d = dayKey(offset)
        return DayActivity(
            dayKey = d,
            pages = prefs.getStringSet("pages|$d", emptySet()).orEmpty().size,
            recitations = prefs.getInt("rec|$d", 0),
            dhikr = dhikrFor(d)
        )
    }

    private fun compute(): StatsSnapshot {
        val days = (83 downTo 0).map { activity(-it) }
        val today = days.last()
        // Streak counts today if active, otherwise from yesterday (the day isn't over yet).
        var streak = 0
        var i = if (today.active) days.lastIndex else days.lastIndex - 1
        while (i >= 0 && days[i].active) { streak++; i-- }
        var best = prefs.getInt("best_streak", 0)
        if (streak > best) { best = streak; prefs.edit().putInt("best_streak", best).apply() }
        val ever = prefs.getString("ever", null) ?: ""
        val pagesEver = ever.count { it == '1' }
        val juz = JUZ_START_PAGES.indices.filter { j ->
            val start = JUZ_START_PAGES[j]
            val end = if (j == 29) 604 else JUZ_START_PAGES[j + 1] - 1
            ever.length >= end && (start..end).all { ever[it - 1] == '1' }
        }.map { it + 1 }
        val week = days.takeLast(7)
        val maxDhikrDay = days.maxOfOrNull { it.dhikr } ?: 0
        val totalRecitations = days.sumOf { it.recitations }
        val badges = listOf(
            badge("first_page", "أول صفحة", "اقرأ أول صفحة في التطبيق", "📖", pagesEver.toFloat() / 1),
            badge("streak7", "أسبوع متواصل", "٧ أيام متتالية مع القرآن", "🔥", best / 7f),
            badge("streak30", "شهر من النور", "٣٠ يوماً متتالية", "🌙", best / 30f),
            badge("juz1", "أول جزء", "أتمم قراءة جزء كامل", "⭐", juz.size / 1f),
            badge("juz10", "عشرة أجزاء", "أتمم قراءة ١٠ أجزاء", "🏅", juz.size / 10f),
            badge("khatmah", "ختمة كاملة", "اقرأ صفحات المصحف الـ٦٠٤ كلها", "👑", pagesEver / 604f),
            badge("recite50", "صوت الترتيل", "٥٠ تسميعاً صوتياً", "🎙️", totalRecitations / 50f),
            badge("dhikr1000", "ذاكر لله", "١٠٠٠ ذكر في يوم واحد", "📿", maxDhikrDay / 1000f)
        )
        return StatsSnapshot(
            today = today,
            streak = streak,
            bestStreak = best,
            last84Days = days,
            pagesEverRead = pagesEver,
            juzCompleted = juz,
            weekPages = week.sumOf { it.pages },
            weekRecitations = week.sumOf { it.recitations },
            weekDhikr = week.sumOf { it.dhikr },
            badges = badges
        )
    }

    private fun badge(id: String, title: String, desc: String, emoji: String, progress: Float) =
        Badge(id, title, desc, emoji, progress >= 1f, progress.coerceIn(0f, 1f))

    companion object {
        /** First page of each juz in the Madani mushaf. */
        val JUZ_START_PAGES = listOf(
            1, 22, 42, 62, 82, 102, 121, 142, 162, 182, 201, 222, 242, 262, 282,
            302, 322, 342, 362, 382, 402, 422, 442, 462, 482, 502, 522, 542, 562, 582
        )

        fun dayKey(offsetDays: Int): String {
            val c = Calendar.getInstance()
            c.add(Calendar.DAY_OF_YEAR, offsetDays)
            return "%04d%02d%02d".format(Locale.US, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
        }

        /** The epoch day of a [dayKey]. */
        internal fun epochDay(key: String): Long? {
            if (key.length != 8 || key.any { it !in '0'..'9' }) return null
            val c = java.util.GregorianCalendar(java.util.TimeZone.getTimeZone("UTC"), Locale.US)
            c.clear()
            c.set(key.substring(0, 4).toInt(), key.substring(4, 6).toInt() - 1, key.substring(6).toInt())
            return c.timeInMillis / 86_400_000L
        }

        @Volatile private var instance: ReadingStats? = null
        fun get(context: Context): ReadingStats = instance ?: synchronized(this) {
            instance ?: ReadingStats(context.applicationContext).also { instance = it }
        }
    }
}
