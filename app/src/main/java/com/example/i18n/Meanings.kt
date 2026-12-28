package com.example.i18n

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.example.data.local.QuranStaticCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

/** A translation of the meanings of the Quran. [id] is its number at Quran.com, [arabicName] the Arabic name of its language. */
class Meaning(val id: Int, val language: String, val arabicName: String, val translator: String) {
    val name: String get() = "$language • $translator"
}

/**
 * The meanings of the Quran in other languages. When one is chosen it takes the place of the Arabic tafsir under the ayat.
 * A translation comes once from Quran.com, whole, and is then read from the phone.
 */
object Meanings {
    private const val TAG = "Meanings"
    private const val PREFS = "noor_language"
    private const val KEY = "meaning"
    private const val AYAT = 6236
    private const val WEEK = 7 * 86_400_000L
    private val refreshed = java.util.Collections.synchronizedSet(HashSet<Int>())
    internal var base = "https://api.quran.com/api/v4/quran/translations"

    val all = listOf(
        Meaning(20, "English", "الإنجليزية", "Saheeh International"), Meaning(85, "English", "الإنجليزية", "Abdel Haleem"),
        Meaning(203, "English", "الإنجليزية", "Al-Hilali & Khan"), Meaning(84, "English", "الإنجليزية", "Taqi Usmani"), Meaning(19, "English", "الإنجليزية", "Pickthall"),
        Meaning(31, "Français", "الفرنسية", "Muhammad Hamidullah"), Meaning(779, "Français", "الفرنسية", "Rashid Maash"),
        Meaning(27, "Deutsch", "الألمانية", "Bubenheim & Nadeem"), Meaning(208, "Deutsch", "الألمانية", "Abu Reda"),
        Meaning(83, "Español", "الإسبانية", "Isa Garcia"), Meaning(153, "Italiano", "الإيطالية", "Hamza Piccardo"),
        Meaning(103, "Português", "البرتغالية", "Helmi Nasr"), Meaning(144, "Nederlands", "الهولندية", "Sofian Siregar"),
        Meaning(77, "Türkçe", "التركية", "Diyanet"), Meaning(210, "Türkçe", "التركية", "Dar Al-Salam"),
        Meaning(54, "اردو", "الأردية", "محمد جوناگڑھی"), Meaning(234, "اردو", "الأردية", "فتح محمد جالندھری"),
        Meaning(135, "فارسی", "الفارسية", "IslamHouse"), Meaning(785, "دری", "الدرية", "بدخشانی"), Meaning(118, "پښتو", "البشتو", "زکریا عبدالسلام"),
        Meaning(33, "Bahasa Indonesia", "الإندونيسية", "Kementerian Agama"), Meaning(39, "Bahasa Melayu", "الماليزية", "Basmeih"),
        Meaning(161, "বাংলা", "البنغالية", "Taisirul Quran"), Meaning(213, "বাংলা", "البنغالية", "Abu Bakr Zakaria"),
        Meaning(122, "हिन्दी", "الهندية", "Azizul Haque al-Umari"), Meaning(229, "தமிழ்", "التاميلية", "Omar Sharif"),
        Meaning(80, "മലയാളം", "المليالم", "Karakunnu & Elayavoor"), Meaning(227, "తెలుగు", "التيلوغو", "Abder-Rahim"),
        Meaning(225, "ગુજરાતી", "الغوجاراتية", "Rabila Al-Umry"), Meaning(226, "मराठी", "الماراثية", "Shafi’i Ansari"), Meaning(108, "नेपाली", "النيبالية", "Ahl Al-Hadith Nepal"),
        Meaning(228, "සිංහල", "السنهالية", "Ruwwad Center"), Meaning(238, "سنڌي", "السندية", "تاج محمود امروٽي"),
        Meaning(45, "Русский", "الروسية", "Эльмир Кулиев"), Meaning(79, "Русский", "الروسية", "Абу Адель"), Meaning(217, "Українська", "الأوكرانية", "Якубович"),
        Meaning(222, "Қазақша", "الكازاخية", "Халифа Алтай"), Meaning(101, "Ўзбекча", "الأوزبكية", "Алоуддин Мансур"), Meaning(74, "Тоҷикӣ", "الطاجيكية", "Оятӣ"),
        Meaning(53, "Татарча", "التترية", "Tatar"), Meaning(75, "Azərbaycanca", "الأذربيجانية", "Alikhan Musayev"),
        Meaning(126, "Bosanski", "البوسنية", "Besim Korkut"), Meaning(88, "Shqip", "الألبانية", "Hasan Efendi Nahi"), Meaning(237, "Български", "البلغارية", "Теофанов"),
        Meaning(44, "Română", "الرومانية", "George Grigore"), Meaning(42, "Polski", "البولندية", "Józef Bielawski"), Meaning(26, "Čeština", "التشيكية", "Czech"),
        Meaning(48, "Svenska", "السويدية", "Knut Bernström"), Meaning(41, "Norsk", "النرويجية", "Norwegian"), Meaning(30, "Suomi", "الفنلندية", "Finnish"),
        Meaning(56, "中文", "الصينية", "马坚"), Meaning(218, "日本語", "اليابانية", "Saeed Sato"), Meaning(219, "한국어", "الكورية", "Hamed Choi"),
        Meaning(220, "Tiếng Việt", "الفيتنامية", "Ruwwad Center"), Meaning(51, "ไทย", "التايلاندية", "King Fahd Complex"), Meaning(128, "ខ្មែរ", "الخميرية", "Cambodian Muslim Community"),
        Meaning(211, "Tagalog", "التاغالوغية", "Dar Al-Salam"), Meaning(143, "کوردی", "الكردية", "محمد صالح باموکی"), Meaning(76, "ئۇيغۇرچە", "الأويغورية", "مۇھەممەد سالىھ"),
        Meaning(32, "Hausa", "الهوسا", "Abubakar Gumi"), Meaning(49, "Kiswahili", "السواحيلية", "Al-Barwani"), Meaning(46, "Soomaali", "الصومالية", "Mahmud Abduh"),
        Meaning(87, "አማርኛ", "الأمهرية", "Sadiq & Sani"), Meaning(111, "Afaan Oromoo", "الأورومو", "Ghali Apapur"), Meaning(125, "Yorùbá", "اليوروبا", "Mikael Aykyuni"),
        Meaning(236, "Tamaziɣt", "الأمازيغية", "Ramdane At Mansour"), Meaning(86, "ދިވެހި", "الديفيهي", "President’s Office"), Meaning(233, "עברית", "العبرية", "Dar Al-Salam")
    )

