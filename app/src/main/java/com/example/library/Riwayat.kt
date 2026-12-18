package com.example.library

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * A riwayah other than Hafs. The text is the King Fahd Complex edition (converted to standard Unicode,
 * numbered like Hafs so ayat line up), from fawazahmed0/quran-api (public domain).
 * [mp3QuranIds] are the matching riwayah ids on mp3quran.net, to list its reciters.
 */
enum class RiwayaEdition(val arabicName: String, val reader: String, val edition: String, val mp3QuranIds: Set<Int>) {
    WARSH("ورش عن نافع", "نافع المدني", "ara-quranwarsh", setOf(2, 10, 18)),
    QALOON("قالون عن نافع", "نافع المدني", "ara-quranqaloon", setOf(5, 8)),
    DOORI("الدوري عن أبي عمرو", "أبو عمرو البصري", "ara-qurandoori", setOf(13)),
    SOOSI("السوسي عن أبي عمرو", "أبو عمرو البصري", "ara-quransoosi", setOf(7)),
    BAZZI("البزي عن ابن كثير", "ابن كثير المكي", "ara-quranbazzi", setOf(4, 11)),
    QUNBUL("قنبل عن ابن كثير", "ابن كثير المكي", "ara-quranqumbul", setOf(6, 11)),
    SHUBA("شعبة عن عاصم", "عاصم الكوفي", "ara-quranshouba", setOf(15))
}

class RiwayatStore private constructor(private val context: Context) {
    private val http by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).build() }
    private val lock = Mutex()
    private val loaded = HashMap<RiwayaEdition, Map<Int, List<String>>>()

    private fun file(e: RiwayaEdition) = File(File(context.filesDir, "riwayat"), "${e.edition}.json")

    fun isDownloaded(e: RiwayaEdition) = file(e).exists()

    fun delete(e: RiwayaEdition) { file(e).delete(); synchronized(loaded) { loaded.remove(e) } }

    /** Ayat of [surah] in [e] (index 0 = ayah 1), downloading the edition (~2 MB) the first time. */
    suspend fun surah(e: RiwayaEdition, surah: Int): List<String>? = load(e)?.get(surah)

    private suspend fun load(e: RiwayaEdition): Map<Int, List<String>>? = synchronized(loaded) { loaded[e] } ?: lock.withLock {
        synchronized(loaded) { loaded[e] }?.let { return@withLock it }
        withContext(Dispatchers.IO) {
            val f = file(e)
            val body = if (f.exists()) runCatching { f.readText() }.getOrNull() else runCatching {
                http.newCall(Request.Builder().url("$BASE/${e.edition}.min.json").get().build()).execute().use { r ->
                    if (r.isSuccessful) r.body?.string() else null
                }
            }.getOrNull()?.also { text ->
                f.parentFile?.mkdirs()
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(f)) tmp.delete()
            }
            body ?: return@withContext null
            runCatching {
                val arr = JSONObject(body).getJSONArray("quran")
                val out = HashMap<Int, MutableList<String>>()
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    out.getOrPut(o.getInt("chapter")) { ArrayList() }.add(o.getString("text").trim())
                }
                out as Map<Int, List<String>>
            }.getOrNull()?.also { m -> synchronized(loaded) { loaded[e] = m } }
        }
    }

    companion object {
        private const val BASE = "https://raw.githubusercontent.com/fawazahmed0/quran-api/1/editions"
        @Volatile private var instance: RiwayatStore? = null
        fun get(context: Context): RiwayatStore = instance ?: synchronized(this) {
            instance ?: RiwayatStore(context.applicationContext).also { instance = it }
        }
    }
}
