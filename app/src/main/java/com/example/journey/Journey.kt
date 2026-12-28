package com.example.journey

import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.epochDayOf
import com.example.data.stats.Heard
import com.example.domain.ArabicText
import com.example.i18n.Tongue

/** How far back the film looks. */
enum class Span(val arabicName: String, val days: Int?) {
    ALL("من أول يوم", null), YEAR("آخر سنة", 365), MONTH("آخر ٣٠ يوم", 30)
}

/** What the phone remembers of the user with the Quran, as it was logged. Days are epoch days. */
class Records(
    val pageDays: Map<Long, Set<Int>> = emptyMap(),
    /** Every page ever opened, also those of days that were not logged one by one. */
    val opened: Set<Int> = emptySet(),
    val heard: List<Heard> = emptyList(),
    /** Day and surah of every recitation the user made. */
    val recited: List<Pair<Long, Int>> = emptyList(),
    val hifz: Set<Int> = emptySet(),
    val khatmat: List<Khatmah> = emptyList()
)

/** A surah, on how many days it was opened, heard or recited, and how long it was heard. */
data class SurahLife(val surah: Int, val days: Int, val heardMs: Long)

/** The numbers of the film. Every one of them comes from a log; what was not logged is left out. */
data class Journey(
    val span: Span,
    /** The first day with anything in it. */
    val from: Long?,
    val pages: Set<Int>,
    val days: Int,
    /** The most days in a row. */
    val run: Int,
    /** The last [CALENDAR] days, oldest first: was the user with the Quran? */
    val calendar: List<Boolean>,
    val heardMs: Long,
    /** Pages ticked off in khatmat of listening: older than the listening log. */
    val heardPages: Int,
    /** Who was heard most, once that says something. */
    val reciterId: String?,
    /** The pages known by heart now, whatever the span. */
    val hifz: Set<Int>,
    val khatmat: Int,
    /** The surahs the user lived with most, first the closest. */
    val surahs: List<SurahLife>
) {
    val isEmpty: Boolean get() = cards.isEmpty()

    /** What there is to tell, in the order of the film. */
    val cards: List<Act> get() = buildList {
        if (pages.isNotEmpty()) add(Act.PAGES)
        if (days >= 2) add(Act.DAYS)
        if (heardMs >= 120_000 || heardPages > 0) add(Act.HEARD)
        if (hifz.isNotEmpty()) add(Act.HIFZ)
        if (khatmat > 0) add(Act.KHATMAH)
    }

    companion object {
        const val CALENDAR = 84
        /** Shorter than this, a surah was only passed by. */
        private const val PRESENT_MS = 30_000L
        private const val FAVOURITE_MS = 10 * 60_000L

        fun of(r: Records, span: Span, today: Long, surahsOf: (page: Int) -> Collection<Int>): Journey {
            val first = span.days?.let { today - it + 1 } ?: Long.MIN_VALUE
            val within = first..today
            val pageDays = r.pageDays.filter { it.key in within && it.value.isNotEmpty() }
            val heard = r.heard.filter { it.day in within }
            val recited = r.recited.filter { it.first in within }

            val lived = HashMap<Int, MutableSet<Long>>()
            fun met(surah: Int, day: Long) { lived.getOrPut(surah) { HashSet() } += day }
            pageDays.forEach { (day, pages) -> pages.flatMap(surahsOf).toSet().forEach { met(it, day) } }
            val heardOn = heard.groupBy { it.day to it.surah }.mapValues { (_, l) -> l.sumOf { it.ms } }.filterValues { it >= PRESENT_MS }.keys
            heardOn.forEach { (day, surah) -> met(surah, day) }
            recited.forEach { (day, surah) -> met(surah, day) }
            val heardBy = heard.groupBy { it.surah }.mapValues { (_, l) -> l.sumOf { it.ms } }

            // Pages of a listening khatmah count for the days as well.
            val listened = r.khatmat.filter { it.kind == KhatmahKind.LISTENING }.flatMap { it.log.entries }.filter { it.key in within && it.value > 0 }
            val days = (lived.values.flatten() + listened.map { it.key }).toSortedSet()
            var run = 0
            var best = 0
            var before: Long? = null
            days.forEach { d -> run = if (before == d - 1) run + 1 else 1; best = maxOf(best, run); before = d }

            return Journey(
                span = span,
                from = days.firstOrNull(),
                pages = (pageDays.values.flatten() + if (span == Span.ALL) r.opened else emptySet<Int>()).filter { it in 1..604 }.toSet(),
                days = days.size,
                run = best,
                calendar = (minOf(CALENDAR, span.days ?: CALENDAR) - 1 downTo 0).map { today - it in days },
                heardMs = heard.sumOf { it.ms },
                heardPages = listened.sumOf { it.value },
                reciterId = heard.groupBy { it.reciterId }.mapValues { (_, l) -> l.sumOf { it.ms } }.maxByOrNull { it.value }?.takeIf { it.value >= FAVOURITE_MS }?.key,
                hifz = r.hifz.filter { it in 1..604 }.toSet(),
                khatmat = r.khatmat.count { k -> k.finishedAt?.let { epochDayOf(it) in within } == true },
                surahs = lived.map { (s, d) -> SurahLife(s, d.size, heardBy[s] ?: 0L) }
                    .sortedWith(compareByDescending<SurahLife> { it.days }.thenByDescending { it.heardMs }.thenBy { it.surah })
            )
        }
    }
}

