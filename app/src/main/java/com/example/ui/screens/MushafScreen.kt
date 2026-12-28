package com.example.ui.screens

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import com.example.i18n.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.material3.SwitchDefaults
import com.example.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.data.model.AyahItem
import com.example.data.model.SurahMeta
import com.example.data.prefs.MushafDisplayMode
import com.example.data.quran.QuranVerse
import com.example.mushaf.Ayah as MushafAyah
import com.example.mushaf.BASMALA as MUSHAF_BASMALA
import com.example.mushaf.MushafColors
import com.example.mushaf.MushafFont
import com.example.mushaf.Quran as MushafQuran
import com.example.mushaf.QuranText
import com.example.mushaf.TajweedHit
import com.example.domain.ArabicText
import com.example.ui.components.NoorCard
import com.example.ui.components.Pill
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.theme.QuranFontFamily
import com.example.ui.theme.quranTextStyle
import com.example.ui.viewmodel.FirestoreListState
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.ui.viewmodel.TafsirAvailability
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

private const val TOTAL_PAGES = 604

/** Opens one ayah in the action sheet (tafsir, play, bookmark, share, AI). */
private data class AyahRef(val surah: Int, val ayah: Int, val text: String, val page: Int, val juz: Int)

@OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class)
@Composable
fun MushafScreen(
    viewModel: NoorMainViewModel,
    onAskAi: (surahName: String, ayahNumber: Int, text: String) -> Unit
) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val quranReady by viewModel.quranReady.collectAsState()
    val surah by viewModel.selectedSurah.collectAsState()
    val ayahs by viewModel.ayahs.collectAsState()
    val tafsirState by viewModel.tafsirAvailability.collectAsState()
    val scrollRequest by viewModel.scrollToAyah.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    // Read only while drawing the page, so following the sheikh word by word never recomposes it.
    val nowWordState = viewModel.nowWord.collectAsState()
    val playingWord: () -> Pair<Int, Int>? = remember(nowWordState) {
        { nowWordState.value?.let { MushafIds.of(it.surah, it.ayah) to it.word } }
    }
    val khatmahSession by viewModel.khatmahSession.collectAsState()
    val bookmarksState by viewModel.bookmarksState.collectAsState()
    val khushu by viewModel.khushu.collectAsState()
    val handsFree by viewModel.handsFree.collectAsState()
    val autoTurn by viewModel.autoTurnSeconds.collectAsState()
    val khatmat by viewModel.khatmat.collectAsState()
    val highlightStore = remember { com.example.data.highlights.AyahHighlightStore.get(context) }
    val colorHighlights by highlightStore.highlights.collectAsState()
    val scope = rememberCoroutineScope()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current

    var showIndex by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showReadingSettings by remember { mutableStateOf(false) }
    var selectedAyah by remember { mutableStateOf<AyahRef?>(null) }
    var tajweedHit by remember { mutableStateOf<TajweedHit?>(null) }
    // Immersive reading: everything but the page hides; a tap on the margins brings it back.
    var immersive by rememberSaveable { mutableStateOf(false) }
    // Memorisation test on the page.
    var hifzTest by rememberSaveable { mutableStateOf(false) }
    var hifzHint by rememberSaveable { mutableStateOf(true) }
    var revealed by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var showPageTafsir by remember { mutableStateOf(false) }
    // A jump (search, index, widget) briefly lights the target ayah so the eye finds it on the page.
    var flashId by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(flashId) {
        if (flashId != null) {
            kotlinx.coroutines.delay(2600)
            flashId = null
        }
    }
    val pageRecitation = remember { PageRecitation(context, scope) }
    DisposableEffect(Unit) { onDispose { pageRecitation.stop() } }
    // Reading time for the khatmah only runs while the mushaf is on screen.
    DisposableEffect(Unit) {
        viewModel.onMushafVisible(true)
        onDispose { viewModel.onMushafVisible(false) }
    }
    val micPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { granted -> if (!granted) viewModel.showMessage("التسميع بالصوت يحتاج صلاحية الميكروفون") }

    val bookmarkedKeys = (bookmarksState as? FirestoreListState.Success)?.items
        ?.map { "${it.surahNumber}:${it.ayahNumber}" }?.toSet() ?: emptySet()
    val bookmarkedIds = remember(bookmarkedKeys) {
        bookmarkedKeys.mapNotNull { k -> k.split(':').let { p -> p.getOrNull(0)?.toIntOrNull()?.let { s -> p.getOrNull(1)?.toIntOrNull()?.let { a -> MushafIds.of(s, a) } } } }.toSet()
    }
    val playingIds = nowPlaying?.let { setOf(MushafIds.of(it.surah, it.ayah)) } ?: emptySet()
    val selectedIds = (selectedAyah?.let { setOf(MushafIds.of(it.surah, it.ayah)) } ?: emptySet()) + listOfNotNull(flashId)
    val highlightColors = remember(colorHighlights) { colorHighlights.mapValues { Color(it.value.argb) } }
    val mushafColors = remember(palette) { mushafColorsFor(palette) }

    // The King Fahd Complex text and line layout (bundled, loaded once per process).
    val mushafAyahs by produceState<List<MushafAyah>?>(null) { value = MushafQuran.load(context) }
    val ayahsByPage = remember(mushafAyahs) { mushafAyahs?.groupBy { it.page }.orEmpty() }
    val quarterStarts = remember(quranReady) { if (quranReady) viewModel.quarterStarts().map { it.globalNumber }.toSet() else emptySet() }

    val isPageMode = settings.displayMode == MushafDisplayMode.PAGE_BY_PAGE
    // A phone held sideways opens the mushaf like a book: two facing pages.
    val screen = androidx.compose.ui.platform.LocalConfiguration.current
    val openBook = isPageMode && settings.twoPages && !hifzTest && screen.screenWidthDp >= screen.screenHeightDp * 1.25f
    val pagerState = androidx.compose.runtime.key(openBook) {
        val first = (settings.lastPage - 1).coerceIn(0, TOTAL_PAGES - 1)
        val pager = rememberPagerState(initialPage = if (openBook) first / 2 else first) { if (openBook) TOTAL_PAGES / 2 else TOTAL_PAGES }
        remember(pager) { BookState(pager, openBook) }
    }
    var bookBar by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(openBook) {
        viewModel.setOpenBook(openBook)
        onDispose { viewModel.setOpenBook(false) }
    }
    val listState = rememberLazyListState()

    // Reading should never be interrupted by the screen going dark.
    val view = LocalView.current
    DisposableEffect(settings.keepScreenOn, khatmahSession != null) {
        val before = view.keepScreenOn
        if (settings.keepScreenOn || khatmahSession != null) view.keepScreenOn = true
        onDispose { view.keepScreenOn = before }
    }
    // A new page starts a fresh memorisation test (and stops listening to the old page).
    LaunchedEffect(pagerState.settledPage) {
        revealed = emptySet()
        pageRecitation.stop()
    }
    LaunchedEffect(hifzTest) { if (!hifzTest) pageRecitation.stop() }

    fun openRef(surahNo: Int, ayahNo: Int) {
        val v = viewModel.verse(surahNo, ayahNo) ?: return
        selectedAyah = AyahRef(v.surah, v.ayah, v.text, v.page, v.juz)
    }

    fun jumpToVerse(v: QuranVerse) {
        flashId = MushafIds.of(v.surah, v.ayah)
        viewModel.openAyah(v.surah, v.ayah)
        if (isPageMode) scope.launch { pagerState.scrollToPage(v.page - 1) }
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
        AnimatedVisibility(visible = !immersive && !openBook) {
            Column {
                // ---- Header: surah / index + tools ----
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { showIndex = true },
                        shape = RoundedCornerShape(16.dp),
                        color = palette.card,
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, palette.accent.copy(alpha = 0.3f), RoundedCornerShape(16.dp))
                            .testTag("surah_picker")
                    ) {
                        Row(modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "سورة ${surah.nameArabic}",
                                    fontFamily = AmiriFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 20.sp,
                                    color = palette.accent
                                )
                                Text(
                                    if (isPageMode) "صفحة ${arabicNumber(pagerState.currentPage + 1)} • ${surah.revelationType} • ${arabicNumber(surah.ayahCount)} آية"
                                    else "${surah.revelationType} • ${arabicNumber(surah.ayahCount)} آية • الجزء ${arabicNumber(surah.juzNumber)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary
                                )
                            }
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "فهرس المصحف", tint = palette.accent)
                        }
                    }
                    IconButton(onClick = { showSearch = true }, modifier = Modifier.testTag("quran_search")) {
                        Icon(Icons.Default.Search, contentDescription = "البحث في القرآن", tint = palette.accent)
                    }
                    IconButton(onClick = { viewModel.setKhushu(!khushu) }, modifier = Modifier.testTag("khushu_toggle")) {
                        Icon(Icons.Default.Bedtime, contentDescription = "وضع الخشوع", tint = if (khushu) palette.highlight else palette.accent)
                    }
                    IconButton(onClick = { showReadingSettings = true }, modifier = Modifier.testTag("reading_settings")) {
                        Icon(Icons.Default.FormatSize, contentDescription = "إعدادات القراءة", tint = palette.accent)
                    }
                }

                // ---- Mode switch + tools + play ----
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ModeChip("صفحات المصحف", isPageMode, palette) {
                        viewModel.setMushafDisplayMode(MushafDisplayMode.PAGE_BY_PAGE)
                        scope.launch { pagerState.scrollToPage((settings.lastPage - 1).coerceIn(0, TOTAL_PAGES - 1)) }
                    }
                    ModeChip("آية آية", !isPageMode, palette) {
                        hifzTest = false
                        viewModel.setMushafDisplayMode(MushafDisplayMode.AYAH_BY_AYAH)
                    }
                    if (isPageMode) {
                        ModeChip("اختبر حفظك", hifzTest, palette) { hifzTest = !hifzTest; revealed = emptySet() }
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    if (isPageMode) {
                        IconButton(onClick = { showPageTafsir = true }, modifier = Modifier.size(36.dp).testTag("page_tafsir")) {
                            Icon(Icons.Default.MenuBook, contentDescription = "تفسير الصفحة", tint = palette.accent)
                        }
                    }
                    IconButton(onClick = { immersive = true }, modifier = Modifier.size(36.dp).testTag("immersive_toggle")) {
                        Icon(Icons.Default.Fullscreen, contentDescription = "قراءة بملء الشاشة", tint = palette.accent)
                    }
                    Button(
                        onClick = {
                            if (isPageMode) viewModel.playPage(pagerState.currentPage + 1)
                            else viewModel.playFullSurah()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(36.dp).testTag("play_surah")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (isPageMode) "الصفحة" else "السورة", style = MaterialTheme.typography.labelLarge)
                    }
                }

                // On the page view every millimetre goes to the page itself.
                if (!isPageMode) WirdStrip(khatmat, palette) { viewModel.navigate("khatmat") }

                // ---- Tafsir status ----
                if (!isPageMode && settings.showTafsirByDefault) {
                    AnimatedVisibility(visible = tafsirState != TafsirAvailability.READY) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(palette.card)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (tafsirState == TafsirAvailability.LOADING) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.accent)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("جارٍ تحميل ${com.example.i18n.Meanings.nameOr(settings.tafsirSource.arabicName)}…", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            } else {
                                Text(
                                    "التفسير يحتاج اتصالاً بالإنترنت لأول مرة فقط، والآيات متاحة دائماً.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = palette.textSecondary,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = viewModel::retryTafsir) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                                    Text("إعادة المحاولة", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isPageMode && hifzTest) {
            val pageIds = ayahsByPage[pagerState.currentPage + 1].orEmpty().map { it.id }
            HifzTestBar(
                palette = palette,
                revealed = pageIds.count { it in revealed },
                total = pageIds.size,
                hint = hifzHint,
                onRevealNext = { pageIds.firstOrNull { it !in revealed }?.let { revealed = revealed + it } },
                onRevealAll = { revealed = revealed + pageIds },
                onHideAll = { revealed = emptySet() },
                onToggleHint = { hifzHint = !hifzHint },
                onClose = { hifzTest = false },
                reciting = pageRecitation.active,
                onToggleRecite = {
                    if (pageRecitation.active) {
                        pageRecitation.stop()
                    } else if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) !=
                        android.content.pm.PackageManager.PERMISSION_GRANTED
                    ) {
                        micPermission.launch(android.Manifest.permission.RECORD_AUDIO)
                    } else {
                        val pageNo = pagerState.currentPage + 1
                        val verses = viewModel.pageVerses(pageNo)
                        pageRecitation.start(
                            target = { verses.firstOrNull { it.globalNumber !in revealed } },
                            onMatched = { v ->
                                revealed = revealed + v.globalNumber
                                haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                            }
                        )
                    }
                },
                onListenPage = { viewModel.playPageLoop(pagerState.currentPage + 1, 3) }
            )
            RecitationStrip(pageRecitation, palette)
        }

        if (!quranReady || mushafAyahs == null) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            return@Column
        }

        when (settings.displayMode) {
            MushafDisplayMode.AYAH_BY_AYAH -> {
                // Scroll to a requested ayah (search hit, bookmark, last reading position).
                LaunchedEffect(scrollRequest, ayahs) {
                    val target = scrollRequest ?: return@LaunchedEffect
                    val index = ayahs.indexOfFirst { it.numberInSurah == target }
                    if (index >= 0) {
                        listState.scrollToItem(index + 1)
                        viewModel.consumeScrollRequest()
                    }
                }
                // Follow the reciter.
                LaunchedEffect(nowPlaying) {
                    val p = nowPlaying ?: return@LaunchedEffect
                    if (p.surah != surah.number) return@LaunchedEffect
                    val index = ayahs.indexOfFirst { it.numberInSurah == p.ayah }
                    if (index >= 0) listState.animateScrollToItem(index + 1)
                }
                // Remember where the user stopped reading.
                LaunchedEffect(listState, ayahs) {
                    snapshotFlow { listState.firstVisibleItemIndex }
                        .distinctUntilChanged()
                        .debounce(800)
                        .collect { index ->
                            val ayah = ayahs.getOrNull((index - 1).coerceAtLeast(0)) ?: return@collect
                            viewModel.saveReadingPosition(ayah.surahNumber, ayah.numberInSurah)
                        }
                }
                HandsFreePageTurner(enabled = handsFree) {
                    scope.launch { listState.animateScrollBy(listState.layoutInfo.viewportSize.height * 0.8f) }
                }
                LaunchedEffect(autoTurn) {
                    if (autoTurn <= 0) return@LaunchedEffect
                    // Scroll one screen per [autoTurn] seconds, smoothly.
                    while (true) {
                        val step = listState.layoutInfo.viewportSize.height / (autoTurn * 20f)
                        listState.scrollBy(step.coerceAtLeast(1f))
                        kotlinx.coroutines.delay(50)
                    }
                }
                val all = mushafAyahs.orEmpty()
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize().testTag("ayah_list")
                ) {
                    item(key = "header_${surah.number}") {
                        SurahHeaderBanner(surah = surah, palette = palette, colors = mushafColors, onToggleChrome = { immersive = !immersive })
                    }
                    itemsIndexed(ayahs, key = { _, a -> "${a.surahNumber}:${a.numberInSurah}" }) { _, ayah ->
                        val id = MushafIds.of(ayah.surahNumber, ayah.numberInSurah)
                        AyahCard(
                            ayah = ayah,
                            mushafAyah = all.getOrNull(id - 1),
                            fontSize = settings.mushafFontSize,
                            showTafsir = settings.showTafsirByDefault,
                            isPlaying = id in playingIds,
                            isBookmarked = id in bookmarkedIds,
                            highlight = highlightColors[id],
                            palette = palette,
                            colors = mushafColors,
                            tajweed = settings.tajweedColors,
                            naturalMadd = settings.naturalMadd,
                            onClick = { openRef(ayah.surahNumber, ayah.numberInSurah) }
                        )
                    }
                    item(key = "next_${surah.number}") {
                        SurahNavigationRow(
                            current = surah.number,
                            palette = palette,
                            onOpen = { n -> QuranStaticCatalog.allSurahs.firstOrNull { it.number == n }?.let { viewModel.selectSurah(it) } }
                        )
                    }
                }
            }

            MushafDisplayMode.PAGE_BY_PAGE -> {
                // Hands-free: wave over the proximity sensor, or turn automatically every N seconds.
                HandsFreePageTurner(enabled = handsFree) {
                    scope.launch { pagerState.turn(1) }
                }
                LaunchedEffect(autoTurn, pagerState.settledPage) {
                    if (autoTurn <= 0) return@LaunchedEffect
                    kotlinx.coroutines.delay(autoTurn * 1000L)
                    pagerState.turn(1)
                }
                DisposableEffect(Unit) {
                    viewModel.mushafPageVisible = true
                    onDispose { viewModel.mushafPageVisible = false }
                }
                LaunchedEffect(pagerState) {
                    viewModel.pageTurns.collect { d -> pagerState.turn(d) }
                }
                LaunchedEffect(pagerState) {
                    snapshotFlow { pagerState.settledPage }
                        .distinctUntilChanged()
                        .collect { page -> viewModel.onMushafPageChanged(page + 1) }
                }
                // Jump to a requested ayah's page.
                LaunchedEffect(scrollRequest) {
                    val target = scrollRequest ?: return@LaunchedEffect
                    val page = viewModel.pageOf(surah.number, target)
                    if (page != null) {
                        pagerState.scrollToPage(page - 1)
                        flashId = MushafIds.of(surah.number, target)
                    }
                    viewModel.consumeScrollRequest()
                }
                // Follow the reciter across pages.
                LaunchedEffect(nowPlaying) {
                    val p = nowPlaying ?: return@LaunchedEffect
                    val page = viewModel.pageOf(p.surah, p.ayah) ?: return@LaunchedEffect
                    if (!pagerState.shows(page - 1)) pagerState.animateScrollToPage(page - 1)
                }
                val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
                KhatmahSessionStrip(viewModel, palette)
                val sheet: @Composable (Int) -> Unit = { pageIndex ->
                    val pageNo = pageIndex + 1
                    val pageAyahs = ayahsByPage[pageNo].orEmpty()
                    val verses = remember(pageNo, quranReady) { viewModel.pageVerses(pageNo) }
                    val hidden = if (hifzTest) pageAyahs.map { it.id }.filter { it !in revealed }.toSet() else emptySet()
                    MushafPageFrame(
                        pageNumber = pageNo,
                        ayahs = pageAyahs,
                        verses = verses,
                        quarterStarts = quarterStarts,
                        palette = palette,
                        colors = mushafColors,
                        tajweed = settings.tajweedColors,
                        naturalMadd = settings.naturalMadd,
                        playingIds = playingIds,
                        playingWord = playingWord,
                        bookmarkedIds = bookmarkedIds,
                        colorHighlights = highlightColors,
                        selectedIds = selectedIds,
                        hiddenIds = hidden,
                        hintFirstWord = hifzHint,
                        immersive = immersive || openBook,
                        openBook = openBook,
                        onAyahTap = { a ->
                            if (a.id in hidden) revealed = revealed + a.id else openRef(a.surah, a.number)
                        },
                        onAyahLongPress = { a -> openRef(a.surah, a.number) },
                        onTajweedTap = if (settings.tajweedColors) { hit -> tajweedHit = hit } else null,
                        onToggleChrome = { if (openBook) bookBar = !bookBar else immersive = !immersive }
                    )
                }
                val bender = remember(rtl) { if (rtl) SheetBender.create(context) else null }
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (openBook) {
                        val drawn = remember { DrawnPages() }
                        HorizontalPager(
                            state = pagerState.pager,
                            // The proportions of a printed copy lying open; the rest is the table under it.
                            modifier = Modifier.aspectRatio(1.68f, matchHeightConstraintsFirst = true).holdsSheet(pagerState).testTag("mushaf_open_book"),
                            beyondViewportPageCount = 1,
                            key = { it }
                        ) { index -> OpenBook(pagerState, index, drawn, bender, mushafColors.paper, sheet) }
                        androidx.compose.animation.AnimatedVisibility(visible = bookBar, modifier = Modifier.align(Alignment.TopCenter)) {
                            OpenBookBar(
                                page = pagerState.currentPage + 1,
                                palette = palette,
                                onIndex = { showIndex = true },
                                onPlay = { viewModel.playPage(pagerState.currentPage + 1) },
                                onStop = if (nowPlaying != null) viewModel::stopAudioPlayback else null,
                                onSearch = { showSearch = true },
                                onSettings = { showReadingSettings = true },
                                onOnePage = { bookBar = false; viewModel.setTwoPages(false) }
                            )
                        }
                    } else {
                        HorizontalPager(
                            state = pagerState.pager,
                            modifier = Modifier.fillMaxSize().holdsSheet(pagerState).testTag("mushaf_pager"),
                            beyondViewportPageCount = 1,
                            key = { it }
                        ) { pageIndex ->
                            // Only flips when the sheet being turned changes, not on every frame of the drag.
                            val onTop by remember(pagerState, pageIndex) {
                                androidx.compose.runtime.derivedStateOf { pagerState.turned(pageIndex) >= -0.001f }
                            }
                            val turn = if (bender != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                                Modifier.rollingSheet(pagerState, pageIndex, onTop, bender, mushafColors.paper)
                            } else {
                                Modifier.bookPageTurn(pagerState.pager, pageIndex, rtl, onTop)
                            }
                            Box(Modifier.fillMaxSize().then(turn)) { sheet(pageIndex) }
                        }
                    }
                }
                AnimatedVisibility(visible = !immersive && !openBook) {
                    PageScrubber(
                        currentPage = pagerState.currentPage + 1,
                        palette = palette,
                        pageInfo = { p -> viewModel.pageVerses(p).firstOrNull() },
                        onJump = { p -> scope.launch { pagerState.scrollToPage(p - 1) } }
                    )
                }
            }
        }
    }

    // ---- Sheets ----
    if (showIndex) {
        MushafIndexSheet(
            viewModel = viewModel,
            palette = palette,
            currentSurah = surah.number,
            currentPage = if (isPageMode) pagerState.currentPage + 1 else settings.lastPage,
            highlights = colorHighlights,
            onDismiss = { showIndex = false },
            onOpenVerse = { v ->
                showIndex = false
                jumpToVerse(v)
            },
            onOpenPage = { p ->
                showIndex = false
                if (isPageMode) scope.launch { pagerState.scrollToPage(p - 1) } else viewModel.openPage(p)
            }
        )
    }

    if (showSearch) {
        QuranSearchSheet(
            viewModel = viewModel,
            palette = palette,
            onDismiss = { showSearch = false },
            onOpen = { verse ->
                showSearch = false
                jumpToVerse(verse)
            }
        )
    }

    if (showPageTafsir) {
        PageTafsirSheet(
            viewModel = viewModel,
            palette = palette,
            page = pagerState.currentPage + 1,
            tafsirName = com.example.i18n.Meanings.nameOr(settings.tafsirSource.arabicName),
            onOpenAyah = { v ->
                showPageTafsir = false
                openRef(v.surah, v.ayah)
            },
            onDismiss = { showPageTafsir = false }
        )
    }

    if (showReadingSettings) {
        ReadingSettingsSheet(viewModel = viewModel, palette = palette, onDismiss = { showReadingSettings = false })
    }

    tajweedHit?.let { hit ->
        TajweedRuleSheet(
            hit = hit,
            colors = mushafColors,
            palette = palette,
            onOpenAyah = {
                tajweedHit = null
                openRef(hit.ayah.surah, hit.ayah.number)
            },
            onDismiss = { tajweedHit = null }
        )
    }

    selectedAyah?.let { ref ->
        AyahActionSheet(
            ref = ref,
            viewModel = viewModel,
            palette = palette,
            mushafAyah = mushafAyahs?.getOrNull(MushafIds.of(ref.surah, ref.ayah) - 1),
            colors = mushafColors,
            isBookmarked = "${ref.surah}:${ref.ayah}" in bookmarkedKeys,
            highlight = colorHighlights[MushafIds.of(ref.surah, ref.ayah)],
            onHighlight = { c -> highlightStore.set(MushafIds.of(ref.surah, ref.ayah), c) },
            onDismiss = { selectedAyah = null },
            onAskAi = { name ->
                selectedAyah = null
                onAskAi(name, ref.ayah, ref.text)
            }
        )
    }
}

