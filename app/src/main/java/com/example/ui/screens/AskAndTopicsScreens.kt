package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.data.quran.QuranVerse
import com.example.domain.QuranTopics
import com.example.ui.components.NoorCard
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import kotlin.math.cos
import kotlin.math.sin

private val ASK_EXAMPLES = listOf(
    "إيه حكم الربا في القرآن؟",
    "ماذا قال القرآن عن بر الوالدين؟",
    "آيات تطمئن القلب وقت الحزن",
    "صفات المؤمنين في القرآن",
    "حقوق الزوجة في القرآن"
)

@Composable
private fun VerseRefCard(v: QuranVerse, point: String?, tafsir: String?, palette: NoorPalette, onOpen: () -> Unit, onPlay: () -> Unit) {
    val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == v.surah }?.nameArabic.orEmpty()
    Column(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.card)
            .border(1.dp, palette.accent.copy(alpha = 0.18f), RoundedCornerShape(14.dp)).clickable(onClick = onOpen).padding(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("سورة $name • الآية ${arabicNumber(v.ayah)}", color = palette.accent, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onPlay, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.PlayArrow, contentDescription = "استمع", tint = palette.accent) }
        }
        Text(v.text, fontFamily = AmiriFontFamily, fontSize = 19.sp, color = palette.text)
        if (!point.isNullOrBlank()) Text("وجه الدلالة: $point", color = palette.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        if (!tafsir.isNullOrBlank()) Text("التفسير الميسر: $tafsir", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Ask the mushaf: a question answered from the ayat, with tafsir and sources. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AskMushafScreen(viewModel: NoorMainViewModel, onOpenMushaf: () -> Unit) {
    val palette = LocalNoorPalette.current
    val state by viewModel.ask.collectAsState()
    var q by remember { mutableStateOf((state as? NoorMainViewModel.AskState.Ready)?.question.orEmpty()) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            NoorCard(highlighted = true) {
                Text("اسأل المصحف", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = palette.accent)
                Text("اسأل عن أي حكم أو موضوع، وتظهر لك الآيات نفسها مع تفسيرها ووجه الدلالة والمصادر.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = q,
                    onValueChange = { q = it },
                    placeholder = { Text("مثال: ماذا قال القرآن عن الصبر؟") },
                    trailingIcon = { IconButton(onClick = { viewModel.askTheMushaf(q) }, modifier = Modifier.testTag("ask_go")) { Icon(Icons.Default.Search, contentDescription = "اسأل", tint = palette.accent) } },
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onSearch = { viewModel.askTheMushaf(q) }),
                    colors = noorFieldColors(palette),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("ask_field")
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    ASK_EXAMPLES.forEach { ex ->
                        Text(ex, color = palette.text, style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(palette.card).clickable { q = ex; viewModel.askTheMushaf(ex) }.padding(horizontal = 10.dp, vertical = 6.dp))
                    }
                }
            }
        }
        when (val st = state) {
            NoorMainViewModel.AskState.Idle -> Unit
            is NoorMainViewModel.AskState.Loading -> item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = palette.accent, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("أبحث في الآيات عن: ${st.question}", color = palette.textSecondary)
                }
            }
            NoorMainViewModel.AskState.NoKey -> item { NoorCard { Text("«اسأل المصحف» يعمل بالمساعد الذكي: أضف مفتاح Gemini أو Grok من شاشة المساعد.", color = palette.text) } }
            is NoorMainViewModel.AskState.Error -> item { NoorCard { Text(st.message, color = palette.textSecondary) } }
            is NoorMainViewModel.AskState.Ready -> {
                item {
                    NoorCard {
                        Text("الخلاصة", style = MaterialTheme.typography.titleMedium, color = palette.accent)
                        Text(st.answer, color = palette.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                    }
                }
                items(st.ayat, key = { it.verse.globalNumber }) { a ->
                    VerseRefCard(a.verse, a.point, a.tafsir, palette,
                        onOpen = { viewModel.openAyah(a.verse.surah, a.verse.ayah); onOpenMushaf() },
                        onPlay = { viewModel.playVerses(listOf(a.verse)) })
                }
                if (st.note.isNotBlank()) item {
                    Text("المصادر والتنبيه: ${st.note}", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(4.dp))
                }
            }
        }
    }
}

