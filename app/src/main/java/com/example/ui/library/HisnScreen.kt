package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.deep.Haptics
import com.example.library.Hisn
import com.example.library.HisnChapter
import com.example.library.HisnStore
import com.example.library.HisnZekr
import com.example.ui.daily.Ring
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.theme.QuranFontFamily
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.launch

/** «حصن المسلم»: every chapter, and a reader that counts. */
@Composable
fun HisnScreen(viewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val chapters by produceState(emptyList<HisnChapter>()) { value = Hisn.load(context) }
    val open by viewModel.hisnChapter.collectAsState()
    val chapter = chapters.firstOrNull { it.id == open }
    if (chapter != null) {
        BackHandler { viewModel.openHisn(null) }
        key(chapter.id) { Reader(viewModel, chapter, palette) }
    } else if (chapters.isNotEmpty()) Chapters(viewModel, chapters, palette)
}

/** The four chapters of every day; also shown on the prayer page. */
@Composable
fun HisnDaily(viewModel: NoorMainViewModel, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val chapters by produceState(emptyList<HisnChapter>()) { value = Hisn.load(context) }
    val counters by viewModel.todayCounters.collectAsState()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(Hisn.MORNING to "☀️ الصباح", Hisn.EVENING to "🌇 المساء", Hisn.AFTER_PRAYER to "🕌 بعد الصلاة", Hisn.SLEEP to "🌙 النوم").chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { (id, label) ->
                    val c = chapters.firstOrNull { it.id == id }
                    val p = c?.progress(counters) ?: 0f
                    val shape = RoundedCornerShape(18.dp)
                    Row(
                        Modifier.weight(1f).clip(shape).background(palette.card).border(1.dp, palette.accent.copy(alpha = if (id == Hisn.forNow()) 0.8f else 0.16f), shape)
                            .clickable { onOpen(id) }.testTag("hisn_$id").padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(label, color = palette.text, fontWeight = FontWeight.Bold)
                            Label(if (c == null) "" else "${ar(c.items.size)} ذكر", palette)
                        }
                        Ring(p, palette, size = 42.dp, stroke = 4.dp, color = if (p >= 1f) palette.highlight else palette.accent) { if (p >= 1f) Text("✓", color = palette.highlight, fontWeight = FontWeight.Bold) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Chapters(viewModel: NoorMainViewModel, chapters: List<HisnChapter>, palette: NoorPalette) {
    val context = LocalContext.current
    val store = remember { HisnStore.get(context) }
    val favourites by store.favourites.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var group by rememberSaveable { mutableStateOf<String?>(null) }
    val found = remember(query, chapters) { Hisn.search(chapters, query) }
    LazyColumn(Modifier.fillMaxSize().background(palette.background), contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item(key = "search") {
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("دوّر في ${ar(chapters.size)} باب: سفر، كرب، مطر…", color = palette.textSecondary) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.accent) },
                shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth().testTag("hisn_search")
            )
        }
        if (query.isNotBlank()) {
            items(found, key = { it.id }) { ChapterRow(it, it.id in favourites, palette, { store.toggle(it.id) }) { viewModel.openHisn(it.id) } }
            if (found.isEmpty()) item(key = "none") { Label("مفيش باب فيه الكلمة دي.", palette) }
            return@LazyColumn
        }
        item(key = "daily") { HisnDaily(viewModel, palette) { viewModel.openHisn(it) } }
        val starred = chapters.filter { it.id in favourites }
        if (starred.isNotEmpty()) {
            item(key = "fav") { Title("المفضّلة", palette) }
            items(starred, key = { "f_${it.id}" }) { ChapterRow(it, true, palette, { store.toggle(it.id) }) { viewModel.openHisn(it.id) } }
        }
        chapters.groupBy { it.group }.forEach { (name, list) ->
            item(key = "g_$name") {
                Panel(palette, Modifier.testTag("hisn_group_$name"), onClick = { group = if (group == name) null else name }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Title(name, palette, Modifier.weight(1f))
                        Label("${ar(list.size)} باب", palette)
                        Text(if (group == name) "  ▴" else "  ▾", color = palette.accent)
                    }
                }
            }
            if (group == name) items(list, key = { it.id }) { ChapterRow(it, it.id in favourites, palette, { store.toggle(it.id) }) { viewModel.openHisn(it.id) } }
        }
        item(key = "about") { Label("من كتاب «حصن المسلم» لسعيد بن علي القحطاني، والتخريج منقول منه. لو لقيت خطأ في نص، قولنا نصلّحه.", palette) }
    }
}

@Composable
private fun ChapterRow(c: HisnChapter, starred: Boolean, palette: NoorPalette, onStar: () -> Unit, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(palette.surface).clickable(onClick = onOpen).testTag("hisn_row_${c.id}").padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(c.title, color = palette.text, fontFamily = AmiriFontFamily, fontSize = 19.sp, lineHeight = 32.sp, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        Label(ar(c.items.size), palette)
        IconButton(onClick = onStar) {
            Text(if (starred) "★" else "☆", color = palette.accent, fontSize = 22.sp, modifier = Modifier.semantics { contentDescription = if (starred) "شيل من المفضّلة" else "ضيف للمفضّلة" })
        }
    }
}

