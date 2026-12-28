package com.example.ui.library

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.library.PlayItem
import com.example.library.PlaylistStore
import com.example.ui.theme.NoorPalette

/** A row of tabs as chips (scrolls sideways on small phones). */
@Composable
fun ChipTabs(tabs: List<String>, selected: Int, palette: NoorPalette, onSelect: (Int) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        items(tabs.size) { i ->
            FilterChip(
                selected = i == selected,
                onClick = { onSelect(i) },
                label = { Text(tabs[i]) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = palette.accent,
                    selectedLabelColor = palette.background,
                    labelColor = palette.text
                )
            )
        }
    }
}

@Composable
fun LoadingBox(palette: NoorPalette) {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        CircularProgressIndicator(color = palette.accent, strokeWidth = 2.dp, modifier = Modifier.size(28.dp))
    }
}

@Composable
fun OfflineNote(palette: NoorPalette, text: String = "محتاج إنترنت أول مرة بس. اتصل وجرّب تاني.", onRetry: (() -> Unit)? = null) {
    Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text, color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
        if (onRetry != null) TextButton(onClick = onRetry) { Text("حاول تاني", color = palette.accent) }
    }
}

/** Small round icon-like button with a text glyph (keeps the APK free of the big icon library). */
@Composable
fun GlyphButton(glyph: String, palette: NoorPalette, active: Boolean = false, contentDescription: String? = null, onClick: () -> Unit) {
    Box(
        modifier = Modifier.size(38.dp).clip(CircleShape)
            .background(if (active) palette.accent else palette.accent.copy(alpha = 0.12f))
            .clickable(onClickLabel = contentDescription?.let { com.example.i18n.say(it) }, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Text(glyph, color = if (active) palette.background else palette.accent, fontWeight = FontWeight.Bold) }
}

/** Pick (or create) a playlist to add [item] to. */
@Composable
fun AddToPlaylistDialog(item: PlayItem, store: PlaylistStore, palette: NoorPalette, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    val lists by store.lists.collectAsState()
    var newName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("أضف «${item.title}» إلى…", color = palette.accent) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                val all = if (lists.none { it.id == PlaylistStore.FAVORITES }) listOf(store.favorites()) + lists.filter { it.id != PlaylistStore.FAVORITES } else lists
                all.forEach { p ->
                    Text(
                        "• ${p.name} (${p.items.size})",
                        color = palette.text,
                        modifier = Modifier.fillMaxWidth().clickable { store.add(p.id, item); onDone(p.name) }.padding(vertical = 10.dp)
                    )
                }
                OutlinedTextField(newName, { newName = it.take(40) }, singleLine = true, placeholder = { Text("أو اسم قائمة جديدة") },
                    colors = com.example.ui.screens.noorFieldColors(palette), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(enabled = newName.isNotBlank(), onClick = {
                val p = store.create(newName)
                store.add(p.id, item)
                onDone(p.name)
            }) { Text("إنشاء وإضافة", color = palette.accent) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = palette.textSecondary) } }
    )
}

/** Full-screen video (tadabbur clips, recitation videos, the Makkah / Madinah live channels). */
@OptIn(UnstableApi::class)
@Composable
fun VideoDialog(url: String, title: String, palette: NoorPalette, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val exo = remember(url) {
        ExoPlayer.Builder(context).build().apply {
            val b = MediaItem.Builder().setUri(url)
            if (url.substringBefore('?').endsWith(".m3u8")) b.setMimeType(MimeTypes.APPLICATION_M3U8)
            setMediaItem(b.build())
            prepare()
            playWhenReady = true
        }
    }
    DisposableEffect(exo) {
        // The recitation / radio pauses while the video plays.
        com.example.playback.QuranPlayer.get(context).pause()
        onDispose { exo.release() }
    }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.fillMaxWidth().background(palette.background).padding(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(title, color = palette.accent, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("إغلاق", color = palette.accent) }
            }
            AndroidView(
                factory = { ctx -> PlayerView(ctx).apply { player = exo; useController = true } },
                modifier = Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp))
            )
            Spacer(Modifier.width(1.dp))
        }
    }
}
