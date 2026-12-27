package com.example.teacher

import com.example.daily.HifzDay
import com.example.daily.HifzPart
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.MUSHAF_PAGES
import com.example.domain.ArabicText
import kotlin.math.ceil
import kotlin.math.roundToInt

/** What was asked for on one day of hifz, and what was finished. */
data class DayRecord(val day: Long, val planned: Int, val done: Int) {
    val full: Boolean get() = planned > 0 && done >= planned
}

/** How a page was remembered: [grade] is 1 forgot, 2 hard, 3 good, 4 easy. */
data class GradeRecord(val day: Long, val page: Int, val grade: Int)

/** What the teacher sees in the user's own logs. All of it stays on the phone. */
data class Progress(
    val today: Long,
    val days: List<DayRecord>,
    val grades: List<GradeRecord>,
    /** The last day on which anything was read or memorised, today not counted; null for a new user. */
    val lastActive: Long?
)

enum class Pace { START, RETURN, FIRM, LIGHT, STEADY, MORE }

/** How much hifz today gets. The user's own plan stays as they set it; only the day changes. */
data class Dose(
    val pace: Pace,
    /** New memorisation today, in half pages. */
    val newHalves: Int,
    /** At most this many pages of review, the weakest first. */
    val reviews: Int,
    /** What was noticed, in words the user can check against their own days. */
    val why: String
)

enum class StepKind { REVIEW, NEW, READ }

data class Step(val kind: StepKind, val page: Int, val half: Int, val pages: Int, val minutes: Int, val why: String, val done: Boolean)

data class Lesson(val steps: List<Step>) {
    val left: List<Step> get() = steps.filter { !it.done }
    val minutesLeft: Int get() = left.sumOf { it.minutes }
    val finished: Boolean get() = steps.isNotEmpty() && steps.all { it.done }
}

/** The rules of the personal teacher, without Android, so that each can be tested. */
object Teacher {
    const val NEW_HALF_MINUTES = 10
    const val REVIEW_MINUTES = 3
    const val READ_MINUTES = 2
    val MINUTES = listOf(10, 20, 30, 45, 60)

    fun dose(planHalves: Int, minutes: Int, p: Progress): Dose {
        val away = p.lastActive?.let { (p.today - it).toInt() } ?: 0
        val recent = p.days.filter { it.day < p.today && it.day >= p.today - 7 && it.planned > 0 }.sortedBy { it.day }
        // Every page counts once, by its last answer.
        val graded = p.grades.filter { it.day in p.today - 7..p.today - 1 }.associateBy { it.page }.values
        val forgotten = graded.count { it.grade == 1 }
        val weak = graded.sumOf { if (it.grade == 1) 1.0 else if (it.grade == 2) 0.5 else 0.0 }
        val last = recent.takeLast(3)
        val rate = if (last.size < 3) 1.0 else last.sumOf { it.done }.toDouble() / last.sumOf { it.planned }
        // Review comes before new pages, and never takes the whole time unless there is nothing new.
        fun reviewsWith(halves: Int) = ((minutes - halves * NEW_HALF_MINUTES) / REVIEW_MINUTES).coerceAtLeast(2)
        val fits = planHalves.coerceAtMost((minutes * 2 / 3 / NEW_HALF_MINUTES).coerceAtLeast(1))
        return when {
            p.lastActive == null -> Dose(Pace.START, fits, reviewsWith(fits), "أول يوم لينا سوا. هبدأ معاك على قد وقتك، وكل يوم هعدّل على حسب اللي عملته.")
            away >= 3 -> Dose(Pace.RETURN, 0, reviewsWith(0).coerceAtMost(3), "آخر مرة كانت من ${days(away)}. النهارده مراجعة خفيفة بس، من غير جديد، ونرجع بالراحة.")
            graded.size >= 4 && weak / graded.size >= 0.4 -> Dose(
                Pace.FIRM, 0, reviewsWith(0),
                (if (forgotten > 0) "نسيت ${pages(forgotten)} من آخر ${pages(graded.size)} راجعتها" else "أغلب آخر ${pages(graded.size)} راجعتها كانت صعبة") + ". نثبّت القديم النهارده قبل ما نزوّد."
            )
            rate < 0.5 -> {
                val halves = if (planHalves > 1) (planHalves / 2).coerceAtMost(fits) else if (last.last().done == 0) 0 else 1
                val usual = ceil(last.sumOf { it.done } / 3.0).toInt()
                Dose(Pace.LIGHT, halves, (usual - halves).coerceIn(2, reviewsWith(halves).coerceAtLeast(2)), "خلّصت ${ar((rate * 100).roundToInt())}٪ بس من آخر ٣ أيام. خففت عليك عشان تكمّل، والقليل الدايم أحسن.")
            }
            recent.takeLast(6).let { it.size == 6 && it.all(DayRecord::full) } && (graded.isEmpty() || weak / graded.size < 0.2) && planHalves < 10 && (planHalves + 1) * NEW_HALF_MINUTES <= minutes ->
                Dose(Pace.MORE, planHalves + 1, reviewsWith(planHalves + 1), "كمّلت ٦ أيام ورا بعض ومراجعتك ثابتة، ما شاء الله. زوّدتلك نص صفحة النهارده.")
            else -> Dose(
                Pace.STEADY, fits, reviewsWith(fits),
                if (fits < planHalves) "خطتك أكبر من ${minutes(minutes)}، فخليت الجديد على قد وقتك." else "ماشي كويس، كمّل على خطتك."
            )
        }
    }

