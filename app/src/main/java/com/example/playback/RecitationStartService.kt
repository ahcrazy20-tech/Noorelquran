package com.example.playback

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.notifications.NoorAlert
import com.example.notifications.NoorNotifications
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Starts the recitation while the app is closed. Android 17 refuses the sound of an app with no
 * foreground service, and the player's own service only becomes one after the sound has started,
 * so this one covers the seconds in between and then goes away.
 */
class RecitationStartService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var starting = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val notification = NoorNotifications.builder(this, NoorAlert.PLAYBACK, "نور المرتل", "جارٍ تشغيل التلاوة…", NOTIFICATION_ID)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build()
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
            )
        } catch (e: Exception) {
            Log.w("RecitationStart", "Foreground start refused", e)
            stopSelf()
            return START_NOT_STICKY
        }
        if (starting) return START_NOT_STICKY
        starting = true
        val routine = intent?.getStringExtra(EXTRA_ROUTINE)?.let { com.example.routines.RoutineStore.get(this).byId(it) }
        scope.launch {
            runCatching {
                val player = QuranPlayer.get(applicationContext)
                if (routine == null) RecitationLauncher.toggle(applicationContext)
                // A routine never cuts off what the user is already listening to.
                else if (!player.isPlaying.value) RecitationLauncher.playSurahs(applicationContext, routine.surahs, routine.reciterId)
                // Downloading the timings of a surah can take a while the first time.
                val playing = withTimeoutOrNull(25_000) { player.isPlaying.first { it } }
                if (routine != null) {
                    if (playing == null) NoorNotifications.post(applicationContext, NOTIFICATION_ID + 1, NoorAlert.SURAH, "روتينك ماشتغلش", "مقدرتش أشغّل ${routine.whatText}. غالبًا مفيش إنترنت، ولو حمّلت السورة هتشتغل من غيره.") {
                        setContentIntent(com.example.widget.NoorWidgets.openSurahIntent(applicationContext, 70_000 + routine.surahs.first(), routine.surahs.first()))
                    }
                    else if (routine.stopAfter > 0) player.setSleepTimer(routine.stopAfter)
                }
                delay(3_000)
            }
            ServiceCompat.stopForeground(this@RecitationStartService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val NOTIFICATION_ID = 7101
        private const val EXTRA_ROUTINE = "routine"

        fun start(context: Context): Boolean = start(context, Intent(context, RecitationStartService::class.java))

        /** Plays the user's routine [id]; false when Android does not let it start now. */
        fun startRoutine(context: Context, id: String): Boolean =
            start(context, Intent(context, RecitationStartService::class.java).putExtra(EXTRA_ROUTINE, id))

        private fun start(context: Context, intent: Intent): Boolean = try {
            ContextCompat.startForegroundService(context, intent)
            true
        } catch (e: Exception) {
            Log.w("RecitationStart", "startForegroundService refused", e)
            false
        }
    }
}
