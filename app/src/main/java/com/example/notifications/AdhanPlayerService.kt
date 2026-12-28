package com.example.notifications

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the adhan screen shows. */
data class AdhanState(val title: String, val body: String, val playing: Boolean, val isFajr: Boolean)

/**
 * Plays the full adhan at prayer time (a notification sound would be cut after ~30 seconds).
 * Shows a full-screen adhan page over the lock screen and a heads-up notification with a stop
 * button; starts softly and rises; keeps the CPU awake while playing; never plays during a call;
 * and when the phone is silent it still shows a prominent notification instead of nothing.
 */
class AdhanPlayerService : Service() {

    private var player: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private val handler = Handler(Looper.getMainLooper())
    private var title: String = ""
    private var body: String = ""
    private var isFajr = false
    private var targetVolume = 1f
    private var fadeStep = 0
    private var restoreAlarmVolume: Int? = null
    private var usingAlarmTone = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            // A stop can arrive when nothing is playing (e.g. the process was recreated): just quit.
            if (player == null && !isPlaying) {
                runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
                stopSelf()
                return START_NOT_STICKY
            }
            finish(showDua = true)
            return START_NOT_STICKY
        }
        title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "حان وقت الصلاة" }
        body = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        isFajr = intent?.getBooleanExtra(EXTRA_FAJR, false) == true

        NoorNotifications.ensureChannels(this)
        val settings = AlertSettingsStore.get(this).current
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, playingNotification(settings.adhanFullScreen),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not start foreground adhan", e)
            postPrayerNotification(this, title, body)
            stopSelf()
            return START_NOT_STICKY
        }
        _state.value = AdhanState(title, body, playing = true, isFajr = isFajr)

        val audio = getSystemService(AudioManager::class.java)
        val silent = audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
        val inCall = audio != null && (audio.mode == AudioManager.MODE_IN_CALL || audio.mode == AudioManager.MODE_IN_COMMUNICATION)
        if ((settings.respectSilentMode && silent) || inCall) {
            // No sound, but the time must still be announced clearly on the screen.
            finish(showDua = false)
            postPrayerNotification(this, title, body)
            return START_NOT_STICKY
        }
        targetVolume = (settings.adhanVolume.coerceIn(30, 100)) / 100f
        // The adhan plays on the alarm stream; if that stream is at zero nothing would be heard.
        if (audio != null) {
            val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
            if (audio.getStreamVolume(AudioManager.STREAM_ALARM) == 0 && max > 0) {
                restoreAlarmVolume = 0
                runCatching { audio.setStreamVolume(AudioManager.STREAM_ALARM, (max * 0.6f).toInt().coerceAtLeast(1), 0) }
            }
        }
        play(resolveSound(this, settings, isFajr), settings.adhanFadeIn)
        if (player == null) return START_NOT_STICKY
        val limit = when {
            settings.adhanTakbeerOnly -> TAKBEER_MS
            usingAlarmTone -> ALARM_TONE_MS
            else -> 6 * 60_000L
        }
        if (settings.adhanTakbeerOnly) handler.postDelayed({ fadeOutAndFinish() }, limit) else handler.postDelayed({ finish(showDua = true) }, limit)
        return START_NOT_STICKY
    }

    private fun play(uri: Uri?, fadeIn: Boolean) {
        if (uri == null) {
            finish(showDua = true)
            return
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        requestFocus(attrs)
        try {
            player = MediaPlayer().apply {
                setAudioAttributes(attrs)
                setWakeMode(this@AdhanPlayerService, PowerManager.PARTIAL_WAKE_LOCK)
                setDataSource(this@AdhanPlayerService, uri)
                isLooping = false
                // Many alarm tones carry ANDROID_LOOP metadata and repeat forever in MediaPlayer,
                // so the completion listener alone can't be trusted to end the adhan.
                usingAlarmTone = uri == RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM) ||
                    uri == RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                setOnCompletionListener { finish(showDua = true) }
                setOnErrorListener { _, _, _ -> finish(showDua = true); true }
                prepare()
                val start = if (fadeIn) targetVolume * 0.15f else targetVolume
                setVolume(start, start)
                start()
            }
            if (fadeIn) {
                fadeStep = 0
                handler.post(fadeInRunnable)
            }
        } catch (e: Exception) {
            Log.w(TAG, "Adhan playback failed, falling back to alarm tone", e)
            player?.release()
            player = null
            val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            if (uri != fallback && fallback != null) play(fallback, fadeIn) else finish(showDua = true)
        }
    }

    private val fadeInRunnable = object : Runnable {
        override fun run() {
            val p = player ?: return
            fadeStep++
            val v = targetVolume * (0.15f + 0.85f * (fadeStep / FADE_STEPS.toFloat())).coerceAtMost(1f)
            runCatching { p.setVolume(v, v) }
            if (fadeStep < FADE_STEPS) handler.postDelayed(this, 400L)
        }
    }

    private fun fadeOutAndFinish() {
        val p = player ?: return finish(showDua = true)
        var step = 0
        handler.removeCallbacks(fadeInRunnable)
        handler.post(object : Runnable {
            override fun run() {
                step++
                val v = targetVolume * (1f - step / 10f)
                runCatching { p.setVolume(v.coerceAtLeast(0f), v.coerceAtLeast(0f)) }
                if (step < 10) handler.postDelayed(this, 250L) else finish(showDua = true)
            }
        })
    }

    private fun requestFocus(attrs: AudioAttributes) {
        val audio = getSystemService(AudioManager::class.java) ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT).setAudioAttributes(attrs).build()
            audio.requestAudioFocus(focusRequest!!)
        }
    }

    private fun finish(showDua: Boolean) {
        handler.removeCallbacksAndMessages(null)
        player?.runCatching { stop() }
        player?.release()
        player = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let { getSystemService(AudioManager::class.java)?.abandonAudioFocusRequest(it) }
        }
        _state.value = _state.value?.copy(playing = false)
        restoreAlarmVolume?.let { v -> runCatching { getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, v, 0) } }
        restoreAlarmVolume = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (showDua && title.isNotBlank()) postFinalNotification(this, title, body)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        _state.value = _state.value?.copy(playing = false)
        super.onDestroy()
    }

    private fun playingNotification(fullScreen: Boolean) =
        NoorNotifications.builder(this, NoorAlert.ADHAN, "🕌 $title", body.ifBlank { "الله أكبر الله أكبر… حان الآن وقت الصلاة" }, 7001)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(screenIntent(this))
            .addAction(0, com.example.i18n.Tongue.say("⏹ إيقاف الأذان"), stopIntent(this))
            // Android 14+ lets the user swipe away even an ongoing notification; swiping it must
            // stop the adhan, otherwise the sound keeps playing with nothing left to stop it.
            .setDeleteIntent(dismissIntent(this))
            .apply { if (fullScreen) setFullScreenIntent(screenIntent(this@AdhanPlayerService), true) }
            .build()

    companion object {
        private const val TAG = "AdhanPlayer"
        private const val NOTIFICATION_ID = 7000
        private const val PRAYER_NOTIFICATION_ID = 7003
        private const val ACTION_STOP = "com.example.noor.STOP_ADHAN"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_BODY = "body"
        private const val EXTRA_FAJR = "fajr"
        private const val FADE_STEPS = 20
        private const val TAKBEER_MS = 25_000L
        private const val ALARM_TONE_MS = 60_000L

        private val _state = MutableStateFlow<AdhanState?>(null)
        /** The current or last adhan, for the full-screen adhan page. */
        val state: StateFlow<AdhanState?> = _state.asStateFlow()

        val isPlaying: Boolean get() = _state.value?.playing == true

        const val DUA_AFTER_ADHAN =
            "اللَّهُمَّ رَبَّ هَذِهِ الدَّعْوَةِ التَّامَّةِ، وَالصَّلَاةِ الْقَائِمَةِ، آتِ مُحَمَّدًا الْوَسِيلَةَ وَالْفَضِيلَةَ، وَابْعَثْهُ مَقَامًا مَحْمُودًا الَّذِي وَعَدْتَهُ (رواه البخاري)"

        /** Starts the adhan. Returns false if Android refused (then a normal notification is shown instead). */
        fun start(context: Context, title: String, body: String, isFajr: Boolean): Boolean {
            val intent = Intent(context, AdhanPlayerService::class.java)
                .putExtra(EXTRA_TITLE, title)
                .putExtra(EXTRA_BODY, body)
                .putExtra(EXTRA_FAJR, isFajr)
            return try {
                ContextCompat.startForegroundService(context, intent)
                true
            } catch (e: Exception) {
                Log.w(TAG, "startForegroundService refused", e)
                false
            }
        }

        fun stop(context: Context) {
            runCatching { context.startService(Intent(context, AdhanPlayerService::class.java).setAction(ACTION_STOP)) }
        }

        /** Android 14+ may refuse full-screen pages; then the adhan shows as a heads-up notification. */
        fun canUseFullScreen(context: Context): Boolean {
            if (Build.VERSION.SDK_INT < 34) return true
            val nm = context.getSystemService(NotificationManager::class.java) ?: return false
            return nm.canUseFullScreenIntent()
        }

        fun resolveSound(context: Context, s: AlertSettings, isFajr: Boolean): Uri? {
            val custom = when {
                isFajr && s.fajrAdhanSound == AlertSettings.SOUND_CUSTOM -> s.customFajrUri
                s.adhanSound == AlertSettings.SOUND_CUSTOM -> s.customAdhanUri
                else -> null
            }
            val customUri = custom?.let { Uri.parse(it) }?.takeIf { uri ->
                runCatching { context.contentResolver.openFileDescriptor(uri, "r")?.close(); true }.getOrDefault(false)
            }
            return customUri
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        }

        private fun stopIntent(context: Context): PendingIntent = PendingIntent.getService(
            context, 1, Intent(context, AdhanPlayerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        private fun dismissIntent(context: Context): PendingIntent = PendingIntent.getService(
            context, 7005, Intent(context, AdhanPlayerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        private fun screenIntent(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 7004,
            Intent(context, AdhanActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        /** Prominent (heads-up) "prayer time" notice used when the adhan can't be heard. */
        fun postPrayerNotification(context: Context, title: String, body: String) {
            NoorNotifications.post(
                context, PRAYER_NOTIFICATION_ID, NoorAlert.PRAYER, "🕌 $title",
                (if (body.isNotBlank()) "$body\n\n" else "") + "دعاء ما بعد الأذان:\n$DUA_AFTER_ADHAN"
            ) { prayedAction(context, title)?.let { addAction(0, com.example.i18n.Tongue.say("صلّيتها ✓"), it) } }
        }

        /** "I prayed it": logs the prayer named in [title] straight from the notification. */
        private fun prayedAction(context: Context, title: String): PendingIntent? {
            val prayer = com.example.daily.SalahLog.OBLIGATORY.firstOrNull { title.contains(it.arabicName) } ?: return null
            return PendingIntent.getBroadcast(
                context, 7010 + prayer.ordinal,
                Intent(context, com.example.daily.PrayedReceiver::class.java).putExtra("prayer", prayer.name),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        /** Calm notification left after the adhan, with the dua after the adhan. */
        fun postFinalNotification(context: Context, title: String, body: String) {
            val text = (if (body.isNotBlank()) "$body\n\n" else "") + "دعاء ما بعد الأذان:\n$DUA_AFTER_ADHAN"
            NoorNotifications.post(context, 7002, NoorAlert.AFTER_ADHAN, title, text) {
                setContentText(com.example.i18n.Tongue.say(body.ifBlank { "حان وقت الصلاة" }))
                prayedAction(context, title)?.let { addAction(0, com.example.i18n.Tongue.say("صلّيتها ✓"), it) }
            }
            runCatching { NotificationManagerCompat.from(context).cancel(PRAYER_NOTIFICATION_ID) }
        }
    }
}
