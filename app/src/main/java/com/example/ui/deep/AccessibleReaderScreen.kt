package com.example.ui.deep

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.QuranStaticCatalog
import com.example.deep.Haptics
import com.example.speech.VoiceSpeaker
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.launch

/** Text TalkBack can read well: Quranic small marks removed, wasla alif made a plain alif. */
internal fun speakable(uthmani: String): String = uthmani
    .replace(Regex("[\\u06D6-\\u06ED\\u08D3-\\u08FF]"), "")
    .replace('ٱ', 'ا')
    .replace("\u0640", "")
    .replace(Regex("\\s+"), " ")
    .trim()

/**
 * A reader for blind and low-vision users: one ayah at a time in very large, high-contrast text,
 * big buttons, swipe left/right to move, and every control described for TalkBack (with custom
 * actions on the ayah: play, next, previous, tafsir).
 */
@Composable
fun AccessibleReaderScreen(main: NoorMainViewModel, vm: DeepViewModel) {
    val context = LocalContext.current
    val settings by main.settings.collectAsState()
    val deep by vm.settings.collectAsState()
    var surah by rememberSaveable { mutableIntStateOf(settings.lastSurah.coerceAtLeast(1)) }
    var ayah by rememberSaveable { mutableIntStateOf(settings.lastAyah.coerceAtLeast(1)) }
    var tafsir by remember(surah, ayah) { mutableStateOf<String?>(null) }
    var showTafsir by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val meta = QuranStaticCatalog.allSurahs.firstOrNull { it.number == surah }
    val verse = main.verse(surah, ayah)
    val fg = Color(0xFFFFF3B0)
    val bg = Color.Black
    val scale = deep.accessibleFontScale

    fun go(delta: Int) {
        val count = meta?.ayahCount ?: 1
        var s = surah
        var a = ayah + delta
        if (a > count) { s = (surah % 114) + 1; a = 1 }
        if (a < 1) { s = if (surah == 1) 114 else surah - 1; a = QuranStaticCatalog.allSurahs.first { it.number == s }.ayahCount }
        surah = s; ayah = a
        showTafsir = false
        main.saveReadingPosition(s, a)
        Haptics.play(context, Haptics.Kind.TICK)
    }

    LaunchedEffect(surah, ayah, showTafsir) {
        if (showTafsir && tafsir == null) tafsir = main.tafsirFor(surah, ayah) ?: "التفسير غير متاح الآن (محتاج إنترنت أول مرة)."
    }

    val title = "سورة ${meta?.nameArabic ?: ""}، الآية ${ar(ayah)} من ${ar(meta?.ayahCount ?: 0)}"
    Column(
        Modifier.fillMaxSize().background(bg)
            .pointerInput(surah, ayah) {
                var total = 0f
                detectHorizontalDragGestures(onDragEnd = {
                    // Right-to-left reading: swipe left = next ayah.
                    if (total < -120) go(1) else if (total > 120) go(-1)
                    total = 0f
                }) { _, dx -> total += dx }
            }
            .padding(16.dp)
    ) {
        Text(
            title, color = fg, fontWeight = FontWeight.Bold, fontSize = (20 * scale.coerceAtMost(1.6f)).sp,
            modifier = Modifier.semantics { heading(); liveRegion = LiveRegionMode.Polite }
        )
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 12.dp)) {
            val text = if (showTafsir) tafsir ?: "…" else verse?.text ?: ""
            Text(
                text,
                color = if (showTafsir) Color.White else fg,
                fontFamily = if (showTafsir) null else AmiriFontFamily,
                fontSize = (26 * scale).sp,
                lineHeight = (26 * scale * 1.7f).sp,
                textAlign = TextAlign.Start,
                modifier = Modifier.semantics {
                    contentDescription = if (showTafsir) "التفسير: $text" else "$title: ${speakable(text)}"
                    customActions = listOf(
                        CustomAccessibilityAction("تشغيل التلاوة") { main.playOneAyah(surah, ayah); true },
                        CustomAccessibilityAction("الآية التالية") { go(1); true },
                        CustomAccessibilityAction("الآية السابقة") { go(-1); true },
                        CustomAccessibilityAction(if (showTafsir) "عرض الآية" else "عرض التفسير") { showTafsir = !showTafsir; true }
                    )
                }
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            A11yButton("السابقة", fg, Modifier.weight(1f)) { go(-1) }
            A11yButton("▶ استمع", fg, Modifier.weight(1.2f)) { main.playOneAyah(surah, ayah) }
            A11yButton("التالية", fg, Modifier.weight(1f)) { go(1) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
            A11yButton(if (showTafsir) "الآية" else "التفسير", fg, Modifier.weight(1f)) { showTafsir = !showTafsir }
            A11yButton("اقرأ التفسير بصوت", fg, Modifier.weight(1.4f)) {
                scope.launch {
                    val t = tafsir ?: main.tafsirFor(surah, ayah)
                    tafsir = t
                    if (!t.isNullOrBlank()) VoiceSpeaker.get(context).speak(t)
                }
            }
        }
        Text("حجم الخط", color = fg, modifier = Modifier.padding(top = 12.dp))
        Slider(
            value = scale, onValueChange = { v -> vm.updateSettings { it.copy(accessibleFontScale = v) } },
            valueRange = 1f..3f,
            colors = SliderDefaults.colors(thumbColor = fg, activeTrackColor = fg),
            modifier = Modifier.semantics { contentDescription = "حجم الخط ${ar((scale * 100).toInt())} بالمئة" }
        )
    }
}

@Composable
private fun A11yButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    androidx.compose.material3.Button(
        onClick = onClick,
        colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = color, contentColor = Color.Black),
        modifier = modifier.heightIn(min = 64.dp)
    ) { Text(label, fontWeight = FontWeight.Bold, fontSize = 18.sp, textAlign = TextAlign.Center) }
}
