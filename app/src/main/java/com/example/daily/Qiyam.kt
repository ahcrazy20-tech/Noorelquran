package com.example.daily

import android.content.Context
import com.example.data.khatmah.epochDayOf
import com.example.data.prefs.NoorSettings
import com.example.data.quran.QuranVerse
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject
import java.util.TimeZone
import kotlin.math.ceil

/** The parts of one night, from Maghrib to Fajr. */
data class NightTimes(val maghrib: Long, val isha: Long, val fajr: Long) {
    private val length: Long get() = fajr - maghrib
    val midnight: Long get() = maghrib + length / 2
    val lastThird: Long get() = maghrib + length * 2 / 3
}

/** The hadith of Abu Dawud (1398) on the reward of standing the night with ten, a hundred or a thousand ayat. */
enum class QiyamRank(val ayat: Int, val arabicName: String) {
    NONE(0, "ابدأ بعشر آيات"),
    NOT_HEEDLESS(10, "لم يُكتب من الغافلين"),
    QANIT(100, "كُتب من القانتين"),
    MUQANTAR(1000, "كُتب من المقنطرين");

    companion object {
        const val HADITH = "«من قام بعشر آيات لم يُكتب من الغافلين، ومن قام بمئة آية كُتب من القانتين، ومن قام بألف آية كُتب من المقنطرين» — رواه أبو داود (١٣٩٨) وصححه الألباني"
        fun of(ayat: Int): QiyamRank = entries.last { ayat >= it.ayat }
    }
}

/** What to recite after Al-Fatihah in one rak'ah. */
data class RakahReading(val rakah: Int, val verses: List<QuranVerse>) {
    val first: QuranVerse get() = verses.first()
    val last: QuranVerse get() = verses.last()
}

object QiyamPlanner {
    /** The night [now] is in, or the coming one during the day. Null without a location. */
    fun night(settings: NoorSettings, now: Long = System.currentTimeMillis()): NightTimes? {
        val place = settings.place ?: return null
        val tz = TimeZone.getTimeZone(place.timeZoneId)
        fun times(at: Long) = PrayerTimesCalculator.calculateFor(place.latitude, place.longitude, at, tz, settings.effectiveMethod, settings.asrSchool)
        val today = times(now)
        return if (now < today.epochMillis(Prayer.FAJR)) {
            val yesterday = times(now - 86_400_000L)
            NightTimes(yesterday.epochMillis(Prayer.MAGHRIB), yesterday.epochMillis(Prayer.ISHA), today.epochMillis(Prayer.FAJR))
        } else {
            NightTimes(today.epochMillis(Prayer.MAGHRIB), today.epochMillis(Prayer.ISHA), times(now + 86_400_000L).epochMillis(Prayer.FAJR))
        }
    }

    fun alarmAt(alarm: QiyamAlarm, night: NightTimes): Long? = when (alarm) {
        QiyamAlarm.OFF -> null
        QiyamAlarm.MIDNIGHT -> night.midnight
        QiyamAlarm.LAST_THIRD -> night.lastThird
        QiyamAlarm.BEFORE_FAJR -> night.fajr - 60 * 60_000L
    }

    /**
     * Splits at least [ayat] ayat, starting at [start] (index in the mushaf order), over [wanted]
     * rak'ahs of roughly equal length of text. Stops at the end of the mushaf.
     */
    fun split(verses: List<QuranVerse>, start: Int, ayat: Int, wanted: Int): List<RakahReading> {
        if (verses.isEmpty() || wanted <= 0 || ayat <= 0) return emptyList()
        val from = start.coerceIn(0, verses.lastIndex)
        val part = verses.subList(from, (from + ayat).coerceAtMost(verses.size))
        // Fewer ayat than rak'ahs: one ayah in each.
        val rakaat = wanted.coerceAtMost(part.size)
        val total = part.sumOf { it.text.length }
        val target = ceil(total / rakaat.toDouble())
        val out = ArrayList<RakahReading>()
        var current = ArrayList<QuranVerse>()
        var seen = 0
        part.forEachIndexed { i, v ->
            current += v
            seen += v.text.length
            val left = part.size - i - 1
            val rakaatLeft = rakaat - out.size - 1
            if (rakaatLeft > 0 && (seen >= target * (out.size + 1) || left == rakaatLeft) && left >= rakaatLeft) {
                out += RakahReading(out.size + 1, current)
                current = ArrayList()
            }
        }
        if (current.isNotEmpty()) out += RakahReading(out.size + 1, current)
        return out
    }
}

/** Ayat recited in qiyam per night. */
class QiyamLog private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _nights = MutableStateFlow(load())
    val nights: StateFlow<Map<Long, Int>> = _nights.asStateFlow()

    /** Where the next night starts (global ayah number). */
    var startAyah: Int
        get() = prefs.getInt("start", 5242)
        set(v) = prefs.edit().putInt("start", v.coerceIn(1, 6236)).apply()

    fun record(ayat: Int, now: Long = System.currentTimeMillis()) {
        val night = nightOf(now)
        val next = _nights.value + (night to (_nights.value[night] ?: 0) + ayat)
        _nights.value = next
        prefs.edit().putString("nights", JSONObject().apply { next.entries.sortedBy { it.key }.takeLast(500).forEach { put(it.key.toString(), it.value) } }.toString()).apply()
    }

    fun streak(now: Long = System.currentTimeMillis()): Int {
        val n = _nights.value
        var d = nightOf(now).let { if ((n[it] ?: 0) > 0) it else it - 1 }
        var c = 0
        while ((n[d] ?: 0) > 0) { c++; d-- }
        return c
    }

    private fun load(): Map<Long, Int> = runCatching {
        val o = JSONObject(prefs.getString("nights", "{}") ?: "{}")
        o.keys().asSequence().associate { it.toLong() to o.getInt(it) }
    }.getOrDefault(emptyMap())

    companion object {
        const val PREFS = "noor_qiyam"

        /** A night belongs to the day it started on: until noon it is still last night. */
        fun nightOf(now: Long): Long = epochDayOf(now - 12 * 3_600_000L)

        @Volatile private var instance: QiyamLog? = null
        fun get(context: Context): QiyamLog = instance ?: synchronized(this) {
            instance ?: QiyamLog(context.applicationContext).also { instance = it }
        }
    }
}
