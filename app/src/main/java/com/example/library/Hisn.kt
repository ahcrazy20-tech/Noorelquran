package com.example.library

import android.content.Context
import com.example.domain.ArabicText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.util.Calendar

/** One dhikr: its words, how many times it is said, and where it is narrated. */
data class HisnZekr(val key: String, val text: String, val count: Int, val source: String)

data class HisnChapter(val id: String, val title: String, val group: String, val items: List<HisnZekr>) {
    /** How far the chapter is done today, 0..1. */
    fun progress(counters: Map<String, Int>): Float = items.count { (counters[it.key] ?: 0) >= it.count } / items.size.toFloat()
}

/**
 * The whole of «حصن المسلم» (Said al-Qahtani). The words were taken from the npm package "noobot-islam", as approved by
 * the owner of the app; the ayat quoted in it were replaced with the mushaf text of the app.
 */
object Hisn {
    const val MORNING = "h26"
    const val EVENING = "h27"
    const val SLEEP = "h28"
    const val AFTER_PRAYER = "h24"

    /** Counters of these adhkar start with this, among the daily counters. */
    const val PREFIX = "hisn."

    @Volatile private var all: List<HisnChapter>? = null
    private val lock = Mutex()

    suspend fun load(context: Context): List<HisnChapter> = all ?: lock.withLock {
        all ?: withContext(Dispatchers.IO) { parse(context.assets.open("library/hisn.json").bufferedReader().use { it.readText() }) }.also { all = it }
    }

    internal fun parse(json: String): List<HisnChapter> {
        val arr = JSONArray(json)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val items = o.getJSONArray("i")
            val id = o.getString("id")
            HisnChapter(id, o.getString("t"), o.getString("g"), (0 until items.length()).map { j ->
                items.getJSONObject(j).let { HisnZekr("$PREFIX$id.$j", it.getString("z"), it.getInt("n"), it.optString("r")) }
            })
        }
    }

    /** The chapter that fits the hour: morning, evening from the afternoon on, sleep late at night. */
    fun forNow(hour: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): String = when (hour) { in 3..13 -> MORNING; in 14..20 -> EVENING; else -> SLEEP }

    /** Chapters whose title has the words come first, then those that have them inside a dhikr. */
    fun search(chapters: List<HisnChapter>, query: String): List<HisnChapter> {
        val words = ArabicText.normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return chapters
        fun has(text: String) = ArabicText.normalize(text).let { t -> words.all { it in t } }
        val titled = chapters.filter { has(it.title) }
        return titled + chapters.filter { c -> c !in titled && c.items.any { has(it.text) } }
    }
}

/** The chapters the user starred. */
class HisnStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_hisn", Context.MODE_PRIVATE)
    private val _favourites = MutableStateFlow(prefs.getStringSet("favourites", null)?.toSet() ?: emptySet())
    val favourites: StateFlow<Set<String>> = _favourites.asStateFlow()

    fun toggle(id: String) {
        _favourites.value = if (id in _favourites.value) _favourites.value - id else _favourites.value + id
        prefs.edit().putStringSet("favourites", _favourites.value).apply()
    }

    companion object {
        @Volatile private var instance: HisnStore? = null
        fun get(context: Context): HisnStore = instance ?: synchronized(this) { instance ?: HisnStore(context.applicationContext).also { instance = it } }
    }
}
