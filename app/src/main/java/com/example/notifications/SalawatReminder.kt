package com.example.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.example.R
import com.example.data.prefs.NoorPreferences
import java.util.Calendar
import java.util.Locale

/** One way of sending blessings on the Prophet ﷺ, shown in the reminder and (short ones) spoken aloud. */
data class SalawatPhrase(val spoken: String, val display: String)

/**
 * Periodic reminders to send blessings on the Prophet ﷺ, with a spoken voice, a recording of the
 * user's choice, or silently. Active hours, interval and a Friday boost are configurable.
 */
object SalawatReminder {

    private const val REQUEST_CODE = 400
    private const val NOTIFICATION_ID = 7400
    const val ACTION_FIRE = "com.example.noor.SALAWAT"
    const val ACTION_DONE = "com.example.noor.SALAWAT_DONE"
    const val COUNTER_KEY = "salawat"

    val phrases = listOf(
        SalawatPhrase("صَلُّوا عَلَى رَسُولِ اللَّه", "صلّوا على رسول الله ﷺ"),
        SalawatPhrase("اللَّهُمَّ صَلِّ وَسَلِّمْ وَبَارِكْ عَلَى نَبِيِّنَا مُحَمَّد", "اللهم صلِّ وسلم وبارك على نبينا محمد ﷺ"),
        SalawatPhrase("صَلَّى اللَّهُ عَلَيْهِ وَسَلَّم", "صلى الله عليه وسلم"),
        SalawatPhrase(
            "اللَّهُمَّ صَلِّ عَلَى مُحَمَّدٍ وَعَلَى آلِ مُحَمَّد",
            "اللهم صلِّ على محمد وعلى آل محمد، كما صليت على إبراهيم وعلى آل إبراهيم، إنك حميد مجيد"
        )
    )

    val virtues = listOf(
        "«مَن صلَّى عليَّ صلاةً صلَّى اللهُ عليه بها عشرًا» — رواه مسلم",
        "«إنَّ أولى الناسِ بي يومَ القيامةِ أكثرُهم عليَّ صلاةً» — رواه الترمذي وحسّنه",
        "«البخيلُ مَن ذُكِرتُ عنده فلم يُصلِّ عليَّ» — رواه الترمذي وصححه",
        "﴿إِنَّ اللَّهَ وَمَلَائِكَتَهُ يُصَلُّونَ عَلَى النَّبِيِّ ۚ يَا أَيُّهَا الَّذِينَ آمَنُوا صَلُّوا عَلَيْهِ وَسَلِّمُوا تَسْلِيمًا﴾ [الأحزاب: 56]"
    )

    private const val FRIDAY_VIRTUE = "«أكثِروا عليَّ من الصلاةِ يومَ الجمعةِ وليلةَ الجمعةِ» — رواه البيهقي وحسّنه الألباني"

