package com.example.ui.library

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.unit.dp
import com.example.library.AsbabStore
import com.example.library.Book
import com.example.library.BookEntry
import com.example.library.BookKind
import com.example.library.Books
import com.example.library.Hadith
import com.example.library.HadithStore
import com.example.library.Reflection
import com.example.library.Sabab
import com.example.ui.components.arabicNumber
import com.example.ui.theme.NoorPalette

private val STUDY_TABS = listOf("📚 التفاسير", "🔤 الإعراب", "📖 الغريب", "📜 أسباب النزول", "🕌 الأحاديث", "💡 تدبّر وعمل", "🎙 القراءات", "✍️ تدبّري")

/** The book of [kind] the user picked last (kept between visits). */
private fun chosenBook(context: Context, kind: BookKind, slot: Int = 0): Book {
    val slug = context.getSharedPreferences("noor_library", Context.MODE_PRIVATE).getString("book_${kind.name}_$slot", null)
    return slug?.let { Books.bySlug(it) } ?: Books.ofKind(kind).getOrElse(slot) { Books.default(kind) }
}

private fun saveBook(context: Context, kind: BookKind, slot: Int, book: Book) =
    context.getSharedPreferences("noor_library", Context.MODE_PRIVATE).edit().putString("book_${kind.name}_$slot", book.slug).apply()

/**
 * «دراسة الآية»: everything about one ayah from trusted books — several tafsirs side by side, i'rab, rare
 * words, authentic occasions of revelation, hadith that quote it (with their grade), tadabbur notes,
 * qira'at, and the user's own reflections.
 */
@Composable
fun AyahStudySection(surah: Int, ayah: Int, palette: NoorPalette, vm: LibraryViewModel) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
        Text("دراسة الآية", color = palette.accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        ChipTabs(STUDY_TABS, tab, palette) { tab = it }
        when (tab) {
            0 -> TafsirCompare(surah, ayah, palette, vm)
            1 -> BookSection(BookKind.IRAB, surah, ayah, palette, vm)
            2 -> BookSection(BookKind.GHARIB, surah, ayah, palette, vm)
            3 -> AsbabSection(surah, ayah, palette)
            4 -> HadithSection(surah, ayah, palette)
            5 -> BookSection(BookKind.TADABBUR, surah, ayah, palette, vm)
            6 -> BookSection(BookKind.QIRAAT, surah, ayah, palette, vm)
            else -> MyReflections(surah, ayah, palette, vm)
        }
    }
}

@Composable
private fun BookPicker(kind: BookKind, current: Book, palette: NoorPalette, onPick: (Book) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val options = if (kind == BookKind.TAFSIR) Books.ofKind(BookKind.TAFSIR) else Books.ofKind(kind)
    if (options.size <= 1) {
        Text(current.title + (if (current.author.isNotBlank()) " — ${current.author}" else ""), color = palette.textSecondary, style = MaterialTheme.typography.labelMedium)
        return
    }
    Column {
        OutlinedButton(onClick = { open = true }) { Text("${current.title} ▾", color = palette.accent) }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = palette.surface) {
            options.forEach { b ->
                DropdownMenuItem(
                    text = { Text(b.title + (if (b.author.isNotBlank()) " — ${b.author}" else ""), color = palette.text) },
                    onClick = { onPick(b); open = false }
                )
            }
        }
    }
}

