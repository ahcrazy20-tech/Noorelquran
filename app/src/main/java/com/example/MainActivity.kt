package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import com.example.i18n.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import com.example.i18n.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.QuranStaticCatalog
import com.example.ui.components.MiniPlayerBar
import com.example.ui.components.arabicNumber
import com.example.ui.screens.AiQuranCompanionScreen
import com.example.ui.screens.DedicationDuaScreen
import com.example.ui.screens.MushafScreen
import com.example.ui.screens.PrayerAndAdhkarScreen
import com.example.ui.screens.RecitersAndDownloadsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TarteelAndKhatmahScreen
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.ui.viewmodel.QuranAiCompanionViewModel
import com.example.util.configureAppCheck

private val OVERLAYS = setOf(
    "settings", "stats", "journey", "camera", "khatmat", "ask", "topics",
    "audio", "tadabbur", "journal", "books", "riwayat", "backup",
    "mutashabihat", "shazam", "review", "compare", "galaxy", "a11y",
    "hub", "reciters", "hifzplan", "salah", "qiyam", "appointments",
    "studio", "myfilm", "ramadan", "zakat", "arqibla",
    "umrah", "kids", "search", "home", "hisn",
    "sky", "routines", "stories", "hajj", "teacher", "language", "privacy", "phonecheck"
)

private val OVERLAY_TITLES = mapOf(
    "settings" to "الإعدادات",
    "stats" to "إنجازاتي",
    "journey" to "رحلة مع السورة",
    "camera" to "المصحف بالكاميرا",
    "khatmat" to "ختماتي",
    "ask" to "اسأل المصحف",
    "topics" to "خريطة الموضوعات",
    "audio" to "الإذاعات والمكتبة الصوتية",
    "tadabbur" to "دقيقة تدبّر",
    "journal" to "دفتر التدبّر",
    "books" to "مكتبة التفاسير",
    "riwayat" to "القراءات والروايات",
    "backup" to "النسخ الاحتياطي",
    "mutashabihat" to "محرك المتشابهات",
    "shazam" to "ما هذه الآية؟",
    "review" to "المراجعة الذكية",
    "compare" to "مقارنة القراء",
    "galaxy" to "مجرة القرآن",
    "a11y" to "القارئ الميسّر",
    "hub" to "كل المميزات",
    "reciters" to "القراء والتلاوات",
    "hifzplan" to "خطة الحفظ",
    "salah" to "سجل الصلاة",
    "qiyam" to "قيام الليل",
    "appointments" to "مواعيد السور",
    "studio" to "استوديو الفيديو",
    "myfilm" to "رحلتي مع القرآن",
    "ramadan" to "رمضان",
    "zakat" to "حاسبة الزكاة",
    "arqibla" to "القبلة بالكاميرا",
    "umrah" to "رفيق العمرة",
    "kids" to "ركن الأطفال",
    "search" to "البحث",
    "home" to "ترتيب صفحة اليوم",
    "hisn" to "حصن المسلم",
    "sky" to "سماء الصلاة",
    "routines" to "روتيني",
    "privacy" to "الخصوصية والمصادر",
    "stories" to "قصص القرآن",
    "hajj" to "رفيق الحج",
    "teacher" to "معلّمي", "language" to "اللغة",
    "phonecheck" to "افحص موبايلي"
)

