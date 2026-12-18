package com.example.notifications

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class SalawatVoice(val arabicName: String) {
    SPOKEN("صوت يقول الصلاة على النبي"),
    CUSTOM("تسجيل من اختيارك"),
    SILENT("إشعار بدون صوت")
}

data class AlertSettings(
    /** [SOUND_SYSTEM] = phone alarm tone, [SOUND_CUSTOM] = adhan file picked by the user. */
    val adhanSound: String = SOUND_SYSTEM,
    /** [SOUND_SAME] = same as other prayers, or a separate custom file for Fajr. */
    val fajrAdhanSound: String = SOUND_SAME,
    val customAdhanUri: String? = null,
    val customFajrUri: String? = null,
    /** Off by default: an adhan app is expected to sound even when the ringer is silent. */
    val respectSilentMode: Boolean = false,
    /** Minutes before each prayer for a gentle reminder; 0 = off. */
    val preReminderMinutes: Int = 10,
    val salawatEnabled: Boolean = true,
    val salawatIntervalMinutes: Int = 60,
    val salawatStartHour: Int = 8,
    val salawatEndHour: Int = 22,
    val salawatFridayBoost: Boolean = true,
    val salawatVoice: SalawatVoice = SalawatVoice.SPOKEN,
    val salawatCustomUri: String? = null,
    /** Minutes after the adhan for an iqama alert; 0 = off. */
    val iqamaMinutes: Int = 0,
    /** Evening reminder before a sunnah fast (Mon/Thu, White Days, Arafah, Ashura, six of Shawwal). */
    val fastingReminders: Boolean = true,
    /** Suhoor reminder before Fajr during Ramadan. */
    val suhoorReminder: Boolean = true,
    /** Minutes before Fajr for the suhoor reminder. */
    val suhoorMinutes: Int = 45,
    /** Daily spoken morning briefing (ayah, dhikr, today's wird). */
    val briefingEnabled: Boolean = true,
    val briefingHour: Int = 7,
    val briefingMinute: Int = 0,
    /** Daily "minute of tadabbur" reminder (ayah of the day + a short clip). */
    val tadabburEnabled: Boolean = true,
    val tadabburHour: Int = 21,
    /** Show the adhan screen over the lock screen while the adhan plays. */
    val adhanFullScreen: Boolean = true,
    /** Start the adhan softly and raise it over a few seconds. */
    val adhanFadeIn: Boolean = true,
    /** Adhan loudness, 30‥100 % of the alarm volume. */
    val adhanVolume: Int = 100,
    /** Play only the opening takbeer (about 25 seconds) instead of the whole adhan. */
    val adhanTakbeerOnly: Boolean = false,
    /** Loudness of the spoken salawat reminder, 20‥100 %. */
    val salawatVolume: Int = 80,
    /** Don't speak the salawat reminder while a recitation is playing (the notification still shows). */
    val salawatQuietDuringRecitation: Boolean = true
) {
    companion object {
        const val SOUND_SYSTEM = "system"
        const val SOUND_CUSTOM = "custom"
        const val SOUND_SAME = "same"
    }
}

class AlertSettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_alerts", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AlertSettings> = _settings.asStateFlow()
    val current: AlertSettings get() = _settings.value

    fun update(transform: (AlertSettings) -> AlertSettings) {
        val next = transform(_settings.value)
        if (next == _settings.value) return
        _settings.value = next
        prefs.edit().apply {
            putString("adhan", next.adhanSound)
            putString("fajr", next.fajrAdhanSound)
            putString("custom_adhan", next.customAdhanUri)
            putString("custom_fajr", next.customFajrUri)
            putBoolean("silent_v2", next.respectSilentMode)
            putInt("pre", next.preReminderMinutes)
            putBoolean("salawat", next.salawatEnabled)
            putInt("salawat_int", next.salawatIntervalMinutes)
            putInt("salawat_start", next.salawatStartHour)
            putInt("salawat_end", next.salawatEndHour)
            putBoolean("salawat_fri", next.salawatFridayBoost)
            putString("salawat_voice", next.salawatVoice.name)
            putString("salawat_custom", next.salawatCustomUri)
            putInt("iqama", next.iqamaMinutes)
            putBoolean("fasting", next.fastingReminders)
            putBoolean("suhoor", next.suhoorReminder)
            putInt("suhoor_min", next.suhoorMinutes)
            putBoolean("briefing", next.briefingEnabled)
            putInt("briefing_h", next.briefingHour)
            putInt("briefing_m", next.briefingMinute)
            putBoolean("tadabbur", next.tadabburEnabled)
            putInt("tadabbur_h", next.tadabburHour)
            putBoolean("adhan_fullscreen", next.adhanFullScreen)
            putBoolean("adhan_fade", next.adhanFadeIn)
            putInt("adhan_volume", next.adhanVolume)
            putBoolean("adhan_takbeer", next.adhanTakbeerOnly)
            putInt("salawat_volume", next.salawatVolume)
            putBoolean("salawat_quiet_rec", next.salawatQuietDuringRecitation)
        }.apply()
    }

    private fun load(): AlertSettings {
        val d = AlertSettings()
        return AlertSettings(
            adhanSound = prefs.getString("adhan", null) ?: d.adhanSound,
            fajrAdhanSound = prefs.getString("fajr", null) ?: d.fajrAdhanSound,
            customAdhanUri = prefs.getString("custom_adhan", null),
            customFajrUri = prefs.getString("custom_fajr", null),
            respectSilentMode = prefs.getBoolean("silent_v2", d.respectSilentMode),
            preReminderMinutes = prefs.getInt("pre", d.preReminderMinutes),
            salawatEnabled = prefs.getBoolean("salawat", d.salawatEnabled),
            salawatIntervalMinutes = prefs.getInt("salawat_int", d.salawatIntervalMinutes),
            salawatStartHour = prefs.getInt("salawat_start", d.salawatStartHour),
            salawatEndHour = prefs.getInt("salawat_end", d.salawatEndHour),
            salawatFridayBoost = prefs.getBoolean("salawat_fri", d.salawatFridayBoost),
            salawatVoice = SalawatVoice.entries.firstOrNull { it.name == prefs.getString("salawat_voice", null) } ?: d.salawatVoice,
            salawatCustomUri = prefs.getString("salawat_custom", null),
            iqamaMinutes = prefs.getInt("iqama", d.iqamaMinutes),
            fastingReminders = prefs.getBoolean("fasting", d.fastingReminders),
            suhoorReminder = prefs.getBoolean("suhoor", d.suhoorReminder),
            suhoorMinutes = prefs.getInt("suhoor_min", d.suhoorMinutes),
            briefingEnabled = prefs.getBoolean("briefing", d.briefingEnabled),
            briefingHour = prefs.getInt("briefing_h", d.briefingHour),
            briefingMinute = prefs.getInt("briefing_m", d.briefingMinute),
            tadabburEnabled = prefs.getBoolean("tadabbur", d.tadabburEnabled),
            tadabburHour = prefs.getInt("tadabbur_h", d.tadabburHour),
            adhanFullScreen = prefs.getBoolean("adhan_fullscreen", d.adhanFullScreen),
            adhanFadeIn = prefs.getBoolean("adhan_fade", d.adhanFadeIn),
            adhanVolume = prefs.getInt("adhan_volume", d.adhanVolume),
            adhanTakbeerOnly = prefs.getBoolean("adhan_takbeer", d.adhanTakbeerOnly),
            salawatVolume = prefs.getInt("salawat_volume", d.salawatVolume),
            salawatQuietDuringRecitation = prefs.getBoolean("salawat_quiet_rec", d.salawatQuietDuringRecitation)
        )
    }

    companion object {
        @Volatile private var instance: AlertSettingsStore? = null
        fun get(context: Context): AlertSettingsStore = instance ?: synchronized(this) {
            instance ?: AlertSettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
