package com.example.agent

import android.content.Context
import com.example.daily.DailySettingsStore
import com.example.daily.HifzPlanStore
import com.example.daily.QiyamLog
import com.example.daily.SalahLog
import com.example.daily.SurahAppointment
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.KhatmahStore
import com.example.data.khatmah.epochDayOf
import com.example.data.local.QuranStaticCatalog
import com.example.data.prefs.NoorPreferences
import com.example.domain.ArabicText
import com.example.notifications.AdhanScheduler
import com.example.notifications.AlertSettingsStore
import com.example.ramadan.FastLog
import com.example.ramadan.RamadanCalendar
import com.example.widget.NoorWidgets

/** The parts of the app the assistant can move: pages, the player, the video studio. */
interface AgentHost {
    fun agentOpen(target: String)
    fun agentPlay(surah: Int, ayah: Int, reciterId: String?)
    fun agentSleep(minutes: Int)
    fun agentVideo(surah: Int, from: Int, to: Int)
}

object AgentExecutor {
    /** Does [action]. Throws nothing the user needs to see: every action was checked when it was made. */
    fun run(context: Context, action: AgentAction, host: AgentHost?, now: Long = System.currentTimeMillis()) {
        val today = epochDayOf(now)
        when (action) {
            is AgentAction.LogPrayer -> SalahLog.get(context).set(if (action.yesterday) today - 1 else SalahLog.dayFor(action.prayer, now), action.prayer, action.status)
            is AgentAction.LogFast -> FastLog.get(context).set(if (action.yesterday) today - 1 else today, action.kind)
            is AgentAction.SetFastsOwed -> FastLog.get(context).setOwed(action.days)
            is AgentAction.SetQiyamAlarm -> { DailySettingsStore.get(context).update { it.copy(qiyamAlarm = action.alarm) }; AdhanScheduler.scheduleAll(context) }
            is AgentAction.AddAppointment -> {
                DailySettingsStore.get(context).update { s ->
                    // The same surah is moved to its new time instead of ringing twice.
                    val old = s.appointments.firstOrNull { it.surah == action.surah }
                    val a = (old ?: SurahAppointment("a$now", action.surah)).copy(weekDays = action.weekDays, everyDays = 1, anchorDay = today, hour = action.hour, minute = action.minute, enabled = true)
                    s.copy(appointments = s.appointments.filter { it !== old } + a)
                }
                AdhanScheduler.scheduleAll(context)
            }
            is AgentAction.StartKhatmah -> KhatmahStore.get(context).create("ختمة في ${ArabicText.toArabicDigits(action.days.toString())} يوم", KhatmahKind.READING, action.days, now = now)
            is AgentAction.StartHifz -> HifzPlanStore.get(context).updateSettings { it.copy(active = true, halvesPerDay = action.halfPages, order = action.order) }
            is AgentAction.SetRoutine -> {
                val store = com.example.routines.RoutineStore.get(context)
                val r = action.routine
                // Asking for the same moment again changes that routine instead of playing two at once.
                val old = store.all.value.firstOrNull { it.prayer == r.prayer && it.weekDays == r.weekDays && (if (r.prayer != null) it.offset == r.offset else it.hour == r.hour && it.minute == r.minute) }
                store.put(r.copy(id = old?.id ?: "r$now"))
                AdhanScheduler.scheduleAll(context)
            }
            is AgentAction.SetPrayerReminder -> { AlertSettingsStore.get(context).update { it.copy(preReminderMinutes = action.minutes) }; AdhanScheduler.scheduleAll(context) }
            is AgentAction.Play -> host?.agentPlay(action.surah, action.ayah, action.reciterId)
            is AgentAction.SleepTimer -> host?.agentSleep(action.minutes)
            is AgentAction.MakeVideo -> host?.agentVideo(action.surah, action.from, action.to)
            is AgentAction.Open -> host?.agentOpen(action.target)
        }
        if (action.needsYes) NoorWidgets.updateAll(context)
    }
}

/** The user's day in words: answered on the phone, or given to the model when the user allows it. */
object DayBrief {
    private val ASK = listOf("فاضلي ايه", "فاضل ايه", "فاضل علي ايه", "ناقصني ايه", "ملخص يومي", "ملخص اليوم", "عملت ايه النهارده", "يومي عامل ايه")

    fun isAsked(question: String): Boolean { val t = ArabicText.normalize(question); return ASK.any { it in t } }

    private fun ar(n: Int) = ArabicText.toArabicDigits(n.toString())

    fun text(context: Context, now: Long = System.currentTimeMillis()): String = buildString {
        val today = epochDayOf(now)
        val salah = SalahLog.get(context).state.value
        val logged = SalahLog.OBLIGATORY.filter { salah.day(today).of(it).prayed }
        append("🕌 **الصلاة:** ")
        append(if (logged.isEmpty()) "لسه مسجلتش صلاة النهارده" else "صليت " + logged.joinToString("، ") { it.arabicName })
        if (salah.qadaTotal > 0) append(" • عليك ${ar(salah.qadaTotal)} صلاة قضاء")
        append('\n')
        val open = KhatmahStore.get(context).all.value.filter { !it.isFinished && it.kind != KhatmahKind.HIFZ }
        open.forEach { k ->
            val target = k.todayTarget(today)
            val done = k.doneToday(today)
            append("📖 **${k.title}:** ").append(if (done >= target) "خلّصت ورد النهارده 🌟" else "فاضل ${ar(target - done)} صفحة من ${ar(target)}").append('\n')
        }
        if (open.isEmpty()) append("📖 **القراءة:** مفيش ختمة شغالة\n")
        HifzPlanStore.get(context).apply { refresh(now) }.state.value.takeIf { it.settings.active }?.today?.let { d ->
            append("🎯 **الحفظ:** ").append(if (d.complete) "خلّصت خطة النهارده 🌟" else "خلّصت ${ar(d.done)} من ${ar(d.tasks.size)}").append('\n')
        }
        com.example.teacher.TeacherStore.get(context).takeIf { it.state.value.on }?.let { append("👨‍🏫 **درس النهارده:** ").append(it.summary(now)).append('\n') }
        val fasts = FastLog.get(context).state.value
        val ramadan = RamadanCalendar.info(NoorPreferences.get(context).current, now)
        if (ramadan.inside) append("🌙 **رمضان:** اليوم ${ar(ramadan.dayNumber)} • ${fasts.of(today).arabicName}\n")
        else append("🌙 **رمضان:** باقي ${ar(ramadan.daysLeft)} يوم" + (if (fasts.owed > 0) " • عليك ${ar(fasts.owed)} يوم قضاء صيام" else "")).append('\n')
        val nights = QiyamLog.get(context).nights.value[QiyamLog.nightOf(now)] ?: 0
        if (nights > 0) append("🌌 **القيام:** ${ar(nights)} آية\n")
        val settings = NoorPreferences.get(context).current
        append("📍 **وقفت عند:** سورة ${QuranStaticCatalog.allSurahs[settings.lastSurah - 1].nameArabic} آية ${ar(settings.lastAyah)}")
    }
}
