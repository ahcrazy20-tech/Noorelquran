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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.library.BookKind
import com.example.library.Books
import com.example.library.RiwayaEdition
import com.example.library.RiwayatStore
import com.example.ui.components.NoorCard
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import kotlinx.coroutines.launch

/** All the books of the ayah study: download any of them for offline use, or delete it to free space. */
@Composable
fun BooksLibraryScreen(vm: LibraryViewModel) {
    val palette = LocalNoorPalette.current
    val scope = rememberCoroutineScope()
    val progress = remember { mutableStateMapOf<String, Int>() }
    var refresh by remember { mutableIntStateOf(0) }
    LazyColumn(Modifier.fillMaxSize().background(palette.background), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            NoorCard(highlighted = true) {
                Text("مكتبة التفاسير والإعراب", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("${arabicNumber(Books.all.size)} كتاب من أمهات الكتب (نصوص Quran.com). كل سورة بتتحمّل لوحدها أول ما تفتحها، أو حمّل الكتاب كله هنا عشان يشتغل من غير نت. ومن «دراسة الآية» في المصحف تقدر تقارن بين تفسيرين.",
                    color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        BookKind.entries.forEach { kind ->
            item { Text(kind.arabicName, color = palette.accent, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 6.dp)) }
            items(Books.ofKind(kind), key = { it.slug }) { b ->
                val cached = remember(refresh, b.slug) { vm.books.cachedSurahs(b.slug) }
                val p = progress[b.slug]
                NoorCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(b.title, color = palette.text, fontWeight = FontWeight.Bold)
                            if (b.author.isNotBlank()) Text(b.author, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                            Text(
                                if (cached >= 114) "✓ محمّل كامل (${arabicNumber((vm.books.cachedBytes(b.slug) / 1_000_000).toInt())} م.ب)"
                                else "محمّل ${arabicNumber(cached)} من ١١٤ سورة • الكتاب كامل حوالي ${arabicNumber(b.approxMb)} م.ب",
                                color = if (cached >= 114) palette.highlight else palette.textSecondary, style = MaterialTheme.typography.labelSmall
                            )
                        }
                        when {
                            p != null -> Text("${arabicNumber(p * 100 / 114)}٪", color = palette.accent)
                            cached < 114 -> TextButton(onClick = {
                                progress[b.slug] = 0
                                scope.launch {
                                    val ok = vm.books.downloadAll(b.slug) { progress[b.slug] = it }
                                    progress.remove(b.slug)
                                    refresh++
                                    vm.say(if (ok >= 114) "«${b.title}» اتحمّل كامل ✓" else "اتحمّل ${ok} سورة — كمّل لما النت يرجع")
                                }
                            }) { Text("تحميل", color = palette.accent) }
                            else -> TextButton(onClick = { vm.books.delete(b.slug); refresh++ }) { Text("حذف", color = palette.textSecondary) }
                        }
                    }
                    if (p != null) LinearProgressIndicator(progress = { p / 114f }, color = palette.accent, trackColor = palette.accent.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                }
            }
        }
    }
}

/** Read and listen to the other riwayat (Warsh, Qaloon, al-Doori…) surah by surah. */
@Composable
fun RiwayatScreen(vm: LibraryViewModel) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { RiwayatStore.get(context) }
    var riwaya by rememberSaveable { mutableStateOf(RiwayaEdition.WARSH) }
    var surah by rememberSaveable { mutableIntStateOf(1) }
    var ayat by remember(riwaya, surah) { mutableStateOf<List<String>?>(null) }
    var loading by remember(riwaya, surah) { mutableStateOf(true) }
    var menuS by remember { mutableStateOf(false) }
    val recordings by vm.recordingsOfRiwayat.collectAsState()
    val stream by vm.stream.collectAsState()
    LaunchedEffect(Unit) { vm.loadRiwayatRecordings() }
    LaunchedEffect(riwaya, surah) { ayat = store.surah(riwaya, surah); loading = false }

    LazyColumn(Modifier.fillMaxSize().background(palette.background), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            NoorCard(highlighted = true) {
                Text("القراءات والروايات", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                Text("نص مصحف مجمع الملك فهد لكل رواية، وتلاوات القرّاء بنفس الرواية.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                ChipTabs(RiwayaEdition.entries.map { it.arabicName }, RiwayaEdition.entries.indexOf(riwaya), palette) { riwaya = RiwayaEdition.entries[it] }
                Text("قراءة الإمام ${riwaya.reader}", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                Column {
                    OutlinedButton(onClick = { menuS = true }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) { Text("سورة ${surahName(surah)} ▾", color = palette.accent) }
                    DropdownMenu(expanded = menuS, onDismissRequest = { menuS = false }, containerColor = palette.surface) {
                        QuranStaticCatalog.allSurahs.forEach { s -> DropdownMenuItem(text = { Text("${arabicNumber(s.number)}. ${s.nameArabic}", color = palette.text) }, onClick = { surah = s.number; menuS = false }) }
                    }
                }
            }
        }
        item {
            val list = (recordings as? Remote.Ready)?.items.orEmpty().filter { it.rewayaId in riwaya.mp3QuranIds && surah in it.surahs }
            NoorCard {
                Text("🎧 استمع لسورة ${surahName(surah)} برواية ${riwaya.arabicName}", color = palette.accent, style = MaterialTheme.typography.titleSmall)
                when {
                    recordings is Remote.Loading -> LoadingBox(palette)
                    list.isEmpty() -> Text(if (recordings is Remote.Offline) "قائمة القرّاء محتاجة إنترنت أول مرة." else "مفيش تسجيل للسورة دي بالرواية دي.", color = palette.textSecondary)
                    else -> list.forEach { m ->
                        val url = m.surahUrl(surah)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth().padding(top = 6.dp).background(if (stream?.url == url) palette.accent.copy(alpha = 0.12f) else palette.card, RoundedCornerShape(12.dp))
                                .clickable { vm.playUrl("سورة ${surahName(surah)}", "${m.reciter} — ${m.moshafName}", url) }.padding(10.dp)
                        ) {
                            Text(if (stream?.url == url) "🔊" else "▶", color = palette.accent, modifier = Modifier.width(28.dp))
                            Column(Modifier.weight(1f)) {
                                Text(m.reciter, color = palette.text)
                                Text(m.moshafName, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                            }
                            GlyphButton("+", palette, contentDescription = "أضف لقائمة") {
                                vm.playlists.add(vm.playlists.favorites().id, com.example.library.PlayItem("سورة ${surahName(surah)}", "${m.reciter} — ${riwaya.arabicName}", url))
                                vm.say("اتضافت للمفضلة")
                            }
                        }
                    }
                }
            }
        }
        item {
            NoorCard {
                when {
                    loading -> LoadingBox(palette)
                    ayat == null -> OfflineNote(palette, "نص الرواية بيتحمّل مرة واحدة (حوالي ٢ م.ب) وبعدها يشتغل من غير نت.")
                    else -> {
                        val text = ayat!!.mapIndexed { i, a -> "$a ﴿${arabicNumber(i + 1)}﴾" }.joinToString(" ")
                        if (surah != 1 && surah != 9) Text("بِسۡمِ اِ۬للَّهِ اِ۬لرَّحۡمَٰنِ اِ۬لرَّحِيمِ", fontFamily = AmiriFontFamily, fontSize = 22.sp, color = palette.accent, modifier = Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                        Text(text, fontFamily = AmiriFontFamily, fontSize = 22.sp, lineHeight = 44.sp, color = palette.text, textAlign = androidx.compose.ui.text.style.TextAlign.Justify)
                        Text("المصدر: مصحف مجمع الملك فهد برواية ${riwaya.arabicName}", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
    }
}
