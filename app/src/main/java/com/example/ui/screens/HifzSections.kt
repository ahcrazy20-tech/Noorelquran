package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.hifz.ReviewGrade
import com.example.data.local.QuranStaticCatalog
import com.example.domain.ArabicText
import com.example.ui.components.NoorCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.NoorPalette
import com.example.ui.theme.QuranFontFamily
import com.example.ui.theme.quranTextStyle
import com.example.ui.viewmodel.NoorMainViewModel

/** Memorization dashboard: memorized pages, reviews due today, and a juz strength map. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HifzCardSection(viewModel: NoorMainViewModel, palette: NoorPalette) {
    val hifz by viewModel.hifz.collectAsState()
    var showAdd by remember { mutableStateOf(false) }
    var reviewing by remember { mutableStateOf(false) }
    val due = hifz.due()

    NoorCard(highlighted = due.isNotEmpty()) {
        SectionHeader(
            title = "نظام الحفظ الذكي",
            subtitle = "مراجعة بالتكرار المتباعد: كل صفحة تُراجَع قبل أن تُنسى",
            icon = Icons.Default.AutoStories
        )
        Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
            HifzNumber("صفحة محفوظة", hifz.memorizedPages, palette)
            HifzNumber("للمراجعة اليوم", due.size, palette)
            HifzNumber("جزء", hifz.memorizedPages / 20, palette)
        }
        if (hifz.memorizedPages > 0) {
            Text("قوة الحفظ لكل جزء", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                (1..30).forEach { juz ->
                    val pages = viewModel.pagesOfJuz(juz)
                    val strength = pages.map { hifz.strength(it) }.average().toFloat()
                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (strength == 0f) palette.textSecondary.copy(alpha = 0.12f) else palette.highlight.copy(alpha = 0.2f + 0.8f * strength)),
                        contentAlignment = Alignment.Center
                    ) { Text(arabicNumber(juz), style = MaterialTheme.typography.labelSmall, color = palette.text) }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            Button(
                onClick = { reviewing = true },
                enabled = due.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                modifier = Modifier.weight(1f).testTag("hifz_review")
            ) { Text(if (due.isEmpty()) "لا مراجعة الآن ✓" else "راجع ${arabicNumber(due.size)} صفحة") }
            OutlinedButton(onClick = { showAdd = true }, modifier = Modifier.weight(1f)) { Text("أضف محفوظاتي", color = palette.accent) }
        }
    }

    if (showAdd) AddMemorizedDialog(viewModel, palette) { showAdd = false }
    if (reviewing && due.isNotEmpty()) HifzReviewSheet(viewModel, palette, due.first().page) { reviewing = false }
}

@Composable
private fun HifzNumber(label: String, value: Int, palette: NoorPalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(arabicNumber(value), fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, color = palette.accent)
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddMemorizedDialog(viewModel: NoorMainViewModel, palette: NoorPalette, onDismiss: () -> Unit) {
    var byJuz by remember { mutableStateOf(true) }
    var selected by remember { mutableStateOf(setOf<Int>()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("ما الذي تحفظه؟", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, color = palette.accent) },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = byJuz, onClick = { byJuz = true; selected = emptySet() }, label = { Text("بالأجزاء") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent))
                    FilterChip(selected = !byJuz, onClick = { byJuz = false; selected = emptySet() }, label = { Text("بالسور") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent))
                }
                Spacer(modifier = Modifier.height(8.dp))
                if (byJuz) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        (1..30).reversed().forEach { j ->
                            val on = j in selected
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(9.dp))
                                    .background(if (on) palette.accent else palette.card)
                                    .clickable { selected = if (on) selected - j else selected + j },
                                contentAlignment = Alignment.Center
                            ) { Text(arabicNumber(j), color = if (on) palette.background else palette.text, style = MaterialTheme.typography.labelMedium) }
                        }
                    }
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                        items(QuranStaticCatalog.allSurahs.reversed(), key = { it.number }) { s ->
                            val on = s.number in selected
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(if (on) palette.accent.copy(alpha = 0.18f) else palette.surface)
                                    .clickable { selected = if (on) selected - s.number else selected + s.number }
                                    .padding(horizontal = 8.dp, vertical = 8.dp)
                            ) {
                                Text("${arabicNumber(s.number)}. ${s.nameArabic}", color = palette.text, modifier = Modifier.weight(1f))
                                if (on) Text("✓", color = palette.accent)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val pages = if (byJuz) selected.flatMap { viewModel.pagesOfJuz(it) } else selected.flatMap { viewModel.pagesOfSurah(it) }
                if (pages.isNotEmpty()) viewModel.markMemorized(pages.distinct())
                onDismiss()
            }) { Text("إضافة", color = palette.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HifzReviewSheet(viewModel: NoorMainViewModel, palette: NoorPalette, page: Int, onDismiss: () -> Unit) {
    val settings by viewModel.settings.collectAsState()
    var revealed by remember(page) { mutableStateOf(false) }
    val verses = remember(page) { viewModel.pageVerses(page) }
    val first = verses.firstOrNull()
    val surahName = first?.let { v -> QuranStaticCatalog.allSurahs.firstOrNull { it.number == v.surah }?.nameArabic }.orEmpty()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = palette.surface) {
        Column(modifier = Modifier.padding(horizontal = 18.dp).padding(bottom = 20.dp)) {
            Text("مراجعة صفحة ${arabicNumber(page)} • سورة $surahName", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = palette.accent)
            Text(
                if (revealed) "قيّم حفظك بصدق ليُحدَّد موعد المراجعة القادمة" else "سمّع الصفحة من حفظك، تظهر لك أول كلمة من كل آية فقط",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .padding(vertical = 10.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.mushafPage)
                    .verticalScroll(rememberScrollState())
                    .padding(12.dp)
            ) {
                verses.forEach { v ->
                    val words = ArabicText.words(v.text)
                    val shown = if (revealed) v.text else words.first() + " " + words.drop(1).joinToString(" ") { "…" }
                    Text(
                        "$shown ${ArabicText.ayahMarker(v.ayah)}",
                        style = quranTextStyle((settings.mushafFontSize - 4f).coerceAtLeast(18f)),
                        color = palette.mushafInk,
                        textAlign = TextAlign.Justify
                    )
                }
            }
            if (!revealed) {
                Button(
                    onClick = { revealed = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    modifier = Modifier.fillMaxWidth()
                ) { Text("أظهر الصفحة وقيّم حفظي") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReviewGrade.entries.forEach { g ->
                        val color = when (g) {
                            ReviewGrade.FORGOT -> palette.error
                            ReviewGrade.HARD -> palette.accentMuted
                            ReviewGrade.GOOD -> palette.accent
                            ReviewGrade.EASY -> palette.highlight
                        }
                        Button(
                            onClick = { viewModel.reviewHifzPage(page, g) },
                            colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = palette.background),
                            modifier = Modifier.weight(1f)
                        ) { Text(g.arabicName, style = MaterialTheme.typography.labelMedium) }
                    }
                }
            }
        }
    }
}

/** Recite freely: the app follows your voice word by word, flags skipped words and turns the pages. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FollowAlongSection(viewModel: NoorMainViewModel, palette: NoorPalette) {
    val context = LocalContext.current
    val follow by viewModel.follow.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val surahName = QuranStaticCatalog.allSurahs.firstOrNull { it.number == (if (follow.active) follow.surah else settings.lastSurah) }?.nameArabic.orEmpty()
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.startFollowAlong(settings.lastSurah, settings.lastAyah)
    }
    NoorCard(highlighted = follow.active) {
        SectionHeader(
            title = "التلاوة التتبعية",
            subtitle = "اقرأ بصوتك والمصحف يتابعك كلمة كلمة وينبهك لو نطيت كلمة",
            icon = Icons.Default.Mic
        )
        Spacer(modifier = Modifier.height(8.dp))
        if (follow.active && follow.words.isNotEmpty()) {
            Text("سورة $surahName • الآية ${arabicNumber(follow.ayah)}", style = MaterialTheme.typography.labelLarge, color = palette.accent)
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.surface)
                    .border(1.dp, palette.highlight.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                follow.words.forEachIndexed { i, w ->
                    Text(
                        w,
                        fontFamily = QuranFontFamily,
                        fontSize = 24.sp,
                        color = when (follow.status.getOrNull(i)) {
                            1 -> palette.highlight
                            2 -> palette.error
                            else -> palette.text
                        }
                    )
                }
            }
            Text(
                "أتممت ${arabicNumber(follow.completedAyat)} آية • كلمات فاتتك ${arabicNumber(follow.skippedWords)}",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            OutlinedButton(onClick = viewModel::stopFollowAlong, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Icon(Icons.Default.Stop, contentDescription = null, tint = palette.accent)
                Text(" إيقاف التتبع", color = palette.accent)
            }
        } else {
            Text(
                "يبدأ من آخر موضع قرأته: سورة $surahName، الآية ${arabicNumber(settings.lastAyah)}. المصحف هيتحرك معاك لوحده.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            Button(
                onClick = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                        viewModel.startFollowAlong(settings.lastSurah, settings.lastAyah)
                    } else mic.launch(Manifest.permission.RECORD_AUDIO)
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("follow_start")
            ) {
                Icon(Icons.Default.Mic, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("ابدأ التلاوة التتبعية")
            }
        }
    }
}
