package com.example.agent

import com.example.daily.HifzOrder
import com.example.daily.QiyamAlarm
import com.example.daily.SalahStatus
import com.example.data.local.QuranStaticCatalog
import com.example.domain.ArabicText
import com.example.domain.Prayer
import com.example.ramadan.FastKind
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

private fun ar(n: Int) = ArabicText.toArabicDigits(n.toString())
private fun surahName(n: Int) = QuranStaticCatalog.allSurahs[n - 1].nameArabic

private val DAY_NAMES = mapOf(
    Calendar.SATURDAY to "السبت", Calendar.SUNDAY to "الأحد", Calendar.MONDAY to "الاثنين", Calendar.TUESDAY to "الثلاثاء",
    Calendar.WEDNESDAY to "الأربعاء", Calendar.THURSDAY to "الخميس", Calendar.FRIDAY to "الجمعة"
)

/** Something the assistant can do in the app. [summary] is what the user reads before agreeing. */
sealed interface AgentAction {
    val summary: String
    /** Opening a page or playing a surah needs no yes; changing the user's data or alarms does. */
    val needsYes: Boolean get() = true

    data class LogPrayer(val prayer: Prayer, val status: SalahStatus, val yesterday: Boolean = false) : AgentAction {
        override val summary get() = "🕌 صلاة ${prayer.arabicName}${if (yesterday) " امبارح" else ""}: ${status.arabicName}"
    }

    data class LogFast(val kind: FastKind, val yesterday: Boolean = false) : AgentAction {
        override val summary get() = "🌙 ${if (yesterday) "امبارح" else "النهارده"}: ${kind.arabicName}"
    }

    data class SetFastsOwed(val days: Int) : AgentAction {
        override val summary get() = "🌙 عليك ${ar(days)} يوم قضاء صيام"
    }

    data class SetQiyamAlarm(val alarm: QiyamAlarm) : AgentAction {
        override val summary get() = if (alarm == QiyamAlarm.OFF) "🌌 إلغاء منبّه القيام" else "🌌 منبّه القيام كل ليلة: ${alarm.arabicName}"
    }

    data class AddAppointment(val surah: Int, val weekDays: Set<Int>, val hour: Int, val minute: Int) : AgentAction {
        override val summary get() = "🗓️ تذكير بسورة ${surahName(surah)} " +
            (if (weekDays.isEmpty()) "كل يوم" else "كل " + weekDays.joinToString(" و") { DAY_NAMES[it].orEmpty() }) + " الساعة " + time(hour, minute)
    }

    data class StartKhatmah(val days: Int) : AgentAction {
        override val summary get() = "📖 ختمة جديدة في ${ar(days)} يوم (${ar((604 + days - 1) / days)} صفحة في اليوم)"
    }

    data class StartHifz(val halfPages: Int, val order: HifzOrder) : AgentAction {
        override val summary get() = "🎯 خطة حفظ: ${pages(halfPages)} في اليوم، ${order.arabicName}"
    }

    /** A new routine; its id is given when the user agrees. */
    data class SetRoutine(val routine: com.example.routines.Routine) : AgentAction {
        override val summary get() = "🎧 روتين: ${routine.whatText}، ${routine.whenText}"
    }

    data class SetPrayerReminder(val minutes: Int) : AgentAction {
        override val summary get() = if (minutes == 0) "🔔 إلغاء التنبيه قبل الصلاة" else "🔔 تنبيه قبل كل صلاة بـ${ar(minutes)} دقيقة"
    }

    data class Play(val surah: Int, val ayah: Int = 1, val reciterId: String? = null) : AgentAction {
        override val needsYes get() = false
        override val summary get() = "▶️ سورة ${surahName(surah)}" + (if (ayah > 1) " من آية ${ar(ayah)}" else "") +
            (reciterId?.let { id -> com.example.data.local.Reciters.byId(id) }?.let { " بصوت ${it.nameArabic}" } ?: "")
    }

    data class SleepTimer(val minutes: Int) : AgentAction {
        override val needsYes get() = false
        override val summary get() = "😴 التلاوة هتقف بعد ${ar(minutes)} دقيقة"
    }

    data class MakeVideo(val surah: Int, val from: Int, val to: Int) : AgentAction {
        override val needsYes get() = false
        override val summary get() = "🎬 فيديو سورة ${surahName(surah)}، آية ${ar(from)}" + if (to > from) " لـ ${ar(to)}" else ""
    }

