package com.example.library

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.File
import java.util.concurrent.TimeUnit

/** What a book explains: shown as separate sections of the ayah study sheet. */
enum class BookKind(val arabicName: String) {
    TAFSIR("التفسير"),
    IRAB("الإعراب"),
    GHARIB("غريب الكلمات"),
    TADABBUR("تدبّر وعمل"),
    QIRAAT("القراءات")
}

/**
 * A classical book, verse by verse, from the open spa5k/tafsir_api (the texts published on Quran.com).
 * Each surah is a small JSON file downloaded once and kept on the phone.
 */
data class Book(
    val slug: String,
    val title: String,
    val author: String,
    val kind: BookKind,
    /** Rough size of the whole book, for the download button. */
    val approxMb: Int
)

object Books {
    val all: List<Book> = listOf(
        // Tafsir
        Book("ar-tafsir-muyassar", "التفسير الميسر", "نخبة من العلماء — مجمع الملك فهد", BookKind.TAFSIR, 2),
        Book("ar-tafsir-al-mukhtasar", "المختصر في التفسير", "مركز تفسير للدراسات القرآنية", BookKind.TAFSIR, 2),
        Book("ar-tafseer-al-saddi", "تفسير السعدي", "عبد الرحمن بن ناصر السعدي", BookKind.TAFSIR, 7),
        Book("ar-tafsir-al-jalalayn", "تفسير الجلالين", "المحلي والسيوطي", BookKind.TAFSIR, 3),
        Book("ar-tafsir-ibn-kathir", "تفسير ابن كثير", "الحافظ ابن كثير", BookKind.TAFSIR, 75),
        Book("ar-tafsir-al-tabari", "تفسير الطبري", "ابن جرير الطبري", BookKind.TAFSIR, 90),
        Book("ar-tafseer-al-qurtubi", "تفسير القرطبي", "أبو عبد الله القرطبي", BookKind.TAFSIR, 75),
        Book("ar-tafsir-al-baghawi", "تفسير البغوي", "الحسين بن مسعود البغوي", BookKind.TAFSIR, 45),
        Book("ar-tafseer-tahrir-al-tanwir", "التحرير والتنوير", "محمد الطاهر ابن عاشور", BookKind.TAFSIR, 80),
        Book("ar-tafsir-al-wasit", "التفسير الوسيط", "محمد سيد طنطاوي", BookKind.TAFSIR, 25),
        Book("adwa-al-bayan", "أضواء البيان", "محمد الأمين الشنقيطي", BookKind.TAFSIR, 10),
        Book("fath-al-qadir-al-shawkani", "فتح القدير", "محمد بن علي الشوكاني", BookKind.TAFSIR, 70),
        Book("al-wajiz-wahidi", "الوجيز", "أبو الحسن الواحدي", BookKind.TAFSIR, 3),
        Book("tafsir-al-baydawi", "تفسير البيضاوي", "ناصر الدين البيضاوي", BookKind.TAFSIR, 13),
        Book("tafsir-al-nasafi", "تفسير النسفي", "أبو البركات النسفي", BookKind.TAFSIR, 10),
        // Language and study
        Book("al-i-rab-al-muyassar", "الإعراب الميسر", "", BookKind.IRAB, 7),
        Book("i-rab-al-quran-li-al-darwish", "إعراب القرآن وبيانه", "محيي الدين درويش", BookKind.IRAB, 20),
        Book("al-jadwal-fi-i-rab-al-quran", "الجدول في إعراب القرآن", "محمود صافي", BookKind.IRAB, 14),
        Book("al-muyassar-fi-al-gharib", "الميسر في غريب القرآن", "", BookKind.GHARIB, 1),
        Book("asseraj-fi-bayan-gharib-alquran", "السراج في بيان غريب القرآن", "محمد بن عبد العزيز الخضيري", BookKind.GHARIB, 13),
        Book("tadabbur-wa-amal", "تدبّر وعمل", "مركز تدبر", BookKind.TADABBUR, 25),
        Book("al-qira-at-al-mawsoo-ah-al-qur-aniyyah", "القراءات — الموسوعة القرآنية", "إبراهيم الأبياري", BookKind.QIRAAT, 2)
    )

