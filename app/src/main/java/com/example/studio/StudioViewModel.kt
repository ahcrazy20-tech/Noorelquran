package com.example.studio

import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.QuranStaticCatalog
import com.example.data.model.ReciterInfo
import com.example.data.prefs.NoorPreferences
import com.example.data.remote.AudioDownloadManager
import com.example.data.remote.RecitationTimings
import com.example.mushaf.Quran
import com.example.stories.StoryFilm
import com.example.stories.StoryShot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Shape of the video. */
enum class VideoFormat(val arabicName: String, val use: String, val width: Int, val height: Int) {
    TALL("طولي", "حالات وريلز", 1080, 1920),
    SQUARE("مربع", "فيسبوك", 1080, 1080),
    WIDE("عرضي", "يوتيوب", 1920, 1080)
}

data class VideoSpec(
    val surah: Int = 112,
    val from: Int = 1,
    val to: Int = 4,
    val reciterId: String = "",
    val scene: Scene = Scene.NIGHT,
    val format: VideoFormat = VideoFormat.TALL,
    val highlight: Boolean = true,
    val showReciter: Boolean = true,
    val photo: Bitmap? = null
)

sealed interface StudioState {
    data object Idle : StudioState
    data class Working(val stage: String, val progress: Float) : StudioState
    /** [inGallery]: a copy was saved with the phone's videos. */
    data class Done(val file: File, val seconds: Int, val inGallery: Boolean) : StudioState
    data class Failed(val message: String) : StudioState
}

