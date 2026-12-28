package com.example.notifications

import com.example.i18n.Tongue
import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

/** The four sections the app's notifications are organised in (Android settings show them as groups). */
enum class NoorGroup(val id: String, val arabicName: String, val description: String, val summaryId: Int) {
    PRAYER("noor_group_prayer", "الصلاة والأذان", "الأذان ودخول الوقت وما قبله والإقامة", 9101),
    REMINDERS("noor_group_reminders", "الأذكار والتذكيرات", "الأذكار والورد والصلاة على النبي ﷺ والصيام", 9102),
    QURAN("noor_group_quran", "القرآن والتلاوة", "التلاوة الجارية والنشرة الصباحية", 9103),
    APP("noor_group_app", "التطبيق", "التحديثات ورسائل التطبيق", 9104)
}

/**
 * Every kind of notification the app shows, each in its own channel so the user can tune it from
 * Android settings. Reminders that should pop up on the screen use high importance (heads-up).
 */
enum class NoorAlert(
    val channelId: String,
    val channelName: String,
    val description: String,
    val group: NoorGroup,
    val importance: Int,
    /** Play the default notification sound (false when the app plays its own audio). */
    val sound: Boolean,
    val vibration: LongArray?,
    val category: String,
    val color: Int,
    /** Drawn in the round large icon. */
    val glyph: String,
    /** Tab of the app opened by a tap (see MainActivity), or null for the home screen. */
    val openTab: String?,
    /** Auto-dismiss after this many minutes (0 = stays). Keeps the shade tidy. */
    val timeoutMinutes: Int,
    /** Offer "remind me later" on the notification. */
    val snoozable: Boolean = false
) {
    ADHAN(
        "noor_v2_adhan", "صوت الأذان", "يظهر على الشاشة أثناء رفع الأذان مع زر الإيقاف",
        NoorGroup.PRAYER, NotificationManager.IMPORTANCE_HIGH, false, longArrayOf(0, 300, 150, 300),
        NotificationCompat.CATEGORY_ALARM, 0xFFD4AF37.toInt(), "🕌", "prayer", 0
    ),
    PRAYER(
        "noor_v2_prayer", "دخول وقت الصلاة", "إشعار بارز عند دخول الوقت إذا لم يُرفع الأذان (الوضع الصامت أو أثناء مكالمة)",
        NoorGroup.PRAYER, NotificationManager.IMPORTANCE_HIGH, true, longArrayOf(0, 400, 200, 400),
        NotificationCompat.CATEGORY_ALARM, 0xFFD4AF37.toInt(), "🕌", "prayer", 60
    ),
    PRE_PRAYER(
        "noor_v2_pre_prayer", "قبل الأذان", "تنبيه قبل دخول الوقت بدقائق للاستعداد والوضوء",
        NoorGroup.PRAYER, NotificationManager.IMPORTANCE_HIGH, true, longArrayOf(0, 200, 120, 200),
        NotificationCompat.CATEGORY_REMINDER, 0xFF3FA796.toInt(), "⏳", "prayer", 30
    ),
    IQAMA(
        "noor_v2_iqama", "الإقامة", "تنبيه بموعد إقامة الصلاة بعد الأذان",
        NoorGroup.PRAYER, NotificationManager.IMPORTANCE_HIGH, true, longArrayOf(0, 250, 120, 250),
        NotificationCompat.CATEGORY_REMINDER, 0xFF3FA796.toInt(), "🤲", "prayer", 20
    ),
    AFTER_ADHAN(
        "noor_v2_after_adhan", "دعاء ما بعد الأذان", "يبقى بعد انتهاء الأذان بهدوء وبدون صوت",
        NoorGroup.PRAYER, NotificationManager.IMPORTANCE_DEFAULT, false, null,
        NotificationCompat.CATEGORY_REMINDER, 0xFFD4AF37.toInt(), "🤲", "prayer", 45
    ),
    ADHKAR(
        "noor_v2_adhkar", "أذكار الصباح والمساء", "تذكير بأذكار الصباح بعد الفجر والمساء بعد العصر",
        NoorGroup.REMINDERS, NotificationManager.IMPORTANCE_HIGH, true, longArrayOf(0, 150, 100, 150),
        NotificationCompat.CATEGORY_REMINDER, 0xFF2CA58D.toInt(), "📿", "adhkar", 180, snoozable = true
    ),
    WIRD(
        "noor_v2_wird", "الورد القرآني", "تذكير بوردك اليومي وختمتك",
        NoorGroup.REMINDERS, NotificationManager.IMPORTANCE_HIGH, true, longArrayOf(0, 150, 100, 150),
        NotificationCompat.CATEGORY_REMINDER, 0xFF8E6CC9.toInt(), "📖", "mushaf", 0, snoozable = true
    ),
    SALAWAT(
        "noor_v2_salawat", "الصلاة على النبي ﷺ", "تذكير دوري — الصوت يشغّله التطبيق نفسه حسب اختيارك",
        NoorGroup.REMINDERS, NotificationManager.IMPORTANCE_HIGH, false, longArrayOf(0, 80),
        NotificationCompat.CATEGORY_REMINDER, 0xFF2CE5B5.toInt(), "ﷺ", null, 30
    ),
    FASTING(
        "noor_v2_fasting", "الصيام والسحور", "تذكير بصيام السنن مساء اليوم السابق، والسحور في رمضان",
        NoorGroup.REMINDERS, NotificationManager.IMPORTANCE_HIGH, true, longArrayOf(0, 200, 100, 200),
        NotificationCompat.CATEGORY_REMINDER, 0xFFE0A84F.toInt(), "🌙", "prayer", 0
    ),
    QIYAM(
        "noor_v2_qiyam", "قيام الليل", "منبّه هادئ في منتصف الليل أو أول الثلث الأخير",
        NoorGroup.REMINDERS, NotificationManager.IMPORTANCE_HIGH, true, longArrayOf(0, 300, 200, 300),
        NotificationCompat.CATEGORY_ALARM, 0xFF5C7FC9.toInt(), "🌌", "qiyam", 0, snoozable = true
    ),
    SURAH(
        "noor_v2_surah", "مواعيد السور", "سورة الكهف يوم الجمعة والملك كل ليلة وأي سورة تحدد لها موعد",
        NoorGroup.QURAN, NotificationManager.IMPORTANCE_HIGH, true, longArrayOf(0, 150, 100, 150),
        NotificationCompat.CATEGORY_REMINDER, 0xFF8E6CC9.toInt(), "📖", "appointments", 0, snoozable = true
    ),
    BRIEFING(
        "noor_v2_briefing", "النشرة الصباحية", "آية اليوم وذكر الصباح وورد ختمتك بالصوت",
        NoorGroup.QURAN, NotificationManager.IMPORTANCE_DEFAULT, true, null,
        NotificationCompat.CATEGORY_RECOMMENDATION, 0xFFF2B544.toInt(), "☀️", "briefing", 240
    ),
    TADABBUR(
        "noor_v2_tadabbur", "دقيقة تدبّر", "آية اليوم مع وقفة تدبّر قصيرة ومقطع مرئي",
        NoorGroup.QURAN, NotificationManager.IMPORTANCE_DEFAULT, true, null,
        NotificationCompat.CATEGORY_RECOMMENDATION, 0xFF5FB3A1.toInt(), "💡", "tadabbur", 180, snoozable = true
    ),
    PLAYBACK(
        "noor_v2_playback", "التلاوة الجارية", "أزرار التحكم في التلاوة أثناء الاستماع",
        NoorGroup.QURAN, NotificationManager.IMPORTANCE_LOW, false, null,
        NotificationCompat.CATEGORY_TRANSPORT, 0xFFD4AF37.toInt(), "🎧", null, 0
    ),
    UPDATES(
        "noor_v2_updates", "تحديثات التطبيق", "إشعار عند توفر نسخة جديدة من نور المرتل",
        NoorGroup.APP, NotificationManager.IMPORTANCE_DEFAULT, true, null,
        NotificationCompat.CATEGORY_RECOMMENDATION, 0xFFD4AF37.toInt(), "✨", "settings", 0
    );

    companion object {
        fun byName(name: String?): NoorAlert? = entries.firstOrNull { it.name == name }
    }
}

