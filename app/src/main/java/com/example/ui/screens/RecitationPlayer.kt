package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel

private fun surahName(n: Int) = QuranStaticCatalog.allSurahs.firstOrNull { it.number == n }?.nameArabic.orEmpty()

internal fun clockText(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    val raw = if (h > 0) String.format(java.util.Locale.US, "%d:%02d:%02d", h, m, s) else String.format(java.util.Locale.US, "%d:%02d", m, s)
    return com.example.domain.ArabicText.toArabicDigits(raw)
}

/**
 * The ayah text with the word being recited lit up (karaoke style): words already recited in the
 * normal ink, the current one in the accent colour on a soft background, the rest a little dimmer.
 * Stop marks written as separate tokens are not counted as words, like Quran.com's word numbers.
 */
internal fun karaoke(text: String, word: Int, palette: NoorPalette): AnnotatedString = buildAnnotatedString {
    var n = 0
    val parts = text.split(' ')
    parts.forEachIndexed { i, part ->
        val isWord = part.any { Character.isLetter(it) }
        if (isWord) n++
        val style = when {
            word <= 0 -> SpanStyle(color = palette.text)
            isWord && n == word -> SpanStyle(color = palette.accent, fontWeight = FontWeight.Bold, background = palette.accent.copy(alpha = 0.16f))
            n < word || (!isWord && n <= word) -> SpanStyle(color = palette.text)
            else -> SpanStyle(color = palette.text.copy(alpha = 0.55f))
        }
        withStyle(style) { append(part) }
        if (i < parts.lastIndex) append(' ')
    }
}

/**
 * Full player: reciter, the ayah being recited with its current word, a seek bar over the surah
 * recording, previous/next ayah, speed, repeat, sleep timer and continuous-recitation switch.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FullPlayerSheet(viewModel: NoorMainViewModel, onDismiss: () -> Unit, onOpenMushaf: () -> Unit, onCinema: () -> Unit = {}, onMosque: () -> Unit = {}) {
    val palette = LocalNoorPalette.current
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val nowWord by viewModel.nowWord.collectAsState()
    val clock by viewModel.playClock.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val continuousNow by viewModel.isContinuousPlayback.collectAsState()
    val continuousPref by viewModel.continuousRecitation.collectAsState()
    val reciter by viewModel.selectedReciter.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val sleepAt by viewModel.sleepAt.collectAsState()
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = palette.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val np = nowPlaying
            Text(reciter.nameArabic, color = palette.textSecondary, style = MaterialTheme.typography.labelLarge)
            Text(
                if (np != null) "سورة ${surahName(np.surah)}" else "لا توجد تلاوة الآن",
                fontFamily = AmiriFontFamily, fontSize = 26.sp, color = palette.accent
            )
            if (np != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("الآية ${arabicNumber(np.ayah)}", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    if (continuousNow) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "تلاوة متصلة",
                            color = palette.background,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(palette.accent).padding(horizontal = 8.dp, vertical = 2.dp)
                        )
                    }
                }
                // The King Fahd text: its words line up one-to-one with the recording's word timings.
                val context = androidx.compose.ui.platform.LocalContext.current
                val verseText = remember(np.surah, np.ayah) {
                    runCatching { com.example.mushaf.Quran.ayah(context, np.surah, np.ayah)?.text }.getOrNull()
                        ?: viewModel.verse(np.surah, np.ayah)?.text
                }
                if (verseText != null) {
                    val word = nowWord?.takeIf { it.surah == np.surah && it.ayah == np.ayah }?.word ?: 0
                    Text(
                        text = karaoke(verseText, word, palette),
                        fontFamily = com.example.mushaf.MushafFont,
                        fontSize = 24.sp,
                        lineHeight = 46.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .background(palette.card)
                            .border(1.dp, palette.accent.copy(alpha = 0.25f), RoundedCornerShape(18.dp))
                            .padding(14.dp)
                    )
                }
            }

            // ---- Seek bar over the recording ----
            val c = clock
            if (c != null && c.durationMs > 0) {
                val bounds = remember(c.surah, np?.ayah, continuousNow) { viewModel.recitationClipBounds() }
                val lo = if (c.continuous) bounds?.first ?: 0L else 0L
                val hi = if (c.continuous) bounds?.second ?: c.durationMs else c.durationMs
                var dragging by remember { mutableStateOf<Float?>(null) }
                val span = (hi - lo).coerceAtLeast(1L)
                val fraction = ((c.positionMs - lo).toFloat() / span).coerceIn(0f, 1f)
                Slider(
                    value = dragging ?: fraction,
                    onValueChange = { dragging = it },
                    onValueChangeFinished = {
                        dragging?.let { f -> viewModel.seekRecitation(lo + (span * f).toLong()) }
                        dragging = null
                    },
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(modifier = Modifier.fillMaxWidth()) {
                    Text(clockText(lo + ((dragging ?: fraction) * span).toLong()), color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                    Spacer(Modifier.weight(1f))
                    Text(clockText(hi), color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                }
            }

            // ---- Transport ----
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                TransportButton(Icons.Default.SkipPrevious, "الآية السابقة", palette) { viewModel.skipAyah(-1) }
                Spacer(Modifier.width(18.dp))
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier.size(68.dp).clip(CircleShape).background(palette.accent).clickable { viewModel.togglePause() }
                ) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (isPlaying) "إيقاف مؤقت" else "تشغيل", tint = palette.background, modifier = Modifier.size(36.dp))
                }
                Spacer(Modifier.width(18.dp))
                TransportButton(Icons.Default.SkipNext, "الآية التالية", palette) { viewModel.skipAyah(1) }
            }

            OutlinedButton(onClick = onMosque, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("🕌 اسمعها جوه المسجد", color = palette.accent) }
            OutlinedButton(onClick = onCinema, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("🌌 الوضع السينمائي", color = palette.accent) }

            SheetLabel("سرعة التلاوة", palette)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0.75f, 1f, 1.25f, 1.5f).forEach { sp ->
                    ChoiceChip(if (sp == 1f) "عادية" else "×${com.example.domain.ArabicText.toArabicDigits(sp.toString().trimEnd('0').trimEnd('.'))}", settings.playbackSpeed == sp, palette) { viewModel.setPlaybackSpeed(sp) }
                }
            }
            SheetLabel("تكرار كل آية", palette)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(1, 2, 3, 5, 10).forEach { n ->
                    ChoiceChip(if (n == 1) "بدون" else "${arabicNumber(n)} مرات", settings.ayahRepeatCount == n, palette) { viewModel.setRepeatCount(n) }
                }
            }
            Text("التكرار بيبدأ من التشغيل الجاي", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
            SheetLabel("مؤقت النوم", palette)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ChoiceChip("إيقاف", sleepAt == null, palette) { viewModel.setSleepTimer(0) }
                listOf(10, 20, 30, 60).forEach { m -> ChoiceChip("${arabicNumber(m)} د", false, palette) { viewModel.setSleepTimer(m) } }
            }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("تلاوة متصلة من غير تقطيع", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text(
                        if (reciter.timesWords) "بيشغّل تسجيل السورة كامل زي ما الشيخ قرأها، مع متابعة الآية والكلمة"
                        else if (reciter.qdcId != null) "بيشغّل تسجيل السورة كامل، مع متابعة الآية"
                        else "القارئ ده متاح آية بآية بس. اختار قارئ تاني للتلاوة المتصلة",
                        color = palette.textSecondary, style = MaterialTheme.typography.bodySmall
                    )
                }
                Switch(
                    checked = continuousPref,
                    onCheckedChange = { viewModel.setContinuousRecitation(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 14.dp)) {
                Button(
                    onClick = {
                        nowPlaying?.let { p -> viewModel.pageOf(p.surah, p.ayah)?.let { viewModel.openPage(it) } }
                        onOpenMushaf()
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background)
                ) {
                    Icon(Icons.Default.MenuBook, contentDescription = null)
                    Text("  تابع في المصحف")
                }
                OutlinedButton(onClick = { viewModel.stopAudioPlayback(); onDismiss() }) {
                    Icon(Icons.Default.Stop, contentDescription = null, tint = palette.accent)
                    Text(" إيقاف", color = palette.accent)
                }
            }
        }
    }
}

@Composable
private fun TransportButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, palette: NoorPalette, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, modifier = Modifier.size(52.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.12f))) {
            Icon(icon, contentDescription = label, tint = palette.accent, modifier = Modifier.size(30.dp))
        }
        Text(label, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun SheetLabel(text: String, palette: NoorPalette) {
    Text(text, color = palette.accent, style = MaterialTheme.typography.titleSmall, modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp))
}

@Composable
private fun ChoiceChip(label: String, selected: Boolean, palette: NoorPalette, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label) },
        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.22f), selectedLabelColor = palette.accent)
    )
}

/**
 * Strip shown on the mushaf while a khatmah wird is recited: which page of the wird you're on,
 * ayah controls, and a celebration with "continue" when the wird is done.
 */