    /** Next reminder time from [now], honoring active hours and the Friday boost. */
    fun nextTime(s: AlertSettings, now: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = now }
        val friday = cal.get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        val interval = (if (friday && s.salawatFridayBoost) s.salawatIntervalMinutes / 2 else s.salawatIntervalMinutes).coerceAtLeast(10)
        cal.add(Calendar.MINUTE, interval)
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val start = s.salawatStartHour.coerceIn(0, 23)
        val end = s.salawatEndHour.coerceIn(start + 1, 24)
        if (hour < start || hour >= end) {
            if (hour >= end) cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.set(Calendar.HOUR_OF_DAY, start)
            cal.set(Calendar.MINUTE, 0)
            cal.set(Calendar.SECOND, 0)
        }
        return cal.timeInMillis
    }

    fun schedule(context: Context) {
        val app = context.applicationContext
        val am = app.getSystemService(AlarmManager::class.java) ?: return
        val pi = PendingIntent.getBroadcast(
            app, REQUEST_CODE, Intent(app, SalawatReceiver::class.java).setAction(ACTION_FIRE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        am.cancel(pi)
        val s = AlertSettingsStore.get(app).current
        val saved = app.getSharedPreferences(NEXT_PREFS, Context.MODE_PRIVATE)
        if (!s.salawatEnabled) { saved.edit().clear().apply(); return }
        val now = System.currentTimeMillis()
        // Alarms are re-planned on every launch and after every prayer: keep the time already set,
        // or a reminder every hour would be pushed back each time and might never come.
        val key = "${s.salawatIntervalMinutes}|${s.salawatStartHour}|${s.salawatEndHour}|${s.salawatFridayBoost}"
        val kept = saved.getLong("at", 0L).takeIf { saved.getString("key", null) == key && it > now + 5_000L && it <= nextTime(s, now) }
        val at = kept ?: nextTime(s, now)
        saved.edit().putLong("at", at).putString("key", key).apply()
        AdhanScheduler.setAlarm(app, am, at, pi)
    }

    private const val NEXT_PREFS = "noor_salawat_next"

    /** When the next reminder is really set to ring, or null when none is. */
    fun scheduledAt(context: Context): Long? =
        context.getSharedPreferences(NEXT_PREFS, Context.MODE_PRIVATE).getLong("at", 0L).takeIf { it > System.currentTimeMillis() }

    private fun dayKey(): String {
        val c = Calendar.getInstance()
        return "%04d%02d%02d".format(Locale.US, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    fun todayCount(context: Context): Int = NoorPreferences.get(context).dailyCounter(dayKey(), COUNTER_KEY)

    fun addToToday(context: Context, amount: Int = 1) {
        NoorPreferences.get(context).setDailyCounter(dayKey(), COUNTER_KEY, todayCount(context) + amount)
    }

    /** Shows the reminder and plays the voice (used while the app is open, e.g. "try the reminder"). */
    fun fire(context: Context, onDone: () -> Unit) {
        val phrase = phrases.random()
        NoorNotifications.postBuilt(context, NOTIFICATION_ID, notification(context, phrase))
        playVoice(context, phrase, onDone)
    }

    /**
     * The reminder when its alarm rings. The voice runs inside a short foreground service: since
     * Android 17 the system silences any app that plays sound in the background without one.
     */
    fun fireFromAlarm(context: Context, onDone: () -> Unit) {
        val s = AlertSettingsStore.get(context).current
        if (s.salawatVoice != SalawatVoice.SILENT && SalawatService.start(context)) return onDone()
        fire(context, onDone)
    }

    internal fun playVoice(context: Context, phrase: SalawatPhrase, onDone: () -> Unit) {
        val s = AlertSettingsStore.get(context).current
        val audio = context.getSystemService(AudioManager::class.java)
        val ringerNormal = audio == null || audio.ringerMode == AudioManager.RINGER_MODE_NORMAL
        val inCall = audio?.mode == AudioManager.MODE_IN_CALL || audio?.mode == AudioManager.MODE_IN_COMMUNICATION
        lastIssue = null
        if (inCall || AdhanPlayerService.isPlaying) return onDone()
        if (!ringerNormal && s.respectSilentMode) {
            lastIssue = "الموبايل صامت و«احترام وضع الصامت» شغال، فالتذكير ظهر من غير صوت"
            return onDone()
        }
        // A silent ringer mutes the notification stream: speak on the alarm stream so it is heard.
        currentAttributes = if (ringerNormal) speechAttributes else alarmSpeechAttributes
        // A recitation is playing: don't talk over the Qari unless the user wants it.
        val reciting = runCatching { com.example.playback.QuranPlayer.get(context).isPlaying.value }.getOrDefault(false)
        if (reciting && s.salawatQuietDuringRecitation) return onDone()
        val volume = s.salawatVolume.coerceIn(20, 100) / 100f
        val release = duckOthers(context)
        val done = { release(); onDone() }
        when (s.salawatVoice) {
            SalawatVoice.SILENT -> done()
            SalawatVoice.CUSTOM -> playClip(context, s.salawatCustomUri?.let(Uri::parse), volume, done) { speak(context, phrase.spoken, volume, done) }
            SalawatVoice.SPOKEN -> speak(context, phrase.spoken, volume, done)
        }
    }

    internal const val SALAWAT_NOTIFICATION = NOTIFICATION_ID

    internal fun notification(context: Context, phrase: SalawatPhrase): android.app.Notification {
        val friday = Calendar.getInstance().get(Calendar.DAY_OF_WEEK) == Calendar.FRIDAY
        val virtue = if (friday) FRIDAY_VIRTUE else virtues.random()
        val done = PendingIntent.getBroadcast(
            context, REQUEST_CODE + 1, Intent(context, SalawatReceiver::class.java).setAction(ACTION_DONE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val count = todayCount(context)
        return NoorNotifications.builder(
            context, NoorAlert.SALAWAT,
            if (friday) "🌙 جمعة مباركة — أكثِر من الصلاة على النبي ﷺ" else phrase.display,
            "${phrase.display}\n\n$virtue\n\nصلّيت اليوم: $count", NOTIFICATION_ID
        )
            .setContentText(com.example.i18n.Tongue.say(virtue))
            .setOnlyAlertOnce(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .addAction(0, com.example.i18n.Tongue.say("صلّيتُ عليه ﷺ"), done)
            .build()
    }

    /** Lowers other audio (e.g. a video) while the reminder speaks; returns the function that restores it. */
    private fun duckOthers(context: Context): () -> Unit {
        val audio = context.getSystemService(AudioManager::class.java) ?: return {}
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O) return {}
        val req = android.media.AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
            .setAudioAttributes(currentAttributes ?: speechAttributes)
            .build()
        runCatching { audio.requestAudioFocus(req) }
        var released = false
        return {
            if (!released) {
                released = true
                runCatching { audio.abandonAudioFocusRequest(req) }
            }
        }
    }

    /** Why the last reminder made no sound (shown after "try the reminder"), or null. */
    @Volatile var lastIssue: String? = null

    @Volatile private var currentAttributes: AudioAttributes? = null

    private val alarmSpeechAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    private val speechAttributes: AudioAttributes by lazy {
        AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
    }

    fun speak(context: Context, text: String, onDone: () -> Unit) = speak(context, text, 1f, onDone)

    fun speak(context: Context, text: String, volume: Float, onDone: () -> Unit) = speakWith(context, text, volume, null, onDone)

    /**
     * Speaks with the phone's default voice engine, or Google's when the default has no Arabic
     * (common on Samsung). With no Arabic voice at all a soft tone plays instead of silence.
     */
    private fun speakWith(context: Context, text: String, volume: Float, enginePackage: String?, onDone: () -> Unit) {
        val main = Handler(Looper.getMainLooper())
        var tts: TextToSpeech? = null
        var finished = false
        val finish = {
            if (!finished) {
                finished = true
                main.removeCallbacksAndMessages(null)
                runCatching { tts?.shutdown() }
                onDone()
            }
        }
        val noArabic = {
            if (!finished) {
                finished = true
                main.removeCallbacksAndMessages(null)
                runCatching { tts?.shutdown() }
                val google = "com.google.android.tts"
                val hasGoogle = runCatching { context.packageManager.getPackageInfo(google, 0); true }.getOrDefault(false)
                if (enginePackage == null && hasGoogle) {
                    speakWith(context, text, volume, google, onDone)
                } else {
                    lastIssue = "مفيش صوت عربي في محرك النطق على موبايلك — نزّل «خدمات التعرف على الكلام من Google» واختار العربي، أو اختار تسجيل من عندك. شغّلت نغمة بدل الصوت."
                    playTone(context, volume, onDone)
                }
            }
        }
        main.postDelayed({ finish() }, 12_000L)
        val listener = TextToSpeech.OnInitListener { status ->
            val engine = tts
            if (status != TextToSpeech.SUCCESS || engine == null) return@OnInitListener noArabic()
            val arabic = Locale.forLanguageTag("ar")
            val available = engine.isLanguageAvailable(arabic) >= TextToSpeech.LANG_AVAILABLE
            if (!available) return@OnInitListener noArabic()
            engine.language = arabic
            engine.setSpeechRate(0.85f)
            engine.setAudioAttributes(currentAttributes ?: speechAttributes)
            engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) {}
                override fun onDone(utteranceId: String?) { main.post { finish() } }
                @Deprecated("Deprecated in Java")
                override fun onError(utteranceId: String?) { main.post { noArabic() } }
            })
            val params = android.os.Bundle().apply { putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume.coerceIn(0.1f, 1f)) }
            engine.speak(text, TextToSpeech.QUEUE_FLUSH, params, "salawat")
        }
        tts = if (enginePackage != null) TextToSpeech(context.applicationContext, listener, enginePackage)
        else TextToSpeech(context.applicationContext, listener)
    }

    /** Last resort so the reminder is never silent: the phone's notification tone. */
    private fun playTone(context: Context, volume: Float, onDone: () -> Unit) {
        val uri = android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION)
        if (uri == null) return onDone()
        playClip(context, uri, volume, onDone) { onDone() }
    }

    private fun playClip(context: Context, uri: Uri?, volume: Float, onDone: () -> Unit, fallback: () -> Unit) {
        if (uri == null) return fallback()
        val main = Handler(Looper.getMainLooper())
        var done = false
        var player: MediaPlayer? = null
        val finish = {
            if (!done) {
                done = true
                main.removeCallbacksAndMessages(null)
                runCatching { player?.release() }
                onDone()
            }
        }
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(currentAttributes ?: speechAttributes)
                setDataSource(context, uri)
                setOnCompletionListener { finish() }
                setOnErrorListener { _, _, _ -> finish(); true }
                prepare()
                setVolume(volume, volume)
                start()
            }
            main.postDelayed({ finish() }, 9_000L)
        } catch (e: Exception) {
            runCatching { player?.release() }
            fallback()
        }
    }
}

class SalawatReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            SalawatReminder.ACTION_DONE -> {
                SalawatReminder.addToToday(context)
                SalawatService.stop(context)
                NotificationManagerCompat.from(context).cancel(7400)
                android.widget.Toast.makeText(context, com.example.i18n.Tongue.say(context, "صلّى الله عليه وسلم ✨ — ${SalawatReminder.todayCount(context)} اليوم"), android.widget.Toast.LENGTH_SHORT).show()
            }
            else -> {
                val pending = goAsync()
                SalawatReminder.schedule(context)
                SalawatReminder.fireFromAlarm(context.applicationContext) { runCatching { pending.finish() } }
            }
        }
    }
}

/** Keeps the app allowed to make sound for the few seconds the reminder speaks, then leaves only the notification. */
class SalawatService : android.app.Service() {
    private var speaking = false

    override fun onBind(intent: Intent?): android.os.IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val phrase = SalawatReminder.phrases.random()
        try {
            androidx.core.app.ServiceCompat.startForeground(
                this, SalawatReminder.SALAWAT_NOTIFICATION, SalawatReminder.notification(this, phrase),
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            )
        } catch (e: Exception) {
            android.util.Log.w("SalawatService", "Foreground start refused", e)
            NoorNotifications.postBuilt(this, SalawatReminder.SALAWAT_NOTIFICATION, SalawatReminder.notification(this, phrase))
            stopSelf()
            return START_NOT_STICKY
        }
        if (speaking) return START_NOT_STICKY
        speaking = true
        SalawatReminder.playVoice(this, phrase) {
            speaking = false
            androidx.core.app.ServiceCompat.stopForeground(this, androidx.core.app.ServiceCompat.STOP_FOREGROUND_DETACH)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    companion object {
        fun start(context: Context): Boolean = try {
            androidx.core.content.ContextCompat.startForegroundService(context, Intent(context, SalawatService::class.java))
            true
        } catch (e: Exception) {
            android.util.Log.w("SalawatService", "startForegroundService refused", e)
            false
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, SalawatService::class.java)) }
        }
    }
}
