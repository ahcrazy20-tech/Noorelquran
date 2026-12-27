package com.example.daily

import android.content.Context
import com.example.data.hifz.HifzState
import com.example.data.hifz.HifzStore
import com.example.data.hifz.ReviewGrade
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.KhatmahStore
import com.example.data.khatmah.epochDayOf
import com.example.data.stats.ReadingStats
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import kotlin.math.ceil

/** The order in which new pages are memorised. */
enum class HifzOrder(val arabicName: String) {
    FROM_AMMA("من جزء عمّ لفوق"),
    FROM_BAQARAH("من أول المصحف")
}

/** The three parts of a day of hifz, as taught in the halaqat. */
enum class HifzPart(val arabicName: String, val hint: String) {
    NEW("الجديد", "احفظ النهارده"),
    NEAR("المراجعة القريبة", "اللي حفظته الأيام اللي فاتت"),
    FAR("المراجعة البعيدة", "باقي محفوظك بالدور")
}

data class HifzPlanSettings(
    val active: Boolean = false,
    /** New memorisation per day, in half pages (1 = half a page). */
    val halvesPerDay: Int = 1,
    val order: HifzOrder = HifzOrder.FROM_AMMA,
    /** Pages memorised in the last [nearDays] days are reviewed every day. */
    val nearDays: Int = 7,
    /** All the older pages come round once every [farCycleDays] days. */
    val farCycleDays: Int = 14,
    /** Calendar.DAY_OF_WEEK values with no new memorisation (review only). */
    val restDays: Set<Int> = setOf(Calendar.FRIDAY)
)

/** One line of today's plan. [half]: 0 = the whole page, 1 = first half, 2 = second half. */
data class HifzTask(val part: HifzPart, val page: Int, val half: Int = 0, val done: Boolean = false)

data class HifzDay(val epochDay: Long, val tasks: List<HifzTask>) {
    fun of(part: HifzPart): List<HifzTask> = tasks.filter { it.part == part }
    val done: Int get() = tasks.count { it.done }
    val complete: Boolean get() = tasks.isNotEmpty() && tasks.all { it.done }
}

data class HifzPlanState(
    val settings: HifzPlanSettings = HifzPlanSettings(),
    val today: HifzDay? = null,
    /** The page whose first half is already memorised (0 = none). */
    val halfPage: Int = 0,
    /** Days on which the whole plan was finished. */
    val completedDays: Set<Long> = emptySet()
) {
    fun streak(day: Long): Int {
        var d = if (day in completedDays) day else day - 1
        var n = 0
        while (d in completedDays) { n++; d-- }
        return n
    }
}

/** The planning rules, without Android, so they can be tested. */
object HifzPlanner {
    private const val LAST_PAGE = 604

    /** All pages in the order they are memorised. */
    fun orderedPages(order: HifzOrder): List<Int> = when (order) {
        HifzOrder.FROM_BAQARAH -> (1..LAST_PAGE).toList()
        HifzOrder.FROM_AMMA -> (30 downTo 1).flatMap { juz ->
            val starts = ReadingStats.JUZ_START_PAGES
            val end = if (juz == 30) LAST_PAGE else starts[juz] - 1
            (starts[juz - 1]..end).toList()
        }
    }

    /**
     * The new part: the next pages of the order that are not memorised yet, in half-page steps.
     * [halfPage] is the page whose first half is already done.
     */
    fun newTasks(settings: HifzPlanSettings, memorized: Set<Int>, halfPage: Int): List<HifzTask> {
        var halves = settings.halvesPerDay
        val out = ArrayList<HifzTask>()
        for (page in orderedPages(settings.order)) {
            if (halves <= 0) break
            if (page in memorized) continue
            when {
                page == halfPage -> { out += HifzTask(HifzPart.NEW, page, 2); halves-- }
                halves >= 2 -> { out += HifzTask(HifzPart.NEW, page, 0); halves -= 2 }
                else -> { out += HifzTask(HifzPart.NEW, page, 1); halves-- }
            }
        }
        return out
    }

