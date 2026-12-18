package com.example.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.MUSHAF_PAGES
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.NoorPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

/** Numbers behind the khatmah insights, computed from the per-day log and the page map. */
object KhatmahMath {
    /** Consecutive days with reading up to today (today may still be empty without breaking it). */
    fun currentStreak(k: Khatmah, today: Long): Int {
        var day = if ((k.log[today] ?: 0) > 0) today else today - 1
        var n = 0
        while ((k.log[day] ?: 0) > 0) { n++; day-- }
        return n
    }

    fun bestStreak(k: Khatmah): Int {
        var best = 0
        var run = 0
        var prev: Long? = null
        k.log.filterValues { it > 0 }.keys.sorted().forEach { d ->
            run = if (prev != null && d == prev!! + 1) run + 1 else 1
            best = maxOf(best, run)
            prev = d
        }
        return best
    }

    /** Pages per day over the last [days] days (today included). */
    fun pace(k: Khatmah, today: Long, days: Int = 7): Double {
        val from = maxOf(today - days + 1, k.startDay)
        val span = (today - from + 1).coerceAtLeast(1)
        val sum = (from..today).sumOf { k.log[it] ?: 0 }
        return sum.toDouble() / span
    }

    /** Day the khatmah will be finished at the recent pace, or null if there's no pace yet. */
    fun forecastDay(k: Khatmah, today: Long): Long? {
        val p = pace(k, today)
        if (p <= 0.0 || k.remaining == 0) return null
        return today + ceil(k.remaining / p).toLong() - 1
    }

    /** The next [count] pages still to cover, in order from [Khatmah.nextPage], wrapping round. */
    fun nextUnread(k: Khatmah, count: Int): List<Int> {
        val out = ArrayList<Int>(count)
        var p = k.nextPage
        var guard = 0
        while (out.size < count && guard < MUSHAF_PAGES) {
            if (!k.hasPage(p)) out += p
            p = if (p >= MUSHAF_PAGES) 1 else p + 1
            guard++
        }
        return out
    }

    /** First page of each juz (30 values) → page ranges. */
    fun juzRanges(juzStartPages: List<Int>): List<IntRange> = juzStartPages.mapIndexed { i, start ->
        val end = juzStartPages.getOrNull(i + 1)?.minus(1) ?: MUSHAF_PAGES
        start..end.coerceAtLeast(start)
    }
}

private val MILESTONES = listOf(
    0.25f to "الربع", 1f / 3f to "الثلث", 0.5f to "النصف", 2f / 3f to "الثلثان", 0.75f to "ثلاثة الأرباع", 1f to "الختم"
)

private val PRAYERS = listOf("بعد الفجر", "بعد الظهر", "بعد العصر", "بعد المغرب", "بعد العشاء")

private fun dayLabel(epochDay: Long): String =
    SimpleDateFormat("EEEE d MMMM", Locale.forLanguageTag("ar")).format(Date(epochDay * 86_400_000L + 12 * 3_600_000L))

/**
 * Everything that makes a khatmah feel alive: today's wird split over the five prayers, the
 * streak, a forecast of the finishing day at the real pace, milestones, the 30-juz map and an
 * eight-week heat map of the days you read.
 */
