package com.example.ui.deep

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.example.data.hifz.HifzStore
import com.example.data.hifz.ReviewGrade
import com.example.data.local.QuranStaticCatalog
import com.example.data.model.ReciterInfo
import com.example.data.quran.QuranVerse
import com.example.data.remote.RecitationTimings
import com.example.data.remote.VerseTiming
import com.example.deep.AyahMatch
import com.example.deep.AyahRecognizer
import com.example.deep.ConfusionStore
import com.example.deep.DeepSettings
import com.example.deep.DeepSettingsStore
import com.example.deep.Fsrs
import com.example.deep.GalaxyMap
import com.example.deep.Haptics
import com.example.deep.MutashabihatEngine
import com.example.deep.QuranCorpus
import com.example.deep.Sibling
import com.example.deep.SimilarGroup
import com.example.deep.WeakWordStore
import com.example.playback.QuranPlayer
import com.example.speech.SpeechRecitationManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Everything behind the v3.4 screens: mutashabihat, Shazam, smart review, reciter comparison, galaxy. */
class DeepViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application

    val settingsStore = DeepSettingsStore.get(app)
    val settings: StateFlow<DeepSettings> = settingsStore.settings
    val weakWords = WeakWordStore.get(app)
    val confusions = ConfusionStore.get(app)
    private val hifzStore = HifzStore.get(app)
    val hifz = hifzStore.state

    /** Every word of the Quran, prepared when the first page that needs it opens, not each time the app starts. */
    val corpus: StateFlow<QuranCorpus?> = kotlinx.coroutines.flow.flow<QuranCorpus?> { emit(QuranCorpus.get(app)) }
        .stateIn(viewModelScope, kotlinx.coroutines.flow.SharingStarted.Lazily, QuranCorpus.peek())

    fun updateSettings(transform: (DeepSettings) -> DeepSettings) {
        settingsStore.update(transform)
        com.example.deep.LivePrayer.schedule(app)
    }

    fun surahName(n: Int): String = QuranStaticCatalog.allSurahs.firstOrNull { it.number == n }?.nameArabic ?: "سورة $n"

    fun haptic(kind: Haptics.Kind) = Haptics.play(app, kind)

    // ------------------------------------------------------------------ mutashabihat

    suspend fun siblings(surah: Int, ayah: Int): List<Sibling> = withContext(Dispatchers.Default) {
        val corpus = QuranCorpus.get(app)
        val idx = corpus.indexOf(surah, ayah)
        if (idx < 0) emptyList() else MutashabihatEngine.get(app).siblings(idx)
    }

    private val _groups = MutableStateFlow<List<SimilarGroup>?>(null)
    val groups: StateFlow<List<SimilarGroup>?> = _groups.asStateFlow()

    fun loadGroups() {
        if (_groups.value != null) return
        viewModelScope.launch { _groups.value = withContext(Dispatchers.Default) { MutashabihatEngine.get(app).groups() } }
    }

    data class Quiz(
        val target: QuranVerse,
        /** One ayah per offered surah (the right one is among them). */
        val options: List<QuranVerse>,
        val chosen: QuranVerse? = null,
        val siblings: List<Sibling> = emptyList(),
        val score: Int = 0,
        val asked: Int = 0
    ) {
        val correct: Boolean get() = chosen?.globalNumber == target.globalNumber
    }

    private val _quiz = MutableStateFlow<Quiz?>(null)
    val quiz: StateFlow<Quiz?> = _quiz.asStateFlow()

    /**
     * Shows one ayah from a family of look-alikes and asks which surah it is from. Draws first
     * from the pairs the user already confused, then from memorized pages, then the whole Quran.
     */
    fun nextQuiz() {
        viewModelScope.launch {
            val prev = _quiz.value
            val q = withContext(Dispatchers.Default) {
                val corpus = QuranCorpus.get(app)
                val engine = MutashabihatEngine.get(app)
                val confused = confusions.items.value
                val memorized = hifz.value.cards.keys
                val target: QuranVerse = when {
                    confused.isNotEmpty() && Math.random() < 0.5 -> {
                        val c = confused.take(6).random()
                        corpus.verses[(if (Math.random() < 0.5) c.a else c.b) - 1]
                    }
                    else -> {
                        val groups = engine.groups().filter { g -> g.members.map { it.surah }.distinct().size >= 2 }
                        val pool = groups.filter { g -> memorized.isEmpty() || g.members.any { it.page in memorized } }.ifEmpty { groups }
                        pool.take(120).random().members.random()
                    }
                }
                val sibs = engine.siblings(target.globalNumber - 1, 8)
                val others = sibs.map { it.verse }.filter { it.surah != target.surah }.distinctBy { it.surah }.take(3)
                val fillers = generateSequence { corpus.verses.random() }.filter { v -> v.surah != target.surah && others.none { it.surah == v.surah } }
                    .distinctBy { it.surah }.take((3 - others.size).coerceAtLeast(0)).toList()
                Quiz(target, (others + fillers + target).shuffled(), siblings = sibs, score = prev?.score ?: 0, asked = prev?.asked ?: 0)
            }
            _quiz.value = q
        }
    }

    fun answerQuiz(option: QuranVerse) {
        val q = _quiz.value ?: return
        if (q.chosen != null) return
        val right = option.globalNumber == q.target.globalNumber
        if (!right) {
            confusions.add(q.target.globalNumber, option.globalNumber)
            haptic(Haptics.Kind.WRONG)
        } else haptic(Haptics.Kind.FOUND)
        _quiz.value = q.copy(chosen = option, score = q.score + if (right) 1 else 0, asked = q.asked + 1)
    }

    fun endQuiz() { _quiz.value = null }

    // ------------------------------------------------------------------ "Shazam"

    sealed interface Listen {
        data object Idle : Listen
        data class Listening(val heard: String, val level: Float, val follow: Boolean) : Listen
        data class Found(val matches: List<AyahMatch>, val heard: String, val follow: Boolean) : Listen
        data class Failed(val message: String) : Listen
    }

    private val _listen = MutableStateFlow<Listen>(Listen.Idle)
    val listen: StateFlow<Listen> = _listen.asStateFlow()
    private var speech: SpeechRecitationManager? = null
    private var followPosition: Int? = null
    private var heardSoFar = ""
    private var restartJob: Job? = null
    /** Called with the best ayah every time it changes while following (to move the mushaf). */
    var onFollow: ((QuranVerse) -> Unit)? = null

    fun startListening(follow: Boolean) {
        stopListening()
        heardSoFar = ""
        followPosition = null
        QuranPlayer.get(app).pause()
        viewModelScope.launch { AyahRecognizer.get(app) } // warm the index while the mic opens
        listenOnce(follow)
    }

    private fun listenOnce(follow: Boolean) {
        val manager = speech ?: SpeechRecitationManager(app).also { speech = it }
        _listen.value = Listen.Listening(heardSoFar, 0f, follow)
        manager.start(
            onPartial = { text ->
                val all = (heardSoFar + " " + text).trim()
                _listen.value = Listen.Listening(all, (_listen.value as? Listen.Listening)?.level ?: 0f, follow)
                if (all.split(' ').size >= 5) identify(all, follow, final = false)
            },
            onFinal = { text ->
                heardSoFar = (heardSoFar + " " + text).trim().split(' ').takeLast(40).joinToString(" ")
                identify(heardSoFar, follow, final = true)
                if (follow) restartLater(follow)
            },
            onError = { msg ->
                if (follow) restartLater(follow) else if (_listen.value !is Listen.Found) _listen.value = Listen.Failed(msg)
            },
            onLevel = { lvl ->
                (_listen.value as? Listen.Listening)?.let { _listen.value = it.copy(level = lvl) }
            },
            onErrorCode = { code ->
                // In follow mode silence is normal (the imam pauses between ayat): just listen again.
                if (follow && (code == android.speech.SpeechRecognizer.ERROR_NO_MATCH || code == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT)) {
                    restartLater(follow); true
                } else false
            }
        )
    }

    private fun restartLater(follow: Boolean) {
        restartJob?.cancel()
        restartJob = viewModelScope.launch {
            delay(350)
            if (isActive) listenOnce(follow)
        }
    }

    private var identifyJob: Job? = null
    private var lastFollowGlobal = 0

    private fun identify(text: String, follow: Boolean, final: Boolean) {
        identifyJob?.cancel()
        identifyJob = viewModelScope.launch {
            val recognizer = AyahRecognizer.get(app)
            val matches = withContext(Dispatchers.Default) { recognizer.recognize(text, 3, near = if (follow) followPosition else null) }
            val best = matches.firstOrNull()
            if (best == null || best.confidence < 0.12 || best.matchedWords < 3) {
                if (final && !follow && _listen.value !is Listen.Found) _listen.value = Listen.Failed("ما قدرتش أحدد الآية. قرّب الموبايل من الصوت وجرّب تاني.")
                return@launch
            }
            val wasFound = _listen.value is Listen.Found
            if (follow) {
                followPosition = recognizer.positionOf(best.endVerse.globalNumber - 1)
                if (best.endVerse.globalNumber != lastFollowGlobal) {
                    lastFollowGlobal = best.endVerse.globalNumber
                    onFollow?.invoke(best.endVerse)
                    haptic(Haptics.Kind.TICK)
                }
                _listen.value = Listen.Found(matches, text, true)
            } else if (final || best.confidence >= 0.35) {
                if (!wasFound) haptic(Haptics.Kind.FOUND)
                _listen.value = Listen.Found(matches, text, false)
                if (final) speech?.stop()
            }
        }
    }

    fun stopListening() {
        restartJob?.cancel()
        identifyJob?.cancel()
        speech?.stop()
        if (_listen.value is Listen.Listening) _listen.value = Listen.Idle
    }

    fun resetListen() { stopListening(); _listen.value = Listen.Idle }

    // ------------------------------------------------------------------ smart review (FSRS + weak words)

    data class ReviewWord(val global: Int, val index: Int, val token: String, val countable: Boolean)

    data class ReviewSession(
        val page: Int,
        val words: List<ReviewWord>,
        /** How many words are shown so far. */
        val shown: Int = 0,
        /** Indexes (in [words]) the user stumbled on. */
        val stumbles: Set<Int> = emptySet(),
        val graded: ReviewGrade? = null
    ) {
        val done: Boolean get() = shown >= words.size
        val countable: Int get() = words.count { it.countable }
    }

    private val _review = MutableStateFlow<ReviewSession?>(null)
    val review: StateFlow<ReviewSession?> = _review.asStateFlow()

    fun startReview(page: Int) {
        viewModelScope.launch {
            val corpus = QuranCorpus.get(app)
            val words = corpus.verses.withIndex().filter { it.value.page == page }.flatMap { (i, v) ->
                corpus.tokens[i].mapIndexed { k, t -> ReviewWord(v.globalNumber, k + 1, t, corpus.normTokens[i][k].isNotEmpty()) }
            }
            // Marks-only tokens are shown with the word before them.
            _review.value = ReviewSession(page, words, shown = skipMarks(words, 0))
        }
    }

    private fun skipMarks(words: List<ReviewWord>, from: Int): Int {
        var i = from
        while (i < words.size && !words[i].countable) i++
        return i
    }

    /** Shows the next word; [knew] = the user recalled it before it appeared. */
    fun revealWord(knew: Boolean) {
        val s = _review.value ?: return
        if (s.done) return
        val i = s.shown
        val w = s.words[i]
        if (knew) weakWords.recalled(w.global, w.index) else weakWords.stumble(w.global, w.index)
        if (!knew) haptic(Haptics.Kind.TICK)
        val next = skipMarks(s.words, i + 1)
        _review.value = s.copy(shown = next, stumbles = if (knew) s.stumbles else s.stumbles + i)
    }

    /** Reveals the rest of the current ayah (all known). */
    fun revealAyah() {
        val s = _review.value ?: return
        if (s.done) return
        val g = s.words[s.shown].global
        var i = s.shown
        while (i < s.words.size && s.words[i].global == g) {
            if (s.words[i].countable) weakWords.recalled(s.words[i].global, s.words[i].index)
            i++
        }
        _review.value = s.copy(shown = skipMarks(s.words, i))
    }

    /** Ends the review: the grade comes from how many words were missed, and FSRS plans the next one. */
    fun finishReview(): ReviewGrade? {
        val s = _review.value ?: return null
        val grade = ReviewGrade.fromFsrs(Fsrs.gradeFromStumbles(s.stumbles.size, s.countable))
        if (s.page in hifz.value.cards) hifzStore.review(s.page, grade) else hifzStore.addPages(listOf(s.page))
        _review.value = s.copy(shown = s.words.size, graded = grade)
        haptic(if (grade == ReviewGrade.EASY) Haptics.Kind.MILESTONE else Haptics.Kind.FOUND)
        return grade
    }

    fun closeReview() { _review.value = null }

    // ------------------------------------------------------------------ reciter comparison

    val comparableReciters: List<ReciterInfo> = QuranStaticCatalog.worldReciters.filter { it.timesWords }

    data class CompareSide(
        val reciter: ReciterInfo,
        val timing: VerseTiming?,
        val audioUrl: String?,
        val error: String? = null
    ) {
        val durationMs: Long get() = timing?.let { it.toMs - it.fromMs } ?: 0L
        /** Duration of each word (ms), by word number from 1. */
        val wordDurations: Map<Int, Long> get() = timing?.wordSpans()?.associate { (i, a, b) -> i to (b - a) } ?: emptyMap()
    }

    data class Compare(
        val surah: Int,
        val ayah: Int,
        val a: CompareSide?,
        val b: CompareSide?,
        val loading: Boolean = false,
        /** 0 = nothing, 1 = A playing, 2 = B playing. */
        val playing: Int = 0,
        /** Word number (from 1) being recited now. */
        val word: Int = 0
    )

    private val _compare = MutableStateFlow<Compare?>(null)
    val compare: StateFlow<Compare?> = _compare.asStateFlow()
    private var comparePlayer: ExoPlayer? = null
    private var tickJob: Job? = null
    private var playQueue: List<Int> = emptyList()

    fun loadCompare(surah: Int, ayah: Int, a: ReciterInfo, b: ReciterInfo) {
        stopCompare()
        _compare.value = Compare(surah, ayah, null, null, loading = true)
        viewModelScope.launch {
            suspend fun side(r: ReciterInfo): CompareSide {
                val t = r.qdcId?.let { RecitationTimings.get(app, it, surah) }
                    ?: return CompareSide(r, null, null, "تعذّر تحميل توقيتات ${r.nameArabic} (محتاج إنترنت أول مرة)")
                return CompareSide(r, t.verse(ayah), t.audioUrl, if (t.verse(ayah) == null) "لا توجد توقيتات لهذه الآية" else null)
            }
            val sa = side(a)
            val sb = side(b)
            _compare.value = Compare(surah, ayah, sa, sb)
        }
    }

    /** 1 = A, 2 = B, 3 = A then B. */
    fun playCompare(which: Int) {
        val c = _compare.value ?: return
        playQueue = when (which) { 3 -> listOf(1, 2); else -> listOf(which) }
        QuranPlayer.get(app).pause()
        playNextInQueue(c)
    }

    private fun playNextInQueue(c: Compare) {
        val which = playQueue.firstOrNull() ?: run { _compare.value = _compare.value?.copy(playing = 0, word = 0); return }
        playQueue = playQueue.drop(1)
        val side = (if (which == 1) c.a else c.b)
        val timing = side?.timing
        val url = side?.audioUrl
        if (timing == null || url == null) { playNextInQueue(c); return }
        val player = comparePlayer ?: ExoPlayer.Builder(app).build().also { comparePlayer = it }
        val start = if (c.ayah <= 1) 0L else timing.fromMs
        player.setMediaItem(
            MediaItem.Builder().setUri(url)
                .setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(timing.toMs).build())
                .build()
        )
        player.prepare()
        player.play()
        _compare.value = _compare.value?.copy(playing = which, word = 0)
        tickJob?.cancel()
        tickJob = viewModelScope.launch {
            delay(300)
            while (isActive) {
                val p = comparePlayer ?: break
                if (p.playbackState == Player.STATE_ENDED) break
                val abs = start + p.currentPosition
                _compare.value = _compare.value?.copy(word = timing.wordAt(abs))
                delay(40)
            }
            _compare.value?.let { playNextInQueue(it) }
        }
    }

    fun stopCompare() {
        tickJob?.cancel()
        playQueue = emptyList()
        comparePlayer?.stop()
        _compare.value = _compare.value?.copy(playing = 0, word = 0)
    }

    // ------------------------------------------------------------------ galaxy

    private val _galaxy = MutableStateFlow<GalaxyMap?>(null)
    val galaxy: StateFlow<GalaxyMap?> = _galaxy.asStateFlow()

    fun loadGalaxy() {
        if (_galaxy.value != null) return
        viewModelScope.launch { _galaxy.value = runCatching { GalaxyMap.load(app) }.getOrNull() }
    }

    override fun onCleared() {
        stopListening()
        tickJob?.cancel()
        comparePlayer?.release()
        comparePlayer = null
        super.onCleared()
    }
}
