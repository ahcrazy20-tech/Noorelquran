package com.example.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Background recitation service: keeps playing with the screen off, shows lock-screen and
 * notification controls, pauses for calls and when headphones are unplugged.
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class QuranPlaybackService : MediaSessionService() {

    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        PlaybackBridge.attach(player)

        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            ?: Intent().setClassName(this, "com.example.MainActivity")
        val sessionActivity = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        mediaSession = MediaSession.Builder(this, player)
            .setSessionActivity(sessionActivity)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaSession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        PlaybackBridge.detach()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}

/** Same-process bridge for ExoPlayer-only options that are not part of the Player interface. */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
object PlaybackBridge {
    private var player: ExoPlayer? = null

    var pauseAtEndOfEachAyah: Boolean = false
        set(value) {
            field = value
            player?.pauseAtEndOfMediaItems = value
        }

    fun attach(exoPlayer: ExoPlayer) {
        player = exoPlayer
        exoPlayer.pauseAtEndOfMediaItems = pauseAtEndOfEachAyah
    }

    fun detach() {
        player = null
    }
}
