package com.example.data.remote

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** Where one ayah sits inside the full-surah recording, with the start/end of each of its words. */
class VerseTiming(
    val ayah: Int,
    val fromMs: Long,
    val toMs: Long,
    /** Flattened (wordIndex, startMs, endMs) triples, word index counted from 1. */
    private val words: LongArray
) {
    val wordCount: Int get() = words.size / 3

    /** The word being recited at [ms] (1-based), or 0 before the first word. */
    fun wordAt(ms: Long): Int {
        var current = 0
        var i = 0
        while (i + 2 < words.size) {
            if (ms >= words[i + 1]) current = words[i].toInt() else break
            i += 3
        }
        return current
    }

    /** Every word as (index from 1, start ms, end ms), in order. */
    fun wordSpans(): List<Triple<Int, Long, Long>> = (0 until words.size / 3).map { k ->
        Triple(words[k * 3].toInt(), words[k * 3 + 1], words[k * 3 + 2])
    }

    /** Start of word [index] (1-based), or the ayah start when unknown. */
    fun wordStart(index: Int): Long {
        var i = 0
        while (i + 2 < words.size) {
            if (words[i].toInt() == index) return words[i + 1]
            i += 3
        }
        return fromMs
    }
}

/** One surah of one reciter as a single continuous recording, with ayah and word timings. */
class SurahTimings(
    val qdcId: Int,
    val surah: Int,
    val audioUrl: String,
    val durationMs: Long,
    val verses: List<VerseTiming>
) {
    private val byAyah = verses.associateBy { it.ayah }

    fun verse(ayah: Int): VerseTiming? = byAyah[ayah]

    /** Ayah recited at [ms] of the recording (the last one that has started). */
    fun verseAt(ms: Long): VerseTiming? {
        if (verses.isEmpty()) return null
        var lo = 0
        var hi = verses.lastIndex
        var best = 0
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (verses[mid].fromMs <= ms) { best = mid; lo = mid + 1 } else hi = mid - 1
        }
        return verses[best]
    }

    /** Where playback of [ayah] should start: the very beginning for the first ayah (isti'adha/basmala). */
    fun startOf(ayah: Int): Long = if (ayah <= 1) 0L else verse(ayah)?.fromMs ?: 0L

    /** Where [ayah] ends, or null for the last ayah (play to the end of the file). */
    fun endOf(ayah: Int): Long? = if (ayah >= (verses.lastOrNull()?.ayah ?: 0)) null else verse(ayah + 1)?.fromMs ?: verse(ayah)?.toMs
}

/**
 * Full-surah recordings with per-ayah and per-word timings from Quran.com's public audio API.
 * Playing the surah file (instead of one file per ayah) gives a continuous, gapless recitation
 * exactly as the sheikh recorded it, and the timings still tell which ayah and word is being read.
 *
 * Timings are small JSON files cached forever in filesDir/recitation_timings/{qdcId}/{surah}.json.
 */
object RecitationTimings {
    private const val QDC = "https://api.qurancdn.com/api/qdc/audio/reciters/%d/audio_files?chapter=%d&segments=true"
    private const val V4 = "https://api.quran.com/api/v4/chapter_recitations/%d/%d?segments=true"

    private const val MP3 = "https://www.mp3quran.net/api/v3/ayat_timing?surah=%d&read=%d"

    /** Ids above this are recordings of mp3quran.net: this number plus the id of its "read". */
    const val MP3QURAN = 1_000_000