/** Ayat are drawn with the font of the mushaf, everything else with a book font. */
internal fun zekrText(text: String): AnnotatedString = buildAnnotatedString {
    var at = 0
    Regex("﴿[^﴾]*﴾").findAll(text).forEach { m ->
        append(text.substring(at, m.range.first))
        withStyle(SpanStyle(fontFamily = QuranFontFamily)) { append(m.value) }
        at = m.range.last + 1
    }
    append(text.substring(at))
}

@Composable
private fun Reader(viewModel: NoorMainViewModel, chapter: HisnChapter, palette: NoorPalette) {
    val context = LocalContext.current
    val counters by viewModel.todayCounters.collectAsState()
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    val doneCount = chapter.items.count { (counters[it.key] ?: 0) >= it.count }
    // Where today's reading stopped.
    LaunchedEffect(Unit) {
        val next = chapter.items.indexOfFirst { (counters[it.key] ?: 0) < it.count }
        if (next > 0) list.scrollToItem(next + 1)
    }
    Column(Modifier.fillMaxSize().background(palette.background)) {
        LinearProgressIndicator(progress = { doneCount / chapter.items.size.toFloat() }, color = palette.highlight, trackColor = palette.accent.copy(alpha = 0.12f), modifier = Modifier.fillMaxWidth().height(5.dp))
        LazyColumn(state = list, contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.testTag("hisn_reader")) {
            item(key = "title") {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(chapter.title, color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 42.sp, textAlign = TextAlign.Center)
                    Label(if (doneCount == chapter.items.size) "خلّصتها النهارده، تقبّل الله 🌿" else "${ar(doneCount)} من ${ar(chapter.items.size)} • دوس على الذكر عشان تعدّ", palette)
                }
            }
            itemsIndexed(chapter.items, key = { _, z -> z.key }) { i, z ->
                ZekrCard(z, i + 1, counters[z.key] ?: 0, palette) { n ->
                    viewModel.setCounter(z.key, n)
                    if (n < z.count) { if (n > 0) Haptics.play(context, Haptics.Kind.TICK); return@ZekrCard }
                    val last = doneCount + 1 == chapter.items.size
                    Haptics.play(context, if (last) Haptics.Kind.MILESTONE else Haptics.Kind.FOUND)
                    if (last) viewModel.recordAdhkarCompleted(chapter.title, chapter.title, chapter.items.sumOf { it.count }, chapter.items.sumOf { it.count })
                    else if (i < chapter.items.lastIndex) scope.launch { list.animateScrollToItem(i + 2) }
                }
            }
            if (doneCount > 0) item(key = "again") {
                BigAction("ابدأ الباب من الأول", palette, Modifier.fillMaxWidth(), filled = false) { chapter.items.forEach { viewModel.setCounter(it.key, 0) }; scope.launch { list.scrollToItem(0) } }
            }
            item(key = "end") { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun ZekrCard(z: HisnZekr, number: Int, count: Int, palette: NoorPalette, onCount: (Int) -> Unit) {
    val context = LocalContext.current
    val done = count >= z.count
    val shape = RoundedCornerShape(20.dp)
    var showSource by rememberSaveable { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(shape).background(if (done) palette.highlight.copy(alpha = 0.10f) else palette.card)
            .border(1.dp, if (done) palette.highlight.copy(alpha = 0.5f) else palette.accent.copy(alpha = 0.18f), shape)
            .clickable(enabled = !done, onClickLabel = "عدّ مرة") { onCount(count + 1) }.testTag("zekr_$number").padding(16.dp)
    ) {
        Text(remember(z.text) { zekrText(z.text) }, color = palette.text, fontFamily = AmiriFontFamily, fontSize = 22.sp, lineHeight = 42.sp)
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.clip(RoundedCornerShape(12.dp)).background(if (done) palette.highlight else palette.accent).padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text(if (done) "✓ ${ar(z.count)}" else "${ar(count)} / ${ar(z.count)}", color = palette.background, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.weight(1f))
            if (count > 0) Text("إعادة", color = palette.textSecondary, modifier = Modifier.clickable { onCount(0) }.padding(10.dp))
            if (z.source.isNotBlank()) Text(if (showSource) "إخفاء" else "الفضل والمصدر", color = palette.accent, modifier = Modifier.clickable { showSource = !showSource }.padding(10.dp))
            IconButton(onClick = {
                val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain").putExtra(android.content.Intent.EXTRA_TEXT, "${z.text}\n\n${z.source}")
                runCatching { context.startActivity(android.content.Intent.createChooser(send, "مشاركة الذكر")) }
            }) { Icon(Icons.Default.Share, contentDescription = "مشاركة الذكر", tint = palette.textSecondary) }
        }
        if (showSource) Label(z.source, palette, Modifier.padding(top = 4.dp))
    }
}