/** Topic map: a radial network linking a theme to its branches and their ayat. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopicMapScreen(viewModel: NoorMainViewModel, onOpenMushaf: () -> Unit) {
    val palette = LocalNoorPalette.current
    val state by viewModel.topic.collectAsState()
    var selectedBranch by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { if (state is NoorMainViewModel.TopicState.Idle) viewModel.loadTopic(QuranTopics.starters.first()) }
    LaunchedEffect(state) { selectedBranch = 0 }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("خريطة موضوعات القرآن", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = palette.accent)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                QuranTopics.starters.forEach { t ->
                    val sel = (state as? NoorMainViewModel.TopicState.Ready)?.graph?.topic == t || (state as? NoorMainViewModel.TopicState.Loading)?.topic == t
                    Text(t, color = if (sel) palette.background else palette.text, style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (sel) palette.accent else palette.card).clickable { viewModel.loadTopic(t) }.padding(horizontal = 10.dp, vertical = 6.dp))
                }
            }
        }
        when (val st = state) {
            NoorMainViewModel.TopicState.Idle -> Unit
            is NoorMainViewModel.TopicState.Loading -> item {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(12.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), color = palette.accent, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("أرسم شبكة «${st.topic}»…", color = palette.textSecondary)
                }
            }
            is NoorMainViewModel.TopicState.Error -> item { NoorCard { Text(st.message, color = palette.textSecondary) } }
            is NoorMainViewModel.TopicState.Ready -> {
                val g = st.graph
                item { TopicNetwork(g, selectedBranch, palette) { selectedBranch = it } }
                if (!st.fromAi) item { Text("خريطة مبسطة بالبحث في النص. أضف مفتاح Gemini لخريطة أعمق.", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall) }
                g.branches.getOrNull(selectedBranch)?.let { b ->
                    item { Text(b.title, style = MaterialTheme.typography.titleMedium, color = palette.accent) }
                    items(b.verses, key = { "t${it.globalNumber}" }) { v ->
                        VerseRefCard(v, null, null, palette, onOpen = { viewModel.openAyah(v.surah, v.ayah); onOpenMushaf() }, onPlay = { viewModel.playVerses(listOf(v)) })
                    }
                }
                if (g.related.isNotEmpty()) item {
                    Text("موضوعات مرتبطة", style = MaterialTheme.typography.titleSmall, color = palette.text)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                        g.related.forEach { r ->
                            Text("↔ $r", color = palette.accent, style = MaterialTheme.typography.labelMedium,
                                modifier = Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(12.dp)).clickable { viewModel.loadTopic(r) }.padding(horizontal = 10.dp, vertical = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicNetwork(g: com.example.domain.TopicGraph, selected: Int, palette: NoorPalette, onSelect: (Int) -> Unit) {
    val n = g.branches.size.coerceAtLeast(1)
    val accent = palette.accent
    val line = palette.accent.copy(alpha = 0.35f)
    val leaf = palette.textSecondary.copy(alpha = 0.6f)
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(18.dp)).background(palette.card)) {
        val w = maxWidth
        val radius = 0.34f
        fun pos(i: Int): Pair<Float, Float> {
            val ang = -Math.PI / 2 + 2 * Math.PI * i / n
            return (0.5f + radius * cos(ang).toFloat()) to (0.5f + radius * sin(ang).toFloat())
        }
        Canvas(modifier = Modifier.fillMaxSize()) {
            val c = Offset(size.width / 2, size.height / 2)
            g.branches.forEachIndexed { i, b ->
                val (x, y) = pos(i)
                val p = Offset(x * size.width, y * size.height)
                drawLine(if (i == selected) accent else line, c, p, strokeWidth = if (i == selected) 4f else 2f)
                // Ayah leaves fan out beyond each branch.
                b.verses.forEachIndexed { k, _ ->
                    val ang = Math.atan2((p.y - c.y).toDouble(), (p.x - c.x).toDouble()) + (k - (b.verses.size - 1) / 2.0) * 0.28
                    val leafPos = Offset(p.x + (size.width * 0.12f * cos(ang)).toFloat(), p.y + (size.width * 0.12f * sin(ang)).toFloat())
                    drawLine(line, p, leafPos, strokeWidth = 1.5f)
                    drawCircle(if (i == selected) accent else leaf, radius = 5.dp.toPx(), center = leafPos)
                }
            }
        }
        // Centre node.
        Box(
            modifier = Modifier.size(w * 0.26f).align(Alignment.Center).clip(CircleShape).background(accent),
            contentAlignment = Alignment.Center
        ) { Text(g.topic, color = palette.background, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 17.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(6.dp)) }
        g.branches.forEachIndexed { i, b ->
            val (x, y) = pos(i)
            val nodeW = w * 0.27f
            Box(
                modifier = Modifier
                    .offset(x = w * x - nodeW / 2, y = w * y - 20.dp)
                    .width(nodeW)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (i == selected) accent.copy(alpha = 0.9f) else palette.surface)
                    .border(1.dp, accent.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .clickable { onSelect(i) }
                    .padding(horizontal = 4.dp, vertical = 6.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(b.title, color = if (i == selected) palette.background else palette.text, style = MaterialTheme.typography.labelSmall,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(modifier = Modifier.height(1.dp).background(Color.Transparent))
    }
}
