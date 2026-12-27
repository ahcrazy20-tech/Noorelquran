package com.example.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.session.DefaultMediaNotificationProvider
import com.example.R
import com.example.notifications.NoorAlert
import com.example.notifications.NoorNotifications
import java.io.File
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
        // Streamed ayat are kept in a disk cache: repeating an ayah, A-B loops and replaying a page
        // don't download again, and playback keeps going on a weak connection.
        val dataSource = DefaultDataSource.Factory(this, AudioCache.factory(this))
        val player = ExoPlayer.Builder(this, MosqueRenderers(this))
            .setMediaSourceFactory(DefaultMediaSourceFactory(dataSource))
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
        // Arabic, organised notification channel (Media3's default one is called "Now playing").
        NoorNotifications.ensureChannels(this)
        setMediaNotificationProvider(
            DefaultMediaNotificationProvider.Builder(this)
                .setChannelId(NoorAlert.PLAYBACK.channelId)
                .setChannelName(R.string.channel_playback)
                .setNotificationId(7100)
                .build()
                .apply { setSmallIcon(R.drawable.ic_stat_noor) }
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

/** The usual renderers, with the echo of the mosque in the way of the sound (silent until it is opened). */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
private class MosqueRenderers(context: android.content.Context) : androidx.media3.exoplayer.DefaultRenderersFactory(context) {
    override fun buildAudioSink(context: android.content.Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): androidx.media3.exoplayer.audio.AudioSink =
        androidx.media3.exoplayer.audio.DefaultAudioSink.Builder(context)
            .setEnableFloatOutput(enableFloatOutput)
            .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
            .setAudioProcessors(arrayOf(com.example.mosque.MosqueAudioProcessor()))
            .build()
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

/** One disk cache for streamed recitations per process (SimpleCache allows a single instance per folder). */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
object AudioCache {
    private const val MAX_BYTES = 300L * 1024 * 1024
    @Volatile private var cache: SimpleCache? = null

    private fun cache(context: android.content.Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.cacheDir, "recitation_cache"),
            LeastRecentlyUsedCacheEvictor(MAX_BYTES),
            StandaloneDatabaseProvider(context.applicationContext)
        ).also { cache = it }
    }

    fun factory(context: android.content.Context): CacheDataSource.Factory =
        CacheDataSource.Factory()
            .setCache(cache(context))
            .setUpstreamDataSourceFactory(
                DefaultHttpDataSource.Factory()
                    .setAllowCrossProtocolRedirects(true)
                    .setConnectTimeoutMs(12_000)
                    .setReadTimeoutMs(15_000)
            )
            // Live radios have no length: stream them straight, without filling the cache.
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR or CacheDataSource.FLAG_IGNORE_CACHE_FOR_UNSET_LENGTH_REQUESTS)
}