    data class Open(val target: String, val title: String) : AgentAction {
        override val needsYes get() = false
        override val summary get() = "↗️ فتح $title"
    }

    companion object {
        internal fun time(hour: Int, minute: Int): String {
            val h = if (hour % 12 == 0) 12 else hour % 12
            return ArabicText.toArabicDigits(if (minute == 0) "$h" else "%d:%02d".format(java.util.Locale.US, h, minute)) + if (hour < 12) " الصبح" else " مساءً"
        }

        internal fun pages(halves: Int) = when (halves) {
            1 -> "نص صفحة"
            2 -> "صفحة"
            3 -> "صفحة ونص"
            4 -> "صفحتين"
            else -> if (halves % 2 == 0) "${ar(halves / 2)} صفحات" else "${ar(halves / 2)} صفحات ونص"
        }
    }
}

/** The actions as functions a cloud model can call. Whatever it sends is checked before it is shown. */
object AgentTools {
    /** Pages the assistant may open, with what they hold. */
    val PAGES = linkedMapOf(
        "TODAY" to "صفحة اليوم", "MUSHAF" to "المصحف", "PRAYER_ADHKAR" to "الصلاة والأذكار", "ramadan" to "رمضان", "salah" to "سجل الصلاة",
        "qiyam" to "قيام الليل", "appointments" to "مواعيد السور", "khatmat" to "ختماتي", "hifzplan" to "خطة الحفظ", "review" to "المراجعة الذكية",
        "mutashabihat" to "المتشابهات", "reciters" to "القراء والتحميل", "audio" to "الإذاعات", "mosque" to "مجلس النور (المسجد ثلاثي الأبعاد)", "haram" to "في رحاب الحرم (طواف وسعي ثلاثي الأبعاد للتدريب على العمرة)", "cinema" to "الوضع السينمائي", "studio" to "استوديو الفيديو", "myfilm" to "فيلم رحلتي مع القرآن",
        "arqibla" to "القبلة بالكاميرا", "zakat" to "حاسبة الزكاة", "stats" to "إنجازاتي", "backup" to "النسخ الاحتياطي", "settings" to "الإعدادات", "shazam" to "ما هذه الآية؟",
        "hisn" to "حصن المسلم والأذكار", "umrah" to "رفيق العمرة", "kids" to "ركن الأطفال", "search" to "البحث", "home" to "ترتيب صفحة اليوم",
        "sky" to "سماء الصلاة", "routines" to "روتيني", "stories" to "قصص القرآن", "hajj" to "رفيق الحج", "language" to "اللغة", "teacher" to "معلّمي (درس اليوم)", "seerah" to "رحلة السيرة (طريق الهجرة والمسجد النبوي بالأبعاد الثلاثية)", "privacy" to "الخصوصية والمصادر والرخص"
    )

    const val RULES = "\n- إذا طلب المستخدم صراحةً تنفيذ شيء في التطبيق (تسجيل صلاة أو صيام، منبه، روتين يشغّل سورة في موعد ثابت، تذكير بسورة، ختمة، خطة حفظ، تشغيل تلاوة، فتح صفحة، فيديو) فاستدعِ الدالة المناسبة بدل الشرح، ويمكن استدعاء أكثر من دالة. التطبيق سيعرض الطلب على المستخدم ليوافق، فلا تقل إنه نُفِّذ." +
        "\n- لا تستدعِ أي دالة إذا كان يسأل سؤالاً فقط، ولا تخمّن قيمة ناقصة مهمة بل اسأل عنها."

    private fun fn(name: String, description: String, required: List<String>, vararg props: Pair<String, JSONObject>) = JSONObject()
        .put("name", name).put("description", description)
        .put("parameters", JSONObject().put("type", "object").put("properties", JSONObject().apply { props.forEach { put(it.first, it.second) } }).put("required", JSONArray(required)))

    private fun int(d: String) = JSONObject().put("type", "integer").put("description", d)
    private fun bool(d: String) = JSONObject().put("type", "boolean").put("description", d)
    private fun choice(d: String, values: List<String>) = JSONObject().put("type", "string").put("description", d).put("enum", JSONArray(values))

