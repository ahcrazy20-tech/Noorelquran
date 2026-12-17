package com.example.data.quran

import android.content.Context
import android.util.Log
import com.example.data.prefs.TafsirSource
import com.example.domain.ArabicText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

/** One ayah of the bundled Uthmani text (Hafs), with its Madinah-mushaf position. */
data class QuranVerse(
    val surah: Int,
    val ayah: Int,
    val globalNumber: Int,
    val page: Int,
    val juz: Int,
    val hizbQuarter: Int,
    val sajda: Boolean,
    val text: String
)

data class SearchHit(val verse: QuranVerse)

/**
 * The whole Quran text ships inside the APK (assets/quran_uthmani.tsv), so reading, page view,
 * search and recitation practice work fully offline from the very first launch.
 * Tafsir is downloaded per surah on demand and cached on disk.
 */
class QuranTextStore private constructor(private val context: Context) {

    @Volatile
    private var verses: List<QuranVerse> = emptyList()
    private var bySurah: Map<Int, List<QuranVerse>> = emptyMap()
    private var byPage: Map<Int, List<QuranVerse>> = emptyMap()
    private var normalizedTexts: List<String>? = null
    private val loadMutex = Mutex()

    private val httpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    val isLoaded: Boolean get() = verses.isNotEmpty()

    fun verseByGlobal(number: Int): QuranVerse? = verses.getOrNull(number - 1)

    val totalVerses: Int get() = verses.size

    suspend fun ensureLoaded() {
        if (verses.isNotEmpty()) return
        loadMutex.withLock {
            if (verses.isNotEmpty()) return
            withContext(Dispatchers.IO) {
                val list = ArrayList<QuranVerse>(6236)
                context.assets.open(ASSET_NAME).bufferedReader(Charsets.UTF_8).useLines { lines ->
                    var global = 0
                    lines.forEach { line ->
                        if (line.isBlank()) return@forEach
                        val p = line.split('\t', limit = 7)
                        if (p.size < 7) return@forEach
                        global++
                        val surah = p[0].toInt()
                        val ayah = p[1].toInt()
                        list.add(
                            QuranVerse(
                                surah = surah,
                                ayah = ayah,
                                globalNumber = global,
                                page = p[2].toInt(),
                                juz = p[3].toInt(),
                                hizbQuarter = p[4].toInt(),
                                sajda = p[5] == "1",
                                text = ArabicText.stripLeadingBasmalah(p[6], surah, ayah)
                            )
                        )
                    }
                }
                bySurah = list.groupBy { it.surah }
                byPage = list.groupBy { it.page }
                verses = list
            }
        }
    }

    fun surah(number: Int): List<QuranVerse> = bySurah[number].orEmpty()

    fun page(number: Int): List<QuranVerse> = byPage[number].orEmpty()

    fun verse(surah: Int, ayah: Int): QuranVerse? = bySurah[surah]?.getOrNull(ayah - 1)

    /** First ayah of each juz (30 entries, in order). */
    fun juzStarts(): List<QuranVerse> = verses.distinctBy { it.juz }

    /** First ayah of each hizb quarter (240 entries, in order) — the classic "arba'" index of the huffaz. */
    fun quarterStarts(): List<QuranVerse> = verses.distinctBy { it.hizbQuarter }

    fun firstPageOfSurah(surah: Int): Int = bySurah[surah]?.firstOrNull()?.page ?: 1

    /** Diacritics-insensitive search over the whole Quran. */
    suspend fun search(query: String, limit: Int = 300): List<QuranVerse> = withContext(Dispatchers.Default) {
        ensureLoaded()
        val q = ArabicText.normalize(query)
        if (q.length < 2) return@withContext emptyList()
        val normalized = normalizedTexts ?: verses.map { ArabicText.normalize(it.text) }.also { normalizedTexts = it }
        val hits = ArrayList<QuranVerse>()
        for (i in normalized.indices) {
            if (normalized[i].contains(q)) {
                hits.add(verses[i])
                if (hits.size >= limit) break
            }
        }
        hits
    }

    // ---------------- TAFSIR ----------------

    private fun tafsirFile(source: TafsirSource, surah: Int): File =
        File(File(context.filesDir, "tafsir/${source.slug}"), "$surah.json")

    fun hasTafsirCached(source: TafsirSource, surah: Int): Boolean = tafsirFile(source, surah).exists()

    fun cachedTafsirCount(source: TafsirSource): Int =
        File(context.filesDir, "tafsir/${source.slug}").listFiles()?.count { it.name.endsWith(".json") } ?: 0

    /** Returns tafsir texts indexed by ayah number (1-based), or null when offline and not cached. */
    suspend fun tafsirForSurah(source: TafsirSource, surah: Int): Map<Int, String>? = withContext(Dispatchers.IO) {
        val file = tafsirFile(source, surah)
        val json = if (file.exists()) {
            runCatching { file.readText() }.getOrNull()
        } else {
            downloadTafsir(source, surah)?.also { body ->
                runCatching {
                    file.parentFile?.mkdirs()
                    val tmp = File(file.parentFile, "${file.name}.tmp")
                    tmp.writeText(body)
                    if (!tmp.renameTo(file)) tmp.delete()
                }
            }
        } ?: return@withContext null
        runCatching {
            val arr = JSONArray(json)
            buildMap {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    put(o.optInt("ayah", i + 1), o.optString("text", "").trim())
                }
            }
        }.getOrNull()
    }

    private fun downloadTafsir(source: TafsirSource, surah: Int): String? = try {
        val request = Request.Builder().url("$TAFSIR_BASE/${source.slug}/$surah.json").get().build()
        httpClient.newCall(request).execute().use { response ->
            if (!response.isSuccessful) null else response.body?.string()?.takeIf { it.startsWith("[") }
        }
    } catch (e: Exception) {
        Log.w(TAG, "Tafsir download failed for ${source.slug}/$surah: ${e.message}")
        null
    }

    /** Downloads the whole tafsir for offline use. Returns the number of surahs available. */
    suspend fun downloadAllTafsir(source: TafsirSource, onProgress: (Int) -> Unit): Int {
        var ok = 0
        for (s in 1..114) {
            if (tafsirForSurah(source, s) != null) ok++
            onProgress(s)
        }
        return ok
    }

    companion object {
        private const val TAG = "QuranTextStore"
        private const val ASSET_NAME = "quran_uthmani.tsv"
        private const val TAFSIR_BASE = "https://raw.githubusercontent.com/spa5k/tafsir_api/main/tafsir"

        @Volatile
        private var instance: QuranTextStore? = null

        fun get(context: Context): QuranTextStore =
            instance ?: synchronized(this) {
                instance ?: QuranTextStore(context.applicationContext).also { instance = it }
            }
    }
}