    fun bySlug(slug: String): Book? = all.firstOrNull { it.slug == slug }
    fun ofKind(kind: BookKind): List<Book> = all.filter { it.kind == kind }
    fun default(kind: BookKind): Book = ofKind(kind).first()
}

/** One entry of a book. Some books explain several ayat at once: [fromAyah]..[toAyah] share one text. */
data class BookEntry(val book: Book, val surah: Int, val fromAyah: Int, val toAyah: Int, val text: String)

class BookStore private constructor(private val context: Context) {

    private val http by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build()
    }
    private val memory = object : LinkedHashMap<String, Map<Int, String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Map<Int, String>>?): Boolean = size > 12
    }

    private fun file(slug: String, surah: Int) = File(File(context.filesDir, "books/$slug"), "$surah.json")

    fun isCached(slug: String, surah: Int): Boolean = file(slug, surah).exists()

    fun cachedSurahs(slug: String): Int = File(context.filesDir, "books/$slug").listFiles()?.count { it.name.endsWith(".json") } ?: 0

    fun cachedBytes(slug: String): Long = File(context.filesDir, "books/$slug").listFiles()?.sumOf { it.length() } ?: 0L

    fun delete(slug: String) {
        File(context.filesDir, "books/$slug").deleteRecursively()
        synchronized(memory) { memory.keys.removeAll { it.startsWith("$slug/") } }
    }

    /** Texts of [slug] for [surah] by ayah number, or null when offline and not downloaded yet. */
    suspend fun surah(slug: String, surah: Int): Map<Int, String>? = withContext(Dispatchers.IO) {
        val key = "$slug/$surah"
        synchronized(memory) { memory[key] }?.let { return@withContext it }
        val f = file(slug, surah)
        val body = if (f.exists()) runCatching { f.readText() }.getOrNull() else download(slug, surah)?.also { text ->
            runCatching {
                f.parentFile?.mkdirs()
                val tmp = File(f.parentFile, f.name + ".tmp")
                tmp.writeText(text)
                if (!tmp.renameTo(f)) tmp.delete()
            }
        }
        val parsed = body?.let { parse(it) } ?: return@withContext null
        synchronized(memory) { memory[key] = parsed }
        parsed
    }

    /** The entry for one ayah, with the range of ayat that share the same text. */
    suspend fun entry(book: Book, surah: Int, ayah: Int): BookEntry? {
        val map = surah(book.slug, surah) ?: return null
        val text = map[ayah]?.trim().orEmpty()
        if (text.isBlank()) return BookEntry(book, surah, ayah, ayah, "")
        var from = ayah
        while (map[from - 1]?.trim() == text) from--
        var to = ayah
        while (map[to + 1]?.trim() == text) to++
        return BookEntry(book, surah, from, to, text)
    }

    /** Downloads the whole book for offline use; [onProgress] gets 1..114. Returns surahs available. */
    suspend fun downloadAll(slug: String, onProgress: (Int) -> Unit): Int {
        var ok = 0
        for (s in 1..114) {
            if (surah(slug, s) != null) ok++
            onProgress(s)
        }
        return ok
    }

    private fun parse(json: String): Map<Int, String>? = runCatching {
        val arr = JSONArray(json)
        buildMap {
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                put(o.optInt("ayah", i + 1), o.optString("text", ""))
            }
        }
    }.getOrNull()

    private fun download(slug: String, surah: Int): String? = try {
        val req = Request.Builder().url("$BASE/$slug/$surah.json").get().build()
        http.newCall(req).execute().use { r -> if (!r.isSuccessful) null else r.body?.string()?.takeIf { it.trimStart().startsWith("[") } }
    } catch (e: Exception) {
        Log.w("BookStore", "download $slug/$surah failed: ${e.message}")
        null
    }

    companion object {
        private const val BASE = "https://raw.githubusercontent.com/spa5k/tafsir_api/main/tafsir"
        @Volatile private var instance: BookStore? = null
        fun get(context: Context): BookStore = instance ?: synchronized(this) {
            instance ?: BookStore(context.applicationContext).also { instance = it }
        }
    }
}
