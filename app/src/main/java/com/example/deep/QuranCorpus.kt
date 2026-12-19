package com.example.deep

import android.content.Context
import com.example.data.quran.QuranTextStore
import com.example.data.quran.QuranVerse
import com.example.domain.ArabicText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * The whole Quran as normalized words, built once on the device from the bundled text. It powers
 * the mutashabihat engine, the ayah recognizer ("Shazam") and the grounded assistant's search,
 * all fully offline.
 */
class QuranCorpus private constructor(
    val verses: List<QuranVerse>,
    /** Display tokens of each ayah (split on spaces), as shown in the app. */
    val tokens: List<List<String>>,
    /** Normalized form of each display token ("" for tokens that are only marks). */
    val normTokens: List<List<String>>,
    /** Normalized words that contain letters, per ayah (what is compared). */
    val words: List<List<String>>,
    /** All words of the Quran in order, and the ayah index (0-based) each belongs to. */
    val flatWords: Array<String>,
    val flatVerse: IntArray
) {
    val size: Int get() = verses.size

    fun indexOf(surah: Int, ayah: Int): Int = verses.indexOfFirst { it.surah == surah && it.ayah == ayah }

    companion object {
        @Volatile private var instance: QuranCorpus? = null
        private val lock = Mutex()

        fun peek(): QuranCorpus? = instance

        suspend fun get(context: Context): QuranCorpus = instance ?: lock.withLock {
            instance ?: withContext(Dispatchers.Default) {
                val store = QuranTextStore.get(context)
                store.ensureLoaded()
                val verses = (1..store.totalVerses).mapNotNull { store.verseByGlobal(it) }
                val tokens = verses.map { ArabicText.words(it.text) }
                val norm = tokens.map { t -> t.map { ArabicText.normalize(it).replace(" ", "") } }
                val words = norm.map { n -> n.filter { it.isNotEmpty() } }
                val total = words.sumOf { it.size }
                val flat = arrayOfNulls<String>(total)
                val flatVerse = IntArray(total)
                var k = 0
                words.forEachIndexed { vi, ws -> ws.forEach { w -> flat[k] = w; flatVerse[k] = vi; k++ } }
                @Suppress("UNCHECKED_CAST")
                QuranCorpus(verses, tokens, norm, words, flat as Array<String>, flatVerse).also { instance = it }
            }
        }

        /** Spelling-insensitive key: drops alifs and the ta marbuta/ha difference, so "الصلوة" ≈ "الصلاة" and "الكتب" ≈ "الكتاب". */
        fun skeleton(word: String): String {
            val sb = StringBuilder(word.length)
            var w = word
            if (w.length > 4 && w.startsWith("ال")) w = w.substring(2)
            for ((i, c) in w.withIndex()) {
                when (c) {
                    'ا', 'ء' -> {}
                    // Long vowels are spelled differently in the Uthmani script: keep only a leading one.
                    'و', 'ي' -> if (i == 0) sb.append(c)
                    else -> sb.append(c)
                }
            }
            return sb.toString().ifEmpty { word }
        }
    }
}
