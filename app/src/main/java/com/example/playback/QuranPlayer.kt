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
import androidx.media3.common.C
import com.example.data.remote.RecitationTimings
import com.example.data.remote.SurahTimings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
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
    val localFile: File?,
    /** Quran.com recording id when the reciter has a continuous full-surah recording. */
    val qdcId: Int? = null,
    /** Downloaded full-surah recording, when present. */
    val surahFile: File? = null,
    /** Whose listening time this counts for. */
    val reciterId: String = ""
)

data class NowPlaying(val surah: Int, val ayah: Int)

/** Something that is not a Quran recitation queue: a radio, a live channel, audio tafsir, another riwayah… */
data class StreamInfo(val title: String, val subtitle: String, val url: String, val live: Boolean, val artworkUrl: String? = null)

/** The word being recited right now (1-based within its ayah); only known in continuous mode. */
data class NowWord(val surah: Int, val ayah: Int, val word: Int)

/** Position inside the current surah recording, for the seek bar. */
data class PlayClock(val surah: Int, val positionMs: Long, val durationMs: Long, val continuous: Boolean)

/** One media item cut out of a full-surah recording. */
private class Clip(val surah: Int, val startMs: Long, val endMs: Long?, val timings: SurahTimings)

/**
 * App-wide controller of the background playback service.
 *
 * Continuous mode (default when the reciter has one): the sheikh's full-surah recording is played
 * as recorded, so there is no cut between ayat, and Quran.com's timings tell which ayah and which
 * word is being recited. Ranges, repeat-each-ayah and shadowing are clips of that same recording.
 * Otherwise (or offline without the surah) it falls back to a playlist of per-ayah files.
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

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var prepareJob: Job? = null
    private val prefs = appContext.getSharedPreferences("noor_player", Context.MODE_PRIVATE)

    /** Play the full-surah recording (no cuts between ayat) when the reciter has one. */
    private val _continuous = MutableStateFlow(prefs.getBoolean("continuous", true))
    val continuous: StateFlow<Boolean> = _continuous.asStateFlow()
    fun setContinuous(enabled: Boolean) {
        _continuous.value = enabled
        prefs.edit().putBoolean("continuous", enabled).apply()
    }

    private val _nowWord = MutableStateFlow<NowWord?>(null)
    val nowWord: StateFlow<NowWord?> = _nowWord.asStateFlow()

    private val _clock = MutableStateFlow<PlayClock?>(null)
    val clock: StateFlow<PlayClock?> = _clock.asStateFlow()

    /** True when the current queue is cut from full-surah recordings. */
    private val _isContinuous = MutableStateFlow(false)
    val isContinuous: StateFlow<Boolean> = _isContinuous.asStateFlow()

    private var clips: List<Clip> = emptyList()
    /** The last continuous request, to fall back to ayah files if the recording can't be played. */
    private class PlayRequest(val items: List<AyahAudio>, val repeatEach: Int, val speed: Float, val shadowing: Boolean, val loops: Int)
    private var lastRequest: PlayRequest? = null

    /** With the screen off nobody follows the words, so the clock looks less often and lets the phone rest. */
    @Volatile var onScreen = true

    private val ticker = object : Runnable {
        override fun run() {
            count()
            tick()
            if ((controller?.mediaItemCount ?: 0) > 0) handler.postDelayed(this, if (_isPlaying.value && onScreen) TICK_MS else 400L)
        }
    }

    private val listening = com.example.data.stats.ListeningLog.get(appContext)
    private var reciterId = ""
    private var countedAt = 0L

    /** Adds the time since the last look to the listening log, while a recitation sounds. */
    private fun count() {
        val now = android.os.SystemClock.elapsedRealtime()
        val since = (now - countedAt).coerceIn(0L, 2_000L)
        countedAt = now
        val here = _nowPlaying.value ?: return
        if (_isPlaying.value && _stream.value == null && !com.example.check.PhoneCheck.running) listening.heard(here.surah, reciterId, since)
    }

    private fun tick() {
        val c = controller ?: return
        if (c.mediaItemCount == 0) { _clock.value = null; return }
        if (_stream.value != null) {
            val live = _stream.value?.live == true
            val dur = c.duration.takeIf { it != C.TIME_UNSET && it > 0 && !live } ?: 0L
            _clock.value = PlayClock(0, c.currentPosition.coerceAtLeast(0), dur, false)
            return
        }
        val idx = c.currentMediaItemIndex
        val pos = c.currentPosition.coerceAtLeast(0)
        val clip = if (_isContinuous.value) clips.getOrNull(idx) else null
        if (clip != null) {
            val abs = clip.startMs + pos
            val v = clip.timings.verseAt(abs) ?: return
            val np = NowPlaying(clip.surah, v.ayah)
            if (_nowPlaying.value != np) _nowPlaying.value = np
            val w = NowWord(clip.surah, v.ayah, v.wordAt(abs))
            if (_nowWord.value != w) _nowWord.value = w
            _clock.value = PlayClock(clip.surah, abs, clip.timings.durationMs, true)
        } else {
            val np = _nowPlaying.value ?: return
            val dur = c.duration.takeIf { it != C.TIME_UNSET && it > 0 } ?: 0L
            _clock.value = PlayClock(np.surah, pos, dur, false)
        }
    }

    private var lastEnded: NowPlaying? = null
    /** The ayah a queue ended on (recited to its end), right after [finished] emits. */
    fun lastFinishedAyah(): Pair<Int, Int>? = lastEnded?.let { it.surah to it.ayah }

    private val _stream = MutableStateFlow<StreamInfo?>(null)
    /** The radio / stream playing now, or null while a recitation (or nothing) plays. */
    val stream: StateFlow<StreamInfo?> = _stream.asStateFlow()

    /** Plays a radio, a live channel or any audio file through the same background service. */
    fun playStream(info: StreamInfo) {
        prepareJob?.cancel()
        lastRequest = null
        clips = emptyList()
        _isContinuous.value = false
        _errors.value = null
        _awaitingRepeat.value = false
        _nowPlaying.value = null
        _nowWord.value = null
        _clock.value = null
        PlaybackBridge.pauseAtEndOfEachAyah = false
        _stream.value = info
        withController { c ->
            val meta = MediaMetadata.Builder().setTitle(info.title).setArtist(info.subtitle)
                .apply { info.artworkUrl?.let { setArtworkUri(Uri.parse(it)) } }
                .build()
            val builder = MediaItem.Builder().setMediaId("stream:" + info.url).setUri(info.url).setMediaMetadata(meta)
            if (info.url.substringBefore('?').endsWith(".m3u8")) builder.setMimeType(androidx.media3.common.MimeTypes.APPLICATION_M3U8)
            c.setMediaItem(builder.build())
            c.repeatMode = Player.REPEAT_MODE_OFF
            c.setPlaybackSpeed(1f)
            c.prepare()
            c.play()
            startTicker()
        }
    }

    private val _errors = MutableStateFlow<String?>(null)
    val errors: StateFlow<String?> = _errors.asStateFlow()

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            _isPlaying.value = isPlaying
            if (!isPlaying) listening.flush()
            if (isPlaying) _awaitingRepeat.value = false
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            if (_stream.value != null) return
            if (_isContinuous.value) tick() else _nowPlaying.value = mediaItem?.let { parseId(it.mediaId) }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady && reason == Player.PLAY_WHEN_READY_CHANGE_REASON_END_OF_MEDIA_ITEM) {
                _awaitingRepeat.value = true
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) {
                _stream.value = null
                lastEnded = _nowPlaying.value
                _nowPlaying.value = null
                _nowWord.value = null
                _clock.value = null
                _awaitingRepeat.value = false
                _finished.tryEmit(Unit)
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            if (_stream.value != null) {
                _errors.value = if (_stream.value?.live == true) "تعذر تشغيل البث — تأكد من الاتصال بالإنترنت أو جرّب إذاعة أخرى" else "تعذر تشغيل الملف — تأكد من الاتصال بالإنترنت"
                _stream.value = null
                return
            }
            // The continuous recording couldn't be streamed: carry on with the per-ayah files.
            val retry = lastRequest
            if (_isContinuous.value && retry != null) {
                lastRequest = null
                val here = _nowPlaying.value
                val idx = retry.items.indexOfFirst { here != null && it.surah == here.surah && it.ayah == here.ayah }.coerceAtLeast(0)
                forceAyahFiles = true
                play(retry.items, idx, retry.repeatEach, retry.speed, retry.shadowing, retry.loops)
                forceAyahFiles = false
                return
            }
            _errors.value = "تعذر تشغيل التلاوة — تأكد من الاتصال بالإنترنت أو حمّل السورة للاستماع بدونه"
            _nowPlaying.value = null
            _nowWord.value = null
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

    private var forceAyahFiles = false

    private val _finished = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    /** Emits when a queue plays to its end (not when stopped). */
    val finished: kotlinx.coroutines.flow.SharedFlow<Unit> = _finished

    fun play(
        items: List<AyahAudio>,
        startIndex: Int = 0,
        repeatEach: Int = 1,
        speed: Float = 1f,
        shadowing: Boolean = false,
        loops: Int = 1
    ) {
        if (items.isEmpty()) return
        _stream.value = null
        _errors.value = null
        _awaitingRepeat.value = false
        PlaybackBridge.pauseAtEndOfEachAyah = shadowing
        val start = startIndex.coerceIn(0, items.lastIndex)
        reciterId = items[start].reciterId
        _nowPlaying.value = NowPlaying(items[start].surah, items[start].ayah)
        _nowWord.value = null
        prepareJob?.cancel()
        val canUseFiles = items.all { it.url.isNotBlank() || it.localFile?.exists() == true }
        // Most reciters only have whole surahs: those are played even when the user prefers ayah files.
        val useContinuous = !forceAyahFiles && (_continuous.value || !canUseFiles) && items.all { it.qdcId != null }
        if (!useContinuous) {
            if (!canUseFiles) {
                _errors.value = "التلاوة دي محتاجة إنترنت أول مرة أو تحميل السورة"
                _nowPlaying.value = null
                return
            }
            playAyahFiles(items, start, repeatEach, speed, loops)
            return
        }
        prepareJob = scope.launch {
            val qdc = items.first().qdcId!!
            val surahs = items.map { it.surah }.distinct()
            val timings = withTimeoutOrNull(12_000) {
                surahs.map { s -> async { RecitationTimings.get(appContext, qdc, s) } }.awaitAll()
            }
            if (timings == null || timings.any { it == null }) {
                if (canUseFiles) playAyahFiles(items, start, repeatEach, speed, loops)
                else {
                    _errors.value = "تعذر الوصول لتلاوة السورة — تأكد من الإنترنت أو حمّل السورة"
                    _nowPlaying.value = null
                }
                return@launch
            }
            val bySurah = surahs.zip(timings.map { it!! }).toMap()
            lastRequest = if (canUseFiles) PlayRequest(items, repeatEach, speed, shadowing, loops) else null
            playClips(items, start, repeatEach, speed, shadowing, loops, bySurah)
        }
    }

    private fun playAyahFiles(items: List<AyahAudio>, startIndex: Int, repeatEach: Int, speed: Float, loops: Int) {
        _isContinuous.value = false
        clips = emptyList()
        lastRequest = null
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
                        .setMediaMetadata(metadata(item, "سورة ${item.surahNameArabic} • الآية ${item.ayah}"))
                        .build()
                )
            }
        }
        withController { c ->
            c.setMediaItems(mediaItems, startMediaIndex, 0L)
            c.setPlaybackSpeed(speed.coerceIn(0.5f, 2f))
            c.prepare()
            c.play()
            startTicker()
        }
    }

    /**
     * Cuts the queue out of full-surah recordings. Without repeat/shadowing, consecutive ayat of a
     * surah become ONE clip, so the recitation flows exactly as recorded.
     */
    private fun playClips(
        items: List<AyahAudio>,
        startIndex: Int,
        repeatEach: Int,
        speed: Float,
        shadowing: Boolean,
        loops: Int,
        timings: Map<Int, SurahTimings>
    ) {
        val repeats = repeatEach.coerceIn(1, 10)
        val loopCount = loops.coerceIn(1, 50)
        val perAyah = repeats > 1 || shadowing
        // Runs of consecutive ayat in the same surah.
        val runs = ArrayList<List<AyahAudio>>()
        if (perAyah) items.forEach { runs += listOf(it) } else {
            var cur = ArrayList<AyahAudio>()
            items.forEach { a ->
                val prev = cur.lastOrNull()
                if (prev != null && (prev.surah != a.surah || prev.ayah + 1 != a.ayah)) { runs += cur; cur = ArrayList() }
                cur += a
            }
            if (cur.isNotEmpty()) runs += cur
        }
        val startItem = items[startIndex]
        val newClips = ArrayList<Clip>()
        val mediaItems = ArrayList<MediaItem>()
        var startMediaIndex = 0
        var startOffset = 0L
        for (loop in 0 until loopCount) runs.forEachIndexed { runIdx, run ->
            val first = run.first()
            val last = run.last()
            val t = timings.getValue(first.surah)
            val clipStart = t.startOf(first.ayah)
            val clipEnd = t.endOf(last.ayah)
            if (loop == 0 && run.any { it.surah == startItem.surah && it.ayah == startItem.ayah }) {
                startMediaIndex = mediaItems.size
                startOffset = (t.startOf(startItem.ayah) - clipStart).coerceAtLeast(0)
            }
            val uri = first.surahFile?.takeIf { it.exists() && it.length() > 10_000 }?.let { Uri.fromFile(it) }
                ?: Uri.parse(t.audioUrl)
            val title = if (first.ayah == last.ayah) "سورة ${first.surahNameArabic} • الآية ${first.ayah}"
                else "سورة ${first.surahNameArabic} • الآيات ${first.ayah}–${last.ayah}"
            repeat(repeats) { r ->
                val clipping = MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clipStart)
                    .apply { if (clipEnd != null) setEndPositionMs(clipEnd) }
                    .build()
                mediaItems += MediaItem.Builder()
                    .setMediaId("c:${first.surah}:${first.ayah}:${last.ayah}:${loop}_${runIdx}_$r")
                    .setUri(uri)
                    .setCustomCacheKey(t.audioUrl)
                    .setClippingConfiguration(clipping)
                    .setMediaMetadata(metadata(first, title))
                    .build()
                newClips += Clip(first.surah, clipStart, clipEnd, t)
            }
        }
        clips = newClips
        _isContinuous.value = true
        withController { c ->
            c.setMediaItems(mediaItems, startMediaIndex, startOffset)
            c.setPlaybackSpeed(speed.coerceIn(0.5f, 2f))
            c.prepare()
            c.play()
            startTicker()
        }
    }

    private fun metadata(item: AyahAudio, title: String) = MediaMetadata.Builder()
        .setTitle(title)
        .setArtist(item.reciterNameArabic)
        .setAlbumTitle("نور المرتل")
        .build()

    private fun startTicker() {
        handler.removeCallbacks(ticker)
        countedAt = android.os.SystemClock.elapsedRealtime()
        handler.post(ticker)
    }

    /** Jumps to the next ayah (or the previous one with [delta] = -1) without leaving the queue. */
    fun skipAyah(delta: Int) {
        val c = controller ?: return
        _awaitingRepeat.value = false
        val clip = if (_isContinuous.value) clips.getOrNull(c.currentMediaItemIndex) else null
        if (clip != null) {
            val abs = clip.startMs + c.currentPosition
            val v = clip.timings.verseAt(abs) ?: return
            // "Previous" restarts the current ayah when it's been playing for a while, like any player.
            val targetAyah = when {
                delta < 0 && abs - v.fromMs > 2_500 -> v.ayah
                else -> v.ayah + delta
            }
            val target = clip.timings.verse(targetAyah)
            val inClip = target != null && target.fromMs >= clip.startMs && (clip.endMs == null || target.fromMs < clip.endMs)
            when {
                inClip -> c.seekTo(target!!.fromMs - clip.startMs)
                delta > 0 && c.hasNextMediaItem() -> c.seekToNextMediaItem()
                delta < 0 && c.hasPreviousMediaItem() -> c.seekToPreviousMediaItem()
                delta < 0 -> c.seekTo(0)
            }
        } else {
            if (delta > 0 && c.hasNextMediaItem()) c.seekToNextMediaItem()
            else if (delta < 0) { if (c.hasPreviousMediaItem() && c.currentPosition < 2_500) c.seekToPreviousMediaItem() else c.seekTo(0) }
        }
        if (!c.isPlaying) c.play()
        tick()
    }

    /** Seek bar: [positionMs] is in the surah recording (continuous) or in the ayah file. */
    fun seekTo(positionMs: Long) {
        val c = controller ?: return
        val clip = if (_isContinuous.value) clips.getOrNull(c.currentMediaItemIndex) else null
        if (clip != null) {
            val end = clip.endMs ?: clip.timings.durationMs
            c.seekTo((positionMs.coerceIn(clip.startMs, end) - clip.startMs).coerceAtLeast(0))
        } else c.seekTo(positionMs.coerceAtLeast(0))
        tick()
    }

    /** Start and end of the current clip in the recording (the playable part of the seek bar). */
    fun clipBounds(): Pair<Long, Long>? {
        val c = controller ?: return null
        val clip = (if (_isContinuous.value) clips.getOrNull(c.currentMediaItemIndex) else null) ?: return null
        return clip.startMs to (clip.endMs ?: clip.timings.durationMs)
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
        _stream.value = null
        prepareJob?.cancel()
        lastRequest = null
        _awaitingRepeat.value = false
        _nowPlaying.value = null
        _nowWord.value = null
        _clock.value = null
        handler.removeCallbacks(ticker)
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
        private const val TICK_MS = 90L

        @Volatile
        private var instance: QuranPlayer? = null

        fun get(context: Context): QuranPlayer =
            instance ?: synchronized(this) {
                instance ?: QuranPlayer(context.applicationContext).also { instance = it }
            }
    }
}
