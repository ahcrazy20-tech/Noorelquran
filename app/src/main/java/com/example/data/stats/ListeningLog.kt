package com.example.data.stats

import android.content.Context
import com.example.data.khatmah.epochDayOf

/** One surah heard from one reciter on one day. */
data class Heard(val day: Long, val surah: Int, val reciterId: String, val ms: Long)

/**
 * How long every surah was heard, by whom and on which day. Only time in which a recitation really
 * sounds is counted. It stays on the phone, like the other logs.
 */
class ListeningLog private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_listening", Context.MODE_PRIVATE)
    /** Counted but not written yet. */
    private val waiting = HashMap<Triple<Long, Int, String>, Long>()
    private var held = 0L

    @Synchronized
    fun heard(surah: Int, reciterId: String, ms: Long, now: Long = System.currentTimeMillis()) {
        if (surah !in 1..114 || reciterId.isEmpty() || ms <= 0) return
        waiting.merge(Triple(epochDayOf(now), surah, reciterId), ms)
        held += ms
        if (held >= WRITE_EVERY_MS) flush()
    }

    @Synchronized
    fun flush() {
        if (waiting.isEmpty()) return
        val edit = prefs.edit()
        waiting.entries.groupBy { it.key.first }.forEach { (day, entries) ->
            val all = LinkedHashMap<Pair<Int, String>, Long>()
            read(day, prefs.getString(day.toString(), null)).forEach { all[it.surah to it.reciterId] = it.ms }
            entries.forEach { (k, ms) -> all[k.second to k.third] = (all[k.second to k.third] ?: 0L) + ms }
            edit.putString(day.toString(), all.entries.joinToString(";") { (k, ms) -> "${k.first}|${k.second}|$ms" })
        }
        edit.apply()
        waiting.clear()
        held = 0L
    }

    @Synchronized
    fun all(): List<Heard> {
        flush()
        return prefs.all.flatMap { (k, v) -> k.toLongOrNull()?.let { read(it, v as? String) }.orEmpty() }
    }

    private fun HashMap<Triple<Long, Int, String>, Long>.merge(key: Triple<Long, Int, String>, ms: Long) { this[key] = (this[key] ?: 0L) + ms }

    companion object {
        private const val WRITE_EVERY_MS = 20_000L

        internal fun read(day: Long, text: String?): List<Heard> = text.orEmpty().split(';').mapNotNull { part ->
            val p = part.split('|')
            val surah = p.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val ms = p.getOrNull(2)?.toLongOrNull() ?: return@mapNotNull null
            Heard(day, surah, p[1], ms)
        }

        @Volatile private var instance: ListeningLog? = null
        fun get(context: Context): ListeningLog = instance ?: synchronized(this) {
            instance ?: ListeningLog(context.applicationContext).also { instance = it }
        }
    }
}
