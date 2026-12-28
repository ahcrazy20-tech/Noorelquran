package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.R
import com.example.data.local.LocalAdhkarLogEntity
import com.example.data.local.LocalBookmarkEntity
import com.example.data.local.LocalKhatmahEntity
import com.example.data.local.LocalRecitationEntity
import com.example.data.local.NoorLocalDatabase
import com.example.data.local.QuranStaticCatalog
import com.example.data.model.AdhkarLog
import com.example.data.model.AyahItem
import com.example.data.model.DownloadedSurahAudio
import com.example.data.model.KhatmahPlan
import com.example.data.model.QuranBookmark
import com.example.data.model.RecitationSession
import com.example.data.model.ReciterInfo
import com.example.data.model.SurahMeta
import com.example.data.prefs.MushafDisplayMode
import com.example.data.prefs.NoorPreferences
import com.example.data.prefs.NoorSettings
import com.example.data.prefs.SavedPlace
import com.example.data.prefs.TafsirSource
import com.example.data.quran.QuranTextStore
import com.example.data.quran.QuranVerse
import com.example.data.remote.AudioDownloadManager
import com.example.data.repository.NoorFirestoreRepository
import com.example.domain.ArabicText
import com.example.domain.AsrSchool
import com.example.domain.CalculationMethod
import com.example.domain.DailyPrayerTimes
import com.example.domain.HijriCalendarMath
import com.example.domain.HijriDate
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import com.example.domain.RecitationMatch
import com.example.notifications.AdhanScheduler
import com.example.notifications.NoorNotifications
import com.example.playback.AyahAudio
import com.example.playback.NowPlaying
import com.example.playback.QuranPlayer
import com.example.speech.SpeechRecitationManager
import com.example.ui.theme.ThemeMode
import com.example.util.CompassReading
import com.example.util.FirebaseSupport
import com.example.util.LocationAndQiblaManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone
import java.util.UUID

sealed interface FirestoreListState<out T> {
    data object Loading : FirestoreListState<Nothing>
    data class Success<T>(val items: List<T>) : FirestoreListState<T>
    data class Error(val message: String) : FirestoreListState<Nothing>
}

enum class TafsirAvailability { LOADING, READY, OFFLINE }

data class PrayerDay(
    val today: DailyPrayerTimes,
    val tomorrow: DailyPrayerTimes,
    val hijri: HijriDate,
    val place: SavedPlace,
    val method: CalculationMethod
)

/** Self-reported sessions ("I finished reading the ayah") have no measured accuracy. */
const val SELF_REPORTED_ACCURACY = -1L

/** One uninterrupted stay on a page counts at most this long (the phone left open on a page). */
/** Closer than this, prayer times differ by a few minutes at most. */
private const val TRAVEL_KM = 80
private const val MAX_SEGMENT_MS = 4 * 60_000L

class NoorMainViewModel(application: Application) : AndroidViewModel(application), com.example.agent.AgentHost {

    private val app = application
    private val prefs = NoorPreferences.get(app)
    private val store = QuranTextStore.get(app)
    private val player = QuranPlayer.get(app)
    private val downloads = AudioDownloadManager(app)
    private val speech = SpeechRecitationManager(app)
    private val locationManager = LocationAndQiblaManager(app)
    private val localDao = NoorLocalDatabase.getInstance(app).noorDao()

    private val readingStats = com.example.data.stats.ReadingStats.get(app)
    private val khatmahStore = com.example.data.khatmah.KhatmahStore.get(app)
    private val voiceSpeech = SpeechRecitationManager(app)
    private val speaker by lazy { com.example.speech.VoiceSpeaker.get(app) }
    val stats: StateFlow<com.example.data.stats.StatsSnapshot> = readingStats.snapshot

    fun refreshStats() = readingStats.refresh()

    val firebaseAvailable: Boolean = FirebaseSupport.isConfigured(app)
    private val cloud: NoorFirestoreRepository? =
        FirebaseSupport.firestoreOrNull(app, app.getString(R.string.firestore_database_id))?.let { NoorFirestoreRepository(it) }

    val settings: StateFlow<NoorSettings> = prefs.settings

    // ---------------- MUSHAF ----------------
    private val _quranReady = MutableStateFlow(false)
    val quranReady: StateFlow<Boolean> = _quranReady.asStateFlow()

    private val _selectedSurah = MutableStateFlow(surahMeta(prefs.current.lastSurah))
    val selectedSurah: StateFlow<SurahMeta> = _selectedSurah.asStateFlow()

    private val _ayahs = MutableStateFlow<List<AyahItem>>(emptyList())
    val ayahs: StateFlow<List<AyahItem>> = _ayahs.asStateFlow()

    private val _tafsirAvailability = MutableStateFlow(TafsirAvailability.LOADING)
    val tafsirAvailability: StateFlow<TafsirAvailability> = _tafsirAvailability.asStateFlow()

    /** Ayah the reading list should scroll to (consumed by the UI). */
    private val _scrollToAyah = MutableStateFlow<Int?>(null)
    val scrollToAyah: StateFlow<Int?> = _scrollToAyah.asStateFlow()

    private val _searchResults = MutableStateFlow<List<QuranVerse>>(emptyList())
    val searchResults: StateFlow<List<QuranVerse>> = _searchResults.asStateFlow()

    private var surahJob: Job? = null
    private var searchJob: Job? = null

    // ---------------- AUDIO ----------------
    val nowPlaying: StateFlow<NowPlaying?> = player.nowPlaying
    val isPlaying: StateFlow<Boolean> = player.isPlaying
    val awaitingShadowRepeat: StateFlow<Boolean> = player.awaitingRepeat
    val nowWord: StateFlow<com.example.playback.NowWord?> = player.nowWord
    val playClock: StateFlow<com.example.playback.PlayClock?> = player.clock
    val isContinuousPlayback: StateFlow<Boolean> = player.isContinuous
    val continuousRecitation: StateFlow<Boolean> = player.continuous
    fun setContinuousRecitation(enabled: Boolean) {
        player.setContinuous(enabled)
        _statusBannerMessage.value = if (enabled) "التلاوة المتصلة: الشيخ هيقرأ السورة متصلة زي ما سجّلها، من غير تقطيع بين الآيات"
            else "التلاوة آية بآية (ملف لكل آية)"
    }
    fun skipAyah(delta: Int) = player.skipAyah(delta)
    fun seekRecitation(positionMs: Long) = player.seekTo(positionMs)
    fun recitationClipBounds(): Pair<Long, Long>? = player.clipBounds()

    private val _shadowingMode = MutableStateFlow(false)
    val shadowingModeEnabled: StateFlow<Boolean> = _shadowingMode.asStateFlow()

    val selectedReciter: StateFlow<ReciterInfo> = prefs.settings
        .map { s -> reciterById(s.reciterId) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, reciterById(prefs.current.reciterId))

    private val _downloadedSurahs = MutableStateFlow<List<DownloadedSurahAudio>>(emptyList())
    val downloadedSurahs: StateFlow<List<DownloadedSurahAudio>> = _downloadedSurahs.asStateFlow()

    private val _downloadProgressMap = MutableStateFlow<Map<String, Int>>(emptyMap())
    val downloadProgressMap: StateFlow<Map<String, Int>> = _downloadProgressMap.asStateFlow()

    private val downloadJobs = mutableMapOf<String, Job>()

    private val _tafsirDownloadProgress = MutableStateFlow<Int?>(null)
    val tafsirDownloadProgress: StateFlow<Int?> = _tafsirDownloadProgress.asStateFlow()

    // ---------------- TARTEEL ----------------
    private val _hideWords = MutableStateFlow(false)
    val hideWordsForMemorization: StateFlow<Boolean> = _hideWords.asStateFlow()

    private val _isListeningMic = MutableStateFlow(false)
    val isListeningMic: StateFlow<Boolean> = _isListeningMic.asStateFlow()

    private val _liveTranscript = MutableStateFlow("")
    val liveSpokenTranscript: StateFlow<String> = _liveTranscript.asStateFlow()

    private val _lastMatch = MutableStateFlow<RecitationMatch?>(null)
    val lastRecitationMatch: StateFlow<RecitationMatch?> = _lastMatch.asStateFlow()

    private val _micLevel = MutableStateFlow(0f)
    val micLevel: StateFlow<Float> = _micLevel.asStateFlow()

    // ---------------- BANNER ----------------
    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    // ---------------- PRAYER ----------------
    private val _prayerDay = MutableStateFlow<PrayerDay?>(null)
    val prayerDay: StateFlow<PrayerDay?> = _prayerDay.asStateFlow()

    private val _isUpdatingLocation = MutableStateFlow(false)
    val isUpdatingLocation: StateFlow<Boolean> = _isUpdatingLocation.asStateFlow()

    private val _todayCounters = MutableStateFlow<Map<String, Int>>(emptyMap())
    val todayCounters: StateFlow<Map<String, Int>> = _todayCounters.asStateFlow()

