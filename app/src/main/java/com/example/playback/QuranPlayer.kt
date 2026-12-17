package com.example.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

/** One ayah to play: a local file when downloaded, otherwise streamed. */
data class AyahAudio(
    val surah: Int,
    val ayah: Int,
    val globalNumber: Int,
    val surahNameArabic: String,
    val reciterNameArabic: String,
    val url: String,
    val localFile: File?
)

data class NowPlaying(val surah: Int, val ayah: Int)

/**
 * App-wide controller of the background playback service. Plays a surah as a gapless playlist of
 * ayahs, so the current ayah is always known and highlighted, and supports repeat-each-ayah,
 * speed control and "shadowing" (pause after every ayah so the user repeats it).
 */
class QuranPlayer private constructor(private val appContext: Context) {

    private var controller: MediaController? = null
    private var pendingAction: ((MediaController) -> Unit)? = null
    private var connecting = false

    private val _nowPlaying = MutableStateFlow<NowPlaying?>(null)
    val nowPlaying: StateFlow<NowPlaying?> = _nowPlaying.asStateFlow()

    private val _isPlaying = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    /** True when shadowing mode paused at the end of an ayah and waits for the user. */
    private val _awaitingRepeat = MutableStateFlow(false)
    val awaitingRepeat: StateFlow<Boolean> = _awaitingRepeat.asStateFlow()

    /** Epoch millis when the sleep timer will stop playback, or null. */
    private val _sleepAt = MutableStateFlow<Long?>(null)
    val sleepAt: StateFlow<Long?> = _sleepAt.asStateFlow()
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var fadeStep = 0
    private val fadeRunnable = object : Runnable {
        override fun run() {
            val c = controller ?: return
            fadeStep++
            if (fadeStep >= FADE_STEPS) {
                c.pause()
                c.volume = 1f
                _sleepAt.value = null
                return
            }
            c.volume = (1f - fadeStep.toFloat() / FADE_STEPS).coerceIn(0f, 1f)
            handler.postDelayed(this, 1000L)
        }
    }

    /** Stops the recitation gently (15 s fade-out) after [minutes]; 0 cancels. */
    fun setSleepTimer(minutes: Int) {
        handler.removeCallbacks(fadeRunnable)
        controller?.volume = 1f
        if (minutes <= 0) {
            _sleepAt.value = null
            return
        }
        val total = minutes * 60_000L
        _sleepAt.value = System.currentTimeMillis() + total
        fadeStep = 0
        handler.postDelayed(fadeRunnable, (total - FADE_STEPS * 1000L).coerceAtLeast(0L))
    }

    private val _errors = MutableStateFlow<String?>(null)
    val errors: StateFlow<String?> = _errors.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            if (isPlaying) _awaitingRepeat.value = false
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            _nowPlaying.value = mediaItem?.let { parseId(it.mediaId) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                _awaitingRepeat.value = true
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                _nowPlaying.value = null
                _awaitingRepeat.value = false
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _errors.value = "تعذر تشغيل التلاوة — تأكد من الاتصال بالإنترنت أو حمّل السورة للاستماع بدونه"
            _nowPlaying.value = null
        }
    }

    private fun withController(action: (MediaController) -> Unit) {
        controller?.let {
            action(it)
            return
        }
        pendingAction = action
        if (connecting) return
        connecting = true
        val token = SessionToken(appContext, ComponentName(appContext, QuranPlaybackService::class.java))
        val future = MediaController.Builder(appContext, token).buildAsync()
        future.addListener({
            connecting = false
            val c = runCatching { future.get() }.getOrNull()
            if (c == null) {
                _errors.value = "تعذر تشغيل مشغل التلاوة"
                return@addListener
            }
            controller = c
            c.addListener(listener)
            pendingAction?.invoke(c)
            pendingAction = null
        }, ContextCompat.getMainExecutor(appContext))
    }

    fun play(
        items: List<AyahAudio>,
        startIndex: Int = 0,
        repeatEach: Int = 1,
        speed: Float = 1f,
        shadowing: Boolean = false,
        loops: Int = 1
    ) {
        if (items.isEmpty()) return
        _errors.value = null
        _awaitingRepeat.value = false
        PlaybackBridge.pauseAtEndOfEachAyah = shadowing
        val repeats = repeatEach.coerceIn(1, 10)
        val loopCount = loops.coerceIn(1, 50)
        val mediaItems = ArrayList<MediaItem>(items.size * repeats * loopCount)
        var startMediaIndex = 0
        for (loop in 0 until loopCount) items.forEachIndexed { idx, item ->
            if (loop == 0 && idx == startIndex) startMediaIndex = mediaItems.size
            repeat(repeats) { r ->
                val uri = item.localFile?.takeIf { it.exists() && it.length() > 1_000 }?.let { Uri.fromFile(it) }
                    ?: Uri.parse(item.url)
                mediaItems.add(
                    MediaItem.Builder()
                        .setMediaId("${item.surah}:${item.ayah}:${loop}_$r")
                        .setUri(uri)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle("سورة ${item.surahNameArabic} • الآية ${item.ayah}")
                                .setArtist(item.reciterNameArabic)
                                .setAlbumTitle("نور المرتل")
                                .build()
                        )
                        .build()
                )
            }
        }
        _nowPlaying.value = NowPlaying(items[startIndex.coerceIn(0, items.lastIndex)].surah, items[startIndex.coerceIn(0, items.lastIndex)].ayah)
        withController { c ->
            c.setMediaItems(mediaItems, startMediaIndex, 0L)
            c.setPlaybackSpeed(speed.coerceIn(0.5f, 2f))
            c.prepare()
            c.play()
        }
    }

    fun setSpeed(speed: Float) {
        controller?.setPlaybackSpeed(speed.coerceIn(0.5f, 2f))
    }

    fun setShadowing(enabled: Boolean) {
        PlaybackBridge.pauseAtEndOfEachAyah = enabled
    }

    /** Continue after the user repeated the ayah in shadowing mode. */
    fun continueAfterRepeat() {
        _awaitingRepeat.value = false
        controller?.play()
    }

    fun pause() {
        controller?.pause()
    }

    fun resume() {
        controller?.play()
    }

    fun stop() {
        _awaitingRepeat.value = false
        _nowPlaying.value = null
        controller?.stop()
        controller?.clearMediaItems()
    }

    fun consumeError() {
        _errors.value = null
    }

    private fun parseId(id: String): NowPlaying? {
        val p = id.split(':')
        val s = p.getOrNull(0)?.toIntOrNull() ?: return null
        val a = p.getOrNull(1)?.toIntOrNull() ?: return null
        return NowPlaying(s, a)
    }

    companion object {
        private const val FADE_STEPS = 15

        @Volatile
        private var instance: QuranPlayer? = null

        fun get(context: Context): QuranPlayer =
            instance ?: synchronized(this) {
                instance ?: QuranPlayer(context.applicationContext).also { instance = it }
            }
    }
}
