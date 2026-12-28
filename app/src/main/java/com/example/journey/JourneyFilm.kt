package com.example.journey

import com.example.stories.Look
import com.example.stories.World
import com.example.studio.AyahTimeline

/** The parts of the film. */
enum class Act { TITLE, PAGES, DAYS, HEARD, HIFZ, KHATMAH, SURAH, AYAT, END }

/** One part of the film on its clock. */
data class Shot(val act: Act, val startMs: Long, val endMs: Long) {
    val lengthMs: Long get() = endMs - startMs
}

/**
 * The film on one clock: a title, the numbers under the first recitation, then the surah the user
 * lived with and its opening ayat. The voice decides how long everything takes, so no ayah is cut.
 */
class JourneyFilm(val journey: Journey, val surah: Int, /** Recited under the numbers. */ val under: AyahTimeline, /** The ayat of [surah]. */ val last: AyahTimeline) {
    /** Null when the logs do not say which surah it is. */
    val life: SurahLife? = journey.surahs.firstOrNull { it.surah == surah }

    val shots: List<Shot> = buildList {
        add(Shot(Act.TITLE, 0, TITLE_MS))
        val cards = journey.cards
        val end = TITLE_MS + under.lengthMs + GAP_MS
        cards.forEachIndexed { i, act ->
            add(Shot(act, TITLE_MS + (end - TITLE_MS) * i / cards.size, TITLE_MS + (end - TITLE_MS) * (i + 1) / cards.size))
        }
        var at = end
        if (life != null) { add(Shot(Act.SURAH, at, at + SURAH_MS)); at += SURAH_MS }
        add(Shot(Act.AYAT, at, at + last.lengthMs)); at += last.lengthMs
        add(Shot(Act.END, at, at + END_MS))
    }

    val lengthMs: Long get() = shots.last().endMs
    val underAt: Long get() = TITLE_MS
    val lastAt: Long = shots.first { it.act == Act.AYAT }.startMs

    fun shotAt(ms: Long): Shot = shots.lastOrNull { it.startMs <= ms } ?: shots.first()

    /** The moment of the first recording that sounds at [ms], or null. */
    fun underMs(ms: Long): Long? = (ms - underAt).takeIf { it in 0 until under.lengthMs }?.plus(under.startMs)
    fun lastMs(ms: Long): Long? = (ms - lastAt).takeIf { it in 0 until last.lengthMs }?.plus(last.startMs)

    /** The place seen at [ms]. */
    fun look(ms: Long): Look {
        val shot = shotAt(ms)
        val begun = ms - shot.startMs > TURN_MS
        return when (shot.act) {
            Act.TITLE -> STARS
            Act.PAGES -> STARS.copy(up = 24f, over = 9f)
            // The sun comes up over the days.
            Act.DAYS -> if (begun) DUNES.copy(sun = 9f, over = 8f) else DUNES
            Act.HEARD -> SEA
            Act.HIFZ -> if (begun) OASIS.copy(sun = 12f, over = 9f) else OASIS
            Act.KHATMAH -> PEAKS
            Act.SURAH -> MIHRAB
            Act.AYAT -> MIHRAB.copy(b = 1f, c = 1.2f, over = 12f)
            Act.END -> if (begun) DAWN.copy(sun = 8f, over = 5f) else DAWN
        }
    }

    companion object {
        const val TITLE_MS = 4_600L
        const val GAP_MS = 1_200L
        const val SURAH_MS = 5_200L
        const val END_MS = 5_600L
        /** By now the place before is gone, and this one may start to change. */
        private const val TURN_MS = 700L

        private val STARS = Look(World.SKY, -30f, c = 1f, d = 1f, height = 6f, up = 14f, cloud = .05f)
        private val DAWN = Look(World.SKY, -3f, c = 1f, d = 1f, height = 6f, up = 8f)
        private val DUNES = Look(World.DUNES, -4f, 28f, height = 6f)
        private val SEA = Look(World.SEA, -30f, 10f, moon = 26f, moonSide = 0f, cloud = .15f, a = .18f, d = .8f, height = 5f, up = 5f)
        private val OASIS = Look(World.OASIS, 4f, 15f, a = 1f, b = 1f, height = 2.2f, up = 10f)
        private val PEAKS = Look(World.PEAKS, 8f, 28f, b = .8f, height = 20f, up = 8f)
        private val MIHRAB = Look(World.MIHRAB, -30f, moon = 20f, moonSide = 0f, b = .4f, c = 1f, height = .8f, ahead = -4f, up = 5f, cloud = .1f)
    }
}

/** Ayat about the Quran itself, for the recitation under the numbers. */
data class Passage(val surah: Int, val from: Int, val to: Int) {
    companion object {
        private val GLAD = Passage(10, 57, 58)
        private val CURE = Passage(10, 57, 57)
        private val GUIDES = Passage(17, 9, 9)
        private val EASY = Passage(54, 17, 17)

        /** Those that suit [cards] numbers, the best first. */
        fun candidates(cards: Int): List<Passage> = when {
            cards >= 4 -> listOf(GLAD, CURE, GUIDES)
            cards >= 2 -> listOf(GUIDES, CURE, GLAD)
            else -> listOf(EASY, GUIDES)
        }

        /** Long enough to read every number, and not so long that one stands still. */
        fun suits(lengthMs: Long, cards: Int): Boolean = lengthMs / cards.coerceAtLeast(1) in 4_500L..14_000L

        /** How far a length is from what suits. */
        fun strain(lengthMs: Long, cards: Int): Long {
            val each = lengthMs / cards.coerceAtLeast(1)
            return if (each < 4_500L) (4_500L - each) * 3 else (each - 14_000L).coerceAtLeast(0L)
        }

        /**
         * How many ayat of a surah to end with, from the first: whole ayat, about a quarter of a
         * minute, and never more than one when that one is long. [ends] are the ends of the ayat.
         */
        fun opening(ends: List<Long>, startMs: Long): Int {
            var n = 1
            while (n < ends.size && ends[n - 1] - startMs < 15_000L && ends[n] - startMs <= 40_000L) n++
            return n
        }
    }
}
