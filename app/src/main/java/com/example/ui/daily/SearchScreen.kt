package com.example.ui.daily

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.data.local.Reciters
import com.example.data.model.SurahMeta
import com.example.domain.ArabicText
import com.example.library.Hisn
import com.example.library.HisnChapter
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The parts of the search that need no Quran text, so they can be tested. */
object GlobalSearch {
    data class Place(val surah: Int, val ayah: Int)

    private fun digits(s: String) = s.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")

    /** "البقرة ٢٥٥", "2:255": one ayah. */
    fun place(query: String): Place? {
        val q = digits(query).trim()
        Regex("^(\\d{1,3})\\s*[:/]\\s*(\\d{1,3})$").find(q)?.let { m -> return valid(m.groupValues[1].toInt(), m.groupValues[2].toInt()) }
        val ayah = Regex("(\\d{1,3})\\s*$").find(q) ?: return null
        val name = key(q.substring(0, ayah.range.first))
        if (name.isEmpty()) return null
        val s = QuranStaticCatalog.allSurahs.firstOrNull { key(it.nameArabic) == name } ?: return null
        return valid(s.number, ayah.groupValues[1].toInt())
    }

    /** "صفحة ٥٠": a page of the mushaf. */
    fun page(query: String): Int? = Regex("^(صفحه|الصفحه)\\s*(\\d{1,3})$").find(digits(query).trim().replace('ة', 'ه'))?.groupValues?.get(2)?.toInt()?.takeIf { it in 1..604 }

    fun surahs(query: String): List<SurahMeta> {
        val k = key(query)
        val n = digits(query).trim().toIntOrNull()
        if (n != null) return QuranStaticCatalog.allSurahs.filter { it.number == n }
        // Two surahs have a one-letter name: ص and ق.
        if (k.length < 2) return QuranStaticCatalog.allSurahs.filter { k.isNotEmpty() && key(it.nameArabic) == k }
        return QuranStaticCatalog.allSurahs.filter { k in key(it.nameArabic) }.sortedByDescending { key(it.nameArabic).startsWith(k) }
    }

    private fun valid(surah: Int, ayah: Int): Place? = QuranStaticCatalog.allSurahs.firstOrNull { it.number == surah }?.takeIf { ayah in 1..it.ayahCount }?.let { Place(surah, ayah) }

    /** Surah names without "سورة", "آية", "ال" or spaces. */
    private fun key(s: String): String = ArabicText.normalize(s).split(' ').filter { it != "سوره" && it != "ايه" }.joinToString("") { it.removePrefix("ال") }
}