    // ---------------- ACCOUNT ----------------
    private val _signedInEmail = MutableStateFlow(FirebaseSupport.currentUserEmail(app))
    val signedInEmail: StateFlow<String?> = _signedInEmail.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    // ---------------- LOCAL-FIRST LISTS ----------------
    val khatmahPlansState: StateFlow<FirestoreListState<KhatmahPlan>> =
        localDao.observeKhatmahPlans()
            .map<List<LocalKhatmahEntity>, FirestoreListState<KhatmahPlan>> { list -> FirestoreListState.Success(list.map { it.toDomain() }) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), FirestoreListState.Loading)

    val bookmarksState: StateFlow<FirestoreListState<QuranBookmark>> =
        localDao.observeBookmarks()
            .map<List<LocalBookmarkEntity>, FirestoreListState<QuranBookmark>> { list -> FirestoreListState.Success(list.map { it.toDomain() }) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), FirestoreListState.Loading)

    val recitationSessionsState: StateFlow<FirestoreListState<RecitationSession>> =
        localDao.observeRecitationSessions()
            .map<List<LocalRecitationEntity>, FirestoreListState<RecitationSession>> { list -> FirestoreListState.Success(list.map { it.toDomain() }) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), FirestoreListState.Loading)

    val adhkarLogsState: StateFlow<FirestoreListState<AdhkarLog>> =
        localDao.observeAdhkarLogs()
            .map<List<LocalAdhkarLogEntity>, FirestoreListState<AdhkarLog>> { list -> FirestoreListState.Success(list.map { it.toDomain() }) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), FirestoreListState.Loading)

    /** Called at the end of the class: these start at once and need every field below to exist. */
    private fun begin() {
        viewModelScope.launch {
            store.ensureLoaded()
            _quranReady.value = true
            loadSurah(_selectedSurah.value, scrollTo = prefs.current.lastAyah.takeIf { it > 1 })
        }
        viewModelScope.launch {
            player.errors.collect { err -> if (err != null) { _statusBannerMessage.value = err; player.consumeError() } }
        }
        // Listening khatmah: a page counts once the reciter reaches its last ayah.
        // Listening khatmah, precisely: an ayah counts as heard when the recitation moves on from it to the
        // next one (or the queue ends on it); jumps over ayat don't count them. A page counts once
        // (almost) all of its ayat were really heard, even across several sessions.
        viewModelScope.launch {
            var prev: QuranVerse? = null
            player.nowPlaying.collect { np ->
                val v = np?.let { store.verse(it.surah, it.ayah) }
                val p = prev
                if (p != null && v != null && (v.globalNumber == p.globalNumber + 1)) onAyahHeard(p)
                if (v != null) {
                    khatmahStore.setResume(com.example.data.khatmah.KhatmahKind.LISTENING, v.surah, v.ayah)
                    _khatmahSession.value?.let { sess -> if (v.page in sess.fromPage..sess.toPage) khatmahStore.setResume(sess.kind, v.surah, v.ayah) }
                }
                prev = v ?: prev
            }
        }
        viewModelScope.launch {
            player.finished.collect {
                // The last ayah of the queue was recited to its end.
                player.lastFinishedAyah()?.let { (s, a) -> store.verse(s, a)?.let { onAyahHeard(it) } }
                val sess = _khatmahSession.value ?: return@collect
                _khatmahSession.value = sess.copy(finished = true)
            }
        }
        // Reading khatmah: a page counts once enough time was spent on it (see noteReadingPage).
        viewModelScope.launch {
            while (true) {
                delay(5_000L)
                checkReadingDwell()
            }
        }
        // One-time move of the old khatmah plans into the new smart khatmah system.
        viewModelScope.launch {
            if (!khatmahStore.migrated) {
                runCatching {
                    localDao.snapshotKhatmahPlans().forEach { old ->
                        val kind = if (old.recitationMode == "listening") com.example.data.khatmah.KhatmahKind.LISTENING else com.example.data.khatmah.KhatmahKind.READING
                        khatmahStore.create(old.title, kind, old.targetDays.toInt(), old.completedPages.toInt())
                    }
                }
                khatmahStore.setMigrated()
            }
        }
        downloads.cleanupLegacyFiles()
        refreshDownloadedSurahs()
        refreshPrayerDay()
        loadTodayCounters()
        // Keep "next prayer" correct across midnight.
        viewModelScope.launch {
            while (true) {
                delay(60_000L)
                val day = _prayerDay.value ?: continue
                val now = Calendar.getInstance(TimeZone.getTimeZone(day.place.timeZoneId))
                if (now.get(Calendar.DAY_OF_MONTH) != day.today.day) {
                    refreshPrayerDay()
                    loadTodayCounters()
                }
            }
        }
    }

    // =====================================================================
    // MUSHAF & TAFSIR
    // =====================================================================

    private fun surahMeta(number: Int): SurahMeta =
        QuranStaticCatalog.allSurahs.firstOrNull { it.number == number } ?: QuranStaticCatalog.allSurahs.first()

    fun selectSurah(surah: SurahMeta, scrollTo: Int? = null) {
        if (surah.number != _selectedSurah.value.number) stopAudioPlayback()
        _selectedSurah.value = surah
        prefs.update { it.copy(lastSurah = surah.number, lastAyah = scrollTo ?: 1, lastPage = store.firstPageOfSurah(surah.number).takeIf { store.isLoaded } ?: surah.startPage) }
        loadSurah(surah, scrollTo)
    }

    /** Opens a search hit / bookmark: switches surah and scrolls to the ayah. */
    fun openAyah(surahNumber: Int, ayahNumber: Int) {
        val meta = surahMeta(surahNumber)
        if (meta.number != _selectedSurah.value.number) {
            selectSurah(meta, ayahNumber)
        } else {
            _scrollToAyah.value = ayahNumber
        }
        store.verse(surahNumber, ayahNumber)?.let { v -> prefs.update { it.copy(lastPage = v.page, lastAyah = ayahNumber) } }
    }

    fun consumeScrollRequest() {
        _scrollToAyah.value = null
    }

    private fun loadSurah(surah: SurahMeta, scrollTo: Int? = null) {
        surahJob?.cancel()
        surahJob = viewModelScope.launch {
            store.ensureLoaded()
            val verses = store.surah(surah.number)
            _ayahs.value = verses.map { it.toAyahItem(null) }
            if (scrollTo != null) _scrollToAyah.value = scrollTo
            _tafsirAvailability.value = TafsirAvailability.LOADING
            val source = prefs.current.tafsirSource
            val tafsir = com.example.i18n.Meanings.surah(getApplication(), surah.number) ?: store.tafsirForSurah(source, surah.number)
            if (tafsir != null) {
                _ayahs.value = verses.map { it.toAyahItem(tafsir[it.ayah]) }
                _tafsirAvailability.value = TafsirAvailability.READY
            } else {
                _tafsirAvailability.value = TafsirAvailability.OFFLINE
            }
        }
    }

    fun retryTafsir() = loadSurah(_selectedSurah.value)

    private fun QuranVerse.toAyahItem(tafsir: String?) = AyahItem(
        surahNumber = surah,
        numberInSurah = ayah,
        globalNumber = globalNumber,
        textUthmani = text,
        page = page,
        juz = juz,
        hizbQuarter = hizbQuarter,
        sajda = sajda,
        tafsir = tafsir?.takeIf { it.isNotBlank() }
    )

    fun pageVerses(page: Int): List<QuranVerse> = store.page(page)

    /** Opens the mushaf at the first ayah of [page]. */
    fun openPage(page: Int) {
        val v = store.page(page.coerceIn(1, 604)).firstOrNull() ?: return
        openAyah(v.surah, v.ayah)
    }

    fun pageOf(surah: Int, ayah: Int): Int? = store.verse(surah, ayah)?.page

    /** [count] ayat in mushaf order from the global number [start]. */
    fun versesFrom(start: Int, count: Int): List<QuranVerse> = (start until start + count).mapNotNull { store.verseByGlobal(it) }

    fun ayahOfTheDay(): QuranVerse? = store.verseByGlobal(com.example.widget.NoorWidgets.ayahOfTheDayNumber(store))

    fun verse(surah: Int, ayah: Int): QuranVerse? = store.verse(surah, ayah)

    fun juzStarts(): List<QuranVerse> = store.juzStarts()

    fun quarterStarts(): List<QuranVerse> = store.quarterStarts()

    /** What explains an ayah on the screen: the translation the user chose, or else the Arabic tafsir. */
    suspend fun tafsirFor(surah: Int, ayah: Int): String? =
        com.example.i18n.Meanings.surah(getApplication(), surah)?.get(ayah) ?: arabicTafsirFor(surah, ayah)

    fun meaningChanged() = loadSurah(_selectedSurah.value)

    /** Names outside the screens follow the language too. */
    fun languageChanged() {
        com.example.notifications.NoorNotifications.renameChannels(getApplication())
        com.example.widget.NoorWidgets.updateAll(getApplication())
    }

    /** Always Arabic: for what is read aloud and for the assistant. */
    suspend fun arabicTafsirFor(surah: Int, ayah: Int): String? =
        store.tafsirForSurah(prefs.current.tafsirSource, surah)?.get(ayah)

    fun search(query: String) {
        searchJob?.cancel()
        if (query.isBlank()) {
            _searchResults.value = emptyList()
            return
        }
        searchJob = viewModelScope.launch {
            delay(250)
            _searchResults.value = store.search(query)
        }
    }

    fun setMushafDisplayMode(mode: MushafDisplayMode) = prefs.update { it.copy(displayMode = mode) }

    fun setTajweedColors(enabled: Boolean) = prefs.update { it.copy(tajweedColors = enabled) }
    fun setTwoPages(enabled: Boolean) = prefs.update { it.copy(twoPages = enabled) }
    fun setNaturalMadd(enabled: Boolean) = prefs.update { it.copy(naturalMadd = enabled) }
    fun setKeepScreenOn(enabled: Boolean) = prefs.update { it.copy(keepScreenOn = enabled) }
    fun setMushafFontSize(size: Float) = prefs.update { it.copy(mushafFontSize = size.coerceIn(18f, 44f)) }

    fun setTafsirSource(source: TafsirSource) {
        prefs.update { it.copy(tafsirSource = source) }
        com.example.i18n.Meanings.clear(getApplication())
        loadSurah(_selectedSurah.value)
    }

    fun setShowTafsirByDefault(show: Boolean) = prefs.update { it.copy(showTafsirByDefault = show) }

    /** Called by the page view when the user swipes to another mushaf page. */
    fun onMushafPageChanged(page: Int) {
        // An ayah opened in the middle of this page stays the place to continue from.
        val now = prefs.current
        val first = store.verse(now.lastSurah, now.lastAyah)?.takeIf { it.page == page } ?: store.page(page).firstOrNull() ?: return
        readingStats.recordPage(page)
        noteReadingPage(page)
        khatmahStore.setResume(com.example.data.khatmah.KhatmahKind.READING, first.surah, first.ayah)
        prefs.update { it.copy(lastPage = page, lastSurah = first.surah, lastAyah = first.ayah) }
        if (first.surah != _selectedSurah.value.number) {
            _selectedSurah.value = surahMeta(first.surah)
            loadSurah(_selectedSurah.value)
        }
    }

    fun saveReadingPosition(surah: Int, ayah: Int) {
        val v = store.verse(surah, ayah) ?: return
        readingStats.recordPage(v.page)
        noteReadingPage(v.page)
        khatmahStore.setResume(com.example.data.khatmah.KhatmahKind.READING, surah, ayah)
        if (prefs.current.lastSurah == surah && prefs.current.lastAyah == ayah) return
        prefs.update { it.copy(lastSurah = surah, lastAyah = ayah, lastPage = v.page) }
    }

    fun setThemeMode(mode: ThemeMode) = prefs.update { it.copy(themeMode = mode) }

    fun markOnboardingSeen() = prefs.update { it.copy(hasSeenOnboarding = true) }

    // =====================================================================
    // AUDIO
    // =====================================================================

    private fun reciterById(id: String): ReciterInfo =
        com.example.data.local.Reciters.byId(id) ?: QuranStaticCatalog.worldReciters.first()

    fun selectReciter(reciter: ReciterInfo) {
        stopAudioPlayback()
        prefs.update { it.copy(reciterId = reciter.id) }
        _statusBannerMessage.value = "تم اختيار القارئ الشيخ ${reciter.nameArabic}"
    }

    private fun audioFor(verses: List<QuranVerse>, reciterOverride: ReciterInfo? = null): List<AyahAudio> {
        // Read from the settings: [selectedReciter] follows a moment later when the reciter was just changed.
        val chosen = reciterOverride ?: reciterById(prefs.current.reciterId)
        // Some reciters did not record every surah: another voice is better than silence.
        val missing = verses.firstOrNull { !chosen.has(it.surah) }
        val reciter = if (missing == null) chosen else QuranStaticCatalog.worldReciters.first()
        if (missing != null) _statusBannerMessage.value = "الشيخ ${chosen.nameArabic} مسجّلش سورة ${surahMeta(missing.surah).nameArabic}، فشغّلتها بصوت ${reciter.nameArabic}"
        return verses.map { v ->
            AyahAudio(
                surah = v.surah,
                ayah = v.ayah,
                globalNumber = v.globalNumber,
                surahNameArabic = surahMeta(v.surah).nameArabic,
                reciterNameArabic = reciter.nameArabic,
                url = if (reciter.hasAyahFiles) downloads.ayahUrl(reciter, v.globalNumber) else "",
                localFile = downloads.ayahFile(reciter.id, v.surah, v.ayah),
                qdcId = reciter.qdcId,
                surahFile = downloads.surahFile(reciter.id, v.surah),
                reciterId = reciter.id
            )
        }
    }

    /** Plays the selected surah continuously starting from [fromAyah]. */
    fun playFullSurah(fromAyah: Int = 1) {
        val verses = store.surah(_selectedSurah.value.number)
        if (verses.isEmpty()) return
        val s = prefs.current
        player.play(
            items = audioFor(verses),
            startIndex = (fromAyah - 1).coerceIn(0, verses.lastIndex),
            repeatEach = s.ayahRepeatCount,
            speed = s.playbackSpeed,
            shadowing = _shadowingMode.value
        )
    }

    /** Plays a whole surah by a given app reciter (playlists), without changing the chosen reciter. */
    fun playSurahWith(reciterId: String, surah: Int) {
        viewModelScope.launch {
            store.ensureLoaded()
            val verses = store.surah(surah)
            if (verses.isEmpty()) return@launch
            val s = prefs.current
            player.play(audioFor(verses, reciterById(reciterId)), 0, 1, s.playbackSpeed, false)
        }
    }

    fun surahVerses(surah: Int): List<QuranVerse> = store.surah(surah)

    /** Kids corner: a whole surah with a teaching voice; with [repeat] it waits after every ayah. */
    fun playLesson(surah: Int, reciterId: String, repeat: Boolean) {
        viewModelScope.launch {
            store.ensureLoaded()
            val verses = store.surah(surah)
            if (verses.isNotEmpty()) player.play(audioFor(verses, reciterById(reciterId)), 0, 1, 1f, repeat)
        }
    }

    /** The story that the search asked the stories page to open. */
    var storyToOpen: String? = null

    /** The story being watched as a film, and the scene it starts from. */
    val storyFilm = MutableStateFlow<Pair<String, Int>?>(null)
    fun watchStory(key: String, part: Int = 0) { storyFilm.value = key to part }

    /** Plays ayat from different places one after the other: a story of the Quran, or one of its scenes. */
    fun playParts(parts: List<com.example.stories.StoryPart>) {
        viewModelScope.launch {
            store.ensureLoaded()
            val verses = parts.flatMap { p -> store.surah(p.surah).filter { it.ayah in p.from..p.to } }
            if (verses.isNotEmpty()) player.play(audioFor(verses), 0, 1, prefs.current.playbackSpeed, false)
        }
    }

    /** Ayat for the search that covers the whole app; the mushaf keeps its own search. */
    suspend fun findAyat(query: String): List<QuranVerse> {
        store.ensureLoaded()
        return store.search(query)
    }

    /** Plays from [ayah] of [surah] to the end of that surah (used by the mushaf page "play from here"). */
    fun playFrom(surah: Int, ayah: Int) {
        val verses = store.surah(surah)
        if (verses.isEmpty()) return
        val s = prefs.current
        player.play(audioFor(verses), (ayah - 1).coerceIn(0, verses.lastIndex), s.ayahRepeatCount, s.playbackSpeed, _shadowingMode.value)
    }

    /** Plays one ayah once (accessible reader). */
    fun playOneAyah(surah: Int, ayah: Int) {
        val v = store.verse(surah, ayah) ?: return
        player.play(audioFor(listOf(v)), 0, 1, prefs.current.playbackSpeed, false)
    }

    /** Plays one ayah only (repeated N times when repeat is on). */
    fun playAyah(ayah: AyahItem) {
        val v = store.verse(ayah.surahNumber, ayah.numberInSurah) ?: return
        val s = prefs.current
        player.play(audioFor(listOf(v)), 0, s.ayahRepeatCount, s.playbackSpeed, _shadowingMode.value)
    }

    /** Plays a whole mushaf page. */
    fun playPage(page: Int, fromAyah: QuranVerse? = null) {
        val verses = store.page(page)
        if (verses.isEmpty()) return
        val start = fromAyah?.let { f -> verses.indexOfFirst { it.surah == f.surah && it.ayah == f.ayah } }?.coerceAtLeast(0) ?: 0
        val s = prefs.current
        player.play(audioFor(verses), start, s.ayahRepeatCount, s.playbackSpeed, _shadowingMode.value)
    }

    /** True while the page-by-page mushaf is on screen (volume keys then turn pages). */
    /** The mushaf lies open on two pages: the app's bars make room for it. */
    private val _openBook = MutableStateFlow(false)
    val openBook: StateFlow<Boolean> = _openBook.asStateFlow()
    fun setOpenBook(open: Boolean) { _openBook.value = open }

    @Volatile var mushafPageVisible: Boolean = false
    private val _pageTurns = kotlinx.coroutines.flow.MutableSharedFlow<Int>(extraBufferCapacity = 4)
    val pageTurns: kotlinx.coroutines.flow.SharedFlow<Int> = _pageTurns
    fun requestPageTurn(delta: Int) { _pageTurns.tryEmit(delta) }

    /** Plays a whole page [loops] times in a row (listen-and-repeat for memorising the page). */
    fun playPageLoop(page: Int, loops: Int) {
        val verses = store.page(page)
        if (verses.isEmpty()) return
        val s = prefs.current
        player.play(audioFor(verses), 0, 1, s.playbackSpeed, false, loops)
        _statusBannerMessage.value = "الصفحة ${page} هتتكرر ${loops} مرات — ردّد مع الشيخ"
    }

    // ---- Listening tools: sleep timer, A-B range repeat, whole-juz download ----

    val sleepAt: StateFlow<Long?> = player.sleepAt

    fun setSleepTimer(minutes: Int) {
        player.setSleepTimer(minutes)
        _statusBannerMessage.value = if (minutes > 0) "سيتوقف الشيخ بهدوء بعد ${minutes} دقيقة" else "تم إلغاء مؤقت النوم"
    }

    /** Plays ayat [from]..[to] of [surah] as one block, [loops] times (A-B repeat for memorising). */
    fun playRange(surah: Int, from: Int, to: Int, loops: Int) {
        viewModelScope.launch {
            store.ensureLoaded()
            val verses = store.surah(surah).filter { it.ayah in minOf(from, to)..maxOf(from, to) }
            if (verses.isEmpty()) return@launch
            val s = prefs.current
            player.play(audioFor(verses), 0, s.ayahRepeatCount, s.playbackSpeed, _shadowingMode.value, loops)
        }
    }

    fun downloadJuzForOffline(reciter: ReciterInfo, juz: Int) {
        val key = "juz_${reciter.id}_$juz"
        if (downloadJobs.containsKey(key)) return
        downloadJobs[key] = viewModelScope.launch {
            store.ensureLoaded()
            _downloadProgressMap.value = _downloadProgressMap.value + (key to 0)
            val verses = (1..store.totalVerses).mapNotNull { store.verseByGlobal(it) }.filter { it.juz == juz }
            val bySurah = verses.groupBy { it.surah }
            var done = 0
            var failure: Throwable? = null
            for ((surahNumber, list) in bySurah) {
                val base = done
                val result = downloads.downloadSurah(reciter, surahNumber, list.map { it.ayah to it.globalNumber }) { pct ->
                    val overall = ((base + list.size * pct / 100) * 100) / verses.size.coerceAtLeast(1)
                    if (_downloadProgressMap.value[key] != overall) _downloadProgressMap.value = _downloadProgressMap.value + (key to overall)
                }
                done += list.size
                result.onFailure { failure = it }
                if (failure != null) break
            }
            _downloadProgressMap.value = _downloadProgressMap.value - key
            downloadJobs.remove(key)
            refreshDownloadedSurahs()
            val f = failure
            _statusBannerMessage.value = when {
                f == null -> "تم تنزيل الجزء ${juz} كاملاً بصوت ${reciter.nameArabic} — يعمل بدون إنترنت"
                f is kotlinx.coroutines.CancellationException -> "تم إلغاء تنزيل الجزء"
                else -> f.localizedMessage ?: "تعذر تنزيل الجزء"
            }
        }
    }

    fun cancelJuzDownload(reciterId: String, juz: Int) {
        val key = "juz_${reciterId}_$juz"
        downloadJobs.remove(key)?.cancel()
        _downloadProgressMap.value = _downloadProgressMap.value - key
    }

    fun togglePause() {
        if (isPlaying.value) player.pause() else player.resume()
    }

    fun stopAudioPlayback() {
        _khatmahSession.value = null
        player.stop()
    }

    fun toggleShadowingMode() {
        val enabled = !_shadowingMode.value
        _shadowingMode.value = enabled
        player.setShadowing(enabled)
        _statusBannerMessage.value = if (enabled) {
            "وضع الترديد مفعّل: سيتوقف الشيخ بعد كل آية لتردّدها، ثم اضغط «التالي»"
        } else {
            "تم إيقاف وضع الترديد"
        }
    }

    fun completeShadowRepeatAndAdvance() = player.continueAfterRepeat()

    fun setRepeatCount(count: Int) = prefs.update { it.copy(ayahRepeatCount = count.coerceIn(1, 10)) }

    fun setPlaybackSpeed(speed: Float) {
        prefs.update { it.copy(playbackSpeed = speed) }
        player.setSpeed(speed)
    }

    // =====================================================================
    // OFFLINE DOWNLOADS
    // =====================================================================

    fun refreshDownloadedSurahs() {
        viewModelScope.launch {
            _downloadedSurahs.value = downloads.listDownloads { s -> surahMeta(s).ayahCount }
        }
    }

    fun downloadSurahForOffline(reciter: ReciterInfo, surah: SurahMeta) {
        val key = "${reciter.id}_${surah.number}"
        if (downloadJobs.containsKey(key)) return
        downloadJobs[key] = viewModelScope.launch {
            store.ensureLoaded()
            _downloadProgressMap.value = _downloadProgressMap.value + (key to 0)
            val ayahList = store.surah(surah.number).map { it.ayah to it.globalNumber }
            val result = downloads.downloadSurah(reciter, surah.number, ayahList) { pct ->
                if (_downloadProgressMap.value[key] != pct) {
                    _downloadProgressMap.value = _downloadProgressMap.value + (key to pct)
                }
            }
            _downloadProgressMap.value = _downloadProgressMap.value - key
            downloadJobs.remove(key)
            refreshDownloadedSurahs()
            result.onSuccess {
                _statusBannerMessage.value = "تم تنزيل سورة ${surah.nameArabic} بصوت ${reciter.nameArabic} — تعمل الآن بدون إنترنت"
            }.onFailure { e ->
                if (e !is kotlinx.coroutines.CancellationException) {
                    _statusBannerMessage.value = e.localizedMessage ?: "تعذر تنزيل السورة"
                }
            }
        }
    }

    fun cancelDownload(reciterId: String, surahNumber: Int) {
        val key = "${reciterId}_$surahNumber"
        downloadJobs.remove(key)?.cancel()
        _downloadProgressMap.value = _downloadProgressMap.value - key
        refreshDownloadedSurahs()
    }

    fun deleteOfflineSurah(reciterId: String, surahNumber: Int) {
        if (downloads.deleteSurah(reciterId, surahNumber)) {
            refreshDownloadedSurahs()
            _statusBannerMessage.value = "تم حذف التلاوة المحمّلة"
        }
    }

    fun downloadAllTafsir() {
        if (_tafsirDownloadProgress.value != null) return
        val source = prefs.current.tafsirSource
        viewModelScope.launch {
            _tafsirDownloadProgress.value = 0
            val ok = store.downloadAllTafsir(source) { done -> _tafsirDownloadProgress.value = done }
            _tafsirDownloadProgress.value = null
            _statusBannerMessage.value = if (ok == 114) {
                "تم تنزيل ${source.arabicName} كاملاً للقراءة بدون إنترنت"
            } else {
                "تم تنزيل $ok من ١١٤ سورة من ${source.arabicName} — أعد المحاولة عند توفر الإنترنت"
            }
            loadSurah(_selectedSurah.value)
        }
    }

    fun cachedTafsirCount(): Int = store.cachedTafsirCount(prefs.current.tafsirSource)

    // =====================================================================
    // TARTEEL (voice recitation practice)
    // =====================================================================

    fun toggleHideWordsForMemorization() {
        _hideWords.value = !_hideWords.value
    }

    fun resetRecitationResult() {
        _lastMatch.value = null
        _liveTranscript.value = ""
    }

    fun startLiveVoiceRecitation(targetAyah: AyahItem) {
        player.pause()
        _isListeningMic.value = true
        _lastMatch.value = null
        _liveTranscript.value = ""
        speech.start(
            onPartial = { partial ->
                _liveTranscript.value = partial
                _lastMatch.value = ArabicText.matchRecitation(targetAyah.textUthmani, partial)
            },
            onFinal = { finalText ->
                _isListeningMic.value = false
                _micLevel.value = 0f
                if (finalText.isBlank()) {
                    _statusBannerMessage.value = "لم أسمع تلاوة واضحة، حاول مرة أخرى"
                    return@start
                }
                _liveTranscript.value = finalText
                val match = ArabicText.matchRecitation(targetAyah.textUthmani, finalText)
                _lastMatch.value = match
                logVoiceSession(
                    targetAyah,
                    accuracy = match.accuracyPercent.toLong(),
                    mode = if (_shadowingMode.value) "ترديد خلف الشيخ" else "تسميع صوتي"
                )
            },
            onError = { err ->
                _isListeningMic.value = false
                _micLevel.value = 0f
                _statusBannerMessage.value = err
            },
            onLevel = { level -> _micLevel.value = level }
        )
    }

    fun stopLiveVoiceRecitation() {
        speech.stop()
        _isListeningMic.value = false
        _micLevel.value = 0f
    }

    /** User says they read the ayah themselves: logged honestly without a score. */
    fun markAyahReadBySelf(targetAyah: AyahItem) {
        logVoiceSession(targetAyah, SELF_REPORTED_ACCURACY, "قراءة ذاتية")
    }

    private fun logVoiceSession(ayah: AyahItem, accuracy: Long, mode: String) {
        val surah = surahMeta(ayah.surahNumber)
        val reciter = selectedReciter.value
        val id = UUID.randomUUID().toString()
        readingStats.recordRecitation()
        viewModelScope.launch {
            localDao.insertRecitationSession(
                LocalRecitationEntity(
                    id = id,
                    surahNumber = surah.number.toLong(),
                    surahName = surah.nameArabic,
                    fromAyah = ayah.numberInSurah.toLong(),
                    toAyah = ayah.numberInSurah.toLong(),
                    accuracyScore = accuracy,
                    mode = mode,
                    reciterName = reciter.nameArabic
                )
            )
            if (accuracy >= 0 && isSignedIn()) {
                cloud?.logRecitationSession(
                    surahNumber = surah.number.toLong(),
                    surahName = surah.nameArabic,
                    fromAyah = ayah.numberInSurah.toLong(),
                    toAyah = ayah.numberInSurah.toLong(),
                    accuracyScore = accuracy,
                    mode = mode,
                    reciterName = reciter.nameArabic,
                    id = id
                )
            }
        }
    }

    // =====================================================================
    // KHATMAH & BOOKMARKS
    // =====================================================================

    private fun isSignedIn(): Boolean = cloud != null && FirebaseSupport.currentUserId(app) != null

    fun createNewKhatmahPlan(title: String, targetDays: Int, recitationMode: String) {
        val id = UUID.randomUUID().toString()
        val cleanTitle = title.trim().take(100).ifEmpty { "ختمة مباركة" }
        val safeDays = targetDays.toLong().coerceIn(1L, 365L)
        val safeMode = if (recitationMode in listOf("reading", "listening", "shadowing")) recitationMode else "reading"
        viewModelScope.launch {
            localDao.upsertKhatmahPlan(
                LocalKhatmahEntity(
                    id = id,
                    title = cleanTitle,
                    targetDays = safeDays,
                    completedPages = 0L,
                    currentSurahNumber = 1L,
                    currentAyahNumber = 1L,
                    recitationMode = safeMode
                )
            )
            if (isSignedIn()) cloud?.createKhatmahPlan(cleanTitle, safeDays, safeMode, id = id)
            _statusBannerMessage.value = "تم إنشاء الختمة «$cleanTitle» — وفقك الله لإتمامها"
        }
    }

    fun advanceKhatmahProgress(plan: KhatmahPlan, pagesToAdd: Int) =
        setKhatmahPages(plan, (plan.completedPages + pagesToAdd).coerceIn(0L, 604L))

    /** Sets progress to the page the user is currently reading. */
    fun syncKhatmahToReadingPosition(plan: KhatmahPlan) =
        setKhatmahPages(plan, prefs.current.lastPage.toLong().coerceIn(0L, 604L))

    private fun setKhatmahPages(plan: KhatmahPlan, pages: Long) {
        val s = prefs.current
        viewModelScope.launch {
            localDao.updateKhatmahProgress(plan.id, pages, s.lastSurah.toLong(), s.lastAyah.toLong())
            if (isSignedIn()) {
                cloud?.updateKhatmahProgress(plan.id, pages, s.lastSurah.toLong(), s.lastAyah.toLong())
            }
            _statusBannerMessage.value = if (pages >= 604) {
                "مبارك! أتممت ختم القرآن الكريم — اللهم ارحمني بالقرآن"
            } else {
                "تقبل الله طاعتك! وصلت إلى صفحة $pages من 604"
            }
        }
    }

    fun deleteKhatmahPlan(planId: String) {
        viewModelScope.launch {
            localDao.deleteKhatmahPlan(planId)
            if (isSignedIn()) cloud?.deleteKhatmahPlan(planId)
        }
    }

    fun saveAyahBookmark(ayah: AyahItem, note: String) {
        val surah = surahMeta(ayah.surahNumber)
        val id = UUID.randomUUID().toString()
        viewModelScope.launch {
            localDao.upsertBookmark(
                LocalBookmarkEntity(
                    id = id,
                    surahNumber = surah.number.toLong(),
                    surahName = surah.nameArabic,
                    ayahNumber = ayah.numberInSurah.toLong(),
                    pageNumber = ayah.page.toLong(),
                    ayahSnippet = ayah.textUthmani.take(1000),
                    note = note.trim().take(500)
                )
            )
            if (isSignedIn()) {
                cloud?.addBookmark(
                    surahNumber = surah.number.toLong(),
                    surahName = surah.nameArabic,
                    ayahNumber = ayah.numberInSurah.toLong(),
                    pageNumber = ayah.page.toLong(),
                    ayahSnippet = ayah.textUthmani,
                    note = note,
                    id = id
                )
            }
            _statusBannerMessage.value = "حُفظت الآية ${ayah.numberInSurah} من سورة ${surah.nameArabic} في العلامات"
        }
    }

    fun removeBookmark(bookmarkId: String) {
        viewModelScope.launch {
            localDao.deleteBookmark(bookmarkId)
            if (isSignedIn()) cloud?.deleteBookmark(bookmarkId)
        }
    }

    // =====================================================================
    // PRAYER, QIBLA & ADHKAR
    // =====================================================================

    fun refreshPrayerDay() {
        val s = prefs.current
        val place = s.place
        if (place == null) {
            _prayerDay.value = null
            return
        }
        val tz = TimeZone.getTimeZone(place.timeZoneId)
        val now = System.currentTimeMillis()
        val today = PrayerTimesCalculator.calculateFor(place.latitude, place.longitude, now, tz, s.effectiveMethod, s.asrSchool)
        val tomorrow = PrayerTimesCalculator.calculateFor(place.latitude, place.longitude, now + 86_400_000L, tz, s.effectiveMethod, s.asrSchool)
        _prayerDay.value = PrayerDay(today, tomorrow, hijriToday(tz, s.hijriAdjustment), place, s.effectiveMethod)
        AdhanScheduler.scheduleAll(app)
    }

    private fun hijriToday(tz: TimeZone, adjustment: Int): HijriDate =
        com.example.domain.HijriUtil.hijriFor(System.currentTimeMillis(), tz, adjustment)

    fun selectCityForPrayer(city: QuranStaticCatalog.City) {
        prefs.update {
            it.copy(place = SavedPlace(city.latitude, city.longitude, city.nameArabic, city.countryCode, city.timeZoneId))
        }
        refreshPrayerDay()
        _statusBannerMessage.value = "تم ضبط المواقيت والقبلة على ${city.nameArabic}"
    }

    /** The saved city is not where the phone is: [km] away, or null when only the clock says so. */
    data class Travel(val city: String, val km: Int?, val at: String)

    private val _travel = MutableStateFlow<Travel?>(null)
    val travel: StateFlow<Travel?> = _travel.asStateFlow()

    fun checkTravel() {
        val place = prefs.current.place ?: return
        viewModelScope.launch {
            val kept = com.example.daily.HomeLayoutStore.get(app).keepCityAt
            val here = locationManager.lastLocation()
            val now = System.currentTimeMillis()
            val phone = java.util.TimeZone.getDefault()
            _travel.value = if (here != null) {
                fun far(lat: Double, lng: Double): Int = FloatArray(1).also { android.location.Location.distanceBetween(lat, lng, here.latitude, here.longitude, it) }[0].div(1000).toInt()
                val km = far(place.latitude, place.longitude)
                val keptHere = kept?.split(',')?.mapNotNull { it.toDoubleOrNull() }?.takeIf { it.size == 2 }?.let { (lat, lng) -> far(lat, lng) < TRAVEL_KM } == true
                if (km < TRAVEL_KM || keptHere) null else Travel(place.nameArabic, km, "${here.latitude},${here.longitude}")
            } else if (phone.getOffset(now) != java.util.TimeZone.getTimeZone(place.timeZoneId).getOffset(now) && kept != phone.id) Travel(place.nameArabic, null, phone.id)
            else null
        }
    }

    /** The user wants the times of the saved city even from here. */
    fun keepCity() {
        com.example.daily.HomeLayoutStore.get(app).keepCityAt = _travel.value?.at
        _travel.value = null
    }

    fun updateDeviceLocationFromGps() {
        if (_isUpdatingLocation.value) return
        viewModelScope.launch {
            _isUpdatingLocation.value = true
            locationManager.fetchCurrentPlace()
                .onSuccess { place ->
                    prefs.update { it.copy(place = place) }
                    _travel.value = null
                    refreshPrayerDay()
                    val bearing = LocationAndQiblaManager.qiblaBearing(place.latitude, place.longitude).toInt()
                    _statusBannerMessage.value = "تم تحديد موقعك: ${place.nameArabic} • القبلة ${bearing}°"
                }
                .onFailure { e ->
                    _statusBannerMessage.value = e.message ?: "تعذر تحديد الموقع — اختر مدينتك من القائمة"
                }
            _isUpdatingLocation.value = false
        }
    }

    fun compassFlow(): Flow<CompassReading> {
        val place = prefs.current.place ?: return emptyFlow()
        return locationManager.observeCompass(place.latitude, place.longitude)
    }

    fun setCalculationMethod(method: CalculationMethod?) {
        prefs.update { it.copy(calculationMethod = method) }
        refreshPrayerDay()
    }

    fun setAsrSchool(school: AsrSchool) {
        prefs.update { it.copy(asrSchool = school) }
        refreshPrayerDay()
    }

    fun setHijriAdjustment(days: Int) {
        prefs.update { it.copy(hijriAdjustment = days.coerceIn(-2, 2)) }
        refreshPrayerDay()
    }

    fun setPrayerAlert(prayer: Prayer, enabled: Boolean) {
        prefs.update { it.copy(prayerAlerts = if (enabled) it.prayerAlerts + prayer else it.prayerAlerts - prayer) }
        AdhanScheduler.scheduleAll(app)
    }

    fun setAdhkarReminders(enabled: Boolean) {
        prefs.update { it.copy(adhkarReminders = enabled) }
        AdhanScheduler.scheduleAll(app)
    }

    fun setDailyWirdReminder(enabled: Boolean) {
        prefs.update { it.copy(dailyWirdReminder = enabled) }
        AdhanScheduler.scheduleAll(app)
    }

    fun rescheduleAlarms() = AdhanScheduler.scheduleAll(app)

    fun sendTestNotification(isPrayer: Boolean) {
        val next = _prayerDay.value
        val sent = NoorNotifications.post(
            app,
            4242,
            if (isPrayer) "تجربة تنبيه الأذان" else "تجربة تذكير الأذكار",
            if (isPrayer) "هكذا سيصلك تنبيه دخول وقت الصلاة${next?.let { " في ${it.place.nameArabic}" } ?: ""}."
            else "«أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ» — هكذا سيصلك تذكير الأذكار.",
            isPrayer
        )
        _statusBannerMessage.value = if (sent) "تم إرسال إشعار تجريبي" else "يرجى السماح بالإشعارات من إعدادات الهاتف"
    }

    private fun dayKey(): String {
        val c = Calendar.getInstance()
        return "%04d%02d%02d".format(java.util.Locale.US, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH))
    }

    private fun loadTodayCounters() {
        val key = dayKey()
        val ids = QuranStaticCatalog.adhkarCatalog.map { it.id } +
            QuranStaticCatalog.dailyDhikrChecklist.map { it.first } +
            listOf("sebha", com.example.notifications.SalawatReminder.COUNTER_KEY)
        _todayCounters.value = ids.associateWith { prefs.dailyCounter(key, it) } + prefs.dailyCounters(key, com.example.library.Hisn.PREFIX)
    }

    /** The open chapter of «حصن المسلم», or null for the list of chapters. */
    private val _hisnChapter = MutableStateFlow<String?>(null)
    val hisnChapter: StateFlow<String?> = _hisnChapter.asStateFlow()
    fun openHisn(id: String?) { _hisnChapter.value = id }

    fun setCounter(id: String, value: Int) {
        prefs.setDailyCounter(dayKey(), id, value)
        _todayCounters.value = _todayCounters.value + (id to value)
        readingStats.refresh()
    }

    fun recordAdhkarCompleted(category: String, zekrTitle: String, count: Int, target: Int) {
        if (count <= 0) return
        val id = UUID.randomUUID().toString()
        viewModelScope.launch {
            localDao.insertAdhkarLog(
                LocalAdhkarLogEntity(
                    id = id,
                    category = category,
                    zekrTitle = zekrTitle,
                    completedCount = count.toLong(),
                    targetCount = target.toLong()
                )
            )
            if (isSignedIn()) {
                cloud?.logAdhkarCompletion(category, zekrTitle, count.toLong(), target.toLong().coerceAtLeast(1L), id = id)
            }
            _statusBannerMessage.value = "تقبّل الله ذكرك: «$zekrTitle» ($count مرة)"
        }
    }

    // =====================================================================
    // ACCOUNT & SYNC
    // =====================================================================

    fun onSignedIn() {
        _signedInEmail.value = FirebaseSupport.currentUserEmail(app)
        syncNow()
    }

    fun onSignedOut() {
        _signedInEmail.value = null
        _statusBannerMessage.value = "تم تسجيل الخروج — بياناتك ما زالت محفوظة على هذا الجهاز"
    }

    /** Two-way merge by id: pushes local-only items to the cloud and pulls cloud-only items. */
    fun syncNow() {
        val repo = cloud ?: return
        if (!isSignedIn() || _isSyncing.value) return
        viewModelScope.launch {
            _isSyncing.value = true
            try {
                val plans = repo.fetchKhatmahPlans()
                val cloudPlanIds = plans.map { it.id }.toSet()
                val localPlans = (khatmahPlansState.value as? FirestoreListState.Success)?.items
                    ?: localDao.snapshotKhatmahPlans().map { it.toDomain() }
                val localPlanIds = localPlans.map { it.id }.toSet()
                localPlans.filter { it.id !in cloudPlanIds }.forEach { p ->
                    repo.createKhatmahPlan(p.title, p.targetDays, p.recitationMode, p.currentSurahNumber, p.currentAyahNumber, p.completedPages, id = p.id)
                }
                plans.filter { it.id !in localPlanIds }.forEach { p ->
                    localDao.upsertKhatmahPlan(
                        LocalKhatmahEntity(
                            id = p.id, title = p.title, targetDays = p.targetDays, completedPages = p.completedPages,
                            currentSurahNumber = p.currentSurahNumber, currentAyahNumber = p.currentAyahNumber,
                            recitationMode = p.recitationMode,
                            createdAtMillis = p.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    )
                }

                val marks = repo.fetchBookmarks()
                val cloudMarkIds = marks.map { it.id }.toSet()
                val localMarks = localDao.snapshotBookmarks()
                val localMarkIds = localMarks.map { it.id }.toSet()
                localMarks.filter { it.id !in cloudMarkIds }.forEach { b ->
                    repo.addBookmark(b.surahNumber, b.surahName, b.ayahNumber, b.pageNumber, b.ayahSnippet, b.note, id = b.id)
                }
                marks.filter { it.id !in localMarkIds }.forEach { b ->
                    localDao.upsertBookmark(
                        LocalBookmarkEntity(
                            id = b.id, surahNumber = b.surahNumber, surahName = b.surahName, ayahNumber = b.ayahNumber,
                            pageNumber = b.pageNumber, ayahSnippet = b.ayahSnippet, note = b.note,
                            createdAtMillis = b.createdAt?.toDate()?.time ?: System.currentTimeMillis()
                        )
                    )
                }
                _statusBannerMessage.value = "تمت مزامنة ختماتك وعلاماتك مع حسابك"
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _statusBannerMessage.value = "تعذرت المزامنة الآن، سنحاول لاحقاً"
            } finally {
                _isSyncing.value = false
            }
        }
    }

    // =====================================================================
    // ADHAN SOUND, SALAWAT REMINDERS
    // =====================================================================

    private val alertStore = com.example.notifications.AlertSettingsStore.get(app)
    val alertSettings: StateFlow<com.example.notifications.AlertSettings> = alertStore.settings

    fun updateAlerts(transform: (com.example.notifications.AlertSettings) -> com.example.notifications.AlertSettings) {
        alertStore.update(transform)
        AdhanScheduler.scheduleAll(app)
    }

    /** Keeps read access to an audio file the user picked (adhan or salawat recording). */
    fun persistAudioPermission(uri: android.net.Uri) {
        runCatching {
            app.contentResolver.takePersistableUriPermission(uri, android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun testAdhan() {
        val ok = com.example.notifications.AdhanPlayerService.start(app, "تجربة الأذان", "هكذا سيُرفع الأذان عند دخول وقت الصلاة", isFajr = false)
        if (!ok) _statusBannerMessage.value = "تعذر تشغيل الأذان، تأكد من السماح بالإشعارات"
    }

    fun testSalawat() {
        com.example.notifications.SalawatReminder.fire(app) {
            com.example.notifications.SalawatReminder.lastIssue?.let { _statusBannerMessage.value = it }
        }
    }

    fun countSalawat(amount: Int = 1) {
        val key = com.example.notifications.SalawatReminder.COUNTER_KEY
        setCounter(key, (_todayCounters.value[key] ?: 0) + amount)
    }

    // =====================================================================
    // IN-APP UPDATES
    // =====================================================================

    private val _updateInfo = MutableStateFlow<com.example.update.UpdateInfo?>(null)
    val updateInfo: StateFlow<com.example.update.UpdateInfo?> = _updateInfo.asStateFlow()

    private val _updateProgress = MutableStateFlow<Int?>(null)
    val updateProgress: StateFlow<Int?> = _updateProgress.asStateFlow()

    private val _updateDismissed = MutableStateFlow(false)
    val updateDismissed: StateFlow<Boolean> = _updateDismissed.asStateFlow()

    private var updateJob: Job? = null

    fun checkForUpdates(manual: Boolean) {
        viewModelScope.launch {
            try {
                val info = com.example.update.AppUpdater.check()
                // Turning the phone asks again: an update that was put off for later stays so.
                val known = _updateInfo.value?.versionName
                _updateInfo.value = info
                if (info != null && (manual || info.versionName != known)) _updateDismissed.value = false
                else if (manual) _statusBannerMessage.value = "أنت تستخدم أحدث نسخة (${com.example.BuildConfig.VERSION_NAME})"
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                if (manual) _statusBannerMessage.value = e.message ?: "تعذر البحث عن تحديث الآن"
            }
        }
    }

    fun dismissUpdate() {
        _updateDismissed.value = true
    }

    fun startUpdate() {
        val info = _updateInfo.value ?: return
        if (updateJob?.isActive == true) return
        if (!com.example.update.AppUpdater.canInstall(app)) {
            _statusBannerMessage.value = "اسمح لنور المرتل بتثبيت التحديثات (مرة واحدة فقط) ثم اضغط تحديث مرة أخرى"
            com.example.update.AppUpdater.openInstallPermission(app)
            return
        }
        updateJob = viewModelScope.launch {
            _updateProgress.value = 0
            try {
                val apk = com.example.update.AppUpdater.download(app, info) { _updateProgress.value = it }
                com.example.update.AppUpdater.install(app, apk)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                _statusBannerMessage.value = e.message ?: "تعذر تنزيل التحديث"
            } finally {
                _updateProgress.value = null
            }
        }
    }

    // =====================================================================
    // HIFZ (spaced repetition) & MUTASHABIHAT
    // =====================================================================

    private val hifzStore = com.example.data.hifz.HifzStore.get(app)
    val hifz: StateFlow<com.example.data.hifz.HifzState> = hifzStore.state

    fun pagesOfSurah(surah: Int): List<Int> = store.surah(surah).map { it.page }.distinct()

    fun pagesOfJuz(juz: Int): List<Int> {
        val starts = com.example.data.stats.ReadingStats.JUZ_START_PAGES
        val start = starts[juz - 1]
        val end = if (juz == 30) 604 else starts[juz] - 1
        return (start..end).toList()
    }

    fun markMemorized(pages: List<Int>) {
        hifzStore.addPages(pages)
        pages.forEach { khatmahStore.record(com.example.data.khatmah.KhatmahKind.HIFZ, it) }
        _statusBannerMessage.value = "أُضيفت ${pages.size} صفحة لجدول المراجعة — سنذكّرك بكل صفحة قبل أن تُنسى بإذن الله"
    }

    fun unmarkMemorized(pages: List<Int>) = hifzStore.removePages(pages)

    fun reviewHifzPage(page: Int, grade: com.example.data.hifz.ReviewGrade) {
        hifzStore.review(page, grade)
        readingStats.recordPage(page)
    }

    // =====================================================================
    // KHUSHU MODE + HANDS-FREE PAGE TURNING
    // =====================================================================

    private val _khushu = MutableStateFlow(false)
    val khushu: StateFlow<Boolean> = _khushu.asStateFlow()

    fun setKhushu(on: Boolean) {
        _khushu.value = on
        if (on && !com.example.util.KhushuMode.hasAccess(app)) {
            _statusBannerMessage.value = "فعّل صلاحية «عدم الإزعاج» لنور المرتل لتُكتم الإشعارات، الإضاءة الدافئة تعمل الآن"
            com.example.util.KhushuMode.requestAccess(app)
            return
        }
        val silenced = com.example.util.KhushuMode.apply(app, on)
        if (on && silenced) _statusBannerMessage.value = "وضع الخشوع: كُتمت الإشعارات (الأذان والمنبهات تعمل)، وإضاءة دافئة للقراءة"
    }

    /** Wave a hand over the phone's top sensor to turn the page. */
    private val _handsFree = MutableStateFlow(false)
    val handsFree: StateFlow<Boolean> = _handsFree.asStateFlow()
    fun setHandsFree(on: Boolean) { _handsFree.value = on }

    /** Automatic page turn every N seconds in page view (auto-scroll in ayah view); 0 = off. */
    private val _autoTurnSeconds = MutableStateFlow(0)
    val autoTurnSeconds: StateFlow<Int> = _autoTurnSeconds.asStateFlow()
    fun setAutoTurn(seconds: Int) { _autoTurnSeconds.value = seconds.coerceIn(0, 600) }

    // =====================================================================
    // NAVIGATION REQUESTS (voice assistant, notifications, cards)
    // =====================================================================

    private val _nav = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Destination names (MUSHAF, PRAYER_ADHKAR...) or overlay screens (journey, camera, khatmat, ask, topics). */
    val navRequests: kotlinx.coroutines.flow.SharedFlow<String> = _nav

    fun navigate(target: String) { _nav.tryEmit(target) }

    private val _videoRequests = kotlinx.coroutines.flow.MutableSharedFlow<VideoRequest>(extraBufferCapacity = 1)
    /** Ayat to open in the video studio; [story]: with the places of the prophets' stories. */
    data class VideoRequest(val surah: Int, val from: Int, val to: Int, val story: Boolean)
    val videoRequests: kotlinx.coroutines.flow.SharedFlow<VideoRequest> = _videoRequests
    fun makeVideo(surah: Int, from: Int, to: Int = from, story: Boolean = false) { _videoRequests.tryEmit(VideoRequest(surah, from, to, story)) }

    private val _agentRequests = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1)
    /** Spoken requests that change something: the assistant shows them for confirmation. */
    val agentRequests: kotlinx.coroutines.flow.SharedFlow<String> = _agentRequests

    override fun agentOpen(target: String) = navigate(target)
    override fun agentSleep(minutes: Int) = setSleepTimer(minutes)
    override fun agentVideo(surah: Int, from: Int, to: Int) = makeVideo(surah, from, to)
    override fun agentPlay(surah: Int, ayah: Int, reciterId: String?) {
        viewModelScope.launch {
            store.ensureLoaded()
            reciterId?.let { id -> com.example.data.local.Reciters.byId(id)?.let(::selectReciter) }
            playFrom(surah, ayah)
        }
    }

    // =====================================================================
    // SMART KHATMAT (reading / listening / hifz, auto-tracked)
    // =====================================================================

    val khatmat: StateFlow<List<com.example.data.khatmah.Khatmah>> = khatmahStore.all
    val khatmahJustFinished: StateFlow<com.example.data.khatmah.Khatmah?> = khatmahStore.justFinished

    fun createKhatmah(title: String, kind: com.example.data.khatmah.KhatmahKind, days: Int) {
        val k = khatmahStore.create(title.trim().take(80), kind, days)
        _statusBannerMessage.value = "بدأت «${k.title}» — كل صفحة ${if (kind == com.example.data.khatmah.KhatmahKind.LISTENING) "تسمعها" else if (kind == com.example.data.khatmah.KhatmahKind.HIFZ) "تحفظها" else "تقرؤها"} تُحسب تلقائياً"
    }

    fun deleteKhatmah(id: String) = khatmahStore.delete(id)
    fun advanceKhatmah(id: String, pages: Int) = khatmahStore.advance(id, pages)
    fun extendKhatmah(id: String, newTargetDay: Long) = khatmahStore.setTargetDay(id, newTargetDay)
    fun consumeKhatmahFinished() = khatmahStore.consumeFinished()
    fun khatmahHistory() = khatmahStore.history()

    // ---- "Read with the sheikh": a khatmah wird recited on the mushaf page ----

    data class KhatmahSession(
        val khatmahId: String,
        val title: String,
        val kind: com.example.data.khatmah.KhatmahKind,
        val fromPage: Int,
        val toPage: Int,
        val finished: Boolean = false
    ) {
        val pageCount: Int get() = toPage - fromPage + 1
    }

    private val _khatmahSession = MutableStateFlow<KhatmahSession?>(null)
    val khatmahSession: StateFlow<KhatmahSession?> = _khatmahSession.asStateFlow()

    /**
     * Opens the mushaf on the khatmah's next page and the sheikh recites today's wird from there,
     * continuously, page after page. The page follows the recitation (ayah + word highlighted) and
     * each page counts for the khatmah as the sheikh finishes it.
     */
    fun startKhatmahSession(k: com.example.data.khatmah.Khatmah, pages: Int? = null) {
        viewModelScope.launch {
            store.ensureLoaded()
            val today = com.example.data.khatmah.epochDayOf(System.currentTimeMillis())
            val left = (k.todayTarget(today) - k.doneToday(today)).coerceAtLeast(1)
            val count = (pages ?: left).coerceIn(1, 604)
            val from = k.nextPage.coerceIn(1, 604)
            val to = (from + count - 1).coerceAtMost(604)
            val verses = (from..to).flatMap { store.page(it) }
            if (verses.isEmpty()) return@launch
            // Continue from the exact ayah where the last session stopped (on the same page).
            val resume = resumeVerse(k)
            val startIndex = resume?.let { r -> verses.indexOfFirst { it.globalNumber == r.globalNumber } }?.coerceAtLeast(0) ?: 0
            setMushafDisplayMode(com.example.data.prefs.MushafDisplayMode.PAGE_BY_PAGE)
            openPage(from)
            _khatmahSession.value = KhatmahSession(k.id, k.title, k.kind, from, to)
            val s = prefs.current
            player.play(audioFor(verses), startIndex, 1, s.playbackSpeed, false)
            _statusBannerMessage.value = "ورد «${k.title}»: ${count} ${if (count == 1) "صفحة" else "صفحات"} مع الشيخ ${selectedReciter.value.nameArabic} — من صفحة ${from} لـ ${to}"
        }
    }

    fun stopKhatmahSession() {
        _khatmahSession.value = null
        player.stop()
    }

    fun dismissKhatmahSession() { _khatmahSession.value = null }

    /** Continue the same khatmah for [pages] more pages after the wird is done. */
    fun continueKhatmahSession(pages: Int) {
        val sess = _khatmahSession.value ?: return
        val k = khatmahStore.all.value.firstOrNull { it.id == sess.khatmahId } ?: return
        startKhatmahSession(k, pages)
    }

    private val tracker by lazy { com.example.data.khatmah.KhatmahTracker.get(app) }
    private var readingPage = 0
    private var readingPageSince = 0L

    /**
     * Reading khatmah: time on each page is added up (also across visits), and the page counts once
     * it reaches a reading time that depends on how much text the page holds — a quick flip through
     * the mushaf doesn't count as reading.
     */
    private fun noteReadingPage(page: Int) {
        val now = System.currentTimeMillis()
        if (page == readingPage) { checkReadingDwell(now); return }
        closeReadingSegment(now)
        readingPage = page
        readingPageSince = now
    }

    private fun closeReadingSegment(now: Long = System.currentTimeMillis()) {
        val page = readingPage
        if (page <= 0 || readingPageSince == 0L) return
        val spent = (now - readingPageSince).coerceIn(0L, MAX_SEGMENT_MS)
        readingPageSince = now
        val total = tracker.addDwell(page, spent)
        if (total >= tracker.readingThresholdMs(store.page(page))) {
            khatmahStore.record(com.example.data.khatmah.KhatmahKind.READING, page)
        }
    }

    private fun checkReadingDwell(now: Long = System.currentTimeMillis()) {
        if (readingPage <= 0 || readingPageSince == 0L || !appInForeground) return
        if (!mushafVisibleForReading) return
        closeReadingSegment(now)
    }

    /** True while the mushaf screen is on screen (reading time only counts then). */
    @Volatile var mushafVisibleForReading: Boolean = false
    @Volatile private var appInForeground: Boolean = true

    /** The app went to the background: count the time on the current page, then stop the clock. */
    fun onAppBackground() {
        closeReadingSegment()
        appInForeground = false
        player.onScreen = false
        readingPageSince = 0L
    }

    fun onAppForeground() {
        appInForeground = true
        player.onScreen = true
        if (readingPage > 0) readingPageSince = System.currentTimeMillis()
    }

    fun onMushafVisible(visible: Boolean) {
        if (!visible) closeReadingSegment()
        mushafVisibleForReading = visible
        readingPageSince = if (visible && readingPage > 0) System.currentTimeMillis() else 0L
    }

    private fun onAyahHeard(v: QuranVerse) {
        val pageVerses = store.page(v.page)
        if (tracker.markHeard(v, pageVerses)) {
            khatmahStore.record(com.example.data.khatmah.KhatmahKind.LISTENING, v.page)
            // Reading along with the sheikh counts for the khatmah the session belongs to.
            _khatmahSession.value?.takeIf { v.page in it.fromPage..it.toPage }?.let { khatmahStore.record(it.kind, v.page) }
        }
    }

    // ---- Precise khatmah tools: exact resume, manual page correction, undo ----

    /** Opens (reading) or plays (listening) the khatmah from the exact ayah where it stopped. */
    fun resumeKhatmah(k: com.example.data.khatmah.Khatmah) {
        viewModelScope.launch {
            store.ensureLoaded()
            val resume = resumeVerse(k) ?: return@launch
            if (k.kind == com.example.data.khatmah.KhatmahKind.LISTENING) {
                startKhatmahSession(k)
            } else {
                setMushafDisplayMode(com.example.data.prefs.MushafDisplayMode.PAGE_BY_PAGE)
                openAyah(resume.surah, resume.ayah)
                openPage(resume.page)
                _statusBannerMessage.value = "«${k.title}»: كمّل من سورة ${surahMeta(resume.surah).nameArabic} آية ${resume.ayah} (صفحة ${resume.page})"
            }
        }
    }

    /** Where to continue: the remembered ayah if it is on the next unread page, else that page's first ayah. */
    fun resumeVerse(k: com.example.data.khatmah.Khatmah): QuranVerse? {
        val next = k.nextPage.coerceIn(1, 604)
        val remembered = if (k.resumeSurah > 0) store.verse(k.resumeSurah, k.resumeAyah) else null
        return remembered?.takeIf { it.page == next && !k.hasPage(it.page) } ?: store.page(next).firstOrNull()
    }

    fun setKhatmahPages(id: String, from: Int, to: Int, done: Boolean) {
        khatmahStore.setPages(id, from, to, done)
        _statusBannerMessage.value = if (done) "تم تعليم الصفحات ${from}–${to} كمقروءة" else "تم إلغاء الصفحات ${from}–${to}"
    }

    fun undoKhatmahCorrection() {
        _statusBannerMessage.value = if (khatmahStore.undoLastCorrection()) "تم التراجع عن آخر تعديل" else "مفيش تعديل أتراجع عنه"
    }

    fun canUndoKhatmah(): Boolean = khatmahStore.canUndo

    /** Pages of the current khatmah page (0..1) that the reader already spent time on today, for the strip. */
    fun readingProgressOf(page: Int): Float {
        val need = tracker.readingThresholdMs(store.page(page)).coerceAtLeast(1)
        return (tracker.dwellOf(page).toFloat() / need).coerceIn(0f, 1f)
    }

    // =====================================================================
    // VOICE ASSISTANT
    // =====================================================================

    data class VoiceState(
        val listening: Boolean = false,
        val thinking: Boolean = false,
        val partial: String = "",
        val heard: String = "",
        val reply: String = "",
        val level: Float = 0f,
        val continuous: Boolean = false
    )

    private val _voice = MutableStateFlow(VoiceState())
    val voice: StateFlow<VoiceState> = _voice.asStateFlow()
    private var voiceOpen = false

    private val voiceParser by lazy {
        com.example.domain.VoiceCommandParser(
            QuranStaticCatalog.allSurahs.associate { it.number to it.nameArabic },
            QuranStaticCatalog.worldReciters.associate { it.id to it.nameArabic }
        )
    }

    fun openVoiceAssistant() {
        voiceOpen = true
        _voice.value = _voice.value.copy(reply = "", heard = "", partial = "")
        startVoiceListening()
    }

    fun closeVoiceAssistant() {
        voiceOpen = false
        voiceSpeech.stop()
        speaker.stop()
        _voice.value = _voice.value.copy(listening = false, thinking = false, partial = "", level = 0f)
    }

    fun setVoiceContinuous(on: Boolean) { _voice.value = _voice.value.copy(continuous = on) }

    fun startVoiceListening() {
        speaker.stop()
        // Lower the recitation so the microphone hears the user.
        if (isPlaying.value) player.pause()
        _voice.value = _voice.value.copy(listening = true, partial = "", level = 0f)
        voiceSpeech.start(
            onPartial = { t -> _voice.value = _voice.value.copy(partial = t) },
            onFinal = { t ->
                _voice.value = _voice.value.copy(listening = false, partial = "", level = 0f)
                if (t.isBlank()) sayReply("لم أسمع شيئاً، اضغط الميكروفون وتكلم") else handleVoiceText(t)
            },
            onError = { msg ->
                _voice.value = _voice.value.copy(listening = false, level = 0f, reply = msg)
            },
            onLevel = { lvl -> _voice.value = _voice.value.copy(level = lvl) }
        )
    }

    fun stopVoiceListening() {
        voiceSpeech.stop()
        _voice.value = _voice.value.copy(listening = false, level = 0f)
    }

    /** Also used by the typed fallback field. */
    fun handleVoiceText(text: String) {
        _voice.value = _voice.value.copy(heard = text, thinking = true, reply = "")
        viewModelScope.launch {
            store.ensureLoaded()
            // A request that changes something is shown in the assistant's page, to be confirmed there.
            val actions = com.example.agent.AgentParser.parse(text)
            if (actions.any { it.needsYes } || com.example.agent.DayBrief.isAsked(text)) {
                _agentRequests.tryEmit(text)
                sayReply(if (actions.isEmpty()) "ده ملخص يومك" else "كتبتهالك في المساعد، وافق عليها هناك")
                return@launch
            }
            if (actions.any { it is com.example.agent.AgentAction.MakeVideo || it is com.example.agent.AgentAction.Open }) {
                actions.forEach { com.example.agent.AgentExecutor.run(app, it, this@NoorMainViewModel) }
                sayReply("تمام")
                return@launch
            }
            val reply = runCatching { executeVoice(voiceParser.parse(text)) }.getOrElse { it.localizedMessage ?: "حدث خطأ" }
            sayReply(reply)
        }
    }

    private fun sayReply(reply: String) {
        _voice.value = _voice.value.copy(thinking = false, reply = reply)
        speaker.speak(reply) {
            if (voiceOpen && _voice.value.continuous && !isPlaying.value) startVoiceListening()
        }
    }

    private fun surahName(n: Int) = surahMeta(n).nameArabic

    // =====================================================================
    // LIVE CALL (Gemini Live)
    // =====================================================================

    val live: com.example.live.LiveCall by lazy {
        com.example.live.LiveCall(app, viewModelScope, object : com.example.live.LiveHost {
            override fun livePause() { speaker.stop(); if (isPlaying.value) player.pause() }
            override fun liveResume() = player.resume()
            override fun liveStop() = player.stop()
            override val liveReciting: Boolean get() = isPlaying.value
            override fun liveRun(action: com.example.agent.AgentAction) = com.example.agent.AgentExecutor.run(app, action, this@NoorMainViewModel)
            override suspend fun liveTafsir(surah: Int, ayah: Int): Pair<String, String>? =
                arabicTafsirFor(surah, ayah)?.takeIf { it.isNotBlank() }?.let { prefs.current.tafsirSource.arabicName to it }
            override fun livePrayers(): String? = _prayerDay.value?.let { day ->
                com.example.domain.Prayer.entries.filter { it.isObligatory }.joinToString("، ") { "${it.arabicName} ${day.today.formatted(it)}" } + ". " + nextPrayerSentence()
            }
        })
    }

    private suspend fun executeVoice(cmd: com.example.domain.VoiceCommand): String {
        return when (cmd) {
            is com.example.domain.VoiceCommand.PlaySurah -> {
                cmd.reciterId?.let { id -> com.example.data.local.Reciters.byId(id)?.let(::selectReciter) }
                val meta = surahMeta(cmd.surah)
                selectSurah(meta, cmd.fromAyah)
                val verses = store.surah(cmd.surah)
                val s = prefs.current
                val start = ((cmd.fromAyah ?: 1) - 1).coerceIn(0, (verses.size - 1).coerceAtLeast(0))
                player.play(audioFor(verses), start, s.ayahRepeatCount, s.playbackSpeed, _shadowingMode.value)
                navigate("MUSHAF")
                val reciter = com.example.data.local.Reciters.byId(prefs.current.reciterId)?.nameArabic.orEmpty()
                "أبشر، أشغّل سورة ${meta.nameArabic}${cmd.fromAyah?.let { " من الآية $it" }.orEmpty()} بصوت الشيخ $reciter"
            }
            is com.example.domain.VoiceCommand.OpenSurah -> {
                openAyah(cmd.surah, cmd.ayah ?: 1)
                navigate("MUSHAF")
                "فتحت سورة ${surahName(cmd.surah)}${cmd.ayah?.let { "، الآية $it" }.orEmpty()}"
            }
            is com.example.domain.VoiceCommand.OpenPage -> {
                openPage(cmd.page); navigate("MUSHAF")
                "فتحت الصفحة ${cmd.page}"
            }
            is com.example.domain.VoiceCommand.OpenJuz -> {
                val page = com.example.data.stats.ReadingStats.JUZ_START_PAGES.getOrNull(cmd.juz - 1) ?: 1
                openPage(page); navigate("MUSHAF")
                "فتحت الجزء ${cmd.juz}، صفحة $page"
            }
            com.example.domain.VoiceCommand.WhereDidIStop -> {
                val st = prefs.current
                "وقفت عند سورة ${surahName(st.lastSurah)}، الآية ${st.lastAyah}، صفحة ${st.lastPage}. قل «كمّل القراءة» لأفتحها لك"
            }
            com.example.domain.VoiceCommand.ContinueReading -> {
                val st = prefs.current
                openAyah(st.lastSurah, st.lastAyah); navigate("MUSHAF")
                "تفضل، نكمل من سورة ${surahName(st.lastSurah)} الآية ${st.lastAyah}"
            }
            com.example.domain.VoiceCommand.NextPrayer -> nextPrayerSentence()
            com.example.domain.VoiceCommand.Pause -> { player.pause(); "أوقفت التلاوة مؤقتاً" }
            com.example.domain.VoiceCommand.Resume -> { player.resume(); "نكمل التلاوة" }
            com.example.domain.VoiceCommand.Stop -> { player.stop(); "أوقفت التلاوة" }
            is com.example.domain.VoiceCommand.SleepTimer -> { player.setSleepTimer(cmd.minutes); "تمام، التلاوة ستتوقف بهدوء بعد ${cmd.minutes} دقيقة" }
            com.example.domain.VoiceCommand.TafsirCurrent -> {
                val st = prefs.current
                val t = arabicTafsirFor(st.lastSurah, st.lastAyah)
                if (t.isNullOrBlank()) "التفسير غير محمّل لهذه السورة، اتصل بالإنترنت مرة واحدة"
                else "تفسير الآية ${st.lastAyah} من سورة ${surahName(st.lastSurah)}: $t"
            }
            is com.example.domain.VoiceCommand.Adhkar -> { navigate("PRAYER_ADHKAR"); if (cmd.evening) "فتحت أذكار المساء، حصّن نفسك" else "فتحت أذكار الصباح، صباحك ذكر" }
            com.example.domain.VoiceCommand.Qibla -> { navigate("PRAYER_ADHKAR"); "فتحت بوصلة القبلة، ضع الموبايل مستوياً" }
            com.example.domain.VoiceCommand.HijriDate -> _prayerDay.value?.let { "اليوم ${it.hijri.day} ${it.hijri.monthNameArabic} سنة ${it.hijri.year} هجرية" }
                ?: "حدّد موقعك أولاً لأحسب التاريخ"
            is com.example.domain.VoiceCommand.SearchMeaning -> {
                askTheMushaf("ما الآيات التي تتحدث عن ${cmd.query}؟")
                navigate("ask")
                "أبحث لك عن آيات عن ${cmd.query}"
            }
            is com.example.domain.VoiceCommand.SetReciter -> {
                val r = reciterById(cmd.reciterId)
                selectReciter(r)
                "اخترت الشيخ ${r.nameArabic}. قل مثلاً «شغّل سورة الملك»"
            }
            com.example.domain.VoiceCommand.SurahJourney -> { navigate("journey"); "تعال نبدأ رحلة مع سورة ${_selectedSurah.value.nameArabic}" }
            com.example.domain.VoiceCommand.CameraMushaf -> { navigate("camera"); "وجّه الكاميرا على صفحة المصحف" }
            is com.example.domain.VoiceCommand.Unknown -> interpretWithAi(cmd.text)
        }
    }

    private fun nextPrayerSentence(): String {
        val day = _prayerDay.value ?: return "حدّد موقعك من شاشة الصلاة أولاً"
        val now = System.currentTimeMillis()
        val next = com.example.domain.Prayer.entries.firstOrNull { it.isObligatory && day.today.epochMillis(it) > now }
        val (p, at, label) = if (next != null) Triple(next, day.today.epochMillis(next), day.today.formatted(next))
        else Triple(com.example.domain.Prayer.FAJR, day.tomorrow.epochMillis(com.example.domain.Prayer.FAJR), day.tomorrow.formatted(com.example.domain.Prayer.FAJR))
        val mins = ((at - now) / 60_000L).toInt()
        val left = if (mins >= 60) "${mins / 60} ساعة و${mins % 60} دقيقة" else "$mins دقيقة"
        return "الصلاة القادمة ${p.arabicName} الساعة $label، باقي $left"
    }

    /** Free-form request: the AI picks an app action or answers briefly. */
    private suspend fun interpretWithAi(text: String): String {
        val prompt = """
            أنت المساعد الصوتي لتطبيق مصحف. طلب المستخدم (بالعامية أو الفصحى): "$text"
            إن كان الطلب أمراً للتطبيق فأعد {"action": "...", ...} حيث action واحد من:
            play_surah (surah رقم، ayah اختياري)، open_surah (surah, ayah)، open_page (page)، next_prayer، stop، pause، resume، sleep (minutes)، ask (question).
            وإن كان سؤالاً دينياً أو عن القرآن فأعد {"action":"answer","answer":"إجابة قصيرة جداً (جملتين) مناسبة للنطق"}.
            لا تفتِ في المسائل الخلافية، ولا تخترع آيات. أعد JSON فقط.
        """.trimIndent()
        return when (val r = com.example.data.ai.AiTasks.runJson(app, prompt, timeoutMs = 45_000L)) {
            com.example.data.ai.AiTasks.Outcome.NoKey ->
                "لم أفهم الطلب. جرّب مثلاً: «شغّل سورة الكهف بصوت المنشاوي» أو «فين وقفت». ولأسئلة أوسع أضف مفتاح Gemini في المساعد."
            is com.example.data.ai.AiTasks.Outcome.Failed -> "لم أفهم الطلب، جرّب صياغة أقصر"
            is com.example.data.ai.AiTasks.Outcome.Ok -> {
                val j = r.json
                val surah = j.optInt("surah", 0)
                when (j.optString("action")) {
                    "play_surah" -> if (surah in 1..114) executeVoice(com.example.domain.VoiceCommand.PlaySurah(surah, null, j.optInt("ayah", 0).takeIf { it > 0 })) else "لم أحدد السورة"
                    "open_surah" -> if (surah in 1..114) executeVoice(com.example.domain.VoiceCommand.OpenSurah(surah, j.optInt("ayah", 0).takeIf { it > 0 })) else "لم أحدد السورة"
                    "open_page" -> executeVoice(com.example.domain.VoiceCommand.OpenPage(j.optInt("page", 1).coerceIn(1, 604)))
                    "next_prayer" -> nextPrayerSentence()
                    "stop" -> executeVoice(com.example.domain.VoiceCommand.Stop)
                    "pause" -> executeVoice(com.example.domain.VoiceCommand.Pause)
                    "resume" -> executeVoice(com.example.domain.VoiceCommand.Resume)
                    "sleep" -> executeVoice(com.example.domain.VoiceCommand.SleepTimer(j.optInt("minutes", 15).coerceIn(1, 180)))
                    "ask" -> { askTheMushaf(j.optString("question", text)); navigate("ask"); "أبحث لك في القرآن" }
                    else -> j.optString("answer").ifBlank { "لم أفهم الطلب، جرّب صياغة أخرى" }
                }
            }
        }
    }

    // =====================================================================
    // ASK THE MUSHAF
    // =====================================================================

    data class AskAyah(val verse: QuranVerse, val point: String, val tafsir: String?)

    sealed interface AskState {
        data object Idle : AskState
        data class Loading(val question: String) : AskState
        data object NoKey : AskState
        data class Ready(val question: String, val answer: String, val ayat: List<AskAyah>, val note: String) : AskState
        data class Error(val message: String) : AskState
    }

    private val _ask = MutableStateFlow<AskState>(AskState.Idle)
    val ask: StateFlow<AskState> = _ask.asStateFlow()
    private var askJob: Job? = null

    fun askTheMushaf(question: String) {
        if (question.isBlank()) return
        askJob?.cancel()
        askJob = viewModelScope.launch {
            _ask.value = AskState.Loading(question)
            store.ensureLoaded()
            val prompt = """
                سؤال المستخدم: "$question"
                أجب من القرآن الكريم أولاً. أعد JSON فقط:
                {"answer":"خلاصة الإجابة في فقرة واضحة، تعتمد على الآيات وتذكر أقوال العلماء المشهورة باختصار إن وُجد خلاف",
                 "ayat":[{"surah":رقم,"ayah":رقم,"point":"وجه الدلالة من الآية في جملة"}],
                 "note":"المصادر التفسيرية المعتمدة (مثل الطبري، ابن كثير، السعدي) وتنبيه بالرجوع لأهل العلم في الفتوى"}
                من ٣ إلى ٨ آيات، وتأكد تماماً من أرقام السور والآيات.
            """.trimIndent()
            _ask.value = when (val r = com.example.data.ai.AiTasks.runJson(app, prompt)) {
                com.example.data.ai.AiTasks.Outcome.NoKey -> AskState.NoKey
                is com.example.data.ai.AiTasks.Outcome.Failed -> AskState.Error(r.message)
                is com.example.data.ai.AiTasks.Outcome.Ok -> {
                    val arr = r.json.optJSONArray("ayat")
                    val ayat = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                        val o = arr!!.optJSONObject(i) ?: return@mapNotNull null
                        val v = store.verse(o.optInt("surah"), o.optInt("ayah")) ?: return@mapNotNull null
                        AskAyah(v, o.optString("point"), runCatching { tafsirFor(v.surah, v.ayah) }.getOrNull())
                    }.distinctBy { it.verse.globalNumber }
                    AskState.Ready(question, r.json.optString("answer"), ayat, r.json.optString("note"))
                }
            }
        }
    }

    fun clearAsk() { askJob?.cancel(); _ask.value = AskState.Idle }

    // =====================================================================
    // SURAH JOURNEY (story, causes of revelation, places, people, themes)
    // =====================================================================

    sealed interface JourneyState {
        data object Loading : JourneyState
        data object NoKey : JourneyState
        data class Ready(val journey: com.example.domain.SurahJourney) : JourneyState
        data class Error(val message: String) : JourneyState
    }

    private fun journeyFile(surah: Int) = java.io.File(java.io.File(app.filesDir, "journeys"), "$surah.json")

    suspend fun loadJourney(surah: Int, refresh: Boolean = false): JourneyState {
        val file = journeyFile(surah)
        if (!refresh && file.exists()) {
            runCatching { com.example.domain.SurahJourney.parse(surah, org.json.JSONObject(file.readText())) }.getOrNull()?.let { return JourneyState.Ready(it) }
        }
        val meta = surahMeta(surah)
        val places = com.example.domain.QuranPlaces.all.joinToString("، ") { it.name }
        val prompt = """
            اصنع "رحلة تفاعلية" مع سورة ${meta.nameArabic} (رقم $surah، ${meta.revelationType}، ${meta.ayahCount} آية) لقارئ عربي.
            أعد JSON فقط بهذه المفاتيح:
            "nameMeaning": سبب التسمية في جملة،
            "overview": مقدمة مشوقة عن السورة وجوها العام (٣-٤ جمل)،
            "context": ظروف النزول والمرحلة في السيرة (جملتان)،
            "asbab": مصفوفة [{"ayat":"مثل 1-5","story":"سبب النزول باختصار","source":"المصدر مثل: صحيح البخاري أو أسباب النزول للواحدي"}] — الصحيح أو المشهور فقط، ومصفوفة فارغة إن لم يثبت شيء،
            "themes": مصفوفة محاور السورة مرتبة [{"title":"عنوان قصير","from":رقم أول آية,"to":رقم آخر آية,"summary":"جملة"}] تغطي السورة كلها بلا تداخل،
            "places": مصفوفة [{"name":"اسم المكان","note":"ما ورد فيه"}] — اختر الاسم حرفياً من هذه القائمة متى أمكن: $places،
            "people": مصفوفة الشخصيات والأقوام [{"name":"","role":"دوره في السورة","ayat":"أرقام الآيات"}]،
            "lessons": مصفوفة ٣-٥ دروس عملية قصيرة،
            "virtues": مصفوفة [{"text":"فضل السورة","source":"المصدر ودرجة الحديث"}] — الثابت فقط.
            كن دقيقاً ولا تخترع روايات.
        """.trimIndent()
        return when (val r = com.example.data.ai.AiTasks.runJson(app, prompt, timeoutMs = 120_000L)) {
            com.example.data.ai.AiTasks.Outcome.NoKey -> JourneyState.NoKey
            is com.example.data.ai.AiTasks.Outcome.Failed -> JourneyState.Error(r.message)
            is com.example.data.ai.AiTasks.Outcome.Ok -> {
                file.parentFile?.mkdirs()
                runCatching { file.writeText(r.json.toString()) }
                JourneyState.Ready(com.example.domain.SurahJourney.parse(surah, r.json))
            }
        }
    }

    // =====================================================================
    // CAMERA MUSHAF (point the camera at a printed mushaf)
    // =====================================================================

    data class CameraHit(val verses: List<QuranVerse>, val page: Int?, val tafsir: Map<Int, String?>)

    sealed interface CameraState {
        data object Idle : CameraState
        data object Reading : CameraState
        data object NoKey : CameraState
        data class Found(val hit: CameraHit) : CameraState
        data class Error(val message: String) : CameraState
    }

    private val _camera = MutableStateFlow<CameraState>(CameraState.Idle)
    val camera: StateFlow<CameraState> = _camera.asStateFlow()

    fun resetCamera() { _camera.value = CameraState.Idle }

    fun recognizeMushafPhoto(jpegBase64: String) {
        if (_camera.value is CameraState.Reading) return
        _camera.value = CameraState.Reading
        viewModelScope.launch {
            store.ensureLoaded()
            val prompt = """
                هذه صورة لصفحة أو جزء من مصحف ورقي. حدّد الآيات الظاهرة بوضوح.
                أعد JSON فقط: {"surah":رقم السورة,"from":رقم أول آية ظاهرة,"to":رقم آخر آية ظاهرة,"page":رقم الصفحة إن ظهر أو 0,
                "snippets":["٣ إلى ٥ مقاطع كل منها ٤-٦ كلمات متتالية منقولة حرفياً من آيات مختلفة في الصورة"]}
                إن لم تكن صورة مصحف فأعد {"surah":0}.
            """.trimIndent()
            _camera.value = when (val r = com.example.data.ai.AiTasks.runJson(app, prompt, timeoutMs = 60_000L, imageJpegBase64 = jpegBase64)) {
                com.example.data.ai.AiTasks.Outcome.NoKey -> CameraState.NoKey
                is com.example.data.ai.AiTasks.Outcome.Failed -> CameraState.Error(r.message)
                is com.example.data.ai.AiTasks.Outcome.Ok -> {
                    val j = r.json
                    // Trust the words we can find in the bundled text over the model's numbers.
                    val snippetHits = j.optJSONArray("snippets")?.let { arr ->
                        (0 until arr.length()).mapNotNull { i -> store.search(arr.optString(i), limit = 2).singleOrNull() }
                    }.orEmpty()
                    val verses: List<QuranVerse> = when {
                        snippetHits.isNotEmpty() -> {
                            val lo = snippetHits.minBy { it.globalNumber }.globalNumber
                            val hi = snippetHits.maxBy { it.globalNumber }.globalNumber
                            if (hi - lo <= 40) (lo..hi).mapNotNull { store.verseByGlobal(it) } else snippetHits.sortedBy { it.globalNumber }
                        }
                        j.optInt("surah") in 1..114 -> {
                            val s = j.optInt("surah"); val from = j.optInt("from", 1); val to = j.optInt("to", from)
                            store.surah(s).filter { it.ayah in minOf(from, to)..maxOf(from, to) }.take(40)
                        }
                        j.optInt("page") in 1..604 -> store.page(j.optInt("page"))
                        else -> emptyList()
                    }
                    if (verses.isEmpty()) CameraState.Error("لم أتعرف على آيات في الصورة. قرّب الكاميرا ووضّح الإضاءة وحاول مرة أخرى")
                    else CameraState.Found(CameraHit(verses, verses.first().page, verses.associate { it.globalNumber to runCatching { tafsirFor(it.surah, it.ayah) }.getOrNull() }))
                }
            }
        }
    }

    fun playVerses(verses: List<QuranVerse>) {
        if (verses.isEmpty()) return
        val s = prefs.current
        player.play(audioFor(verses), 0, s.ayahRepeatCount, s.playbackSpeed, false)
    }

    // =====================================================================
    // TOPIC MAP
    // =====================================================================

    sealed interface TopicState {
        data object Idle : TopicState
        data class Loading(val topic: String) : TopicState
        data class Ready(val graph: com.example.domain.TopicGraph, val fromAi: Boolean) : TopicState
        data class Error(val message: String) : TopicState
    }

    private val _topic = MutableStateFlow<TopicState>(TopicState.Idle)
    val topic: StateFlow<TopicState> = _topic.asStateFlow()
    private var topicJob: Job? = null

    fun loadTopic(topic: String) {
        topicJob?.cancel()
        topicJob = viewModelScope.launch {
            _topic.value = TopicState.Loading(topic)
            store.ensureLoaded()
            val prompt = """
                ابنِ خريطة موضوعية قرآنية لموضوع "$topic".
                أعد JSON فقط: {"branches":[{"title":"فرع فرعي قصير","ayat":[{"surah":رقم,"ayah":رقم}]}],"related":["موضوعات قرآنية قريبة (٤ كلمات أو أقل لكل واحد)"]}
                ٥ إلى ٧ فروع، ولكل فرع ٢ إلى ٤ آيات دقيقة الأرقام.
            """.trimIndent()
            val ai = com.example.data.ai.AiTasks.runJson(app, prompt, timeoutMs = 60_000L)
            val graph = (ai as? com.example.data.ai.AiTasks.Outcome.Ok)?.json?.let { j ->
                val arr = j.optJSONArray("branches")
                val branches = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                    val b = arr!!.optJSONObject(i) ?: return@mapNotNull null
                    val a = b.optJSONArray("ayat")
                    val verses = (0 until (a?.length() ?: 0)).mapNotNull { k -> a!!.optJSONObject(k)?.let { store.verse(it.optInt("surah"), it.optInt("ayah")) } }
                    if (verses.isEmpty()) null else com.example.domain.TopicBranch(b.optString("title"), verses)
                }
                val rel = j.optJSONArray("related")
                if (branches.isEmpty()) null else com.example.domain.TopicGraph(topic, branches, (0 until (rel?.length() ?: 0)).map { rel!!.optString(it) }.filter { it.isNotBlank() })
            }
            _topic.value = if (graph != null) TopicState.Ready(graph, true) else {
                val offline = com.example.domain.QuranTopics.offlineGraph(topic) { q -> store.search(q, limit = 4) }
                if (offline.branches.isEmpty()) TopicState.Error("لم أجد آيات لهذا الموضوع. أضف مفتاح Gemini لخريطة أذكى")
                else TopicState.Ready(offline, false)
            }
        }
    }

    // =====================================================================
    // MORNING AUDIO BRIEFING
    // =====================================================================

    private val _briefing = MutableStateFlow(false)
    val briefingPlaying: StateFlow<Boolean> = _briefing.asStateFlow()

    fun stopMorningBriefing() {
        _briefing.value = false
        speaker.stop()
    }

    fun playMorningBriefing() {
        if (_briefing.value) return
        _briefing.value = true
        viewModelScope.launch {
            store.ensureLoaded()
            val day = _prayerDay.value
            val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            val greet = if (hour < 12) "صباح الخير والنور" else "مساء الخير"
            val intro = buildString {
                append("$greet. ")
                day?.let { append("اليوم ${it.hijri.day} ${it.hijri.monthNameArabic}. ") }
                append(nextPrayerSentence()).append(". ")
                append("آية اليوم، نستمع إليها بصوت الشيخ.")
            }
            val ayahNo = com.example.widget.NoorWidgets.ayahOfTheDayNumber(store)
            val ayah = store.verseByGlobal(ayahNo)
            val today = com.example.data.khatmah.epochDayOf(System.currentTimeMillis())
            val wird = khatmahStore.all.value.filter { !it.isFinished }.joinToString("، ") { k ->
                "${k.title}: ${k.todayTarget(today)} صفحات من صفحة ${k.nextPage}"
            }
            val zekr = QuranStaticCatalog.adhkarCatalog.filter { it.category == "أذكار الصباح" }.randomOrNull()
            val outro = buildString {
                if (ayah != null) {
                    arabicTafsirFor(ayah.surah, ayah.ayah)?.let { append("ومعناها باختصار: ${it.take(400)}. ") }
                }
                if (zekr != null) append("ذكر اليوم: ${zekr.arabicText.take(300)}. ")
                append(if (wird.isNotBlank()) "وردك اليوم: $wird. " else "اجعل لك ورداً ولو صفحة واحدة. ")
                append("بارك الله في يومك.")
            }
            speakAwait(intro)
            if (!_briefing.value) return@launch
            if (ayah != null) {
                val s = prefs.current
                player.play(audioFor(listOf(ayah)), 0, 1, s.playbackSpeed, false)
                delay(1500)
                // Wait for the recitation to finish (max 3 minutes).
                var waited = 0
                while (_briefing.value && (isPlaying.value || nowPlaying.value != null) && waited < 180) { delay(1000); waited++ }
            }
            if (!_briefing.value) return@launch
            speakAwait(outro)
            _briefing.value = false
        }
    }

    private suspend fun speakAwait(text: String) = kotlinx.coroutines.suspendCancellableCoroutine<Unit> { cont ->
        speaker.speak(text) { if (cont.isActive) cont.resumeWith(Result.success(Unit)) }
    }

    // =====================================================================
    // WORD MEANINGS + SEARCH BY MEANING (AI, with the user's own key)
    // =====================================================================

    data class WordMeaning(val word: String, val meaning: String)

    sealed interface MeaningsState {
        data object Idle : MeaningsState
        data object Loading : MeaningsState
        data object NoKey : MeaningsState
        data class Ready(val words: List<WordMeaning>) : MeaningsState
        data class Error(val message: String) : MeaningsState
    }

    private val meaningsPrefs by lazy { app.getSharedPreferences("noor_word_meanings", android.content.Context.MODE_PRIVATE) }

    fun cachedWordMeanings(surah: Int, ayah: Int): List<WordMeaning>? =
        meaningsPrefs.getString("$surah:$ayah", null)?.let { parseMeanings(org.json.JSONObject(it)) }?.takeIf { it.isNotEmpty() }

    private fun parseMeanings(json: org.json.JSONObject): List<WordMeaning> {
        val arr = json.optJSONArray("words") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val w = o.optString("word").trim()
            val m = o.optString("meaning").trim()
            if (w.isBlank() || m.isBlank()) null else WordMeaning(w, m)
        }
    }

    suspend fun loadWordMeanings(surah: Int, ayah: Int, text: String): MeaningsState {
        cachedWordMeanings(surah, ayah)?.let { return MeaningsState.Ready(it) }
        val surahName = QuranStaticCatalog.allSurahs.firstOrNull { it.number == surah }?.nameArabic.orEmpty()
        val prompt = """
            اشرح معاني كلمات هذه الآية كلمةً كلمة بالعربية الميسرة (معنى لغوي مختصر في سياق الآية، لا يزيد عن ١٥ كلمة):
            سورة $surahName - الآية $ayah: ﴿$text﴾
            أعد JSON بهذا الشكل فقط: {"words":[{"word":"الكلمة كما في الآية","meaning":"معناها"}]}
            رتّب الكلمات بنفس ترتيبها في الآية، ويمكنك دمج الحروف المتصلة (مثل: و، ف، ب) مع كلمتها.
        """.trimIndent()
        return when (val r = com.example.data.ai.AiTasks.runJson(app, prompt)) {
            com.example.data.ai.AiTasks.Outcome.NoKey -> MeaningsState.NoKey
            is com.example.data.ai.AiTasks.Outcome.Failed -> MeaningsState.Error(r.message)
            is com.example.data.ai.AiTasks.Outcome.Ok -> {
                val list = parseMeanings(r.json)
                if (list.isEmpty()) {
                    MeaningsState.Error("لم يرجع المساعد معاني صالحة، حاول مرة أخرى")
                } else {
                    meaningsPrefs.edit().putString("$surah:$ayah", r.json.toString()).apply()
                    MeaningsState.Ready(list)
                }
            }
        }
    }

    data class MeaningHit(val verse: QuranVerse, val why: String)

    sealed interface SemanticState {
        data object Idle : SemanticState
        data object Loading : SemanticState
        data object NoKey : SemanticState
        data class Ready(val hits: List<MeaningHit>) : SemanticState
        data class Error(val message: String) : SemanticState
    }

    private val _semantic = MutableStateFlow<SemanticState>(SemanticState.Idle)
    val semantic: StateFlow<SemanticState> = _semantic.asStateFlow()
    private var semanticJob: Job? = null

    fun searchByMeaning(query: String) {
        semanticJob?.cancel()
        if (query.isBlank()) { _semantic.value = SemanticState.Idle; return }
        semanticJob = viewModelScope.launch {
            _semantic.value = SemanticState.Loading
            store.ensureLoaded()
            val prompt = """
                المستخدم يبحث في القرآن الكريم عن معنى أو موضوع (وليس كلمة حرفية): "$query"
                اختر أنسب الآيات (من ٥ إلى ١٢ آية) التي تتحدث عن هذا المعنى، مرتبة من الأقرب للأبعد.
                أعد JSON فقط: {"results":[{"surah":رقم السورة,"ayah":رقم الآية,"why":"سبب مختصر في جملة"}]}
                تأكد تماماً من صحة رقم السورة ورقم الآية.
            """.trimIndent()
            _semantic.value = when (val r = com.example.data.ai.AiTasks.runJson(app, prompt)) {
                com.example.data.ai.AiTasks.Outcome.NoKey -> SemanticState.NoKey
                is com.example.data.ai.AiTasks.Outcome.Failed -> SemanticState.Error(r.message)
                is com.example.data.ai.AiTasks.Outcome.Ok -> {
                    val arr = r.json.optJSONArray("results")
                    val hits = (0 until (arr?.length() ?: 0)).mapNotNull { i ->
                        val o = arr!!.optJSONObject(i) ?: return@mapNotNull null
                        val v = store.verse(o.optInt("surah"), o.optInt("ayah")) ?: return@mapNotNull null
                        MeaningHit(v, o.optString("why"))
                    }.distinctBy { it.verse.globalNumber }
                    if (hits.isEmpty()) SemanticState.Error("لم أجد آيات مناسبة، جرّب صياغة أخرى") else SemanticState.Ready(hits)
                }
            }
        }
    }

    fun clearMeaningSearch() {
        semanticJob?.cancel()
        _semantic.value = SemanticState.Idle
    }

    /** Ayat that resemble the given one (excluding itself), computed on the device. */
    suspend fun similarAyat(surah: Int, ayah: Int): List<QuranVerse> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
        store.ensureLoaded()
        val target = store.verse(surah, ayah) ?: return@withContext emptyList()
        val all = (1..store.totalVerses).mapNotNull { store.verseByGlobal(it) }
        ArabicText.similarAyat(target.text, all.map { it.text })
            .map { all[it.first] }
            .filterNot { it.surah == surah && it.ayah == ayah }
            .take(10)
    }

    // =====================================================================
    // FOLLOW-ALONG RECITATION (the mushaf follows your voice)
    // =====================================================================

    data class FollowState(
        val active: Boolean = false,
        val surah: Int = 1,
        val ayah: Int = 1,
        val words: List<String> = emptyList(),
        /** 0 = not yet, 1 = recited, 2 = skipped. */
        val status: List<Int> = emptyList(),
        val completedAyat: Int = 0,
        val skippedWords: Int = 0
    )

    private val _follow = MutableStateFlow(FollowState())
    val follow: StateFlow<FollowState> = _follow.asStateFlow()
    private var followConsumed = 0

    private fun followLoad(surah: Int, ayah: Int, base: FollowState): FollowState {
        val v = store.verse(surah, ayah) ?: return base.copy(active = false)
        val words = ArabicText.words(v.text)
        return base.copy(surah = surah, ayah = ayah, words = words, status = List(words.size) { 0 })
    }

    fun startFollowAlong(surah: Int, ayah: Int) {
        player.pause()
        stopLiveVoiceRecitation()
        _follow.value = followLoad(surah, ayah, FollowState(active = true))
        followListen()
    }

    fun stopFollowAlong() {
        _follow.value = _follow.value.copy(active = false)
        speech.stop()
        _micLevel.value = 0f
    }

    private fun followListen() {
        if (!_follow.value.active) return
        followConsumed = 0
        speech.start(
            onPartial = { followProcess(it) },
            onFinal = { text ->
                followProcess(text)
                followConsumed = 0
                if (_follow.value.active) viewModelScope.launch { delay(150); followListen() }
            },
            onError = { err ->
                _statusBannerMessage.value = err
                stopFollowAlong()
            },
            onLevel = { _micLevel.value = it },
            onErrorCode = { code ->
                val silent = code == android.speech.SpeechRecognizer.ERROR_NO_MATCH ||
                    code == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    code == android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                if (silent && _follow.value.active) viewModelScope.launch { delay(250); followListen() }
                silent
            }
        )
    }

    private fun followProcess(text: String) {
        val heard = ArabicText.words(text)
        if (heard.size <= followConsumed) return
        val fresh = heard.drop(followConsumed)
        followConsumed = heard.size
        var st = _follow.value
        for (h in fresh) {
            if (!st.active) break
            val pointer = st.status.indexOfFirst { it == 0 }.let { if (it < 0) st.words.size else it }
            val window = (pointer until minOf(st.words.size, pointer + 4))
            val hit = window.firstOrNull { ArabicText.sameWord(st.words[it], h) } ?: continue
            val newStatus = st.status.toMutableList()
            var skipped = 0
            for (k in pointer until hit) { newStatus[k] = 2; skipped++ }
            newStatus[hit] = 1
            st = st.copy(status = newStatus, skippedWords = st.skippedWords + skipped)
            if (newStatus.none { it == 0 }) {
                // Ayah finished: move on, keep the mushaf in sync and count it.
                val v = store.verse(st.surah, st.ayah)
                v?.let { readingStats.recordPage(it.page) }
                val next = store.verseByGlobal((v?.globalNumber ?: 0) + 1)
                if (next == null) {
                    st = st.copy(active = false, completedAyat = st.completedAyat + 1)
                    speech.stop()
                    _statusBannerMessage.value = "ما شاء الله! أتممت التلاوة حتى آخر المصحف"
                } else {
                    st = followLoad(next.surah, next.ayah, st.copy(completedAyat = st.completedAyat + 1))
                    openAyah(next.surah, next.ayah)
                }
            }
        }
        _follow.value = st
    }

    fun clearBannerMessage() {
        _statusBannerMessage.value = null
    }

    fun showMessage(message: String) {
        _statusBannerMessage.value = message
    }

    override fun onCleared() {
        super.onCleared()
        speech.stop()
        voiceSpeech.stop()
        live.end()
        if (_khushu.value) com.example.util.KhushuMode.apply(app, false)
    }

    // Last on purpose. When the app was opened again while a recitation was playing, this ran before the
    // fields further down were made, and the app closed.
    init { begin() }
}
