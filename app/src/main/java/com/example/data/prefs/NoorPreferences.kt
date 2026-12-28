package com.example.data.prefs

import android.content.Context
import android.content.SharedPreferences
import com.example.domain.AsrSchool
import com.example.domain.CalculationMethod
import com.example.domain.Prayer
import com.example.ui.theme.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TafsirSource(val slug: String, val arabicName: String) {
    MUYASSAR("ar-tafsir-muyassar", "التفسير الميسر"),
    MUKHTASAR("ar-tafsir-al-mukhtasar", "المختصر في التفسير"),
    SAADI("ar-tafseer-al-saddi", "تفسير السعدي"),
    JALALAYN("ar-tafsir-al-jalalayn", "تفسير الجلالين")
}

enum class MushafDisplayMode { AYAH_BY_AYAH, PAGE_BY_PAGE }

data class SavedPlace(
    val latitude: Double,
    val longitude: Double,
    val nameArabic: String,
    val countryCode: String?,
    val timeZoneId: String
)

/** All user settings, persisted in SharedPreferences and exposed as StateFlows. */
data class NoorSettings(
    val themeMode: ThemeMode = ThemeMode.EMERALD_NIGHT,
    val mushafFontSize: Float = 26f,
    val displayMode: MushafDisplayMode = MushafDisplayMode.PAGE_BY_PAGE,
    val tafsirSource: TafsirSource = TafsirSource.MUYASSAR,
    val showTafsirByDefault: Boolean = true,
    val tajweedColors: Boolean = false,
    /** Also colour natural madd (2 counts) on the mushaf page. Off: it paints almost every word. */
    val naturalMadd: Boolean = false,
    /** A phone held sideways shows two facing pages. */
    val twoPages: Boolean = true,
    /** Keep the screen awake while the mushaf is open. */
    val keepScreenOn: Boolean = true,
    val reciterId: String = "ar.alafasy",
    val playbackSpeed: Float = 1f,
    val ayahRepeatCount: Int = 1,
    val lastSurah: Int = 1,
    val lastAyah: Int = 1,
    val lastPage: Int = 1,
    val place: SavedPlace? = null,
    val calculationMethod: CalculationMethod? = null,
    val asrSchool: AsrSchool = AsrSchool.STANDARD,
    val hijriAdjustment: Int = 0,
    val prayerAlerts: Set<Prayer> = setOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA),
    val adhkarReminders: Boolean = true,
    val dailyWirdReminder: Boolean = true,
    val hasSeenOnboarding: Boolean = false
) {
    val effectiveMethod: CalculationMethod
        get() = calculationMethod ?: CalculationMethod.forCountry(place?.countryCode)
}

