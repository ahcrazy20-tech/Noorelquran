package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.NoorCard
import com.example.ui.components.arabicNumber
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.delay

@Composable
private fun ToolChip(label: String, selected: Boolean, palette: NoorPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.22f) else palette.card)
            .border(1.dp, palette.accent.copy(alpha = if (selected) 0.9f else 0.25f), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) { Text(label, color = if (selected) palette.accent else palette.text, style = MaterialTheme.typography.labelMedium) }
}

/** Sleep timer, A-B range repeat and whole-juz downloads. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ListeningToolsCard(viewModel: NoorMainViewModel, palette: NoorPalette) {
    val sleepAt by viewModel.sleepAt.collectAsState()
    val surah by viewModel.selectedSurah.collectAsState()
    val reciter by viewModel.selectedReciter.collectAsState()
    val progress by viewModel.downloadProgressMap.collectAsState()

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(sleepAt) { while (sleepAt != null) { now = System.currentTimeMillis(); delay(1000) } }

    NoorCard {
        // ---- Sleep timer ----
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Bedtime, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("مؤقت النوم", style = MaterialTheme.typography.titleSmall, color = palette.text)
            Spacer(modifier = Modifier.weight(1f))
            sleepAt?.let { at ->
                val left = ((at - now) / 1000).coerceAtLeast(0)
                Text("يتوقف بعد ${arabicNumber((left / 60).toInt())}:${arabicNumber((left % 60).toInt()).padStart(2, '٠')}", color = palette.accent, style = MaterialTheme.typography.labelMedium)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
            ToolChip("إيقاف", sleepAt == null, palette) { viewModel.setSleepTimer(0) }
            listOf(10, 15, 30, 45, 60, 90).forEach { m ->
                ToolChip("${arabicNumber(m)} د", false, palette) { viewModel.setSleepTimer(m) }
            }
        }
        Text("الصوت يخفت تدريجياً في آخر ١٥ ثانية ثم يتوقف.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, modifier = Modifier.padding(top = 4.dp))

        // ---- A-B repeat ----
        Spacer(modifier = Modifier.height(14.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.Repeat, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text("تكرار مقطع (من آية إلى آية) • سورة ${surah.nameArabic}", style = MaterialTheme.typography.titleSmall, color = palette.text)
        }
        val maxAyah = surah.ayahCount.coerceAtLeast(1)
        var range by remember(surah.number) { mutableStateOf(1f..minOf(5, maxAyah).toFloat()) }
        var loops by remember { mutableIntStateOf(3) }
        Text(
            "من الآية ${arabicNumber(range.start.toInt())} إلى الآية ${arabicNumber(range.endInclusive.toInt())}",
            color = palette.accent,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 4.dp)
        )
        if (maxAyah > 1) {
            RangeSlider(
                value = range,
                onValueChange = { r -> range = r.start.toInt().toFloat()..r.endInclusive.toInt().toFloat() },
                valueRange = 1f..maxAyah.toFloat(),
                steps = (maxAyah - 2).coerceIn(0, 300),
                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(1, 3, 5, 10, 20).forEach { n ->
                ToolChip("${arabicNumber(n)} مرات", loops == n, palette) { loops = n }
            }
        }
        Button(
            onClick = { viewModel.playRange(surah.number, range.start.toInt(), range.endInclusive.toInt(), loops) },
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("play_range")
        ) { Text("شغّل المقطع ${arabicNumber(loops)} مرات") }
        Text("غيّر السورة من المصحف أو من القائمة بالأسفل.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)

        // ---- Whole-juz download ----
        Spacer(modifier = Modifier.height(14.dp))
        Text("تنزيل جزء كامل بصوت ${reciter.nameArabic}", style = MaterialTheme.typography.titleSmall, color = palette.text)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
            (1..30).forEach { juz ->
                val pct = progress["juz_${reciter.id}_$juz"]
                ToolChip(
                    if (pct != null) "${arabicNumber(juz)} • ${arabicNumber(pct)}٪" else arabicNumber(juz),
                    pct != null,
                    palette
                ) {
                    if (pct != null) viewModel.cancelJuzDownload(reciter.id, juz) else viewModel.downloadJuzForOffline(reciter, juz)
                }
            }
        }
        Text("اضغط رقم الجزء للتنزيل، واضغطه مرة أخرى أثناء التنزيل للإلغاء.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, modifier = Modifier.padding(top = 4.dp))
    }
}
