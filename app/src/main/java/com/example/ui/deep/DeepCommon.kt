package com.example.ui.deep

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.domain.ArabicText
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.NoorPalette

internal fun ar(n: Int): String = ArabicText.toArabicDigits(n.toString())

/** A rounded panel in the app's colours. */
@Composable
internal fun Panel(palette: NoorPalette, modifier: Modifier = Modifier, highlighted: Boolean = false, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.card)
            .border(1.dp, palette.accent.copy(alpha = if (highlighted) 0.6f else 0.16f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        content = content
    )
}

/** Ayah text where the words that differ are coloured and bold. [same] has one flag per token. */
internal fun diffText(tokens: List<String>, same: List<Boolean>, highlight: Color, background: Color): AnnotatedString = buildAnnotatedString {
    tokens.forEachIndexed { i, t ->
        if (i > 0) append(' ')
        if (same.getOrElse(i) { true }) append(t)
        else withStyle(SpanStyle(color = highlight, fontWeight = FontWeight.Bold, background = background)) { append(t) }
    }
}

@Composable
internal fun QuranLine(text: AnnotatedString, palette: NoorPalette, size: Int = 21, modifier: Modifier = Modifier) {
    Text(
        text,
        fontFamily = AmiriFontFamily,
        fontSize = size.sp,
        lineHeight = (size * 1.8).sp,
        color = palette.text,
        textAlign = TextAlign.Start,
        modifier = modifier
    )
}

/** Surah dropdown + ayah stepper. */
@Composable
internal fun AyahPicker(surah: Int, ayah: Int, palette: NoorPalette, onChange: (Int, Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val meta = QuranStaticCatalog.allSurahs.firstOrNull { it.number == surah }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.surface)
                    .clickable { open = true }.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("سورة ${meta?.nameArabic ?: ""}", color = palette.accent, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("▾", color = palette.accent)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }, containerColor = palette.surface) {
                QuranStaticCatalog.allSurahs.forEach { s ->
                    DropdownMenuItem(text = { Text("${ar(s.number)}. ${s.nameArabic}", color = palette.text) }, onClick = { open = false; onChange(s.number, 1) })
                }
            }
        }
        val max = meta?.ayahCount ?: 1
        StepButton("−", palette) { onChange(surah, (ayah - 1).coerceAtLeast(1)) }
        Text("آية ${ar(ayah)}", color = palette.text, modifier = Modifier.widthIn(min = 56.dp), textAlign = TextAlign.Center)
        StepButton("+", palette) { onChange(surah, (ayah + 1).coerceAtMost(max)) }
    }
}

@Composable
internal fun StepButton(label: String, palette: NoorPalette, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(10.dp)).background(palette.accent.copy(alpha = 0.14f)).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = palette.accent, fontWeight = FontWeight.Bold, fontSize = 18.sp) }
}

@Composable
internal fun BigAction(label: String, palette: NoorPalette, modifier: Modifier = Modifier, filled: Boolean = true, color: Color = palette.accent, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(16.dp))
            .background(if (filled) color else color.copy(alpha = 0.12f))
            .border(1.dp, color.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (filled) palette.background else color, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
    }
}

@Composable
internal fun Label(text: String, palette: NoorPalette, modifier: Modifier = Modifier) {
    Text(text, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, modifier = modifier)
}

@Composable
internal fun Title(text: String, palette: NoorPalette, modifier: Modifier = Modifier) {
    Text(text, color = palette.accent, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = modifier)
}

@Composable
internal fun Gap(h: Int = 8) = Spacer(Modifier.height(h.dp))

/** The numbered sources under an assistant answer; ayah sources open in the mushaf. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun SourcesRow(sources: List<com.example.deep.AiSource>, palette: NoorPalette, onOpenAyah: (Int, Int) -> Unit) {
    var expanded by remember { mutableStateOf<Int?>(null) }
    Column(Modifier.padding(top = 8.dp)) {
        Text("📚 المصادر", color = palette.accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        androidx.compose.foundation.layout.FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier.padding(top = 4.dp)
        ) {
            sources.forEach { s ->
                Text(
                    "[${ar(s.number)}] ${s.title}",
                    color = palette.text,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier.clip(RoundedCornerShape(10.dp))
                        .background(if (expanded == s.number) palette.accent.copy(alpha = 0.25f) else palette.surface)
                        .clickable { expanded = if (expanded == s.number) null else s.number }
                        .padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }
        sources.firstOrNull { it.number == expanded }?.let { s ->
            Column(Modifier.padding(top = 6.dp).fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(palette.surface).padding(10.dp)) {
                Text("${s.kind.arabicName} • ${s.title}", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                Text(s.text, color = palette.text, style = MaterialTheme.typography.bodySmall)
                if (s.surah > 0) Text(
                    "افتح في المصحف ←", color = palette.accent, style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.clickable { onOpenAyah(s.surah, s.ayah) }.padding(top = 4.dp)
                )
            }
        }
    }
}
