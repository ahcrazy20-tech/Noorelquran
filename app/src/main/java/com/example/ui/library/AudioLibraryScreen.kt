package com.example.ui.library

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.data.local.QuranStaticCatalog
import com.example.domain.ArabicText
import com.example.library.PlayItem
import com.example.library.Playlist
import com.example.library.PlaylistStore
import com.example.ui.components.NoorCard
import com.example.ui.components.arabicNumber
import com.example.ui.screens.noorFieldColors
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette

private val AUDIO_TABS = listOf("📻 الإذاعات", "🕋 بث الحرمين", "🎧 التفسير الصوتي", "📂 قوائمي", "⏺ تسجيلاتي")

/** Quran radios, live Makkah / Madinah, audio tafsir, playlists and recorded radios in one place. */
@Composable
fun AudioLibraryScreen(vm: LibraryViewModel, startTab: Int = 0) {
    val palette = LocalNoorPalette.current
    var tab by rememberSaveable { mutableIntStateOf(startTab) }
    var addItem by remember { mutableStateOf<PlayItem?>(null) }
    var video by remember { mutableStateOf<Pair<String, String>?>(null) }
    LaunchedEffect(Unit) { vm.loadAudio() }

    Column(Modifier.fillMaxSize().background(palette.background).padding(horizontal = 12.dp)) {
        NowStreamingCard(vm, palette)
        ChipTabs(AUDIO_TABS, tab, palette) { tab = it }
        when (tab) {
            0 -> RadiosTab(vm, palette)
            1 -> LiveTab(vm, palette) { url, title -> video = url to title }
            2 -> AudioTafsirTab(vm, palette) { addItem = it }
            3 -> PlaylistsTab(vm, palette)
            else -> RecordingsTab(vm, palette) { addItem = it }
        }
    }
    addItem?.let { item ->
        AddToPlaylistDialog(item, vm.playlists, palette, onDone = { name -> vm.say("اتضاف إلى «$name»"); addItem = null }, onDismiss = { addItem = null })
    }
    video?.let { (url, title) -> VideoDialog(url, title, palette) { video = null } }
}

@Composable
private fun NowStreamingCard(vm: LibraryViewModel, palette: NoorPalette) {
    val stream by vm.stream.collectAsState()
    val playing by vm.isPlaying.collectAsState()
    val rec by vm.recorder.state.collectAsState()
    val queue by vm.queue.collectAsState()
    val s = stream ?: return
    NoorCard(highlighted = true, modifier = Modifier.padding(top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.title, color = palette.accent, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (s.live) "🔴 بث مباشر" else s.subtitle, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                rec?.let { r ->
                    Text("⏺ بيسجّل «${r.radioName}» — ${arabicNumber((r.bytes / 1_000_000).toInt())} م.ب", color = palette.highlight, style = MaterialTheme.typography.labelSmall)
                }
            }
            queue?.let { (items, idx) ->
                GlyphButton("⏮", palette, contentDescription = "السابق") { vm.skipInQueue(-1) }
                Spacer(Modifier.width(4.dp))
                if (idx < items.lastIndex) GlyphButton("⏭", palette, contentDescription = "التالي") { vm.skipInQueue(1) }
                Spacer(Modifier.width(4.dp))
            }
            GlyphButton(if (playing) "⏸" else "▶", palette, active = true, contentDescription = "تشغيل/إيقاف مؤقت") { vm.togglePause() }
            Spacer(Modifier.width(6.dp))
            if (rec != null) { GlyphButton("■", palette, contentDescription = "إيقاف التسجيل") { vm.stopRecording() }; Spacer(Modifier.width(6.dp)) }
            GlyphButton("✕", palette, contentDescription = "إيقاف") { vm.stop() }
        }
    }
}

