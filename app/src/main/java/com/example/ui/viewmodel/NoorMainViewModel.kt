package com.example.ui.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.LocalAdhkarLogEntity
import com.example.data.local.LocalBookmarkEntity
import com.example.data.local.LocalKhatmahEntity
import com.example.data.local.LocalRecitationEntity
import com.example.data.local.NoorLocalDao
import com.example.data.local.QuranStaticCatalog
import com.example.data.model.AdhkarLog
import com.example.data.model.AyahItem
import com.example.data.model.QuranBookmark
import com.example.data.model.RecitationSession
import com.example.data.model.ReciterInfo
import com.example.data.model.SurahMeta
import com.example.data.remote.QuranAndPrayerService
import com.example.data.repository.NoorFirestoreRepository
import com.example.util.LocationAndQiblaManager
import com.example.util.PrayerNotificationHelper
import com.example.util.QuranAudioAndSpeechManager
import com.example.util.UserGeoLocation
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

enum class MushafDisplayMode {
    AYAH_BY_AYAH,
    PAGE_VIEW
}

enum class TafsirSource {
    MUYASSAR,
    JALALAYN
}

class NoorMainViewModel(
    private val firestoreRepo: NoorFirestoreRepository,
    val quranService: QuranAndPrayerService,
    val audioSpeechManager: QuranAudioAndSpeechManager,
    val locationManager: LocationAndQiblaManager,
    private val localDao: NoorLocalDao?,
    private val appContext: Context
) : ViewModel() {

    // --- MUSHAF & TAFSIR STATE ---
    private val _selectedSurah = MutableStateFlow(QuranStaticCatalog.allSurahs.first())
    val selectedSurah: StateFlow<SurahMeta> = _selectedSurah.asStateFlow()

    private val _ayahs = MutableStateFlow<List<AyahItem>>(QuranStaticCatalog.getOfflineFallbackAyahs(1))
    val ayahs: StateFlow<List<AyahItem>> = _ayahs.asStateFlow()

    private val _isLoadingSurah = MutableStateFlow(false)
    val isLoadingSurah: StateFlow<Boolean> = _isLoadingSurah.asStateFlow()

    private val _mushafDisplayMode = MutableStateFlow(MushafDisplayMode.AYAH_BY_AYAH)
    val mushafDisplayMode: StateFlow<MushafDisplayMode> = _mushafDisplayMode.asStateFlow()

    private val _selectedTafsirSource = MutableStateFlow(TafsirSource.MUYASSAR)
    val selectedTafsirSource: StateFlow<TafsirSource> = _selectedTafsirSource.asStateFlow()

    private val _currentPageIndex = MutableStateFlow(0)
    val currentPageIndex: StateFlow<Int> = _currentPageIndex.asStateFlow()

    // --- MUSHAF FONT SIZE SLIDER STATE ---
    private val _mushafFontSize = MutableStateFlow(27f) // Default 27.sp
    val mushafFontSize: StateFlow<Float> = _mushafFontSize.asStateFlow()

    fun setMushafFontSize(size: Float) {
        _mushafFontSize.value = size.coerceIn(18f, 44f)
    }

    private val _selectedReciter = MutableStateFlow(QuranStaticCatalog.reciters.first())
    val selectedReciter: StateFlow<ReciterInfo> = _selectedReciter.asStateFlow()

    private val _playingAyahNumber = MutableStateFlow<Int?>(null)
    val playingAyahNumber: StateFlow<Int?> = _playingAyahNumber.asStateFlow()

    private val _isPlayingFullSurah = MutableStateFlow(false)
    val isPlayingFullSurah: StateFlow<Boolean> = _isPlayingFullSurah.asStateFlow()

    private val _downloadedSurahs = MutableStateFlow<List<Int>>(emptyList())
    val downloadedSurahs: StateFlow<List<Int>> = _downloadedSurahs.asStateFlow()

    private val _downloadProgressMap = MutableStateFlow<Map<String, Int>>(emptyMap())
    val downloadProgressMap: StateFlow<Map<String, Int>> = _downloadProgressMap.asStateFlow()

    // --- LIVE TARTEEL VOICE & MEMORIZATION STATE ---
    private val _hideWordsForMemorization = MutableStateFlow(false)
    val hideWordsForMemorization: StateFlow<Boolean> = _hideWordsForMemorization.asStateFlow()

    private val _isListeningMic = MutableStateFlow(false)
    val isListeningMic: StateFlow<Boolean> = _isListeningMic.asStateFlow()

    private val _speechRecognitionText = MutableStateFlow("")
    val speechRecognitionText: StateFlow<String> = _speechRecognitionText.asStateFlow()

    private val _lastRecitationAccuracy = MutableStateFlow<Int?>(null)
    val lastRecitationAccuracy: StateFlow<Int?> = _lastRecitationAccuracy.asStateFlow()

    private val _statusBannerMessage = MutableStateFlow<String?>(null)
    val statusBannerMessage: StateFlow<String?> = _statusBannerMessage.asStateFlow()

    // --- GPS LOCATION, QIBLA COMPASS & PRAYER STATE ---
    private val _userGeoLocation = MutableStateFlow(locationManager.getSavedLocation())
    val userGeoLocation: StateFlow<UserGeoLocation?> = _userGeoLocation.asStateFlow()

    private val _hasRequestedLocationBefore = MutableStateFlow(locationManager.hasRequestedLocationBefore())
    val hasRequestedLocationBefore: StateFlow<Boolean> = _hasRequestedLocationBefore.asStateFlow()

    private val _compassHeading = MutableStateFlow(0f)
    val compassHeading: StateFlow<Float> = _compassHeading.asStateFlow()

    private val _prayerTimings = MutableStateFlow(QuranStaticCatalog.defaultPrayerTimings)
    val prayerTimings: StateFlow<PrayerTimings> = _prayerTimings.asStateFlow()

    private val _currentActivePrayer = MutableStateFlow<String?>(null)
    val currentActivePrayer: StateFlow<String?> = _currentActivePrayer.asStateFlow()

    // --- FIRESTORE SYNC & OFFLINE ROOM LISTS ---
    val bookmarks: StateFlow<FirestoreListState<QuranBookmark>> =
        if (localDao != null) {
            localDao.observeBookmarks()
                .map { list -> FirestoreListState.Success(list.map { it.toDomain() }) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FirestoreListState.Success(emptyList()))
        } else {
            firestoreRepo.observeBookmarks()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FirestoreListState.Loading)
        }

    val khatmahPlans: StateFlow<FirestoreListState<KhatmahPlan>> =
        if (localDao != null) {
            localDao.observeKhatmahPlans()
                .map { list -> FirestoreListState.Success(list.map { it.toDomain() }) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FirestoreListState.Success(emptyList()))
        } else {
            firestoreRepo.observeKhatmahPlans()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FirestoreListState.Loading)
        }

    val recitationSessions: StateFlow<FirestoreListState<RecitationSession>> =
        if (localDao != null) {
            localDao.observeRecitationSessions()
                .map { list -> FirestoreListState.Success(list.map { it.toDomain() }) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FirestoreListState.Success(emptyList()))
        } else {
            firestoreRepo.observeRecitationSessions()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FirestoreListState.Loading)
        }

    val adhkarLogs: StateFlow<FirestoreListState<AdhkarLog>> =
        if (localDao != null) {
            localDao.observeAdhkarLogs()
                .map { list -> FirestoreListState.Success(list.map { it.toDomain() }) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FirestoreListState.Success(emptyList()))
        } else {
            firestoreRepo.observeAdhkarLogs()
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FirestoreListState.Loading)
        }

    // --- SHADOWING / RECITATION TRAINING STATE ---
    private val _shadowingModeEnabled = MutableStateFlow(false)
    val shadowingModeEnabled: StateFlow<Boolean> = _shadowingModeEnabled.asStateFlow()

    private val _awaitingUserShadowRepeat = MutableStateFlow(false)
    val awaitingUserShadowRepeat: StateFlow<Boolean> = _awaitingUserShadowRepeat.asStateFlow()

    init {
        refreshDownloadedSurahs()
        refreshPrayerTimesAndQibla()
        viewModelScope.launch {
            locationManager.observeCompassHeadingDegrees().collect { deg ->
                _compassHeading.value = deg
            }
        }
    }

    fun refreshDownloadedSurahs() {
        viewModelScope.launch {
            _downloadedSurahs.value = quranService.getDownloadedSurahs()
        }
    }

    fun selectSurah(surah: SurahMeta) {
        stopAudioPlayback()
        _selectedSurah.value = surah
        _currentPageIndex.value = 0
        _ayahs.value = QuranStaticCatalog.getOfflineFallbackAyahs(surah.number)
        viewModelScope.launch {
            _isLoadingSurah.value = true
            try {
                val fetched = quranService.fetchSurahWithTafsir(surah.number)
                if (fetched.isNotEmpty()) {
                    _ayahs.value = fetched
                }
            } finally {
                _isLoadingSurah.value = false
            }
        }
    }

    fun setMushafDisplayMode(mode: MushafDisplayMode) {
        _mushafDisplayMode.value = mode
    }

    fun setTafsirSource(source: TafsirSource) {
        _selectedTafsirSource.value = source
    }

    fun setCurrentPageIndex(index: Int) {
        _currentPageIndex.value = index.coerceAtLeast(0)
    }

    fun selectReciter(reciter: ReciterInfo) {
        stopAudioPlayback()
        _selectedReciter.value = reciter
        _statusBannerMessage.value = "تم اختيار القارئ الشيخ ${reciter.nameArabic}"
    }

    fun toggleShadowingMode() {
        _shadowingModeEnabled.value = !_shadowingModeEnabled.value
        _awaitingUserShadowRepeat.value = false
        val stateText = if (_shadowingModeEnabled.value) "مفعل (تكرار التلاوة)" else "متوقف"
        _statusBannerMessage.value = "وضع الترديد والتتبع: $stateText"
    }

    fun toggleHideWordsForMemorization() {
        _hideWordsForMemorization.value = !_hideWordsForMemorization.value
    }

    fun clearBannerMessage() {
        _statusBannerMessage.value = null
    }

    fun playAyah(ayahNumber: Int) {
        stopAudioPlayback()
        _playingAyahNumber.value = ayahNumber
        _isPlayingFullSurah.value = false
        val reciter = _selectedReciter.value
        audioSpeechManager.playAyahAudio(
            reciterIdentifier = reciter.identifier,
            ayahNumber = ayahNumber,
            onCompletion = {
                _playingAyahNumber.value = null
                if (_shadowingModeEnabled.value) {
                    _awaitingUserShadowRepeat.value = true
                }
            },
            onError = { err ->
                _playingAyahNumber.value = null
                _statusBannerMessage.value = err
            }
        )
    }

    fun completeShadowRepeatAndAdvance() {
        val currentNum = _playingAyahNumber.value ?: return
        _awaitingUserShadowRepeat.value = false
        val list = _ayahs.value
        val nextIndex = list.indexOfFirst { it.number == currentNum } + 1
        if (nextIndex < list.size) {
            playAyah(list[nextIndex].number)
        } else {
            _statusBannerMessage.value = "أتممت سورة ${selectedSurah.value.nameArabic} في وضع الترديد بنجاح!"
        }
    }

    fun toggleFullSurahAudio() {
        if (_isPlayingFullSurah.value) {
            stopAudioPlayback()
        } else {
            val surah = _selectedSurah.value
            val reciter = _selectedReciter.value
            _isPlayingFullSurah.value = true
            _playingAyahNumber.value = null
            audioSpeechManager.playSurahAudio(
                context = appContext,
                quranService = quranService,
                reciterIdentifier = reciter.identifier,
                surahNumber = surah.number,
                surahEnglishName = surah.englishName,
                onDownloadProgress = { p ->
                    _downloadProgressMap.value = _downloadProgressMap.value + (surah.number.toString() to p)
                },
                onCompletion = {
                    _isPlayingFullSurah.value = false
                    _playingAyahNumber.value = null
                },
                onError = { err ->
                    _isPlayingFullSurah.value = false
                    _playingAyahNumber.value = null
                    _statusBannerMessage.value = err
                }
            )
        }
    }

    fun stopAudioPlayback() {
        audioSpeechManager.stopAudio()
        _playingAyahNumber.value = null
        _isPlayingFullSurah.value = false
        _awaitingUserShadowRepeat.value = false
    }

    fun startListeningForRecitation(expectedAyahText: String) {
        _isListeningMic.value = true
        _speechRecognitionText.value = ""
        audioSpeechManager.startArabicSpeechRecognition(
            context = appContext,
            onResult = { spokenText ->
                _speechRecognitionText.value = spokenText
                val acc = QuranAudioAndSpeechManager.calculateRecitationAccuracy(expectedAyahText, spokenText)
                _lastRecitationAccuracy.value = acc
                _isListeningMic.value = false
                saveRecitationSessionRecord(expectedAyahText, spokenText, acc)
            },
            onError = { err ->
                _isListeningMic.value = false
                _statusBannerMessage.value = err
            }
        )
    }

    private fun saveRecitationSessionRecord(expected: String, spoken: String, accuracy: Int) {
        viewModelScope.launch {
            val session = RecitationSession(
                id = java.util.UUID.randomUUID().toString(),
                surahNumber = selectedSurah.value.number,
                surahName = selectedSurah.value.nameArabic,
                accuracyPercentage = accuracy,
                spokenText = spoken,
                timestamp = System.currentTimeMillis()
            )
            if (localDao != null) {
                localDao.insertRecitation(LocalRecitationEntity.fromDomain(session))
            } else {
                firestoreRepo.saveRecitationSession(session)
            }
        }
    }

    fun stopListeningForRecitation() {
        audioSpeechManager.stopSpeechRecognition()
        _isListeningMic.value = false
    }

    fun saveAyahBookmark(ayah: AyahItem, note: String) {
        viewModelScope.launch {
            val bookmark = QuranBookmark(
                id = "bm_${selectedSurah.value.number}_${ayah.numberInSurah}",
                surahNumber = selectedSurah.value.number,
                surahName = selectedSurah.value.nameArabic,
                ayahNumberInSurah = ayah.numberInSurah,
                ayahText = ayah.textUthmani,
                note = note,
                timestamp = System.currentTimeMillis()
            )
            if (localDao != null) {
                localDao.insertBookmark(LocalBookmarkEntity.fromDomain(bookmark))
            } else {
                firestoreRepo.saveBookmark(bookmark)
            }
            _statusBannerMessage.value = "تم حفظ الآية في الفواصل المرجعية بنجاح"
        }
    }

    fun removeBookmark(bookmarkId: String) {
        viewModelScope.launch {
            if (localDao != null) {
                localDao.deleteBookmark(bookmarkId)
            } else {
                firestoreRepo.deleteBookmark(bookmarkId)
            }
            _statusBannerMessage.value = "تم حذف الفاصلة المرجعية"
        }
    }

    fun saveKhatmahPlan(plan: KhatmahPlan) {
        viewModelScope.launch {
            if (localDao != null) {
                localDao.insertKhatmah(LocalKhatmahEntity.fromDomain(plan))
            } else {
                firestoreRepo.saveKhatmahPlan(plan)
            }
            _statusBannerMessage.value = "تم حفظ خطة الختمة بنجاح"
        }
    }

    fun logAdhkarCompletion(zekrId: String, category: String) {
        viewModelScope.launch {
            val log = AdhkarLog(
                id = java.util.UUID.randomUUID().toString(),
                zekrId = zekrId,
                category = category,
                timestamp = System.currentTimeMillis()
            )
            if (localDao != null) {
                localDao.insertAdhkarLog(LocalAdhkarLogEntity.fromDomain(log))
            } else {
                firestoreRepo.saveAdhkarLog(log)
            }
        }
    }

    fun markLocationPromptShown() {
        locationManager.markLocationRequested()
        _hasRequestedLocationBefore.value = true
    }

    fun updateDeviceLocationFromGps(context: Context) {
        markLocationPromptShown()
        viewModelScope.launch {
            val loc = locationManager.buildGeoLocation(context)
            if (loc != null) {
                _userGeoLocation.value = loc
                refreshPrayerTimesAndQibla()
                _statusBannerMessage.value = "تم تحديث موقعك الجغرافي واتجاه القبلة بنجاح"
            } else {
                _statusBannerMessage.value = "تعذر الحصول على الموقع الحالي، يجدر التحقق من صلاحيات الموقع GPS"
            }
        }
    }

    private fun refreshPrayerTimesAndQibla() {
        val loc = _userGeoLocation.value
        val timings = quranService.getPrayerTimingsForLocation(loc?.latitude ?: 24.7136, loc?.longitude ?: 46.6753)
        _prayerTimings.value = timings
        _currentActivePrayer.value = QuranAndPrayerService.getCurrentActivePrayerName(timings)
    }

    override fun onCleared() {
        super.onCleared()
        audioSpeechManager.releaseAll()
    }
}
