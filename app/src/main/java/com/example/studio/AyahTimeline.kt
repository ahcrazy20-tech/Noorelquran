package com.example.studio

import com.example.data.remote.SurahTimings
import kotlin.math.abs
import kotlin.math.ceil

/** A word on screen. Marks that are not recited (۞, ۩) stay attached to the word next to them. */
data class TimedWord(val text: String, val startMs: Long)

/** What is on screen at once: a short ayah, or part of a long one. */
data class Slide(val ayah: Int, val words: List<TimedWord>, val startMs: Long, val endMs: Long) {
    /** The word being recited at [ms], from 0; -1 before the first one. */
    fun wordAt(ms: Long): Int = words.indexOfLast { it.startMs <= ms }
}

/** The slides of a passage on the clock of the surah recording. */
class AyahTimeline(val surah: Int, val slides: List<Slide>) {
    val startMs: Long get() = slides.first().startMs
    val endMs: Long get() = slides.last().endMs
    val lengthMs: Long get() = endMs - startMs
    val firstAyah: Int get() = slides.first().ayah
    val lastAyah: Int get() = slides.last().ayah

    fun indexAt(ms: Long): Int = slides.indexOfLast { it.startMs <= ms }.coerceAtLeast(0)

    /** The ayah and the word (from 1) being recited at [ms]. */
    fun wordAt(ms: Long): Pair<Int, Int> {
        val i = indexAt(ms)
        val s = slides[i]
        var before = 0
        var k = i - 1
        while (k >= 0 && slides[k].ayah == s.ayah) before += slides[k--].words.size
        return s.ayah to before + s.wordAt(ms).coerceAtLeast(0) + 1
    }

    /** The place to show when nothing moves: near [ms], but not while a slide is still fading in or out. */
    fun settled(ms: Long): Long {
        val s = slides[indexAt(ms)]
        val edge = minOf(300L, (s.endMs - s.startMs) / 2)
        return ms.coerceIn(s.startMs + edge, s.endMs - edge)
    }

    companion object {
        /** Stop signs after which a long ayah reads well when it is broken. */
        private val STOPS = charArrayOf('\u06D6', '\u06D7', '\u06D8', '\u06DA', '\u06DB')

        private fun letters(s: String) = s.count { Character.isLetter(it) }

        /** Words of an ayah as they are timed: every one has a letter. */
        internal fun words(text: String): List<String> {
            val out = ArrayList<String>()
            var lead = ""
            text.split(' ').filter { it.isNotBlank() }.forEach { t ->
                when {
                    t.any { Character.isLetter(it) } -> { out += lead + t; lead = "" }
                    out.isEmpty() -> lead = "$t "
                    else -> out[out.lastIndex] = out.last() + " " + t
                }
            }
            return out
        }

        /** Sizes of the slides [words] are broken into, each of at most about [maxLetters] letters. */
        internal fun breakUp(words: List<String>, maxLetters: Int): List<Int> {
            val sizes = ArrayList<Int>()
            var from = 0
            while (from < words.size) {
                val rest = (from until words.size).sumOf { letters(words[it]) }
                if (rest <= maxLetters) { sizes += words.size - from; break }
                val target = rest / ceil(rest / maxLetters.toDouble())
                var seen = 0
                var best = 1
                var bestCost = Double.MAX_VALUE
                for (i in from until words.size - 1) {
                    seen += letters(words[i])
                    if (seen > maxLetters && i > from) break
                    val stop = words[i].any { it in STOPS }
                    val cost = abs(seen - target) - if (stop && seen > target * 0.4) target * 0.45 else 0.0
                    if (cost < bestCost) { bestCost = cost; best = i - from + 1 }
                }
                sizes += best
                from += best
            }
            return sizes
        }

        /** [texts] = the text of every ayah from [from] on. Null when the recording doesn't time them. */
        fun build(timings: SurahTimings, from: Int, texts: List<String>, maxLetters: Int = 62): AyahTimeline? {
            val slides = ArrayList<Slide>()
            texts.forEachIndexed { i, text ->
                val ayah = from + i
                val v = timings.verse(ayah) ?: return null
                val end = timings.endOf(ayah) ?: v.toMs
                val words = words(text)
                if (words.isEmpty() || end <= v.fromMs) return null
                val spans = v.wordSpans().associate { it.first to it.second }
                val total = words.sumOf { letters(it) }.coerceAtLeast(1)
                var seen = 0
                var last = v.fromMs
                val timed = words.mapIndexed { k, w ->
                    // Untimed words are placed by their share of the ayah.
                    val guess = v.fromMs + (end - v.fromMs) * seen / total
                    seen += letters(w)
                    last = maxOf(last, (spans[k + 1] ?: guess).coerceIn(v.fromMs, end))
                    TimedWord(w, last)
                }
                var at = 0
                breakUp(words, maxLetters).forEach { size ->
                    val part = timed.subList(at, at + size)
                    slides += Slide(ayah, part, if (at == 0) v.fromMs else part.first().startMs, 0)
                    at += size
                }
            }
            if (slides.isEmpty()) return null
            val stop = timings.endOf(from + texts.size - 1) ?: timings.verse(from + texts.size - 1)!!.toMs
            return AyahTimeline(timings.surah, slides.mapIndexed { i, s -> s.copy(endMs = slides.getOrNull(i + 1)?.startMs ?: stop) })
        }
    }
}
