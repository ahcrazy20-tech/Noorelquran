package com.example.data.khatmah

import android.content.Context
import com.example.data.quran.QuranVerse
import org.json.JSONArray
import org.json.JSONObject

/**
 * The fine-grained evidence behind the khatmah: seconds spent reading each page and the ayat really
 * heard on each page. Kept across app restarts so a page read or heard in two sittings still counts.
 */
class KhatmahTracker private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_khatmah_track", Context.MODE_PRIVATE)
    private val dwell = HashMap<Int, Long>()
    private val heard = HashMap<Int, MutableSet<Int>>()
    private var dwellDay = 0L

    init { load() }

    /** Reading time a page needs: about 3 s per 100 letters, at least 20 s and at most 75 s. */
    fun readingThresholdMs(pageVerses: List<QuranVerse>): Long {
        val letters = pageVerses.sumOf { v -> v.text.count { it.code in 0x0621..0x064A || it == 'ٱ' } }
        return (letters * 30L).coerceIn(20_000L, 75_000L)
    }

    @Synchronized fun dwellOf(page: Int): Long = dwell[page] ?: 0L

    /** Adds [ms] of reading time on [page] and returns the total (reset every day). */
    @Synchronized fun addDwell(page: Int, ms: Long, now: Long = System.currentTimeMillis()): Long {
        if (com.example.check.PhoneCheck.running) return 0L
        val day = epochDayOf(now)
        if (day != dwellDay) { dwell.clear(); dwellDay = day }
        val total = (dwell[page] ?: 0L) + ms
        dwell[page] = total
        save()
        return total
    }

    /**
     * Marks [v] as heard. Returns true when its page is now (almost) fully heard: every ayah, or all but
     * one on pages with more than 10 ayat.
     */
    @Synchronized fun markHeard(v: QuranVerse, pageVerses: List<QuranVerse>): Boolean {
        if (com.example.check.PhoneCheck.running) return false
        val set = heard.getOrPut(v.page) { HashSet() }
        set += v.globalNumber
        val ids = pageVerses.map { it.globalNumber }.toSet()
        val got = set.count { it in ids }
        val need = if (ids.size > 10) ids.size - 1 else ids.size
        val complete = got >= need
        if (complete) heard.remove(v.page)
        // Keep only the pages still in progress (a handful).
        if (heard.size > 40) heard.keys.sorted().take(heard.size - 40).forEach { heard.remove(it) }
        save()
        return complete
    }

    private fun save() {
        val h = JSONObject()
        heard.forEach { (p, s) -> h.put(p.toString(), JSONArray(s.toList())) }
        val d = JSONObject()
        dwell.forEach { (p, ms) -> d.put(p.toString(), ms) }
        prefs.edit().putString("heard", h.toString()).putString("dwell", d.toString()).putLong("dwell_day", dwellDay).apply()
    }

    private fun load() {
        runCatching {
            val h = JSONObject(prefs.getString("heard", "{}") ?: "{}")
            h.keys().forEach { k ->
                val arr = h.getJSONArray(k)
                heard[k.toInt()] = (0 until arr.length()).map { arr.getInt(it) }.toMutableSet()
            }
        }
        dwellDay = prefs.getLong("dwell_day", 0L)
        if (dwellDay == epochDayOf(System.currentTimeMillis())) runCatching {
            val d = JSONObject(prefs.getString("dwell", "{}") ?: "{}")
            d.keys().forEach { k -> dwell[k.toInt()] = d.getLong(k) }
        }
    }

    companion object {
        @Volatile private var instance: KhatmahTracker? = null
        fun get(context: Context): KhatmahTracker = instance ?: synchronized(this) {
            instance ?: KhatmahTracker(context.applicationContext).also { instance = it }
        }
    }
}
