package com.example.data.highlights

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Highlighter pens for the mushaf, like colouring a printed copy. */
enum class HighlightColor(val arabicName: String, val argb: Long, val meaning: String) {
    GOLD("ذهبي", 0xFFF2C94C, "آيات أحبها"),
    GREEN("أخضر", 0xFF4CC38A, "محفوظة"),
    BLUE("أزرق", 0xFF56A8E8, "للتدبر"),
    ROSE("وردي", 0xFFEF7C8E, "تحتاج مراجعة"),
    VIOLET("بنفسجي", 0xFFA884D8, "دعاء وذكر")
}

/**
 * Ayah highlights by mushaf id (1‥6236). Kept on the device in SharedPreferences as a short
 * "id:colour" list, so thousands of highlights stay cheap.
 */
class AyahHighlightStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_highlights", Context.MODE_PRIVATE)
    private val _highlights = MutableStateFlow(load())
    val highlights: StateFlow<Map<Int, HighlightColor>> = _highlights.asStateFlow()

    fun colorOf(id: Int): HighlightColor? = _highlights.value[id]

    /** Sets or (with null) clears the highlight of one ayah. */
    fun set(id: Int, color: HighlightColor?) {
        if (id <= 0) return
        val next = _highlights.value.toMutableMap()
        if (color == null) next.remove(id) else next[id] = color
        _highlights.value = next
        prefs.edit().putString(KEY, encode(next)).apply()
    }

    private fun load(): Map<Int, HighlightColor> = decode(prefs.getString(KEY, null).orEmpty())

    companion object {
        private const val KEY = "h"

        fun encode(map: Map<Int, HighlightColor>): String =
            map.entries.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value.ordinal}" }

        fun decode(raw: String): Map<Int, HighlightColor> = raw.split(',').mapNotNull { part ->
            val p = part.split(':')
            val id = p.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            val c = p.getOrNull(1)?.toIntOrNull()?.let { HighlightColor.entries.getOrNull(it) } ?: return@mapNotNull null
            id to c
        }.toMap()

        @Volatile private var instance: AyahHighlightStore? = null
        fun get(context: Context): AyahHighlightStore = instance ?: synchronized(this) {
            instance ?: AyahHighlightStore(context.applicationContext).also { instance = it }
        }
    }
}
