package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.Reciters
import com.example.data.model.ReciterInfo
import com.example.data.prefs.FavouriteReciters
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette

/** Search box over the reciters. */
@Composable
fun ReciterSearch(query: String, palette: NoorPalette, modifier: Modifier = Modifier, onChange: (String) -> Unit) = OutlinedTextField(
    value = query, onValueChange = onChange, singleLine = true,
    placeholder = { Text("دوّر على قارئ من ${arabicNumber(Reciters.all.size)}", color = palette.textSecondary) },
    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = palette.accent) },
    trailingIcon = if (query.isEmpty()) null else ({ IconButton(onClick = { onChange("") }) { Icon(Icons.Default.Close, contentDescription = "مسح", tint = palette.textSecondary) } }),
    shape = RoundedCornerShape(16.dp), colors = com.example.ui.screens.noorFieldColors(palette),
    modifier = modifier.fillMaxWidth().testTag("reciter_search")
)

/** The reciters that match [query]: starred ones, then those timed word by word, then the rest. */
fun LazyListScope.reciterRows(
    query: String,
    selectedId: String,
    favourites: Set<String>,
    palette: NoorPalette,
    onStar: (ReciterInfo) -> Unit,
    onListen: ((ReciterInfo) -> Unit)?,
    onPick: (ReciterInfo) -> Unit
) {
    val found = Reciters.search(query)
    val starred = found.filter { it.id in favourites }
    val rest = found.filter { it.id !in favourites }
    listOf("المفضّلين عندك" to starred, "متابعة كلمة بكلمة" to rest.filter { it.timesWords }, "متابعة آية بآية" to rest.filter { !it.timesWords }).forEach { (title, list) ->
        if (list.isEmpty()) return@forEach
        item(key = "h_$title") {
            Text("$title • ${arabicNumber(list.size)}", color = palette.accent, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
        }
        items(list, key = { "r_${it.id}" }, contentType = { "reciter" }) { r ->
            ReciterRow(r, r.id == selectedId, r.id in favourites, palette, { onStar(r) }, onListen?.let { l -> { l(r) } }) { onPick(r) }
        }
    }
    if (found.isEmpty()) item(key = "none") { Text("مفيش قارئ بالاسم ده.", color = palette.textSecondary, modifier = Modifier.padding(16.dp)) }
}

@Composable
private fun ReciterRow(r: ReciterInfo, selected: Boolean, starred: Boolean, palette: NoorPalette, onStar: () -> Unit, onListen: (() -> Unit)?, onPick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(palette.card)
            .border(if (selected) 1.5.dp else 1.dp, palette.accent.copy(alpha = if (selected) 0.8f else 0.12f), shape)
            .clickable(onClick = onPick).testTag("reciter_${r.id}").padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(42.dp).clip(CircleShape).background(Brush.linearGradient(listOf(palette.accent, palette.accentMuted))),
            contentAlignment = Alignment.Center
        ) {
            // "عبد الله" and "عبد الرحمن" would all be the same letter.
            val name = r.nameArabic.removePrefix("عبد ").removePrefix("عبد").removePrefix("ال")
            Text(if (selected) "✓" else name.take(1), fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = palette.background)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(r.nameArabic, color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val details = listOfNotNull(r.style, r.country.ifBlank { null }, r.surahs?.let { "${arabicNumber(it.size)} سورة" })
            Text(details.joinToString(" • "), color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onListen != null) IconButton(onClick = onListen) { Icon(Icons.Default.PlayArrow, contentDescription = "اسمع الفاتحة بصوت ${r.nameArabic}", tint = palette.accent) }
        IconButton(onClick = onStar) {
            Text(if (starred) "★" else "☆", color = palette.accent, fontSize = 22.sp, modifier = Modifier.semantics { contentDescription = if (starred) "شيل ${r.nameArabic} من المفضّلين" else "ضيف ${r.nameArabic} للمفضّلين" })
        }
    }
}

/** Every reciter on a page of its own, to choose one. */
@Composable
fun ReciterPicker(selectedId: String, onDismiss: () -> Unit, onPick: (ReciterInfo) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { FavouriteReciters.get(context) }
    val favourites by store.ids.collectAsState()
    var query by rememberSaveable { mutableStateOf("") }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxSize().background(palette.background).systemBarsPadding().imePadding().padding(horizontal = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("اختار القارئ", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, modifier = Modifier.weight(1f))
                IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = palette.accent) }
            }
            ReciterSearch(query, palette) { query = it }
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(vertical = 8.dp)) {
                reciterRows(query, selectedId, favourites, palette, { store.toggle(it.id) }, null, onPick)
            }
        }
    }
}
