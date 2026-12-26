package com.example.ui.daily

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.local.QuranStaticCatalog
import com.example.domain.ArabicText
import com.example.ui.deep.Label
import com.example.ui.deep.ar
import com.example.ui.theme.NoorPalette
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

internal fun surahName(n: Int): String = QuranStaticCatalog.allSurahs.firstOrNull { it.number == n }?.nameArabic.orEmpty()

/** "٤:٠٥ ص" */
internal fun clock(at: Long): String =
    ArabicText.toArabicDigits(SimpleDateFormat("h:mm", Locale.US).format(Date(at))) +
        if (Calendar.getInstance().apply { timeInMillis = at }.get(Calendar.HOUR_OF_DAY) < 12) " ص" else " م"

internal fun clock(hour: Int, minute: Int): String {
    val h = if (hour % 12 == 0) 12 else hour % 12
    return ArabicText.toArabicDigits("%d:%02d".format(Locale.US, h, minute)) + if (hour < 12) " ص" else " م"
}

/** "ساعتين و١٠ د" style gap, short enough for a card. */
internal fun gap(ms: Long): String {
    val mins = ((ms + 59_999L) / 60_000L).toInt().coerceAtLeast(0)
    val h = mins / 60
    val m = mins % 60
    return when {
        h == 0 -> "${ar(m)} دقيقة"
        m == 0 -> "${ar(h)} ساعة"
        else -> "${ar(h)} س و${ar(m)} د"
    }
}

/** The present moment, refreshed a few times a minute: enough for a countdown in minutes. */
@Composable
internal fun rememberNow(): State<Long> {
    val now = remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); now.longValue = System.currentTimeMillis() } }
    return now
}

/** A page of cards that scrolls. */
@Composable
internal fun DailyPage(palette: NoorPalette, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(palette.background).verticalScroll(rememberScrollState()).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content
    )
}

@Composable
internal fun Ring(progress: Float, palette: NoorPalette, size: Dp = 64.dp, stroke: Dp = 7.dp, color: Color = palette.accent, content: @Composable BoxScope.() -> Unit = {}) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "ring")
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val topLeft = Offset(w / 2, w / 2)
            val arc = Size(this.size.width - w, this.size.height - w)
            drawArc(color.copy(alpha = 0.16f), 0f, 360f, false, topLeft, arc, style = Stroke(w))
            if (p > 0f) drawArc(color, -90f, 360f * p, false, topLeft, arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        content()
    }
}

/** Selectable pills that wrap. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Choices(options: List<Pair<T, String>>, isSelected: (T) -> Boolean, palette: NoorPalette, onPick: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
        options.forEach { (value, label) -> Choice(label, isSelected(value), palette) { onPick(value) } }
    }
}

@Composable
internal fun Choice(label: String, selected: Boolean, palette: NoorPalette, modifier: Modifier = Modifier, color: Color = palette.accent, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.heightIn(min = 40.dp).clip(shape)
            .background(if (selected) color else palette.surface)
            .border(1.dp, color.copy(alpha = if (selected) 1f else 0.3f), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = if (selected) palette.background else palette.text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** Round check mark that can be ticked. */
@Composable
internal fun CheckDot(checked: Boolean, palette: NoorPalette, label: String, onClick: () -> Unit) {
    Box(
        Modifier.size(36.dp).clip(CircleShape)
            .background(if (checked) palette.highlight else Color.Transparent)
            .border(2.dp, if (checked) palette.highlight else palette.accent.copy(alpha = 0.5f), CircleShape)
            .clickable(onClick = onClick)
            .semantics { contentDescription = label + if (checked) "، تم" else "" },
        contentAlignment = Alignment.Center
    ) { if (checked) Text("✓", color = palette.background, fontWeight = FontWeight.Bold) }
}

@Composable
internal fun SwitchRow(title: String, subtitle: String?, checked: Boolean, palette: NoorPalette, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(title, color = palette.text, fontWeight = FontWeight.Bold)
            if (subtitle != null) Label(subtitle, palette)
        }
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent))
    }
}

/** A big number with a caption under it. */
@Composable
internal fun Stat(value: String, caption: String, palette: NoorPalette, modifier: Modifier = Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = palette.accent, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(caption, color = palette.textSecondary, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
    }
}

internal val WEEK_DAYS = listOf(
    Calendar.SATURDAY to "السبت", Calendar.SUNDAY to "الأحد", Calendar.MONDAY to "الاثنين", Calendar.TUESDAY to "الثلاثاء",
    Calendar.WEDNESDAY to "الأربعاء", Calendar.THURSDAY to "الخميس", Calendar.FRIDAY to "الجمعة"
)
