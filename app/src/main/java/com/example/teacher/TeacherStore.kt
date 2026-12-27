package com.example.teacher

import android.content.Context
import com.example.daily.HifzDay
import com.example.daily.HifzPlanStore
import com.example.data.hifz.HifzStore
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.KhatmahStore
import com.example.data.khatmah.epochDayOf
import com.example.data.prefs.NoorPreferences
import com.example.data.stats.ReadingStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Calendar

data class TeacherState(
    val on: Boolean = false,
    val minutes: Int = 20,
    val remind: Boolean = true,
    /** The day on which the user asked for their own plan, unchanged. */
    val asPlanned: Long = -1L
)

/** The teacher's notebook: how the days went, how pages were remembered, and when the user usually starts. */
class TeacherStore private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        TeacherState(prefs.getBoolean("on", false), prefs.getInt("minutes", 20), prefs.getBoolean("remind", true), prefs.getLong("as_planned", -1L))
    )
    val state: StateFlow<TeacherState> = _state.asStateFlow()

    private fun rows(key: String): List<List<Long>> =
        prefs.getString(key, "").orEmpty().split(';').mapNotNull { r -> r.split(',').mapNotNull { it.toLongOrNull() }.takeIf { it.isNotEmpty() } }

    private fun put(key: String, rows: List<List<Long>>) = prefs.edit().putString(key, rows.joinToString(";") { it.joinToString(",") }).apply()

    val days: List<DayRecord> get() = rows("days").filter { it.size == 3 }.map { DayRecord(it[0], it[1].toInt(), it[2].toInt()) }
    val grades: List<GradeRecord> get() = rows("grades").filter { it.size == 3 }.map { GradeRecord(it[0], it[1].toInt(), it[2].toInt()) }
    /** The day and the minute of the day of each day's first page. */
    private val starts: List<List<Long>> get() = rows("starts").filter { it.size == 2 }
    val usualStart: Int? get() = Teacher.usualStart(starts.map { it[1].toInt() })

    fun update(change: (TeacherState) -> TeacherState) {
        val s = change(_state.value)
        _state.value = s
        prefs.edit().putBoolean("on", s.on).putInt("minutes", s.minutes).putBoolean("remind", s.remind).putLong("as_planned", s.asPlanned).apply()
        HifzPlanStore.get(context).updateSettings { it }
    }

    /** Written also while the teacher is off, so that it knows the user when it is turned on. */
    fun closeDay(d: HifzDay) {
        if (d.tasks.isEmpty()) return
        put("days", (rows("days").filter { it.first() != d.epochDay } + listOf(listOf(d.epochDay, d.tasks.size.toLong(), d.done.toLong()))).takeLast(60))
    }

    fun graded(page: Int, grade: Int, now: Long) = put("grades", (rows("grades") + listOf(listOf(epochDayOf(now), page.toLong(), grade.toLong()))).takeLast(200))

    fun active(now: Long = System.currentTimeMillis()) {
        val day = epochDayOf(now)
        val all = starts
        if (all.lastOrNull()?.first() == day) return
        val c = Calendar.getInstance().apply { timeInMillis = now }
        put("starts", (all + listOf(listOf(day, c.get(Calendar.HOUR_OF_DAY) * 60L + c.get(Calendar.MINUTE)))).takeLast(30))
    }

    fun activeOn(day: Long): Boolean = starts.any { it.first() == day }

    fun progress(now: Long): Progress {
        val today = epochDayOf(now)
        // Users who read before the teacher came are known from their reading.
        val pages = ReadingStats.get(context).snapshot.value.last84Days.dropLast(1).indexOfLast { it.pages > 0 }
        val read = if (pages < 0) null else today - 83 + pages
        return Progress(today, days, grades, listOfNotNull(read, starts.map { it.first() }.filter { it < today }.maxOrNull()).maxOrNull())
    }

    /** Today's amount for the hifz plan, or null when the plan is to be left as it is. */
    fun dose(planHalves: Int, now: Long = System.currentTimeMillis()): Dose? {
        val s = _state.value
        return if (!s.on || s.asPlanned == epochDayOf(now)) null else Teacher.dose(planHalves, s.minutes, progress(now))
    }

    fun khatmah(): Khatmah? = KhatmahStore.get(context).all.value.filter { !it.isFinished && it.kind != KhatmahKind.HIFZ }.maxByOrNull { it.resumeAt }

    fun lesson(now: Long = System.currentTimeMillis()): Lesson {
        val today = epochDayOf(now)
        val cards = HifzStore.get(context).state.value.cards
        val day = HifzPlanStore.get(context).state.value.let { if (it.settings.active) it.today?.takeIf { d -> d.epochDay == today } else null }
        // A page of hifz is not a page of the daily reading.
        val hifzPages = day?.tasks.orEmpty().count { it.done }
        val read = (ReadingStats.get(context).snapshot.value.today.pages - hifzPages).coerceAtLeast(0)
        return Teacher.lesson(day, khatmah(), today, NoorPreferences.get(context).current.lastPage, read, _state.value.minutes) { cards[it]?.recall(now) }
    }

    /** The lesson in one sentence, for the reminder, the widget of the day and the assistant. */
    fun summary(now: Long = System.currentTimeMillis()): String {
        val left = lesson(now).left
        if (left.isEmpty()) return "خلّصت درس النهارده، ما شاء الله."
        val parts = listOfNotNull(
            left.count { it.kind == StepKind.REVIEW }.takeIf { it > 0 }?.let { "مراجعة ${Teacher.pages(it)}" },
            left.filter { it.kind == StepKind.NEW }.sumOf { if (it.half == 0) 2 else 1 }.takeIf { it > 0 }?.let { "حفظ " + halves(it) },
            left.firstOrNull { it.kind == StepKind.READ }?.let { "قراءة ${Teacher.pages(it.pages)}" }
        )
        return "${parts.joinToString("، و")}. حوالي ${Teacher.minutes(left.sumOf { it.minutes })}."
    }

    companion object {
        const val PREFS = "noor_teacher"
        fun halves(n: Int): String = when {
            n == 1 -> "نص صفحة"
            n % 2 == 0 -> Teacher.pages(n / 2)
            else -> "${Teacher.pages(n / 2)} ونص"
        }
        @Volatile private var instance: TeacherStore? = null
        fun get(context: Context): TeacherStore = instance ?: synchronized(this) {
            instance ?: TeacherStore(context.applicationContext).also { instance = it }
        }
    }
}
