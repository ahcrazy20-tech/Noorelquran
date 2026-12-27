package com.example.ramadan

import android.content.Context
import com.example.data.khatmah.epochDayOf
import com.example.data.prefs.NoorSettings
import com.example.domain.DailyPrayerTimes
import com.example.domain.FastingCalendar
import com.example.domain.HijriUtil
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.Calendar
import java.util.TimeZone
import kotlin.math.ceil

/** The running or coming Ramadan. Its start follows the calendar until the moon is sighted. */
data class RamadanInfo(val hijriYear: Int, /** Noon of the first day. */ val firstNoon: Long, val length: Int, val firstDay: Long, val today: Long) {
    /** 1‥30 during the month, 0 before it. */
    val dayNumber: Int get() = if (today >= firstDay) (today - firstDay + 1).toInt() else 0
    val inside: Boolean get() = dayNumber in 1..length
    val daysLeft: Int get() = (firstDay - today).coerceAtLeast(0).toInt()
    val days: LongRange get() = firstDay until firstDay + length
    fun noonOf(day: Int): Long = firstNoon + (day - 1) * DAY_MS

    companion object { const val DAY_MS = 86_400_000L }
}

data class ImsakiyahRow(val day: Int, val noon: Long, val times: DailyPrayerTimes)

object RamadanCalendar {
    fun zone(settings: NoorSettings): TimeZone = settings.place?.let { TimeZone.getTimeZone(it.timeZoneId) } ?: TimeZone.getDefault()

    fun info(settings: NoorSettings, now: Long = System.currentTimeMillis()): RamadanInfo {
        val tz = zone(settings)
        val adj = settings.hijriAdjustment
        val noon = Calendar.getInstance(tz).apply {
            timeInMillis = now
            set(Calendar.HOUR_OF_DAY, 12); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        fun at(shift: Int): Long = (noon.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, shift) }.timeInMillis
        fun hijri(shift: Int) = HijriUtil.hijriFor(at(shift), tz, adj)
        val h = hijri(0)
        var first = if (h.month == FastingCalendar.RAMADAN) 1 - h.day else {
            // Jump close to the month, then walk to its first day.
            val months = Math.floorMod(FastingCalendar.RAMADAN - h.month, 12)
            ((months - 1) * 29.5 - h.day + 28).toInt().coerceAtLeast(1)
        }
        while (hijri(first).month != FastingCalendar.RAMADAN) first++
        while (hijri(first - 1).month == FastingCalendar.RAMADAN) first--
        var length = 29
        if (hijri(first + 29).month == FastingCalendar.RAMADAN) length = 30
        val today = epochDayOf(now)
        return RamadanInfo(hijri(first).year, at(first), length, today + first, today)
    }

    /** The night whose taraweeh is next (or on now): 1 is the night before the first fast. Null outside the season. */
    fun night(info: RamadanInfo, now: Long, times: DailyPrayerTimes?): Int? {
        val beforeFajr = times != null && now < times.epochMillis(Prayer.FAJR)
        val n = if (info.dayNumber == 0) { if (info.daysLeft == 1) 1 else return null } else if (beforeFajr) info.dayNumber else info.dayNumber + 1
        return n.takeIf { it in 1..info.length }
    }

    fun imsakiyah(info: RamadanInfo, settings: NoorSettings): List<ImsakiyahRow> {
        val place = settings.place ?: return emptyList()
        val tz = zone(settings)
        return (1..info.length).map { d ->
            val at = info.noonOf(d)
            ImsakiyahRow(d, at, PrayerTimesCalculator.calculateFor(place.latitude, place.longitude, at, tz, settings.effectiveMethod, settings.asrSchool))
        }
    }

    /** Pages a day to finish [khatmat] in [days] days. */
    fun pagesPerDay(khatmat: Int, days: Int): Int = ceil(604.0 * khatmat / days.coerceAtLeast(1)).toInt()
}

