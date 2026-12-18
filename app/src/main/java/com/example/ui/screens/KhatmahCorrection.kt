package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.MUSHAF_PAGES
import com.example.ui.components.arabicNumber
import com.example.ui.theme.NoorPalette

/**
 * Exact control over a khatmah: open a juz and tap its pages on or off, or mark a whole range, with undo.
 * Useful after reading from a printed mushaf, or to fix a page counted by mistake.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun KhatmahCorrectionDialog(
    k: Khatmah,
    juzStartPages: List<Int>,
    palette: NoorPalette,
    canUndo: Boolean,
    onSet: (from: Int, to: Int, done: Boolean) -> Unit,
    onUndo: () -> Unit,
    onDismiss: () -> Unit
) {
    var openJuz by remember { mutableStateOf<Int?>(null) }
    var fromText by remember { mutableStateOf("") }
    var toText by remember { mutableStateOf("") }
    fun juzRange(j: Int): IntRange {
        val start = juzStartPages.getOrNull(j - 1) ?: 1
        val end = (juzStartPages.getOrNull(j)?.minus(1) ?: MUSHAF_PAGES).coerceAtLeast(start)
        return start..end
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("تصحيح صفحات «${k.title}»", color = palette.accent) },
        text = {
            Column(modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState())) {
                Text("اضغط على جزء عشان تشوف صفحاته، وبعدين اضغط على أي صفحة تعلّمها أو تلغيها.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.padding(top = 8.dp)) {
                    (1..30).forEach { j ->
                        val r = juzRange(j)
                        val done = r.count { k.hasPage(it) }
                        val full = done == r.count()
                        Box(
                            modifier = Modifier.size(42.dp).clip(RoundedCornerShape(10.dp))
                                .background(if (full) palette.accent else if (done > 0) palette.accent.copy(alpha = 0.35f) else palette.accent.copy(alpha = 0.08f))
                                .border(if (openJuz == j) 2.dp else 0.dp, palette.text, RoundedCornerShape(10.dp))
                                .clickable { openJuz = if (openJuz == j) null else j },
                            contentAlignment = Alignment.Center
                        ) { Text(arabicNumber(j), color = if (full) palette.background else palette.text, fontSize = 14.sp) }
                    }
                }
                openJuz?.let { j ->
                    val r = juzRange(j)
                    Text("الجزء ${arabicNumber(j)} — صفحات ${arabicNumber(r.first)} إلى ${arabicNumber(r.last)}", color = palette.accent, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 10.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                        r.forEach { p ->
                            val on = k.hasPage(p)
                            Box(
                                modifier = Modifier.size(width = 44.dp, height = 34.dp).clip(RoundedCornerShape(8.dp))
                                    .background(if (on) palette.accent else palette.accent.copy(alpha = 0.08f))
                                    .clickable { onSet(p, p, !on) },
                                contentAlignment = Alignment.Center
                            ) { Text(arabicNumber(p), color = if (on) palette.background else palette.text, fontSize = 12.sp) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                        OutlinedButton(onClick = { onSet(r.first, r.last, true) }) { Text("علّم الجزء كله", color = palette.accent) }
                        OutlinedButton(onClick = { onSet(r.first, r.last, false) }) { Text("ألغِ الجزء", color = palette.accent) }
                    }
                }
                Text("أو حدّد مدى صفحات:", color = palette.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(fromText, { fromText = it.filter(Char::isDigit).take(3) }, label = { Text("من") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = noorFieldColors(palette), modifier = Modifier.weight(1f))
                    OutlinedTextField(toText, { toText = it.filter(Char::isDigit).take(3) }, label = { Text("إلى") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), colors = noorFieldColors(palette), modifier = Modifier.weight(1f))
                }
                val f = fromText.toIntOrNull()?.coerceIn(1, MUSHAF_PAGES)
                val t = (toText.toIntOrNull() ?: f)?.coerceIn(1, MUSHAF_PAGES)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    OutlinedButton(enabled = f != null && t != null, onClick = { onSet(f!!, t!!, true) }) { Text("علّمها مقروءة", color = palette.accent) }
                    OutlinedButton(enabled = f != null && t != null, onClick = { onSet(f!!, t!!, false) }) { Text("ألغِها", color = palette.accent) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("تم", color = palette.accent) } },
        dismissButton = { if (canUndo) TextButton(onClick = onUndo) { Text("↩︎ تراجع عن آخر تعديل", color = palette.textSecondary) } }
    )
}