@Composable
fun KhatmahSessionStrip(viewModel: NoorMainViewModel, palette: NoorPalette) {
    val session by viewModel.khatmahSession.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val s = session
    AnimatedVisibility(visible = s != null) {
        if (s == null) return@AnimatedVisibility
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 4.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.card)
                .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(16.dp))
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            if (s.finished) {
                Text("🎉 ما شاء الله، خلصت ورد «${s.title}» مع الشيخ", color = palette.accent, style = MaterialTheme.typography.titleSmall)
                Text("${arabicNumber(s.pageCount)} ${if (s.pageCount == 1) "صفحة" else "صفحات"} اتحسبت في ختمتك. تقبّل الله منك.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    Button(onClick = { viewModel.continueKhatmahSession(5) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background)) {
                        Text("كمّل ٥ صفحات كمان")
                    }
                    OutlinedButton(onClick = { viewModel.dismissKhatmahSession() }) { Text("تمام", color = palette.accent) }
                }
                return@Column
            }
            val page = nowPlaying?.let { viewModel.pageOf(it.surah, it.ayah) } ?: s.fromPage
            val done = (page - s.fromPage).coerceIn(0, s.pageCount)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ورد «${s.title}» مع الشيخ", color = palette.accent, style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    Text(
                        "صفحة ${arabicNumber(page)} • ${arabicNumber(done + 1)} من ${arabicNumber(s.pageCount)}",
                        color = palette.textSecondary, style = MaterialTheme.typography.labelSmall
                    )
                }
                IconButton(onClick = { viewModel.skipAyah(-1) }) { Icon(Icons.Default.SkipPrevious, contentDescription = "الآية السابقة", tint = palette.accent) }
                IconButton(onClick = { viewModel.togglePause() }) {
                    Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = "تشغيل/إيقاف", tint = palette.accent)
                }
                IconButton(onClick = { viewModel.skipAyah(1) }) { Icon(Icons.Default.SkipNext, contentDescription = "الآية التالية", tint = palette.accent) }
                IconButton(onClick = { viewModel.stopKhatmahSession() }) { Icon(Icons.Default.Close, contentDescription = "إنهاء الورد", tint = palette.textSecondary) }
            }
            LinearProgressIndicator(
                progress = { (done + 0.5f) / s.pageCount },
                color = palette.accent,
                trackColor = palette.accent.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp))
            )
        }
    }
}