enum class NoorDestination(val label: String, val title: String, val icon: ImageVector, val tag: String) {
    TODAY("اليوم", "نور المرتل", Icons.Default.Home, "nav_today"),
    MUSHAF("المصحف", "المصحف الشريف", Icons.Default.MenuBook, "nav_mushaf"),
    TARTEEL_KHATMAH("الترتيل", "الترتيل والختمة", Icons.Default.GraphicEq, "nav_tarteel_khatmah"),
    AI_COMPANION("المساعد", "المساعد القرآني", Icons.Default.AutoAwesome, "nav_ai_companion"),
    PRAYER_ADHKAR("الصلاة", "الصلاة والأذكار", Icons.Default.NotificationsActive, "nav_prayer_adhkar")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.example.util.CrashLog.install(this)
        configureAppCheck(this, intent)
        com.example.i18n.Tongue.load(this)
        com.example.i18n.Meanings.load(this)
        enableEdgeToEdge()
        // A rotation re-creates the activity with the same intent: don't start or stop the recitation again.
        launchState.value = launchFrom(intent).let { if (savedInstanceState != null) it.copy(play = null) else it }
        setContent {
            val viewModel: NoorMainViewModel = viewModel()
            val settings by viewModel.settings.collectAsState()
            val launch by launchState
            MyApplicationTheme(themeMode = settings.themeMode) {
                val dark = LocalNoorPalette.current.isDark
                LaunchedEffect(dark) {
                    // The app's own theme, not the phone's, decides the colour of the clock and battery icons.
                    val clear = android.graphics.Color.TRANSPARENT
                    val style = if (dark) androidx.activity.SystemBarStyle.dark(clear) else androidx.activity.SystemBarStyle.light(clear, clear)
                    enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                }
                NoorRootApp(viewModel, launch)
                com.example.ui.daily.QiyamPrayerHost(viewModel)
                CrashReportDialog()
            }
        }
    }

    private val launchState = mutableStateOf(LaunchRequest())

    /** Volume keys turn the mushaf pages while reading (not while a recitation plays). */
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP) {
            val vm = androidx.lifecycle.ViewModelProvider(this)[NoorMainViewModel::class.java]
            if (vm.mushafPageVisible && !vm.isPlaying.value) {
                vm.requestPageTurn(if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN) 1 else -1)
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    /** While the phone is being checked, a finger on a page would spoil the numbers or press something. */
    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean =
        if (com.example.ui.check.CheckGuard.blocks(ev.x, ev.y)) true else super.dispatchTouchEvent(ev)

    override fun onStop() {
        super.onStop()
        androidx.lifecycle.ViewModelProvider(this)[NoorMainViewModel::class.java].onAppBackground()
    }

    override fun onStart() {
        super.onStart()
        androidx.lifecycle.ViewModelProvider(this)[NoorMainViewModel::class.java].onAppForeground()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchState.value = launchFrom(intent)
    }

    private fun launchFrom(intent: android.content.Intent?) = LaunchRequest(
        surah = intent?.getIntExtra(com.example.widget.NoorWidgets.EXTRA_OPEN_SURAH, 0) ?: 0,
        ayah = intent?.getIntExtra(com.example.widget.NoorWidgets.EXTRA_OPEN_AYAH, 0) ?: 0,
        tab = intent?.getStringExtra(com.example.widget.NoorWidgets.EXTRA_OPEN_TAB),
        nonce = System.nanoTime(),
        play = if (intent?.action == android.provider.MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH) intent.getStringExtra(android.app.SearchManager.QUERY).orEmpty() else null
    )
}

/** Where a widget or notification asked the app to open. */
data class LaunchRequest(val surah: Int = 0, val ayah: Int = 0, val tab: String? = null, val nonce: Long = 0,
    /** What Google Assistant was asked to play; empty = just play. */
    val play: String? = null
)

