package com.example.ui.library

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.backup.BackupManager
import com.example.backup.BackupSummary
import com.example.data.quran.QuranTextStore
import com.example.data.quran.QuranVerse
import com.example.library.AudioTafsirPart
import com.example.library.BookStore
import com.example.library.JournalStore
import com.example.library.LiveChannel
import com.example.library.Mp3Quran
import com.example.library.PlayItem
import com.example.library.PlaylistStore
import com.example.library.Radio
import com.example.library.RadioRecorder
import com.example.library.RecitationVideo
import com.example.library.ReciterMoshaf
import com.example.library.Recording
import com.example.library.TadabburClip
import com.example.library.VideoType
import com.example.playback.QuranPlayer
import com.example.playback.StreamInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Loading state of a list that comes from the internet (and is cached afterwards). */
sealed interface Remote<out T> {
    data object Loading : Remote<Nothing>
    data class Ready<T>(val items: List<T>) : Remote<T>
    data object Offline : Remote<Nothing>
}

/** Radios, live channels, audio tafsir, tadabbur clips, playlists, recordings, backup and PDF export. */
class LibraryViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application
    private val api = Mp3Quran.get(app)
    private val player = QuranPlayer.get(app)
    val playlists = PlaylistStore.get(app)
    val recorder = RadioRecorder.get(app)
    val journal = JournalStore.get(app)
    val books = BookStore.get(app)
    val backup = BackupManager.get(app)
    private val quran = QuranTextStore.get(app)

    val stream: StateFlow<StreamInfo?> = player.stream
    val isPlaying: StateFlow<Boolean> = player.isPlaying

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    fun consumeMessage() { _message.value = null }
    fun say(text: String) { _message.value = text }

    // ------------------------------------------------------------------ remote lists

    private val _radios = MutableStateFlow<Remote<Radio>>(Remote.Loading)
    val radios: StateFlow<Remote<Radio>> = _radios.asStateFlow()
    private val _live = MutableStateFlow<Remote<LiveChannel>>(Remote.Loading)
    val live: StateFlow<Remote<LiveChannel>> = _live.asStateFlow()
    private val _audioTafsir = MutableStateFlow<Remote<AudioTafsirPart>>(Remote.Loading)
    val audioTafsir: StateFlow<Remote<AudioTafsirPart>> = _audioTafsir.asStateFlow()
    private val _audioTafsirName = MutableStateFlow("")
    val audioTafsirName: StateFlow<String> = _audioTafsirName.asStateFlow()
    private val _clips = MutableStateFlow<Remote<TadabburClip>>(Remote.Loading)
    val clips: StateFlow<Remote<TadabburClip>> = _clips.asStateFlow()
    private val _videos = MutableStateFlow<Remote<RecitationVideo>>(Remote.Loading)
    val videos: StateFlow<Remote<RecitationVideo>> = _videos.asStateFlow()
    private val _videoTypes = MutableStateFlow<List<VideoType>>(emptyList())
    val videoTypes: StateFlow<List<VideoType>> = _videoTypes.asStateFlow()
    private val _recordings = MutableStateFlow<Remote<ReciterMoshaf>>(Remote.Loading)
    val recordingsOfRiwayat: StateFlow<Remote<ReciterMoshaf>> = _recordings.asStateFlow()

    private fun <T> wrap(list: List<T>): Remote<T> = if (list.isEmpty()) Remote.Offline else Remote.Ready(list)

    fun loadAudio(force: Boolean = false) {
        viewModelScope.launch { _radios.value = Remote.Loading; _radios.value = wrap(api.radios(force)) }
        viewModelScope.launch { _live.value = wrap(api.liveChannels()) }
        viewModelScope.launch {
            val book = api.audioTafsirBooks().firstOrNull()
            if (book == null) { _audioTafsir.value = Remote.Offline; return@launch }
            _audioTafsirName.value = book.second
            _audioTafsir.value = wrap(api.audioTafsir(book.first))
        }
    }

    fun loadVideos() {
        viewModelScope.launch { _clips.value = wrap(api.tadabbur()) }
        viewModelScope.launch { _videoTypes.value = api.videoTypes(); _videos.value = wrap(api.videos()) }
    }

    fun loadRiwayatRecordings() {
        if (_recordings.value is Remote.Ready) return
        viewModelScope.launch { _recordings.value = wrap(api.recordings()) }
    }

    // ------------------------------------------------------------------ playing

    fun playRadio(r: Radio) = player.playStream(StreamInfo(r.name, "إذاعة القرآن الكريم — بث مباشر", r.url, live = true)).also { clearQueue() }

    fun playLive(c: LiveChannel) = player.playStream(StreamInfo(c.name, "بث مباشر من الحرمين", c.url, live = true)).also { clearQueue() }

    fun playUrl(title: String, subtitle: String, url: String) = player.playStream(StreamInfo(title, subtitle, url, live = false)).also { clearQueue() }

    fun stop() { clearQueue(); player.stop() }
    fun togglePause() { if (player.isPlaying.value) player.pause() else player.resume() }

    /** Plays an app reciter's surah (set by the main screen, which owns recitation playback). */
    var playAppSurah: (reciterId: String, surah: Int) -> Unit = { _, _ -> }

    private val _queue = MutableStateFlow<Pair<List<PlayItem>, Int>?>(null)
    /** The playlist playing now and the index of the current item. */
    val queue: StateFlow<Pair<List<PlayItem>, Int>?> = _queue.asStateFlow()
    private fun clearQueue() { _queue.value = null }

    fun playQueue(items: List<PlayItem>, start: Int = 0) {
        if (items.isEmpty()) return
        _queue.value = items to start.coerceIn(0, items.lastIndex)
        playCurrent()
    }

    fun skipInQueue(delta: Int) {
        val (items, idx) = _queue.value ?: return
        val next = idx + delta
        if (next !in items.indices) return
        _queue.value = items to next
        playCurrent()
    }

    private var queueStartedAt = 0L

    private fun playCurrent() {
        queueStartedAt = System.currentTimeMillis()
        val (items, idx) = _queue.value ?: return
        val item = items[idx]
        if (item.appReciterId != null && item.surah > 0) playAppSurah(item.appReciterId, item.surah)
        else player.playStream(StreamInfo(item.title, item.subtitle, item.url, live = false))
        _message.value = "قائمة التشغيل: ${idx + 1}/${items.size} — ${item.title}"
    }

    init {
        // A playlist moves on by itself when an item plays to its end.
        viewModelScope.launch {
            player.finished.collect {
                val (items, idx) = _queue.value ?: return@collect
                if (idx + 1 < items.size) { _queue.value = items to (idx + 1); playCurrent() } else _queue.value = null
            }
        }
        // If the user starts something else (a surah from the mushaf, a radio…), the playlist stops.
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(player.stream, player.nowPlaying) { s, np -> s to np }.collect { (s, np) ->
                val (items, idx) = _queue.value ?: return@collect
                if (System.currentTimeMillis() - queueStartedAt < 4_000) return@collect
                val item = items[idx]
                val mismatch = if (item.appReciterId != null) (s != null || (np != null && np.surah != item.surah)) else (s != null && s.url != item.url) || np != null
                if (mismatch) _queue.value = null
            }
        }
        viewModelScope.launch { runCatching { backup.autoBackupIfDue() } }
    }

    // ------------------------------------------------------------------ recording

    fun record(r: Radio) {
        if (player.stream.value?.url != r.url) playRadio(r)
        recorder.start(r)
        _message.value = "بدأ تسجيل «${r.name}» — خلّي التطبيق شغال، وبيتوقف لوحده بعد ساعتين"
    }

    fun stopRecording() { recorder.stop(); _message.value = "اتحفظ التسجيل في «تسجيلاتي»" }

    fun playRecording(rec: Recording) = playUrl(rec.title, "تسجيل إذاعة", Uri.fromFile(rec.file).toString())

    fun recordingItem(rec: Recording) = PlayItem(rec.title, "تسجيل إذاعة", Uri.fromFile(rec.file).toString())

    // ------------------------------------------------------------------ backup

    private val _pendingRestore = MutableStateFlow<Pair<JSONObject, BackupSummary>?>(null)
    val pendingRestore: StateFlow<Pair<JSONObject, BackupSummary>?> = _pendingRestore.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    fun exportBackup(uri: Uri) = viewModelScope.launch {
        _busy.value = true
        _message.value = backup.exportTo(uri).fold({ "اتحفظت النسخة الاحتياطية ✓" }, { "تعذر الحفظ: ${it.message}" })
        _busy.value = false
    }

    fun backupNow() = viewModelScope.launch {
        _busy.value = true
        _message.value = if (backup.autoBackupNow()) "اتعملت نسخة احتياطية في: ${backup.status.value.lastAutoWhere}" else "تعذر عمل النسخة الاحتياطية"
        _busy.value = false
    }

    fun shareBackup(onReady: (java.io.File) -> Unit) = viewModelScope.launch {
        runCatching { backup.exportToCache() }.onSuccess(onReady).onFailure { _message.value = "تعذر تجهيز الملف" }
    }

    fun openBackup(uri: Uri) = viewModelScope.launch {
        backup.read(uri).onSuccess { root -> _pendingRestore.value = root to backup.summarize(root) }
            .onFailure { _message.value = it.message ?: "الملف ده مش نسخة احتياطية صالحة" }
    }

    fun cancelRestore() { _pendingRestore.value = null }

    fun confirmRestore() = viewModelScope.launch {
        val (root, _) = _pendingRestore.value ?: return@launch
        _busy.value = true
        backup.restore(root).onSuccess {
            _message.value = "اترجعت بياناتك ✓ — التطبيق هيفتح من جديد"
            kotlinx.coroutines.delay(1200)
            backup.restartApp()
        }.onFailure { _message.value = "تعذر الاسترجاع: ${it.message}"; _busy.value = false }
        _pendingRestore.value = null
    }

    // ------------------------------------------------------------------ verses

    suspend fun verse(surah: Int, ayah: Int): QuranVerse? { quran.ensureLoaded(); return quran.verse(surah, ayah) }
    suspend fun verseByGlobal(n: Int): QuranVerse? { quran.ensureLoaded(); return quran.verseByGlobal(n) }
    suspend fun surahVerses(surah: Int): List<QuranVerse> { quran.ensureLoaded(); return quran.surah(surah) }
}
