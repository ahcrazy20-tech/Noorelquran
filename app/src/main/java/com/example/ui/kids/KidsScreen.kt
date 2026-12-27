package com.example.ui.kids

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.deep.Haptics
import com.example.kids.Kids
import com.example.kids.KidsMode
import com.example.kids.KidsStore
import com.example.ui.daily.Choices
import com.example.ui.daily.DailyPage
import com.example.ui.daily.surahName
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.ar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.theme.quranTextStyle
import com.example.ui.viewmodel.NoorMainViewModel

/** Bright, but dark enough for white text to be easy to read on them. */
private val TILE_COLORS = listOf(Color(0xFF1B7F79), Color(0xFFB4532A), Color(0xFF5B4BA8), Color(0xFF2F7D3B), Color(0xFFA83A62), Color(0xFF2B66A8))

/** Short surahs for children: listen, repeat after a teaching recitation, then say it by heart. */
@Composable
fun KidsScreen(viewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { KidsStore.get(context) }
    val state by store.state.collectAsState()
    var surah by rememberSaveable { mutableIntStateOf(0) }
    if (surah > 0) {
        BackHandler { surah = 0 }
        key(surah) { Lesson(viewModel, store, surah, palette) { surah = it } }
        return
    }
    DailyPage(palette) {
        Panel(palette, highlighted = true) {
            Text("أهلاً يا بطل! 👋", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp)
            Text("معاك ${ar(state.stars)} ⭐ • ${Kids.title(state.stars)}", color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            Label("كل سورة فيها ٣ نجوم: اسمعها، وكرّرها ورا الشيخ، وقولها من حفظك.", palette, Modifier.padding(vertical = 6.dp))
            Kids.next(state.done)?.let { n -> BigAction("يلا نتعلم سورة ${surahName(n)}", palette, Modifier.fillMaxWidth().testTag("kids_next")) { surah = n } }
        }
        Text("مين يقرأ معاك؟", color = palette.accent, fontWeight = FontWeight.Bold)
        Choices(Kids.teachers, { it == state.teacher }, palette) { store.setTeacher(it) }
        Kids.surahs.chunked(2).forEachIndexed { r, row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEachIndexed { c, n ->
                    val color = TILE_COLORS[(r * 2 + c) % TILE_COLORS.size]
                    val stars = state.done[n]?.size ?: 0
                    Column(
                        Modifier.weight(1f).clip(RoundedCornerShape(24.dp)).background(Brush.verticalGradient(listOf(color, color.copy(alpha = 0.82f).compositeOver(Color.Black))))
                            .clickable { surah = n }.testTag("kids_$n").semantics { contentDescription = "سورة ${surahName(n)}، ${ar(stars)} نجوم" }
                            .padding(vertical = 18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(surahName(n), color = Color.White, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                        Stars(stars, 18)
                    }
                }
                if (row.size == 1) Spacer(Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Stars(n: Int, size: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(KidsMode.entries.size) { i -> Text("★", color = if (i < n) Color(0xFFFFD54F) else Color.White.copy(alpha = 0.35f), fontSize = size.sp) }
    }
}

@Composable
private fun Lesson(viewModel: NoorMainViewModel, store: KidsStore, surah: Int, palette: NoorPalette, onSurah: (Int) -> Unit) {
    val context = LocalContext.current
    val state by store.state.collectAsState()
    val ready by viewModel.quranReady.collectAsState()
    val verses = remember(surah, ready) { viewModel.surahVerses(surah) }
    val now by viewModel.nowPlaying.collectAsState()
    val waiting by viewModel.awaitingShadowRepeat.collectAsState()
    /** The way of learning that is going on. */
    var mode by rememberSaveable { mutableStateOf<KidsMode?>(null) }
    var lastHeard by rememberSaveable { mutableIntStateOf(0) }
    /** From memory: how many ayat are uncovered. */
    var shown by rememberSaveable { mutableIntStateOf(0) }
    var won by rememberSaveable { mutableStateOf(false) }

    fun finish(m: KidsMode) {
        store.finish(surah, m)
        won = true
        mode = null
        Haptics.play(context, Haptics.Kind.MILESTONE)
    }
    LaunchedEffect(now, verses.size) {
        val playing = now
        val m = mode ?: return@LaunchedEffect
        if (m == KidsMode.MEMORY) return@LaunchedEffect
        if (playing != null && playing.surah == surah) lastHeard = playing.ayah
        // The recitation ended by itself after its last ayah.
        else if (playing == null && verses.isNotEmpty() && lastHeard == verses.size) finish(m)
        else mode = null
    }
    DisposableEffect(Unit) { onDispose { if (viewModel.nowPlaying.value?.surah == surah) viewModel.stopAudioPlayback() } }

    DailyPage(palette) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("سورة ${surahName(surah)}", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 32.sp)
            val done = state.done[surah].orEmpty()
            Text(KidsMode.entries.joinToString("   ") { (if (it in done) "⭐ " else "☆ ") + it.label }, color = palette.text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
        if (won) Won(palette)
        if (mode == null) {
            KidsMode.entries.forEach { m ->
                val label = when (m) { KidsMode.LISTEN -> "🎧 أسمع السورة"; KidsMode.REPEAT -> "🎤 أكرّر ورا الشيخ"; KidsMode.MEMORY -> "🧠 أقولها من حفظي" }
                BigAction(label, palette, Modifier.fillMaxWidth().testTag("kids_${m.name}"), filled = m !in state.done[surah].orEmpty()) {
                    won = false; lastHeard = 0; shown = 0; mode = m
                    if (m == KidsMode.MEMORY) viewModel.stopAudioPlayback() else viewModel.playLesson(surah, store.state.value.teacher, m == KidsMode.REPEAT)
                }
            }
            if (won) Kids.next(state.done)?.takeIf { it != surah }?.let { n -> BigAction("السورة اللي بعدها: ${surahName(n)}", palette, Modifier.fillMaxWidth(), filled = false) { onSurah(n) } }
        } else if (mode == KidsMode.REPEAT && waiting) {
            Panel(palette, highlighted = true) {
                Text("دورك يا بطل! قول الآية زي الشيخ 🎤", color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                BigAction("قلتها! اللي بعدها", palette, Modifier.fillMaxWidth().testTag("kids_said")) { viewModel.completeShadowRepeatAndAdvance() }
            }
        } else if (mode == KidsMode.MEMORY) {
            Panel(palette, highlighted = true) {
                Text(if (shown < verses.size) "قول الآية ${ar(shown + 1)} من حفظك، وبعدين اكشفها وشوف" else "خلّصت السورة كلها!", color = palette.text, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                if (shown < verses.size) BigAction("اكشف الآية", palette, Modifier.fillMaxWidth().testTag("kids_reveal")) { shown++ }
                else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BigAction("قلتها صح ⭐", palette, Modifier.weight(1f).testTag("kids_right")) { finish(KidsMode.MEMORY) }
                    BigAction("أحاول تاني", palette, Modifier.weight(1f), filled = false) { shown = 0 }
                }
            }
        }
        Panel(palette) {
            verses.forEach { v ->
                val covered = mode == KidsMode.MEMORY && v.ayah > shown
                val on = now?.surah == surah && now?.ayah == v.ayah
                Text(
                    if (covered) "● ● ● ﴿${ar(v.ayah)}﴾" else "${v.text} ﴿${ar(v.ayah)}﴾",
                    style = quranTextStyle(28f), textAlign = TextAlign.Center,
                    color = when { covered -> palette.textSecondary.copy(alpha = 0.5f); on -> palette.accent; else -> palette.text },
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) palette.accent.copy(alpha = 0.14f) else Color.Transparent).padding(vertical = 4.dp, horizontal = 6.dp)
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Won(palette: NoorPalette) {
    var up by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { up = true }
    val scale by animateFloatAsState(if (up) 1f else 0.3f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessLow), label = "star")
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("⭐", fontSize = 72.sp, modifier = Modifier.scale(scale))
        Text("ما شاء الله عليك!", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp)
    }
}