/** What is written over one part of the film: small words, then the big ones, then small ones again. */
data class Lines(val top: String, val big: String, val below: String, val extra: String = "", /** The number that [big] counts up to. */ val number: Int? = null)

object JourneyWords {
    private fun ar(n: Int) = ArabicText.toArabicDigits(n.toString())

    /** The word that goes with [n] in Arabic. */
    internal fun noun(n: Int, one: String, few: String) = if (n % 100 in 3..10) few else one
    /** The word under a big number, which is translated without it: other languages say "23 pages". */
    private fun under(n: Int, one: String, few: String) = if (Tongue.arabic) noun(n, one, few) else if (n == 1) one else few

    internal fun days(n: Int) = when { n == 1 -> "يوم واحد"; n == 2 -> "يومين"; else -> "${ar(n)} ${noun(n, "يوم", "أيام")}" }

    /** "ساعتين و١٠ دقايق" */
    internal fun time(ms: Long): String {
        val minutes = (ms / 60_000L).toInt()
        val h = minutes / 60
        val m = minutes % 60
        val hours = when (h) { 0 -> ""; 1 -> "ساعة"; 2 -> "ساعتين"; else -> "${ar(h)} ${noun(h, "ساعة", "ساعات")}" }
        val rest = when (m) { 0 -> ""; 1 -> "دقيقة"; 2 -> "دقيقتين"; else -> "${ar(m)} ${noun(m, "دقيقة", "دقايق")}" }
        return listOf(hours, rest).filter { it.isNotEmpty() }.joinToString(" و").ifEmpty { "أقل من دقيقة" }
    }

    fun title(j: Journey, date: (Long) -> String) = Lines(
        "", "رحلتي مع القرآن",
        when (j.span) { Span.ALL -> j.from?.let { "بدأت يوم ${date(it)}" }.orEmpty(); Span.YEAR -> "في آخر سنة"; Span.MONTH -> "في آخر ٣٠ يوم" }
    )

    fun of(act: Act, j: Journey, surahName: String, life: SurahLife?, heardMost: String?): Lines = when (act) {
        Act.PAGES -> Lines("مرّيت على", ar(j.pages.size), under(j.pages.size, "صفحة", "صفحات"), if (j.pages.size == 604) "المصحف كله، والحمد لله" else "من ٦٠٤ صفحة في المصحف", j.pages.size)
        Act.DAYS -> Lines("كنت مع القرآن", ar(j.days), under(j.days, "يوم", "أيام"), if (j.run >= 2) "وأطول مدة من غير انقطاع: ${days(j.run)}" else "", j.days)
        Act.HEARD -> {
            val by = heardMost?.let { "وأكترهم بصوت $it" }.orEmpty()
            val minutes = (j.heardMs / 60_000L).toInt()
            when {
                minutes >= 120 -> Lines("سمعت", ar(minutes / 60), under(minutes / 60, "ساعة", "ساعات") + (minutes % 60).let { if (it == 0) "" else " و${time(it * 60_000L)}" }, by, minutes / 60)
                minutes >= 2 -> Lines("سمعت", ar(minutes), under(minutes, "دقيقة", "دقايق"), by, minutes)
                else -> Lines("سمعت", ar(j.heardPages), under(j.heardPages, "صفحة", "صفحات"), "في ختمة الاستماع", j.heardPages)
            }
        }
        Act.HIFZ -> Lines("وحفظت", ar(j.hifz.size), under(j.hifz.size, "صفحة", "صفحات"), "ثبّتها الله في قلبك", j.hifz.size)
        Act.KHATMAH -> Lines("وختمت المصحف", ar(j.khatmat), under(j.khatmat, "مرة", "مرات"), "تقبّل الله منك", j.khatmat)
        Act.SURAH -> Lines(
            "وأكتر سورة عشت معاها", surahName, life?.let { "كنت معاها ${days(it.days)}" }.orEmpty(),
            life?.takeIf { it.heardMs >= 60_000 }?.let { "وسمعتها ${time(it.heardMs)}" }.orEmpty()
        )
        Act.END -> Lines("", "والرحلة لسه مكمّلة", "اللهم اجعل القرآن ربيع قلوبنا")
        Act.TITLE, Act.AYAT -> Lines("", "", "")
    }
}
