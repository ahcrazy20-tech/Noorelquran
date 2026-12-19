package com.example.deep

import com.example.data.quran.QuranVerse
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.min

/** One look-alike of an ayah, with which words differ on each side. */
data class Sibling(
    val verse: QuranVerse,
    val score: Double,
    /** Per display token of the target ayah: true = the same word appears in the sibling at that place. */
    val targetSame: List<Boolean>,
    /** Per display token of the sibling: true = shared with the target. */
    val siblingSame: List<Boolean>,
    /** The longest run of identical words they share. */
    val sharedRun: Int,
    /** Words in common (in order) over the longer ayah's length: 1.0 = the same ayah. */
    val lcsRatio: Double = 0.0
)

/** A family of ayat that read almost the same (the classic stumbling point of huffaz). */
data class SimilarGroup(val members: List<QuranVerse>, val strength: Double) {
    val size: Int get() = members.size
}

/**
 * Mutashabihat lafziyya computed on the phone from the bundled text: every ayah is cut into word
 * trigrams; ayat that share enough trigrams (or a long identical run) are siblings. Differences are
 * found with a word-level LCS so the UI can colour exactly the words that change.
 */
class MutashabihatEngine private constructor(private val corpus: QuranCorpus) {

    private val trigramIndex: Map<String, IntArray>
    private val trigramsOf: List<Set<String>>
    private val siblingCache = HashMap<Int, List<Sibling>>()

    init {
        val tri = ArrayList<Set<String>>(corpus.size)
        val idx = HashMap<String, MutableList<Int>>(60_000)
        corpus.words.forEachIndexed { i, w ->
            val set = grams(w)
            tri += set
            set.forEach { g -> idx.getOrPut(g) { ArrayList(2) }.add(i) }
        }
        trigramsOf = tri
        // Very frequent phrases ("إن الله على", "يا أيها الذين") say nothing about similarity.
        trigramIndex = idx.filterValues { it.size in 2..60 }.mapValues { it.value.toIntArray() }
    }

    private fun grams(w: List<String>): Set<String> = when {
        w.size >= 3 -> (0..w.size - 3).mapTo(HashSet()) { "${w[it]} ${w[it + 1]} ${w[it + 2]}" }
        w.size == 2 -> setOf("${w[0]} ${w[1]}")
        w.size == 1 -> setOf(w[0])
        else -> emptySet()
    }

    /** Ayat that look like ayah [index] (0-based), most similar first. */
    fun siblings(index: Int, limit: Int = 12): List<Sibling> = synchronized(siblingCache) {
        siblingCache[index]?.let { return it.take(limit) }
        val result = compute(index)
        siblingCache[index] = result
        result.take(limit)
    }

    private fun compute(index: Int): List<Sibling> {
        val mine = trigramsOf.getOrNull(index) ?: return emptyList()
        val target = corpus.words[index]
        if (target.isEmpty()) return emptyList()
        val votes = HashMap<Int, Int>()
        mine.forEach { g -> trigramIndex[g]?.forEach { j -> if (j != index) votes[j] = (votes[j] ?: 0) + 1 } }
        // Short ayat (الم، فبأي آلاء ربكما تكذبان…): identical text elsewhere.
        if (target.size <= 2) {
            val same = corpus.words.indices.filter { it != index && corpus.words[it] == target }
            same.forEach { votes[it] = max(votes[it] ?: 0, 1) }
        }
        return votes.entries.asSequence()
            .mapNotNull { (j, shared) ->
                val other = corpus.words[j]
                val run = longestRun(target, other)
                val overlap = shared.toDouble() / max(1, min(mine.size, trigramsOf[j].size))
                val lcs = lcsLength(target, other)
                val lcsRatio = lcs.toDouble() / max(target.size, other.size)
                val score = max(overlap, lcsRatio) * 0.7 + min(1.0, run / 6.0) * 0.3
                val ok = when {
                    target.size <= 2 -> other == target
                    run >= 4 && lcsRatio >= 0.35 -> true
                    overlap >= 0.5 && shared >= 2 -> true
                    lcsRatio >= 0.5 && shared >= 2 -> true
                    else -> lcsRatio >= 0.7
                }
                if (ok) j to Triple(score, run, lcsRatio) else null
            }
            .sortedByDescending { it.second.first }
            .take(30)
            .map { (j, sr) ->
                val (a, b) = diff(index, j)
                Sibling(corpus.verses[j], sr.first, a, b, sr.second, sr.third)
            }
            .toList()
    }