/** The few controls of the open book, over the page only while they are wanted. */
@Composable
private fun OpenBookBar(
    page: Int,
    palette: NoorPalette,
    onIndex: () -> Unit,
    onPlay: () -> Unit,
    onStop: (() -> Unit)?,
    onSearch: () -> Unit,
    onSettings: () -> Unit,
    onOnePage: () -> Unit
) {
    Surface(shape = RoundedCornerShape(24.dp), color = palette.card, shadowElevation = 8.dp, modifier = Modifier.padding(8.dp).testTag("open_book_bar")) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 12.dp)) {
            TextButton(onClick = onIndex) {
                Text("صفحة ${arabicNumber(page)} و${arabicNumber(page + 1)}", color = palette.accent, style = MaterialTheme.typography.labelLarge)
            }
            IconButton(onClick = onStop ?: onPlay) {
                Icon(
                    if (onStop != null) Icons.Default.Close else Icons.Default.PlayArrow,
                    contentDescription = if (onStop != null) "إيقاف التلاوة" else "استمع للصفحة",
                    tint = palette.accent
                )
            }
            IconButton(onClick = onSearch) { Icon(Icons.Default.Search, contentDescription = "بحث", tint = palette.accent) }
            IconButton(onClick = onSettings) { Icon(Icons.Default.FormatSize, contentDescription = "إعدادات القراءة", tint = palette.accent) }
            TextButton(onClick = onOnePage, modifier = Modifier.testTag("one_page")) {
                Text("صفحة واحدة", color = palette.accent, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, palette: NoorPalette, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = palette.accent.copy(alpha = 0.2f),
            selectedLabelColor = palette.accent,
            labelColor = palette.textSecondary
        )
    )
}

