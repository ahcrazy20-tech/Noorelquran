package com.example.ramadan

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** What a day was, as far as fasting goes. */
enum class FastKind(val arabicName: String, val code: Char) {
    NONE("لم يُسجَّل", '0'),
    RAMADAN("صمت رمضان", '1'),
    /** A day of Ramadan not fasted for an excuse: it is owed. */
    BROKEN("أفطرت وعليّ قضاؤه", '2'),
    SUNNAH("صيام تطوّع", '3'),
    QADA("صيام قضاء", '4');

    companion object { fun of(c: Char) = entries.firstOrNull { it.code == c } ?: NONE }
}

data class FastState(val days: Map<Long, FastKind> = emptyMap(), /** Days owed from before the app kept count. */ val oldDebt: Int = 0) {
    fun of(epochDay: Long): FastKind = days[epochDay] ?: FastKind.NONE
    fun count(kind: FastKind, range: LongRange? = null): Int = days.count { it.value == kind && (range == null || it.key in range) }
    val owed: Int get() = (oldDebt + count(FastKind.BROKEN) - count(FastKind.QADA)).coerceAtLeast(0)
}

/** Fasts of every day, and the days still to be made up. */
class FastLog private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<FastState> = _state.asStateFlow()

    fun set(epochDay: Long, kind: FastKind) {
        val s = _state.value
        save(s.copy(days = if (kind == FastKind.NONE) s.days - epochDay else s.days + (epochDay to kind)))
    }

    /** Sets the balance the user says they owe today, whatever was counted before. */
    fun setOwed(days: Int) {
        val s = _state.value
        save(s.copy(oldDebt = days.coerceIn(0, 10_000) - s.count(FastKind.BROKEN) + s.count(FastKind.QADA)))
    }

    private fun save(s: FastState) {
        _state.value = s
        val o = JSONObject()
        s.days.forEach { (d, k) -> o.put(d.toString(), k.code.toString()) }
        prefs.edit().putString("days", o.toString()).putInt("debt", s.oldDebt).apply()
    }

    private fun load(): FastState = runCatching {
        val o = JSONObject(prefs.getString("days", "{}") ?: "{}")
        FastState(o.keys().asSequence().associate { it.toLong() to FastKind.of(o.getString(it).first()) }, prefs.getInt("debt", 0))
    }.getOrDefault(FastState())

    companion object {
        const val PREFS = "noor_fasting"
        @Volatile private var instance: FastLog? = null
        fun get(context: Context): FastLog = instance ?: synchronized(this) { instance ?: FastLog(context.applicationContext).also { instance = it } }
    }
}
