package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.prefs.NoorPreferences
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/**
 * Schedules the adhan, morning/evening adhkar and daily wird reminders with AlarmManager.
 * Prayer times are computed on the device, so alarms keep working without internet and are
 * re-scheduled every day, after reboot, and when the time zone changes.
 */
object AdhanScheduler {

    private const val ACTION_ALARM = "com.example.noor.ALARM"
    private const val EXTRA_KIND = "kind"
    private const val EXTRA_TITLE = "title"
    private const val EXTRA_BODY = "body"
    private const val EXTRA_ID = "nid"

    private const val KIND_PRAYER = "prayer"
    private const val KIND_ADHKAR = "adhkar"
    private const val KIND_RESCHEDULE = "reschedule"
    private const val KIND_PRE = "pre"
    private const val EXTRA_FAJR = "is_fajr"

    private val allRequestCodes: List<Int> =
        (0..19).toList() + (100..119).toList() + (200..209).toList() + (300..319).toList() + listOf(999)

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        return am.canScheduleExactAlarms()
    }

    fun scheduleAll(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        allRequestCodes.forEach { code -> am.cancel(pendingIntent(app, code, null)) }

        val settings = NoorPreferences.get(app).current
        val alerts = AlertSettingsStore.get(app).current
        SalawatReminder.schedule(app)
        runCatching { com.example.widget.NoorWidgets.updateAll(app) }
        val place = settings.place ?: return
        val tz = TimeZone.getTimeZone(place.timeZoneId)
        val now = System.currentTimeMillis()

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
                    schedule(app, am, dayOffset * 10 + prayer.ordinal, at, KIND_PRAYER, "صلاة ${prayer.arabicName}", body, prayer == Prayer.FAJR)
                }
                val pre = alerts.preReminderMinutes
                if (pre > 0 && at - pre * 60_000L > now) {
                    schedule(
                        app, am, 300 + dayOffset * 10 + prayer.ordinal, at - pre * 60_000L, KIND_PRE,
                        "بعد ${pre} دقائق: أذان ${prayer.arabicName}",
                        "استعد للصلاة وتوضأ — ${times.formatted(prayer)} حسب توقيت ${place.nameArabic}"
                    )
                }
            }
            if (settings.adhkarReminders) {
                val morning = times.epochMillis(Prayer.FAJR) + 30 * 60_000L
                val evening = times.epochMillis(Prayer.ASR) + 30 * 60_000L
                if (morning > now) {
                    schedule(app, am, 100 + dayOffset * 10, morning, KIND_ADHKAR,
                        "أذكار الصباح", "«أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ» — حان وقت أذكار الصباح.")
                }
                if (evening > now) {
                    schedule(app, am, 101 + dayOffset * 10, evening, KIND_ADHKAR,
                        "أذكار المساء", "حصّن يومك بأذكار المساء، تقبّل الله منك.")
                }
            }
            if (settings.dailyWirdReminder) {
                val wird = times.epochMillis(Prayer.ISHA) + 45 * 60_000L
                if (wird > now) {
                    schedule(app, am, 200 + dayOffset, wird, KIND_ADHKAR,
                        "وردك القرآني اليومي", "هل قرأت وردك اليوم؟ افتح المصحف وتابع من حيث توقفت.")
                }
            }
        }
        // Re-plan every day shortly after midnight.
        val midnight = Calendar.getInstance(tz).apply {
            timeInMillis = now
            add(Calendar.DAY_OF_YEAR, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 5)
            set(Calendar.SECOND, 0)
        }.timeInMillis
        schedule(app, am, 999, midnight, KIND_RESCHEDULE, "", "")
    }

    private fun schedule(context: Context, am: AlarmManager, code: Int, at: Long, kind: String, title: String, body: String, isFajr: Boolean = false) {
        val intent = Intent(context, AdhanReceiver::class.java).apply {
            action = ACTION_ALARM
            putExtra(EXTRA_FAJR, isFajr)
            putExtra(EXTRA_KIND, kind)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
            putExtra(EXTRA_ID, code)
        }
        val pi = pendingIntent(context, code, intent)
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

    internal fun handleAlarm(context: Context, intent: Intent) {
        when (intent.getStringExtra(EXTRA_KIND)) {
            KIND_PRAYER -> {
                val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
                val body = intent.getStringExtra(EXTRA_BODY).orEmpty()
                val started = AdhanPlayerService.start(context, title, body, intent.getBooleanExtra(EXTRA_FAJR, false))
                if (!started) NoorNotifications.post(context, 1000 + intent.getIntExtra(EXTRA_ID, 0), title, body, isPrayer = true)
            }
            KIND_ADHKAR, KIND_PRE -> NoorNotifications.post(
                context,
                1000 + intent.getIntExtra(EXTRA_ID, 0),
                intent.getStringExtra(EXTRA_TITLE).orEmpty(),
                intent.getStringExtra(EXTRA_BODY).orEmpty(),
                isPrayer = false
            )
        }
        scheduleAll(context)
    }
}

class AdhanReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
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

/** Restores alarms after reboot, app update, or a time / time-zone change. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AdhanScheduler.scheduleAll(context)
    }
}
