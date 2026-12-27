package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.shape.AbsoluteRoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.data.quran.QuranVerse
import com.example.mushaf.Ayah
import com.example.mushaf.MushafColors
import com.example.mushaf.MushafFont
import com.example.mushaf.MushafPage
import com.example.mushaf.Quran
import com.example.mushaf.TajweedHit
import com.example.mushaf.TajweedRule
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel

/** Mushaf page colours derived from the app theme, so all four palettes get a matching printed page. */
internal fun mushafColorsFor(palette: NoorPalette): MushafColors {
    val paper = palette.mushafPage
    val dark = paper.luminance() < 0.35f
    return MushafColors(
        paper = paper,
        ink = palette.mushafInk,
        marker = palette.mushafMarker,
        bannerFill = palette.mushafBorder.copy(alpha = 0.16f).compositeOver(paper),
        bannerBorder = palette.mushafBorder,
        bannerText = palette.mushafMarker,
        selection = palette.accent.copy(alpha = if (dark) 0.30f else 0.22f).compositeOver(paper),
        playing = palette.highlight.copy(alpha = if (dark) 0.34f else 0.26f).compositeOver(paper),
        // Tajweed colours are tuned for cream paper; lift them on a night page so they stay readable.
        tajweed = if (dark) TajweedRule.entries.associateWith { lerp(it.color, Color.White, 0.42f) } else emptyMap()
    )
}

// =====================================================================
// The printed page: paper, sheets, binding shadow and the illuminated frame.
// =====================================================================

/** A small tile of paper fibres and specks, repeated over the page like real mushaf paper. */
private fun paperGrain(dark: Boolean): ImageBitmap {
    val size = 192
    val bmp = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val rnd = java.util.Random(604)
    val canvas = android.graphics.Canvas(bmp)
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
    val base = if (dark) 0xFFFFFF else 0x5A3D1E
    // Fine grain.
    repeat(2600) {
        val a = 3 + rnd.nextInt(if (dark) 5 else 8)
        paint.color = (a shl 24) or base
        canvas.drawCircle(rnd.nextFloat() * size, rnd.nextFloat() * size, 0.35f + rnd.nextFloat() * 0.6f, paint)
    }
    // Long soft fibres.
    paint.strokeWidth = 0.6f
    paint.style = android.graphics.Paint.Style.STROKE
    repeat(70) {
        val a = 4 + rnd.nextInt(if (dark) 4 else 6)
        paint.color = (a shl 24) or base
        val x = rnd.nextFloat() * size
        val y = rnd.nextFloat() * size
        val len = 4f + rnd.nextFloat() * 14f
        val ang = rnd.nextFloat() * Math.PI.toFloat()
        canvas.drawLine(x, y, x + len * kotlin.math.cos(ang), y + len * kotlin.math.sin(ang), paint)
    }
    return bmp.asImageBitmap()
}

private fun DrawScope.drawPaper(grain: ImageBitmap, paper: Color) {
    drawRect(ShaderBrush(ImageShader(grain, TileMode.Repeated, TileMode.Repeated)))
    // Warm, slightly aged edges like a well-read copy.
    val dark = paper.luminance() < 0.35f
    drawRect(
        Brush.radialGradient(
            0.7f to Color.Transparent,
            1f to (if (dark) Color.Black.copy(alpha = 0.12f) else Color(0xFF8A5A22).copy(alpha = 0.06f)),
            center = center,
            radius = size.maxDimension * 0.72f
        )
    )
}

/** The page curves into the binding: a soft shadow along the spine side. */
private fun DrawScope.drawGutter(rightHand: Boolean) {
    val w = size.width * 0.05f
    val shade = Brush.horizontalGradient(
        0f to Color.Black.copy(alpha = 0.10f),
        0.35f to Color.Black.copy(alpha = 0.03f),
        1f to Color.Transparent,
        startX = if (rightHand) 0f else size.width,
        endX = if (rightHand) w else size.width - w
    )
    drawRect(shade, topLeft = Offset(if (rightHand) 0f else size.width - w, 0f), size = Size(w, size.height))
    // A faint highlight where the paper bends up again.
    val glow = Brush.horizontalGradient(
        0f to Color.Transparent,
        0.5f to Color.White.copy(alpha = 0.06f),
        1f to Color.Transparent,
        startX = if (rightHand) w else size.width - w * 2,
        endX = if (rightHand) w * 2 else size.width - w
    )
    drawRect(glow, topLeft = Offset(if (rightHand) w else size.width - w * 2, 0f), size = Size(w, size.height))
}

