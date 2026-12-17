package com.example.notifications

import android.app.NotificationChannel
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
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R

/**
 * Plays the full adhan at prayer time (a notification sound would be cut after ~30 seconds).
 * Shows a "stop" button, respects silent mode when the user wants, and leaves a notification with
 * the dua after the adhan when it finishes.
 */
class AdhanPlayerService : Service() {

    private var player: MediaPlayer? = null
    private var focusRequest: AudioFocusRequest? = null
    private val handler = Handler(Looper.getMainLooper())
    private var title: String = ""
    private var body: String = ""

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finish(showDua = true)
            return START_NOT_STICKY
        }
        title = intent?.getStringExtra(EXTRA_TITLE).orEmpty().ifBlank { "حان وقت الصلاة" }
        body = intent?.getStringExtra(EXTRA_BODY).orEmpty()
        val isFajr = intent?.getBooleanExtra(EXTRA_FAJR, false) == true

        ensureChannels(this)
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, playingNotification(),
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            )
        } catch (e: Exception) {
            Log.w(TAG, "Could not start foreground adhan", e)
            postFinalNotification(this, title, body)
            stopSelf()
            return START_NOT_STICKY
        }

        val settings = AlertSettingsStore.get(this).current
        val audio = getSystemService(AudioManager::class.java)
        val silent = audio != null && audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
        if (settings.respectSilentMode && silent) {
            finish(showDua = true)
            return START_NOT_STICKY
        }
        play(resolveSound(this, settings, isFajr))
        // Safety net: never play longer than 6 minutes.
        handler.postDelayed({ finish(showDua = true) }, 6 * 60_000L)
        return START_NOT_STICKY
    }

    private fun play(uri: Uri?) {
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
                setDataSource(this@AdhanPlayerService, uri)
                isLooping = false
                setOnCompletionListener { finish(showDua = true) }
                setOnErrorListener { _, _, _ -> finish(showDua = true); true }
                prepare()
                start()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Adhan playback failed, falling back to alarm tone", e)
            player?.release()
            player = null
            val fallback = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            if (uri != fallback && fallback != null) play(fallback) else finish(showDua = true)
        }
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
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        if (showDua && title.isNotBlank()) postFinalNotification(this, title, body)
        stopSelf()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.release()
        player = null
        super.onDestroy()
    }

    private fun playingNotification() = NotificationCompat.Builder(this, CHANNEL_PLAYING)
        .setSmallIcon(R.drawable.ic_stat_noor)
        .setColor(0xFFD4AF37.toInt())
        .setContentTitle("🕌 $title")
        .setContentText("الله أكبر الله أكبر… حان الآن وقت الصلاة")
        .setPriority(NotificationCompat.PRIORITY_MAX)
        .setCategory(NotificationCompat.CATEGORY_ALARM)
        .setOngoing(true)
        .setContentIntent(openApp(this))
        .addAction(0, "إيقاف الأذان", PendingIntent.getService(
            this, 1, Intent(this, AdhanPlayerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        ))
        .build()

    companion object {
        private const val TAG = "AdhanPlayer"
        const val CHANNEL_PLAYING = "noor_adhan_playing"
        private const val NOTIFICATION_ID = 7000
        private const val ACTION_STOP = "com.example.noor.STOP_ADHAN"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_BODY = "body"
        private const val EXTRA_FAJR = "fajr"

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

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(NotificationManager::class.java) ?: return
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_PLAYING, "صوت الأذان", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "يظهر أثناء تشغيل الأذان مع زر الإيقاف"
                    setSound(null, null)
                    enableVibration(true)
                    vibrationPattern = longArrayOf(0, 300, 150, 300)
                }
            )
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

        private fun openApp(context: Context): PendingIntent {
            val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                ?: Intent().setClassName(context, "com.example.MainActivity")
            return PendingIntent.getActivity(context, 7001, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        }

        /** Silent notification left after the adhan, with the dua after the adhan. */
        fun postFinalNotification(context: Context, title: String, body: String) {
            ensureChannels(context)
            if (!NoorNotifications.canPost(context)) return
            val text = (if (body.isNotBlank()) "$body\n\n" else "") + "دعاء ما بعد الأذان:\n$DUA_AFTER_ADHAN"
            val n = NotificationCompat.Builder(context, NoorNotifications.CHANNEL_QUIET)
                .setSmallIcon(R.drawable.ic_stat_noor)
                .setColor(0xFFD4AF37.toInt())
                .setContentTitle(title)
                .setContentText(body.ifBlank { "حان وقت الصلاة" })
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(openApp(context))
                .setAutoCancel(true)
                .build()
            runCatching { NotificationManagerCompat.from(context).notify(7002, n) }
        }
    }
}
