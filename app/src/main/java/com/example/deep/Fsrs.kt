package com.example.deep

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * FSRS-5 (Free Spaced Repetition Scheduler), the model behind modern Anki scheduling. It keeps a
 * memory "stability" (days until recall drops to 90%) and a "difficulty" (1..10) per card and
 * plans the next review for the retention the user wants. More accurate than SM-2: fewer reviews
 * for the same retention.
 */
object Fsrs {
    /** Default FSRS-5 parameters (trained on millions of Anki reviews). */
    private val w = doubleArrayOf(
        0.40255, 1.18385, 3.173, 15.69105, 7.1949, 0.5345, 1.4604, 0.0046, 1.54575, 0.1192,
        1.01925, 1.9395, 0.11, 0.29605, 2.2698, 0.2315, 2.9898, 0.51655, 0.6621
    )
    private const val DECAY = -0.5
    private val FACTOR = 0.9.pow(1 / DECAY) - 1 // = 19/81

    /** 1 = again, 2 = hard, 3 = good, 4 = easy. */
    data class Memory(val stability: Double, val difficulty: Double)

    /** Probability (0..1) of recalling a card [elapsedDays] after its last review. */
    fun retrievability(elapsedDays: Double, stability: Double): Double =
        (1 + FACTOR * max(0.0, elapsedDays) / max(0.01, stability)).pow(DECAY)

    /** Days until recall probability falls to [retention]. */
    fun interval(stability: Double, retention: Double = 0.9, maxDays: Int = 365): Int {
        val days = stability / FACTOR * (retention.pow(1 / DECAY) - 1)
        return days.roundToInt().coerceIn(1, maxDays)
    }

    fun initial(grade: Int): Memory = Memory(
        stability = max(0.1, w[grade.coerceIn(1, 4) - 1]),
        difficulty = initDifficulty(grade)
    )

    private fun initDifficulty(grade: Int): Double = (w[4] - exp(w[5] * (grade - 1)) + 1).coerceIn(1.0, 10.0)

    fun next(memory: Memory, grade: Int, elapsedDays: Double): Memory {
        val g = grade.coerceIn(1, 4)
        val d = memory.difficulty
        val s = memory.stability
        // Difficulty: moves with the grade, damped near 10, and reverts a little to the mean.
        val delta = -w[6] * (g - 3)
        val dPrime = d + delta * (10 - d) / 9
        val newD = (w[7] * initDifficulty(4) + (1 - w[7]) * dPrime).coerceIn(1.0, 10.0)

        val newS = if (elapsedDays < 1.0) {
            // Same-day review.
            s * exp(w[17] * (g - 3 + w[18]))
        } else {
            val r = retrievability(elapsedDays, s)
            if (g == 1) {
                val forget = w[11] * d.pow(-w[12]) * ((s + 1).pow(w[13]) - 1) * exp(w[14] * (1 - r))
                min(forget, s)
            } else {
                val hard = if (g == 2) w[15] else 1.0
                val easy = if (g == 4) w[16] else 1.0
                s * (exp(w[8]) * (11 - d) * s.pow(-w[9]) * (exp(w[10] * (1 - r)) - 1) * hard * easy + 1)
            }
        }
        return Memory(newS.coerceIn(0.1, 36500.0), newD)
    }

    /** Grade from a word-level self check: how many words were missed out of how many. */
    fun gradeFromStumbles(stumbles: Int, words: Int): Int {
        if (words <= 0) return 3
        val ratio = stumbles.toDouble() / words
        return when {
            stumbles == 0 -> 4
            ratio <= 0.04 -> 3
            ratio <= 0.15 -> 2
            else -> 1
        }
    }
}