    fun declarations(): JSONArray = JSONArray(
        listOf(
            fn("log_prayer", "Record how the user prayed one of the five prayers", listOf("prayer", "status"),
                "prayer" to choice("Prayer", Prayer.entries.filter { it.isObligatory }.map { it.name }),
                "status" to choice("JAMAAH in congregation, ON_TIME alone in time, LATE after its time, MISSED not prayed", listOf("JAMAAH", "ON_TIME", "LATE", "MISSED")),
                "yesterday" to bool("true when it is yesterday's prayer")),
            fn("log_fast", "Record today's (or yesterday's) fast", listOf("kind"),
                "kind" to choice("RAMADAN fasted a day of Ramadan, BROKEN a day of Ramadan not fasted and owed, SUNNAH voluntary, QADA making up an owed day", listOf("RAMADAN", "BROKEN", "SUNNAH", "QADA")),
                "yesterday" to bool("true for yesterday")),
            fn("set_fasts_owed", "Set how many days of fasting the user still owes", listOf("days"), "days" to int("Days owed")),
            fn("set_qiyam_alarm", "Set or cancel the nightly alarm for night prayer", listOf("when"), "when" to choice("When it rings", QiyamAlarm.entries.map { it.name })),
            fn("add_surah_reminder", "Remind the user to read a surah at a fixed time", listOf("surah", "hour"),
                "surah" to int("Surah number 1-114"), "hour" to int("0-23"), "minute" to int("0-59"),
                "week_days" to JSONObject().put("type", "array").put("description", "Days; empty for every day").put("items", choice("Day", DAYS.keys.toList()))),
            fn("start_khatmah", "Start a plan to read the whole Quran", listOf("days"), "days" to int("Days to finish in")),
            fn("start_hifz_plan", "Start a daily memorisation plan", listOf("half_pages_per_day"),
                "half_pages_per_day" to int("New half pages a day, 1-10"), "from_start" to bool("true to begin at Al-Baqarah, false to begin at juz 30")),
            fn("set_prayer_reminder", "Alert some minutes before every prayer", listOf("minutes"), "minutes" to int("0 to turn off")),
            fn("play_surah", "Play a recitation", listOf("surah"), "surah" to int("Surah number"), "ayah" to int("First ayah"),
                "reciter" to JSONObject().put("type", "string").put("description", "Reciter's full name in Arabic")),
            fn("set_routine", "Make the phone recite surahs by itself at a fixed moment, every day or on some days", listOf("surahs"),
                "surahs" to JSONObject().put("type", "array").put("description", "Surah numbers 1-114, in order").put("items", int("Surah number")),
                "prayer" to choice("The prayer it hangs on; leave out when a clock time is given", Prayer.entries.map { it.name }),
                "offset_minutes" to int("Minutes after that prayer, negative for before it, -120 to 240"),
                "hour" to int("0-23, when there is no prayer"), "minute" to int("0-59"),
                "week_days" to JSONObject().put("type", "array").put("description", "Days; empty for every day").put("items", choice("Day", DAYS.keys.toList())),
                "reciter" to JSONObject().put("type", "string").put("description", "Reciter's full name in Arabic"),
                "stop_after_minutes" to int("Stop after these minutes; 0 = play to the end")),
            fn("sleep_timer", "Stop the recitation after some minutes", listOf("minutes"), "minutes" to int("Minutes")),
            fn("make_video", "Open the video studio on some ayat", listOf("surah", "from"), "surah" to int("Surah number"), "from" to int("First ayah"), "to" to int("Last ayah")),
            fn("open_page", "Open a page of the app", listOf("page"), "page" to choice(PAGES.entries.joinToString { "${it.key}=${it.value}" }, PAGES.keys.toList()))
        )
    )

    private val DAYS = linkedMapOf(
        "SATURDAY" to Calendar.SATURDAY, "SUNDAY" to Calendar.SUNDAY, "MONDAY" to Calendar.MONDAY, "TUESDAY" to Calendar.TUESDAY,
        "WEDNESDAY" to Calendar.WEDNESDAY, "THURSDAY" to Calendar.THURSDAY, "FRIDAY" to Calendar.FRIDAY
    )

    private fun reciterNamed(name: String): String? =
        com.example.data.local.Reciters.byId(name)?.id ?: com.example.data.local.Reciters.search(name).firstOrNull()?.id

