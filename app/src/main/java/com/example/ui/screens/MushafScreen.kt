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
import androidx.compose.foundation.text.ClickableText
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
import androidx.compose.material3.Icon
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
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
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
private const val BASMALA = "بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ"

/** Opens one ayah in the action sheet (tafsir, play, bookmark, share, AI). */
private data class AyahRef(val surah: Int, val ayah: Int, val text: String, val page: Int, val juz: Int)

@OptIn(ExperimentalMaterial3Api::class, kotlinx.coroutines.FlowPreview::class)
@Composable
fun MushafScreen(
    viewModel: NoorMainViewModel,
    onAskAi: (surahName: String, ayahNumber: Int, text: String) -> Unit
) {
    val palette = LocalNoorPalette.current
    val settings by viewModel.settings.collectAsState()
    val quranReady by viewModel.quranReady.collectAsState()
    val surah by viewModel.selectedSurah.collectAsState()
    val ayahs by viewModel.ayahs.collectAsState()
    val tafsirState by viewModel.tafsirAvailability.collectAsState()
    val scrollRequest by viewModel.scrollToAyah.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val bookmarksState by viewModel.bookmarksState.collectAsState()
    val khushu by viewModel.khushu.collectAsState()
    val handsFree by viewModel.handsFree.collectAsState()
    val autoTurn by viewModel.autoTurnSeconds.collectAsState()
    val scope = rememberCoroutineScope()

    var showSurahPicker by remember { mutableStateOf(false) }
    var showSearch by remember { mutableStateOf(false) }
    var showReadingSettings by remember { mutableStateOf(false) }
    var selectedAyah by remember { mutableStateOf<AyahRef?>(null) }

    val bookmarkedKeys = (bookmarksState as? FirestoreListState.Success)?.items
        ?.map { "${it.surahNumber}:${it.ayahNumber}" }?.toSet() ?: emptySet()

    val pagerState = rememberPagerState(initialPage = (settings.lastPage - 1).coerceIn(0, TOTAL_PAGES - 1)) { TOTAL_PAGES }
    val listState = rememberLazyListState()

    Column(modifier = Modifier.fillMaxSize().background(palette.background)) {
        // ---- Header: surah selector + tools ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                onClick = { showSurahPicker = true },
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
                            "${surah.revelationType} • ${arabicNumber(surah.ayahCount)} آية • الجزء ${arabicNumber(surah.juzNumber)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textSecondary
                        )
                    }
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "اختيار السورة", tint = palette.accent)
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

        // ---- Mode switch + play ----
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ModeChip("آية آية", settings.displayMode == MushafDisplayMode.AYAH_BY_AYAH, palette) {
                viewModel.setMushafDisplayMode(MushafDisplayMode.AYAH_BY_AYAH)
            }
            ModeChip("صفحات المصحف", settings.displayMode == MushafDisplayMode.PAGE_BY_PAGE, palette) {
                viewModel.setMushafDisplayMode(MushafDisplayMode.PAGE_BY_PAGE)
                scope.launch { pagerState.scrollToPage((settings.lastPage - 1).coerceIn(0, TOTAL_PAGES - 1)) }
            }
            Spacer(modifier = Modifier.weight(1f))
            Button(
                onClick = {
                    if (settings.displayMode == MushafDisplayMode.PAGE_BY_PAGE) viewModel.playPage(pagerState.currentPage + 1)
                    else viewModel.playFullSurah()
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 4.dp),
                modifier = Modifier.height(36.dp).testTag("play_surah")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(if (settings.displayMode == MushafDisplayMode.PAGE_BY_PAGE) "استمع للصفحة" else "استمع للسورة", style = MaterialTheme.typography.labelLarge)
            }
        }

        // ---- Tafsir status ----
        if (settings.displayMode == MushafDisplayMode.AYAH_BY_AYAH && settings.showTafsirByDefault) {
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
                        Text("جارٍ تحميل ${settings.tafsirSource.arabicName}…", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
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

        if (!quranReady) {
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
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize().testTag("ayah_list")
                ) {
                    item(key = "header_${surah.number}") {
                        SurahHeaderBanner(surah = surah, palette = palette)
                    }
                    itemsIndexed(ayahs, key = { _, a -> "${a.surahNumber}:${a.numberInSurah}" }) { _, ayah ->
                        val isPlayingAyah = nowPlaying?.let { it.surah == ayah.surahNumber && it.ayah == ayah.numberInSurah } == true
                        AyahCard(
                            ayah = ayah,
                            fontSize = settings.mushafFontSize,
                            showTafsir = settings.showTafsirByDefault,
                            isPlaying = isPlayingAyah,
                            isBookmarked = "${ayah.surahNumber}:${ayah.numberInSurah}" in bookmarkedKeys,
                            palette = palette,
                            tajweed = settings.tajweedColors,
                            onClick = {
                                selectedAyah = AyahRef(ayah.surahNumber, ayah.numberInSurah, ayah.textUthmani, ayah.page, ayah.juz)
                            }
                        )
                    }
                }
            }

            MushafDisplayMode.PAGE_BY_PAGE -> {
                // Hands-free: wave over the proximity sensor, or turn automatically every N seconds.
                HandsFreePageTurner(enabled = handsFree) {
                    scope.launch { if (pagerState.currentPage < TOTAL_PAGES - 1) pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                }
                LaunchedEffect(autoTurn, pagerState.settledPage) {
                    if (autoTurn <= 0) return@LaunchedEffect
                    kotlinx.coroutines.delay(autoTurn * 1000L)
                    if (pagerState.currentPage < TOTAL_PAGES - 1) pagerState.animateScrollToPage(pagerState.currentPage + 1)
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
                    if (page != null) pagerState.scrollToPage(page - 1)
                    viewModel.consumeScrollRequest()
                }
                // Follow the reciter across pages.
                LaunchedEffect(nowPlaying) {
                    val p = nowPlaying ?: return@LaunchedEffect
                    val page = viewModel.pageOf(p.surah, p.ayah) ?: return@LaunchedEffect
                    if (page - 1 != pagerState.currentPage) pagerState.animateScrollToPage(page - 1)
                }
                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier.fillMaxSize().testTag("mushaf_pager"),
                    beyondViewportPageCount = 1
                ) { pageIndex ->
                    val verses = remember(pageIndex) { viewModel.pageVerses(pageIndex + 1) }
                    MushafPage(
                        pageNumber = pageIndex + 1,
                        verses = verses,
                        fontSize = settings.mushafFontSize,
                        playing = nowPlaying?.let { it.surah to it.ayah },
                        palette = palette,
                        tajweed = settings.tajweedColors,
                        onAyahTap = { v -> selectedAyah = AyahRef(v.surah, v.ayah, v.text, v.page, v.juz) }
                    )
                }
            }
        }
    }

    // ---- Sheets ----
    if (showSurahPicker) {
        SurahPickerSheet(
            palette = palette,
            onDismiss = { showSurahPicker = false },
            onSelect = { meta ->
                showSurahPicker = false
                viewModel.selectSurah(meta)
                if (settings.displayMode == MushafDisplayMode.PAGE_BY_PAGE) {
                    scope.launch { pagerState.scrollToPage(meta.startPage - 1) }
                }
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
                viewModel.openAyah(verse.surah, verse.ayah)
                if (settings.displayMode == MushafDisplayMode.PAGE_BY_PAGE) {
                    scope.launch { pagerState.scrollToPage(verse.page - 1) }
                }
            }
        )
    }

    if (showReadingSettings) {
        ReadingSettingsSheet(viewModel = viewModel, palette = palette, onDismiss = { showReadingSettings = false })
    }

    selectedAyah?.let { ref ->
        AyahActionSheet(
            ref = ref,
            viewModel = viewModel,
            palette = palette,
            isBookmarked = "${ref.surah}:${ref.ayah}" in bookmarkedKeys,
            onDismiss = { selectedAyah = null },
            onAskAi = { name ->
                selectedAyah = null
                onAskAi(name, ref.ayah, ref.text)
            }
        )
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

/** Ornamented surah title with basmala, used on top of every surah. */
@Composable
private fun SurahHeaderBanner(surah: SurahMeta, palette: NoorPalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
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
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("۞", color = palette.accent, fontSize = 18.sp)
                Spacer(modifier = Modifier.width(12.dp))
                Text(
                    "سورة ${surah.nameArabic}",
                    fontFamily = AmiriFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    color = palette.accent
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text("۞", color = palette.accent, fontSize = 18.sp)
            }
        }
        if (surah.number != 1 && surah.number != 9) {
            Text(
                BASMALA,
                style = quranTextStyle(24f),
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
    fontSize: Float,
    showTafsir: Boolean,
    isPlaying: Boolean,
    isBookmarked: Boolean,
    palette: NoorPalette,
    tajweed: Boolean = false,
    onClick: () -> Unit
) {
    val bg by animateColorAsState(if (isPlaying) palette.highlight.copy(alpha = 0.14f) else palette.card, label = "ayahBg")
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
        Text(
            text = tajweedString(ayah.textUthmani + " " + ArabicText.ayahMarker(ayah.numberInSurah), tajweed),
            style = quranTextStyle(fontSize),
            color = palette.text,
            textAlign = TextAlign.Justify,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
        )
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

/** One page of the 604-page Madani mushaf, drawn as continuous text with ayah markers. */
@Suppress("DEPRECATION")
@Composable
private fun MushafPage(
    pageNumber: Int,
    verses: List<QuranVerse>,
    fontSize: Float,
    playing: Pair<Int, Int>?,
    palette: NoorPalette,
    tajweed: Boolean = false,
    onAyahTap: (QuranVerse) -> Unit
) {
    val first = verses.firstOrNull()
    val surahName = first?.let { v -> QuranStaticCatalog.allSurahs.firstOrNull { it.number == v.surah }?.nameArabic }.orEmpty()
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.mushafPage)
            .border(2.dp, palette.mushafBorder, RoundedCornerShape(14.dp))
            .padding(4.dp)
            .border(0.7.dp, palette.mushafBorder.copy(alpha = 0.6f), RoundedCornerShape(11.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Text("سورة $surahName", fontFamily = AmiriFontFamily, fontSize = 14.sp, color = palette.mushafMarker)
                Spacer(modifier = Modifier.weight(1f))
                Text("الجزء ${arabicNumber(first?.juz ?: 1)}", fontFamily = AmiriFontFamily, fontSize = 14.sp, color = palette.mushafMarker)
            }
            Spacer(modifier = Modifier.height(6.dp))

            // Split the page into runs: a new run starts at each surah opening.
            val runs = mutableListOf<MutableList<QuranVerse>>()
            verses.forEach { v ->
                if (runs.isEmpty() || v.ayah == 1) runs.add(mutableListOf(v)) else runs.last().add(v)
            }
            runs.forEach { run ->
                val head = run.first()
                if (head.ayah == 1) {
                    val meta = QuranStaticCatalog.allSurahs.firstOrNull { it.number == head.surah }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.mushafBorder.copy(alpha = 0.18f))
                            .border(1.dp, palette.mushafBorder, RoundedCornerShape(10.dp))
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "سورة ${meta?.nameArabic.orEmpty()}",
                            fontFamily = AmiriFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp,
                            color = palette.mushafInk
                        )
                    }
                    if (head.surah != 1 && head.surah != 9) {
                        Text(
                            BASMALA,
                            style = quranTextStyle(fontSize * 0.9f),
                            color = palette.mushafInk,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                val ranges = mutableListOf<Triple<Int, Int, QuranVerse>>()
                val annotated = buildAnnotatedString {
                    run.forEach { v ->
                        val start = length
                        val isPlaying = playing?.first == v.surah && playing.second == v.ayah
                        appendTajweed(v.text, tajweed, if (isPlaying) SpanStyle(background = palette.highlight.copy(alpha = 0.28f)) else null)
                        append(" ")
                        withStyle(SpanStyle(color = palette.mushafMarker)) { append(ArabicText.ayahMarker(v.ayah)) }
                        append(" ")
                        ranges.add(Triple(start, length, v))
                    }
                }
                ClickableText(
                    text = annotated,
                    style = quranTextStyle(fontSize).copy(color = palette.mushafInk, textAlign = TextAlign.Justify),
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { offset ->
                        ranges.firstOrNull { offset >= it.first && offset < it.second }?.let { onAyahTap(it.third) }
                    }
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                arabicNumber(pageNumber),
                fontFamily = AmiriFontFamily,
                fontSize = 15.sp,
                color = palette.mushafMarker,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SurahPickerSheet(palette: NoorPalette, onDismiss: () -> Unit, onSelect: (SurahMeta) -> Unit) {
    var query by remember { mutableStateOf("") }
    val normalized = ArabicText.normalize(query)
    val filtered = QuranStaticCatalog.allSurahs.filter {
        query.isBlank() || ArabicText.normalize(it.nameArabic).contains(normalized) ||
            it.nameEnglish.contains(query, ignoreCase = true) || it.number.toString() == query.trim()
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = palette.surface) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("فهرس السور", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.accent)
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("ابحث باسم السورة أو رقمها") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                colors = noorFieldColors(palette),
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            LazyColumn(modifier = Modifier.heightIn(max = 520.dp)) {
                items(filtered, key = { it.number }) { s ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(s) }
                            .padding(vertical = 10.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AyahNumberBadge(s.number, palette)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(s.nameArabic, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = palette.text)
                            Text("${s.revelationType} • ${arabicNumber(s.ayahCount)} آية", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                        }
                        Text("ص ${arabicNumber(s.startPage)}", style = MaterialTheme.typography.labelMedium, color = palette.accentMuted)
                    }
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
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
                if (query.isNotBlank()) {
                    Text(
                        if (results.isEmpty()) "لا توجد نتائج" else "${arabicNumber(results.size)} نتيجة",
                        style = MaterialTheme.typography.labelMedium,
                        color = palette.accent
                    )
                }
                LazyColumn(modifier = Modifier.heightIn(max = 520.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(results.take(200), key = { "${it.surah}:${it.ayah}" }) { v ->
                        SearchResultCard(v, null, palette) { onOpen(v) }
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

@Composable
private fun SearchResultCard(v: QuranVerse, why: String?, palette: NoorPalette, onClick: () -> Unit) {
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
        Text(v.text, style = quranTextStyle(19f), color = palette.text, maxLines = 3)
        if (!why.isNullOrBlank()) Text(why, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, modifier = Modifier.padding(top = 2.dp))
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReadingSettingsSheet(viewModel: NoorMainViewModel, palette: NoorPalette, onDismiss: () -> Unit) {
    val settings by viewModel.settings.collectAsState()
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = palette.surface) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Text("إعدادات القراءة", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.accent)
            Spacer(modifier = Modifier.height(12.dp))
            Text("حجم خط المصحف: ${arabicNumber(settings.mushafFontSize.toInt())}", color = palette.text, style = MaterialTheme.typography.titleSmall)
            Slider(
                value = settings.mushafFontSize,
                onValueChange = viewModel::setMushafFontSize,
                valueRange = 18f..44f,
                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
                modifier = Modifier.testTag("font_slider")
            )
            Text(
                "ٱلۡحَمۡدُ لِلَّهِ رَبِّ ٱلۡعَٰلَمِينَ",
                style = quranTextStyle(settings.mushafFontSize),
                color = palette.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("مصحف التجويد الملوّن", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text("تلوين الغنة والإخفاء والإدغام والإقلاب والقلقلة والمدود", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = settings.tajweedColors,
                    onCheckedChange = viewModel::setTajweedColors,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent),
                    modifier = Modifier.testTag("tajweed_switch")
                )
            }
            if (settings.tajweedColors) {
                Text(
                    tajweedString("إِنَّ ٱلَّذِینَ كَفَرُوا۟ سَوَاۤءٌ عَلَیۡهِمۡ ءَأَنذَرۡتَهُمۡ", true),
                    style = quranTextStyle(settings.mushafFontSize),
                    color = palette.text,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )
                TajweedLegend(palette, Modifier.padding(top = 4.dp))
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
                    Text(settings.tafsirSource.arabicName, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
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
                    ModeChip(src.arabicName.removePrefix("التفسير ").removePrefix("تفسير "), settings.tafsirSource == src, palette) {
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
    isBookmarked: Boolean,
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

    LaunchedEffect(ref, settings.tafsirSource) {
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
                tajweedString(ref.text + " " + ArabicText.ayahMarker(ref.ayah), settings.tajweedColors),
                style = quranTextStyle(settings.mushafFontSize),
                color = palette.text,
                textAlign = TextAlign.Justify,
                modifier = Modifier.padding(vertical = 8.dp)
            )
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
                Text(settings.tafsirSource.arabicName, style = MaterialTheme.typography.titleSmall, color = palette.accent)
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
    Text("آيات متشابهة (للحُفّاظ)", style = MaterialTheme.typography.titleSmall, color = palette.accent)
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