/** Makes a video of a passage: the sheikh's voice, the ayat lit word by word, and a living scene. */
class StudioViewModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()
    private val downloads = AudioDownloadManager(application)

    /** Reciters whose recording is timed word by word. */
    val reciters: List<ReciterInfo> = com.example.data.local.Reciters.all.filter { it.qdcId != null }

    private val _spec = MutableStateFlow(
        NoorPreferences.get(application).current.reciterId.let { id -> VideoSpec(reciterId = (reciters.firstOrNull { it.id == id } ?: reciters.first()).id) }
    )
    val spec: StateFlow<VideoSpec> = _spec.asStateFlow()

    private val _timeline = MutableStateFlow<AyahTimeline?>(null)
    /** The passage on the clock of the recording; null while it loads or when offline. */
    val timeline: StateFlow<AyahTimeline?> = _timeline.asStateFlow()

    private val _problem = MutableStateFlow<String?>(null)
    val problem: StateFlow<String?> = _problem.asStateFlow()

    private val _state = MutableStateFlow<StudioState>(StudioState.Idle)
    val state: StateFlow<StudioState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var exportJob: Job? = null

    fun reciter(id: String = _spec.value.reciterId): ReciterInfo = reciters.firstOrNull { it.id == id } ?: reciters.first()

    fun update(transform: (VideoSpec) -> VideoSpec) {
        val old = _spec.value
        val next = transform(old).let { s ->
            val max = QuranStaticCatalog.allSurahs[s.surah - 1].ayahCount
            val from = s.from.coerceIn(1, max)
            val to = s.to.coerceIn(from, minOf(max, from + MAX_AYAT - 1))
            // The places of the stories go only with the ayat that tell them.
            s.copy(from = from, to = to, scene = if (s.scene == Scene.STORY && !StoryFilm.covers(s.surah, from, to)) Scene.NIGHT else s.scene)
        }
        _spec.value = next
        if (_state.value !is StudioState.Working) _state.value = StudioState.Idle
        if (_timeline.value == null || old.surah != next.surah || old.from != next.from || old.to != next.to || old.reciterId != next.reciterId) load()
    }

    /** Opens the studio on an ayah chosen elsewhere. */
    fun start(surah: Int, from: Int, to: Int = from, story: Boolean = false) = update {
        it.copy(surah = surah, from = from, to = to, scene = if (story && StoryFilm.covers(surah, from, to)) Scene.STORY else it.scene)
    }

    fun load() {
        loadJob?.cancel()
        _timeline.value = null
        _problem.value = null
        val s = _spec.value
        loadJob = viewModelScope.launch {
            val built = withContext(Dispatchers.Default) { timelineFor(s) }
            _timeline.value = built
            if (built == null) _problem.value = "محتاج إنترنت مرة واحدة عشان توقيت كلمات السورة دي بصوت القارئ ده."
        }
    }

    private suspend fun timelineFor(s: VideoSpec): AyahTimeline? {
        val timings = RecitationTimings.get(app, reciter(s.reciterId).takeIf { it.has(s.surah) }?.qdcId ?: return null, s.surah) ?: return null
        val texts = Quran.ayahsOfSurah(app, s.surah).filter { it.number in s.from..s.to }.map { it.text }
        return AyahTimeline.build(timings, s.from, texts, if (s.format == VideoFormat.WIDE) 80 else 62)
    }

    fun usePhoto(uri: Uri) {
        viewModelScope.launch {
            val b = withContext(Dispatchers.IO) {
                runCatching {
                    if (Build.VERSION.SDK_INT >= 28) ImageDecoder.decodeBitmap(ImageDecoder.createSource(app.contentResolver, uri)) { d, info, _ ->
                        d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val k = maxOf(info.size.width, info.size.height) / 2400f
                        if (k > 1f) d.setTargetSize((info.size.width / k).toInt(), (info.size.height / k).toInt())
                    } else @Suppress("DEPRECATION") MediaStore.Images.Media.getBitmap(app.contentResolver, uri)
                }.getOrNull()
            }
            if (b != null) update { it.copy(photo = b, scene = Scene.PHOTO) } else _problem.value = "مقدرتش أفتح الصورة دي، جرّب صورة تانية."
        }
    }

    fun caption(s: VideoSpec = _spec.value) = Caption(
        "سورة ${QuranStaticCatalog.allSurahs[s.surah - 1].nameArabic}",
        if (s.showReciter) "بصوت ${reciter(s.reciterId).nameArabic}" else ""
    )

    fun export() {
        if (_state.value is StudioState.Working) return
        val s = _spec.value
        _state.value = StudioState.Working("بجهّز التلاوة", 0f)
        exportJob = viewModelScope.launch {
            _state.value = try {
                withContext(Dispatchers.Default) { make(s) }
            } catch (e: CancellationException) {
                _state.value = StudioState.Idle
                throw e
            } catch (e: Throwable) {
                android.util.Log.w("Studio", "export failed", e)
                StudioState.Failed(
                    when (e) {
                        is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException -> "مفيش إنترنت. وصّل النت وجرّب تاني، أو حمّل السورة الأول من شاشة القراء."
                        is OutOfMemoryError -> "الموبايل محتاج ذاكرة فاضية أكتر. اقفل برامج تانية وجرّب."
                        else -> "الفيديو متعملش: ${e.localizedMessage ?: e.javaClass.simpleName}"
                    }
                )
            }
        }
    }

    fun cancel() { exportJob?.cancel() }

    fun dismiss() { if (_state.value !is StudioState.Working) _state.value = StudioState.Idle }

    private suspend fun make(s: VideoSpec): StudioState {
        val job = kotlin.coroutines.coroutineContext
        val timeline = timelineFor(s) ?: error("مفيش توقيت للتلاوة دي")
        val r = reciter(s.reciterId)
        val timings = RecitationTimings.get(app, r.qdcId!!, s.surah) ?: error("مفيش توقيت للتلاوة دي")
        val part = AudioSource.fetch(timings, timeline.startMs, timeline.endMs, downloads.surahFile(r.id, s.surah).takeIf { it.exists() }) {
            job.ensureActive()
            _state.value = StudioState.Working("بجيب صوت الشيخ", it * 0.12f)
        }
        val audio = AudioTranscoder.toAac(part, timeline.startMs * 1000.0, timeline.endMs * 1000.0, File(app.cacheDir, "studio.mp3")) { job.ensureActive() }
        val dir = File(app.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("noor_") }?.forEach { it.delete() }
        val file = File(dir, "noor_${s.surah}_${s.from}-${s.to}_${System.currentTimeMillis() / 1000}.mp4")
        val film = if (s.scene != Scene.STORY) null else StoryShot(app, { ms -> timeline.wordAt(timeline.startMs + ms).let { (a, w) -> StoryFilm.at(s.surah, a, w) } }, timeline.lengthMs)
        val scene = if (film != null) null else SceneRenderer(s.scene, s.format.width, s.format.height, s.photo)
        val text = AyahPainter(app, s.format.width, s.format.height, s.highlight && r.timesWords, shade = film != null)
        val caption = caption(s)
        VideoExporter.export(
            file, s.format.width, s.format.height, timeline.lengthMs, audio, film,
            onProgress = { _state.value = StudioState.Working("برسم الفيديو", 0.15f + it * 0.83f) },
            checkActive = { job.ensureActive() }
        ) { canvas, ms ->
            scene?.draw(canvas, ms)
            text.draw(canvas, timeline, timeline.startMs + ms, caption)
        }
        return StudioState.Done(file, ((timeline.lengthMs + 500) / 1000).toInt(), saveToGallery(file))
    }

    private fun saveToGallery(file: File): Boolean = Build.VERSION.SDK_INT >= 29 && runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/NoorAlMurattil")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = app.contentResolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
        app.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        app.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        true
    }.getOrDefault(false)

    companion object {
        const val MAX_AYAT = 60
        /** Longer than this the file gets heavy and phones run warm. */
        const val MAX_MS = 5 * 60_000L
    }
}