/** The page lifts off the sheets below it. */
private fun DrawScope.drawPageShadow() {
    val r = 6.dp.toPx()
    for (i in 1..4) {
        val grow = i * 1.2f
        drawRoundRect(
            Color.Black.copy(alpha = 0.05f),
            topLeft = Offset(-grow * 0.3f, grow * 0.6f),
            size = Size(size.width + grow * 0.6f, size.height + grow * 0.4f),
            cornerRadius = CornerRadius(r + grow)
        )
    }
}

/**
 * Edges of the sheets under the open page: on a right-hand page the pages already read are
 * stacked on the right, on a left-hand page the pages still to read are stacked on the left.
 * The block grows and shrinks as you move through the mushaf, like a real copy.
 */
private fun DrawScope.drawPageStack(page: Int, rightHand: Boolean, edge: Color, paper: Color) {
    val fraction = if (rightHand) page / 604f else (604 - page) / 604f
    val sheets = (1 + fraction * 5).toInt().coerceIn(1, 6)
    val step = 1.4.dp.toPx()
    val inset = 9.dp.toPx()
    val top = 7.dp.toPx()
    for (i in sheets downTo 1) {
        val dx = i * step
        val x = if (rightHand) size.width - inset - 4.dp.toPx() + dx else inset + 4.dp.toPx() - dx - 4.dp.toPx()
        drawRoundRect(
            if (i % 2 == 0) edge else lerp(paper, edge, 0.5f),
            topLeft = Offset(x, top + i * 0.7f),
            size = Size(4.dp.toPx(), size.height - top * 2 - i * 1.4f),
            cornerRadius = CornerRadius(2.dp.toPx())
        )
    }
}

/** Gilded double frame with corner rosettes, like the illuminated border of the Madinah print. */
private fun DrawScope.drawIlluminatedFrame(border: Color, marker: Color) {
    val outer = 2.2.dp.toPx()
    val gap = 3.2.dp.toPx()
    val gold = Brush.linearGradient(
        listOf(lerp(border, Color.White, 0.25f), border, lerp(border, Color.Black, 0.2f), border, lerp(border, Color.White, 0.25f)),
        start = Offset.Zero,
        end = Offset(size.width, size.height)
    )
    drawRect(gold, style = Stroke(width = outer))
    drawRect(
        border.copy(alpha = 0.55f),
        topLeft = Offset(gap, gap),
        size = Size(size.width - gap * 2, size.height - gap * 2),
        style = Stroke(width = 0.8.dp.toPx())
    )
    // Small band of beads between the two lines.
    val bead = 0.9.dp.toPx()
    val spacing = 9.dp.toPx()
    var x = gap * 2
    while (x < size.width - gap * 2) {
        drawCircle(border.copy(alpha = 0.45f), bead, Offset(x, gap / 2 + outer / 2))
        drawCircle(border.copy(alpha = 0.45f), bead, Offset(x, size.height - gap / 2 - outer / 2))
        x += spacing
    }
    // Corner rosettes.
    val rr = 5.dp.toPx()
    listOf(
        Offset(gap, gap), Offset(size.width - gap, gap),
        Offset(gap, size.height - gap), Offset(size.width - gap, size.height - gap)
    ).forEach { c ->
        drawCircle(border, rr, c)
        drawCircle(marker.copy(alpha = 0.9f), rr * 0.55f, c)
        drawCircle(border, rr * 0.22f, c)
    }
}