/** Ornamented surah title with basmala, used on top of every surah in ayah-by-ayah mode. */
@Composable
private fun SurahHeaderBanner(surah: SurahMeta, palette: NoorPalette, colors: MushafColors, onToggleChrome: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleChrome)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(
                    Brush.horizontalGradient(
                        listOf(palette.accent.copy(alpha = 0.10f), palette.accent.copy(alpha = 0.28f), palette.accent.copy(alpha = 0.10f))
                    )
                )
                .border(1.dp, palette.accent.copy(alpha = 0.55f), RoundedCornerShape(18.dp))
                .padding(vertical = 10.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("سُورَةُ ${surah.nameArabic}", fontFamily = MushafFont, fontSize = 26.sp, color = palette.accent)
                Text(
                    "${surah.revelationType} • ${arabicNumber(surah.ayahCount)} آية • تبدأ في الصفحة ${arabicNumber(surah.startPage)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = palette.textSecondary
                )
            }
        }
        if (surah.number != 1 && surah.number != 9) {
            Text(
                MUSHAF_BASMALA,
                fontFamily = MushafFont,
                fontSize = 26.sp,
                color = palette.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 10.dp)
            )
        }
    }
}

@Composable
private fun AyahCard(
    ayah: AyahItem,
    mushafAyah: MushafAyah?,
    fontSize: Float,
    showTafsir: Boolean,
    isPlaying: Boolean,
    isBookmarked: Boolean,
    highlight: Color? = null,
    palette: NoorPalette,
    colors: MushafColors,
    tajweed: Boolean,
    naturalMadd: Boolean,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(
        when {
            isPlaying -> palette.highlight.copy(alpha = 0.14f)
            highlight != null -> highlight.copy(alpha = 0.18f).compositeOver(palette.card)
            else -> palette.card
        },
        label = "ayahBg"
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .border(
                width = if (isPlaying) 1.5.dp else 1.dp,
                color = if (isPlaying) palette.highlight.copy(alpha = 0.7f) else palette.accent.copy(alpha = 0.18f),
                shape = RoundedCornerShape(18.dp)
            )
            .clickable(onClick = onClick)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AyahNumberBadge(ayah.numberInSurah, palette)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                "صفحة ${arabicNumber(ayah.page)} • جزء ${arabicNumber(ayah.juz)}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
            if (ayah.sajda) {
                Spacer(modifier = Modifier.width(6.dp))
                Pill("۩ سجدة", emphasized = true)
            }
            Spacer(modifier = Modifier.weight(1f))
            if (isBookmarked) Icon(Icons.Default.Bookmark, contentDescription = "محفوظة", tint = palette.accent, modifier = Modifier.size(18.dp))
        }
        if (mushafAyah != null) {
            // Same King Fahd Complex font, rosettes and 26-rule tajweed as the printed page.
            QuranText(
                ayahs = listOf(mushafAyah),
                fontSize = fontSize.sp,
                tajweed = tajweed,
                naturalMadd = naturalMadd,
                colors = colors.copy(ink = palette.text, marker = palette.accent),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                onAyahClick = { onClick() }
            )
        } else {
            Text(
                text = ayah.textUthmani + " " + ArabicText.ayahMarker(ayah.numberInSurah),
                style = quranTextStyle(fontSize),
                color = palette.text,
                textAlign = TextAlign.Justify,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }
        if (showTafsir && ayah.tafsir != null) {
            HorizontalDivider(color = palette.accent.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 8.dp))
            Text(
                ayah.tafsir,
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }
    }
}

