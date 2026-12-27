package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.data.model.ReciterInfo
import com.example.domain.ArabicText
import com.example.ui.components.NoorCard
import com.example.ui.components.Pill
import com.example.ui.components.SectionHeader
import com.example.ui.components.arabicNumber
import com.example.ui.components.reciterRows
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel

private val SPEEDS = listOf(0.75f, 1f, 1.25f, 1.5f)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RecitersAndDownloadsScreen(viewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val selected by viewModel.selectedReciter.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val downloads by viewModel.downloadedSurahs.collectAsState()
    val progress by viewModel.downloadProgressMap.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    var query by remember { mutableStateOf("") }

    LaunchedEffect(Unit) { viewModel.refreshDownloadedSurahs() }

    val reciterDownloads = downloads.filter { it.reciterId == selected.id }.associateBy { it.surahNumber }
    val totalBytes = downloads.sumOf { it.fileSizeBytes }
    val normalizedQuery = ArabicText.normalize(query)
    val surahs = QuranStaticCatalog.allSurahs.filter { selected.has(it.number) }.filter {
        query.isBlank() || ArabicText.normalize(it.nameArabic).contains(normalizedQuery) || it.number.toString() == query.trim()
    }

    val context = androidx.compose.ui.platform.LocalContext.current
    val favouriteStore = remember { com.example.data.prefs.FavouriteReciters.get(context) }
    val favourites by favouriteStore.ids.collectAsState()
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    var reciterQuery by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { ReciterCard(reciter = selected, selected = true, palette = palette) { tab = 1 } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("السور", "القراء", "السرعة والتكرار").forEachIndexed { i, label ->
                    com.example.ui.daily.Choice(label, tab == i, palette, Modifier.weight(1f).testTag("reciters_tab_$i")) { tab = i }
                }
            }
        }
        if (tab == 1) {
            item { com.example.ui.components.ReciterSearch(reciterQuery, palette) { reciterQuery = it } }
            reciterRows(
                reciterQuery, selected.id, favourites, palette,
                onStar = { favouriteStore.toggle(it.id) },
                onListen = { r -> viewModel.playSurahWith(r.id, r.surahs?.min() ?: 1) },
                onPick = { viewModel.selectReciter(it); tab = 0 }
            )
        }
        if (tab == 2) {
        item {
            NoorCard {
                Text("سرعة التلاوة", style = MaterialTheme.typography.titleSmall, color = palette.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SPEEDS.forEach { speed ->
                        FilterChip(
                            selected = settings.playbackSpeed == speed,
                            onClick = { viewModel.setPlaybackSpeed(speed) },
                            label = { Text("×${ArabicText.toArabicDigits(speed.toString().removeSuffix(".0"))}") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent, labelColor = palette.textSecondary)
                        )
                    }
                }
                Text("تكرار كل آية", style = MaterialTheme.typography.titleSmall, color = palette.text, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(1, 2, 3, 5, 7, 10).forEach { n ->
                        FilterChip(
                            selected = settings.ayahRepeatCount == n,
                            onClick = { viewModel.setRepeatCount(n) },
                            label = { Text(if (n == 1) "بدون" else "${arabicNumber(n)}×") },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent, labelColor = palette.textSecondary)
                        )
                    }
                }
            }
        }

        item {
            val continuous by viewModel.continuousRecitation.collectAsState()
            NoorCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("تلاوة متصلة من غير تقطيع", style = MaterialTheme.typography.titleSmall, color = palette.text)
                        Text(
                            "الشيخ بيقرأ السورة متصلة زي ما سجّلها، والمصحف بيظلّل الآية والكلمة اللي بيقرأها ويقلب الصفحة لوحده. لو قفلتها هيرجع آية بآية.",
                            style = MaterialTheme.typography.bodySmall, color = palette.textSecondary
                        )
                    }
                    androidx.compose.material3.Switch(
                        checked = continuous,
                        onCheckedChange = { viewModel.setContinuousRecitation(it) },
                        colors = androidx.compose.material3.SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                    )
                }
            }
        }

        item { ListeningToolsCard(viewModel, palette) }
        }

        if (tab == 0) {
        item {
            SectionHeader(
                title = "السور بصوت ${selected.nameArabic}",
                subtitle = "نزّل أي سورة لتعمل بدون إنترنت • المساحة المستخدمة ${formatSize(totalBytes)}",
                icon = Icons.Default.CloudDownload
            )
        }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("ابحث عن سورة") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                colors = noorFieldColors(palette),
                modifier = Modifier.fillMaxWidth()
            )
        }
        items(surahs, key = { it.number }) { surah ->
            val key = "${selected.id}_${surah.number}"
            val pct = progress[key]
            val downloaded = reciterDownloads[surah.number]
            val isCurrent = nowPlaying?.surah == surah.number
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isCurrent) palette.highlight.copy(alpha = 0.12f) else palette.card)
                    .clickable {
                        viewModel.selectSurah(surah)
                        viewModel.playFullSurah()
                    }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .border(1.dp, palette.accent, CircleShape),
                    contentAlignment = Alignment.Center
                ) { Text(arabicNumber(surah.number), style = MaterialTheme.typography.labelMedium, color = palette.accent) }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(surah.nameArabic, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = palette.text)
                    Text(
                        when {
                            pct != null -> "جارٍ التنزيل ${arabicNumber(pct)}٪"
                            downloaded?.isComplete == true -> "متاحة بدون إنترنت • ${formatSize(downloaded.fileSizeBytes)}"
                            downloaded != null -> "تنزيل جزئي (${arabicNumber(downloaded.ayahFiles)}/${arabicNumber(surah.ayahCount)})"
                            else -> "${arabicNumber(surah.ayahCount)} آية • ${surah.revelationType}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (downloaded?.isComplete == true) palette.highlight else palette.textSecondary
                    )
                }
                Icon(Icons.Default.PlayArrow, contentDescription = "تشغيل", tint = palette.accent)
                when {
                    pct != null -> Box(contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(progress = { pct / 100f }, modifier = Modifier.size(34.dp), color = palette.accent, strokeWidth = 3.dp)
                        IconButton(onClick = { viewModel.cancelDownload(selected.id, surah.number) }, modifier = Modifier.size(34.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "إلغاء التنزيل", tint = palette.accent, modifier = Modifier.size(16.dp))
                        }
                    }
                    downloaded?.isComplete == true -> IconButton(onClick = { viewModel.deleteOfflineSurah(selected.id, surah.number) }) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "حذف التنزيل", tint = palette.textSecondary)
                    }
                    else -> IconButton(onClick = { viewModel.downloadSurahForOffline(selected, surah) }, modifier = Modifier.testTag("download_${surah.number}")) {
                        Icon(Icons.Default.CloudDownload, contentDescription = "تنزيل", tint = palette.accent)
                    }
                }
            }
        }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun ReciterCard(reciter: ReciterInfo, selected: Boolean, palette: NoorPalette, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(
                if (selected) Brush.horizontalGradient(listOf(palette.accent.copy(alpha = 0.22f), palette.card))
                else Brush.horizontalGradient(listOf(palette.card, palette.card))
            )
            .border(if (selected) 1.5.dp else 1.dp, palette.accent.copy(alpha = if (selected) 0.7f else 0.15f), RoundedCornerShape(18.dp))
            .clickable(onClick = onSelect)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(palette.accent, palette.accentMuted))),
            contentAlignment = Alignment.Center
        ) {
            Text(
                reciter.nameArabic.firstOrNull()?.toString().orEmpty(),
                fontFamily = AmiriFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
                color = palette.background,
                textAlign = TextAlign.Center
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(reciter.nameArabic, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = palette.text)
            Text(listOf(reciter.titleArabic, reciter.country).filter { it.isNotBlank() }.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Pill(reciter.style, modifier = Modifier.padding(top = 4.dp))
                if (reciter.qdcId != null) Pill(if (reciter.timesWords) "تلاوة متصلة + متابعة الكلمة" else "تلاوة متصلة + متابعة الآية", modifier = Modifier.padding(top = 4.dp), emphasized = true)
            }
        }
        Text("تغيير", color = palette.accent, style = MaterialTheme.typography.labelLarge)
    }
}

private fun formatSize(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    val text = if (mb >= 1) String.format(java.util.Locale.US, "%.1f م.ب", mb) else String.format(java.util.Locale.US, "%d ك.ب", bytes / 1024)
    return ArabicText.toArabicDigits(text)
}