/** Mushaf-order ayah id (1‥6236), the id the page renderer uses. */
internal object MushafIds {
    private val offsets: IntArray = IntArray(115).also { arr ->
        Quran.surahs.forEach { s -> arr[s.number] = arr[s.number - 1] + s.ayahCount }
    }

    fun of(surah: Int, ayah: Int): Int = if (surah in 1..114) offsets[surah - 1] + ayah else -1

    /** (surah, ayah) of a mushaf id, or null when out of range. */
    fun ref(id: Int): Pair<Int, Int>? {
        if (id < 1 || id > offsets[114]) return null
        var s = 1
        while (s < 114 && offsets[s] < id) s++
        return s to (id - offsets[s - 1])
    }
}

private val HIZB_QUARTER_LABELS = listOf("", "ربع الحزب", "نصف الحزب", "ثلاثة أرباع الحزب")

/** "الحزب ٣" or "ربع الحزب ٣" for the quarter a page starts in. */
internal fun quarterLabel(hizbQuarter: Int): String {
    val hizb = (hizbQuarter - 1) / 4 + 1
    val q = (hizbQuarter - 1) % 4
    return if (q == 0) "الحزب ${arabicNumber(hizb)}" else "${HIZB_QUARTER_LABELS[q]} ${arabicNumber(hizb)}"
}

/**
 * One printed-style page: ornamented frame, running head (surah · juz · hizb), the exact 15-line
 * Madinah layout in the King Fahd Complex font, and the page number at the foot.
 */
