package com.example.ui.library

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.data.quran.QuranVerse
import com.example.library.Reflection
import com.example.share.PdfExport
import com.example.ui.components.NoorCard
import com.example.ui.components.arabicNumber
import com.example.ui.screens.noorFieldColors
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The tadabbur notebook: every reflection written on an ayah, searchable, with tags and PDF export. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun JournalScreen(vm: LibraryViewModel, khatmat: List<com.example.data.khatmah.Khatmah>, onOpenAyah: (Int, Int) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val all by vm.journal.all.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Reflection?>(null) }
    var exporting by remember { mutableStateOf(false) }
    val list = remember(all, query, tag) { vm.journal.search(query, tag) }
    val tags = remember(all) { all.flatMap { it.tags }.distinct() }

    LazyColumn(Modifier.fillMaxSize().background(palette.background), contentPadding = PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            NoorCard(highlighted = true) {
                Text("دفتر التدبّر", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                Text(
                    "كل خاطرة كتبتها على آية بتتجمع هنا. اكتب من «دراسة الآية» في المصحف (اضغط على أي آية) أو من «دقيقة تدبّر».",
                    color = palette.textSecondary, style = MaterialTheme.typography.bodySmall
                )
                Text("${arabicNumber(all.size)} خاطرة على ${arabicNumber(all.map { it.surah to it.ayah }.distinct().size)} آية", color = palette.text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                Button(
                    onClick = {
                        exporting = true
                        scope.launch {
                            val file = runCatching { PdfExport.build(context, all, khatmat) }.getOrNull()
                            exporting = false
                            if (file == null) { vm.say("تعذر تجهيز ملف PDF"); return@launch }
                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                            val send = Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            context.startActivity(Intent.createChooser(send, "تصدير دفتر التدبّر PDF"))
                        }
                    },
                    enabled = !exporting,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    modifier = Modifier.padding(top = 8.dp)
                ) { Text(if (exporting) "بيجهّز الملف…" else "📄 تصدير PDF (التدبّر + التظليل + العلامات + تقرير الختمة)") }
            }
        }
        item {
            OutlinedTextField(query, { query = it }, singleLine = true, placeholder = { Text("ابحث في خواطرك") }, colors = noorFieldColors(palette), modifier = Modifier.fillMaxWidth())
            if (tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                tags.forEach { t ->
                    FilterChip(selected = tag == t, onClick = { tag = if (tag == t) null else t }, label = { Text("#$t") },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent, selectedLabelColor = palette.background, labelColor = palette.text))
                }
            }
        }
        if (list.isEmpty()) item { Text(if (all.isEmpty()) "لسه مكتبتش أي خاطرة. افتح أي آية في المصحف واضغط «✍️ تدبّري»." else "مفيش نتائج.", color = palette.textSecondary, modifier = Modifier.padding(8.dp)) }
        items(list, key = { it.id }) { r ->
            ReflectionCard(r, vm, palette, onEdit = { editing = r }, onOpen = { onOpenAyah(r.surah, r.ayah) })
        }
    }
    editing?.let { r -> ReflectionEditor(vm, r.surah, r.ayah, r, palette) { editing = null } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReflectionCard(r: Reflection, vm: LibraryViewModel, palette: NoorPalette, onEdit: () -> Unit, onOpen: (() -> Unit)?) {
    var verse by remember(r.surah, r.ayah) { mutableStateOf<QuranVerse?>(null) }
    LaunchedEffect(r.surah, r.ayah) { verse = vm.verse(r.surah, r.ayah) }
    NoorCard {
        Text("سورة ${surahName(r.surah)} • الآية ${arabicNumber(r.ayah)}", color = palette.accent, style = MaterialTheme.typography.titleSmall,
            modifier = if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
        verse?.let { Text("﴿${it.text}﴾", fontFamily = com.example.ui.theme.QuranFontFamily, fontSize = 18.sp, lineHeight = 32.sp, color = palette.textSecondary, maxLines = 3, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) }
        Text(r.text, color = palette.text, style = MaterialTheme.typography.bodyLarge)
        if (r.tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 4.dp)) {
            r.tags.forEach { Text("#$it", color = palette.accent, style = MaterialTheme.typography.labelMedium) }
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(SimpleDateFormat("d MMMM yyyy", Locale("ar")).format(Date(r.updatedAt)), color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
            Row {
                TextButton(onClick = onEdit) { Text("تعديل", color = palette.accent) }
                TextButton(onClick = { vm.journal.delete(r.id) }) { Text("حذف", color = palette.textSecondary) }
            }
        }
    }
}

/** Write or edit a reflection on one ayah: free text, any length, plus tags. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReflectionEditor(vm: LibraryViewModel, surah: Int, ayah: Int, existing: Reflection?, palette: NoorPalette, onDone: () -> Unit) {
    var text by remember { mutableStateOf(existing?.text.orEmpty()) }
    var tags by remember { mutableStateOf(existing?.tags.orEmpty()) }
    var newTag by remember { mutableStateOf("") }
    val suggestions = remember { vm.journal.allTags().take(16) }
    AlertDialog(
        onDismissRequest = onDone,
        containerColor = palette.surface,
        title = { Text("تدبّري — ${surahName(surah)} ${arabicNumber(ayah)}", color = palette.accent) },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("إيه اللي وقفت عنده؟ وإيه اللي هتعمله بيها النهارده؟", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(text, { text = it.take(5000) }, minLines = 5, placeholder = { Text("اكتب خاطرتك…") }, colors = noorFieldColors(palette), modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                Text("وسوم", color = palette.text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (suggestions + tags).distinct().forEach { t ->
                        FilterChip(selected = t in tags, onClick = { tags = if (t in tags) tags - t else tags + t }, label = { Text(t) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent, selectedLabelColor = palette.background, labelColor = palette.text))
                    }
                }
                Row {
                    OutlinedTextField(newTag, { newTag = it.take(20) }, singleLine = true, placeholder = { Text("وسم جديد") }, colors = noorFieldColors(palette), modifier = Modifier.weight(1f))
                    TextButton(onClick = { if (newTag.isNotBlank()) { tags = tags + newTag.trim(); newTag = "" } }) { Text("إضافة", color = palette.accent) }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = text.isNotBlank(), onClick = {
                vm.journal.save(surah, ayah, text, tags, existing?.id)
                vm.say("اتحفظت خاطرتك في دفتر التدبّر ✓")
                onDone()
            }) { Text("حفظ", color = palette.accent) }
        },
        dismissButton = { TextButton(onClick = onDone) { Text("إلغاء", color = palette.textSecondary) } }
    )
}
