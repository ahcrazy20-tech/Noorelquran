package com.example.ui.deep

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.deep.Sibling
import com.example.ui.library.ChipTabs
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette

private val TABS = listOf("آية بآية", "أكثر المتشابهات", "اختبرني", "بتلخبطني")

/**
 * The mutashabihat engine: look-alike ayat with the differing words coloured, the biggest families
 * of repeated ayat, a "which surah?" drill, and the pairs the user actually confuses.
 */
@Composable
fun MutashabihatScreen(vm: DeepViewModel, startSurah: Int, startAyah: Int, onOpenAyah: (Int, Int) -> Unit) {
    val palette = LocalNoorPalette.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var surah by rememberSaveable { mutableIntStateOf(startSurah.coerceAtLeast(1)) }
    var ayah by rememberSaveable { mutableIntStateOf(startAyah.coerceAtLeast(1)) }
    val corpus by vm.corpus.collectAsState()

    Column(Modifier.fillMaxSize().background(palette.background).padding(horizontal = 12.dp)) {
        ChipTabs(TABS, tab, palette) { tab = it }
        if (corpus == null) {
            Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = palette.accent)
            }
            return@Column
        }
        when (tab) {
            0 -> AyahSiblingsTab(vm, surah, ayah, palette, onPick = { s, a -> surah = s; ayah = a }, onOpenAyah = onOpenAyah)
            1 -> GroupsTab(vm, palette, onPick = { s, a -> surah = s; ayah = a; tab = 0 })
            2 -> QuizTab(vm, palette, onOpenAyah)
            else -> ConfusionsTab(vm, palette, onPick = { s, a -> surah = s; ayah = a; tab = 0 })
        }
    }
}

@Composable
private fun AyahSiblingsTab(vm: DeepViewModel, surah: Int, ayah: Int, palette: NoorPalette, onPick: (Int, Int) -> Unit, onOpenAyah: (Int, Int) -> Unit) {
    val corpus by vm.corpus.collectAsState()
    val c = corpus ?: return
    var siblings by remember(surah, ayah) { mutableStateOf<List<Sibling>?>(null) }
    LaunchedEffect(surah, ayah) { siblings = vm.siblings(surah, ayah) }
    val idx = c.indexOf(surah, ayah)
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { AyahPicker(surah, ayah, palette, onPick) }
        if (idx >= 0) item {
            Panel(palette, highlighted = true) {
                Title("${vm.surahName(surah)} • ${ar(ayah)}", palette)
                QuranLine(AnnotatedString(c.verses[idx].text), palette)
            }
        }
        val list = siblings
        when {
            list == null -> item { Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = palette.accent) } }
            list.isEmpty() -> item { Label("مفيش آيات شديدة الشبه بالآية دي. الحمد لله، دي سهلة 🙂", palette, Modifier.padding(8.dp)) }
            else -> {
                item { Label("${ar(list.size)} آية شبهها. الكلمات الملوّنة هي اللي بتفرق، وده بالظبط اللي بيلخبط في الحفظ.", palette) }
                items(list, key = { it.verse.globalNumber }) { s -> SiblingCard(vm, s, idx, palette, onOpenAyah) }
            }
        }
    }
}