@Composable
internal fun MushafPageFrame(
    pageNumber: Int,
    ayahs: List<Ayah>,
    verses: List<QuranVerse>,
    /** Global numbers of the ayat that open a hizb quarter. */
    quarterStarts: Set<Int>,
    palette: NoorPalette,
    colors: MushafColors,
    tajweed: Boolean,
    naturalMadd: Boolean,
    playingIds: Set<Int>,
    /** (ayah id, word number) being recited, read at draw time. */
    playingWord: (() -> Pair<Int, Int>?)? = null,
    bookmarkedIds: Set<Int>,
    /** Highlighter colours by ayah id (wins over the bookmark tint). */
    colorHighlights: Map<Int, Color> = emptyMap(),
    selectedIds: Set<Int>,
    hiddenIds: Set<Int>,
    hintFirstWord: Boolean,
    immersive: Boolean,
    /** One of two facing pages: joined to the other at the binding, and always shown whole. */
    openBook: Boolean = false,
    onAyahTap: (Ayah) -> Unit,
    onAyahLongPress: (Ayah) -> Unit,
    onTajweedTap: ((TajweedHit) -> Unit)?,
    onToggleChrome: () -> Unit
) {
    val first = verses.firstOrNull()
    val surahName = ayahs.firstOrNull()?.let { Quran.surah(it.surah).nameArabic }.orEmpty()
    // A quarter that starts on this page is announced in the margin, like the printed hizb marks.
    val quarterStart = verses.firstOrNull { it.globalNumber in quarterStarts }
    val hasSajda = verses.any { it.sajda }
    val highlights = remember(bookmarkedIds, colorHighlights, palette) { bookmarkedIds.associateWith { palette.accent } + colorHighlights }
    val headStyle = MaterialTheme.typography.labelMedium

    // Odd pages are right-hand pages (the binding is on their left), even pages left-hand pages.
    val rightHand = pageNumber % 2 == 1
    val grain = remember(colors.paper) { paperGrain(colors.paper.luminance() < 0.35f) }
    val edgeColor = remember(colors.paper) { lerp(colors.paper, Color.Black, 0.18f) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            // The block of sheets under the page, thicker on the side that holds more pages.
            .drawBehind { drawPageStack(pageNumber, rightHand, edgeColor, colors.paper) }
            .then(
                when {
                    !openBook -> Modifier.padding(horizontal = if (immersive) 5.dp else 9.dp, vertical = if (immersive) 4.dp else 6.dp)
                    // Room for the stacked sheets on the outer side only.
                    rightHand -> Modifier.absolutePadding(right = 9.dp, top = 4.dp, bottom = 4.dp)
                    else -> Modifier.absolutePadding(left = 9.dp, top = 4.dp, bottom = 4.dp)
                }
            )
            .drawBehind { drawPageShadow() }
            .clip(
                when {
                    !openBook -> AbsoluteRoundedCornerShape(6.dp)
                    rightHand -> AbsoluteRoundedCornerShape(topRight = 6.dp, bottomRight = 6.dp)
                    else -> AbsoluteRoundedCornerShape(topLeft = 6.dp, bottomLeft = 6.dp)
                }
            )
            .background(colors.paper)
            .drawBehind { drawPaper(grain, colors.paper) }
            .drawWithContent {
                drawContent()
                drawGutter(rightHand)
            }
            .padding(3.dp)
            .drawBehind { drawIlluminatedFrame(palette.mushafBorder, colors.marker) }
            .padding(4.dp)
            .testTag("mushaf_page_$pageNumber")
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 4.dp, vertical = 3.dp)) {
            // Running head: surah on the right, juz and hizb on the left.
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleChrome).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("سُورَةُ $surahName", fontFamily = MushafFont, fontSize = 15.sp, color = colors.marker)
                Spacer(Modifier.weight(1f))
                if (first != null) {
                    Text(
                        "الجزء ${arabicNumber(first.juz)} • ${quarterLabel(first.hizbQuarter)}",
                        style = headStyle,
                        color = colors.marker
                    )
                }
            }
            HorizontalRule(palette)
            BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // Only a phone held sideways scrolls the page; in portrait the whole page always fits.
                val landscape = !openBook && androidx.compose.ui.platform.LocalConfiguration.current.orientation ==
                    android.content.res.Configuration.ORIENTATION_LANDSCAPE && maxWidth > maxHeight
                val page: @Composable (Modifier) -> Unit = { mod ->
                    MushafPage(
                        ayahs = ayahs,
                        modifier = mod,
                        tajweed = tajweed,
                        naturalMadd = naturalMadd,
                        colors = colors,
                        selectedAyahIds = selectedIds,
                        highlightedAyahs = highlights,
                        playingAyahIds = playingIds,
                        playingWord = playingWord,
                        onAyahClick = onAyahTap,
                        onAyahLongClick = onAyahLongPress,
                        onTajweedClick = onTajweedTap,
                        hiddenAyahIds = hiddenIds,
                        hintFirstWord = hintFirstWord,
                        onBackgroundTap = onToggleChrome,
                        maxFontSize = if (landscape) 44f else 40f,
                        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp)
                    )
                }
                if (landscape) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) { page(Modifier.fillMaxWidth()) }
                } else {
                    page(Modifier.fillMaxSize())
                }
            }
            HorizontalRule(palette)
            Row(
                modifier = Modifier.fillMaxWidth().clickable(onClick = onToggleChrome).padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    quarterStart?.let { "۞ " + quarterLabel(it.hizbQuarter) }.orEmpty(),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.marker,
                    modifier = Modifier.weight(1f)
                )
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .border(1.dp, palette.mushafBorder, CircleShape)
                        .padding(horizontal = 10.dp, vertical = 1.dp)
                ) {
                    // Never the mushaf font here: it ligates digits into an ayah rosette.
                    Text(arabicNumber(pageNumber), fontFamily = AmiriFontFamily, fontSize = 14.sp, color = colors.marker)
                }
                Text(
                    if (hasSajda) "۩ سجدة تلاوة" else "",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.marker,
                    textAlign = TextAlign.End,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun HorizontalRule(palette: NoorPalette) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp)
            .height(0.8.dp)
            .background(palette.mushafBorder.copy(alpha = 0.5f))
    )
}

