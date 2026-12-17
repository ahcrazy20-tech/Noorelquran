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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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

enum class NoorDestination(val label: String, val title: String, val icon: ImageVector, val tag: String) {
    MUSHAF("المصحف", "المصحف الشريف", Icons.Default.MenuBook, "nav_mushaf"),
    RECITERS("القراء", "القراء والتلاوات", Icons.Default.Headphones, "nav_reciters"),
    TARTEEL_KHATMAH("الترتيل", "الترتيل والختمة", Icons.Default.GraphicEq, "nav_tarteel_khatmah"),
    AI_COMPANION("المساعد", "المساعد القرآني", Icons.Default.AutoAwesome, "nav_ai_companion"),
    PRAYER_ADHKAR("الصلاة", "الصلاة والأذكار", Icons.Default.NotificationsActive, "nav_prayer_adhkar")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        val launch = LaunchRequest(
            surah = intent?.getIntExtra(com.example.widget.NoorWidgets.EXTRA_OPEN_SURAH, 0) ?: 0,
            ayah = intent?.getIntExtra(com.example.widget.NoorWidgets.EXTRA_OPEN_AYAH, 0) ?: 0,
            tab = intent?.getStringExtra(com.example.widget.NoorWidgets.EXTRA_OPEN_TAB)
        )
        setContent {
            val viewModel: NoorMainViewModel = viewModel()
            val settings by viewModel.settings.collectAsState()
            MyApplicationTheme(themeMode = settings.themeMode) {
                NoorRootApp(viewModel, launch)
            }
        }
    }
}

/** Where a widget or notification asked the app to open. */
data class LaunchRequest(val surah: Int = 0, val ayah: Int = 0, val tab: String? = null)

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
    val context = LocalContext.current
    val palette = LocalNoorPalette.current

    var destination by rememberSaveable { mutableStateOf(NoorDestination.MUSHAF) }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(launch) {
        if (launch.surah > 0) {
            viewModel.openAyah(launch.surah, launch.ayah.coerceAtLeast(1))
            destination = NoorDestination.MUSHAF
        } else if (launch.tab == "prayer") {
            destination = NoorDestination.PRAYER_ADHKAR
        }
    }

    val banner by viewModel.statusBannerMessage.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val awaitingRepeat by viewModel.awaitingShadowRepeat.collectAsState()
    val reciter by viewModel.selectedReciter.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(banner) {
        val message = banner ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(message)
        viewModel.clearBannerMessage()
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

    BackHandler(enabled = showSettings || showStats || destination != NoorDestination.MUSHAF) {
        when {
            showSettings -> showSettings = false
            showStats -> showStats = false
            else -> destination = NoorDestination.MUSHAF
        }
    }

    Scaffold(
        containerColor = palette.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = when {
                            showSettings -> "الإعدادات"
                            showStats -> "إنجازاتي"
                            else -> destination.title
                        },
                        fontFamily = AmiriFontFamily,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleLarge,
                        color = palette.accent
                    )
                },
                navigationIcon = {
                    IconButton(onClick = { showStats = false; showSettings = !showSettings }, modifier = Modifier.testTag("open_settings")) {
                        Icon(Icons.Default.Settings, contentDescription = "الإعدادات", tint = palette.accent)
                    }
                },
                actions = {
                    IconButton(onClick = { showSettings = false; showStats = !showStats }, modifier = Modifier.testTag("open_stats")) {
                        Icon(Icons.Default.Star, contentDescription = "إنجازاتي", tint = palette.accent)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.background)
            )
        },
        bottomBar = {
            Column {
                val playing = nowPlaying
                val surahName = playing?.let { p -> QuranStaticCatalog.allSurahs.firstOrNull { it.number == p.surah }?.nameArabic }
                MiniPlayerBar(
                    visible = playing != null,
                    title = if (playing != null) "سورة ${surahName ?: ""} • الآية ${arabicNumber(playing.ayah)}" else "",
                    subtitle = reciter.nameArabic,
                    isPlaying = isPlaying,
                    awaitingRepeat = awaitingRepeat,
                    onPlayPause = viewModel::togglePause,
                    onNextAfterRepeat = viewModel::completeShadowRepeatAndAdvance,
                    onStop = viewModel::stopAudioPlayback
                )
                NavigationBar(containerColor = palette.surface) {
                    NoorDestination.entries.forEach { item ->
                        NavigationBarItem(
                            selected = !showSettings && !showStats && destination == item,
                            onClick = {
                                showSettings = false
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
            targetState = when {
                showSettings -> "settings"
                showStats -> "stats"
                else -> destination.name
            },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "destination",
            modifier = contentModifier
        ) { target ->
            when (target) {
                "settings" -> SettingsScreen(viewModel = viewModel)
                "stats" -> com.example.ui.screens.StatsScreen(viewModel = viewModel)
                NoorDestination.MUSHAF.name -> MushafScreen(
                    viewModel = viewModel,
                    onAskAi = { surahName, ayahNumber, text ->
                        aiViewModel.analyzeAyahStructured(surahName, ayahNumber, text)
                        destination = NoorDestination.AI_COMPANION
                    }
                )
                NoorDestination.RECITERS.name -> RecitersAndDownloadsScreen(viewModel = viewModel)
                NoorDestination.TARTEEL_KHATMAH.name -> TarteelAndKhatmahScreen(
                    viewModel = viewModel,
                    onOpenMushaf = { destination = NoorDestination.MUSHAF }
                )
                NoorDestination.AI_COMPANION.name -> AiQuranCompanionScreen(aiViewModel = aiViewModel, mainViewModel = viewModel)
                else -> PrayerAndAdhkarScreen(viewModel = viewModel, onOpenMushaf = { destination = NoorDestination.MUSHAF })
            }
        }
    }
}
