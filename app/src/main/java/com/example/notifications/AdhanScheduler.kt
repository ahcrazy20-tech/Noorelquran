package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import com.example.data.prefs.NoorPreferences
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/** One alarm the app will raise: shown in Settings as "upcoming alerts" and handed to AlarmManager. */
data class PlannedAlert(
    val code: Int,
    val at: Long,
    val kind: String,
    val alert: NoorAlert,
    val title: String,
    val body: String,
    val isFajr: Boolean = false,
    /** Auto-dismiss after this many minutes (overrides the channel default), or null. */
    val timeoutMinutes: Int? = null,
    /** A tap opens this surah (0 = the alert's usual page). */
    val openSurah: Int = 0,
    /** The routine that this alarm starts. */
    val routine: String? = null,
    /** A tap opens this page of the app. */
    val openPage: String? = null
)

/**
 * Schedules the adhan, morning/evening adhkar and daily wird reminders with AlarmManager.
 * Prayer times are computed on the device, so alarms keep working without internet and are
 * re-scheduled every day, after reboot, and when the time zone changes.
 */
object AdhanScheduler {

    private const val ACTION_ALARM = "com.example.noor.ALARM"
    const val ACTION_SNOOZE = "com.example.noor.SNOOZE"
    private const val EXTRA_KIND = "kind"
    private const val EXTRA_TITLE = "title"
    private const val EXTRA_BODY = "body"
    private const val EXTRA_ID = "nid"
    private const val EXTRA_ALERT = "alert"
    private const val EXTRA_TIMEOUT = "timeout"
    private const val EXTRA_MINUTES = "minutes"
    private const val EXTRA_SURAH = "surah"

    const val KIND_PRAYER = "prayer"
    const val KIND_ADHKAR = "adhkar"
    private const val KIND_RESCHEDULE = "reschedule"
    const val KIND_PRE = "pre"
    const val KIND_BRIEFING = "briefing"
    const val KIND_ROUTINE = "routine"
    private const val EXTRA_PAGE = "page"
    private const val EXTRA_ROUTINE = "routine_id"
    private const val EXTRA_FAJR = "is_fajr"

    private const val SNOOZE_CODE = 230