/** Things to get ready before the month. */
enum class Prep(val title: String, val hint: String, /** Best done from this many days before. */ val from: Int, val opens: String? = null) {
    QADA("اقضِ اللي عليك من رمضان اللي فات", "قبل ما يدخل رمضان الجديد", 60),
    WIRD("ثبّت ورد يومي من دلوقتي", "عشان تدخل رمضان وإنت متعوّد", 60, "khatmat"),
    SHABAN("صوم من شعبان", "«ما رأيته أكثر صياماً منه في شعبان» متفق عليه", 30),
    QIYAM("ابدأ بركعتين قيام كل ليلة", "وزوّد واحدة واحدة", 40, "qiyam"),
    ZAKAT("احسب زكاة مالك", "لو بتطلّعها في رمضان", 30, "zakat"),
    DUA("اكتب قايمة دعواتك", "عشان متنساش حد وقت الإفطار والسحر", 14, "journal"),
    PEOPLE("صالح اللي بينك وبينه خصام", "وادخل الشهر بقلب فاضي", 14),
    HOME("جهّز البيت والمشتريات بدري", "وفضّي وقتك للعبادة", 10)
}

/** Good deeds ticked every day of Ramadan. */
enum class Deed(val arabicName: String, val glyph: String, val bit: Int) {
    QURAN("ورد القرآن", "📖", 1),
    SADAQAH("صدقة", "🤝", 2),
    DUA("دعاء الإفطار", "🤲", 4),
    ADHKAR("الأذكار", "📿", 8),
    FEED("إفطار صائم", "🍽️", 16),
    ITIKAF("اعتكاف", "🕌", 32)
}

data class RamadanState(
    val taraweeh: Map<Long, Int> = emptyMap(), val deeds: Map<Long, Int> = emptyMap(),
    val prep: Set<String> = emptySet(), val khatmat: Int = 1
) {
    fun has(day: Long, d: Deed) = (deeds[day] ?: 0) and d.bit != 0
    fun isReady(year: Int, p: Prep) = "$year:${p.name}" in prep
}

class RamadanLog private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<RamadanState> = _state.asStateFlow()

    /** [day] = the fasting day that follows the night. */
    fun setTaraweeh(day: Long, rakaat: Int) = save(_state.value.let { it.copy(taraweeh = if (rakaat <= 0) it.taraweeh - day else it.taraweeh + (day to rakaat)) })
    fun toggle(day: Long, deed: Deed) = save(_state.value.let { it.copy(deeds = it.deeds + (day to ((it.deeds[day] ?: 0) xor deed.bit))) })
    fun togglePrep(year: Int, p: Prep) = save(_state.value.let { s -> "$year:${p.name}".let { k -> s.copy(prep = if (k in s.prep) s.prep - k else s.prep + k) } })
    fun setKhatmat(n: Int) = save(_state.value.copy(khatmat = n.coerceIn(1, 10)))

    private fun save(s: RamadanState) {
        _state.value = s
        fun map(m: Map<Long, Int>) = JSONObject().apply { m.forEach { (k, v) -> put(k.toString(), v) } }.toString()
        prefs.edit().putString("taraweeh", map(s.taraweeh)).putString("deeds", map(s.deeds)).putString("prep", s.prep.joinToString(",")).putInt("khatmat", s.khatmat).apply()
    }

    private fun load(): RamadanState {
        fun map(k: String): Map<Long, Int> = runCatching {
            val o = JSONObject(prefs.getString(k, "{}") ?: "{}")
            o.keys().asSequence().associate { it.toLong() to o.getInt(it) }
        }.getOrDefault(emptyMap())
        return RamadanState(map("taraweeh"), map("deeds"), prefs.getString("prep", "").orEmpty().split(',').filter { it.isNotBlank() }.toSet(), prefs.getInt("khatmat", 1))
    }

    companion object {
        const val PREFS = "noor_ramadan"
        @Volatile private var instance: RamadanLog? = null
        fun get(context: Context): RamadanLog = instance ?: synchronized(this) { instance ?: RamadanLog(context.applicationContext).also { instance = it } }
    }
}
