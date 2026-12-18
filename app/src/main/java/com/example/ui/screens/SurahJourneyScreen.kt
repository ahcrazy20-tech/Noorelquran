package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.domain.JourneyPlace
import com.example.domain.QuranPlaces
import com.example.domain.SurahJourney
import com.example.ui.components.NoorCard
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.launch

private val THEME_COLORS = listOf(
    Color(0xFF2E9E8F), Color(0xFFD4A537), Color(0xFF7E57C2), Color(0xFFE0703C),
    Color(0xFF3F8FD8), Color(0xFFC2507A), Color(0xFF6BA34A), Color(0xFF9C7B54)
)

/** "A journey with the surah": story, causes of revelation, themes, places, people and lessons. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SurahJourneyScreen(viewModel: NoorMainViewModel, onOpenMushaf: () -> Unit) {
    val palette = LocalNoorPalette.current
    val selected by viewModel.selectedSurah.collectAsState()
    var surah by remember { mutableIntStateOf(selected.number) }
    var state by remember { mutableStateOf<NoorMainViewModel.JourneyState>(NoorMainViewModel.JourneyState.Loading) }
    var reload by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val meta = QuranStaticCatalog.allSurahs.first { it.number == surah }

    LaunchedEffect(surah, reload) {
        state = NoorMainViewModel.JourneyState.Loading
        state = viewModel.loadJourney(surah, refresh = reload > 0)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(palette.elevated, palette.card, palette.surface)))
                    .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
                    .padding(16.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (surah > 1) surah-- }) { Icon(Icons.Default.KeyboardArrowRight, contentDescription = "السورة السابقة", tint = palette.accent) }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                        Text("رحلة مع سورة", color = palette.textSecondary, style = MaterialTheme.typography.labelMedium)
                        Text(meta.nameArabic, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 38.sp, color = palette.accent)
                        Text("${meta.revelationType} • ${arabicNumber(meta.ayahCount)} آية • الجزء ${arabicNumber(meta.juzNumber)}", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { if (surah < 114) surah++ }) { Icon(Icons.Default.KeyboardArrowLeft, contentDescription = "السورة التالية", tint = palette.accent) }
                }
            }
        }
        when (val st = state) {
            NoorMainViewModel.JourneyState.Loading -> item {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth().padding(24.dp)) {
                    CircularProgressIndicator(color = palette.accent)
                    Text("نجهّز رحلتك مع السورة…", color = palette.textSecondary, modifier = Modifier.padding(top = 8.dp))
                }
            }
            NoorMainViewModel.JourneyState.NoKey -> item {
                NoorCard { Text("رحلة السورة يكتبها المساعد الذكي مرة واحدة ثم تُحفظ على جهازك. أضف مفتاح Gemini المجاني من شاشة المساعد لتبدأ.", color = palette.text) }
            }
            is NoorMainViewModel.JourneyState.Error -> item {
                NoorCard {
                    Text(st.message, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { reload++ }) { Text("حاول مرة أخرى", color = palette.accent) }
                }
            }
            is NoorMainViewModel.JourneyState.Ready -> journeyItems(st.journey, meta.number, meta.ayahCount, palette,
                onOpenAyah = { a -> viewModel.openAyah(surah, a); onOpenMushaf() },
                onPlayRange = { f, t -> viewModel.playRange(surah, f, t, 1) },
                onRefresh = { scope.launch { reload++ } })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun androidx.compose.foundation.lazy.LazyListScope.journeyItems(
    j: SurahJourney,
    surahNumber: Int,
    ayahCount: Int,
    palette: NoorPalette,
    onOpenAyah: (Int) -> Unit,
    onPlayRange: (Int, Int) -> Unit,
    onRefresh: () -> Unit
) {
    item {
        Chapter("١", "الحكاية", palette) {
            if (j.nameMeaning.isNotBlank()) Text("سبب التسمية: ${j.nameMeaning}", color = palette.accent, style = MaterialTheme.typography.bodyMedium)
            Text(j.overview, color = palette.text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
            if (j.context.isNotBlank()) Text(j.context, color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 6.dp))
        }
    }
    if (j.themes.isNotEmpty()) item {
        Chapter("٢", "محاور السورة", palette) {
            // Proportional ribbon: each theme takes the share of the surah it covers.
            Row(modifier = Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(8.dp))) {
                j.themes.forEachIndexed { i, t ->
                    val span = (t.to - t.from + 1).coerceAtLeast(1).toFloat()
                    Box(modifier = Modifier.weight(span).fillMaxWidth().height(26.dp).background(THEME_COLORS[i % THEME_COLORS.size]).clickable { onOpenAyah(t.from) })
                }
            }
            Text("من الآية ١ إلى ${arabicNumber(ayahCount)}", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
            j.themes.forEachIndexed { i, t ->
                Row(verticalAlignment = Alignment.Top, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Box(modifier = Modifier.padding(top = 4.dp).size(12.dp).clip(CircleShape).background(THEME_COLORS[i % THEME_COLORS.size]))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f).clickable { onOpenAyah(t.from) }) {
                        Text("${t.title} (${arabicNumber(t.from)}–${arabicNumber(t.to)})", color = palette.text, style = MaterialTheme.typography.titleSmall)
                        if (t.summary.isNotBlank()) Text(t.summary, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    IconButton(onClick = { onPlayRange(t.from, t.to) }) { Icon(Icons.Default.PlayArrow, contentDescription = "استمع للمحور", tint = palette.accent) }
                }
            }
        }
    }
    // Occasions of revelation come from an authenticated book, never from the AI (which could invent reports).
    item {
        Chapter("٣", "أسباب النزول (الصحيحة)", palette) {
            val context = androidx.compose.ui.platform.LocalContext.current
            var asbab by remember(surahNumber) { mutableStateOf<List<com.example.library.Sabab>?>(null) }
            androidx.compose.runtime.LaunchedEffect(surahNumber) {
                asbab = runCatching { com.example.library.AsbabStore.forSurah(context, surahNumber) }.getOrDefault(emptyList())
            }
            val list = asbab
            when {
                list == null -> Unit
                list.isEmpty() -> Text("لم يثبت سبب نزول صحيح لآيات هذه السورة في «${com.example.library.AsbabStore.SOURCE}».", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                else -> list.forEach { c ->
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp).clickable { onOpenAyah(c.ayat.first()) }) {
                        Box(modifier = Modifier.width(3.dp).height(64.dp).background(palette.accent.copy(alpha = 0.6f)))
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text("الآيات ${c.ayat.joinToString("، ") { arabicNumber(it) }}", color = palette.accent, style = MaterialTheme.typography.labelLarge)
                            Text(c.occasions.first(), color = palette.text, style = MaterialTheme.typography.bodyMedium, maxLines = 8, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                            if (c.occasions.size > 1) Text("و${arabicNumber(c.occasions.size - 1)} رواية أخرى — في «دراسة الآية»", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
            Text("المصدر: ${com.example.library.AsbabStore.SOURCE}", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp))
        }
    }
    if (j.places.isNotEmpty()) item {
        Chapter("٤", "خريطة الأماكن", palette) {
            JourneyMap(j.places, palette)
            j.places.forEachIndexed { i, p ->
                Row(modifier = Modifier.padding(top = 6.dp), verticalAlignment = Alignment.Top) {
                    Text(if (p.pin != null) arabicNumber(i + 1) else "•", color = palette.background, style = MaterialTheme.typography.labelSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.size(20.dp).clip(CircleShape).background(if (p.pin != null) palette.highlight else palette.textSecondary))
                    Spacer(modifier = Modifier.width(8.dp))
                    Column {
                        Text(p.name, color = palette.text, style = MaterialTheme.typography.titleSmall)
                        if (p.note.isNotBlank()) Text(p.note, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    if (j.people.isNotEmpty()) item {
        Chapter("٥", "الشخصيات والأقوام", palette) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                j.people.forEach { p ->
                    Column(
                        modifier = Modifier
                            .width(150.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.card)
                            .border(1.dp, palette.accent.copy(alpha = 0.2f), RoundedCornerShape(14.dp))
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Box(modifier = Modifier.size(44.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
                            Text(p.name.trim().firstOrNull()?.toString() ?: "؟", fontFamily = AmiriFontFamily, fontSize = 22.sp, color = palette.accent)
                        }
                        Text(p.name, color = palette.text, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                        Text(p.role, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                        if (p.ayat.isNotBlank()) Text("الآيات ${com.example.domain.ArabicText.toArabicDigits(p.ayat)}", color = palette.accent, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
    if (j.lessons.isNotEmpty() || j.virtues.isNotEmpty()) item {
        Chapter("٦", "زاد من السورة", palette) {
            j.lessons.forEach { Text("✦ $it", color = palette.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp)) }
            j.virtues.forEach { v ->
                Text("فضلها: ${v.text}", color = palette.accent, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp))
                if (v.source.isNotBlank()) Text(v.source, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    item {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text("كتبها المساعد الذكي وحُفظت على جهازك. راجع التفاصيل مع كتب التفسير المعتمدة.", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
            Button(onClick = { onOpenAyah(1) }, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background), modifier = Modifier.padding(top = 6.dp)) { Text("ابدأ قراءة السورة") }
            TextButton(onClick = onRefresh) {
                Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.textSecondary)
                Text(" إعادة كتابة الرحلة", color = palette.textSecondary)
            }
        }
    }
}

@Composable
private fun Chapter(number: String, title: String, palette: NoorPalette, content: @Composable () -> Unit) {
    NoorCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(30.dp).clip(CircleShape).background(palette.accent), contentAlignment = Alignment.Center) {
                Text(number, color = palette.background, style = MaterialTheme.typography.labelLarge)
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(title, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.accent)
        }
        Spacer(modifier = Modifier.height(6.dp))
        content()
    }
}

// ---- Stylised map of the region (lat 8..40, lon 28..56) ----
private const val LAT_MIN = 8.0
private const val LAT_MAX = 40.0
private const val LON_MIN = 28.0
private const val LON_MAX = 56.0

private val RED_SEA = listOf(29.9 to 32.5, 27.9 to 33.6, 25.0 to 35.0, 22.0 to 37.0, 19.0 to 38.8, 16.0 to 41.0, 13.5 to 42.8, 12.6 to 43.3,
    12.7 to 43.6, 15.0 to 42.7, 18.0 to 41.3, 21.0 to 39.1, 24.0 to 37.8, 27.0 to 35.5, 28.0 to 34.6, 29.5 to 34.95, 28.0 to 34.3, 28.2 to 33.4)
private val MEDITERRANEAN = listOf(31.2 to 28.0, 31.5 to 32.3, 31.3 to 34.2, 32.8 to 34.95, 34.4 to 35.8, 36.0 to 35.9, 36.6 to 36.2, 36.7 to 34.0, 36.2 to 30.0, 36.5 to 28.0)
private val GULF = listOf(30.0 to 48.5, 29.3 to 48.0, 27.0 to 50.0, 26.0 to 50.5, 24.5 to 51.6, 24.2 to 54.0, 25.8 to 56.0, 26.5 to 56.0, 27.2 to 56.0, 27.5 to 52.5, 28.8 to 50.8, 30.0 to 49.5)
private val ARABIAN_SEA = listOf(12.7 to 43.5, 13.0 to 45.0, 14.0 to 48.5, 15.5 to 52.0, 17.0 to 55.0, 18.0 to 56.0, 8.0 to 56.0, 8.0 to 43.5, 11.5 to 43.2)
private val CASPIAN = listOf(40.0 to 49.5, 38.5 to 48.9, 37.3 to 49.5, 36.9 to 51.5, 37.2 to 54.0, 38.5 to 53.8, 40.0 to 53.0)

@Composable
private fun JourneyMap(places: List<JourneyPlace>, palette: NoorPalette) {
    val pulse by rememberInfiniteTransition(label = "pins").animateFloat(0.6f, 1f, infiniteRepeatable(tween(1200), RepeatMode.Reverse), label = "pulse")
    val land = palette.card
    val sea = Color(0xFF2D6E8E).copy(alpha = 0.55f)
    val pin = palette.highlight
    val faint = palette.textSecondary.copy(alpha = 0.45f)
    val labelColor = palette.text.toArgb()
    val pins = places.mapIndexedNotNull { i, p -> p.pin?.let { i to it } }
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(((LON_MAX - LON_MIN) / (LAT_MAX - LAT_MIN)).toFloat())
            .clip(RoundedCornerShape(14.dp))
            .border(1.dp, palette.accent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
    ) {
        fun pt(lat: Double, lon: Double) = Offset(
            // RTL readers still expect east on the right, so the map is not mirrored.
            ((lon - LON_MIN) / (LON_MAX - LON_MIN) * size.width).toFloat(),
            ((LAT_MAX - lat) / (LAT_MAX - LAT_MIN) * size.height).toFloat()
        )
        drawRect(land)
        listOf(RED_SEA, MEDITERRANEAN, GULF, ARABIAN_SEA, CASPIAN).forEach { poly ->
            val path = Path()
            poly.forEachIndexed { i, (la, lo) -> val o = pt(la, lo); if (i == 0) path.moveTo(o.x, o.y) else path.lineTo(o.x, o.y) }
            path.close()
            drawPath(path, sea)
        }
        // All known places as faint dots, the surah's places as glowing numbered pins.
        QuranPlaces.all.forEach { drawCircle(faint, radius = 3.dp.toPx(), center = pt(it.lat, it.lon)) }
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor; textSize = 11.sp.toPx(); textAlign = android.graphics.Paint.Align.CENTER; isFakeBoldText = true
        }
        val numPaint = android.graphics.Paint(paint).apply { color = android.graphics.Color.WHITE; textSize = 10.sp.toPx() }
        pins.forEach { (i, p) ->
            val c = pt(p.lat, p.lon)
            drawCircle(pin.copy(alpha = 0.25f), radius = 14.dp.toPx() * pulse, center = c)
            drawCircle(pin, radius = 8.dp.toPx(), center = c)
            drawCircle(Color.White, radius = 8.dp.toPx(), center = c, style = Stroke(1.5.dp.toPx()))
            drawContext.canvas.nativeCanvas.drawText(com.example.domain.ArabicText.toArabicDigits((i + 1).toString()), c.x, c.y + 3.5.dp.toPx(), numPaint)
            drawContext.canvas.nativeCanvas.drawText(p.name, c.x, c.y - 12.dp.toPx(), paint)
        }
    }
}
