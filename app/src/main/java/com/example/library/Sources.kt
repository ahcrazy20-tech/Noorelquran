package com.example.library

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.GZIPInputStream

/** One authenticated occasion of revelation for a group of ayat. */
data class Sabab(val surah: Int, val ayat: List<Int>, val occasions: List<String>)

/**
 * Occasions of revelation from «صحيح أسباب النزول — دراسة حديثية» (Ibrahim Muhammad al-Ali), which keeps
 * only the authentic reports. Dataset: mostafaahmed97/asbab-al-nuzul-dataset (MIT), bundled in the APK.
 */
object AsbabStore {
    const val SOURCE = "صحيح أسباب النزول — إبراهيم محمد العلي"
    @Volatile private var all: List<Sabab>? = null
    private val lock = Mutex()

    suspend fun load(context: Context): List<Sabab> = all ?: lock.withLock {
        all ?: withContext(Dispatchers.IO) {
            val arr = JSONArray(context.assets.open("library/asbab_sahih.json").bufferedReader().use { it.readText() })
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val ay = o.getJSONArray("ayahs")
                val oc = o.getJSONArray("occasions")
                Sabab(o.getInt("surah"), (0 until ay.length()).map { ay.getInt(it) }, (0 until oc.length()).map { oc.getString(it).trim() })
            }
        }.also { all = it }
    }

    suspend fun forAyah(context: Context, surah: Int, ayah: Int): List<Sabab> =
        load(context).filter { it.surah == surah && ayah in it.ayat }

    suspend fun forSurah(context: Context, surah: Int): List<Sabab> = load(context).filter { it.surah == surah }
}

/** A hadith with its collection, number and grade. */
data class Hadith(val id: String, val book: String, val number: String, val grade: String, val text: String)

/**
 * Sahih and hasan hadith that quote an ayah (in the hadith the ayah is marked as Quran or introduced by
 * «قرأ / تلا / أنزل الله / نزلت…»). Bukhari and Muslim count as sahih; for the Sunan only hadith that
 * al-Albani graded sahih or hasan are kept, and the grade is always shown.
 * Built from fawazahmed0/hadith-api (public domain) and bundled in the APK.
 */
object HadithStore {
    const val SOURCE = "الكتب الستة — البخاري ومسلم وأحاديث السنن الصحيحة والحسنة بتحكيم الألباني"
    @Volatile private var data: Pair<Map<String, Hadith>, Map<String, List<String>>>? = null
    private val lock = Mutex()

    private suspend fun load(context: Context) = data ?: lock.withLock {
        data ?: withContext(Dispatchers.IO) {
            val text = GZIPInputStream(context.assets.open("library/ayah_hadith.json.gz")).bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val h = root.getJSONObject("h")
            val hadith = HashMap<String, Hadith>(h.length() * 2)
            h.keys().forEach { id ->
                val o = h.getJSONObject(id)
                hadith[id] = Hadith(id, o.getString("b"), o.optString("n"), o.getString("g"), o.getString("t"))
            }
            val a = root.getJSONObject("a")
            val links = HashMap<String, List<String>>(a.length() * 2)
            a.keys().forEach { k ->
                val arr = a.getJSONArray(k)
                links[k] = (0 until arr.length()).map { arr.getString(it) }
            }
            hadith to links
        }.also { data = it }
    }

    suspend fun forAyah(context: Context, surah: Int, ayah: Int): List<Hadith> {
        val (h, links) = load(context)
        return links["$surah:$ayah"].orEmpty().mapNotNull { h[it] }
    }

    suspend fun ayatWithHadith(context: Context): Set<String> = load(context).second.keys
}