    /** Pages of reading for today: what the khatmah asks for, or a little from where the user stopped. */
    fun lesson(day: HifzDay?, khatmah: Khatmah?, today: Long, lastPage: Int, readToday: Int, minutes: Int, recall: (Int) -> Double?): Lesson {
        val tasks = day?.tasks.orEmpty()
        val reviews = tasks.filter { it.part != HifzPart.NEW }.sortedBy { recall(it.page) ?: 1.0 }.map { t ->
            val r = recall(t.page)
            Step(
                StepKind.REVIEW, t.page, 0, 1, REVIEW_MINUTES,
                if (r != null && r < 0.85) "قربت تتنسي، عشان كده بدأت بيها" else if (t.part == HifzPart.NEAR) "حفظتها قريب ولسه بتثبت" else "دورها في المراجعة", t.done
            )
        }
        val new = tasks.filter { it.part == HifzPart.NEW }.map { t ->
            Step(StepKind.NEW, t.page, t.half, 1, if (t.half == 0) 2 * NEW_HALF_MINUTES else NEW_HALF_MINUTES, "الجديد بتاع النهارده", t.done)
        }
        val read = when {
            khatmah != null -> {
                val done = khatmah.doneToday(today)
                val left = (khatmah.todayTarget(today) - done).coerceAtLeast(0)
                if (left == 0 && done == 0) null
                else Step(StepKind.READ, khatmah.nextPage, 0, if (left == 0) done else left, READ_MINUTES * if (left == 0) done else left, "ورد «${khatmah.title}»", left == 0)
            }
            else -> {
                // Without a khatmah: a third of the time when there is hifz, most of it when there is not.
                val n = (minutes / (if (tasks.isEmpty()) 1 else 3) / READ_MINUTES).coerceIn(1, 20)
                Step(StepKind.READ, lastPage.coerceIn(1, MUSHAF_PAGES), 0, if (readToday >= n) n else n - readToday, READ_MINUTES * if (readToday >= n) n else n - readToday, "من المكان اللي وقفت عنده", readToday >= n)
            }
        }
        return Lesson(reviews + new + listOfNotNull(read))
    }

    /**
     * A khatmah that asks for far more each day than the user really reads: the number of days that
     * fits them, or null when the plan is fine.
     */
    fun betterKhatmahDays(k: Khatmah, today: Long): Int? {
        val from = maxOf(k.startDay, today - 14)
        val lived = (today - from).toInt()
        if (lived < 5 || k.remaining == 0) return null
        val each = k.log.filterKeys { it in from until today }.values.sum() / lived.toDouble()
        val asked = k.todayTarget(today)
        if (each <= 0.0 || asked < each * 1.6) return null
        return ceil((k.remaining + k.doneToday(today)) / each).toInt().coerceAtMost(3650).takeIf { it > k.daysLeft(today) }
    }

    /** The minute of the day at which the user usually starts, or null until three days are known. */
    fun usualStart(starts: Collection<Int>): Int? {
        val last = starts.toList().takeLast(14)
        if (last.size < 3) return null
        // The middle of the start times on a clock that goes round: the one nearest to all the others.
        fun apart(a: Int, b: Int): Int { val d = Math.floorMod(a - b, 1440); return minOf(d, 1440 - d) }
        return last.minByOrNull { a -> last.sumOf { b -> apart(a, b) } }
    }

    private fun ar(n: Int) = ArabicText.toArabicDigits(n.toString())
    fun pages(n: Int) = when { n == 1 -> "صفحة"; n == 2 -> "صفحتين"; n in 3..10 -> "${ar(n)} صفحات"; else -> "${ar(n)} صفحة" }
    fun days(n: Int) = when { n == 1 -> "يوم"; n == 2 -> "يومين"; n in 3..10 -> "${ar(n)} أيام"; else -> "${ar(n)} يوم" }
    fun minutes(n: Int) = when { n == 1 -> "دقيقة"; n == 2 -> "دقيقتين"; n in 3..10 -> "${ar(n)} دقايق"; else -> "${ar(n)} دقيقة" }
}
