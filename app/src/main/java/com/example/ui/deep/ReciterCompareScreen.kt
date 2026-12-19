package com.example.ui.deep

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.data.model.ReciterInfo
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import java.util.Locale

private val COLOR_B = Color(0xFF3FA796)

/**
 * Two reciters on the same ayah, synchronized word by word: the word being recited lights up in
 * the reciter's colour, and a chart compares how long each reciter holds every word (madd, ghunna,
 * waqf) — a tajweed lesson you can see.
 */
@Composable
fun ReciterCompareScreen(vm: DeepViewModel, startSurah: Int, startAyah: Int) {
    val palette = LocalNoorPalette.current
    val reciters = vm.comparableReciters
    var surah by rememberSaveable { mutableIntStateOf(startSurah.coerceAtLeast(1)) }
    var ayah by rememberSaveable { mutableIntStateOf(startAyah.coerceAtLeast(1)) }
    var aId by rememberSaveable { mutableStateOf(reciters.firstOrNull()?.id ?: "") }
    var bId by rememberSaveable { mutableStateOf(reciters.getOrNull(2)?.id ?: reciters.lastOrNull()?.id ?: "") }
    val a = reciters.firstOrNull { it.id == aId } ?: reciters.first()
    val b = reciters.firstOrNull { it.id == bId } ?: reciters.last()
    val compare by vm.compare.collectAsState()
    val corpus by vm.corpus.collectAsState()
    DisposableEffect(Unit) { onDispose { vm.stopCompare() } }
    androidx.compose.runtime.LaunchedEffect(surah, ayah, aId, bId) { vm.loadCompare(surah, ayah, a, b) }

    LazyColumn(
        Modifier.fillMaxSize().background(palette.background).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 10.dp)
    ) {
        item { AyahPicker(surah, ayah, palette) { s, x -> surah = s; ayah = x } }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReciterPick("القارئ الأول", a, reciters, palette.accent, palette, Modifier.weight(1f)) { aId = it.id }
                ReciterPick("القارئ الثاني", b, reciters, COLOR_B, palette, Modifier.weight(1f)) { bId = it.id }
            }
        }
        val c = compare
        if (c == null || c.loading) {
            item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = palette.accent) } }
            return@LazyColumn
        }
        listOfNotNull(c.a?.error, c.b?.error).forEach { e -> item { Text(e, color = palette.error) } }
        item {
            val tokens = corpus?.let { cp -> cp.indexOf(surah, ayah).takeIf { it >= 0 }?.let { cp.tokens[it] to cp.normTokens[it] } }
            Panel(palette, highlighted = c.playing != 0) {
                val color = if (c.playing == 2) COLOR_B else palette.accent
                if (tokens != null) {
                    // Word numbers in the timings count only tokens that contain letters.
                    var n = 0
                    val text = buildAnnotatedString {
                        tokens.first.forEachIndexed { i, t ->
                            if (i > 0) append(' ')
                            val isWord = tokens.second[i].isNotEmpty()
                            if (isWord) n++
                            if (isWord && c.playing != 0 && n == c.word) withStyle(SpanStyle(color = palette.background, background = color, fontWeight = FontWeight.Bold)) { append(t) }
                            else append(t)
                        }
                    }
                    QuranLine(text, palette, 24)
                }
                Text(
                    when (c.playing) { 1 -> "▶ ${a.nameArabic}"; 2 -> "▶ ${b.nameArabic}"; else -> "اختار مين يقرأ" },
                    color = color, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigAction("▶ الأول", palette, Modifier.weight(1f), filled = c.playing == 1) { vm.playCompare(1) }
                BigAction("▶ الثاني", palette, Modifier.weight(1f), filled = c.playing == 2, color = COLOR_B) { vm.playCompare(2) }
                BigAction("الاتنين ورا بعض", palette, Modifier.weight(1.3f), filled = false) { vm.playCompare(3) }
            }
            if (c.playing != 0) BigAction("■ إيقاف", palette, Modifier.fillMaxWidth().padding(top = 8.dp), filled = false, color = palette.textSecondary) { vm.stopCompare() }
        }
        val sa = c.a
        val sb = c.b
        if (sa?.timing != null && sb?.timing != null) {
            item {
                Panel(palette) {
                    Title("مين بيطوّل فين؟", palette)
                    Row(Modifier.padding(vertical = 6.dp)) {
                        Stat("${a.nameArabic.substringBefore(' ')}: ${secs(sa.durationMs)}", palette.accent, Modifier.weight(1f))
                        Stat("${b.nameArabic.substringBefore(' ')}: ${secs(sb.durationMs)}", COLOR_B, Modifier.weight(1f))
                    }
                    Label("مدة كل كلمة عند كل قارئ. الفرق الكبير غالباً مدّ أو غنّة أو وقف.", palette)
                    WordBars(sa.wordDurations, sb.wordDurations, corpus?.let { cp -> cp.words.getOrNull(cp.indexOf(surah, ayah)) }.orEmpty(), palette, c.word, c.playing)
                }
            }
        }
    }
}

private fun secs(ms: Long): String = com.example.domain.ArabicText.toArabicDigits(String.format(Locale.US, "%.1f", ms / 1000.0)) + " ث"

@Composable
private fun Stat(text: String, color: Color, modifier: Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Text("  $text", color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun WordBars(a: Map<Int, Long>, b: Map<Int, Long>, words: List<String>, palette: NoorPalette, current: Int, playing: Int) {
    val count = maxOf(a.keys.maxOrNull() ?: 0, b.keys.maxOrNull() ?: 0)
    if (count == 0) return
    val max = (a.values + b.values).maxOrNull()?.coerceAtLeast(1L) ?: 1L
    Column(Modifier.padding(top = 8.dp)) {
        (1..count).forEach { i ->
            val da = a[i] ?: 0L
            val db = b[i] ?: 0L
            val now = playing != 0 && current == i
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                    .background(if (now) palette.accent.copy(alpha = 0.08f) else Color.Transparent)
                    .semantics(mergeDescendants = true) { contentDescription = "الكلمة ${words.getOrElse(i - 1) { "" }}: ${secs(da)} مقابل ${secs(db)}" }
            ) {
                Text(words.getOrElse(i - 1) { "" }, color = palette.text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(0.9f), maxLines = 1)
                Canvas(Modifier.weight(2.1f).height(18.dp)) {
                    val wa = size.width * da / max
                    val wb = size.width * db / max
                    drawRoundRect(palette.accent, topLeft = Offset(size.width - wa, 0f), size = Size(wa, size.height * 0.45f), cornerRadius = CornerRadius(6f))
                    drawRoundRect(COLOR_B, topLeft = Offset(size.width - wb, size.height * 0.55f), size = Size(wb, size.height * 0.45f), cornerRadius = CornerRadius(6f))
                }
            }
        }
    }
}

@Composable
private fun ReciterPick(label: String, chosen: ReciterInfo, all: List<ReciterInfo>, color: Color, palette: NoorPalette, modifier: Modifier, onPick: (ReciterInfo) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(color.copy(alpha = 0.12f))
                .clickable { open = true }.padding(10.dp)
        ) {
            Label(label, palette)
            Text(chosen.nameArabic, color = color, fontWeight = FontWeight.Bold, maxLines = 1)
            Label(chosen.style, palette)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = palette.surface) {
            all.forEach { r ->
                DropdownMenuItem(text = { Text("${r.nameArabic} • ${r.style}", color = palette.text) }, onClick = { open = false; onPick(r) })
            }
        }
    }
}
