package com.example.ui.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.khatmah.epochDayOf
import com.example.data.quran.QuranVerse
import com.example.library.BookEntry
import com.example.library.BookKind
import com.example.library.Books
import com.example.ui.components.NoorCard
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette

/** The ayah of the day for tadabbur: the same one for everybody on a given day. */
fun dailyTadabburGlobal(day: Long = epochDayOf(System.currentTimeMillis())): Int =
    (((day * 7919L) % 6236L + 6236L) % 6236L).toInt() + 1

/** «دقيقة تدبّر»: an ayah a day with its «تدبّر وعمل» notes, a short tadabbur clip, and your own reflection. */
@Composable
fun TadabburScreen(vm: LibraryViewModel, onOpenAyah: (Int, Int) -> Unit) {
    val palette = LocalNoorPalette.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var video by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(Unit) { vm.loadVideos() }
    val types by vm.videoTypes.collectAsState()
    val tabs = listOf("🌙 دقيقة اليوم", "🎬 مقاطع التدبّر") + types.map { "🎞 " + it.name }

    Column(Modifier.fillMaxSize().background(palette.background).padding(horizontal = 12.dp)) {
        ChipTabs(tabs, tab, palette) { tab = it }
        when (tab) {
            0 -> DailyTab(vm, palette, onOpenAyah) { url, title -> video = url to title }
            1 -> ClipsTab(vm, palette) { url, title -> video = url to title }
            else -> VideosTab(vm, types.getOrNull(tab - 2)?.id, palette) { url, title -> video = url to title }
        }
    }
    video?.let { (url, title) -> VideoDialog(url, title, palette) { video = null } }
}

@Composable
private fun DailyTab(vm: LibraryViewModel, palette: NoorPalette, onOpenAyah: (Int, Int) -> Unit, onVideo: (String, String) -> Unit) {
    var dayOffset by rememberSaveable { mutableIntStateOf(0) }
    val day = epochDayOf(System.currentTimeMillis()) - dayOffset
    var verse by remember(day) { mutableStateOf<QuranVerse?>(null) }
    var entry by remember(day) { mutableStateOf<BookEntry?>(null) }
    var loading by remember(day) { mutableStateOf(true) }
    var writing by remember { mutableStateOf(false) }
    val clips by vm.clips.collectAsState()
    LaunchedEffect(day) {
        val v = vm.verseByGlobal(dailyTadabburGlobal(day))
        verse = v
        if (v != null) entry = vm.books.entry(Books.default(BookKind.TADABBUR), v.surah, v.ayah)
        loading = false
    }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            NoorCard(highlighted = true) {
                Text(if (dayOffset == 0) "آية اليوم للتدبّر" else "تدبّر يوم سابق", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                val v = verse
                if (v != null) {
                    Text("﴿${v.text}﴾", fontFamily = com.example.ui.theme.QuranFontFamily, fontSize = 24.sp, lineHeight = 44.sp, color = palette.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    Text("سورة ${surahName(v.surah)} • الآية ${arabicNumber(v.ayah)}", color = palette.textSecondary, style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                        Button(onClick = { writing = true }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background)) { Text("✍️ اكتب تدبّرك") }
                        OutlinedButton(onClick = { onOpenAyah(v.surah, v.ayah) }) { Text("افتحها في المصحف", color = palette.accent) }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    androidx.compose.material3.TextButton(onClick = { dayOffset++ }) { Text("← اليوم اللي قبله", color = palette.textSecondary) }
                    if (dayOffset > 0) androidx.compose.material3.TextButton(onClick = { dayOffset-- }) { Text("اليوم اللي بعده →", color = palette.textSecondary) }
                }
            }
        }
        item {
            NoorCard {
                Text("وقفات «تدبّر وعمل»", color = palette.accent, style = MaterialTheme.typography.titleMedium)
                when {
                    loading -> LoadingBox(palette)
                    entry == null -> OfflineNote(palette, "الوقفات بتتحمّل من النت أول مرة لكل سورة.")
                    entry!!.text.isBlank() -> Text("مفيش وقفات مكتوبة للآية دي في الكتاب.", color = palette.textSecondary)
                    else -> {
                        val e = entry!!
                        if (e.fromAyah != e.toAyah) Text("للآيات ${arabicNumber(e.fromAyah)}–${arabicNumber(e.toAyah)}", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                        Text(e.text, color = palette.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 4.dp))
                    }
                }
            }
        }
        val clipList = (clips as? Remote.Ready)?.items.orEmpty()
        if (clipList.isNotEmpty()) item {
            val c = clipList[(((day % clipList.size) + clipList.size) % clipList.size).toInt()]
            NoorCard {
                Text("مقطع اليوم 🎬", color = palette.accent, style = MaterialTheme.typography.titleMedium)
                Text("${c.title}${if (c.surahName.isNotBlank()) " — سورة ${c.surahName}" else ""}", color = palette.text, modifier = Modifier.padding(vertical = 4.dp))
                Button(onClick = { (c.videoUrl ?: c.audioUrl)?.let { onVideo(it, c.title) } }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background)) { Text("▶ شاهد") }
            }
        }
    }
    val v = verse
    if (writing && v != null) ReflectionEditor(vm, v.surah, v.ayah, null, palette) { writing = false }
}

@Composable
private fun ClipsTab(vm: LibraryViewModel, palette: NoorPalette, onVideo: (String, String) -> Unit) {
    val state by vm.clips.collectAsState()
    when (val st = state) {
        Remote.Loading -> LoadingBox(palette)
        Remote.Offline -> OfflineNote(palette) { vm.loadVideos() }
        is Remote.Ready -> LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item { Text("${arabicNumber(st.items.size)} مقطع تدبّر قصير من موقع mp3quran، مرتبة بالسور.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall) }
            items(st.items, key = { it.id }) { c ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().background(palette.card, RoundedCornerShape(14.dp))
                        .clickable { (c.videoUrl ?: c.audioUrl)?.let { onVideo(it, c.title) } }.padding(12.dp)
                ) {
                    Text("▶", color = palette.accent, modifier = Modifier.width(28.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.title, color = palette.text)
                        if (c.surahName.isNotBlank()) Text("سورة ${c.surahName}", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun VideosTab(vm: LibraryViewModel, type: Int?, palette: NoorPalette, onVideo: (String, String) -> Unit) {
    val state by vm.videos.collectAsState()
    when (val st = state) {
        Remote.Loading -> LoadingBox(palette)
        Remote.Offline -> OfflineNote(palette) { vm.loadVideos() }
        is Remote.Ready -> {
            val list = st.items.filter { type == null || it.type == type }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(list, key = { it.id }) { v ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().background(palette.card, RoundedCornerShape(14.dp))
                            .clickable { onVideo(v.url, v.reciter) }.padding(12.dp)
                    ) {
                        Text("▶", color = palette.accent, modifier = Modifier.width(28.dp))
                        Text(v.reciter, color = palette.text, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