    /** Per display token flags (same / different) for ayah [a] against [b], and for [b] against [a]. */
    fun diff(a: Int, b: Int): Pair<List<Boolean>, List<Boolean>> {
        val na = corpus.normTokens[a]
        val nb = corpus.normTokens[b]
        val n = na.size
        val m = nb.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
            dp[i][j] = if (na[i].isNotEmpty() && na[i] == nb[j]) dp[i + 1][j + 1] + 1 else max(dp[i + 1][j], dp[i][j + 1])
        }
        val fa = BooleanArray(n)
        val fb = BooleanArray(m)
        var i = 0
        var j = 0
        while (i < n && j < m) {
            if (na[i].isNotEmpty() && na[i] == nb[j]) { fa[i] = true; fb[j] = true; i++; j++ }
            else if (dp[i + 1][j] >= dp[i][j + 1]) i++ else j++
        }
        // Tokens that are only marks are never "different".
        na.forEachIndexed { k, t -> if (t.isEmpty()) fa[k] = true }
        nb.forEachIndexed { k, t -> if (t.isEmpty()) fb[k] = true }
        return fa.toList() to fb.toList()
    }

    private fun lcsLength(a: List<String>, b: List<String>): Int {
        var prev = IntArray(b.size + 1)
        var cur = IntArray(b.size + 1)
        for (i in a.indices.reversed()) {
            for (j in b.indices.reversed()) cur[j] = if (a[i] == b[j]) prev[j + 1] + 1 else max(prev[j], cur[j + 1])
            val t = prev; prev = cur; cur = t
        }
        return prev[0]
    }

    private fun longestRun(a: List<String>, b: List<String>): Int {
        var best = 0
        val dp = IntArray(b.size + 1)
        for (i in 1..a.size) {
            var diag = 0
            for (j in 1..b.size) {
                val tmp = dp[j]
                dp[j] = if (a[i - 1] == b[j - 1]) diag + 1 else 0
                if (dp[j] > best) best = dp[j]
                diag = tmp
            }
        }
        return best
    }

    @Volatile private var groupsCache: List<SimilarGroup>? = null

    /**
     * Families of look-alike ayat across the whole Quran, biggest and closest first
     * (answers "what are the most repeated / similar ayat?").
     */
    fun groups(): List<SimilarGroup> {
        groupsCache?.let { return it }
        // Star clustering (no chaining): the ayah with the most near-copies becomes the centre of a
        // family, its near-copies join it, and the rest form their own families.
        val near = (0 until corpus.size).map { i ->
            if (corpus.words[i].size < 2) emptyList()
            else siblings(i, 30).filter { it.lcsRatio >= 0.7 || (it.lcsRatio >= 0.55 && it.sharedRun >= 5) }
        }
        val taken = BooleanArray(corpus.size)
        val order = (0 until corpus.size).sortedByDescending { near[it].size }
        val out = ArrayList<SimilarGroup>()
        for (c in order) {
            if (taken[c] || near[c].isEmpty()) continue
            val members = (listOf(c) + near[c].map { it.verse.globalNumber - 1 }).filter { !taken[it] }.distinct()
            if (members.size < 2) continue
            members.forEach { taken[it] = true }
            val strength = near[c].filter { (it.verse.globalNumber - 1) in members }.map { it.lcsRatio }.average()
            out += SimilarGroup(members.sorted().map { corpus.verses[it] }, strength)
        }
        val sorted = out.sortedWith(compareByDescending<SimilarGroup> { it.size }.thenByDescending { it.strength })
        groupsCache = sorted
        return sorted
    }

    companion object {
        @Volatile private var instance: MutashabihatEngine? = null
        private val lock = Mutex()

        suspend fun get(context: android.content.Context): MutashabihatEngine = instance ?: lock.withLock {
            instance ?: withContext(Dispatchers.Default) { MutashabihatEngine(QuranCorpus.get(context)).also { instance = it } }
        }
    }
}