    var chosen by mutableStateOf<Meaning?>(null)
        private set
    /** The one that is on its way from the internet. */
    var coming by mutableStateOf<Meaning?>(null)
        private set

    @Volatile private var lines: List<String> = emptyList()
    private val starts by lazy { QuranStaticCatalog.allSurahs.sortedBy { it.number }.runningFold(0) { a, s -> a + s.ayahCount } }
    private val client by lazy { OkHttpClient.Builder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build() }

    private fun file(context: Context, id: Int) = File(context.filesDir, "meanings/$id.txt")
    fun kept(context: Context, m: Meaning) = file(context, m.id).exists()

    /** What stands under the ayat now: the translation, or the Arabic tafsir called [tafsir]. */
    fun nameOr(tafsir: String): String = chosen?.name ?: tafsir

    fun load(context: Context) {
        val id = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY, 0)
        if (chosen?.id == id || (id == 0 && chosen == null)) return
        chosen = all.firstOrNull { it.id == id }
        lines = emptyList()
    }

    /** Back to the Arabic tafsir. */
    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY).apply()
        chosen = null; lines = emptyList()
    }

    /** false: it could not be read or downloaded, and what was chosen before stays. */
    suspend fun choose(context: Context, m: Meaning): Boolean {
        coming = m
        val got = try { withContext(Dispatchers.IO) { read(context, m) } } finally { coming = null }
        if (got.size != AYAT) return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY, m.id).apply()
        lines = got; chosen = m
        return true
    }

    private fun read(context: Context, m: Meaning): List<String> {
        val f = file(context, m.id)
        if (f.exists()) runCatching { f.readLines() }.getOrNull()?.takeIf { it.size == AYAT }?.let { kept ->
            // Quran.com asks that a copy is not kept over a week: a new one comes behind the reader's back, for the next time.
            if (System.currentTimeMillis() - f.lastModified() > WEEK && refreshed.add(m.id)) Thread { download(context, m) }.apply { isDaemon = true }.start()
            return kept
        }
        return download(context, m)
    }

    private fun download(context: Context, m: Meaning): List<String> {
        val f = file(context, m.id)
        return try {
            val body = client.newCall(Request.Builder().url("$base/${m.id}").build()).execute().use { r -> if (r.isSuccessful) r.body?.string() else null } ?: return emptyList()
            val got = parse(body)
            if (got.size == AYAT) {
                f.parentFile?.mkdirs()
                val part = File(f.path + ".part")
                part.writeText(got.joinToString("\n"))
                if (!part.renameTo(f)) part.delete()
            }
            got
        } catch (e: Exception) {
            Log.w(TAG, "The translation ${m.id} did not come: ${e.message}")
            emptyList()
        }
    }

    internal fun parse(body: String): List<String> {
        val a = JSONObject(body).getJSONArray("translations")
        return List(a.length()) { clean(a.getJSONObject(it).getString("text")) }
    }

    /** The numbers of footnotes and the marks of web pages do not belong to the text. */
    internal fun clean(s: String): String = s.replace(Regex("<sup[^>]*>.*?</sup>"), "").replace(Regex("<[^>]+>"), "")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&lt;", "<").replace("&gt;", ">").replace("&nbsp;", " ").replace("&amp;", "&")
        .replace(Regex("\\s+"), " ").trim()

    /** The meanings of a surah by ayah, or null when none is chosen or it cannot be read now. */
    suspend fun surah(context: Context, surah: Int): Map<Int, String>? {
        val m = chosen ?: return null
        val all = lines.ifEmpty { withContext(Dispatchers.IO) { read(context, m) }.also { if (it.size == AYAT && chosen === m) lines = it } }
        if (all.size != AYAT || surah !in 1..114) return null
        val from = starts[surah - 1]
        return (from until starts[surah]).associate { it - from + 1 to all[it] }
    }
}