    private val allRequestCodes: List<Int> =
        (0..19).toList() + (100..119).toList() + (200..209).toList() + (300..339).toList() + (210..219).toList() +
            (240..243).toList() + (500..629).toList() + listOf(999)

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    /** Everything that will ring in the next two days, in time order. */
    fun plan(context: Context, now: Long = System.currentTimeMillis()): List<PlannedAlert> {
        val app = context.applicationContext
        val settings = NoorPreferences.get(app).current
        val alerts = AlertSettingsStore.get(app).current
        val out = ArrayList<PlannedAlert>()
        out += surahAppointments(app, now)
        out += routines(app, settings, now)
        out += teacher(app, now)
        val place = settings.place ?: return out.sortedBy { it.at }
        val tz = TimeZone.getTimeZone(place.timeZoneId)
        val qiyam = com.example.daily.DailySettingsStore.get(app).current.qiyamAlarm
        if (qiyam != com.example.daily.QiyamAlarm.OFF) {
            // Tonight, and the night after it.
            listOf(now, now + 86_400_000L).forEachIndexed { i, moment ->
                val night = com.example.daily.QiyamPlanner.night(settings, moment) ?: return@forEachIndexed
                val at = com.example.daily.QiyamPlanner.alarmAt(qiyam, night) ?: return@forEachIndexed
                if (at > now && out.none { it.kind == KIND_ADHKAR && it.alert == NoorAlert.QIYAM && kotlin.math.abs(it.at - at) < 3_600_000L }) {
                    out += PlannedAlert(
                        240 + i, at, KIND_ADHKAR, NoorAlert.QIYAM, "${qiyam.arabicName} 🌌",
                        "«ينزل ربنا تبارك وتعالى كل ليلة إلى السماء الدنيا حين يبقى ثلث الليل الآخر، يقول: من يدعوني فأستجيب له» — متفق عليه",
                        timeoutMinutes = ((night.fajr - at) / 60_000L).toInt().coerceAtLeast(30)
                    )
                }
            }
        }

        for (dayOffset in 0..1) {
            val cal = Calendar.getInstance(tz)
            cal.timeInMillis = now
            cal.add(Calendar.DAY_OF_YEAR, dayOffset)
            val times = PrayerTimesCalculator.calculateFor(
                place.latitude, place.longitude, cal.timeInMillis, tz,
                settings.effectiveMethod, settings.asrSchool
            )
            Prayer.entries.filter { it.isObligatory && it in settings.prayerAlerts }.forEach { prayer ->
                val at = times.epochMillis(prayer)
                if (at > now) {
                    val body = buildString {
                        append("حان الآن موعد أذان ${prayer.arabicName} حسب توقيت ${place.nameArabic} (${times.formatted(prayer)}).")
                        if (prayer == Prayer.FAJR) append(" الصلاة خير من النوم.") else append(" حيّ على الصلاة، حيّ على الفلاح.")
                    }
                    out += PlannedAlert(dayOffset * 10 + prayer.ordinal, at, KIND_PRAYER, NoorAlert.PRAYER, "صلاة ${prayer.arabicName}", body, prayer == Prayer.FAJR)
                }
                val iqama = alerts.iqamaMinutes
                if (iqama > 0 && at + iqama * 60_000L > now) {
                    out += PlannedAlert(
                        320 + dayOffset * 10 + prayer.ordinal, at + iqama * 60_000L, KIND_ADHKAR, NoorAlert.IQAMA,
                        "إقامة صلاة ${prayer.arabicName}",
                        "قد قامت الصلاة — «أرحنا بها يا بلال». استوُوا واعتدلوا."
                    )
                }
                val pre = alerts.preReminderMinutes
                if (pre > 0 && at - pre * 60_000L > now) {
                    out += PlannedAlert(
                        300 + dayOffset * 10 + prayer.ordinal, at - pre * 60_000L, KIND_PRE, NoorAlert.PRE_PRAYER,
                        "بعد $pre دقائق: أذان ${prayer.arabicName}",
                        "استعد للصلاة وتوضأ — ${times.formatted(prayer)} حسب توقيت ${place.nameArabic}",
                        timeoutMinutes = pre
                    )
                }
            }
            if (settings.adhkarReminders) {
                val morning = times.epochMillis(Prayer.FAJR) + 30 * 60_000L
                val evening = times.epochMillis(Prayer.ASR) + 30 * 60_000L
                if (morning > now) {
                    out += PlannedAlert(100 + dayOffset * 10, morning, KIND_ADHKAR, NoorAlert.ADHKAR,
                        "أذكار الصباح", "«أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ» — حان وقت أذكار الصباح.")
                }
                if (evening > now) {
                    out += PlannedAlert(101 + dayOffset * 10, evening, KIND_ADHKAR, NoorAlert.ADHKAR,
                        "أذكار المساء", "حصّن يومك بأذكار المساء، تقبّل الله منك.")
                }
            }
            // Fasting: an evening reminder for tomorrow's sunnah fast, and suhoor in Ramadan.
            val tomorrowCal = Calendar.getInstance(tz).apply { timeInMillis = cal.timeInMillis; add(Calendar.DAY_OF_YEAR, 1) }
            val tomorrowHijri = com.example.domain.HijriUtil.hijriFor(tomorrowCal.timeInMillis, tz, settings.hijriAdjustment)
            if (alerts.fastingReminders) {
                val reason = com.example.domain.FastingCalendar.sunnahReason(tomorrowCal.get(Calendar.DAY_OF_WEEK), tomorrowHijri)
                val evening = times.epochMillis(Prayer.ISHA) + 20 * 60_000L
                if (reason != null && evening > now) {
                    out += PlannedAlert(210 + dayOffset, evening, KIND_ADHKAR, NoorAlert.FASTING, "غداً فرصة صيام 🌙", "$reason. لا تنسَ نية الصيام والسحور.")
                }
            }
            val todayHijri = com.example.domain.HijriUtil.hijriFor(cal.timeInMillis, tz, settings.hijriAdjustment)
            if (alerts.suhoorReminder && todayHijri.month == com.example.domain.FastingCalendar.RAMADAN) {
                val suhoor = times.epochMillis(Prayer.FAJR) - alerts.suhoorMinutes * 60_000L
                if (suhoor > now) {
                    out += PlannedAlert(212 + dayOffset, suhoor, KIND_ADHKAR, NoorAlert.FASTING, "وقت السحور",
                        "«تسحّروا فإن في السحور بركة» متفق عليه — الفجر ${times.formatted(Prayer.FAJR)}",
                        timeoutMinutes = alerts.suhoorMinutes)
                }
            }
            if (alerts.briefingEnabled) {
                val at = Calendar.getInstance(tz).apply {
                    timeInMillis = cal.timeInMillis
                    set(Calendar.HOUR_OF_DAY, alerts.briefingHour); set(Calendar.MINUTE, alerts.briefingMinute); set(Calendar.SECOND, 0)
                }.timeInMillis
                if (at > now) {
                    out += PlannedAlert(216 + dayOffset, at, KIND_BRIEFING, NoorAlert.BRIEFING, "نشرتك الصباحية جاهزة ☀️",
                        "اضغط لتسمع آية اليوم وذكر الصباح وورد ختمتك بالصوت")
                }
            }
            if (alerts.tadabburEnabled) {
                val at = Calendar.getInstance(tz).apply {
                    timeInMillis = cal.timeInMillis
                    set(Calendar.HOUR_OF_DAY, alerts.tadabburHour.coerceIn(0, 23)); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0)
                }.timeInMillis
                if (at > now) {
                    out += PlannedAlert(218 + dayOffset, at, KIND_ADHKAR, NoorAlert.TADABBUR, "دقيقة تدبّر 💡",
                        "آية اليوم ووقفة قصيرة معاها — دقيقة واحدة تفرق في يومك")
                }
            }
            if (settings.dailyWirdReminder) {
                val wird = times.epochMillis(Prayer.ISHA) + 45 * 60_000L
                if (wird > now) {
                    out += PlannedAlert(200 + dayOffset, wird, KIND_ADHKAR, NoorAlert.WIRD,
                        "وردك القرآني اليومي", "هل قرأت وردك اليوم؟ افتح المصحف وتابع من حيث توقفت.")
                }
            }
        }
        return out.sortedBy { it.at }
    }

    /** Surah appointments (Al-Kahf on Fridays…) of today and the next two days, in the phone's own time. */
    private fun surahAppointments(app: Context, now: Long): List<PlannedAlert> {
        val store = com.example.daily.DailySettingsStore.get(app)
        val out = ArrayList<PlannedAlert>()
        store.current.appointments.take(20).forEachIndexed { index, a ->
            if (!a.enabled) return@forEachIndexed
            for (dayOffset in 0..2) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = now
                    add(Calendar.DAY_OF_YEAR, dayOffset)
                    set(Calendar.HOUR_OF_DAY, a.hour); set(Calendar.MINUTE, a.minute); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                val day = com.example.data.khatmah.epochDayOf(cal.timeInMillis)
                if (cal.timeInMillis <= now || !a.isOn(day, cal.get(Calendar.DAY_OF_WEEK)) || store.isAppointmentDone(a.id, day)) continue
                val name = com.example.data.local.QuranStaticCatalog.allSurahs.first { it.number == a.surah }.nameArabic
                out += PlannedAlert(
                    500 + index * 3 + dayOffset, cal.timeInMillis, KIND_ADHKAR, NoorAlert.SURAH, "موعدك مع سورة $name 📖",
                    a.virtue.ifBlank { "اضغط وابدأ القراءة على طول." }, openSurah = a.surah
                )
            }
        }
        return out
    }

    /** The teacher's word half an hour after the usual time. It is not shown on a day that has already begun. */
    private fun teacher(app: Context, now: Long): List<PlannedAlert> {
        val store = com.example.teacher.TeacherStore.get(app)
        val s = store.state.value
        if (!s.on || !s.remind) return emptyList()
        val minute = ((store.usualStart ?: (17 * 60)) + 30).coerceAtMost(23 * 60)
        return (0..1).mapNotNull { dayOffset ->
            val at = Calendar.getInstance().apply {
                timeInMillis = now; add(Calendar.DAY_OF_YEAR, dayOffset)
                set(Calendar.HOUR_OF_DAY, minute / 60); set(Calendar.MINUTE, minute % 60); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            }.timeInMillis
            if (at <= now || dayOffset == 0 && store.activeOn(com.example.data.khatmah.epochDayOf(now))) null
            else PlannedAlert(
                620 + dayOffset, at, KIND_ADHKAR, NoorAlert.WIRD, "معلّمك مستنيك 📖",
                "درسك النهارده جاهز، وعلى قد وقتك.", openPage = "teacher"
            )
        }
    }

    /** The user's routines of today and the next two days. */
    private fun routines(app: Context, settings: com.example.data.prefs.NoorSettings, now: Long): List<PlannedAlert> {
        val place = settings.place
        val out = ArrayList<PlannedAlert>()
        com.example.routines.RoutineStore.get(app).all.value.take(com.example.routines.Routine.MAX).forEachIndexed { index, r ->
            if (!r.enabled || r.prayer != null && place == null) return@forEachIndexed
            val tz = if (r.prayer != null) TimeZone.getTimeZone(place!!.timeZoneId) else TimeZone.getDefault()
            for (dayOffset in 0..2) {
                val day = Calendar.getInstance(tz).apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, dayOffset) }
                val times = place?.let { PrayerTimesCalculator.calculateFor(it.latitude, it.longitude, day.timeInMillis, tz, settings.effectiveMethod, settings.asrSchool) }
                val at = r.at(day, times) ?: continue
                if (at > now) out += PlannedAlert(560 + index * 3 + dayOffset, at, KIND_ROUTINE, NoorAlert.SURAH, "روتينك 🎧", r.whatText, openSurah = r.surahs.first(), routine = r.id)
            }
        }
        return out
    }

    fun scheduleAll(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        allRequestCodes.forEach { code -> am.cancel(pendingIntent(app, code, null)) }
        NoorNotifications.ensureChannels(app)
        SalawatReminder.schedule(app)
        runCatching { com.example.widget.NoorWidgets.updateAll(app) }
        runCatching { com.example.deep.LivePrayer.schedule(app) }
        val tz = NoorPreferences.get(app).current.place?.let { TimeZone.getTimeZone(it.timeZoneId) } ?: TimeZone.getDefault()
        val now = System.currentTimeMillis()

        plan(app, now).forEach { p -> schedule(app, am, p) }

        // Re-plan every day shortly after midnight.
        val midnight = Calendar.getInstance(tz).apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 5)
            set(Calendar.SECOND, 0)
        }.timeInMillis
        schedule(app, am, PlannedAlert(999, midnight, KIND_RESCHEDULE, NoorAlert.PRAYER, "", ""))
    }

    private fun alarmIntent(context: Context, p: PlannedAlert): Intent =
        Intent(context, AdhanReceiver::class.java).apply {
            action = ACTION_ALARM
            putExtra(EXTRA_FAJR, p.isFajr)
            putExtra(EXTRA_KIND, p.kind)
            putExtra(EXTRA_TITLE, p.title)
            putExtra(EXTRA_BODY, p.body)
            putExtra(EXTRA_ID, p.code)
            putExtra(EXTRA_ALERT, p.alert.name)
            putExtra(EXTRA_TIMEOUT, p.timeoutMinutes ?: 0)
            putExtra(EXTRA_SURAH, p.openSurah)
            putExtra(EXTRA_ROUTINE, p.routine)
            putExtra(EXTRA_PAGE, p.openPage)
        }

    private fun schedule(context: Context, am: AlarmManager, p: PlannedAlert) {
        setAlarm(context, am, p.at, pendingIntent(context, p.code, alarmIntent(context, p)))
    }

    /** Exact and allowed in Doze when Android lets us; otherwise the closest the system allows. */
    internal fun setAlarm(context: Context, am: AlarmManager, at: Long, pi: PendingIntent) {
        try {
            if (canScheduleExact(context)) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        } catch (e: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        }
    }

    private fun pendingIntent(context: Context, code: Int, intent: Intent?): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            code,
            intent ?: Intent(context, AdhanReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

    /** "Remind me later" button: dismisses the notification and raises it again in [minutes]. */
    fun snoozeIntent(context: Context, id: Int, alert: NoorAlert, title: String, body: String, minutes: Int): PendingIntent {
        val intent = Intent(context, AdhanReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_ALERT, alert.name)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_MINUTES, minutes)
        }
        return PendingIntent.getBroadcast(context, 60_000 + id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    internal fun handleSnooze(context: Context, intent: Intent) {
        val app = context.applicationContext
        val id = intent.getIntExtra(EXTRA_ID, 0)
        NotificationManagerCompat.from(app).cancel(id)
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val minutes = intent.getIntExtra(EXTRA_MINUTES, 30).coerceIn(5, 240)
        val p = PlannedAlert(
            code = SNOOZE_CODE,
            at = System.currentTimeMillis() + minutes * 60_000L,
            kind = KIND_ADHKAR,
            alert = NoorAlert.byName(intent.getStringExtra(EXTRA_ALERT)) ?: NoorAlert.ADHKAR,
            title = intent.getStringExtra(EXTRA_TITLE).orEmpty(),
            body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        )
        schedule(app, am, p)
    }

    internal fun handleAlarm(context: Context, intent: Intent) {
        val kind = intent.getStringExtra(EXTRA_KIND)
        val id = 1000 + intent.getIntExtra(EXTRA_ID, 0)
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
        val timeout = intent.getIntExtra(EXTRA_TIMEOUT, 0).takeIf { it > 0 }
        when (kind) {
            KIND_PRAYER -> {
                val started = AdhanPlayerService.start(context, title, body, intent.getBooleanExtra(EXTRA_FAJR, false))
                if (!started) NoorNotifications.post(context, id, NoorAlert.PRAYER, title, body)
            }
            KIND_ROUTINE -> {
                val surah = intent.getIntExtra(EXTRA_SURAH, 1)
                val started = com.example.playback.RecitationStartService.startRoutine(context, intent.getStringExtra(EXTRA_ROUTINE).orEmpty())
                if (!started) NoorNotifications.post(context, id, NoorAlert.SURAH, title, "اضغط وافتح $body.") {
                    setContentIntent(com.example.widget.NoorWidgets.openSurahIntent(context, 70_000 + surah, surah))
                }
            }
            KIND_BRIEFING, KIND_ADHKAR, KIND_PRE -> {
                val alert = NoorAlert.byName(intent.getStringExtra(EXTRA_ALERT))
                    ?: if (kind == KIND_BRIEFING) NoorAlert.BRIEFING else if (kind == KIND_PRE) NoorAlert.PRE_PRAYER else NoorAlert.ADHKAR
                val surah = intent.getIntExtra(EXTRA_SURAH, 0)
                val page = intent.getStringExtra(EXTRA_PAGE)
                val teacher = if (page == "teacher") com.example.teacher.TeacherStore.get(context) else null
                val today = com.example.data.khatmah.epochDayOf(System.currentTimeMillis())
                val text = if (teacher == null) body else runCatching { com.example.daily.HifzPlanStore.get(context).refresh(); teacher.summary() }.getOrDefault(body)
                if (teacher == null || !teacher.activeOn(today)) NoorNotifications.post(context, id, alert, title, text, timeout) {
                    if (surah > 0) setContentIntent(com.example.widget.NoorWidgets.openSurahIntent(context, 70_000 + surah, surah))
                    if (page != null) setContentIntent(com.example.widget.NoorWidgets.openPageIntent(context, 71_000, page))
                }
            }
        }
        if (intent.getIntExtra(EXTRA_ID, 0) != SNOOZE_CODE) scheduleAll(context)
    }
}

class AdhanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == AdhanScheduler.ACTION_SNOOZE) {
            AdhanScheduler.handleSnooze(context, intent)
            return
        }
        AdhanScheduler.handleAlarm(context, intent)
        if (intent.getStringExtra("kind") == "reschedule") {
            // Once a day: look for a new version of the app in the background.
            val pending = goAsync()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                try {
                    com.example.update.AppUpdater.checkAndNotify(context.applicationContext)
                } finally {
                    pending.finish()
                }
            }
        }
    }
}

/** Restores alarms after reboot, app update, a time / time-zone change, or when exact alarms are allowed. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AdhanScheduler.scheduleAll(context)
    }
}
