package com.example.ui.deep

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.deep.GalaxyMap
import com.example.ui.theme.LocalNoorPalette
import kotlin.math.sin

/** A soft colour per topic, spread around the colour wheel. */
private fun topicColor(t: Int, n: Int): Color {
    val hue = (t * 360f / n.coerceAtLeast(1) + 40f) % 360f
    return Color.hsv(hue, 0.55f, 1f)
}

/**
 * The Quran galaxy: all 6236 ayat as stars, placed by meaning (ayat about the same thing sit
 * together). Memorized ayat shine brighter, the ayah you are reading pulses, and a tap opens a
 * star. Pinch to zoom, drag to move, pick a topic to light up its constellation.
 */
@Composable
fun GalaxyScreen(vm: DeepViewModel, currentGlobal: Int, onOpenAyah: (Int, Int) -> Unit) {
    val palette = LocalNoorPalette.current
    val galaxy by vm.galaxy.collectAsState()
    val corpus by vm.corpus.collectAsState()
    val hifz by vm.hifz.collectAsState()
    LaunchedEffect(Unit) { vm.loadGalaxy() }
    val g = galaxy
    val c = corpus
    if (g == null || c == null) {
        Box(Modifier.fillMaxSize().background(Color(0xFF040812)), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = palette.accent) }
        return
    }
    val memorized = remember(hifz, c) {
        val pages = hifz.cards.keys
        BooleanArray(g.size) { i -> c.verses.getOrNull(i)?.page in pages }
    }
    var scale by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var selected by remember { mutableStateOf<Int?>(null) }
    var topicFilter by remember { mutableStateOf<Int?>(null) }
    val twinkle = rememberInfiniteTransition(label = "stars")
    val phase by twinkle.animateFloat(0f, 6.283f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Restart), label = "phase")
    val labelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD }
    }

    Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(Color(0xFF0D1B33), Color(0xFF040812))))) {
        Canvas(
            Modifier.fillMaxSize()
                .semantics { contentDescription = "مجرة القرآن: ${g.size} آية مرتبة حسب المعنى في ${g.topicNames.size} موضوع. اختر موضوعاً من الأسفل." }
                .pointerInput(Unit) {
                    detectTransformGestures { centroid, p, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(0.8f, 14f)
                        // Zoom around the fingers.
                        pan = (pan - centroid) * (newScale / scale) + centroid + p
                        scale = newScale
                    }
                }
                .pointerInput(g) {
                    detectTapGestures { tap ->
                        val side = minOf(size.width, size.height) * 0.92f
                        val ox = (size.width - side) / 2f
                        val oy = (size.height - side) / 2f
                        val wx = ((tap.x - pan.x) / scale - ox) / side
                        val wy = ((tap.y - pan.y) / scale - oy) / side
                        selected = g.nearest(wx, wy, 0.03f / scale.coerceAtLeast(1f) + 0.006f)
                    }
                }
        ) {
            val side = size.minDimension * 0.92f
            val ox = (size.width - side) / 2f
            val oy = (size.height - side) / 2f
            fun pos(i: Int) = Offset((ox + g.x[i] * side) * scale + pan.x, (oy + g.y[i] * side) * scale + pan.y)
            val n = g.topicNames.size
            val baseR = (1.3f * scale.coerceAtMost(4f)).coerceAtLeast(1.1f)
            for (i in 0 until g.size) {
                val p = pos(i)
                if (p.x < -10 || p.y < -10 || p.x > size.width + 10 || p.y > size.height + 10) continue
                val t = g.topic[i].toInt()
                val dim = topicFilter != null && topicFilter != t
                val tw = 0.75f + 0.25f * sin(phase + i * 0.37f)
                val mem = memorized[i]
                val alpha = when { dim -> 0.08f; mem -> 1f; else -> 0.55f * tw }
                val r = if (mem) baseR * 1.9f else baseR
                val color = topicColor(t, n)
                if (mem && !dim) drawCircle(color.copy(alpha = 0.18f), radius = r * 3f, center = p)
                drawCircle(color.copy(alpha = alpha), radius = r, center = p)
            }
            // The ayah being read: a pulsing gold ring.
            if (currentGlobal in 1..g.size) {
                val p = pos(currentGlobal - 1)
                val pr = 8f + 5f * (0.5f + 0.5f * sin(phase * 3f))
                drawCircle(Color(0xFFD4AF37), radius = pr, center = p, style = Stroke(2.5f))
            }
            selected?.let { s ->
                val p = pos(s)
                drawCircle(Color.White, radius = 10f, center = p, style = Stroke(2f))
            }
            // Topic names float over their constellations once zoomed in a bit.
            if (scale >= 1.6f || topicFilter != null) {
                labelPaint.textSize = 30f
                g.topicCenters.forEachIndexed { t, (cx, cy) ->
                    if (topicFilter != null && topicFilter != t) return@forEachIndexed
                    val p = Offset((ox + cx * side) * scale + pan.x, (oy + cy * side) * scale + pan.y)
                    labelPaint.color = android.graphics.Color.argb(200, 255, 255, 255)
                    drawContext.canvas.nativeCanvas.drawText(g.topicNames[t], p.x, p.y, labelPaint)
                }
            }
        }

        Column(Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(12.dp)) {
            Text("مجرة القرآن", color = Color(0xFFF3E5AB), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("كل نجمة آية، والآيات المتقاربة في المعنى متجاورة. المحفوظ بيلمع، والذهبي اللي بتقرأه.", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall)
        }

        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth()) {
            selected?.let { s ->
                val v = c.verses[s]
                Column(
                    Modifier.padding(12.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.surface.copy(alpha = 0.95f))
                        .clickable { onOpenAyah(v.surah, v.ayah) }.padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${vm.surahName(v.surah)} • ${ar(v.ayah)}", color = palette.accent, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text(g.topicNames.getOrElse(g.topic[s].toInt()) { "" }, color = topicColor(g.topic[s].toInt(), g.topicNames.size), style = MaterialTheme.typography.labelMedium)
                    }
                    QuranLine(AnnotatedString(v.text.take(260) + if (v.text.length > 260) "…" else ""), palette, 19)
                    Label("اضغط لفتح الآية في المصحف", palette)
                }
            }
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 10.dp)) {
                item {
                    TopicChip("الكل", Color.White, topicFilter == null) { topicFilter = null }
                }
                items(g.topicNames.size) { t ->
                    TopicChip(g.topicNames[t], topicColor(t, g.topicNames.size), topicFilter == t) {
                        topicFilter = if (topicFilter == t) null else t
                        selected = null
                    }
                }
            }
        }
    }
}

@Composable
private fun TopicChip(label: String, color: Color, selected: Boolean, onClick: () -> Unit) {
    Text(
        label,
        color = if (selected) Color(0xFF040812) else color,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
        modifier = Modifier.clip(RoundedCornerShape(14.dp))
            .background(if (selected) color else color.copy(alpha = 0.14f))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 7.dp)
    )
}

@Suppress("unused")
private fun GalaxyMap.describe(): String = "${size} stars"