@Composable
private fun EntryText(entry: BookEntry?, loading: Boolean, palette: NoorPalette, ayah: Int) {
    when {
        loading -> LoadingBox(palette)
        entry == null -> OfflineNote(palette, "الكتاب ده بيتحمّل من النت أول مرة لكل سورة، وبعدها يشتغل من غير نت. (تقدر تحمّله كله من «مكتبة التفاسير»)")
        entry.text.isBlank() -> Text("مفيش كلام للآية دي في الكتاب ده.", color = palette.textSecondary, modifier = Modifier.padding(6.dp))
        else -> Column(Modifier.fillMaxWidth().padding(top = 6.dp).background(palette.card, RoundedCornerShape(12.dp)).padding(10.dp)) {
            if (entry.fromAyah != entry.toAyah) Text("الكلام ده عن الآيات ${arabicNumber(entry.fromAyah)}–${arabicNumber(entry.toAyah)}", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
            Text(entry.text.trim(), color = palette.text, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun BookSection(kind: BookKind, surah: Int, ayah: Int, palette: NoorPalette, vm: LibraryViewModel, slot: Int = 0) {
    val context = LocalContext.current
    var book by remember(kind, slot) { mutableStateOf(chosenBook(context, kind, slot)) }
    var entry by remember(surah, ayah, book) { mutableStateOf<BookEntry?>(null) }
    var loading by remember(surah, ayah, book) { mutableStateOf(true) }
    LaunchedEffect(surah, ayah, book) {
        entry = vm.books.entry(book, surah, ayah)
        loading = false
    }
    Column(Modifier.fillMaxWidth()) {
        BookPicker(kind, book, palette) { b -> book = b; saveBook(context, kind, slot, b) }
        EntryText(entry, loading, palette, ayah)
    }
}

@Composable
private fun TafsirCompare(surah: Int, ayah: Int, palette: NoorPalette, vm: LibraryViewModel) {
    var compare by rememberSaveable { mutableStateOf(false) }
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("قارن تفسيرين", color = palette.text, modifier = Modifier.weight(1f))
            Switch(checked = compare, onCheckedChange = { compare = it }, colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent))
        }
        BookSection(BookKind.TAFSIR, surah, ayah, palette, vm, slot = 0)
        if (compare) {
            Text("⇅", color = palette.accent, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
            BookSection(BookKind.TAFSIR, surah, ayah, palette, vm, slot = 1)
        }
    }
}

@Composable
private fun AsbabSection(surah: Int, ayah: Int, palette: NoorPalette) {
    val context = LocalContext.current
    var list by remember(surah, ayah) { mutableStateOf<List<Sabab>?>(null) }
    LaunchedEffect(surah, ayah) { list = runCatching { AsbabStore.forAyah(context, surah, ayah) }.getOrDefault(emptyList()) }
    val l = list ?: return LoadingBox(palette)
    Text("المصدر: ${AsbabStore.SOURCE} — يذكر الأسباب الثابتة بأسانيد صحيحة فقط.", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
    if (l.isEmpty()) {
        Text("مفيش سبب نزول صحيح ثابت للآية دي في الكتاب. (أغلب الآيات نزلت من غير سبب خاص)", color = palette.textSecondary, modifier = Modifier.padding(6.dp))
        return
    }
    l.forEach { s ->
        Column(Modifier.fillMaxWidth().padding(top = 6.dp).background(palette.card, RoundedCornerShape(12.dp)).padding(10.dp)) {
            if (s.ayat.size > 1) Text("الآيات ${s.ayat.joinToString("، ") { arabicNumber(it) }}", color = palette.accent, style = MaterialTheme.typography.labelMedium)
            s.occasions.forEachIndexed { i, o ->
                if (s.occasions.size > 1) Text("الرواية ${arabicNumber(i + 1)}", color = palette.accent, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 4.dp))
                Text(o, color = palette.text, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

@Composable
private fun HadithSection(surah: Int, ayah: Int, palette: NoorPalette) {
    val context = LocalContext.current
    var list by remember(surah, ayah) { mutableStateOf<List<Hadith>?>(null) }
    var shown by remember(surah, ayah) { mutableIntStateOf(5) }
    LaunchedEffect(surah, ayah) { list = runCatching { HadithStore.forAyah(context, surah, ayah) }.getOrDefault(emptyList()) }
    val l = list ?: return LoadingBox(palette)
    Text("أحاديث ورد فيها لفظ الآية: من البخاري ومسلم، ومن السنن ما صححه أو حسّنه الألباني فقط، ودرجة كل حديث مكتوبة.", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
    if (l.isEmpty()) {
        Text("مفيش حديث صحيح أو حسن في الكتب الستة بيذكر لفظ الآية دي.", color = palette.textSecondary, modifier = Modifier.padding(6.dp))
        return
    }
    l.take(shown).forEach { h ->
        Column(Modifier.fillMaxWidth().padding(top = 6.dp).background(palette.card, RoundedCornerShape(12.dp)).padding(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${h.book} — رقم ${arabicNumber(h.number.toIntOrNull() ?: 0)}", color = palette.accent, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                Text(h.grade, color = palette.highlight, style = MaterialTheme.typography.labelMedium)
            }
            Text(h.text, color = palette.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
    }
    if (l.size > shown) TextButton(onClick = { shown += 10 }) { Text("عرض المزيد (${arabicNumber(l.size - shown)})", color = palette.accent) }
}

@Composable
private fun MyReflections(surah: Int, ayah: Int, palette: NoorPalette, vm: LibraryViewModel) {
    val all by vm.journal.all.collectAsState()
    val mine = remember(all, surah, ayah) { all.filter { it.surah == surah && it.ayah == ayah }.sortedByDescending { it.updatedAt } }
    var editing by remember { mutableStateOf<Reflection?>(null) }
    var writing by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedButton(onClick = { writing = true }) { Text("✍️ اكتب تدبّر جديد على الآية", color = palette.accent) }
        if (mine.isEmpty()) Text("لسه مكتبتش حاجة على الآية دي.", color = palette.textSecondary)
        mine.forEach { r -> ReflectionCard(r, vm, palette, onEdit = { editing = r }, onOpen = null) }
    }
    if (writing) ReflectionEditor(vm, surah, ayah, null, palette) { writing = false }
    editing?.let { r -> ReflectionEditor(vm, surah, ayah, r, palette) { editing = null } }
}