@Composable
private fun RadiosTab(vm: LibraryViewModel, palette: NoorPalette) {
    val state by vm.radios.collectAsState()
    val favs by vm.playlists.favoriteRadios.collectAsState()
    val stream by vm.stream.collectAsState()
    val rec by vm.recorder.state.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    when (val st = state) {
        Remote.Loading -> LoadingBox(palette)
        Remote.Offline -> OfflineNote(palette) { vm.loadAudio(force = true) }
        is Remote.Ready -> {
            val q = ArabicText.normalize(query)
            val list = st.items.filter { q.isBlank() || ArabicText.normalize(it.name).contains(q) }
                .sortedWith(compareByDescending<com.example.library.Radio> { it.id in favs })
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("ابحث باسم القارئ أو الإذاعة (${arabicNumber(st.items.size)} إذاعة)") },
                        colors = noorFieldColors(palette), modifier = Modifier.fillMaxWidth())
                }
                items(list, key = { it.id }) { r ->
                    val on = stream?.url == r.url
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().background(if (on) palette.accent.copy(alpha = 0.12f) else palette.card, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .clickable { vm.playRadio(r) }.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(if (on) "🔊" else "📻", modifier = Modifier.padding(end = 8.dp))
                        Text(r.name, color = if (on) palette.accent else palette.text, modifier = Modifier.weight(1f), maxLines = 2)
                        GlyphButton(if (r.id in favs) "♥" else "♡", palette, active = r.id in favs, contentDescription = "مفضلة") { vm.playlists.toggleRadio(r.id) }
                        Spacer(Modifier.width(6.dp))
                        val recording = rec?.radioName == r.name
                        GlyphButton("⏺", palette, active = recording, contentDescription = "تسجيل") { if (recording) vm.stopRecording() else vm.record(r) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveTab(vm: LibraryViewModel, palette: NoorPalette, onWatch: (String, String) -> Unit) {
    val state by vm.live.collectAsState()
    Column {
        Text("بث مباشر من المسجد الحرام والمسجد النبوي. تقدر تسمعه في الخلفية والشاشة مقفولة، أو تتفرج عليه.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
        when (val st = state) {
            Remote.Loading -> LoadingBox(palette)
            Remote.Offline -> OfflineNote(palette) { vm.loadAudio(force = true) }
            is Remote.Ready -> st.items.forEach { c ->
                NoorCard(modifier = Modifier.padding(top = 8.dp)) {
                    Text(c.name, color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Button(onClick = { vm.playLive(c) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background)) { Text("🎧 استمع") }
                        OutlinedButton(onClick = { onWatch(c.url, c.name) }) { Text("📺 شاهد", color = palette.accent) }
                    }
                }
            }
        }
    }
}

@Composable
private fun AudioTafsirTab(vm: LibraryViewModel, palette: NoorPalette, onAdd: (PlayItem) -> Unit) {
    val state by vm.audioTafsir.collectAsState()
    val name by vm.audioTafsirName.collectAsState()
    val stream by vm.stream.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    when (val st = state) {
        Remote.Loading -> LoadingBox(palette)
        Remote.Offline -> OfflineNote(palette) { vm.loadAudio(force = true) }
        is Remote.Ready -> {
            val q = ArabicText.normalize(query)
            val list = st.items.filter { q.isBlank() || ArabicText.normalize(it.name).contains(q) || surahName(it.surah).let { n -> ArabicText.normalize(n).contains(q) } }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                item {
                    Text("«$name» بصوت مسموع، سورة سورة", color = palette.accent, style = MaterialTheme.typography.titleSmall)
                    OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("ابحث باسم السورة") }, colors = noorFieldColors(palette), modifier = Modifier.fillMaxWidth().padding(top = 4.dp))
                }
                items(list, key = { it.id }) { part ->
                    val on = stream?.url == part.url
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth().background(if (on) palette.accent.copy(alpha = 0.12f) else palette.card, androidx.compose.foundation.shape.RoundedCornerShape(14.dp))
                            .clickable { vm.playUrl(part.name, name, part.url) }.padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Text(arabicNumber(part.surah), color = palette.accent, modifier = Modifier.width(36.dp))
                        Text(part.name, color = palette.text, modifier = Modifier.weight(1f))
                        GlyphButton("+", palette, contentDescription = "أضف لقائمة") { onAdd(PlayItem(part.name, name, part.url)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun PlaylistsTab(vm: LibraryViewModel, palette: NoorPalette) {
    val lists by vm.playlists.lists.collectAsState()
    var creating by remember { mutableStateOf(false) }
    var addingTo by remember { mutableStateOf<Playlist?>(null) }
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("اعمل قوايمك: سورك المفضلة بقرّاء مختلفين، تفسير صوتي، تسجيلات إذاعة… وتشتغل ورا بعض لوحدها.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
            Button(onClick = { creating = true }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background), modifier = Modifier.padding(top = 6.dp)) { Text("+ قائمة جديدة") }
        }
        if (lists.isEmpty()) item { Text("لسه مفيش قوائم.", color = palette.textSecondary) }
        items(lists, key = { it.id }) { p ->
            NoorCard {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickable { open = if (open == p.id) null else p.id }) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = palette.accent, fontWeight = FontWeight.Bold)
                        Text("${arabicNumber(p.items.size)} عنصر", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                    }
                    if (p.items.isNotEmpty()) GlyphButton("▶", palette, active = true, contentDescription = "تشغيل القائمة") { vm.playQueue(p.items) }
                }
                if (open == p.id) {
                    p.items.forEachIndexed { i, item ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                            Column(Modifier.weight(1f).clickable { vm.playQueue(p.items, i) }) {
                                Text("${arabicNumber(i + 1)}. ${item.title}", color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(item.subtitle, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                            }
                            if (i > 0) TextButton(onClick = { vm.playlists.move(p.id, i, i - 1) }) { Text("↑", color = palette.accent) }
                            TextButton(onClick = { vm.playlists.remove(p.id, i) }) { Text("حذف", color = palette.textSecondary) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                        OutlinedButton(onClick = { addingTo = p }) { Text("+ سورة بقارئ", color = palette.accent) }
                        if (p.id != PlaylistStore.FAVORITES) TextButton(onClick = { vm.playlists.delete(p.id) }) { Text("حذف القائمة", color = palette.textSecondary) }
                    }
                }
            }
        }
    }
    if (creating) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { creating = false }, containerColor = palette.surface,
            title = { Text("قائمة جديدة", color = palette.accent) },
            text = { OutlinedTextField(name, { name = it.take(40) }, singleLine = true, placeholder = { Text("مثلاً: سور الليل") }, colors = noorFieldColors(palette)) },
            confirmButton = { TextButton(onClick = { val p = vm.playlists.create(name); open = p.id; creating = false }) { Text("إنشاء", color = palette.accent) } },
            dismissButton = { TextButton(onClick = { creating = false }) { Text("إلغاء", color = palette.textSecondary) } }
        )
    }
    addingTo?.let { p -> AddSurahDialog(palette, onDismiss = { addingTo = null }) { item -> vm.playlists.add(p.id, item); addingTo = null } }
}

/** Choose a reciter of the app and a surah to add to a playlist. */
@Composable
fun AddSurahDialog(palette: NoorPalette, onDismiss: () -> Unit, onAdd: (PlayItem) -> Unit) {
    val reciters = QuranStaticCatalog.worldReciters
    var reciter by remember { mutableStateOf(reciters.first()) }
    var surah by remember { mutableIntStateOf(1) }
    var menuR by remember { mutableStateOf(false) }
    var menuS by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = palette.surface,
        title = { Text("أضف سورة", color = palette.accent) },
        text = {
            Column {
                Text("القارئ", color = palette.textSecondary, style = MaterialTheme.typography.labelMedium)
                Column {
                    OutlinedButton(onClick = { menuR = true }, modifier = Modifier.fillMaxWidth()) { Text(reciter.nameArabic, color = palette.text) }
                    DropdownMenu(expanded = menuR, onDismissRequest = { menuR = false }, containerColor = palette.surface) {
                        reciters.forEach { r -> DropdownMenuItem(text = { Text(r.nameArabic, color = palette.text) }, onClick = { reciter = r; menuR = false }) }
                    }
                }
                Text("السورة", color = palette.textSecondary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                Column {
                    OutlinedButton(onClick = { menuS = true }, modifier = Modifier.fillMaxWidth()) { Text("${arabicNumber(surah)}. ${surahName(surah)}", color = palette.text) }
                    DropdownMenu(expanded = menuS, onDismissRequest = { menuS = false }, containerColor = palette.surface) {
                        QuranStaticCatalog.allSurahs.forEach { s -> DropdownMenuItem(text = { Text("${arabicNumber(s.number)}. ${s.nameArabic}", color = palette.text) }, onClick = { surah = s.number; menuS = false }) }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onAdd(PlayItem("سورة ${surahName(surah)}", reciter.nameArabic, appReciterId = reciter.id, surah = surah)) }) { Text("إضافة", color = palette.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = palette.textSecondary) } }
    )
}

@Composable
private fun RecordingsTab(vm: LibraryViewModel, palette: NoorPalette, onAdd: (PlayItem) -> Unit) {
    val context = LocalContext.current
    val recs by vm.recorder.recordings.collectAsState()
    LazyColumn(contentPadding = PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item { Text("سجّل أي إذاعة بزرار ⏺ في قائمة الإذاعات، وتلاقي التسجيل هنا تسمعه في أي وقت من غير نت.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall) }
        if (recs.isEmpty()) item { Text("مفيش تسجيلات لسه.", color = palette.textSecondary, modifier = Modifier.padding(8.dp)) }
        items(recs, key = { it.file.absolutePath }) { r ->
            NoorCard {
                Text(r.title, color = palette.text, maxLines = 2)
                Text("${arabicNumber((r.bytes / 1_000_000).toInt())} م.ب", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
                    GlyphButton("▶", palette, active = true, contentDescription = "تشغيل") { vm.playRecording(r) }
                    GlyphButton("+", palette, contentDescription = "أضف لقائمة") { onAdd(vm.recordingItem(r)) }
                    GlyphButton("↗", palette, contentDescription = "مشاركة") {
                        runCatching {
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", r.file)
                            val send = Intent(Intent.ACTION_SEND).setType("audio/mpeg").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, "مشاركة التسجيل"))
                        }
                    }
                    GlyphButton("🗑", palette, contentDescription = "حذف") { vm.recorder.delete(r) }
                }
            }
        }
    }
}

fun surahName(n: Int): String = QuranStaticCatalog.allSurahs.firstOrNull { it.number == n }?.nameArabic.orEmpty()