/** Page slider under the mushaf: drag to preview the surah and juz, release to jump. */
@Composable
internal fun PageScrubber(currentPage: Int, palette: NoorPalette, pageInfo: (Int) -> QuranVerse?, onJump: (Int) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var value by remember { mutableFloatStateOf(currentPage.toFloat()) }
    androidx.compose.runtime.LaunchedEffect(currentPage) { if (!dragging) value = currentPage.toFloat() }
    val shown = value.toInt().coerceIn(1, 604)
    val info = pageInfo(shown)
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "صفحة ${arabicNumber(shown)} من ٦٠٤",
                style = MaterialTheme.typography.labelMedium,
                color = if (dragging) palette.highlight else palette.accent
            )
            Spacer(Modifier.weight(1f))
            if (info != null) {
                val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == info.surah }?.nameArabic.orEmpty()
                Text("$name • الجزء ${arabicNumber(info.juz)}", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            }
        }
        Slider(
            value = value,
            onValueChange = { dragging = true; value = it },
            onValueChangeFinished = { dragging = false; onJump(value.toInt().coerceIn(1, 604)) },
            valueRange = 1f..604f,
            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent, inactiveTrackColor = palette.accent.copy(alpha = 0.2f)),
            modifier = Modifier.height(28.dp).testTag("page_scrubber")
        )
    }
}

