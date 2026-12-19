package com.example.deep

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** Settings of the v3.4 features (look, motion, accessibility and the lock-screen countdown). */
data class DeepSettings(
    /** App colours follow the time of day (dawn, morning, sunset, night). */
    val timeOfDayColors: Boolean = true,
    /** Light vibrations at sajdah ayat, page turns and milestones. */
    val haptics: Boolean = true,
    /** Live countdown to the next prayer on the lock screen / Now Bar (Android 16 Live Updates). */
    val livePrayerCountdown: Boolean = true,
    /** Minutes before the adhan at which the live countdown appears. */
    val liveMinutesBefore: Int = 45,
    /** Large text, high contrast and spoken descriptions for blind and low-vision readers. */
    val accessibleMode: Boolean = false,
    val accessibleFontScale: Float = 1.6f
)

class DeepSettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<DeepSettings> = _settings.asStateFlow()
    val current: DeepSettings get() = _settings.value

    fun update(transform: (DeepSettings) -> DeepSettings) {
        val s = transform(_settings.value)
        _settings.value = s
        prefs.edit()
            .putBoolean("tod", s.timeOfDayColors)
            .putBoolean("haptics", s.haptics)
            .putBoolean("live", s.livePrayerCountdown)
            .putInt("live_min", s.liveMinutesBefore)
            .putBoolean("a11y", s.accessibleMode)
            .putFloat("a11y_scale", s.accessibleFontScale)
            .apply()
    }

    private fun load() = DeepSettings(
        timeOfDayColors = prefs.getBoolean("tod", true),
        haptics = prefs.getBoolean("haptics", true),
        livePrayerCountdown = prefs.getBoolean("live", true),
        liveMinutesBefore = prefs.getInt("live_min", 45),
        accessibleMode = prefs.getBoolean("a11y", false),
        accessibleFontScale = prefs.getFloat("a11y_scale", 1.6f)
    )

    companion object {
        const val PREFS = "noor_deep"
        @Volatile private var instance: DeepSettingsStore? = null
        fun get(context: Context): DeepSettingsStore = instance ?: synchronized(this) {
            instance ?: DeepSettingsStore(context.applicationContext).also { instance = it }
        }
    }
}

/** A word the user stumbled on while reviewing, with how often and when. */
data class WeakWord(val global: Int, val word: Int, val count: Int, val lastAt: Long)

/**
 * Where exactly the memorisation is weak: every stumble in the smart review is kept per word
 * (global ayah number + word index), so reviews and the weakness map can aim at those words.
 */
class WeakWordStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _words = MutableStateFlow(load())
    val words: StateFlow<Map<String, WeakWord>> = _words.asStateFlow()

    fun stumble(global: Int, word: Int, now: Long = System.currentTimeMillis()) {
        val key = "$global:$word"
        val old = _words.value[key]
        save(_words.value + (key to WeakWord(global, word, (old?.count ?: 0) + 1, now)))
    }

    /** A correct recall slowly heals a weak word. */
    fun recalled(global: Int, word: Int) {
        val key = "$global:$word"
        val old = _words.value[key] ?: return
        save(if (old.count <= 1) _words.value - key else _words.value + (key to old.copy(count = old.count - 1)))
    }

    fun clear() = save(emptyMap())

    fun forAyah(global: Int): Map<Int, Int> = _words.value.values.filter { it.global == global }.associate { it.word to it.count }

    /** Total stumbles per ayah (global number). */
    fun perAyah(): Map<Int, Int> = _words.value.values.groupBy { it.global }.mapValues { e -> e.value.sumOf { it.count } }

    private fun save(map: Map<String, WeakWord>) {
        _words.value = map
        val json = JSONObject()
        map.forEach { (k, w) -> json.put(k, JSONObject().put("c", w.count).put("t", w.lastAt)) }
        prefs.edit().putString("words", json.toString()).apply()
    }

    private fun load(): Map<String, WeakWord> = runCatching {
        val json = JSONObject(prefs.getString("words", "{}") ?: "{}")
        json.keys().asSequence().mapNotNull { k ->
            val parts = k.split(':')
            val o = json.getJSONObject(k)
            if (parts.size != 2) null else k to WeakWord(parts[0].toInt(), parts[1].toInt(), o.optInt("c", 1), o.optLong("t"))
        }.toMap()
    }.getOrDefault(emptyMap())

    companion object {
        const val PREFS = "noor_weak_words"
        @Volatile private var instance: WeakWordStore? = null
        fun get(context: Context): WeakWordStore = instance ?: synchronized(this) {
            instance ?: WeakWordStore(context.applicationContext).also { instance = it }
        }
    }
}

/** Two look-alike ayat the user mixed up, and how many times. */
data class Confusion(val a: Int, val b: Int, val count: Int, val lastAt: Long)

/** Mutashabihat the user actually confuses (from the "which surah?" drill), to review them first. */
class ConfusionStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _items = MutableStateFlow(load())
    val items: StateFlow<List<Confusion>> = _items.asStateFlow()

    fun add(correctGlobal: Int, chosenGlobal: Int, now: Long = System.currentTimeMillis()) {
        val a = minOf(correctGlobal, chosenGlobal)
        val b = maxOf(correctGlobal, chosenGlobal)
        val list = _items.value.toMutableList()
        val i = list.indexOfFirst { it.a == a && it.b == b }
        if (i >= 0) list[i] = list[i].copy(count = list[i].count + 1, lastAt = now) else list += Confusion(a, b, 1, now)
        save(list)
    }

    fun resolve(a: Int, b: Int) = save(_items.value.filterNot { it.a == minOf(a, b) && it.b == maxOf(a, b) })

    private fun save(list: List<Confusion>) {
        val sorted = list.sortedWith(compareByDescending<Confusion> { it.count }.thenByDescending { it.lastAt })
        _items.value = sorted
        val json = JSONObject()
        sorted.forEach { c -> json.put("${c.a}|${c.b}", JSONObject().put("c", c.count).put("t", c.lastAt)) }
        prefs.edit().putString("items", json.toString()).apply()
    }

    private fun load(): List<Confusion> = runCatching {
        val json = JSONObject(prefs.getString("items", "{}") ?: "{}")
        json.keys().asSequence().mapNotNull { k ->
            val p = k.split('|')
            val o = json.getJSONObject(k)
            if (p.size != 2) null else Confusion(p[0].toInt(), p[1].toInt(), o.optInt("c", 1), o.optLong("t"))
        }.sortedByDescending { it.count }.toList()
    }.getOrDefault(emptyList())

    companion object {
        const val PREFS = "noor_confusions"
        @Volatile private var instance: ConfusionStore? = null
        fun get(context: Context): ConfusionStore = instance ?: synchronized(this) {
            instance ?: ConfusionStore(context.applicationContext).also { instance = it }
        }
    }
}