    fun buildDay(
        day: Long, dayOfWeek: Int, settings: HifzPlanSettings, hifz: HifzState,
        learnedOn: Map<Int, Long>, halfPage: Int, now: Long, dose: com.example.teacher.Dose? = null
    ): HifzDay {
        val memorized = hifz.cards.keys
        val near = memorized.filter { p -> learnedOn[p]?.let { day - it in 0..settings.nearDays.toLong() } == true }.sorted()
        // The far part: pages whose memory is due come first, then the ones left longest without a review.
        val rest = hifz.cards.values.filter { it.page !in near }
        val perDay = ceil(rest.size / settings.farCycleDays.coerceAtLeast(1).toDouble()).toInt()
        val far = rest.sortedWith(compareByDescending<com.example.data.hifz.HifzCard> { it.dueAt <= now }.thenBy { it.lastReviewed }.thenBy { it.page })
            .take(perDay).map { it.page }.sorted()
        val today = if (dose == null) settings else settings.copy(halvesPerDay = dose.newHalves)
        val new = if (dayOfWeek in settings.restDays) emptyList() else newTasks(today, memorized, halfPage)
        val reviews = near.map { HifzTask(HifzPart.NEAR, it) } + far.map { HifzTask(HifzPart.FAR, it) }
        // The teacher may ask for fewer pages: the ones closest to being forgotten stay.
        val kept = if (dose == null) reviews else reviews.sortedBy { hifz.cards[it.page]?.recall(now) ?: 0.0 }.take(dose.reviews).let { k -> reviews.filter { it in k } }
        return HifzDay(day, new + kept)
    }

    /** Days until the whole mushaf is memorised at this pace, rest days included. */
    fun daysToFinish(settings: HifzPlanSettings, memorizedPages: Int, halfDone: Boolean): Int {
        val halves = (LAST_PAGE - memorizedPages) * 2 - if (halfDone) 1 else 0
        if (halves <= 0) return 0
        val active = (7 - settings.restDays.size).coerceAtLeast(1)
        return ceil(ceil(halves / settings.halvesPerDay.coerceAtLeast(1).toDouble()) * 7 / active).toInt()
    }
}