/** Memorisation test on the page itself: ayat are veiled and revealed one tap at a time. */
@Composable
internal fun HifzTestBar(
    palette: NoorPalette,
    revealed: Int,
    total: Int,
    hint: Boolean,
    onRevealNext: () -> Unit,
    onRevealAll: () -> Unit,
    onHideAll: () -> Unit,
    onToggleHint: () -> Unit,
    onClose: () -> Unit,
    reciting: Boolean = false,
    onToggleRecite: (() -> Unit)? = null,
    onListenPage: (() -> Unit)? = null
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(palette.card)
            .border(1.dp, palette.accent.copy(alpha = 0.3f), RoundedCornerShape(14.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("اختبر حفظك", style = MaterialTheme.typography.titleSmall, color = palette.accent)
            Spacer(Modifier.width(8.dp))
            Text(
                "كشفت ${arabicNumber(revealed)} من ${arabicNumber(total)} • اضغط الآية لكشفها",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            TextButton(onClick = onClose) { Text("إنهاء", color = palette.accent) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(
                onClick = onRevealNext,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                modifier = Modifier.height(34.dp).testTag("hifz_reveal_next")
            ) { Text("اكشف التالية", style = MaterialTheme.typography.labelLarge) }
            OutlinedButton(onClick = onRevealAll, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(34.dp)) {
                Text("اكشف الكل", color = palette.accent, style = MaterialTheme.typography.labelMedium)
            }
            OutlinedButton(onClick = onHideAll, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(34.dp)) {
                Text("أخفِ الكل", color = palette.accent, style = MaterialTheme.typography.labelMedium)
            }
            ModeChipSmall(if (hint) "تلميح ✓" else "تلميح", hint, palette, onToggleHint)
        }
        if (onToggleRecite != null || onListenPage != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                if (onToggleRecite != null) {
                    Button(
                        onClick = onToggleRecite,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (reciting) palette.error else palette.highlight,
                            contentColor = palette.background
                        ),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                        modifier = Modifier.height(34.dp).testTag("hifz_recite")
                    ) { Text(if (reciting) "⏹ أوقف التسميع" else "🎙 سمّع بصوتك وتنكشف", style = MaterialTheme.typography.labelLarge) }
                }
                if (onListenPage != null) {
                    OutlinedButton(onClick = onListenPage, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp), modifier = Modifier.height(34.dp)) {
                        Text("🎧 اسمع الصفحة ×٣", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModeChipSmall(label: String, selected: Boolean, palette: NoorPalette, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .height(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.2f) else Color.Transparent)
            .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, style = MaterialTheme.typography.labelMedium, color = palette.accent) }
}

/** Explains a tapped tajweed letter: the rule, how it is read, its letters and the classical reference. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TajweedRuleSheet(hit: TajweedHit, colors: MushafColors, palette: NoorPalette, onOpenAyah: () -> Unit, onDismiss: () -> Unit) {
    val rule = hit.rule
    val ruleColor = colors.tajweedColor(rule)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = palette.surface) {
        Column(modifier = Modifier.padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(14.dp).clip(CircleShape).background(ruleColor))
                Spacer(Modifier.width(8.dp))
                Text(rule.label, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.accent)
            }
            Text(
                androidx.compose.ui.text.buildAnnotatedString {
                    append(hit.word.substring(0, hit.start))
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = ruleColor))
                    append(hit.word.substring(hit.start, hit.end))
                    pop()
                    append(hit.word.substring(hit.end))
                },
                fontFamily = MushafFont,
                fontSize = 40.sp,
                color = palette.text,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
            )
            RuleLine("التعريف", rule.definition, palette)
            RuleLine("المقدار والكيفية", rule.amount, palette)
            if (rule.letters.isNotBlank()) RuleLine("حروفه", rule.letters, palette)
            RuleLine("المرجع", rule.source, palette)
            if (rule.evidence.isNotBlank()) {
                Text(
                    rule.evidence,
                    fontFamily = AmiriFontFamily,
                    fontSize = 17.sp,
                    color = palette.textSecondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(palette.card)
                        .padding(10.dp)
                )
            }
            OutlinedButton(onClick = onOpenAyah, modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                Text("خيارات الآية ${arabicNumber(hit.ayah.number)}: تفسير واستماع وحفظ", color = palette.accent)
            }
        }
    }
}

@Composable
private fun RuleLine(title: String, body: String, palette: NoorPalette) {
    if (body.isBlank()) return
    Text(title, style = MaterialTheme.typography.labelMedium, color = palette.accent, modifier = Modifier.padding(top = 8.dp))
    Text(body, style = MaterialTheme.typography.bodyLarge, color = palette.text)
}

/** Where to go: surahs, the 30 ajza', the 240 hizb quarters (with their opening words) or a page number. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MushafIndexSheet(
    viewModel: NoorMainViewModel,
    palette: NoorPalette,
    currentSurah: Int,
    currentPage: Int,
    highlights: Map<Int, com.example.data.highlights.HighlightColor> = emptyMap(),
    onDismiss: () -> Unit,
    onOpenVerse: (QuranVerse) -> Unit,
    onOpenPage: (Int) -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var query by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = palette.surface) {
        Column(modifier = Modifier.padding(horizontal = 16.dp)) {
            Text("فهرس المصحف", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.accent)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp).horizontalScroll(rememberScrollState())) {
                listOf("السور", "الأجزاء", "الأحزاب والأرباع", "رقم صفحة", "تظليلاتي").forEachIndexed { i, label ->
                    ModeChipSmall(label, tab == i, palette) { tab = i }
                }
            }
            when (tab) {
                0 -> {
                    val normalized = com.example.domain.ArabicText.normalize(query)
                    val filtered = QuranStaticCatalog.allSurahs.filter {
                        query.isBlank() || com.example.domain.ArabicText.normalize(it.nameArabic).contains(normalized) ||
                            it.nameEnglish.contains(query, ignoreCase = true) || it.number.toString() == query.trim()
                    }
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = { Text("ابحث باسم السورة أو رقمها") },
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        colors = noorFieldColors(palette),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp).testTag("index_surah_search")
                    )
                    val listState = rememberLazyListState(initialFirstVisibleItemIndex = (currentSurah - 3).coerceAtLeast(0))
                    LazyColumn(state = listState, modifier = Modifier.heightIn(max = 520.dp)) {
                        items(filtered, key = { it.number }) { s ->
                            val isCurrent = s.number == currentSurah
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isCurrent) palette.accent.copy(alpha = 0.12f) else Color.Transparent)
                                    .clickable { viewModel.verse(s.number, 1)?.let(onOpenVerse) }
                                    .padding(vertical = 10.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IndexBadge(arabicNumber(s.number), palette)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(s.nameArabic, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = palette.text)
                                    Text("${s.revelationType} • ${arabicNumber(s.ayahCount)} آية", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                                }
                                Text("ص ${arabicNumber(s.startPage)}", style = MaterialTheme.typography.labelMedium, color = palette.accentMuted)
                            }
                        }
                    }
                }
                1 -> {
                    val starts = remember { viewModel.juzStarts() }
                    val currentJuz = viewModel.pageVerses(currentPage).firstOrNull()?.juz ?: 1
                    LazyColumn(state = rememberLazyListState((currentJuz - 3).coerceAtLeast(0)), modifier = Modifier.heightIn(max = 560.dp)) {
                        items(starts, key = { it.juz }) { v ->
                            IndexVerseRow(
                                badge = arabicNumber(v.juz),
                                title = "الجزء ${arabicNumber(v.juz)}",
                                verse = v,
                                isCurrent = v.juz == currentJuz,
                                palette = palette,
                                onClick = { onOpenVerse(v) }
                            )
                        }
                    }
                }
                2 -> {
                    val starts = remember { viewModel.quarterStarts() }
                    val currentQ = viewModel.pageVerses(currentPage).firstOrNull()?.hizbQuarter ?: 1
                    LazyColumn(state = rememberLazyListState((currentQ - 3).coerceAtLeast(0)), modifier = Modifier.heightIn(max = 560.dp)) {
                        items(starts, key = { it.hizbQuarter }) { v ->
                            val q = (v.hizbQuarter - 1) % 4
                            IndexVerseRow(
                                badge = listOf("●", "¼", "½", "¾")[q],
                                title = quarterLabel(v.hizbQuarter) + " • الجزء ${arabicNumber(v.juz)}",
                                verse = v,
                                isCurrent = v.hizbQuarter == currentQ,
                                palette = palette,
                                onClick = { onOpenVerse(v) }
                            )
                        }
                    }
                }
                4 -> HighlightsIndex(viewModel, highlights, palette, onOpenVerse)
                else -> {
                    var pageText by remember { mutableStateOf("") }
                    val target = pageText.trim().map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("").toIntOrNull()
                    val valid = target != null && target in 1..604
                    OutlinedTextField(
                        value = pageText,
                        onValueChange = { pageText = it.take(3) },
                        placeholder = { Text("من ١ إلى ٦٠٤") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Go),
                        keyboardActions = KeyboardActions(onGo = { if (valid) onOpenPage(target!!) }),
                        colors = noorFieldColors(palette),
                        modifier = Modifier.fillMaxWidth().testTag("index_page_field")
                    )
                    if (valid) {
                        val v = viewModel.pageVerses(target!!).firstOrNull()
                        if (v != null) {
                            val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == v.surah }?.nameArabic.orEmpty()
                            Text("تبدأ بسورة $name الآية ${arabicNumber(v.ayah)} • الجزء ${arabicNumber(v.juz)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                    Button(
                        onClick = { if (valid) onOpenPage(target!!) },
                        enabled = valid,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                    ) { Text("اذهب للصفحة") }
                    Spacer(Modifier.height(240.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun IndexBadge(text: String, palette: NoorPalette) {
    Box(
        modifier = Modifier
            .size(32.dp)
            .clip(CircleShape)
            .border(1.5.dp, palette.accent, CircleShape)
            .background(palette.accent.copy(alpha = 0.12f)),
        contentAlignment = Alignment.Center
    ) { Text(text, style = MaterialTheme.typography.labelMedium, color = palette.accent) }
}

@Composable
private fun IndexVerseRow(badge: String, title: String, verse: QuranVerse, isCurrent: Boolean, palette: NoorPalette, onClick: () -> Unit) {
    val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == verse.surah }?.nameArabic.orEmpty()
    // The opening words are how huffaz recognise a quarter; five words are enough.
    val opening = verse.text.split(' ').filter { it.isNotBlank() }.take(5).joinToString(" ")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (isCurrent) palette.accent.copy(alpha = 0.12f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IndexBadge(badge, palette)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = palette.accent)
            Text(opening, fontFamily = com.example.ui.theme.QuranFontFamily, fontSize = 18.sp, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("$name ${arabicNumber(verse.ayah)}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
        }
        Text("ص ${arabicNumber(verse.page)}", style = MaterialTheme.typography.labelMedium, color = palette.accentMuted)
    }
}