@Composable
fun NoorRootApp(viewModel: NoorMainViewModel, launch: LaunchRequest = LaunchRequest()) {
    val settings by viewModel.settings.collectAsState()
    var showIntro by rememberSaveable { mutableStateOf(!settings.hasSeenOnboarding) }

    AnimatedContent(
        targetState = showIntro,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "intro"
    ) { intro ->
        if (intro) {
            DedicationDuaScreen(onEnterApp = {
                viewModel.markOnboardingSeen()
                showIntro = false
            })
        } else {
            NoorMainShell(viewModel, launch)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NoorMainShell(viewModel: NoorMainViewModel, launch: LaunchRequest = LaunchRequest()) {
    val aiViewModel: QuranAiCompanionViewModel = viewModel()
    val library: com.example.ui.library.LibraryViewModel = viewModel()
    LaunchedEffect(library) { library.playAppSurah = { r, s -> viewModel.playSurahWith(r, s) } }
    val deep: com.example.ui.deep.DeepViewModel = viewModel()
    LaunchedEffect(deep) { deep.onFollow = { v -> viewModel.openAyah(v.surah, v.ayah) } }
    val deepSettings by deep.settings.collectAsState()
    val appSettings by viewModel.settings.collectAsState()
    val context = LocalContext.current
    val palette = LocalNoorPalette.current

    val start = remember {
        if (com.example.daily.DailySettingsStore.get(context).current.startOnToday) NoorDestination.TODAY else NoorDestination.MUSHAF
    }
    var destination by rememberSaveable { mutableStateOf(start) }
    /** A full-screen page shown over the tabs: settings, stats, hub, khatmat… */
    var overlay by rememberSaveable { mutableStateOf<String?>(null) }
    var showVoice by rememberSaveable { mutableStateOf(false) }
    var showMosque by rememberSaveable { mutableStateOf(false) }
    var showLive by rememberSaveable { mutableStateOf(false) }
    var showSeerah by rememberSaveable { mutableStateOf(false) }
    var showHaram by rememberSaveable { mutableStateOf(false) }
    var showCinema by rememberSaveable { mutableStateOf(false) }
    var showFullPlayer by rememberSaveable { mutableStateOf(false) }
    val showStats = overlay == "stats"

    /** The pages under the open one, so that back returns to the page that opened it. */
    var trail by rememberSaveable { mutableStateOf("") }

    fun go(target: String) {
        // The features page brings forward what is really used.
        if (com.example.ui.daily.Hub.items.any { it.key == target }) com.example.daily.HubMemory.get(context).update { it.opened(target) }
        // Some hub entries are actions, not pages.
        if (target == "briefing") { viewModel.playMorningBriefing(); return }
        if (target == "cinema") { showCinema = true; return }
        if (target == "mosque") { showMosque = true; return }
        if (target == "live") { showLive = true; return }
        if (target == "seerah") { showSeerah = true; return }
        if (target == "haram") { showHaram = true; return }
        if (target == "khushu") { viewModel.setKhushu(!viewModel.khushu.value); return }
        val dest = NoorDestination.entries.firstOrNull { it.name == target }
        if (dest != null) { destination = dest; overlay = null; trail = "" } else {
            // Going to a page that is already underneath returns to it, so back never walks in circles.
            val under = (trail.split(',') + listOfNotNull(overlay)).filter { it.isNotEmpty() }
            trail = under.takeWhile { it != target }.joinToString(",")
            overlay = target
        }
    }

    /** Shows one page alone, without counting it as opened by the person. */
    fun showAlone(target: String) {
        showVoice = false; showFullPlayer = false; showLive = false
        showMosque = target == "mosque"; showHaram = target == "haram"; showSeerah = target == "seerah"; showCinema = target == "cinema"
        if (target == "story") viewModel.watchStory("musa", 6) else viewModel.storyFilm.value = null
        if (target == "hisn") viewModel.openHisn(null)
        trail = ""
        val dest = NoorDestination.entries.firstOrNull { it.name == target }
        when {
            dest != null -> { destination = dest; overlay = null }
            target in OVERLAYS -> overlay = target
            // The scenes cover the whole screen: under them stands the page of the check, which does nothing.
            else -> overlay = "phonecheck"
        }
    }

    fun back() {
        overlay = trail.substringAfterLast(',').ifEmpty { null }
        trail = trail.substringBeforeLast(',', "")
    }
    LaunchedEffect(overlay) { if (overlay == null) trail = "" }

    LaunchedEffect(launch) {
        val ask = launch.play
        when {
            ask != null -> if (ask.isBlank()) com.example.playback.RecitationLauncher.toggle(context) else viewModel.handleVoiceText("شغل $ask")
            launch.surah > 0 -> {
                viewModel.openAyah(launch.surah, launch.ayah.coerceAtLeast(1))
                destination = NoorDestination.MUSHAF
                overlay = null
            }
            launch.tab == "prayer" -> go(NoorDestination.PRAYER_ADHKAR.name)
            launch.tab == "today" -> go(NoorDestination.TODAY.name)
            launch.tab == "mushaf" -> go(NoorDestination.MUSHAF.name)
            launch.tab == "briefing" -> { go(NoorDestination.PRAYER_ADHKAR.name); viewModel.playMorningBriefing() }
            launch.tab == "adhkar" -> { viewModel.openHisn(com.example.library.Hisn.forNow()); go("hisn") }
            launch.tab == "voice" -> showVoice = true
            launch.tab == "cinema" -> showCinema = true
            launch.tab == "mosque" -> showMosque = true
            launch.tab == "seerah" -> showSeerah = true
            launch.tab == "haram" -> showHaram = true
            // story:musa:6 is the seventh scene of that story, as a film.
            launch.tab?.startsWith("story:") == true -> launch.tab.split(':').let { t -> if (com.example.stories.Stories.byKey(t[1]) != null) viewModel.watchStory(t[1], t.getOrNull(2)?.toIntOrNull() ?: 0) }
            launch.tab == "live" -> showLive = true
            launch.tab == "hisn" -> { viewModel.openHisn(null); go("hisn") }
            // phonecheck:go begins at once; phonecheck:go,hub,haram looks at those pages only.
            launch.tab?.startsWith("phonecheck:go") == true -> { overlay = "phonecheck"; com.example.check.PhoneCheck.get(context).start(launch.tab.split(',').drop(1).toSet()) }
            launch.tab in OVERLAYS -> overlay = launch.tab
        }
    }
    LaunchedEffect(Unit) { viewModel.navRequests.collect { go(it) } }
    val studio: com.example.studio.StudioViewModel = viewModel()
    LaunchedEffect(studio) { viewModel.videoRequests.collect { showVoice = false; studio.start(it.surah, it.from, it.to, it.story); go("studio") } }
    // What the assistant was asked to do by voice is shown in its page, to be confirmed there.
    LaunchedEffect(aiViewModel) { viewModel.agentRequests.collect { showVoice = false; go(NoorDestination.AI_COMPANION.name); aiViewModel.sendChatMessage(it) } }
    LaunchedEffect(aiViewModel) { aiViewModel.agentHost = viewModel }

    // Khatmah completed: celebrate with the dua and the certificate.
    val finishedKhatmah by viewModel.khatmahJustFinished.collectAsState()
    finishedKhatmah?.let { k -> com.example.ui.screens.KhatmahCompletedDialog(k, palette, onDismiss = viewModel::consumeKhatmahFinished) }
    LaunchedEffect(finishedKhatmah) { if (finishedKhatmah != null) com.example.deep.Haptics.play(context, com.example.deep.Haptics.Kind.MILESTONE) }

    // Khushu mode: keep the screen on (the warm light is drawn over the content below).
    val khushu by viewModel.khushu.collectAsState()
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(khushu) {
        view.keepScreenOn = khushu
        onDispose { view.keepScreenOn = false }
    }

    val banner by viewModel.statusBannerMessage.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val awaitingRepeat by viewModel.awaitingShadowRepeat.collectAsState()
    // Read only where it is drawn: reading it here would build the whole app again on every tick.
    val playClock = viewModel.playClock.collectAsState()
    // The clock moves ten times a second; the thin bar only needs a new picture when it is seen to grow.
    val playedPart = remember(playClock) { derivedStateOf { playClock.value?.takeIf { it.durationMs > 0 }?.let { (it.positionMs * 300 / it.durationMs) / 300f } } }
    val played: () -> Float? = remember(playedPart) { { playedPart.value } }
    val reciter by viewModel.selectedReciter.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(banner) {
        val message = banner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(com.example.i18n.say(message))
        viewModel.clearBannerMessage()
    }
    val libraryMessage by library.message.collectAsState()
    LaunchedEffect(libraryMessage) {
        val message = libraryMessage ?: return@LaunchedEffect
        library.consumeMessage()
        snackbarHostState.showSnackbar(com.example.i18n.say(message))
    }
    val stream by library.stream.collectAsState()

    // Sajdah ayah reached in a recitation: a gentle "bow" vibration and a note.
    LaunchedEffect(nowPlaying) {
        val np = nowPlaying ?: return@LaunchedEffect
        if (viewModel.verse(np.surah, np.ayah)?.sajda == true) {
            com.example.deep.Haptics.play(context, com.example.deep.Haptics.Kind.SAJDAH)
            snackbarHostState.showSnackbar(com.example.i18n.say("۩ موضع سجدة تلاوة"))
        }
    }

    // Android 13+: ask once for notification permission so adhan / adhkar alerts can be shown.
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.rescheduleAlarms()
    }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // In-app updates: look for a newer release on every launch.
    val updateInfo by viewModel.updateInfo.collectAsState()
    val updateDismissed by viewModel.updateDismissed.collectAsState()
    val updateProgress by viewModel.updateProgress.collectAsState()
    LaunchedEffect(Unit) { viewModel.checkForUpdates(manual = false) }
    val pendingUpdate = updateInfo
    if (pendingUpdate != null && !updateDismissed) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { if (updateProgress == null) viewModel.dismissUpdate() },
            containerColor = palette.surface,
            title = { Text("تحديث جديد متاح ✨", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, color = palette.accent) },
            text = {
                Column {
                    Text(
                        "نور المرتل ${pendingUpdate.versionName} — يتثبت فوق النسخة الحالية بدون حذف ولا فقدان أي بيانات.",
                        color = palette.text,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (pendingUpdate.notes.isNotBlank()) {
                        Text(
                            pendingUpdate.notes.take(600),
                            color = palette.textSecondary,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(top = 8.dp)
                        )
                    }
                    updateProgress?.let { pct ->
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { pct / 100f },
                            color = palette.accent,
                            trackColor = palette.accent.copy(alpha = 0.15f),
                            modifier = Modifier.padding(top = 12.dp)
                        )
                        Text("جارٍ التنزيل… ${com.example.domain.ArabicText.toArabicDigits(pct.toString())}٪", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = viewModel::startUpdate, enabled = updateProgress == null) {
                    Text("تحديث الآن", color = palette.accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = viewModel::dismissUpdate, enabled = updateProgress == null) {
                    Text("لاحقاً", color = palette.textSecondary)
                }
            }
        )
    }

    BackHandler(enabled = overlay != null || destination != start) {
        when {
            overlay != null -> back()
            else -> destination = start
        }
    }

    // The arrow does what the back gesture does: a page inside a page (a chapter, a lesson) closes first.
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    if (showVoice) com.example.ui.screens.VoiceAssistantSheet(viewModel, palette, onLive = { showVoice = false; showLive = true }, onDismiss = { showVoice = false })

    // Two facing pages of the mushaf need the whole screen.
    val bookOpen by viewModel.openBook.collectAsState()
    val barsView = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(bookOpen) {
        val window = (barsView.context as? android.app.Activity)?.window
        val bars = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, barsView) }
        if (bookOpen && bars != null) {
            bars.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            bars.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose { if (bookOpen) bars?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }

    Scaffold(
        containerColor = palette.background,
        snackbarHost = { SnackbarHost(snackbarHostState) { androidx.compose.material3.Snackbar(it, Modifier.testTag("snackbar")) } },
        topBar = {
            if (!bookOpen) TopAppBar(
                title = {
                    Text(
                        text = OVERLAY_TITLES[overlay] ?: destination.title,
                        fontFamily = AmiriFontFamily,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.accent
                    )
                },
                navigationIcon = {
                    if (overlay != null) IconButton(onClick = { backDispatcher?.onBackPressed() ?: back() }, modifier = Modifier.testTag("nav_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "رجوع", tint = palette.accent)
                    } else IconButton(onClick = { go("settings") }, modifier = Modifier.testTag("open_settings")) {
                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = palette.accent)
                    }
                },
                actions = {
                    IconButton(onClick = { showVoice = true }, modifier = Modifier.testTag("open_voice")) {
                        Icon(Icons.Default.Mic, contentDescription = "المساعد الصوتي", tint = palette.accent)
                    }
                    IconButton(onClick = { if (showStats) back() else go("stats") }, modifier = Modifier.testTag("open_stats")) {
                        Icon(Icons.Default.Star, contentDescription = "إنجازاتي", tint = palette.accent)
                    }
                    IconButton(onClick = { if (overlay == "hub") back() else go("hub") }, modifier = Modifier.testTag("open_more")) {
                        Icon(Icons.Default.Menu, contentDescription = "كل المميزات", tint = palette.accent)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.background)
            )
        },
        bottomBar = {
            if (!bookOpen) Column {
                val playing = nowPlaying
                val surahName = playing?.let { p -> QuranStaticCatalog.allSurahs.firstOrNull { it.number == p.surah }?.nameArabic }
                val streaming = stream
                if (streaming != null && playing == null) {
                    MiniPlayerBar(
                        visible = true,
                        title = streaming.title,
                        subtitle = if (streaming.live) "🔴 ${streaming.subtitle}" else streaming.subtitle,
                        isPlaying = isPlaying,
                        awaitingRepeat = false,
                        onPlayPause = library::togglePause,
                        onNextAfterRepeat = {},
                        onStop = library::stop,
                        progress = if (streaming.live) null else played,
                        onOpen = { overlay = "audio" }
                    )
                } else MiniPlayerBar(
                    visible = playing != null,
                    title = if (playing != null) "سورة ${surahName ?: ""} • الآية ${arabicNumber(playing.ayah)}" else "",
                    subtitle = reciter.nameArabic,
                    isPlaying = isPlaying,
                    awaitingRepeat = awaitingRepeat,
                    onPlayPause = viewModel::togglePause,
                    onNextAfterRepeat = viewModel::completeShadowRepeatAndAdvance,
                    onStop = viewModel::stopAudioPlayback,
                    progress = played,
                    onPrevAyah = { viewModel.skipAyah(-1) },
                    onNextAyah = { viewModel.skipAyah(1) },
                    onOpen = { showFullPlayer = true }
                )
                NavigationBar(containerColor = palette.surface) {
                    NoorDestination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = overlay == null && destination == item,
                            onClick = {
                                overlay = null
                                destination = item
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, maxLines = 1) },
                            modifier = Modifier.testTag(item.tag),
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = palette.background,
                                selectedTextColor = palette.accent,
                                indicatorColor = palette.accent,
                                unselectedIconColor = palette.textSecondary,
                                unselectedTextColor = palette.textSecondary
                            )
                        )
                    }
                }
            }
        }
    ) { padding ->
        val contentModifier = Modifier
            .fillMaxSize()
            .padding(padding)
        AnimatedContent(
            targetState = overlay ?: destination.name,
            transitionSpec = { com.example.ui.deep.noorScreenTransition(this, OVERLAYS) },
            label = "destination",
            modifier = contentModifier
        ) { target ->
            when (target) {
                NoorDestination.TODAY.name -> com.example.ui.daily.TodayScreen(viewModel, onOpen = ::go)
                "hub" -> com.example.ui.daily.HubScreen(khushu, onOpen = { if (it == "hisn") viewModel.openHisn(null); go(it) })
                "hifzplan" -> com.example.ui.daily.HifzPlanScreen(viewModel, deep, onOpen = ::go)
                "language" -> com.example.ui.daily.LanguageScreen(viewModel)
                "teacher" -> com.example.ui.teacher.TeacherScreen(viewModel, deep, onOpen = ::go)
                "salah" -> com.example.ui.daily.SalahScreen(viewModel)
                "qiyam" -> com.example.ui.daily.QiyamScreen(viewModel, onOpen = ::go)
                "appointments" -> com.example.ui.daily.AppointmentsScreen(viewModel, onOpen = ::go)
                "studio" -> com.example.ui.studio.StudioScreen(studio)
                "myfilm" -> com.example.ui.journey.JourneyFilmScreen()
                "ramadan" -> com.example.ui.ramadan.RamadanScreen(viewModel, onOpen = ::go)
                "hisn" -> com.example.ui.library.HisnScreen(viewModel)
                "umrah" -> com.example.ui.umrah.UmrahScreen(onOpen = ::go)
                "hajj" -> com.example.ui.umrah.UmrahScreen(hajj = true, onOpen = ::go)
                "sky" -> com.example.ui.sky.SkyScreen(viewModel, onOpen = ::go)
                "routines" -> com.example.ui.daily.RoutineScreen(viewModel, onOpen = ::go)
                "stories" -> com.example.ui.library.StoriesScreen(viewModel, onOpen = ::go)
                "kids" -> com.example.ui.kids.KidsScreen(viewModel)
                "search" -> com.example.ui.daily.SearchScreen(viewModel, onOpen = ::go)
                "home" -> com.example.ui.daily.HomeLayoutScreen()
                "zakat" -> com.example.ui.ramadan.ZakatScreen()
                "arqibla" -> com.example.ui.ramadan.QiblaCameraScreen(viewModel)
                "settings" -> SettingsScreen(viewModel = viewModel)
                "stats" -> com.example.ui.screens.StatsScreen(viewModel = viewModel, onFilm = { go("myfilm") })
                "journey" -> com.example.ui.screens.SurahJourneyScreen(viewModel, onOpenMushaf = { go(NoorDestination.MUSHAF.name) })
                "camera" -> com.example.ui.screens.CameraMushafScreen(viewModel, onOpenMushaf = { go(NoorDestination.MUSHAF.name) })
                "khatmat" -> com.example.ui.screens.KhatmatScreen(viewModel, onOpenMushaf = { go(NoorDestination.MUSHAF.name) })
                "ask" -> com.example.ui.screens.AskMushafScreen(viewModel, onOpenMushaf = { go(NoorDestination.MUSHAF.name) })
                "topics" -> com.example.ui.screens.TopicMapScreen(viewModel, onOpenMushaf = { go(NoorDestination.MUSHAF.name) })
                "audio" -> com.example.ui.library.AudioLibraryScreen(library)
                "tadabbur" -> com.example.ui.library.TadabburScreen(library, onOpenAyah = { s, a -> viewModel.openAyah(s, a); go(NoorDestination.MUSHAF.name) })
                "journal" -> {
                    val khatmat by viewModel.khatmat.collectAsState()
                    com.example.ui.library.JournalScreen(library, khatmat, onOpenAyah = { s, a -> viewModel.openAyah(s, a); go(NoorDestination.MUSHAF.name) })
                }
                "books" -> com.example.ui.library.BooksLibraryScreen(library)
                "riwayat" -> com.example.ui.library.RiwayatScreen(library)
                "backup" -> com.example.ui.library.BackupScreen(library)
                "mutashabihat" -> com.example.ui.deep.MutashabihatScreen(deep, appSettings.lastSurah, appSettings.lastAyah, onOpenAyah = { s, a -> viewModel.openAyah(s, a); go(NoorDestination.MUSHAF.name) })
                "shazam" -> com.example.ui.deep.ShazamScreen(deep, onOpenAyah = { s, a -> viewModel.openAyah(s, a); go(NoorDestination.MUSHAF.name) })
                "review" -> com.example.ui.deep.SmartReviewScreen(deep, appSettings.lastPage, onOpenAyah = { s, a -> viewModel.openAyah(s, a); go(NoorDestination.MUSHAF.name) })
                "compare" -> com.example.ui.deep.ReciterCompareScreen(deep, appSettings.lastSurah, appSettings.lastAyah)
                "galaxy" -> com.example.ui.deep.GalaxyScreen(
                    deep,
                    currentGlobal = viewModel.verse(appSettings.lastSurah, appSettings.lastAyah)?.globalNumber ?: 0,
                    onOpenAyah = { s, a -> viewModel.openAyah(s, a); go(NoorDestination.MUSHAF.name) }
                )
                "privacy" -> com.example.ui.legal.PrivacyScreen()
                "phonecheck" -> com.example.ui.check.CheckScreen()
                "a11y" -> com.example.ui.deep.AccessibleReaderScreen(viewModel, deep)
                NoorDestination.MUSHAF.name -> if (deepSettings.accessibleMode) com.example.ui.deep.AccessibleReaderScreen(viewModel, deep) else MushafScreen(
                    viewModel = viewModel,
                    onAskAi = { surahName, ayahNumber, text ->
                        aiViewModel.analyzeAyahStructured(surahName, ayahNumber, text)
                        destination = NoorDestination.AI_COMPANION
                    }
                )
                "reciters" -> RecitersAndDownloadsScreen(viewModel = viewModel)
                NoorDestination.TARTEEL_KHATMAH.name -> TarteelAndKhatmahScreen(
                    viewModel = viewModel,
                    onOpenMushaf = { destination = NoorDestination.MUSHAF },
                    onOpenKhatmat = { overlay = "khatmat" }
                )
                NoorDestination.AI_COMPANION.name -> AiQuranCompanionScreen(aiViewModel = aiViewModel, mainViewModel = viewModel)
                else -> PrayerAndAdhkarScreen(viewModel = viewModel, onOpenMushaf = { destination = NoorDestination.MUSHAF }, onOpenHisn = { viewModel.openHisn(it); go("hisn") })
            }
        }
        if (showFullPlayer && nowPlaying != null) {
            com.example.ui.screens.FullPlayerSheet(
                viewModel = viewModel,
                onDismiss = { showFullPlayer = false },
                onOpenMushaf = { go(NoorDestination.MUSHAF.name) },
                onCinema = { showFullPlayer = false; showCinema = true },
                onMosque = { showFullPlayer = false; showMosque = true }
            )
        }
        com.example.ui.deep.AmbientSky(
            enabled = deepSettings.timeOfDayColors && !showMosque && !showHaram && !showSeerah && !showCinema && !showLive && overlay != "galaxy" && !(deepSettings.accessibleMode && overlay == null && destination == NoorDestination.MUSHAF),
            isDark = palette.isDark
        )
        if (khushu) {
            // Warm reading light: a soft amber wash that doesn't block touches.
            androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(androidx.compose.ui.graphics.Color(0xFFFF9A3C).copy(alpha = 0.13f))
            }
        }
    }
    if (showMosque) com.example.ui.mosque.MosqueScreen(viewModel, onClose = { showMosque = false })
    val film by viewModel.storyFilm.collectAsState()
    film?.let { (key, part) -> androidx.compose.runtime.key(key, part) { com.example.ui.library.StoryCinema(viewModel, key, part, onClose = { viewModel.storyFilm.value = null }) } }
    if (showLive) com.example.ui.live.LiveScreen(
        viewModel,
        aiViewModel,
        onKey = { showLive = false; go(NoorDestination.AI_COMPANION.name) },
        onClose = { showLive = false }
    )
    if (showSeerah) com.example.ui.seerah.SeerahScreen(viewModel, onMushaf = { showSeerah = false; go("MUSHAF") }, onClose = { showSeerah = false })
    if (showHaram) com.example.ui.haram.HaramScreen(viewModel, onUmrah = { showHaram = false; go("umrah") }, onClose = { showHaram = false })
    if (showCinema) com.example.ui.studio.CinemaScreen(viewModel, onClose = { showCinema = false })
    com.example.ui.check.CheckHost(viewModel, OVERLAYS, onBegin = library::stop, show = ::showAlone)
}

/** After a crash: say so once, and let the user send the report (it helps fix the cause). */
@Composable
private fun CrashReportDialog() {
    val context = LocalContext.current
    var report by remember { mutableStateOf(com.example.util.CrashLog.pending(context)) }
    val r = report ?: return
    val palette = LocalNoorPalette.current
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { com.example.util.CrashLog.clear(context); report = null },
        containerColor = palette.surface,
        title = { Text("التطبيق اتقفل فجأة آخر مرة", color = palette.accent) },
        text = {
            Text(
                "آسفين على كده. لو بعتّ التقرير ده هيساعد نعرف السبب بالظبط ونصلّحه.\n\n" + r.lineSequence().take(6).joinToString("\n"),
                color = palette.text,
                style = MaterialTheme.typography.bodySmall
            )
        },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = {
                com.example.util.CrashLog.share(context, r)
                com.example.util.CrashLog.clear(context)
                report = null
            }) { Text("ابعت التقرير", color = palette.accent) }
        },
        dismissButton = {
            androidx.compose.material3.TextButton(onClick = { com.example.util.CrashLog.clear(context); report = null }) {
                Text("تجاهل", color = palette.textSecondary)
            }
        }
    )
}