    /** The action a model asked for, or null when its values make no sense. */
    fun fromCall(name: String, a: JSONObject): AgentAction? {
        fun surah() = a.optInt("surah").takeIf { it in 1..114 }
        fun ayah(key: String, surah: Int, or: Int) = a.optInt(key, or).takeIf { it in 1..QuranStaticCatalog.allSurahs[surah - 1].ayahCount }
        return when (name) {
            "log_prayer" -> {
                val p = Prayer.entries.firstOrNull { it.isObligatory && it.name == a.optString("prayer") } ?: return null
                val s = SalahStatus.entries.firstOrNull { it.name == a.optString("status") && it != SalahStatus.NONE } ?: return null
                AgentAction.LogPrayer(p, s, a.optBoolean("yesterday"))
            }
            "log_fast" -> FastKind.entries.firstOrNull { it.name == a.optString("kind") && it != FastKind.NONE }?.let { AgentAction.LogFast(it, a.optBoolean("yesterday")) }
            "set_fasts_owed" -> a.optInt("days", -1).takeIf { it in 0..10_000 }?.let { AgentAction.SetFastsOwed(it) }
            "set_qiyam_alarm" -> QiyamAlarm.entries.firstOrNull { it.name == a.optString("when") }?.let { AgentAction.SetQiyamAlarm(it) }
            "add_surah_reminder" -> {
                val s = surah() ?: return null
                val h = a.optInt("hour", -1).takeIf { it in 0..23 } ?: return null
                val d = a.optJSONArray("week_days")?.let { w -> (0 until w.length()).mapNotNull { DAYS[w.optString(it)] }.toSet() }.orEmpty()
                AgentAction.AddAppointment(s, if (d.size == 7) emptySet() else d, h, a.optInt("minute").coerceIn(0, 59))
            }
            "start_khatmah" -> a.optInt("days").takeIf { it in 1..3650 }?.let { AgentAction.StartKhatmah(it) }
            "start_hifz_plan" -> a.optInt("half_pages_per_day").takeIf { it in 1..10 }?.let { AgentAction.StartHifz(it, if (a.optBoolean("from_start")) HifzOrder.FROM_BAQARAH else HifzOrder.FROM_AMMA) }
            "set_prayer_reminder" -> a.optInt("minutes", -1).takeIf { it in 0..60 }?.let { AgentAction.SetPrayerReminder(it) }
            "play_surah" -> surah()?.let { s -> AgentAction.Play(s, ayah("ayah", s, 1) ?: 1, a.optString("reciter").takeIf { it.isNotBlank() }?.let(::reciterNamed)) }
            "set_routine" -> {
                val surahs = a.optJSONArray("surahs")?.let { s -> (0 until s.length()).map { s.optInt(it) } }.orEmpty()
                if (surahs.isEmpty() || surahs.size > 10 || surahs.any { it !in 1..114 }) return null
                val prayer = Prayer.entries.firstOrNull { it.name == a.optString("prayer") }
                val h = a.optInt("hour", -1)
                if (prayer == null && h !in 0..23) return null
                val offset = a.optInt("offset_minutes", 20).takeIf { it in com.example.routines.Routine.OFFSETS } ?: return null
                val d = a.optJSONArray("week_days")?.let { w -> (0 until w.length()).mapNotNull { DAYS[w.optString(it)] }.toSet() }.orEmpty()
                AgentAction.SetRoutine(
                    com.example.routines.Routine(
                        "", surahs, prayer, offset, h.coerceIn(0, 23), a.optInt("minute").coerceIn(0, 59), if (d.size == 7) emptySet() else d,
                        a.optString("reciter").takeIf { it.isNotBlank() }?.let(::reciterNamed), a.optInt("stop_after_minutes").coerceIn(0, 180)
                    )
                )
            }
            "sleep_timer" -> a.optInt("minutes").takeIf { it in 1..180 }?.let { AgentAction.SleepTimer(it) }
            "make_video" -> {
                val s = surah() ?: return null
                val from = ayah("from", s, 1) ?: return null
                AgentAction.MakeVideo(s, from, (ayah("to", s, from) ?: from).coerceAtLeast(from))
            }
            "open_page" -> a.optString("page").let { k -> PAGES[k]?.let { AgentAction.Open(k, it) } }
            else -> null
        }
    }
}