/** End of a surah in ayah-by-ayah mode: carry straight on to the next one (or back). */
@Composable
private fun SurahNavigationRow(current: Int, palette: NoorPalette, onOpen: (Int) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (current > 1) {
            val prev = QuranStaticCatalog.allSurahs[current - 2]
            OutlinedButton(onClick = { onOpen(current - 1) }, modifier = Modifier.weight(1f)) {
                Text("السابقة: ${prev.nameArabic}", color = palette.accent, maxLines = 1)
            }
        }
        if (current < 114) {
            val next = QuranStaticCatalog.allSurahs[current]
            Button(
                onClick = { onOpen(current + 1) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                modifier = Modifier.weight(1f).testTag("next_surah")
            ) { Text("التالية: ${next.nameArabic}", maxLines = 1) }
        }
    }
}

@Composable
private fun AyahNumberBadge(number: Int, palette: NoorPalette) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .border(1.5.dp, palette.accent, CircleShape)
            .background(palette.accent.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) {
        Text(arabicNumber(number), style = MaterialTheme.typography.labelMedium, color = palette.accent)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuranSearchSheet(viewModel: NoorMainViewModel, palette: NoorPalette, onDismiss: () -> Unit, onOpen: (QuranVerse) -> Unit) {
    var query by remember { mutableStateOf("") }
    var byMeaning by remember { mutableStateOf(false) }
    val results by viewModel.searchResults.collectAsState()
    val semantic by viewModel.semantic.collectAsState()
    ModalBottomSheet(
        onDismissRequest = { viewModel.search(""); viewModel.clearMeaningSearch(); onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.surface
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("البحث في القرآن الكريم", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.accent)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                ModeChip("بالكلمة", !byMeaning, palette) { byMeaning = false; viewModel.clearMeaningSearch(); viewModel.search(query) }
                ModeChip("✨ بالمعنى", byMeaning, palette) { byMeaning = true; viewModel.search("") }
            }
            Text(
                if (byMeaning) "اكتب موضوعاً أو سؤالاً مثل: الصبر على البلاء، بر الوالدين، آيات الرزق… ثم اضغط بحث"
                else "ابحث بأي كلمة بدون تشكيل، يعمل بدون إنترنت",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = 4.dp)
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it; if (!byMeaning) viewModel.search(it) },
                placeholder = { Text(if (byMeaning) "مثال: الأمل بعد الضيق" else "مثال: الحي القيوم") },
                singleLine = true,
                leadingIcon = { Icon(if (byMeaning) Icons.Default.AutoAwesome else Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (byMeaning) {
                        IconButton(onClick = { viewModel.searchByMeaning(query) }, modifier = Modifier.testTag("meaning_search_go")) {
                            Icon(Icons.Default.Search, contentDescription = "بحث")
                        }
                    } else if (query.isNotEmpty()) IconButton(onClick = { query = ""; viewModel.search("") }) {
                        Icon(Icons.Default.Close, contentDescription = "مسح")
                    }
                },
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Search),
                keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { if (byMeaning) viewModel.searchByMeaning(query) }),
                colors = noorFieldColors(palette),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("search_field")
            )
            if (!byMeaning) {
                // "2:255", "٢/٢٥٥" or "البقرة 255" jumps straight to that ayah.
                val reference = remember(query) { parseAyahReference(query) }?.let { (s, a) -> viewModel.verse(s, a) }
                if (reference != null) {
                    val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == reference.surah }?.nameArabic.orEmpty()
                    Button(
                        onClick = { onOpen(reference) },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("search_go_reference")
                    ) { Text("اذهب إلى سورة $name الآية ${arabicNumber(reference.ayah)} (صفحة ${arabicNumber(reference.page)})") }
                }
                if (query.isNotBlank() && reference == null) {
                    val surahCount = results.map { it.surah }.distinct().size
                    Text(
                        when {
                            results.isEmpty() -> "لا توجد نتائج"
                            results.size >= SEARCH_LIMIT -> "أكثر من ${arabicNumber(SEARCH_LIMIT)} نتيجة، حدّد البحث بكلمة أخرى"
                            else -> "${arabicNumber(results.size)} نتيجة في ${arabicNumber(surahCount)} سورة"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent
                    )
                }
                LazyColumn(modifier = Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(results, key = { "${it.surah}:${it.ayah}" }) { v ->
                        SearchResultCard(v, null, palette, highlight = query) { onOpen(v) }
                    }
                }
            } else {
                when (val st = semantic) {
                    NoorMainViewModel.SemanticState.Idle -> Unit
                    NoorMainViewModel.SemanticState.Loading -> Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), color = palette.accent, strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("أبحث في معاني القرآن…", color = palette.textSecondary)
                    }
                    NoorMainViewModel.SemanticState.NoKey -> Text(
                        "البحث بالمعنى يعمل بالمساعد الذكي: أضف مفتاح Gemini أو Grok من شاشة المساعد مرة واحدة.",
                        color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium
                    )
                    is NoorMainViewModel.SemanticState.Error -> Text(st.message, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    is NoorMainViewModel.SemanticState.Ready -> LazyColumn(modifier = Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(st.hits, key = { "${it.verse.surah}:${it.verse.ayah}" }) { h ->
                            SearchResultCard(h.verse, h.why, palette) { onOpen(h.verse) }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

private const val SEARCH_LIMIT = 300

/** Reads "2:255", "٢ ٢٥٥", "2/255" or "البقرة 255" as (surah, ayah); null when it isn't a reference. */
internal fun parseAyahReference(raw: String): Pair<Int, Int>? {
    val q = raw.trim().map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")
    Regex("^(\\d{1,3})\\s*[:/\\s.،,]\\s*(\\d{1,3})$").matchEntire(q)?.let { m ->
        val s = m.groupValues[1].toInt()
        val a = m.groupValues[2].toInt()
        val meta = QuranStaticCatalog.allSurahs.firstOrNull { it.number == s } ?: return null
        return if (a in 1..meta.ayahCount) s to a else null
    }
    Regex("^(.+?)\\s+(\\d{1,3})$").matchEntire(q)?.let { m ->
        val name = ArabicText.normalize(m.groupValues[1]).removePrefix("سوره ").trim()
        if (name.length < 2) return null
        val meta = QuranStaticCatalog.allSurahs.firstOrNull { ArabicText.normalize(it.nameArabic) == name }
            ?: QuranStaticCatalog.allSurahs.firstOrNull { ArabicText.normalize(it.nameArabic).removePrefix("ال") == name.removePrefix("ال") }
            ?: return null
        val a = m.groupValues[2].toInt()
        return if (a in 1..meta.ayahCount) meta.number to a else null
    }
    return null
}

@Composable
private fun SearchResultCard(v: QuranVerse, why: String?, palette: NoorPalette, highlight: String? = null, onClick: () -> Unit) {
    val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == v.surah }?.nameArabic.orEmpty()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(palette.card)
            .clickable(onClick = onClick)
            .padding(12.dp)
    ) {
        Text("$name • الآية ${arabicNumber(v.ayah)}", style = MaterialTheme.typography.labelMedium, color = palette.accent)
        val tokens = remember(highlight) { highlight?.let { ArabicText.normalize(it).split(' ').filter { t -> t.length >= 2 } }.orEmpty() }
        val shown = remember(v, tokens) {
            buildAnnotatedString {
                v.text.split(' ').forEachIndexed { i, w ->
                    if (i > 0) append(' ')
                    val n = ArabicText.normalize(w)
                    if (tokens.isNotEmpty() && tokens.any { n.contains(it) }) {
                        withStyle(SpanStyle(color = palette.highlight, fontWeight = FontWeight.Bold)) { append(w) }
                    } else append(w)
                }
            }
        }
        Text(shown, style = quranTextStyle(19f), color = palette.text, maxLines = 3)
        if (!why.isNullOrBlank()) Text(why, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, modifier = Modifier.padding(top = 2.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadingSettingsSheet(viewModel: NoorMainViewModel, palette: NoorPalette, onDismiss: () -> Unit) {
    val settings by viewModel.settings.collectAsState()
    val context = LocalContext.current
    val colors = remember(palette) { mushafColorsFor(palette) }
    val sample by produceState<List<MushafAyah>?>(null) { value = MushafQuran.load(context).let { all -> listOfNotNull(all.getOrNull(MushafIds.of(2, 6) - 1)) } }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = palette.surface) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Text("إعدادات القراءة", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.accent)
            Spacer(modifier = Modifier.height(12.dp))
            Text("حجم خط وضع «آية آية»: ${arabicNumber(settings.mushafFontSize.toInt())}", color = palette.text, style = MaterialTheme.typography.titleSmall)
            Text(
                "صفحات المصحف تأخذ أكبر خط يطابق المطبوع سطراً بسطر تلقائياً.",
                color = palette.textSecondary,
                style = MaterialTheme.typography.bodySmall
            )
            Slider(
                value = settings.mushafFontSize,
                onValueChange = viewModel::setMushafFontSize,
                valueRange = 18f..44f,
                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
                modifier = Modifier.testTag("font_slider")
            )
            Text(
                "ٱلۡحَمۡدُ لِلَّهِ رَبِّ ٱلۡعَٰلَمِينَ",
                fontFamily = MushafFont,
                fontSize = settings.mushafFontSize.sp,
                color = palette.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("صفحتان متقابلتان بالعرض", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text("اقلب الجهاز بالعرض فيُفتح المصحف كالكتاب. أغلقها لتقرأ صفحة واحدة بخط كبير", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = settings.twoPages,
                    onCheckedChange = viewModel::setTwoPages,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent),
                    modifier = Modifier.testTag("two_pages_switch")
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("مصحف التجويد الملوّن", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text("٢٦ حكماً بلون لكل حكم. المس أي حرف ملوّن في الصفحة لترى الحكم وشرحه ومرجعه من التحفة والجزرية", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = settings.tajweedColors,
                    onCheckedChange = viewModel::setTajweedColors,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent),
                    modifier = Modifier.testTag("tajweed_switch")
                )
            }
            if (settings.tajweedColors) {
                sample?.let {
                    QuranText(
                        ayahs = it,
                        fontSize = 24.sp,
                        tajweed = true,
                        naturalMadd = settings.naturalMadd,
                        colors = colors.copy(ink = palette.text, marker = palette.accent),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("تلوين المد الطبيعي أيضاً", color = palette.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    Switch(
                        checked = settings.naturalMadd,
                        onCheckedChange = viewModel::setNaturalMadd,
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                    )
                }
                com.example.mushaf.TajweedLegend(
                    modifier = Modifier.padding(top = 4.dp),
                    colors = colors,
                    includeNaturalMadd = settings.naturalMadd,
                    textColor = palette.textSecondary
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("الشاشة لا تنطفئ أثناء القراءة", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text("تبقى الشاشة مضاءة طالما المصحف مفتوح", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = settings.keepScreenOn,
                    onCheckedChange = viewModel::setKeepScreenOn,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            val khushuOn by viewModel.khushu.collectAsState()
            val handsFreeOn by viewModel.handsFree.collectAsState()
            val autoTurnSec by viewModel.autoTurnSeconds.collectAsState()
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("وضع الخشوع", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text("يكتم كل الإشعارات وقت القراءة (الأذان يفضل شغال) مع إضاءة دافئة والشاشة لا تنطفئ", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = khushuOn, onCheckedChange = viewModel::setKhushu, colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent))
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("تقليب بحركة اليد", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text("مرّر يدك فوق أعلى الشاشة (حساس القرب) فتنقلب الصفحة بدون لمس", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = handsFreeOn, onCheckedChange = viewModel::setHandsFree, colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent), modifier = Modifier.testTag("hands_free"))
            }
            Text("تقليب تلقائي", color = palette.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                listOf(0, 45, 60, 90, 120).forEach { sec ->
                    ModeChip(if (sec == 0) "إيقاف" else "كل ${arabicNumber(sec)} ث", autoTurnSec == sec, palette) { viewModel.setAutoTurn(sec) }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("إظهار التفسير تحت كل آية", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text(com.example.i18n.Meanings.nameOr(settings.tafsirSource.arabicName), color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = settings.showTafsirByDefault,
                    onCheckedChange = viewModel::setShowTafsirByDefault,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text("مصدر التفسير", color = palette.text, style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                com.example.data.prefs.TafsirSource.entries.forEach { src ->
                    ModeChip(src.arabicName.removePrefix("التفسير ").removePrefix("تفسير "), settings.tafsirSource == src && com.example.i18n.Meanings.chosen == null, palette) {
                        viewModel.setTafsirSource(src)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AyahActionSheet(
    ref: AyahRef,
    viewModel: NoorMainViewModel,
    palette: NoorPalette,
    mushafAyah: MushafAyah?,
    colors: MushafColors,
    isBookmarked: Boolean,
    highlight: com.example.data.highlights.HighlightColor? = null,
    onHighlight: (com.example.data.highlights.HighlightColor?) -> Unit = {},
    onDismiss: () -> Unit,
    onAskAi: (surahName: String) -> Unit
) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val surahName = QuranStaticCatalog.allSurahs.firstOrNull { it.number == ref.surah }?.nameArabic.orEmpty()
    var tafsir by remember(ref) { mutableStateOf<String?>(null) }
    var tafsirLoading by remember(ref) { mutableStateOf(true) }
    var note by remember(ref) { mutableStateOf("") }
    var showNoteField by remember(ref) { mutableStateOf(false) }

    LaunchedEffect(ref, settings.tafsirSource, com.example.i18n.Meanings.chosen) {
        tafsirLoading = true
        tafsir = viewModel.tafsirFor(ref.surah, ref.ayah)
        tafsirLoading = false
    }

    val ayahItem = AyahItem(
        surahNumber = ref.surah, numberInSurah = ref.ayah, globalNumber = 0, textUthmani = ref.text,
        page = ref.page, juz = ref.juz, hizbQuarter = 0, sajda = false
    )

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = palette.surface) {
        Column(
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("سورة $surahName • الآية ${arabicNumber(ref.ayah)}", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = palette.accent)
            Text(
                "صفحة ${arabicNumber(ref.page)} • الجزء ${arabicNumber(ref.juz)}",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
            if (mushafAyah != null) {
                QuranText(
                    ayahs = listOf(mushafAyah),
                    fontSize = settings.mushafFontSize.coerceAtMost(32f).sp,
                    tajweed = settings.tajweedColors,
                    naturalMadd = settings.naturalMadd,
                    colors = colors.copy(ink = palette.text, marker = palette.accent),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
            } else {
                Text(
                    tajweedString(ref.text + " " + ArabicText.ayahMarker(ref.ayah), settings.tajweedColors),
                    style = quranTextStyle(settings.mushafFontSize),
                    color = palette.text,
                    textAlign = TextAlign.Justify,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                ActionButton("استماع", Icons.Default.PlayArrow, palette, Modifier.weight(1f)) {
                    viewModel.openAyah(ref.surah, ref.ayah)
                    viewModel.playAyah(ayahItem)
                }
                ActionButton(if (isBookmarked) "محفوظة" else "حفظ", if (isBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder, palette, Modifier.weight(1f)) {
                    if (!isBookmarked) showNoteField = true
                }
                ActionButton("مشاركة", Icons.Default.Share, palette, Modifier.weight(1f)) {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_TEXT, "﴿${ref.text}﴾\n[سورة $surahName: ${ref.ayah}]\n— من تطبيق نور المرتل")
                    }
                    context.startActivity(Intent.createChooser(share, "مشاركة الآية"))
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                ActionButton("استمع من هنا", Icons.Default.PlayArrow, palette, Modifier.weight(1f)) {
                    viewModel.playFrom(ref.surah, ref.ayah)
                    onDismiss()
                }
                ActionButton("نسخ", Icons.Default.ContentCopy, palette, Modifier.weight(1f)) {
                    val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                    cm?.setPrimaryClip(android.content.ClipData.newPlainText("آية", "﴿${ref.text}﴾ [$surahName: ${ref.ayah}]"))
                    android.widget.Toast.makeText(context, com.example.i18n.say("تم نسخ الآية"), android.widget.Toast.LENGTH_SHORT).show()
                }
            }
            HighlightPicker(highlight, palette, onHighlight)
            Text("مشاركة كصورة مصممة", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary, modifier = Modifier.padding(top = 10.dp, bottom = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                com.example.share.AyahCardStyle.entries.forEach { style ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(54.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Brush.verticalGradient(listOf(Color(style.top), Color(style.bottom))))
                            .border(1.5.dp, Color(style.accent), RoundedCornerShape(12.dp))
                            .clickable { com.example.share.AyahImageShare.share(context, ref.text, surahName, ref.ayah, style) },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(style.arabicName, color = Color(style.text), style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { onDismiss(); viewModel.makeVideo(ref.surah, ref.ayah) }, modifier = Modifier.fillMaxWidth()) {
                Text("🎬 اعمل فيديو بالآية والتلاوة", color = palette.accent)
            }
            OutlinedButton(onClick = { onAskAi(surahName) }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("تدبّر الآية مع المساعد الذكي", color = palette.accent)
            }
            AnimatedVisibility(visible = showNoteField) {
                Column(modifier = Modifier.padding(top = 8.dp)) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(300) },
                        placeholder = { Text("ملاحظة (اختياري): فائدة، موضع حفظ…") },
                        colors = noorFieldColors(palette),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            viewModel.saveAyahBookmark(ayahItem, note)
                            showNoteField = false
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                    ) { Text("حفظ العلامة") }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.MenuBook, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(com.example.i18n.Meanings.nameOr(settings.tafsirSource.arabicName), style = MaterialTheme.typography.titleSmall, color = palette.accent)
            }
            when {
                tafsirLoading -> CircularProgressIndicator(modifier = Modifier.padding(12.dp).size(22.dp), color = palette.accent, strokeWidth = 2.dp)
                tafsir.isNullOrBlank() -> Text(
                    "التفسير غير متاح الآن. اتصل بالإنترنت مرة واحدة أو حمّل التفسير كاملاً من الإعدادات ليعمل دائماً بدون إنترنت.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textSecondary,
                    modifier = Modifier.padding(top = 6.dp)
                )
                else -> Text(tafsir.orEmpty(), style = MaterialTheme.typography.bodyLarge, color = palette.text, modifier = Modifier.padding(top = 6.dp))
            }
            WordMeaningsSection(ref, viewModel, palette)
            SimilarAyatSection(ref, viewModel, palette, onOpen = { s, a ->
                onDismiss()
                viewModel.openAyah(s, a)
            })
            com.example.ui.library.AyahStudySection(ref.surah, ref.ayah, palette, androidx.lifecycle.viewmodel.compose.viewModel())
        }
    }
}

/** Tap any word of the ayah to see its meaning (explained by the AI with the user's own key, cached afterwards). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WordMeaningsSection(ref: AyahRef, viewModel: NoorMainViewModel, palette: NoorPalette) {
    val scope = rememberCoroutineScope()
    val words = remember(ref) { ref.text.split(' ').filter { w -> w.any { it.code in 0x0621..0x064A || it == 'ٱ' || it == 'ی' } } }
    var state by remember(ref) {
        mutableStateOf<NoorMainViewModel.MeaningsState>(
            viewModel.cachedWordMeanings(ref.surah, ref.ayah)?.let { NoorMainViewModel.MeaningsState.Ready(it) } ?: NoorMainViewModel.MeaningsState.Idle
        )
    }
    var selected by remember(ref) { mutableStateOf(-1) }
    fun load() {
        if (state is NoorMainViewModel.MeaningsState.Loading) return
        state = NoorMainViewModel.MeaningsState.Loading
        scope.launch { state = viewModel.loadWordMeanings(ref.surah, ref.ayah, ref.text) }
    }
    Spacer(modifier = Modifier.height(14.dp))
    Text("معاني الكلمات (اضغط على أي كلمة)", style = MaterialTheme.typography.titleSmall, color = palette.accent)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
        words.forEachIndexed { i, w ->
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (i == selected) palette.accent.copy(alpha = 0.25f) else palette.card)
                    .border(1.dp, palette.accent.copy(alpha = if (i == selected) 0.9f else 0.2f), RoundedCornerShape(10.dp))
                    .clickable {
                        selected = i
                        if (state !is NoorMainViewModel.MeaningsState.Ready) load()
                    }
                    .padding(horizontal = 10.dp, vertical = 4.dp)
            ) { Text(w, fontFamily = QuranFontFamily, fontSize = 19.sp, color = palette.text) }
        }
    }
    when (val st = state) {
        NoorMainViewModel.MeaningsState.Idle -> Unit
        NoorMainViewModel.MeaningsState.Loading -> CircularProgressIndicator(modifier = Modifier.padding(10.dp).size(22.dp), color = palette.accent, strokeWidth = 2.dp)
        NoorMainViewModel.MeaningsState.NoKey -> Text(
            "معاني الكلمات تعمل بالمساعد الذكي: أضف مفتاح Gemini أو Grok المجاني من شاشة المساعد مرة واحدة.",
            style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary, modifier = Modifier.padding(top = 6.dp)
        )
        is NoorMainViewModel.MeaningsState.Error -> Column(modifier = Modifier.padding(top = 6.dp)) {
            Text(st.message, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 4)
            TextButton(onClick = { load() }) { Text("إعادة المحاولة", color = palette.accent) }
        }
        is NoorMainViewModel.MeaningsState.Ready -> {
            val list = st.words
            val pick = when {
                selected < 0 -> null
                list.size == words.size -> list[selected]
                else -> {
                    val target = ArabicText.normalize(words[selected])
                    list.firstOrNull { ArabicText.normalize(it.word) == target }
                        ?: list.firstOrNull { val n = ArabicText.normalize(it.word); n.contains(target) || target.contains(n) }
                        ?: list.getOrNull(selected.coerceAtMost(list.lastIndex))
                }
            }
            if (pick != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.accent.copy(alpha = 0.1f))
                        .padding(12.dp)
                ) {
                    Text(pick.word, fontFamily = QuranFontFamily, fontSize = 22.sp, color = palette.accent)
                    Text(pick.meaning, style = MaterialTheme.typography.bodyLarge, color = palette.text)
                }
            } else {
                Text("اختر كلمة لعرض معناها", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

/** Mutashabihat: ayat with nearly identical wording, a classic stumbling point when memorising. */
@Composable
private fun SimilarAyatSection(ref: AyahRef, viewModel: NoorMainViewModel, palette: NoorPalette, onOpen: (Int, Int) -> Unit) {
    var similar by remember(ref) { mutableStateOf<List<com.example.data.quran.QuranVerse>?>(null) }
    LaunchedEffect(ref) { similar = viewModel.similarAyat(ref.surah, ref.ayah) }
    Spacer(modifier = Modifier.height(14.dp))
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text("آيات متشابهة (للحُفّاظ)", style = MaterialTheme.typography.titleSmall, color = palette.accent, modifier = Modifier.weight(1f))
        Text(
            "الفروق ملوّنة ←",
            style = MaterialTheme.typography.labelMedium,
            color = palette.accent,
            modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable {
                viewModel.saveReadingPosition(ref.surah, ref.ayah)
                viewModel.navigate("mutashabihat")
            }.padding(6.dp)
        )
    }
    val list = similar
    when {
        list == null -> CircularProgressIndicator(modifier = Modifier.padding(12.dp).size(22.dp), color = palette.accent, strokeWidth = 2.dp)
        list.isEmpty() -> Text("لا توجد آيات شديدة الشبه بهذه الآية.", style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary, modifier = Modifier.padding(top = 4.dp))
        else -> list.forEach { v ->
            val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == v.surah }?.nameArabic.orEmpty()
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.card)
                    .clickable { onOpen(v.surah, v.ayah) }
                    .padding(10.dp)
            ) {
                Text("$name • ${arabicNumber(v.ayah)} • صفحة ${arabicNumber(v.page)}", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                Text(v.text, fontFamily = AmiriFontFamily, fontSize = 17.sp, color = palette.text, maxLines = 3)
            }
        }
    }
}

@Composable
private fun ActionButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, palette: NoorPalette, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = palette.accent)
        Text(label, style = MaterialTheme.typography.labelMedium, color = palette.text)
    }
}

@Composable
internal fun noorFieldColors(palette: NoorPalette) = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = palette.accent,
    unfocusedBorderColor = palette.accent.copy(alpha = 0.3f),
    focusedTextColor = palette.text,
    unfocusedTextColor = palette.text,
    cursorColor = palette.accent,
    focusedLeadingIconColor = palette.accent,
    unfocusedLeadingIconColor = palette.textSecondary,
    focusedPlaceholderColor = palette.textSecondary,
    unfocusedPlaceholderColor = palette.textSecondary.copy(alpha = 0.7f)
)


/** Proximity-sensor "wave" detector: near then far within 1.5 s turns the page. */
@Composable
private fun HandsFreePageTurner(enabled: Boolean, onWave: () -> Unit) {
    val context = LocalContext.current
    val latest = androidx.compose.runtime.rememberUpdatedState(onWave)
    androidx.compose.runtime.DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(android.hardware.SensorManager::class.java)
        val sensor = sm?.getDefaultSensor(android.hardware.Sensor.TYPE_PROXIMITY)
        var nearAt = 0L
        var lastWave = 0L
        val listener = object : android.hardware.SensorEventListener {
            override fun onSensorChanged(event: android.hardware.SensorEvent) {
                val near = event.values[0] < (sensor?.maximumRange ?: 5f).coerceAtMost(5f)
                val now = System.currentTimeMillis()
                if (near) nearAt = now
                else if (nearAt > 0 && now - nearAt < 1500 && now - lastWave > 1200) {
                    lastWave = now
                    nearAt = 0
                    latest.value()
                }
            }
            override fun onAccuracyChanged(sensor: android.hardware.Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, android.hardware.SensorManager.SENSOR_DELAY_UI)
        onDispose { sm?.unregisterListener(listener) }
    }
}

/**
 * Turns pages like a held mushaf instead of sliding them: the page being turned lifts and swings
 * around the binding edge while the next page waits underneath, darkened by its shadow.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
private fun Modifier.bookPageTurn(state: androidx.compose.foundation.pager.PagerState, pageIndex: Int, rtl: Boolean, onTop: Boolean): Modifier = this
    .zIndex(if (onTop) 1f else 0f)
    .graphicsLayer {
        // 0 = resting; (0,1] = this (earlier) page is being turned away; [-1,0) = this page lies underneath.
        val o = (state.currentPage - pageIndex) + state.currentPageOffsetFraction
        val w = size.width
        // Cancel the pager's slide so the pages stay stacked in place.
        translationX = if (rtl) -o * w else o * w
        // Pages that are fully turned away or fully covered are not drawn at all.
        alpha = if (o >= 0.999f || o <= -0.999f) 0f else 1f
        if (o > 0f) {
            val t = o.coerceIn(0f, 1f)
            cameraDistance = 14f * density
            // The binding of a right-to-left mushaf is on the right edge of the page.
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (rtl) 1f else 0f, 0.5f)
            rotationY = (if (rtl) 1f else -1f) * 90f * t
            // Bend: the free edge drops a little as it lifts.
            scaleY = 1f - 0.03f * kotlin.math.sin(t * Math.PI.toFloat())
        } else {
            rotationY = 0f
            scaleY = 1f
        }
    }
    .drawWithContent {
        drawContent()
        val o = (state.currentPage - pageIndex) + state.currentPageOffsetFraction
        if (o > 0.001f) {
            // The turning sheet catches less light as it rises.
            val t = o.coerceIn(0f, 1f)
            drawRect(
                Brush.horizontalGradient(
                    0f to Color.Black.copy(alpha = 0.05f + 0.35f * t),
                    1f to Color.Black.copy(alpha = 0.02f + 0.12f * t),
                    startX = if (rtl) 0f else size.width,
                    endX = if (rtl) size.width else 0f
                )
            )
        } else if (o < -0.001f) {
            // The page underneath is in the shadow of the one being turned.
            val t = (-o).coerceIn(0f, 1f)
            drawRect(Color.Black.copy(alpha = 0.28f * t))
        }
    }
