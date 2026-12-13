package com.example.ui.screens

import android.speech.RecognizerIntent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.ui.theme.*
import com.example.ui.viewmodel.MushafDisplayMode
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.ui.viewmodel.TafsirSource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MushafScreen(
    viewModel: NoorMainViewModel,
    onAskAiAboutAyah: (SurahMeta, AyahItem) -> Unit
) {
    val selectedSurah by viewModel.selectedSurah.collectAsState()
    val ayahs by viewModel.ayahs.collectAsState()
    val isLoadingSurah by viewModel.isLoadingSurah.collectAsState()
    val mushafDisplayMode by viewModel.mushafDisplayMode.collectAsState()
    val tafsirSource by viewModel.selectedTafsirSource.collectAsState()
    val currentPageIndex by viewModel.currentPageIndex.collectAsState()
    val mushafFontSize by viewModel.mushafFontSize.collectAsState()
    val reciter by viewModel.selectedReciter.collectAsState()
    val playingAyahNumber by viewModel.playingAyahNumber.collectAsState()
    val isPlayingFullSurah by viewModel.isPlayingFullSurah.collectAsState()
    val downloadedSurahs by viewModel.downloadedSurahs.collectAsState()
    val downloadProgressMap by viewModel.downloadProgressMap.collectAsState()
    val hideWordsForMemorization by viewModel.hideWordsForMemorization.collectAsState()
    val isListeningMic by viewModel.isListeningMic.collectAsState()
    val speechRecognitionText by viewModel.speechRecognitionText.collectAsState()
    val lastAccuracy by viewModel.lastRecitationAccuracy.collectAsState()
    val shadowingModeEnabled by viewModel.shadowingModeEnabled.collectAsState()
    val awaitingShadowRepeat by viewModel.awaitingUserShadowRepeat.collectAsState()

    var showSurahSearchDialog by remember { mutableStateOf(false) }
    var showReciterDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var bookmarkDialogAyah by remember { mutableStateOf<AyahItem?>(null) }
    var bookmarkNoteInput by remember { mutableStateOf("") }
    var surahQuery by remember { mutableStateOf("") }

    val filteredSurahs = remember(surahQuery) {
        if (surahQuery.isBlank()) QuranStaticCatalog.allSurahs
        else QuranStaticCatalog.allSurahs.filter {
            it.nameArabic.contains(surahQuery) || it.englishName.contains(surahQuery, ignoreCase = true) || it.number.toString() == surahQuery
        }
    }

    val pagesMap = remember(ayahs) {
        ayahs.groupBy { it.page }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp)
    ) {
        Spacer(modifier = Modifier.height(8.dp))

        // Top Surah Header & Reciter Controls Card
        Card(
            colors = CardDefaults.cardColors(containerColor = EmeraldCard),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, GoldPrimary.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable { showSurahSearchDialog = true }
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = GoldPrimary,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = "${selectedSurah.number}",
                                    color = EmeraldDeep,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = selectedSurah.nameArabic,
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 20.sp,
                                color = GoldPrimary
                            )
                            Text(
                                text = "${selectedSurah.revelationType == "Meccan" ? "مكية" : "مدنية"} • ${selectedSurah.ayahCount} آية",
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.8f)
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "تغيير السورة", tint = GoldPrimary)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        // Settings / Font Size Button
                        IconButton(onClick = { showSettingsDialog = true }) {
                            Icon(Icons.Default.Tune, contentDescription = "إعدادات العرض والخط", tint = GoldPrimary)
                        }
                        // Reciter Button
                        IconButton(onClick = { showReciterDialog = true }) {
                            Icon(Icons.Default.RecordVoiceOver, contentDescription = "اختر القارئ", tint = GoldPrimary)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Divider(color = GoldPrimary.copy(alpha = 0.25f))
                Spacer(modifier = Modifier.height(10.dp))

                // Audio Playback & Reciter Status Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.VolumeUp, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = reciter.nameArabic,
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.9f),
                            maxLines = 1
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Full Surah Audio Button
                        val isDownloaded = downloadedSurahs.contains(selectedSurah.number)
                        val progress = downloadProgressMap[selectedSurah.number.toString()] ?: 0

                        Button(
                            onClick = { viewModel.toggleFullSurahAudio() },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isPlayingFullSurah) Color.Red.copy(alpha = 0.8f) else GoldPrimary,
                                contentColor = EmeraldDeep
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Icon(
                                imageVector = if (isPlayingFullSurah) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = "تشغيل السورة",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isPlayingFullSurah) "إيقاف" else if (isDownloaded) "سماع السورة" else if (progress > 0) "$progress%" else "تحميل وسماع",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                if (awaitingShadowRepeat) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        color = TealHighlight,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "دورك للترديد: اقرأ الآية بصوتك لتثبيت الحفظ",
                                fontSize = 12.sp,
                                color = EmeraldDeep,
                                fontWeight = FontWeight.Bold
                            )
                            Button(
                                onClick = { viewModel.completeShadowRepeatAndAdvance() },
                                colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = EmeraldDeep),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Text("التالي", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isLoadingSurah) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(40.dp),
                contentAlignment = Alignment.Center
            ) {
                LinearProgressIndicator(color = GoldPrimary, modifier = Modifier.fillMaxWidth(0.6f))
            }
        }

        // Mushaf Paper Container
        Card(
            colors = CardDefaults.cardColors(containerColor = MushafPaperCream),
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .border(2.dp, MushafBorderGold, RoundedCornerShape(20.dp))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                if (mushafDisplayMode == MushafDisplayMode.PAGE_VIEW) {
                    // --- PAGE VIEW MODE ---
                    val pageNumbers = remember(pagesMap) { pagesMap.keys.toList() }
                    val safeIndex = currentPageIndex.coerceIn(0, (pageNumbers.size - 1).coerceAtLeast(0))
                    val activePageNum = pageNumbers.getOrElse(safeIndex) { selectedSurah.startPage }
                    val pageAyahs = pagesMap[activePageNum] ?: ayahs

                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 12.dp)
                    ) {
                        // Page Header
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = selectedSurah.nameArabic,
                                fontFamily = AmiriFontFamily,
                                fontSize = 14.sp,
                                color = MushafBorderGold
                            )
                            Text(
                                text = "صَفْحَة $activePageNum",
                                fontFamily = AmiriFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = MushafBorderGold
                            )
                            Text(
                                text = "الجزء ${selectedSurah.juzNumber}",
                                fontFamily = AmiriFontFamily,
                                fontSize = 14.sp,
                                color = MushafBorderGold
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Divider(color = MushafBorderGold.copy(alpha = 0.4f), thickness = 1.dp)
                        Spacer(modifier = Modifier.height(10.dp))

                        // Page Ayahs Text Flow
                        val combinedPageText = buildAnnotatedString {
                            pageAyahs.forEach { a ->
                                val displayText = if (hideWordsForMemorization) {
                                    a.textUthmani.split(" ").map { word ->
                                        if (word.length > 2) "*".repeat(word.length) else word
                                    }.joinToString(" ")
                                } else {
                                    a.textUthmani
                                }
                                append("$displayText ﴿${a.numberInSurah}﴾ ")
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxWidth()
                        ) {
                            item {
                                Text(
                                    text = combinedPageText,
                                    fontFamily = AmiriFontFamily,
                                    fontSize = mushafFontSize.sp,
                                    lineHeight = (mushafFontSize * 1.8f).sp,
                                    color = MushafInkDark,
                                    textAlign = TextAlign.Justify,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(modifier = Modifier.height(16.dp))
                                // Tafsir box for current page view
                                val primaryAyah = pageAyahs.firstOrNull()
                                if (primaryAyah != null) {
                                    val tafsirText = if (tafsirSource == TafsirSource.MUYASSAR)
                                        primaryAyah.tafsirMuyassar
                                    else primaryAyah.tafsirJalalayn.ifBlank { primaryAyah.tafsirMuyassar }

                                    if (tafsirText.isNotBlank()) {
                                        Surface(
                                            color = EmeraldElevated.copy(alpha = 0.08f),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(12.dp)) {
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Icon(Icons.Default.MenuBook, contentDescription = null, tint = EmeraldDeep, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = if (tafsirSource == TafsirSource.MUYASSAR) "التفسير الميسر" : "تفسير الجلالين",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 12.sp,
                                                        color = EmeraldDeep
                                                    )
                                                }
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(
                                                    text = tafsirText,
                                                    fontSize = 13.sp,
                                                    color = MushafInkDark,
                                                    lineHeight = 20.sp
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Page Navigation Footer
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = { if (safeIndex > 0) viewModel.setCurrentPageIndex(safeIndex - 1) },
                                enabled = safeIndex > 0,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep, contentColor = GoldPrimary)
                            ) {
                                Icon(Icons.Default.ChevronRight, contentDescription = null)
                                Text("السابق", fontSize = 12.sp)
                            }
                            Text(
                                text = "${safeIndex + 1} / ${pageNumbers.size.coerceAtLeast(1)}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                color = EmeraldDeep
                            )
                            Button(
                                onClick = { if (safeIndex < pageNumbers.size - 1) viewModel.setCurrentPageIndex(safeIndex + 1) },
                                enabled = safeIndex < pageNumbers.size - 1,
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldDeep, contentColor = GoldPrimary)
                            ) {
                                Text("التالي", fontSize = 12.sp)
                                Icon(Icons.Default.ChevronLeft, contentDescription = null)
                            }
                        }
                    }

                } else {
                    // --- AYAH BY AYAH VIEW MODE ---
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Bismillah Header if applicable
                        if (selectedSurah.number != 1 && selectedSurah.number != 9) {
                            item {
                                Box(
                                    modifier = Modifier.fillMaxWidth(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ",
                                        fontFamily = AmiriFontFamily,
                                        fontSize = (mushafFontSize + 2).sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MushafBorderGold
                                    )
                                }
                            }
                        }

                        items(ayahs, key = { it.number }) { ayah ->
                            val isPlaying = playingAyahNumber == ayah.number
                            val tafsirText = if (tafsirSource == TafsirSource.MUYASSAR)
                                ayah.tafsirMuyassar
                            else ayah.tafsirJalalayn.ifBlank { ayah.tafsirMuyassar }

                            Surface(
                                color = if (isPlaying) GoldPrimary.copy(alpha = 0.22f) else Color.Transparent,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .border(
                                        width = if (isPlaying) 1.5.dp else 0.5.dp,
                                        color = if (isPlaying) GoldPrimary else MushafBorderGold.copy(alpha = 0.3f),
                                        shape = RoundedCornerShape(12.dp)
                                    )
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    // Ayah Action Buttons Header
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = MushafBorderGold.copy(alpha = 0.2f),
                                            modifier = Modifier.size(28.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text(
                                                    text = "${ayah.numberInSurah}",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = EmeraldDeep
                                                )
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            // Listen Ayah
                                            IconButton(onClick = { viewModel.playAyah(ayah.number) }) {
                                                Icon(
                                                    imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.VolumeUp,
                                                    contentDescription = "استماع الآية",
                                                    tint = EmeraldDeep
                                                )
                                            }
                                            // Bookmark Ayah
                                            IconButton(onClick = { bookmarkDialogAyah = ayah }) {
                                                Icon(
                                                    imageVector = Icons.Default.BookmarkBorder,
                                                    contentDescription = "حفظ الفاصلة",
                                                    tint = EmeraldDeep
                                                )
                                            }
                                            // Ask AI about Ayah
                                            IconButton(onClick = { onAskAiAboutAyah(selectedSurah, ayah) }) {
                                                Icon(
                                                    imageVector = Icons.Default.AutoAwesome,
                                                    contentDescription = "تدبر وتفسير الذكاء الاصطناعي",
                                                    tint = GoldPrimary
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))

                                    // Ayah Text Uthmani
                                    val displayText = if (hideWordsForMemorization) {
                                        ayah.textUthmani.split(" ").map { word ->
                                            if (word.length > 2) "*".repeat(word.length) else word
                                        }.joinToString(" ")
                                    } else {
                                        ayah.textUthmani
                                    }

                                    Text(
                                        text = "$displayText ﴿${ayah.numberInSurah}﴾",
                                        fontFamily = AmiriFontFamily,
                                        fontSize = mushafFontSize.sp,
                                        lineHeight = (mushafFontSize * 1.8f).sp,
                                        color = MushafInkDark,
                                        textAlign = TextAlign.Right,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    if (tafsirText.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Divider(color = MushafBorderGold.copy(alpha = 0.2f))
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = tafsirText,
                                            fontSize = 12.sp,
                                            color = EmeraldDeep.copy(alpha = 0.85f),
                                            lineHeight = 18.sp
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // --- DIALOGS ---

    // 1. Surah Search Dialog
    if (showSurahSearchDialog) {
        AlertDialog(
            onDismissRequest = { showSurahSearchDialog = false },
            title = { Text("اختر السورة", fontFamily = AmiriFontFamily, color = EmeraldDeep) },
            text = {
                Column(modifier = Modifier.fillMaxWidth().height(400.dp)) {
                    OutlinedTextField(
                        value = surahQuery,
                        onValueChange = { surahQuery = it },
                        placeholder = { Text("ابحث باسم السورة أو رقمها...") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp)
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filteredSurahs, key = { it.number }) { s ->
                            Surface(
                                color = if (s.number == selectedSurah.number) GoldPrimary.copy(alpha = 0.22f) else EmeraldElevated,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.selectSurah(s)
                                        showSurahSearchDialog = false
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("${s.number}.", fontWeight = FontWeight.Bold, color = GoldPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(s.nameArabic, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Color.White)
                                            Text(s.englishName, fontSize = 11.sp, color = Color.White.copy(alpha = 0.7f))
                                        }
                                    }
                                    Text(s.ayahCount.toString() + " آية", fontSize = 11.sp, color = GoldPrimary)
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSurahSearchDialog = false }) {
                    Text("إغلاق", color = EmeraldDeep)
                }
            }
        )
    }

    // 2. Reciter Selection Dialog
    if (showReciterDialog) {
        AlertDialog(
            onDismissRequest = { showReciterDialog = false },
            title = { Text("اختر القارئ المفضل", fontFamily = AmiriFontFamily, color = EmeraldDeep) },
            text = {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().height(300.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(QuranStaticCatalog.reciters, key = { it.identifier }) { r ->
                        Surface(
                            color = if (r.identifier == reciter.identifier) GoldPrimary.copy(alpha = 0.22f) else EmeraldElevated,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    viewModel.selectReciter(r)
                                    showReciterDialog = false
                                }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(r.nameArabic, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Color.White)
                                Text(r.style, fontSize = 11.sp, color = GoldPrimary)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showReciterDialog = false }) {
                    Text("إغلاق", color = EmeraldDeep)
                }
            }
        )
    }

    // 3. Settings & Font Size Slider Dialog
    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            title = { Text("إعدادات المصحف وعرض الخط", fontFamily = AmiriFontFamily, color = EmeraldDeep) },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Display Mode Toggle
                    Text("طريقة العرض", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = EmeraldDeep)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.setMushafDisplayMode(MushafDisplayMode.AYAH_BY_AYAH) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (mushafDisplayMode == MushafDisplayMode.AYAH_BY_AYAH) EmeraldDeep else EmeraldElevated,
                                contentColor = if (mushafDisplayMode == MushafDisplayMode.AYAH_BY_AYAH) GoldPrimary else Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("آية بآية", fontSize = 12.sp)
                        }
                        Button(
                            onClick = { viewModel.setMushafDisplayMode(MushafDisplayMode.PAGE_VIEW) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (mushafDisplayMode == MushafDisplayMode.PAGE_VIEW) EmeraldDeep else EmeraldElevated,
                                contentColor = if (mushafDisplayMode == MushafDisplayMode.PAGE_VIEW) GoldPrimary else Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("صفحة كاملة", fontSize = 12.sp)
                        }
                    }

                    Divider(color = Color.LightGray)

                    // Font Size Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("حجم خط المصحف", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = EmeraldDeep)
                            Text("${mushafFontSize.toInt()} pt", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = GoldPrimary)
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Slider(
                            value = mushafFontSize,
                            onValueChange = { viewModel.setMushafFontSize(it) },
                            valueRange = 18f..44f,
                            steps = 26
                        )
                    }

                    Divider(color = Color.LightGray)

                    // Tafsir Source Toggle
                    Text("مصدر التفسير", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = EmeraldDeep)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { viewModel.setTafsirSource(TafsirSource.MUYASSAR) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (tafsirSource == TafsirSource.MUYASSAR) EmeraldDeep else EmeraldElevated,
                                contentColor = if (tafsirSource == TafsirSource.MUYASSAR) GoldPrimary else Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("التفسير الميسر", fontSize = 12.sp)
                        }
                        Button(
                            onClick = { viewModel.setTafsirSource(TafsirSource.JALALAYN) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (tafsirSource == TafsirSource.JALALAYN) EmeraldDeep else EmeraldElevated,
                                contentColor = if (tafsirSource == TafsirSource.JALALAYN) GoldPrimary else Color.White
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("تفسير الجلالين", fontSize = 12.sp)
                        }
                    }

                    Divider(color = Color.LightGray)

                    // Memorization Mask Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("إخفاء الكلمات للحفظ", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = EmeraldDeep)
                            Text("إخفاء الكلمات لإختبار الحفظ والتثبيت", fontSize = 11.sp, color = Color.Gray)
                        }
                        Switch(
                            checked = hideWordsForMemorization,
                            onCheckedChange = { viewModel.toggleHideWordsForMemorization() },
                            colors = SwitchDefaults.colors(checkedThumbColor = GoldPrimary, checkedTrackColor = EmeraldDeep)
                        )
                    }

                    // Shadowing Repeat Mode Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("وضع الترديد والتتبع", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = EmeraldDeep)
                            Text("توقف مؤقت بعد كل آية للترديد", fontSize = 11.sp, color = Color.Gray)
                        }
                        Switch(
                            checked = shadowingModeEnabled,
                            onCheckedChange = { viewModel.toggleShadowingMode() },
                            colors = SwitchDefaults.colors(checkedThumbColor = GoldPrimary, checkedTrackColor = EmeraldDeep)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = { showSettingsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = EmeraldDeep)
                ) {
                    Text("تم", fontWeight = FontWeight.Bold)
                }
            }
        )
    }

    // 4. Bookmark Note Dialog
    if (bookmarkDialogAyah != null) {
        val targetAyah = bookmarkDialogAyah!!
        AlertDialog(
            onDismissRequest = { bookmarkDialogAyah = null },
            title = { Text("حفظ الآية في الفواصل", fontFamily = AmiriFontFamily, color = EmeraldDeep) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = "سورة ${selectedSurah.nameArabic} - آية ${targetAyah.numberInSurah}",
                        fontWeight = FontWeight.Bold,
                        color = GoldPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = bookmarkNoteInput,
                        onValueChange = { bookmarkNoteInput = it },
                        placeholder = { Text("اكتب ملاحظة أو تدبر حول الآية...") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveAyahBookmark(targetAyah, bookmarkNoteInput)
                        bookmarkNoteInput = ""
                        bookmarkDialogAyah = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = GoldPrimary, contentColor = EmeraldDeep)
                ) {
                    Text("حفظ الفاصلة", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { bookmarkDialogAyah = null }) {
                    Text("إلغاء", color = EmeraldDeep)
                }
            }
        )
    }
}