@Composable
private fun SiblingCard(vm: DeepViewModel, s: Sibling, targetIndex: Int, palette: NoorPalette, onOpenAyah: (Int, Int) -> Unit) {
    val corpus by vm.corpus.collectAsState()
    val c = corpus ?: return
    val hl = palette.highlight
    val bg = palette.highlight.copy(alpha = 0.14f)
    val accentBg = palette.accent.copy(alpha = 0.14f)
    Panel(palette, onClick = { onOpenAyah(s.verse.surah, s.verse.ayah) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("${vm.surahName(s.verse.surah)} • ${ar(s.verse.ayah)} • ص ${ar(s.verse.page)}", color = palette.accent, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text("تشابه ${ar((s.score * 100).toInt().coerceAtMost(100))}٪", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
        }
        QuranLine(diffText(c.tokens[s.verse.globalNumber - 1], s.siblingSame, hl, bg), palette, 20)
        Label("وفي آيتك:", palette, Modifier.padding(top = 4.dp))
        QuranLine(diffText(c.tokens[targetIndex], s.targetSame, palette.accent, accentBg), palette, 17)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupsTab(vm: DeepViewModel, palette: NoorPalette, onPick: (Int, Int) -> Unit) {
    val groups by vm.groups.collectAsState()
    LaunchedEffect(Unit) { vm.loadGroups() }
    val list = groups
    if (list == null) {
        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = palette.accent)
            Label("بحسب المتشابهات في المصحف كله على موبايلك… أول مرة بس", palette, Modifier.padding(top = 10.dp))
        }
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { Label("${ar(list.size)} عائلة آيات متشابهة، الأكبر الأول. اضغط أي موضع تشوف الفروق.", palette) }
        items(list.take(300)) { g ->
            val head = g.members.first()
            Panel(palette) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(palette.accent).padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Text("×${ar(g.size)}", color = palette.background, fontWeight = FontWeight.Bold)
                    }
                    Text("  ${vm.surahName(head.surah)} ${ar(head.ayah)}", color = palette.accent, fontWeight = FontWeight.Bold)
                }
                QuranLine(AnnotatedString(head.text), palette, 19, Modifier.padding(vertical = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    g.members.take(40).forEach { v ->
                        Text(
                            "${vm.surahName(v.surah)} ${ar(v.ayah)}",
                            color = palette.text,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(palette.surface)
                                .clickable { onPick(v.surah, v.ayah) }.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuizTab(vm: DeepViewModel, palette: NoorPalette, onOpenAyah: (Int, Int) -> Unit) {
    val quiz by vm.quiz.collectAsState()
    val corpus by vm.corpus.collectAsState()
    LaunchedEffect(Unit) { if (vm.quiz.value == null) vm.nextQuiz() }
    val q = quiz
    val c = corpus
    if (q == null || c == null) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = palette.accent) }
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Title("الآية دي من أنهي سورة؟", palette, Modifier.weight(1f))
                Text("${ar(q.score)} / ${ar(q.asked)}", color = palette.accent, fontWeight = FontWeight.Bold)
            }
            if (q.asked > 0) LinearProgressIndicator(
                progress = { q.score.toFloat() / q.asked },
                color = palette.accent, trackColor = palette.accent.copy(alpha = 0.15f),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
        }
        item {
            Panel(palette, highlighted = true) {
                QuranLine(AnnotatedString(q.target.text), palette, 22, Modifier.semantics { contentDescription = "الآية المطلوبة" })
            }
        }
        items(q.options, key = { it.globalNumber }) { opt ->
            val answered = q.chosen != null
            val isRight = opt.globalNumber == q.target.globalNumber
            val isChosen = q.chosen?.globalNumber == opt.globalNumber
            val color = when {
                answered && isRight -> palette.accent
                answered && isChosen -> palette.error
                else -> palette.textSecondary
            }
            Panel(palette, highlighted = answered && (isRight || isChosen), onClick = if (answered) null else ({ vm.answerQuiz(opt) })) {
                Text("سورة ${vm.surahName(opt.surah)}" + if (answered && isRight) "  ✓" else if (answered && isChosen) "  ✗" else "", color = color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                if (answered && !isRight) {
                    // Show the look-alike from this surah, with its differences.
                    val sib = q.siblings.firstOrNull { it.verse.surah == opt.surah }
                    if (sib != null) QuranLine(diffText(c.tokens[sib.verse.globalNumber - 1], sib.siblingSame, palette.error, palette.error.copy(alpha = 0.12f)), palette, 17)
                }
            }
        }
        if (q.chosen != null) item {
            if (!q.correct) Label("سجّلنا الآيتين في «بتلخبطني» عشان نرجّعهم لك في المراجعة.", palette)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                BigAction("السؤال التالي", palette, Modifier.weight(1f)) { vm.nextQuiz() }
                BigAction("افتح في المصحف", palette, Modifier.weight(1f), filled = false) { onOpenAyah(q.target.surah, q.target.ayah) }
            }
        }
    }
}

@Composable
private fun ConfusionsTab(vm: DeepViewModel, palette: NoorPalette, onPick: (Int, Int) -> Unit) {
    val items by vm.confusions.items.collectAsState()
    val corpus by vm.corpus.collectAsState()
    val c = corpus ?: return
    if (items.isEmpty()) {
        Label("لسه مفيش. لما تغلط في «اختبرني» بين آيتين، هيظهروا هنا عشان تراجعهم.", palette, Modifier.padding(16.dp))
        return
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        items(items, key = { "${it.a}|${it.b}" }) { conf ->
            val va = c.verses[conf.a - 1]
            val vb = c.verses[conf.b - 1]
            var flags by remember(conf.a, conf.b) { mutableStateOf<Pair<List<Boolean>, List<Boolean>>?>(null) }
            LaunchedEffect(conf.a, conf.b) {
                flags = com.example.deep.MutashabihatEngine.get(vm.getApplication<android.app.Application>()).diff(conf.a - 1, conf.b - 1)
            }
            Panel(palette) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("لخبطت بينهم ${ar(conf.count)} مرة", color = palette.error, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text("اتقنتها ✓", color = palette.accent, modifier = Modifier.clickable { vm.confusions.resolve(conf.a, conf.b) }.padding(6.dp))
                }
                Text("${vm.surahName(va.surah)} ${ar(va.ayah)}", color = palette.accent, modifier = Modifier.clickable { onPick(va.surah, va.ayah) })
                QuranLine(diffText(c.tokens[conf.a - 1], flags?.first ?: emptyList(), palette.accent, palette.accent.copy(alpha = 0.14f)), palette, 18)
                Text("${vm.surahName(vb.surah)} ${ar(vb.ayah)}", color = palette.highlight, modifier = Modifier.clickable { onPick(vb.surah, vb.ayah) }.padding(top = 6.dp))
                QuranLine(diffText(c.tokens[conf.b - 1], flags?.second ?: emptyList(), palette.highlight, palette.highlight.copy(alpha = 0.14f)), palette, 18)
            }
        }
    }
}