    private val memory = object : LinkedHashMap<String, SurahTimings>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SurahTimings>?) = size > 12
    }

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
    }

    private fun file(context: Context, qdcId: Int, surah: Int) =
        File(File(File(context.filesDir, "recitation_timings"), qdcId.toString()), "$surah.json")

    /** Cached timings only (memory or disk), never touches the network. */
    fun cached(context: Context, qdcId: Int, surah: Int): SurahTimings? {
        val key = "$qdcId:$surah"
        synchronized(memory) { memory[key] }?.let { return it }
        val f = file(context, qdcId, surah)
        if (!f.exists()) return null
        val parsed = runCatching { parse(qdcId, surah, f.readText()) }.getOrNull() ?: run { f.delete(); return null }
        synchronized(memory) { memory[key] = parsed }
        return parsed
    }

    /** Timings for [surah], downloading them once if needed. Null when offline and not cached. */
    suspend fun get(context: Context, qdcId: Int, surah: Int): SurahTimings? = withContext(Dispatchers.IO) {
        cached(context, qdcId, surah)?.let { return@withContext it }
        if (qdcId > MP3QURAN) return@withContext mp3quran(context, qdcId, surah)
        val body = fetch(QDC.format(java.util.Locale.US, qdcId, surah)) ?: fetch(V4.format(java.util.Locale.US, qdcId, surah)) ?: return@withContext null
        val parsed = runCatching { parse(qdcId, surah, body) }.getOrNull() ?: return@withContext null
        runCatching {
            val f = file(context, qdcId, surah)
            f.parentFile?.mkdirs()
            f.writeText(body)
        }
        synchronized(memory) { memory["$qdcId:$surah"] = parsed }
        parsed
    }

    /** Recordings of mp3quran.net: every ayah is timed, the words are not. Kept in the same shape as the others. */
    private fun mp3quran(context: Context, id: Int, surah: Int): SurahTimings? {
        val read = id - MP3QURAN
        val folder = com.example.data.local.Reciters.folderOf(read) ?: return null
        val body = fetch(MP3.format(java.util.Locale.US, surah, read)) ?: return null
        val json = runCatching { fromMp3quran(body, surah, folder + "/" + surah.toString().padStart(3, '0') + ".mp3") }.getOrNull() ?: return null
        val parsed = runCatching { parse(id, surah, json) }.getOrNull() ?: return null
        runCatching { file(context, id, surah).apply { parentFile?.mkdirs() }.writeText(json) }
        synchronized(memory) { memory["$id:$surah"] = parsed }
        return parsed
    }

    /** Null when an ayah is missing or out of order: such times would light the wrong ayah. */
    internal fun fromMp3quran(body: String, surah: Int, url: String): String? {
        val rows = JSONArray(body)
        val ayat = (0 until rows.length()).map { rows.getJSONObject(it) }.filter { it.optInt("ayah") > 0 }
        val count = com.example.data.local.QuranStaticCatalog.allSurahs[surah - 1].ayahCount
        if (ayat.size != count) return null
        ayat.forEachIndexed { i, a ->
            if (a.optInt("ayah") != i + 1 || a.optLong("end_time") <= a.optLong("start_time")) return null
            if (i > 0 && a.optLong("start_time") < ayat[i - 1].optLong("start_time")) return null
        }
        val verses = JSONArray()
        ayat.forEach { verses.put(JSONObject().put("verse_key", "$surah:${it.optInt("ayah")}").put("timestamp_from", it.optLong("start_time")).put("timestamp_to", it.optLong("end_time"))) }
        return JSONObject().put("audio_file", JSONObject().put("audio_url", url).put("timestamps", verses)).toString()
    }

    private fun fetch(url: String): String? = runCatching {
        http.newCall(Request.Builder().url(url).get().build()).execute().use { r ->
            if (r.isSuccessful) r.body?.string() else null
        }
    }.getOrNull()

    /** Accepts both the qdc shape (audio_files[0].verse_timings) and the v4 one (audio_file.timestamps). */
    internal fun parse(qdcId: Int, surah: Int, json: String): SurahTimings? {
        val root = JSONObject(json)
        val file = root.optJSONArray("audio_files")?.optJSONObject(0) ?: root.optJSONObject("audio_file") ?: return null
        val url = file.optString("audio_url").takeIf { it.startsWith("http") } ?: return null
        val list = file.optJSONArray("verse_timings") ?: file.optJSONArray("timestamps") ?: return null
        val verses = ArrayList<VerseTiming>(list.length())
        for (i in 0 until list.length()) {
            val o = list.optJSONObject(i) ?: continue
            val ayah = o.optString("verse_key").substringAfter(':').toIntOrNull() ?: continue
            verses += VerseTiming(ayah, o.optLong("timestamp_from"), o.optLong("timestamp_to"), words(o.optJSONArray("segments")))
        }
        if (verses.isEmpty()) return null
        verses.sortBy { it.ayah }
        val duration = file.optLong("duration").takeIf { it > 0 } ?: verses.last().toMs
        return SurahTimings(qdcId, surah, url, duration, verses)
    }

    private fun words(segments: JSONArray?): LongArray {
        if (segments == null) return LongArray(0)
        val out = ArrayList<Long>(segments.length() * 3)
        var lastWord = 0
        for (i in 0 until segments.length()) {
            val s = segments.optJSONArray(i) ?: continue
            if (s.length() < 3) continue // malformed entries like [1] appear in the data
            val w = s.optInt(0)
            if (w <= lastWord) continue
            out += w.toLong(); out += s.optLong(1); out += s.optLong(2)
            lastWord = w
        }
        return out.toLongArray()
    }
}