class NoorPreferences private constructor(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences("noor_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(read())
    val settings: StateFlow<NoorSettings> = _settings.asStateFlow()

    val current: NoorSettings get() = _settings.value

    fun update(transform: (NoorSettings) -> NoorSettings) {
        val next = transform(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        // Pages turned by the check are not where the person stopped: they are never written down.
        if (!com.example.check.PhoneCheck.running) write(next)
    }

    /** Counters that reset every day (tasbeeh / adhkar), keyed by "yyyyMMdd|key". */
    fun dailyCounter(dayKey: String, key: String): Int = prefs.getInt("cnt|$dayKey|$key", 0)

    /** Every counter of a day whose key starts with [prefix]. */
    fun dailyCounters(dayKey: String, prefix: String): Map<String, Int> =
        prefs.all.entries.mapNotNull { (k, v) -> if (v is Int && k.startsWith("cnt|$dayKey|$prefix")) k.substringAfterLast('|') to v else null }.toMap()

    fun setDailyCounter(dayKey: String, key: String, value: Int) {
        prefs.edit().putInt("cnt|$dayKey|$key", value).apply()
    }

    private fun read(): NoorSettings {
        val d = NoorSettings()
        val place = if (prefs.contains("place_lat")) {
            SavedPlace(
                latitude = java.lang.Double.longBitsToDouble(prefs.getLong("place_lat", 0L)),
                longitude = java.lang.Double.longBitsToDouble(prefs.getLong("place_lng", 0L)),
                nameArabic = prefs.getString("place_name", null) ?: "موقعي",
                countryCode = prefs.getString("place_cc", null),
                timeZoneId = prefs.getString("place_tz", null) ?: java.util.TimeZone.getDefault().id
            )
        } else {
            null
        }
        return NoorSettings(
            themeMode = enumOr(prefs.getString("theme", null), d.themeMode),
            mushafFontSize = prefs.getFloat("font_size", d.mushafFontSize),
            displayMode = enumOr(prefs.getString("display_mode", null), d.displayMode),
            tafsirSource = enumOr(prefs.getString("tafsir", null), d.tafsirSource),
            showTafsirByDefault = prefs.getBoolean("show_tafsir", d.showTafsirByDefault),
            tajweedColors = prefs.getBoolean("tajweed", d.tajweedColors),
            naturalMadd = prefs.getBoolean("natural_madd", d.naturalMadd),
            twoPages = prefs.getBoolean("two_pages", d.twoPages),
            keepScreenOn = prefs.getBoolean("keep_screen_on", d.keepScreenOn),
            reciterId = prefs.getString("reciter", null) ?: d.reciterId,
            playbackSpeed = prefs.getFloat("speed", d.playbackSpeed),
            ayahRepeatCount = prefs.getInt("repeat", d.ayahRepeatCount),
            lastSurah = prefs.getInt("last_surah", d.lastSurah),
            lastAyah = prefs.getInt("last_ayah", d.lastAyah),
            lastPage = prefs.getInt("last_page", d.lastPage),
            place = place,
            calculationMethod = prefs.getString("calc_method", null)?.let { name ->
                CalculationMethod.entries.firstOrNull { it.name == name }
            },
            asrSchool = enumOr(prefs.getString("asr", null), d.asrSchool),
            hijriAdjustment = prefs.getInt("hijri_adj", d.hijriAdjustment),
            prayerAlerts = prefs.getStringSet("prayer_alerts", null)
                ?.mapNotNull { n -> Prayer.entries.firstOrNull { it.name == n } }
                ?.toSet() ?: d.prayerAlerts,
            adhkarReminders = prefs.getBoolean("adhkar_rem", d.adhkarReminders),
            dailyWirdReminder = prefs.getBoolean("wird_rem", d.dailyWirdReminder),
            hasSeenOnboarding = prefs.getBoolean("onboarded", d.hasSeenOnboarding)
        )
    }

    private fun write(s: NoorSettings) {
        prefs.edit().apply {
            putString("theme", s.themeMode.name)
            putFloat("font_size", s.mushafFontSize)
            putString("display_mode", s.displayMode.name)
            putString("tafsir", s.tafsirSource.name)
            putBoolean("show_tafsir", s.showTafsirByDefault)
            putBoolean("tajweed", s.tajweedColors)
            putBoolean("natural_madd", s.naturalMadd)
            putBoolean("two_pages", s.twoPages)
            putBoolean("keep_screen_on", s.keepScreenOn)
            putString("reciter", s.reciterId)
            putFloat("speed", s.playbackSpeed)
            putInt("repeat", s.ayahRepeatCount)
            putInt("last_surah", s.lastSurah)
            putInt("last_ayah", s.lastAyah)
            putInt("last_page", s.lastPage)
            if (s.place != null) {
                putLong("place_lat", java.lang.Double.doubleToRawLongBits(s.place.latitude))
                putLong("place_lng", java.lang.Double.doubleToRawLongBits(s.place.longitude))
                putString("place_name", s.place.nameArabic)
                putString("place_cc", s.place.countryCode)
                putString("place_tz", s.place.timeZoneId)
            } else {
                remove("place_lat")
            }
            if (s.calculationMethod != null) putString("calc_method", s.calculationMethod.name) else remove("calc_method")
            putString("asr", s.asrSchool.name)
            putInt("hijri_adj", s.hijriAdjustment)
            putStringSet("prayer_alerts", s.prayerAlerts.map { it.name }.toSet())
            putBoolean("adhkar_rem", s.adhkarReminders)
            putBoolean("wird_rem", s.dailyWirdReminder)
            putBoolean("onboarded", s.hasSeenOnboarding)
        }.apply()
    }

    private inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
        if (name == null) default else enumValues<E>().firstOrNull { it.name == name } ?: default

    companion object {
        @Volatile
        private var instance: NoorPreferences? = null

        fun get(context: Context): NoorPreferences =
            instance ?: synchronized(this) {
                instance ?: NoorPreferences(context).also { instance = it }
            }
    }
}
