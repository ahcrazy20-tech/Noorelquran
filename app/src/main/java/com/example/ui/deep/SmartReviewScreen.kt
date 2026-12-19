package com.example.ui.deep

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.hifz.ReviewGrade
import com.example.ui.library.ChipTabs
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import java.util.concurrent.TimeUnit

private val TABS = listOf("مراجعة اليوم", "خريطة الضعف")

/**
 * Smart review: word-by-word self check of a memorized page. Each word the user misses is saved
 * (weak words), the page grade comes from the misses, and FSRS-5 plans the next review for 90%
 * retention. The weakness map shows where exactly the memorisation is shaky.
 */
@Composable
fun SmartReviewScreen(vm: DeepViewModel, currentPage: Int, onOpenAyah: (Int, Int) -> Unit) {
    val palette = LocalNoorPalette.current
    val session by vm.review.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize().background(palette.background).padding(horizontal = 12.dp)) {
        val s = session
        if (s != null) {
            ReviewSessionView(vm, s, palette)
            return@Column
        }
        ChipTabs(TABS, tab, palette) { tab = it }
        if (tab == 0) DueList(vm, currentPage, palette) else WeaknessMap(vm, palette, onOpenAyah)
    }
}

@Composable
private fun DueList(vm: DeepViewModel, currentPage: Int, palette: NoorPalette) {
    val hifz by vm.hifz.collectAsState()
    val now = System.currentTimeMillis()
    val cards = hifz.cards.values.sortedBy { it.recall(now) }
    var page by rememberSaveable { mutableIntStateOf(currentPage.coerceIn(1, 604)) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Panel(palette) {
                Title("ازاي بتشتغل؟", palette)
                Label("اقرأ من حفظك، وبعدين اكشف كلمة كلمة: «عرفتها» لو كانت في بالك، «تعثرت» لو لأ. الكلمات اللي بتتعثر فيها بتتسجل، والتطبيق بيحسب موعد المراجعة الجاية بخوارزمية FSRS-5 (نفس اللي في Anki) عشان تفضل فاكر الصفحة بنسبة ٩٠٪ بأقل مراجعات.", palette)
            }
        }
        item {
            Panel(palette) {
                Title("راجع صفحة", palette)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StepButton("−", palette) { page = (page - 1).coerceAtLeast(1) }
                    Text("صفحة ${ar(page)}", color = palette.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    StepButton("+", palette) { page = (page + 1).coerceAtMost(604) }
                    BigAction("ابدأ", palette) { vm.startReview(page) }
                }
            }
        }
        if (cards.isEmpty()) item {
            Label("لسه ما سجلتش صفحات محفوظة. أي صفحة تراجعها هنا هتتضاف لحفظك تلقائياً.", palette, Modifier.padding(8.dp))
        } else {
            val due = cards.count { it.dueAt <= now }
            item { Label("${ar(cards.size)} صفحة محفوظة • ${ar(due)} مستحقة الآن • الأضعف الأول", palette) }
            items(cards.take(200), key = { it.page }) { c ->
                val r = c.recall(now)
                val isDue = c.dueAt <= now
                Panel(palette, highlighted = isDue, onClick = { vm.startReview(c.page) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("صفحة ${ar(c.page)}", color = palette.accent, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(
                            if (isDue) "مستحقة الآن" else "بعد ${ar(TimeUnit.MILLISECONDS.toDays(c.dueAt - now).toInt().coerceAtLeast(0) + 1)} يوم",
                            color = if (isDue) palette.error else palette.textSecondary, style = MaterialTheme.typography.labelMedium
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
                        LinearProgressIndicator(
                            progress = { r.toFloat() },
                            color = lerp(palette.error, palette.accent, ((r - 0.6) / 0.4).toFloat().coerceIn(0f, 1f)),
                            trackColor = palette.accent.copy(alpha = 0.12f),
                            modifier = Modifier.weight(1f)
                        )
                        Text("  تذكّر ${ar((r * 100).toInt())}٪", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewSessionView(vm: DeepViewModel, s: DeepViewModel.ReviewSession, palette: NoorPalette) {
    val scroll = rememberScrollState()
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
            Title("مراجعة صفحة ${ar(s.page)}", palette, Modifier.weight(1f))
            Text("تعثرات: ${ar(s.stumbles.size)}", color = if (s.stumbles.isEmpty()) palette.accent else palette.error, fontWeight = FontWeight.Bold)
            Text("   ✕", color = palette.textSecondary, modifier = Modifier.clickable { vm.closeReview() }.padding(6.dp))
        }
        LinearProgressIndicator(
            progress = { if (s.words.isEmpty()) 1f else s.shown.toFloat() / s.words.size },
            color = palette.accent, trackColor = palette.accent.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth()
        )
        Box(Modifier.weight(1f).fillMaxWidth().padding(vertical = 10.dp).clip(RoundedCornerShape(18.dp)).background(palette.mushafPage).verticalScroll(scroll).padding(14.dp)) {
            val text = buildAnnotatedString {
                var lastGlobal = -1
                s.words.forEachIndexed { i, w ->
                    if (i >= s.shown) return@forEachIndexed
                    if (lastGlobal != -1 && w.global != lastGlobal) append(" ۝ ")
                    else if (i > 0) append(' ')
                    lastGlobal = w.global
                    if (i in s.stumbles) withStyle(SpanStyle(color = palette.error, fontWeight = FontWeight.Bold, background = palette.error.copy(alpha = 0.1f))) { append(w.token) }
                    else withStyle(SpanStyle(color = palette.mushafInk)) { append(w.token) }
                }
                if (!s.done) {
                    append(if (s.shown > 0) " " else "")
                    withStyle(SpanStyle(color = palette.accent, fontWeight = FontWeight.Bold)) { append("…؟") }
                }
            }
            androidx.compose.material3.Text(
                text, fontFamily = com.example.ui.theme.QuranFontFamily, fontSize = 22.sp, lineHeight = 42.sp
            )
        }
        val graded = s.graded
        when {
            graded != null -> {
                val hifz by vm.hifz.collectAsState()
                val card = hifz.cards[s.page]
                Panel(palette, highlighted = true, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Title("التقييم: ${graded.arabicName}", palette)
                    val days = card?.intervalDays ?: 1
                    Label("المراجعة الجاية بعد ${ar(days)} يوم. ${if (s.stumbles.isNotEmpty()) "الكلمات الحمرا اتسجلت في خريطة الضعف." else "ما شاء الله، ولا كلمة!"}", palette)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 10.dp)) {
                    BigAction("تمام", palette, Modifier.weight(1f)) { vm.closeReview() }
                    BigAction("صفحة بعدها", palette, Modifier.weight(1f), filled = false) { vm.startReview((s.page + 1).coerceAtMost(604)) }
                }
            }
            s.done -> Row(Modifier.padding(vertical = 10.dp)) {
                BigAction("إنهاء وحساب موعد المراجعة", palette, Modifier.fillMaxWidth()) { vm.finishReview() }
            }
            else -> Column(Modifier.padding(vertical = 8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigAction("تعثرت ✗", palette, Modifier.weight(1f).height(62.dp), color = palette.error) { vm.revealWord(false) }
                    BigAction("عرفتها ✓", palette, Modifier.weight(1.4f).height(62.dp)) { vm.revealWord(true) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    BigAction("الآية كلها تمام", palette, Modifier.weight(1f), filled = false) { vm.revealAyah() }
                    BigAction("إنهاء الآن", palette, Modifier.weight(1f), filled = false) { vm.finishReview() }
                }
            }
        }
    }
}

@Composable
private fun WeaknessMap(vm: DeepViewModel, palette: NoorPalette, onOpenAyah: (Int, Int) -> Unit) {
    val words by vm.weakWords.words.collectAsState()
    val corpus by vm.corpus.collectAsState()
    val c = corpus ?: return
    if (words.isEmpty()) {
        Label("لسه مفيش كلمات ضعيفة. راجع صفحة بالطريقة الذكية وهتظهر هنا الكلمات اللي بتقف عندها بالظبط.", palette, Modifier.padding(16.dp))
        return
    }
    val perAyah = remember(words) { vm.weakWords.perAyah() }
    val perSurah = remember(perAyah) {
        perAyah.entries.groupBy { c.verses[it.key - 1].surah }.mapValues { e -> e.value.sumOf { it.value } }
    }
    val maxSurah = (perSurah.values.maxOrNull() ?: 1).coerceAtLeast(1)
    var showAll by remember { mutableStateOf(false) }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Panel(palette) {
                Title("حرارة الضعف في المصحف", palette)
                Label("كل مربع سورة؛ كل ما يحمر كل ما التعثر فيها أكتر.", palette)
                // 114 cells, 12 per row.
                (0 until 10).forEach { row ->
                    Row(Modifier.padding(top = 4.dp)) {
                        (0 until 12).forEach { col ->
                            val n = row * 12 + col + 1
                            if (n <= 114) {
                                val v = (perSurah[n] ?: 0).toFloat() / maxSurah
                                Box(
                                    Modifier.weight(1f).height(20.dp).padding(1.5.dp).clip(RoundedCornerShape(4.dp))
                                        .background(if (v == 0f) palette.surface else lerp(palette.accent.copy(alpha = 0.35f), palette.error, v))
                                )
                            } else Box(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        item { Title("أضعف الآيات", palette) }
        val ranked = perAyah.entries.sortedByDescending { it.value }
        items(if (showAll) ranked.take(200) else ranked.take(25), key = { it.key }) { (global, total) ->
            val v = c.verses[global - 1]
            val weak = words.values.filter { it.global == global }.associate { it.word to it.count }
            val text = buildAnnotatedString {
                c.tokens[global - 1].forEachIndexed { i, t ->
                    if (i > 0) append(' ')
                    val n = weak[i + 1] ?: 0
                    if (n > 0) withStyle(SpanStyle(color = palette.error, fontWeight = FontWeight.Bold, background = palette.error.copy(alpha = (0.08f * n).coerceAtMost(0.3f)))) { append(t) }
                    else append(t)
                }
            }
            Panel(palette, onClick = { onOpenAyah(v.surah, v.ayah) }) {
                Row {
                    Text("${vm.surahName(v.surah)} • ${ar(v.ayah)} • ص ${ar(v.page)}", color = palette.accent, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("${ar(total)} تعثر", color = palette.error, style = MaterialTheme.typography.labelMedium)
                }
                QuranLine(text, palette, 19)
            }
        }
        if (!showAll && ranked.size > 25) item { BigAction("اعرض الكل", palette, filled = false) { showAll = true } }
        item {
            Row { Box(Modifier.width(1.dp)); BigAction("امسح سجل الضعف", palette, filled = false, color = palette.textSecondary) { vm.weakWords.clear() } }
        }
    }
}

private fun ReviewGrade.short(): String = arabicName
