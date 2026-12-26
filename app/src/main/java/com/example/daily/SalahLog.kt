package com.example.daily

import android.content.Context
import com.example.data.khatmah.epochDayOf
import com.example.domain.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

/** How a prayer was prayed. */
enum class SalahStatus(val arabicName: String, val code: Char) {
    NONE("لم تُسجَّل", '0'),
    JAMAAH("جماعة", '1'),
    ON_TIME("في وقتها", '2'),
    LATE("متأخرة", '3'),
    MISSED("فاتتني", '4'),
    /** Not required that day (e.g. menses): neither prayed nor owed. */
    EXCUSED("عذر", '5');

    val prayed: Boolean get() = this == JAMAAH || this == ON_TIME || this == LATE

    companion object {
        fun of(c: Char): SalahStatus = entries.firstOrNull { it.code == c } ?: NONE
    }
}

/** Voluntary prayers of a day. */
enum class Sunnah(val arabicName: String, val bit: Int) {
    FAJR_SUNNAH("سنة الفجر", 1),
    DUHA("الضحى", 2),
    RAWATIB("الرواتب", 4),
    WITR("الوتر", 8)
}

data class SalahDay(val statuses: Map<Prayer, SalahStatus> = emptyMap(), val sunnah: Int = 0) {
    fun of(p: Prayer): SalahStatus = statuses[p] ?: SalahStatus.NONE
    val prayedCount: Int get() = statuses.values.count { it.prayed }
    val excusedCount: Int get() = statuses.values.count { it == SalahStatus.EXCUSED }
    val complete: Boolean get() = prayedCount + excusedCount == 5
    fun has(s: Sunnah): Boolean = sunnah and s.bit != 0
}

data class SalahState(
    val days: Map<Long, SalahDay> = emptyMap(),
    /** Prayers still to be made up, per prayer. */
    val qada: Map<Prayer, Int> = emptyMap()
) {
    fun day(epochDay: Long): SalahDay = days[epochDay] ?: SalahDay()
    val qadaTotal: Int get() = qada.values.sum()

    /** Consecutive full days (five prayers) up to today; today may still be open. */
    fun streak(today: Long): Int {
        var d = if (day(today).complete) today else today - 1
        var n = 0
        while (day(d).complete) { n++; d-- }
        return n
    }

    /** Share of the five prayers prayed over the last [n] days that have any record. */
    fun rate(today: Long, n: Int): Float {
        val logged = (today - n + 1..today).map { day(it) }.filter { it.statuses.values.any { s -> s != SalahStatus.NONE } }
        val required = logged.sumOf { 5 - it.excusedCount }
        return if (required == 0) 0f else logged.sumOf { it.prayedCount } / required.toFloat()
    }
}

/**
 * The five prayers of every day and the prayers still owed. A prayer marked as missed is added to
 * the qada balance by itself and taken off again if the mark is corrected.
 */
class SalahLog private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<SalahState> = _state.asStateFlow()

    fun set(epochDay: Long, prayer: Prayer, status: SalahStatus) {
        if (!prayer.isObligatory) return
        val s = _state.value
        val day = s.day(epochDay)
        val old = day.of(prayer)
        if (old == status) return
        val delta = (if (status == SalahStatus.MISSED) 1 else 0) - (if (old == SalahStatus.MISSED) 1 else 0)
        save(
            s.copy(
                days = s.days + (epochDay to day.copy(statuses = day.statuses + (prayer to status))),
                qada = if (delta == 0) s.qada else s.qada + (prayer to ((s.qada[prayer] ?: 0) + delta).coerceAtLeast(0))
            )
        )
    }

    fun toggleSunnah(epochDay: Long, sunnah: Sunnah) {
        val s = _state.value
        val day = s.day(epochDay)
        save(s.copy(days = s.days + (epochDay to day.copy(sunnah = day.sunnah xor sunnah.bit))))
    }

    /** One made-up prayer less (or, with a negative [n], more). */
    fun madeUp(prayer: Prayer, n: Int = 1) {
        val s = _state.value
        save(s.copy(qada = s.qada + (prayer to ((s.qada[prayer] ?: 0) - n).coerceIn(0, 100_000))))
    }

    /** Adds [days] whole days of missed prayers (for an old balance the user estimates). */
    fun addQadaDays(days: Int) {
        val s = _state.value
        save(s.copy(qada = OBLIGATORY.associateWith { ((s.qada[it] ?: 0) + days).coerceIn(0, 100_000) }))
    }

    private fun save(s: SalahState) {
        _state.value = s
        val days = JSONObject()
        s.days.entries.sortedBy { it.key }.takeLast(800).forEach { (d, v) ->
            days.put(d.toString(), OBLIGATORY.map { v.of(it).code }.joinToString("") + v.sunnah)
        }
        val q = JSONObject()
        s.qada.forEach { (p, n) -> q.put(p.name, n) }
        prefs.edit().putString("days", days.toString()).putString("qada", q.toString()).apply()
    }

    private fun load(): SalahState = runCatching {
        val days = JSONObject(prefs.getString("days", "{}") ?: "{}")
        val q = JSONObject(prefs.getString("qada", "{}") ?: "{}")
        SalahState(
            days = days.keys().asSequence().associate { k ->
                val v = days.getString(k)
                k.toLong() to SalahDay(OBLIGATORY.mapIndexed { i, p -> p to SalahStatus.of(v[i]) }.toMap(), v.drop(5).toIntOrNull() ?: 0)
            },
            qada = q.keys().asSequence().mapNotNull { k -> Prayer.entries.firstOrNull { it.name == k }?.let { it to q.getInt(k) } }.toMap()
        )
    }.getOrDefault(SalahState())

    companion object {
        const val PREFS = "noor_salah"
        val OBLIGATORY: List<Prayer> = Prayer.entries.filter { it.isObligatory }

        /**
         * The day a prayer belongs to at [now]: Isha prayed after midnight still belongs to the day before.
         */
        fun dayFor(prayer: Prayer, now: Long = System.currentTimeMillis()): Long {
            val today = epochDayOf(now)
            val hour = java.util.Calendar.getInstance().apply { timeInMillis = now }.get(java.util.Calendar.HOUR_OF_DAY)
            return if (prayer == Prayer.ISHA && hour < 5) today - 1 else today
        }

        @Volatile private var instance: SalahLog? = null
        fun get(context: Context): SalahLog = instance ?: synchronized(this) {
            instance ?: SalahLog(context.applicationContext).also { instance = it }
        }
    }
}
