package com.example.library

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** One reflection written on an ayah: free text of any length, with tags to find it again. */
data class Reflection(
    val id: String,
    val surah: Int,
    val ayah: Int,
    val text: String,
    val tags: List<String>,
    val createdAt: Long,
    val updatedAt: Long
)

/** Ready-made tags; the user can add their own. */
val SUGGESTED_TAGS = listOf("عمل", "دعاء", "رجاء", "خوف", "صبر", "شكر", "توبة", "أسرة", "قصة", "حكمة", "لغة", "سؤال")

/** The tadabbur notebook, kept on the phone (and in the backup file). */
class JournalStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _all = MutableStateFlow(load())
    val all: StateFlow<List<Reflection>> = _all.asStateFlow()

    fun forAyah(surah: Int, ayah: Int): List<Reflection> = _all.value.filter { it.surah == surah && it.ayah == ayah }

    fun save(surah: Int, ayah: Int, text: String, tags: List<String>, id: String? = null, now: Long = System.currentTimeMillis()): Reflection? {
        val clean = text.trim()
        if (clean.isEmpty()) return null
        val existing = id?.let { i -> _all.value.firstOrNull { it.id == i } }
        val r = Reflection(
            id = existing?.id ?: ("r" + now.toString(36) + (100..999).random()),
            surah = surah, ayah = ayah, text = clean,
            tags = tags.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(12),
            createdAt = existing?.createdAt ?: now,
            updatedAt = now
        )
        val next = if (existing != null) _all.value.map { if (it.id == r.id) r else it } else _all.value + r
        persist(next)
        return r
    }

    fun delete(id: String) = persist(_all.value.filterNot { it.id == id })

    fun allTags(): List<String> = (_all.value.flatMap { it.tags } + SUGGESTED_TAGS).groupingBy { it }.eachCount()
        .entries.sortedByDescending { it.value }.map { it.key }

    /** Text search (ignores tashkeel) plus an optional tag filter. */
    fun search(query: String, tag: String?): List<Reflection> {
        val q = com.example.domain.ArabicText.normalize(query.trim())
        return _all.value.filter { r ->
            (tag == null || tag in r.tags) &&
                (q.isEmpty() || com.example.domain.ArabicText.normalize(r.text).contains(q) || r.tags.any { com.example.domain.ArabicText.normalize(it).contains(q) })
        }.sortedByDescending { it.updatedAt }
    }

    /** Called after a backup is restored. */
    fun reload() { _all.value = load() }

    private fun persist(list: List<Reflection>) {
        _all.value = list
        val arr = JSONArray()
        list.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id); put("s", r.surah); put("a", r.ayah); put("t", r.text)
                put("tags", JSONArray(r.tags)); put("c", r.createdAt); put("u", r.updatedAt)
            })
        }
        prefs.edit().putString("list", arr.toString()).apply()
    }

    private fun load(): List<Reflection> {
        val arr = runCatching { JSONArray(prefs.getString("list", "[]")) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val tags = o.optJSONArray("tags")
            Reflection(
                id = o.optString("id"), surah = o.optInt("s"), ayah = o.optInt("a"), text = o.optString("t"),
                tags = (0 until (tags?.length() ?: 0)).map { tags!!.getString(it) },
                createdAt = o.optLong("c"), updatedAt = o.optLong("u")
            )
        }
    }

    companion object {
        const val PREFS = "noor_journal"
        @Volatile private var instance: JournalStore? = null
        fun get(context: Context): JournalStore = instance ?: synchronized(this) {
            instance ?: JournalStore(context.applicationContext).also { instance = it }
        }
    }
}
