package com.example.data.hifz

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/** Spaced-repetition card for one memorized mushaf page (FSRS-5; older SM-2 cards are converted). */
data class HifzCard(
    val page: Int,
    val ease: Double = 2.5,
    val intervalDays: Int = 0,
    val repetitions: Int = 0,
    val dueAt: Long = 0L,
    val lapses: Int = 0,
    val lastReviewed: Long = 0L,
    /** FSRS memory stability in days (0 = not reviewed with FSRS yet). */
    val stability: Double = 0.0,
    /** FSRS difficulty 1..10. */
    val difficulty: Double = 5.0
) {
    /** Probability of recalling this page now (0..1). */
    fun recall(now: Long = System.currentTimeMillis()): Double {
        val s = if (stability > 0) stability else intervalDays.coerceAtLeast(1).toDouble()
        if (lastReviewed <= 0L) return if (now < dueAt) 0.9 else 0.75
        return com.example.deep.Fsrs.retrievability((now - lastReviewed) / 86_400_000.0, s)
    }
}

enum class ReviewGrade(val arabicName: String, val quality: Int, val fsrs: Int) {
    FORGOT("نسيتها", 1, 1),
    HARD("صعبة", 3, 2),
    GOOD("جيدة", 4, 3),
    EASY("متقنة", 5, 4);

    companion object {
        fun fromFsrs(g: Int): ReviewGrade = entries.firstOrNull { it.fsrs == g } ?: GOOD
    }
}

data class HifzState(val cards: Map<Int, HifzCard>) {
    val memorizedPages: Int get() = cards.size
    fun due(now: Long = System.currentTimeMillis()): List<HifzCard> = cards.values.filter { it.dueAt <= now }.sortedBy { it.dueAt }
    /** Strength 0..1 per page for the progress map: today's recall probability (FSRS). */
    fun strength(page: Int): Float = cards[page]?.let { c ->
        val r = c.recall().toFloat()
        // 0.6 recall or less shows as weak; 0.97+ as solid.
        ((r - 0.6f) / 0.37f).coerceIn(0.15f, 1f)
    } ?: 0f
}

/** Local memorization tracker: which pages are memorized and when each should be reviewed. */
class HifzStore private constructor(private val context: Context) {
    private val prefs = context.getSharedPreferences("noor_hifz", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(HifzState(load()))
    val state: StateFlow<HifzState> = _state.asStateFlow()

    fun addPages(pages: Collection<Int>) {
        val now = System.currentTimeMillis()
        val cards = _state.value.cards.toMutableMap()
        pages.filter { it in 1..604 && it !in cards }.forEachIndexed { i, p ->
            // Spread new pages over the next days so reviews don't pile up on one day.
            cards[p] = HifzCard(page = p, intervalDays = 1, dueAt = now + TimeUnit.DAYS.toMillis(1L + i / 5))
        }
        save(cards)
    }

    fun removePages(pages: Collection<Int>) {
        save(_state.value.cards - pages.toSet())
    }

    fun review(page: Int, grade: ReviewGrade, now: Long = System.currentTimeMillis(), learned: Boolean = false) {
        val card = _state.value.cards[page] ?: return
        // A page memorised a moment ago says nothing yet about how well pages are remembered.
        if (!learned) com.example.teacher.TeacherStore.get(context).graded(page, grade.fsrs, now)
        save(_state.value.cards + (page to schedule(card, grade, now)))
    }

    private fun save(cards: Map<Int, HifzCard>) {
        _state.value = HifzState(cards)
        val json = JSONObject()
        cards.values.forEach { c ->
            json.put(c.page.toString(), JSONObject()
                .put("e", c.ease).put("i", c.intervalDays).put("r", c.repetitions)
                .put("d", c.dueAt).put("l", c.lapses).put("t", c.lastReviewed)
                .put("s", c.stability).put("df", c.difficulty))
        }
        prefs.edit().putString("cards", json.toString()).apply()
    }

    private fun load(): Map<Int, HifzCard> = runCatching {
        val json = JSONObject(prefs.getString("cards", "{}") ?: "{}")
        json.keys().asSequence().associate { key ->
            val o = json.getJSONObject(key)
            key.toInt() to HifzCard(
                page = key.toInt(), ease = o.optDouble("e", 2.5), intervalDays = o.optInt("i"),
                repetitions = o.optInt("r"), dueAt = o.optLong("d"), lapses = o.optInt("l"), lastReviewed = o.optLong("t"),
                stability = o.optDouble("s", 0.0), difficulty = o.optDouble("df", 5.0)
            )
        }
    }.getOrDefault(emptyMap())

    companion object {
        /** Desired probability of still remembering a page when its review comes. */
        const val TARGET_RETENTION = 0.9

        /**
         * FSRS-5: the next review lands when the chance of remembering the page drops to 90%.
         * Cards made with the old SM-2 scheduler start from their current interval.
         */
        fun schedule(card: HifzCard, grade: ReviewGrade, now: Long): HifzCard {
            val g = grade.fsrs
            val memory = when {
                card.stability > 0 -> com.example.deep.Fsrs.Memory(card.stability, card.difficulty)
                card.lastReviewed > 0 && card.intervalDays > 0 ->
                    com.example.deep.Fsrs.Memory(card.intervalDays.toDouble(), (11.0 - card.ease * 2.4).coerceIn(1.0, 10.0))
                else -> null
            }
            val elapsed = if (card.lastReviewed > 0) (now - card.lastReviewed) / 86_400_000.0 else 0.0
            val next = if (memory == null) com.example.deep.Fsrs.initial(g) else com.example.deep.Fsrs.next(memory, g, elapsed)
            val interval = com.example.deep.Fsrs.interval(next.stability, TARGET_RETENTION, maxDays = 365)
            return card.copy(
                ease = card.ease,
                intervalDays = interval,
                repetitions = if (g == 1) 0 else card.repetitions + 1,
                lapses = if (g == 1) card.lapses + 1 else card.lapses,
                lastReviewed = now,
                stability = next.stability,
                difficulty = next.difficulty,
                dueAt = now + TimeUnit.DAYS.toMillis(interval.toLong()) - TimeUnit.HOURS.toMillis(2)
            )
        }

        @Volatile private var instance: HifzStore? = null
        fun get(context: Context): HifzStore = instance ?: synchronized(this) {
            instance ?: HifzStore(context.applicationContext).also { instance = it }
        }
    }
}