@Composable
fun KhatmahInsights(
    k: Khatmah,
    today: Long,
    palette: NoorPalette,
    juzStartPages: List<Int>,
    onOpenPage: (Int) -> Unit
) {
    val accent = palette.accent
    val track = palette.accent.copy(alpha = 0.12f)
    val target = k.todayTarget(today)
    val left = (target - k.doneToday(today)).coerceAtLeast(0)

    // ---- Today's wird over the five prayers ----
    if (left > 0) {
        SectionTitle("ورد اليوم على الصلوات الخمس", palette)
        val pages = KhatmahMath.nextUnread(k, left)
        val per = ceil(pages.size / 5.0).toInt().coerceAtLeast(1)
        pages.chunked(per).forEachIndexed { i, chunk ->
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 2.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onOpenPage(chunk.first()) }
                    .padding(horizontal = 6.dp, vertical = 5.dp)
            ) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(accent))
                Spacer(Modifier.width(8.dp))
                Text(PRAYERS.getOrElse(i) { "بعدها" }, color = palette.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(
                    if (chunk.size == 1) "ص ${arabicNumber(chunk.first())}" else "ص ${arabicNumber(chunk.first())} ← ${arabicNumber(chunk.last())}",
                    color = accent,
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
        Text(
            "${arabicNumber(per)} ${if (per == 1) "صفحة" else "صفحات"} بعد كل صلاة وتخلص وردك من غير ما تحس — اضغط أي سطر يفتحلك الصفحة.",
            color = palette.textSecondary,
            style = MaterialTheme.typography.bodySmall
        )
    }

    // ---- Streak, pace, forecast ----
    val streak = KhatmahMath.currentStreak(k, today)
    val best = KhatmahMath.bestStreak(k)
    val pace = KhatmahMath.pace(k, today)
    SectionTitle("إنجازك", palette)
    Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth()) {
        Metric(if (streak > 0) "🔥 ${arabicNumber(streak)}" else "—", "أيام متتالية", palette)
        Metric(arabicNumber(best), "أطول سلسلة", palette)
        Metric(com.example.domain.ArabicText.toArabicDigits(String.format(Locale.US, "%.1f", pace)), "صفحة/يوم (٧ أيام)", palette)
    }
    val forecast = KhatmahMath.forecastDay(k, today)
    Text(
        when {
            k.remaining == 0 -> "خلصت كل الصفحات، تقبّل الله"
            forecast == null -> "ابدأ القراءة النهارده عشان نحسبلك موعد الختم المتوقع"
            forecast <= k.targetDay -> "بمعدلك الحالي هتختم ${dayLabel(forecast)} — قبل موعدك بـ ${arabicNumber((k.targetDay - forecast).toInt())} يوم ✨"
            else -> "بمعدلك الحالي هتختم ${dayLabel(forecast)}، بعد موعدك بـ ${arabicNumber((forecast - k.targetDay).toInt())} يوم — زوّد ${arabicNumber(ceil(k.remaining.toDouble() / k.daysLeft(today) - pace).toInt().coerceAtLeast(1))} صفحة يومياً وتلحق"
        },
        color = if (forecast != null && forecast > k.targetDay) palette.highlight else palette.text,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(top = 6.dp)
    )

    // ---- Milestones ----
    SectionTitle("محطات الختمة", palette)
    val fraction = k.done / MUSHAF_PAGES.toFloat()
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
        MILESTONES.forEach { (f, label) ->
            val reached = fraction >= f - 0.0001f
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (reached) accent.copy(alpha = 0.18f) else Color.Transparent)
                    .border(1.dp, accent.copy(alpha = if (reached) 0.8f else 0.25f), RoundedCornerShape(10.dp))
                    .padding(vertical = 6.dp)
            ) {
                Text(if (reached) "✓" else "○", color = if (reached) accent else palette.textSecondary, fontWeight = FontWeight.Bold)
                Text(label, color = if (reached) accent else palette.textSecondary, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
    }
    MILESTONES.firstOrNull { fraction < it.first - 0.0001f }?.let { (f, label) ->
        val pagesTo = (ceil(f * MUSHAF_PAGES).toInt() - k.done).coerceAtLeast(1)
        Text("باقي ${arabicNumber(pagesTo)} صفحة وتوصل ${label}", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 4.dp))
    }

    // ---- 30-juz map ----
    if (juzStartPages.size == 30) {
        SectionTitle("خريطة الأجزاء — اضغط جزء تكمّل منه", palette)
        val ranges = KhatmahMath.juzRanges(juzStartPages)
        ranges.chunked(6).forEachIndexed { rowIdx, row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                row.forEachIndexed { i, range ->
                    val juz = rowIdx * 6 + i + 1
                    val total = range.count()
                    val read = range.count { k.hasPage(it) }
                    val f = if (total > 0) read / total.toFloat() else 0f
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .weight(1f)
                            .aspectRatio(1f)
                            .clip(CircleShape)
                            .clickable { onOpenPage(range.firstOrNull { !k.hasPage(it) } ?: range.first) }
                    ) {
                        Canvas(Modifier.matchParentSizeCompat()) {
                            val stroke = size.minDimension * 0.12f
                            val inset = stroke / 2
                            drawArc(track, 0f, 360f, false, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke))
                            if (f > 0f) drawArc(accent, -90f, 360f * f, false, Offset(inset, inset), Size(size.width - stroke, size.height - stroke), style = Stroke(stroke, cap = StrokeCap.Round))
                            if (f >= 0.999f) drawCircle(accent.copy(alpha = 0.25f), radius = size.minDimension / 2 - stroke)
                        }
                        Text(arabicNumber(juz), color = if (f >= 0.999f) accent else palette.text, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    // ---- 8-week heat map ----
    SectionTitle("آخر ٨ أسابيع", palette)
    val weeks = 8
    Canvas(modifier = Modifier.fillMaxWidth().height(70.dp)) {
        val cols = weeks
        val cellW = size.width / cols
        val cellH = size.height / 7
        val c = minOf(cellW, cellH) * 0.8f
        val startDay = today - (weeks * 7 - 1)
        for (i in 0 until weeks * 7) {
            val day = startDay + i
            val col = cols - 1 - i / 7 // newest week on the left for right-to-left reading
            val row = i % 7
            val pages = k.log[day] ?: 0
            val color = when {
                day > today -> Color.Transparent
                pages == 0 -> track
                pages <= 2 -> accent.copy(alpha = 0.35f)
                pages <= 5 -> accent.copy(alpha = 0.6f)
                pages <= 10 -> accent.copy(alpha = 0.8f)
                else -> accent
            }
            drawRoundRect(color, Offset(col * cellW + (cellW - c) / 2, row * cellH + (cellH - c) / 2), Size(c, c), CornerRadius(c * 0.25f))
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
        Text("أقل", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
        listOf(0.12f, 0.35f, 0.6f, 0.8f, 1f).forEach { a ->
            Box(Modifier.padding(horizontal = 2.dp).size(10.dp).clip(RoundedCornerShape(2.dp)).background(accent.copy(alpha = a)))
        }
        Text("أكثر", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
    }
}

private fun Modifier.matchParentSizeCompat(): Modifier = this.then(Modifier.fillMaxWidth().aspectRatio(1f))

@Composable
private fun SectionTitle(text: String, palette: NoorPalette) {
    Text(text, color = palette.accent, style = MaterialTheme.typography.titleSmall, fontFamily = AmiriFontFamily, modifier = Modifier.padding(top = 12.dp, bottom = 4.dp))
}

@Composable
private fun Metric(value: String, label: String, palette: NoorPalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = palette.accent, style = MaterialTheme.typography.titleMedium)
        Text(label, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
    }
}
