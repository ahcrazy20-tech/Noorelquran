package com.example.kids

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class KidsMode(val label: String) { LISTEN("أسمع"), REPEAT("أكرّر ورا الشيخ"), MEMORY("من حفظي") }

/** The short surahs a child starts with, and one star for finishing each way of learning a surah. */
object Kids {
    val surahs: List<Int> = listOf(1) + (114 downTo 78)

    /** Slow teaching recordings: Al-Husary, Al-Minshawi. */
    val teachers = listOf("qdc.husarymuallim" to "الحصري", "mq.114" to "المنشاوي")

    fun title(stars: Int): String = when {
        stars >= surahs.size * 3 -> "حافظ جزء عم 👑"
        stars >= 60 -> "نجم القرآن 🌟"
        stars >= 30 -> "بطل التلاوة 🏅"
        stars >= 10 -> "قارئ شاطر 🎖️"
        else -> "قارئ صغير 🌱"
    }

    /** The surah to suggest next: the first one that still misses a star. */
    fun next(done: Map<Int, Set<KidsMode>>): Int? = surahs.firstOrNull { (done[it]?.size ?: 0) < KidsMode.entries.size }
}

data class KidsState(val done: Map<Int, Set<KidsMode>> = emptyMap(), val teacher: String = Kids.teachers.first().first) {
    val stars: Int get() = done.values.sumOf { it.size }
}

class KidsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_kids", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(
        KidsState(
            done = prefs.getStringSet("done", null).orEmpty().mapNotNull { e ->
                val mode = KidsMode.entries.firstOrNull { it.name == e.substringAfter(':') }
                val surah = e.substringBefore(':').toIntOrNull()
                if (mode != null && surah != null) surah to mode else null
            }.groupBy({ it.first }, { it.second }).mapValues { it.value.toSet() },
            teacher = prefs.getString("teacher", null)?.takeIf { t -> Kids.teachers.any { it.first == t } } ?: Kids.teachers.first().first
        )
    )
    val state: StateFlow<KidsState> = _state.asStateFlow()

    /** True when this is a new star. */
    fun finish(surah: Int, mode: KidsMode): Boolean {
        val s = _state.value
        if (mode in s.done[surah].orEmpty()) return false
        val done = s.done + (surah to s.done[surah].orEmpty() + mode)
        _state.value = s.copy(done = done)
        prefs.edit().putStringSet("done", done.flatMap { (n, modes) -> modes.map { "$n:${it.name}" } }.toSet()).apply()
        return true
    }

    fun setTeacher(id: String) {
        _state.value = _state.value.copy(teacher = id)
        prefs.edit().putString("teacher", id).apply()
    }

    companion object {
        @Volatile private var instance: KidsStore? = null
        fun get(context: Context): KidsStore = instance ?: synchronized(this) {
            instance ?: KidsStore(context.applicationContext).also { instance = it }
        }
    }
}
