package com.example.daily

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

/** When the qiyam alarm rings. */
enum class QiyamAlarm(val arabicName: String) {
    OFF("بدون منبّه"),
    MIDNIGHT("منتصف الليل"),
    LAST_THIRD("أول الثلث الأخير"),
    BEFORE_FAJR("قبل الفجر بساعة")
}

/** A surah the user reads at a fixed time: Al-Kahf on Fridays, Al-Mulk every night… */
data class SurahAppointment(
    val id: String,
    val surah: Int,
    /** Calendar.DAY_OF_WEEK values; empty = use [everyDays]. */
    val weekDays: Set<Int> = emptySet(),
    /** Every N days, counted from [anchorDay] (1 = daily). */
    val everyDays: Int = 1,
    val anchorDay: Long = 0L,
    val hour: Int = 21,
    val minute: Int = 0,
    val enabled: Boolean = true,
    /** Why (a hadith with its source); empty for the user's own. */
    val virtue: String = ""
) {
    /** Is the appointment on [epochDay], whose week day is [dayOfWeek]? */
    fun isOn(epochDay: Long, dayOfWeek: Int): Boolean =
        if (weekDays.isNotEmpty()) dayOfWeek in weekDays
        else Math.floorMod(epochDay - anchorDay, everyDays.coerceAtLeast(1).toLong()) == 0L
}

data class DailySettings(
    /** Open the app on the "today" page (otherwise straight on the mushaf). */
    val startOnToday: Boolean = true,
    val qiyamAlarm: QiyamAlarm = QiyamAlarm.OFF,
    val qiyamRakaat: Int = 8,
    val qiyamAyat: Int = 100,
    val appointments: List<SurahAppointment> = DEFAULT_APPOINTMENTS
) {
    companion object {
        val DEFAULT_APPOINTMENTS = listOf(
            SurahAppointment(
                "kahf", 18, weekDays = setOf(Calendar.FRIDAY), hour = 10, minute = 0, enabled = true,
                virtue = "«من قرأ سورة الكهف في يوم الجمعة أضاء له من النور ما بين الجمعتين» — رواه الحاكم وصححه الألباني"
            ),
            SurahAppointment(
                "mulk", 67, everyDays = 1, hour = 22, minute = 30, enabled = false,
                virtue = "«إن سورةً من القرآن ثلاثون آية شفعت لرجل حتى غُفر له، وهي سورة تبارك الذي بيده الملك» — رواه أبو داود والترمذي وحسّنه"
            ),
            SurahAppointment(
                "baqarah", 2, everyDays = 3, hour = 17, minute = 0, enabled = false,
                virtue = "«إن الشيطان ينفر من البيت الذي تُقرأ فيه سورة البقرة» — رواه مسلم"
            )
        )
    }
}

class DailySettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<DailySettings> = _settings.asStateFlow()
    val current: DailySettings get() = _settings.value

    fun update(transform: (DailySettings) -> DailySettings) {
        val s = transform(_settings.value)
        _settings.value = s
        prefs.edit()
            .putBoolean("start_today", s.startOnToday)
            .putString("qiyam_alarm", s.qiyamAlarm.name)
            .putInt("qiyam_rakaat", s.qiyamRakaat)
            .putInt("qiyam_ayat", s.qiyamAyat)
            .putString("appointments", JSONArray().apply { s.appointments.forEach { put(toJson(it)) } }.toString())
            .apply()
    }

    /** Marks today's reading of an appointment as done (or not). */
    fun setAppointmentDone(id: String, epochDay: Long, done: Boolean) {
        prefs.edit().apply { if (done) putLong("done_$id", epochDay) else remove("done_$id") }.apply()
        _doneVersion.value++
    }

    fun isAppointmentDone(id: String, epochDay: Long): Boolean = prefs.getLong("done_$id", -1L) == epochDay

    private val _doneVersion = MutableStateFlow(0)
    /** Changes whenever an appointment is ticked, so screens re-read it. */
    val doneVersion: StateFlow<Int> = _doneVersion.asStateFlow()

    private fun toJson(a: SurahAppointment) = JSONObject()
        .put("id", a.id).put("s", a.surah).put("w", JSONArray(a.weekDays.toList())).put("n", a.everyDays)
        .put("a", a.anchorDay).put("h", a.hour).put("m", a.minute).put("on", a.enabled).put("v", a.virtue)

    private fun load(): DailySettings {
        val d = DailySettings()
        val list = prefs.getString("appointments", null)?.let { raw ->
            runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).map { i ->
                    val o = arr.getJSONObject(i)
                    val w = o.optJSONArray("w")
                    SurahAppointment(
                        id = o.getString("id"), surah = o.getInt("s").coerceIn(1, 114),
                        weekDays = w?.let { x -> (0 until x.length()).map { x.getInt(it) }.toSet() } ?: emptySet(),
                        everyDays = o.optInt("n", 1), anchorDay = o.optLong("a"), hour = o.optInt("h", 21), minute = o.optInt("m"),
                        enabled = o.optBoolean("on", true), virtue = o.optString("v")
                    )
                }
            }.getOrNull()
        }
        return DailySettings(
            startOnToday = prefs.getBoolean("start_today", d.startOnToday),
            qiyamAlarm = QiyamAlarm.entries.firstOrNull { it.name == prefs.getString("qiyam_alarm", null) } ?: d.qiyamAlarm,
            qiyamRakaat = prefs.getInt("qiyam_rakaat", d.qiyamRakaat),
            qiyamAyat = prefs.getInt("qiyam_ayat", d.qiyamAyat),
            appointments = list ?: d.appointments
        )
    }

    companion object {
        const val PREFS = "noor_daily"
        @Volatile private var instance: DailySettingsStore? = null
        fun get(context: Context): DailySettingsStore = instance ?: synchronized(this) {
            instance ?: DailySettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