/** One box for the whole app: ayat, surahs, adhkar, reciters and features. */
@Composable
fun SearchScreen(viewModel: NoorMainViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    var query by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (query.isEmpty()) runCatching { focus.requestFocus() } }
    DailyPage(palette) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            singleLine = true,
            placeholder = { Text("آية، سورة، ذكر، شيخ، أو ميزة…", color = palette.textSecondary) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.accent) },
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("global_search")
        )
        if (query.isBlank()) {
            Label("جرّب:", palette)
            Choices(listOf("البقرة ٢٥٥", "صفحة ٥٠", "الصبر", "الكهف", "المنشاوي", "القبلة").map { it to it }, { false }, palette) { query = it }
        } else Results(viewModel, query, palette, onOpen)
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Results(viewModel: NoorMainViewModel, query: String, palette: NoorPalette, onOpen: (String) -> Unit) {
    val place = remember(query) { GlobalSearch.place(query) }
    val page = remember(query) { GlobalSearch.page(query) }
    val surahs = remember(query) { GlobalSearch.surahs(query) }
    val features = remember(query) { Hub.search(query).take(6) }
    val reciters = remember(query) { if (query.trim().length < 3) emptyList() else Reciters.search(query) }
    val context = LocalContext.current
    val adhkar by produceState(emptyList<HisnChapter>(), query) {
        value = emptyList()
        if (query.trim().length < 3) return@produceState
        delay(250)
        val all = Hisn.load(context)
        value = withContext(Dispatchers.Default) { Hisn.search(all, query) }
    }
    // Null while the Quran is being searched.
    val ayat by produceState<List<com.example.data.quran.QuranVerse>?>(null, query) { value = null; delay(250); value = viewModel.findAyat(query) }
    fun ayah(s: Int, a: Int) { viewModel.openAyah(s, a); onOpen("MUSHAF") }

    if (place != null || page != null) Panel(palette, highlighted = true) {
        place?.let { p -> Hit("سورة ${surahName(p.surah)} • آية ${ar(p.ayah)}", viewModel.verse(p.surah, p.ayah)?.text.orEmpty(), palette, "search_place") { ayah(p.surah, p.ayah) } }
        page?.let { p -> Hit("صفحة ${ar(p)}", "افتحها في المصحف", palette) { viewModel.openPage(p); onOpen("MUSHAF") } }
    }
    if (surahs.isNotEmpty()) Group("السور", surahs.size, palette) {
        surahs.take(5).forEach { s -> Hit("سورة ${s.nameArabic}", "${s.revelationType} • ${ar(s.ayahCount)} آية • صفحة ${ar(s.startPage)}", palette) { ayah(s.number, 1) } }
    }
    val stories = remember(query) { com.example.stories.Stories.search(query) }
    if (stories.isNotEmpty()) Group("قصص القرآن", stories.size, palette) {
        stories.take(4).forEach { s -> Hit("${s.glyph} ${s.name}", "${ar(s.ayat)} آية", palette, "search_story_${s.key}") { viewModel.storyToOpen = s.key; onOpen("stories") } }
    }
    if (features.isNotEmpty()) Group("المميزات", features.size, palette) {
        features.forEach { f -> Hit("${f.glyph} ${f.title}", f.description, palette, "search_${f.key}") { onOpen(f.key) } }
    }
    if (reciters.isNotEmpty()) Group("القراء", reciters.size, palette) {
        reciters.take(5).forEach { r -> Hit("🎧 ${r.nameArabic}", "${r.style} — دوس عشان يبقى قارئك", palette, "search_${r.id}") { viewModel.selectReciter(r) } }
    }
    if (adhkar.isNotEmpty()) Group("حصن المسلم", adhkar.size, palette) {
        adhkar.take(5).forEach { c -> Hit(c.title, "${ar(c.items.size)} ذكر", palette) { viewModel.openHisn(c.id); onOpen("hisn") } }
    }
    val found = ayat
    when {
        found == null -> Label("بدوّر في الآيات…", palette)
        found.isNotEmpty() -> {
            var all by remember(query) { mutableStateOf(false) }
            Group("الآيات", found.size, palette) {
                found.take(if (all) 60 else 8).forEach { v -> Hit("سورة ${surahName(v.surah)} • آية ${ar(v.ayah)}", v.text, palette) { ayah(v.surah, v.ayah) } }
                if (!all && found.size > 8) Text("اعرض أكتر", color = palette.accent, fontWeight = FontWeight.Bold, modifier = Modifier.clickable { all = true }.padding(vertical = 12.dp))
            }
        }
        place == null && page == null && surahs.isEmpty() && features.isEmpty() && reciters.isEmpty() && adhkar.isEmpty() && stories.isEmpty() ->
            Label("مفيش نتيجة. جرّب كلمة أقصر، أو دوّر بالمعنى من «اسأل المصحف».", palette)
    }
}

@Composable
private fun Group(title: String, count: Int, palette: NoorPalette, content: @Composable () -> Unit) {
    Panel(palette) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Title(title, palette, Modifier.weight(1f))
            Label(ar(count), palette)
        }
        content()
    }
}

@Composable
private fun Hit(title: String, detail: String, palette: NoorPalette, tag: String = "", onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).testTag(tag).padding(vertical = 8.dp)) {
        Text(title, color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyLarge)
        if (detail.isNotEmpty()) Text(detail, color = palette.textSecondary, fontFamily = AmiriFontFamily, fontSize = 17.sp, lineHeight = 28.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
