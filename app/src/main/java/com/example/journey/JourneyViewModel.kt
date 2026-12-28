package com.example.journey

import android.app.Application
import android.app.ActivityManager
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.hifz.HifzStore
import com.example.data.khatmah.KhatmahStore
import com.example.data.khatmah.epochDayOf
import com.example.data.local.NoorLocalDatabase
import com.example.data.local.QuranStaticCatalog
import com.example.data.local.Reciters
import com.example.data.model.ReciterInfo
import com.example.data.prefs.FavouriteReciters
import com.example.data.prefs.NoorPreferences
import com.example.data.quran.QuranTextStore
import com.example.data.remote.AudioDownloadManager
import com.example.data.remote.RecitationTimings
import com.example.data.remote.SurahTimings
import com.example.data.stats.ListeningLog
import com.example.data.stats.ReadingStats
import com.example.mushaf.Quran
import com.example.stories.StoryShot
import com.example.studio.AudioSource
import com.example.studio.AudioTranscoder
import com.example.studio.AyahTimeline
import com.example.studio.Caption
import com.example.studio.Scene
import com.example.studio.SceneRenderer
import com.example.studio.SoundPiece
import com.example.studio.StudioState
import com.example.studio.VideoExporter
import com.example.studio.VideoFiles
import com.example.studio.VideoFormat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Calendar
import java.util.TimeZone

data class FilmChoice(
    val span: Span = Span.ALL,
    /** Null: the voice the user hears most. */
    val reciterId: String? = null,
    /** Null: the surah the user lived with most. */
    val surah: Int? = null,
    val format: VideoFormat = VideoFormat.TALL
)

/** Makes the film from the logs on this phone. Only the voice and its timings come from the internet. */
class JourneyViewModel(application: Application) : AndroidViewModel(application) {
    private val app get() = getApplication<Application>()
    private val downloads = AudioDownloadManager(application)

    private val _choice = MutableStateFlow(FilmChoice())
    val choice: StateFlow<FilmChoice> = _choice.asStateFlow()

    private val _journey = MutableStateFlow<Journey?>(null)
    /** Null until the logs are read. */
    val journey: StateFlow<Journey?> = _journey.asStateFlow()

    private val _film = MutableStateFlow<JourneyFilm?>(null)
    /** Null while its timings load, or when they could not be. */
    val film: StateFlow<JourneyFilm?> = _film.asStateFlow()

    private val _reciter = MutableStateFlow(Reciters.main.first())
    val reciter: StateFlow<ReciterInfo> = _reciter.asStateFlow()

    private val _problem = MutableStateFlow<String?>(null)
    val problem: StateFlow<String?> = _problem.asStateFlow()

    private val _state = MutableStateFlow<StudioState>(StudioState.Idle)
    val state: StateFlow<StudioState> = _state.asStateFlow()

    private var loadJob: Job? = null
    private var exportJob: Job? = null

    fun update(transform: (FilmChoice) -> FilmChoice) {
        if (_state.value is StudioState.Working) return
        val old = _choice.value
        val next = transform(old)
        if (next == old) return
        _choice.value = next
        _state.value = StudioState.Idle
        load()
    }

    fun load() {
        loadJob?.cancel()
        _film.value = null
        _problem.value = null
        val c = _choice.value
        loadJob = viewModelScope.launch {
            val j = withContext(Dispatchers.Default) { read(c.span) }
            _journey.value = j
            val r = voice(c, j)
            _reciter.value = r
            if (j.isEmpty) return@launch
            val built = withContext(Dispatchers.Default) { build(c, j, r) }
            _film.value = built
            if (built == null) _problem.value = "محتاج إنترنت مرة واحدة عشان أجيب صوت القارئ وتوقيته."
        }
    }

    private suspend fun read(span: Span): Journey {
        val store = QuranTextStore.get(app)
        store.ensureLoaded()
        val stats = ReadingStats.get(app)
        val sessions = runCatching { NoorLocalDatabase.getInstance(app).noorDao().observeRecitationSessions().first() }.getOrDefault(emptyList())
        val records = Records(
            pageDays = stats.pageDays(),
            opened = stats.everOpened(),
            heard = ListeningLog.get(app).all(),
            recited = sessions.map { epochDayOf(it.createdAtMillis) to it.surahNumber.toInt() },
            hifz = HifzStore.get(app).state.value.cards.keys,
            khatmat = KhatmahStore.get(app).all.value
        )
        return Journey.of(records, span, epochDayOf(System.currentTimeMillis())) { page -> store.page(page).map { it.surah }.distinct() }
    }

    private fun voice(c: FilmChoice, j: Journey): ReciterInfo {
        val starred = FavouriteReciters.get(app).ids.value.singleOrNull()
        return listOf(c.reciterId, j.reciterId, starred, NoorPreferences.get(app).current.reciterId)
            .firstNotNullOfOrNull { id -> Reciters.byId(id)?.takeIf { it.qdcId != null } } ?: Reciters.main.first { it.qdcId != null }
    }

    /** Surahs the film may end with, the closest to the user first, as far as [r] recorded them. */
    fun surahs(j: Journey, r: ReciterInfo): List<Int> = j.surahs.map { it.surah }.filter(r::has).take(4)