object NoorNotifications {

    /** Channel ids used before v2.6; removed so the settings page only lists the organised channels. */
    private val LEGACY_CHANNELS = listOf(
        "noor_prayer_adhan", "noor_adhkar_alerts", "noor_quiet_info", "noor_salawat", "noor_updates", "noor_adhan_playing"
    )

    @Volatile private var channelsReady = false

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || channelsReady) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        NoorGroup.entries.forEach { g ->
            manager.createNotificationChannelGroup(
                NotificationChannelGroup(g.id, Tongue.say(context, g.arabicName)).apply {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) description = Tongue.say(g.description)
                }
            )
        }
        val soundAttrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        NoorAlert.entries.forEach { a ->
            manager.createNotificationChannel(
                NotificationChannel(a.channelId, Tongue.say(context, a.channelName), a.importance).apply {
                    description = Tongue.say(a.description)
                    group = a.group.id
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                    if (a.sound) setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION), soundAttrs)
                    else setSound(null, null)
                    if (a.vibration != null) {
                        enableVibration(true)
                        vibrationPattern = a.vibration
                    } else {
                        enableVibration(false)
                    }
                    enableLights(a.group == NoorGroup.PRAYER)
                    lightColor = a.color
                    setShowBadge(a != NoorAlert.PLAYBACK)
                }
            )
        }
        LEGACY_CHANNELS.forEach { runCatching { manager.deleteNotificationChannel(it) } }
        channelsReady = true
    }

    /** Android keeps the first name of a channel until it is told another. */
    fun renameChannels(context: Context) { channelsReady = false; ensureChannels(context) }

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** True when the user turned this kind of notification off in Android settings. */
    fun isChannelBlocked(context: Context, alert: NoorAlert): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return false
        ensureChannels(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        val ch = nm.getNotificationChannel(alert.channelId) ?: return false
        if (ch.importance == NotificationManager.IMPORTANCE_NONE) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val g = ch.group?.let { nm.getNotificationChannelGroup(it) }
            if (g?.isBlocked == true) return true
        }
        return false
    }

    /** True when this channel can still pop up on the screen (the user may have lowered it). */
    fun popsUp(context: Context, alert: NoorAlert): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return true
        val nm = context.getSystemService(NotificationManager::class.java) ?: return true
        val ch = nm.getNotificationChannel(alert.channelId) ?: return true
        return ch.importance >= NotificationManager.IMPORTANCE_HIGH
    }

    fun launchIntent(context: Context, requestCode: Int, openTab: String?): PendingIntent {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setClassName(context, "com.example.MainActivity")
        if (openTab != null) {
            launch.putExtra(com.example.widget.NoorWidgets.EXTRA_OPEN_TAB, openTab)
        }
        launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        return PendingIntent.getActivity(context, requestCode, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private val iconCache = HashMap<NoorAlert, Bitmap>()

    /** A round, coloured large icon with the alert's symbol, so each kind is recognisable at a glance. */
    fun largeIcon(context: Context, alert: NoorAlert): Bitmap? = synchronized(iconCache) {
        iconCache[alert] ?: runCatching {
            val size = (64 * context.resources.displayMetrics.density).toInt().coerceIn(96, 256)
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(bmp)
            val r = size / 2f
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = RadialGradient(r * 0.7f, r * 0.6f, r * 1.3f, lighten(alert.color), darken(alert.color), Shader.TileMode.CLAMP)
            }
            c.drawCircle(r, r, r, fill)
            val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = size * 0.04f
                color = 0x66FFFFFF
            }
            c.drawCircle(r, r, r - ring.strokeWidth, ring)
            val text = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = size * (if (alert.glyph.length > 1 && alert.glyph[0].isSurrogate()) 0.46f else 0.5f)
                color = 0xFFFFFFFF.toInt()
                typeface = Typeface.DEFAULT_BOLD
            }
            val y = r - (text.descent() + text.ascent()) / 2f
            c.drawText(alert.glyph, r, y, text)
            bmp
        }.getOrNull()?.also { iconCache[alert] = it }
    }

    private fun lighten(c: Int): Int = blend(c, 0xFFFFFFFF.toInt(), 0.25f)
    private fun darken(c: Int): Int = blend(c, 0xFF000000.toInt(), 0.35f)
    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** The common look of every notification of the app. */
    fun builder(context: Context, alert: NoorAlert, title: String, body: String, requestCode: Int): NotificationCompat.Builder {
        ensureChannels(context)
        return NotificationCompat.Builder(context, alert.channelId)
            .setSmallIcon(R.drawable.ic_stat_noor)
            .setLargeIcon(largeIcon(context, alert))
            .setColor(alert.color)
            .setContentTitle(Tongue.say(context, title))
            .setContentText(Tongue.say(body))
            .setStyle(NotificationCompat.BigTextStyle().bigText(Tongue.say(body)).setSummaryText(Tongue.say(alert.group.arabicName)))
            .setSubText(Tongue.say(alert.channelName))
            .setPriority(
                when {
                    alert.importance >= NotificationManager.IMPORTANCE_HIGH -> NotificationCompat.PRIORITY_HIGH
                    alert.importance <= NotificationManager.IMPORTANCE_LOW -> NotificationCompat.PRIORITY_LOW
                    else -> NotificationCompat.PRIORITY_DEFAULT
                }
            )
            .setCategory(alert.category)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis())
            .setContentIntent(launchIntent(context, requestCode, alert.openTab))
            .setAutoCancel(true)
            .apply {
                if (alert.timeoutMinutes > 0) setTimeoutAfter(alert.timeoutMinutes * 60_000L)
                if (!alert.sound) setSilent(alert.vibration == null)
            }
    }

    /**
     * Posts one reminder in its channel and keeps it inside its group, with a "later" action for
     * reminders that can wait. Returns false if notifications are not allowed.
     */
    fun post(
        context: Context,
        id: Int,
        alert: NoorAlert,
        title: String,
        body: String,
        timeoutMinutes: Int? = null,
        configure: (NotificationCompat.Builder.() -> Unit)? = null
    ): Boolean {
        ensureChannels(context)
        if (!canPost(context)) return false
        // Not grouped: a grouped reminder is shown collapsed to one small line in the shade.
        val b = builder(context, alert, title, body, id)
        if (timeoutMinutes != null && timeoutMinutes > 0) b.setTimeoutAfter(timeoutMinutes * 60_000L)
        if (alert.openTab != null) {
            val label = when (alert.openTab) {
                "mushaf" -> "افتح المصحف"
                "prayer" -> "مواقيت الصلاة"
                "adhkar" -> "افتح الأذكار"
                "briefing" -> "استمع الآن"
                "settings" -> "افتح التحديث"
                "qiyam" -> "ابدأ القيام"
                else -> null
            }
            if (label != null) b.addAction(0, Tongue.say(label), launchIntent(context, id + 50_000, alert.openTab))
        }
        if (alert.snoozable) {
            b.addAction(0, Tongue.say("ذكّرني بعد ٣٠ د"), AdhanScheduler.snoozeIntent(context, id, alert, title, body, 30))
        }
        configure?.invoke(b)
        return try {
            val nm = NotificationManagerCompat.from(context)
            nm.notify(id, b.build())
            NoorGroup.entries.forEach { g -> runCatching { nm.cancel(g.summaryId) } }
            true
        } catch (e: SecurityException) {
            false
        }
    }

    /** Shows an already built notification, when notifications are allowed. */
    fun postBuilt(context: Context, id: Int, notification: android.app.Notification): Boolean {
        if (!canPost(context)) return false
        return try { NotificationManagerCompat.from(context).notify(id, notification); true } catch (e: SecurityException) { false }
    }

    /** Backwards-compatible helper used by older call sites. */
    fun post(context: Context, id: Int, title: String, body: String, isPrayer: Boolean, openTab: String? = null): Boolean =
        post(context, id, if (isPrayer) NoorAlert.PRAYER else if (openTab == "briefing") NoorAlert.BRIEFING else NoorAlert.ADHKAR, title, body)
}
