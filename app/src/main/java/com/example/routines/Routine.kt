package com.example.routines

import android.content.Context
import com.example.data.local.QuranStaticCatalog
import com.example.data.local.Reciters
import com.example.domain.ArabicText
import com.example.domain.DailyPrayerTimes
import com.example.domain.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** Surahs the phone recites by itself at a set moment, such as Ya-Sin every day after fajr. */
data class Routine(
    val id: String,
    val surahs: List<Int>,
    /** The prayer it hangs on; null = [hour]:[minute] by the clock. */
    val prayer: Prayer? = null,
    /** Minutes after the prayer; negative = before it. */
    val offset: Int = 20,
    val hour: Int = 7,
    val minute: Int = 0,
    /** Calendar.DAY_OF_WEEK values; empty = every day. */
    val weekDays: Set<Int> = emptySet(),
    /** Null = the reciter chosen in the app. */
    val reciterId: String? = null,
    /** Stops after this many minutes; 0 = when the surahs end. */
    val stopAfter: Int = 0,
    val enabled: Boolean = true
) {
    fun isOn(dayOfWeek: Int) = weekDays.isEmpty() || dayOfWeek in weekDays

    /** When it rings on the day of [day] (any moment of it), or null on other days and without prayer times. */
    fun at(day: Calendar, times: DailyPrayerTimes?): Long? {
        if (!isOn(day.get(Calendar.DAY_OF_WEEK))) return null
        if (prayer != null) return times?.let { it.epochMillis(prayer) + offset * 60_000L }
        return (day.clone() as Calendar).apply { set(Calendar.HOUR_OF_DAY, hour); set(Calendar.MINUTE, minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis
    }

    val whatText: String get() = (if (surahs.size == 1) "سورة " else "سور ") + surahs.joinToString(" و") { QuranStaticCatalog.allSurahs[it - 1].nameArabic } +
        (reciterId?.let { Reciters.byId(it) }?.let { " بصوت ${it.nameArabic}" } ?: "")

    val whenText: String get() {
        val days = if (weekDays.isEmpty() || weekDays.size == 7) "كل يوم" else "كل " + DAYS.filter { it.first in weekDays }.joinToString(" و") { it.second }
        val moment = when {
            prayer == null -> "الساعة ${clock(hour, minute)}"
            offset == 0 -> "مع أذان ${prayer.arabicName}"
            else -> "${if (offset > 0) "بعد" else "قبل"} ${prayer.arabicName} بـ${ar(kotlin.math.abs(offset))} دقيقة"
        }
        return "$days $moment" + if (stopAfter > 0) "، وتقف بعد ${ar(stopAfter)} دقيقة" else ""
    }

    fun toJson(): JSONObject = JSONObject().put("id", id).put("s", JSONArray(surahs)).put("p", prayer?.name ?: "").put("o", offset).put("h", hour).put("m", minute)
        .put("w", JSONArray(weekDays.toList())).put("r", reciterId ?: "").put("x", stopAfter).put("on", enabled)

    companion object {
        const val MAX = 20
        val OFFSETS = -120..240
        val DAYS = listOf(
            Calendar.SATURDAY to "السبت", Calendar.SUNDAY to "الأحد", Calendar.MONDAY to "الاثنين", Calendar.TUESDAY to "الثلاثاء",
            Calendar.WEDNESDAY to "الأربعاء", Calendar.THURSDAY to "الخميس", Calendar.FRIDAY to "الجمعة"
        )

        private fun ar(n: Int) = ArabicText.toArabicDigits(n.toString())
        private fun clock(h: Int, m: Int) = ArabicText.toArabicDigits("%d:%02d".format(java.util.Locale.US, (h + 11) % 12 + 1, m)) + if (h < 12) " ص" else " م"

        fun fromJson(o: JSONObject): Routine? {
            fun ints(k: String) = o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.optInt(it) } }.orEmpty()
            val surahs = ints("s").filter { it in 1..114 }
            if (surahs.isEmpty() || o.optString("id").isBlank()) return null
            return Routine(
                o.getString("id"), surahs, Prayer.entries.firstOrNull { it.name == o.optString("p") }, o.optInt("o").coerceIn(OFFSETS),
                o.optInt("h").coerceIn(0, 23), o.optInt("m").coerceIn(0, 59), ints("w").filter { it in 1..7 }.toSet(),
                o.optString("r").ifBlank { null }, o.optInt("x").coerceIn(0, 180), o.optBoolean("on", true)
            )
        }
    }
}

class RoutineStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _all = MutableStateFlow(load())
    val all: StateFlow<List<Routine>> = _all.asStateFlow()

    fun byId(id: String): Routine? = _all.value.firstOrNull { it.id == id }

    /** Adds [r], or takes the place of the one with its id. */
    fun put(r: Routine) = save(if (byId(r.id) != null) _all.value.map { if (it.id == r.id) r else it } else (_all.value + r).takeLast(Routine.MAX))
    fun remove(id: String) = save(_all.value.filter { it.id != id })

    private fun save(list: List<Routine>) {
        _all.value = list
        prefs.edit().putString("list", JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()).apply()
    }

    private fun load(): List<Routine> = runCatching {
        val a = JSONArray(prefs.getString("list", null) ?: "[]")
        (0 until a.length()).mapNotNull { Routine.fromJson(a.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    companion object {
        const val PREFS = "noor_routines"
        @Volatile private var instance: RoutineStore? = null
        fun get(context: Context): RoutineStore = instance ?: synchronized(this) {
            instance ?: RoutineStore(context.applicationContext).also { instance = it }
        }
    }
}
