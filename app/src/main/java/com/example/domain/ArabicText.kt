package com.example.domain

import kotlin.math.max
import kotlin.math.min

/** Result of comparing what the user recited with the expected ayah. */
data class RecitationMatch(
    val accuracyPercent: Int,
    /** One flag per word of the displayed (expected) ayah: true = recited correctly. */
    val wordMatches: List<Boolean>
)

object ArabicText {

    private val DIACRITICS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u08D3-\\u08FF\\u0640]")
    private val NON_LETTERS = Regex("[^\\u0621-\\u064A\\u0671\\s]")
    private val SPACES = Regex("\\s+")
    private const val BASMALAH_NORMALIZED = "بسم الله الرحمن الرحيم"

    /** Removes tashkeel and Quranic marks and unifies letter shapes for comparison and search. */
    fun normalize(input: String): String = input
        .replace(DIACRITICS, "")
        .replace('أ', 'ا')
        .replace('إ', 'ا')
        .replace('آ', 'ا')
        .replace('ٱ', 'ا')
        .replace('ة', 'ه')
        .replace('ى', 'ي')
        .replace('ؤ', 'و')
        .replace('ئ', 'ي')
        .replace('ی', 'ي')
        .replace('ک', 'ك')
        .replace('ۀ', 'ه')
        .replace(NON_LETTERS, " ")
        .replace(SPACES, " ")
        .trim()

    fun words(text: String): List<String> = text.trim().split(SPACES).filter { it.isNotBlank() }

    /**
     * Some editions prefix the first ayah of every surah (except Al-Fatiha and At-Tawbah) with
     * the Basmalah. The app shows the Basmalah as a separate header, so we strip it from the ayah.
     */
    fun stripLeadingBasmalah(ayahText: String, surahNumber: Int, ayahNumber: Int): String {
        if (surahNumber == 1 || surahNumber == 9 || ayahNumber != 1) return ayahText
        val tokens = words(ayahText)
        if (tokens.size <= 4) return ayahText
        val head = normalize(tokens.take(4).joinToString(" "))
        return if (head == BASMALAH_NORMALIZED) tokens.drop(4).joinToString(" ") else ayahText
    }

    fun toArabicDigits(input: String): String = buildString(input.length) {
        input.forEach { ch -> append(if (ch in '0'..'9') ('٠' + (ch - '0')) else ch) }
    }

    /** Ornate end-of-ayah marker, e.g. ﴿١٢﴾ */
    fun ayahMarker(number: Int): String = "\uFD3F${toArabicDigits(number.toString())}\uFD3E"

    /**
     * Word-level alignment (LCS with fuzzy word equality) between the expected ayah and the
     * recognized speech. Order matters, repeated or extra words are ignored, and there is no
     * artificial minimum score.
     */
    fun matchRecitation(expectedAyah: String, spoken: String): RecitationMatch {
        val displayWords = words(expectedAyah)
        val expected = displayWords.map { normalize(it).replace(" ", "") }
        val heard = normalize(spoken).split(' ').filter { it.isNotBlank() }
        if (displayWords.isEmpty()) return RecitationMatch(0, emptyList())
        if (heard.isEmpty()) return RecitationMatch(0, displayWords.map { false })

        val n = expected.size
        val m = heard.size
        val dp = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) {
            for (j in m - 1 downTo 0) {
                dp[i][j] = if (wordsMatch(expected[i], heard[j])) {
                    dp[i + 1][j + 1] + 1
                } else {
                    max(dp[i + 1][j], dp[i][j + 1])
                }
            }
        }
        val flags = BooleanArray(n)
        var i = 0
        var j = 0
        while (i < n && j < m) {
            if (wordsMatch(expected[i], heard[j]) && dp[i][j] == dp[i + 1][j + 1] + 1) {
                flags[i] = true
                i++
                j++
            } else if (dp[i + 1][j] >= dp[i][j + 1]) {
                i++
            } else {
                j++
            }
        }
        // Words that are only Quranic marks (empty after normalization) are not counted.
        val countable = expected.indices.filter { expected[it].isNotEmpty() }
        if (countable.isEmpty()) return RecitationMatch(0, flags.toList())
        val matched = countable.count { flags[it] }
        return RecitationMatch((matched * 100) / countable.size, flags.toList())
    }

    /** Fuzzy comparison of two words after normalization (used by follow-along recitation). */
    fun sameWord(expected: String, heard: String): Boolean =
        wordsMatch(normalize(expected).replace(" ", ""), normalize(heard).replace(" ", ""))

    /**
     * Ayat that look alike (mutashabihat): word-bigram overlap with [target] against every ayah.
     * Returns indexes into [all] with a similarity score, best first.
     */
    fun similarAyat(target: String, all: List<String>, minScore: Double = 0.45, limit: Int = 8): List<Pair<Int, Double>> {
        fun grams(text: String): Set<String> {
            val w = normalize(text).split(' ').filter { it.isNotBlank() }
            return if (w.size < 2) w.toSet() else w.zipWithNext { a, b -> "$a $b" }.toSet()
        }
        val t = grams(target)
        if (t.size < 3) {
            // Very short ayat (الم، حم، طسم، والضحى…): the same ayah elsewhere, or (for two or more
            // words) an ayah that opens with exactly these words.
            val n = normalize(target)
            if (n.isBlank()) return emptyList()
            val multiWord = n.contains(' ')
            return all.asSequence().mapIndexedNotNull { i, other ->
                val o = normalize(other)
                when {
                    o == n -> i to 1.0
                    multiWord && (o.startsWith("$n ") || o.endsWith(" $n")) -> i to 0.8
                    else -> null
                }
            }.sortedByDescending { it.second }.take(limit + 1).toList()
        }
        return all.asSequence().mapIndexedNotNull { i, other ->
            val o = grams(other)
            if (o.isEmpty()) return@mapIndexedNotNull null
            val inter = t.count { it in o }
            if (inter < 2) return@mapIndexedNotNull null
            val score = inter.toDouble() / minOf(t.size, o.size)
            if (score >= minScore) i to score else null
        }.sortedByDescending { it.second }.take(limit + 1).toList()
    }

    private fun wordsMatch(a: String, b: String): Boolean {
        if (a.isEmpty() || b.isEmpty()) return false
        if (a == b) return true
        val longest = max(a.length, b.length)
        if (longest <= 2) return false
        val similarity = 1.0 - levenshtein(a, b).toDouble() / longest
        return similarity >= 0.72
    }

    private fun levenshtein(a: String, b: String): Int {
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = min(min(cur[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            val tmp = prev
            prev = cur
            cur = tmp
        }
        return prev[b.length]
    }
}