    private suspend fun build(c: FilmChoice, j: Journey, r: ReciterInfo): JourneyFilm? {
        val letters = if (c.format == VideoFormat.WIDE) 80 else 62
        suspend fun timeline(timings: SurahTimings, from: Int, to: Int): AyahTimeline? =
            AyahTimeline.build(timings, from, Quran.ayahsOfSurah(app, timings.surah).filter { it.number in from..to }.map { it.text }, letters)

        val cards = j.cards.size
        var under: AyahTimeline? = null
        for (p in Passage.candidates(cards).filter { r.has(it.surah) }) {
            val line = timeline(RecitationTimings.get(app, r.qdcId!!, p.surah) ?: continue, p.from, p.to) ?: continue
            if (under == null || Passage.strain(line.lengthMs, cards) < Passage.strain(under.lengthMs, cards)) under = line
            if (Passage.suits(line.lengthMs, cards)) break
        }
        val choices = surahs(j, r)
        val surah = c.surah?.takeIf { it in choices } ?: choices.firstOrNull() ?: 1
        val timings = RecitationTimings.get(app, r.qdcId!!, surah) ?: return null
        val count = QuranStaticCatalog.allSurahs[surah - 1].ayahCount
        val ends = (1..count).map { timings.endOf(it) ?: timings.verse(it)?.toMs ?: return null }
        val last = timeline(timings, 1, Passage.opening(ends, timings.verse(1)?.fromMs ?: 0L)) ?: return null
        return JourneyFilm(j, surah, under ?: return null, last)
    }

    private fun surahName(n: Int) = "سورة ${QuranStaticCatalog.allSurahs[n - 1].nameArabic}"

    fun painter(film: JourneyFilm, width: Int, height: Int): JourneyPainter {
        val r = _reciter.value
        return JourneyPainter(
            app, film,
            JourneyCaptions(
                under = com.example.i18n.say(surahName(film.under.surah)),
                last = Caption(com.example.i18n.say(surahName(film.surah)), com.example.i18n.say("بصوت ${r.nameArabic}")),
                heardMost = film.journey.reciterId?.let { Reciters.byId(it)?.nameArabic },
                surahName = surahName(film.surah),
                date = ::date
            ),
            width, height, r.timesWords
        )
    }

    private fun date(day: Long): String {
        val c = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = day * 86_400_000L }
        return com.example.domain.ArabicText.toArabicDigits("${c.get(Calendar.DAY_OF_MONTH)} ${MONTHS[c.get(Calendar.MONTH)]} ${c.get(Calendar.YEAR)}")
    }

    fun export() {
        val film = _film.value ?: return
        if (_state.value is StudioState.Working) return
        val c = _choice.value
        val r = _reciter.value
        _state.value = StudioState.Working("بجهّز التلاوة", 0f)
        exportJob = viewModelScope.launch {
            _state.value = try {
                withContext(Dispatchers.Default) { make(film, c.format, r) }
            } catch (e: CancellationException) {
                _state.value = StudioState.Idle
                throw e
            } catch (e: Throwable) {
                android.util.Log.w("Studio", "the film failed", e)
                StudioState.Failed(VideoFiles.explain(e))
            }
        }
    }

    fun cancel() { exportJob?.cancel() }

    fun dismiss() { if (_state.value !is StudioState.Working) _state.value = StudioState.Idle }

    private suspend fun make(film: JourneyFilm, format: VideoFormat, r: ReciterInfo): StudioState {
        val job = kotlin.coroutines.coroutineContext
        suspend fun recited(line: AyahTimeline, from: Float): SoundPiece {
            val timings = RecitationTimings.get(app, r.qdcId!!, line.surah) ?: error("مفيش توقيت للتلاوة دي")
            val part = AudioSource.fetch(timings, line.startMs, line.endMs, downloads.surahFile(r.id, line.surah).takeIf { it.exists() }) {
                job.ensureActive()
                _state.value = StudioState.Working("بجيب صوت الشيخ", from + it * 0.05f)
            }
            return SoundPiece.Recited(part, line.startMs * 1000.0, line.endMs * 1000.0)
        }
        val under = recited(film.under, 0f)
        val last = recited(film.last, 0.05f)
        val sound = AudioTranscoder.toAac(
            listOf(
                SoundPiece.Silence(film.underAt), under,
                SoundPiece.Silence(film.lastAt - film.underAt - film.under.lengthMs), last,
                SoundPiece.Silence(film.lengthMs - film.lastAt - film.last.lengthMs)
            ), File(app.cacheDir, "journey.mp3")
        ) { job.ensureActive() }
        val file = VideoFiles.fresh(app, "journey")
        val painter = painter(film, format.width, format.height)
        val places = if ((app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x30000) StoryShot(app, film::look, film.lengthMs) else null
        var painted: SceneRenderer? = null
        VideoExporter.export(
            file, format.width, format.height, film.lengthMs, sound, places,
            onProgress = { _state.value = StudioState.Working("برسم الفيلم", 0.12f + it * 0.86f) },
            checkActive = { job.ensureActive() }
        ) { canvas, ms ->
            if (places == null) {
                val scene: Scene = film.look(ms).world.instead
                (painted?.takeIf { it.scene == scene } ?: SceneRenderer(scene, format.width, format.height).also { painted = it }).draw(canvas, ms)
            }
            painter.draw(canvas, ms)
        }
        return StudioState.Done(file, ((film.lengthMs + 500) / 1000).toInt(), VideoFiles.saveToGallery(app, file))
    }

    private companion object {
        val MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    }
}
