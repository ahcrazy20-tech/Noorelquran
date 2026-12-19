package com.example.deep

import com.example.data.quran.QuranVerse
import com.example.domain.ArabicText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.min

/** Where heard recitation sits in the Quran. */
data class AyahMatch(
    val verse: QuranVerse,
    /** Last ayah the heard words reach (recitation often runs over several ayat). */
    val endVerse: QuranVerse,
    /** 0..1: share of the heard word pairs found at this place. */
    val confidence: Double,
    val matchedWords: Int
)

/**
 * "Shazam for the Quran": finds which ayat a piece of recitation comes from, from the words a
 * speech recognizer heard (any wording, with or without diacritics, across ayah boundaries).
 *
 * The whole Quran is indexed by word pairs in a spelling-insensitive form; every heard pair votes
 * for the place it would start at, and the place with the most votes wins. A few wrong or missed
 * words only cost a few votes.
 */
class AyahRecognizer private constructor(private val corpus: QuranCorpus) {

    private val skel: Array<String> = Array(corpus.flatWords.size) { QuranCorpus.skeleton(corpus.flatWords[it]) }
    private val pairIndex: Map<Long, IntArray>
    private val wordIndex: Map<String, IntArray>

    init {
        val pairs = HashMap<Long, MutableList<Int>>(80_000)
        val singles = HashMap<String, MutableList<Int>>(20_000)
        for (i in skel.indices) {
            singles.getOrPut(skel[i]) { ArrayList(2) }.add(i)
            if (i + 1 < skel.size) pairs.getOrPut(key(skel[i], skel[i + 1])) { ArrayList(2) }.add(i)
        }
        pairIndex = pairs.mapValues { it.value.toIntArray() }
        // Rare words (≤ 12 places) help when the recognizer garbles their neighbours.
        wordIndex = singles.filterValues { it.size <= 12 }.mapValues { it.value.toIntArray() }
    }

    private fun key(a: String, b: String): Long = (a.hashCode().toLong() shl 32) or (b.hashCode().toLong() and 0xffffffffL)

    /**
     * Best places for [heard] text, best first. [near] (a flat word position) restricts the search
     * to the next few pages when following an imam live.
     */
    fun recognize(heard: String, limit: Int = 3, near: Int? = null): List<AyahMatch> {
        val words = ArabicText.normalize(heard).split(' ').filter { it.isNotBlank() }.map { QuranCorpus.skeleton(it) }
        if (words.size < 2) return emptyList()
        // Votes per start position, bucketed so a skipped or extra word doesn't split the vote.
        val votes = HashMap<Int, Double>()
        val hitsAt = HashMap<Int, MutableList<Int>>()
        fun vote(pos: Int, i: Int, weight: Double) {
            val start = pos - i
            if (start < -2) return
            if (near != null && (start < near - 40 || start > near + 1500)) return
            val bucket = start / 3
            votes[bucket] = (votes[bucket] ?: 0.0) + weight
            hitsAt.getOrPut(bucket) { ArrayList() }.add(pos)
        }
        for (i in 0 until words.size - 1) {
            val list = pairIndex[key(words[i], words[i + 1])] ?: continue
            if (list.size > 300) continue
            val w = if (list.size <= 3) 1.2 else if (list.size <= 30) 1.0 else 0.6
            list.forEach { vote(it, i, w) }
        }
        words.forEachIndexed { i, wd -> wordIndex[wd]?.forEach { vote(it, i, 0.35) } }
        if (votes.isEmpty()) return emptyList()
        val maxPossible = (words.size - 1) * 1.2 + words.size * 0.35
        val out = ArrayList<AyahMatch>()
        val usedVerses = HashSet<Int>()
        for ((bucket, score) in votes.entries.sortedByDescending { it.value }) {
            if (out.size >= limit) break
            val hits = hitsAt[bucket].orEmpty()
            if (hits.size < 2) continue
            val first = hits.min()
            val last = hits.max()
            val v0 = corpus.flatVerse[first.coerceIn(0, corpus.flatVerse.size - 1)]
            val v1 = corpus.flatVerse[last.coerceIn(0, corpus.flatVerse.size - 1)]
            if (!usedVerses.add(v0)) continue
            out += AyahMatch(
                verse = corpus.verses[v0],
                endVerse = corpus.verses[maxOf(v0, min(v1, v0 + 6))],
                confidence = (score / maxPossible).coerceIn(0.0, 1.0),
                matchedWords = hits.distinct().size
            )
        }
        return out.sortedByDescending { it.confidence }
    }

    /** First flat word position of ayah [verseIndex] (0-based). */
    fun positionOf(verseIndex: Int): Int {
        var lo = 0
        var hi = corpus.flatVerse.size - 1
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (corpus.flatVerse[mid] < verseIndex) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** True when two matches point at roughly the same place (used to steady live following). */
    fun close(a: AyahMatch, b: AyahMatch): Boolean = abs(a.verse.globalNumber - b.verse.globalNumber) <= 3

    companion object {
        @Volatile private var instance: AyahRecognizer? = null
        private val lock = Mutex()

        suspend fun get(context: android.content.Context): AyahRecognizer = instance ?: lock.withLock {
            instance ?: withContext(Dispatchers.Default) { AyahRecognizer(QuranCorpus.get(context)).also { instance = it } }
        }
    }
}
