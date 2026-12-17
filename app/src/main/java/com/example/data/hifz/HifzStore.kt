package com.example.data.hifz

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.math.max
import kotlin.math.roundToInt

/** Spaced-repetition card for one memorized mushaf page (SM-2 algorithm). */
data class HifzCard(
    val page: Int,
    val ease: Double = 2.5,
    val intervalDays: Int = 0,
    val repetitions: Int = 0,
    val dueAt: Long = 0L,
    val lapses: Int = 0,
    val lastReviewed: Long = 0L
)

enum class ReviewGrade(val arabicName: String, val quality: Int) {
    FORGOT("نسيتها", 1),
    HARD("صعبة", 3),
    GOOD("جيدة", 4),
    EASY("متقنة", 5)
}

data class HifzState(val cards: Map<Int, HifzCard>) {
    val memorizedPages: Int get() = cards.size
    fun due(now: Long = System.currentTimeMillis()): List<HifzCard> = cards.values.filter { it.dueAt <= now }.sortedBy { it.dueAt }
    /** Strength 0..1 per page for the progress map. */
    fun strength(page: Int): Float = cards[page]?.let { (it.intervalDays / 30f).coerceIn(0.15f, 1f) } ?: 0f
}

/** Local memorization tracker: which pages are memorized and when each should be reviewed. */
class HifzStore private constructor(context: Context) {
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

    fun review(page: Int, grade: ReviewGrade, now: Long = System.currentTimeMillis()) {
        val card = _state.value.cards[page] ?: return
        save(_state.value.cards + (page to schedule(card, grade, now)))
    }

    private fun save(cards: Map<Int, HifzCard>) {
        _state.value = HifzState(cards)
        val json = JSONObject()
        cards.values.forEach { c ->
            json.put(c.page.toString(), JSONObject()
                .put("e", c.ease).put("i", c.intervalDays).put("r", c.repetitions)
                .put("d", c.dueAt).put("l", c.lapses).put("t", c.lastReviewed))
        }
        prefs.edit().putString("cards", json.toString()).apply()
    }

    private fun load(): Map<Int, HifzCard> = runCatching {
        val json = JSONObject(prefs.getString("cards", "{}") ?: "{}")
        json.keys().asSequence().associate { key ->
            val o = json.getJSONObject(key)
            key.toInt() to HifzCard(
                page = key.toInt(), ease = o.optDouble("e", 2.5), intervalDays = o.optInt("i"),
                repetitions = o.optInt("r"), dueAt = o.optLong("d"), lapses = o.optInt("l"), lastReviewed = o.optLong("t")
            )
        }
    }.getOrDefault(emptyMap())

    companion object {
        /** SM-2: the better you remember, the longer until the next review. */
        fun schedule(card: HifzCard, grade: ReviewGrade, now: Long): HifzCard {
            val q = grade.quality
            val ease = max(1.3, card.ease + (0.1 - (5 - q) * (0.08 + (5 - q) * 0.02)))
            val (reps, interval, lapses) = if (q < 3) {
                Triple(0, 1, card.lapses + 1)
            } else {
                val r = card.repetitions + 1
                val i = when (r) {
                    1 -> 1
                    2 -> if (q == 5) 4 else 3
                    else -> (card.intervalDays * ease * (if (q == 3) 0.8 else if (q == 5) 1.15 else 1.0)).roundToInt().coerceAtLeast(card.intervalDays + 1)
                }
                Triple(r, i.coerceAtMost(180), card.lapses)
            }
            return card.copy(
                ease = ease,
                intervalDays = interval,
                repetitions = reps,
                lapses = lapses,
                lastReviewed = now,
                dueAt = now + TimeUnit.DAYS.toMillis(interval.toLong()) - TimeUnit.HOURS.toMillis(2)
            )
        }

        @Volatile private var instance: HifzStore? = null
        fun get(context: Context): HifzStore = instance ?: synchronized(this) {
            instance ?: HifzStore(context.applicationContext).also { instance = it }
        }
    }
}