/** Keeps the plan, freezes each day's tasks when the day starts, and feeds the results to the FSRS cards. */
class HifzPlanStore private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private var learnedOn: Map<Int, Long> = emptyMap()
    private val _state = MutableStateFlow(load())
    val state: StateFlow<HifzPlanState> = _state.asStateFlow()

    fun updateSettings(transform: (HifzPlanSettings) -> HifzPlanSettings) {
        save(_state.value.copy(settings = transform(_state.value.settings)))
        rebuild(keepDone = true)
    }

    /** Makes sure the tasks shown are today's. */
    fun refresh(now: Long = System.currentTimeMillis()) {
        if (_state.value.settings.active && _state.value.today?.epochDay != epochDayOf(now)) rebuild(keepDone = false, now)
    }

    private fun rebuild(keepDone: Boolean, now: Long = System.currentTimeMillis()) {
        val s = _state.value
        if (!s.settings.active) { save(s.copy(today = null)); return }
        val day = epochDayOf(now)
        val dow = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_WEEK)
        val teacher = com.example.teacher.TeacherStore.get(context)
        s.today?.takeIf { it.epochDay < day }?.let(teacher::closeDay)
        val dose = teacher.dose(s.settings.halvesPerDay, now)
        val fresh = HifzPlanner.buildDay(day, dow, s.settings, HifzStore.get(context).state.value, learnedOn, s.halfPage, now, dose)
        val finished = if (keepDone && s.today?.epochDay == day) s.today.tasks.filter { it.done } else emptyList()
        // New work already finished today counts against today's amount.
        val halvesDone = finished.filter { it.part == HifzPart.NEW }.sumOf { if (it.half == 0) 2 else 1 }
        var left = ((dose?.newHalves ?: s.settings.halvesPerDay) - halvesDone).coerceAtLeast(0)
        val new = fresh.of(HifzPart.NEW).filter { t ->
            val cost = if (t.half == 0) 2 else 1
            (left > 0).also { if (it) left -= cost }
        }
        val donePages = finished.map { it.page }.toSet()
        val reviews = fresh.tasks.filter { it.part != HifzPart.NEW && it.page !in donePages }
            .let { r -> if (dose == null) r else r.take((dose.reviews - finished.count { it.part != HifzPart.NEW }).coerceAtLeast(0)) }
        save(s.copy(today = HifzDay(day, finished + new + reviews)))
    }

    /** Finishes a task: new pages enter the review schedule, reviews are graded in FSRS. */
    fun complete(task: HifzTask, grade: ReviewGrade = ReviewGrade.GOOD, now: Long = System.currentTimeMillis()) {
        val s = _state.value
        val today = s.today ?: return
        val i = today.tasks.indexOfFirst { it.part == task.part && it.page == task.page && it.half == task.half && !it.done }
        if (i < 0) return
        val hifz = HifzStore.get(context)
        var halfPage = s.halfPage
        if (task.part == HifzPart.NEW) {
            if (task.half == 1) halfPage = task.page
            else {
                if (halfPage == task.page) halfPage = 0
                hifz.addPages(listOf(task.page))
                hifz.review(task.page, grade, now, learned = true)
                learnedOn = learnedOn + (task.page to today.epochDay)
                KhatmahStore.get(context).record(KhatmahKind.HIFZ, task.page, now)
            }
        } else {
            hifz.review(task.page, grade, now)
        }
        ReadingStats.get(context).recordPage(task.page)
        val tasks = today.tasks.toMutableList().also { it[i] = it[i].copy(done = true) }
        val day = today.copy(tasks = tasks)
        save(s.copy(today = day, halfPage = halfPage, completedDays = if (day.complete) s.completedDays + day.epochDay else s.completedDays))
    }

    /** Pages already reviewed today elsewhere (the word-by-word review) count as done in the plan. */
    fun syncReviews(now: Long = System.currentTimeMillis()) {
        val s = _state.value
        val today = s.today ?: return
        if (today.epochDay != epochDayOf(now)) return
        val cards = HifzStore.get(context).state.value.cards
        val tasks = today.tasks.map { t ->
            val last = cards[t.page]?.lastReviewed ?: 0L
            if (!t.done && t.part != HifzPart.NEW && last > 0L && epochDayOf(last) == today.epochDay) t.copy(done = true) else t
        }
        if (tasks == today.tasks) return
        val day = today.copy(tasks = tasks)
        save(s.copy(today = day, completedDays = if (day.complete) s.completedDays + day.epochDay else s.completedDays))
    }

    private fun save(s: HifzPlanState) {
        _state.value = s
        val c = s.settings
        prefs.edit()
            .putBoolean("active", c.active).putInt("halves", c.halvesPerDay).putString("order", c.order.name)
            .putInt("near", c.nearDays).putInt("far", c.farCycleDays)
            .putString("rest", c.restDays.joinToString(","))
            .putInt("half_page", s.halfPage)
            .putString("done_days", s.completedDays.sorted().takeLast(400).joinToString(","))
            .putString("learned", JSONObject().apply { learnedOn.forEach { (p, d) -> put(p.toString(), d) } }.toString())
            .putString("today", s.today?.let { d ->
                JSONObject().put("d", d.epochDay).put("t", JSONArray().apply {
                    d.tasks.forEach { put(JSONObject().put("k", it.part.name).put("p", it.page).put("h", it.half).put("x", it.done)) }
                }).toString()
            })
            .apply()
    }

    private fun load(): HifzPlanState {
        val d = HifzPlanSettings()
        learnedOn = runCatching {
            val o = JSONObject(prefs.getString("learned", "{}") ?: "{}")
            o.keys().asSequence().associate { it.toInt() to o.getLong(it) }
        }.getOrDefault(emptyMap())
        val today = prefs.getString("today", null)?.let { raw ->
            runCatching {
                val o = JSONObject(raw)
                val t = o.getJSONArray("t")
                HifzDay(o.getLong("d"), (0 until t.length()).map { i ->
                    val x = t.getJSONObject(i)
                    HifzTask(HifzPart.valueOf(x.getString("k")), x.getInt("p"), x.optInt("h"), x.optBoolean("x"))
                })
            }.getOrNull()
        }
        return HifzPlanState(
            settings = HifzPlanSettings(
                active = prefs.getBoolean("active", false),
                halvesPerDay = prefs.getInt("halves", d.halvesPerDay).coerceIn(1, 10),
                order = HifzOrder.entries.firstOrNull { it.name == prefs.getString("order", null) } ?: d.order,
                nearDays = prefs.getInt("near", d.nearDays), farCycleDays = prefs.getInt("far", d.farCycleDays),
                restDays = prefs.getString("rest", null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.toSet() ?: d.restDays
            ),
            today = today,
            halfPage = prefs.getInt("half_page", 0),
            completedDays = prefs.getString("done_days", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }.toSet()
        )
    }

    companion object {
        const val PREFS = "noor_hifz_plan"
        @Volatile private var instance: HifzPlanStore? = null
        fun get(context: Context): HifzPlanStore = instance ?: synchronized(this) {
            instance ?: HifzPlanStore(context.applicationContext).also { instance = it }
        }
    }
}
