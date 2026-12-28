package com.example.deep

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.prefs.NoorPreferences
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import com.example.notifications.AdhanScheduler
import com.example.notifications.NoorNotifications
import java.util.Calendar
import java.util.TimeZone

/**
 * A live countdown to the next prayer that stays on the lock screen, in the status bar chip and,
 * on Android 16 phones that support Live Updates (e.g. Samsung's Now Bar on One UI 8), as a
 * promoted ongoing notification. It appears [DeepSettings.liveMinutesBefore] minutes before the
 * adhan and disappears when the prayer time comes (the adhan takes over).
 */
object LivePrayer {
    const val CHANNEL_ID = "noor_v2_live"
    private const val NOTIFICATION_ID = 4242
    private const val ACTION = "com.example.noor.LIVE_PRAYER"
    private const val EXTRA_PRAYER = "prayer"
    private const val EXTRA_AT = "at"
    /** Request codes 260..279 (AdhanScheduler uses 0..19, 100..119, 200..239, 300..339, 999). */
    private val codes = (260..279).toList()

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        NoorNotifications.ensureChannels(context)
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, com.example.i18n.Tongue.say(context, "العد التنازلي للصلاة"), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "عدّاد حيّ قبل الأذان على شاشة القفل وشريط الحالة (Live Updates)"
                group = "noor_group_prayer"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
    }

    /** Plans the countdowns of today and tomorrow (called whenever the adhan alarms are planned). */
    fun schedule(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        codes.forEach { am.cancel(pending(app, it, null)) }
        val deep = DeepSettingsStore.get(app).current
        if (!deep.livePrayerCountdown) { cancel(app); return }
        val settings = NoorPreferences.get(app).current
        val place = settings.place ?: return
        val tz = TimeZone.getTimeZone(place.timeZoneId)
        val now = System.currentTimeMillis()
        val lead = deep.liveMinutesBefore.coerceIn(5, 120) * 60_000L
        for (dayOffset in 0..1) {
            val cal = Calendar.getInstance(tz).apply { timeInMillis = now; add(Calendar.DAY_OF_YEAR, dayOffset) }
            val times = PrayerTimesCalculator.calculateFor(place.latitude, place.longitude, cal.timeInMillis, tz, settings.effectiveMethod, settings.asrSchool)
            Prayer.entries.filter { it.isObligatory }.forEach { prayer ->
                val at = times.epochMillis(prayer)
                val showAt = at - lead
                val code = 260 + dayOffset * 10 + prayer.ordinal
                when {
                    at <= now -> {}
                    showAt <= now -> show(app, prayer, at)
                    else -> {
                        val intent = Intent(app, LivePrayerReceiver::class.java).setAction(ACTION)
                            .putExtra(EXTRA_PRAYER, prayer.name).putExtra(EXTRA_AT, at)
                        AdhanScheduler.setAlarm(app, am, showAt, pending(app, code, intent))
                    }
                }
            }
        }
    }

    private fun pending(context: Context, code: Int, intent: Intent?): PendingIntent = PendingIntent.getBroadcast(
        context, code, intent ?: Intent(context, LivePrayerReceiver::class.java).setAction(ACTION),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun cancel(context: Context) {
        runCatching { context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID) }
    }

    internal fun onAlarm(context: Context, intent: Intent) {
        val prayer = runCatching { Prayer.valueOf(intent.getStringExtra(EXTRA_PRAYER).orEmpty()) }.getOrNull() ?: return
        val at = intent.getLongExtra(EXTRA_AT, 0L)
        if (at > System.currentTimeMillis()) show(context, prayer, at)
    }

    /** Posts (or refreshes) the live countdown to [prayer] at [at]. */
    fun show(context: Context, prayer: Prayer, at: Long) {
        val app = context.applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel(app)
        val now = System.currentTimeMillis()
        val lead = DeepSettingsStore.get(app).current.liveMinutesBefore.coerceIn(5, 120) * 60_000L
        val title = "أذان ${prayer.arabicName} بعد قليل"
        val body = "استعد للصلاة وتوضأ • ${formatClock(at)}"
        val tap = NoorNotifications.launchIntent(app, 261, "prayer")
        val nm = app.getSystemService(NotificationManager::class.java) ?: return
        val notification: Notification = if (Build.VERSION.SDK_INT >= 36) {
            // Android 16: a progress-centric Live Update the system can promote to the status bar chip,
            // the lock screen and (on Samsung One UI 8) the Now Bar.
            val total = (lead / 60_000L).toInt().coerceAtLeast(1)
            val done = ((now - (at - lead)) / 60_000L).toInt().coerceIn(0, total)
            val style = Notification.ProgressStyle()
                .setProgressSegments(listOf(Notification.ProgressStyle.Segment(total).setColor(0xFFD4AF37.toInt())))
                .setProgress(done)
                .setProgressTrackerIcon(android.graphics.drawable.Icon.createWithResource(app, R.drawable.ic_stat_noor))
            Notification.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_noor)
                .setContentTitle(com.example.i18n.Tongue.say(app, title))
                .setContentText(com.example.i18n.Tongue.say(app, body))
                .setStyle(style)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(true)
                .setWhen(at)
                .setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setCategory(Notification.CATEGORY_REMINDER)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setContentIntent(tap)
                .setTimeoutAfter((at - now + 60_000L).coerceAtLeast(60_000L))
                .addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })
                .also { b ->
                    // The short text shown in the status bar chip (Android 16 API, called by name to stay safe on older SDK stubs).
                    runCatching { b.javaClass.getMethod("setShortCriticalText", String::class.java).invoke(b, com.example.i18n.Tongue.say(app, prayer.arabicName)) }
                }
                .build()
        } else {
            NotificationCompat.Builder(app, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_noor)
                .setContentTitle(com.example.i18n.Tongue.say(app, title))
                .setContentText(com.example.i18n.Tongue.say(app, body))
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setShowWhen(true)
                .setWhen(at)
                .setUsesChronometer(true)
                .apply { if (Build.VERSION.SDK_INT >= 24) setChronometerCountDown(true) }
                .setProgress((lead / 60_000L).toInt(), ((now - (at - lead)) / 60_000L).toInt().coerceAtLeast(0), false)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
                .setContentIntent(tap)
                .setTimeoutAfter((at - now + 60_000L).coerceAtLeast(60_000L))
                .build()
        }
        runCatching { nm.notify(NOTIFICATION_ID, notification) }
        // Refresh the bar every few minutes until the adhan.
        val next = now + 5 * 60_000L
        if (next < at - 30_000L) {
            val am = app.getSystemService(AlarmManager::class.java) ?: return
            val intent = Intent(app, LivePrayerReceiver::class.java).setAction(ACTION)
                .putExtra(EXTRA_PRAYER, prayer.name).putExtra(EXTRA_AT, at)
            runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next, pending(app, 279, intent)) }
        }
    }

    /** Can this phone promote it to a Live Update? (Android 16+ and allowed by the user.) */
    fun canPromote(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 36) return false
        return runCatching {
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            nm.javaClass.getMethod("canPostPromotedNotifications").invoke(nm) as Boolean
        }.getOrDefault(false)
    }

    /** Opens the system page where the user allows Live Updates for the app (Android 16+). */
    fun openPromotionSettings(context: Context) {
        val intent = if (Build.VERSION.SDK_INT >= 36) Intent("android.settings.MANAGE_APP_PROMOTED_NOTIFICATIONS")
            .putExtra("android.provider.extra.APP_PACKAGE", context.packageName)
        else Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", context.packageName)
        runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.onFailure {
            runCatching {
                context.startActivity(
                    Intent("android.settings.APP_NOTIFICATION_SETTINGS").putExtra("android.provider.extra.APP_PACKAGE", context.packageName)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
        }
    }

    private fun formatClock(at: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = at }
        val h = cal.get(Calendar.HOUR).let { if (it == 0) 12 else it }
        val m = cal.get(Calendar.MINUTE)
        val ampm = if (cal.get(Calendar.AM_PM) == Calendar.AM) "ص" else "م"
        return com.example.domain.ArabicText.toArabicDigits(String.format(java.util.Locale.US, "%d:%02d", h, m)) + " " + ampm
    }
}

class LivePrayerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        LivePrayer.onAlarm(context, intent)
    }
}
