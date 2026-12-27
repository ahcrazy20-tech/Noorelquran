package com.example.ui.umrah

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.deep.Haptics
import com.example.ui.daily.CheckDot
import com.example.ui.daily.DailyPage
import com.example.ui.daily.Ring
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.umrah.Hajj
import com.example.umrah.Rites
import com.example.umrah.Umrah
import com.example.umrah.UmrahStep
import com.example.umrah.UmrahStore
import com.example.umrah.UmrahWords

/** Walks the pilgrim through the umrah or the hajj one rite at a time, and counts the laps. */
@Composable
fun UmrahScreen(hajj: Boolean = false, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember(hajj) { if (hajj) UmrahStore.hajj(context) else UmrahStore.get(context) }
    val rites = store.rites
    val state by store.state.collectAsState()
    if (state.started && !state.finished(rites)) {
        val view = LocalView.current
        DisposableEffect(Unit) { view.keepScreenOn = true; onDispose { view.keepScreenOn = false } }
    }
    // Every step starts at the top of its own page.
    key(state.started, state.step) {
        DailyPage(palette) {
            when {
                !state.started -> Intro(store, state.packed, state.step > 0 || state.laps.values.any { it > 0 }, palette, onOpen)
                state.finished(rites) -> Finished(store, palette, onOpen)
                else -> {
                    val step = rites.steps[state.step]
                    Progress(rites, state.step, palette) { store.goTo(it) }
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(step.glyph, fontSize = 34.sp)
                        Text(step.title, color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp, textAlign = TextAlign.Center)
                        Text(step.summary, color = palette.text, textAlign = TextAlign.Center)
                    }
                    if (step.laps > 0) LapCounter(step, state.lapsOf(step), palette) { d ->
                        store.lap(step, d)
                        Haptics.play(context, if (d > 0 && state.lapsOf(step) + 1 == step.laps) Haptics.Kind.MILESTONE else Haptics.Kind.FOUND)
                    }
                    step.words.forEach { Words(it, palette) }
                    Panel(palette) {
                        Title("إزاي", palette)
                        step.points.forEach { Text("• $it", color = palette.text, modifier = Modifier.padding(top = 8.dp)) }
                    }
                    val left = step.laps - state.lapsOf(step)
                    if (!state.canLeave(step)) Label("فاضل ${ar(left)} من ${ar(step.laps)} عشان تنتقل للخطوة اللي بعدها.", palette)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (state.step > 0) BigAction("السابق", palette, Modifier.weight(1f), filled = false) { store.goTo(state.step - 1) }
                        if (state.canLeave(step)) BigAction(if (state.step == rites.steps.lastIndex) "خلّصت ${rites.name}" else "الخطوة التالية", palette, Modifier.weight(2f).testTag("umrah_next")) { store.goTo(state.step + 1) }
                    }
                    BigAction("ارجع لصفحة البداية", palette, Modifier.fillMaxWidth(), filled = false) { store.leave() }
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun Intro(store: UmrahStore, packed: Set<Int>, hasProgress: Boolean, palette: NoorPalette, onOpen: (String) -> Unit) {
    Panel(palette, highlighted = true) {
        Text("🕋 رفيق ${store.rites.name}", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        Text(store.rites.intro, color = palette.text, modifier = Modifier.padding(vertical = 8.dp))
        if (hasProgress) {
            BigAction("كمّل من مكان ما وقفت", palette, Modifier.fillMaxWidth().testTag("umrah_resume")) { store.resume() }
            Spacer(Modifier.height(8.dp))
        }
        BigAction(if (hasProgress) "ابدأ من الأول" else "ابدأ ${store.rites.name}", palette, Modifier.fillMaxWidth().testTag("umrah_start"), filled = !hasProgress) { store.start() }
        if (store.rites === Umrah) {
            Spacer(Modifier.height(8.dp))
            BigAction("🕋 اتدرّب الأول: طواف وسعي بالأبعاد الثلاثة", palette, Modifier.fillMaxWidth().testTag("umrah_practice"), filled = false) { onOpen("haram") }
        }
    }
    Panel(palette) {
        Title("الخطوات", palette)
        Label("دوس على أي خطوة عشان تقراها من دلوقتي.", palette)
        store.rites.steps.forEachIndexed { i, s ->
            Column(Modifier.fillMaxWidth().clickable { store.goTo(i); store.resume() }.padding(vertical = 7.dp)) {
                Text("${s.glyph} ${s.title}", color = palette.text, fontWeight = FontWeight.Bold)
                Label(s.summary, palette)
            }
        }
    }
    Panel(palette) {
        Title("قبل السفر", palette)
        Label("${ar(packed.size)} من ${ar(store.rites.packing.size)} جاهز", palette)
        store.rites.packing.forEachIndexed { i, item ->
            Row(Modifier.fillMaxWidth().clickable { store.togglePacked(i) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                CheckDot(i in packed, palette, item) { store.togglePacked(i) }
                Text(item, color = palette.text, modifier = Modifier.padding(horizontal = 10.dp))
            }
        }
    }
    Label("الخطوات على المشهور عند جمهور العلماء. لو حصلت لك حالة خاصة، زي الحيض أو نسيان خطوة أو محظور، اسأل أهل العلم أو مكاتب الإفتاء في الحرم.", palette)
}

@Composable
private fun Progress(rites: Rites, current: Int, palette: NoorPalette, onPick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        rites.steps.forEachIndexed { i, s ->
            // Only steps already reached can be reopened from here.
            Box(
                Modifier.weight(1f).clickable(enabled = i < current) { onPick(i) }.padding(vertical = 8.dp)
                    .semantics { contentDescription = "الخطوة ${ar(i + 1)}: ${s.title}" }
            ) {
                Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(if (i <= current) palette.accent else palette.accent.copy(alpha = 0.18f)))
            }
        }
    }
}

@Composable
private fun LapCounter(step: UmrahStep, done: Int, palette: NoorPalette, onLap: (Int) -> Unit) {
    Panel(palette, highlighted = true) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            Ring(done / step.laps.toFloat(), palette, size = 190.dp, stroke = 14.dp, color = if (done == step.laps) palette.highlight else palette.accent) {
                Box(
                    Modifier.size(150.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.14f))
                        .clickable(enabled = done < step.laps) { onLap(1) }.testTag("umrah_lap")
                        .semantics { contentDescription = "خلّصت ${step.counted}. المحسوب ${ar(done)} من ${ar(step.laps)}" },
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(ar(done), color = palette.accent, fontWeight = FontWeight.Bold, fontSize = 54.sp)
                        Text("من ${ar(step.laps)}", color = palette.textSecondary)
                    }
                }
            }
            Text(
                when {
                    done == step.laps -> "خلّصت الـ${ar(step.laps)}، تقبّل الله 🌿"
                    step.laps == 3 * Umrah.LAPS -> "الجمرة ${Hajj.JAMARAT[done / Umrah.LAPS]}: الحصاة ${ar(done % Umrah.LAPS + 1)} من ${ar(Umrah.LAPS)}"
                    step.counted == Hajj.STONE -> "الحصاة ${ar(done + 1)}"
                    step.key.startsWith(Umrah.SAI) -> "انت في الشوط ${ar(done + 1)}: " + if (done % 2 == 0) "من الصفا للمروة" else "من المروة للصفا"
                    else -> "انت في الشوط ${ar(done + 1)}"
                },
                color = palette.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp)
            )
            if (done < step.laps) Label("دوس على الدايرة بعد كل ${step.counted}", palette)
            if (done > 0) Text("رجّع ${step.counted}", color = palette.accent, modifier = Modifier.clickable { onLap(-1) }.padding(12.dp))
        }
    }
}

@Composable
private fun Words(w: UmrahWords, palette: NoorPalette) {
    Panel(palette) {
        Text(w.whenSaid, color = palette.accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
        Text(w.text, color = palette.text, fontFamily = AmiriFontFamily, fontSize = 22.sp, lineHeight = 40.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        Label(w.source, palette)
    }
}

@Composable
private fun Finished(store: UmrahStore, palette: NoorPalette, onOpen: (String) -> Unit) {
    Panel(palette, highlighted = true) {
        Column(Modifier.fillMaxWidth().padding(vertical = 18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🕋", fontSize = 54.sp)
            Text(store.rites.doneTitle, color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, textAlign = TextAlign.Center)
            Text(store.rites.doneWords, color = palette.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
        }
        BigAction("افتح المصحف", palette, Modifier.fillMaxWidth()) { onOpen("MUSHAF") }
        Spacer(Modifier.height(8.dp))
        BigAction("رجوع للخطوات", palette, Modifier.fillMaxWidth(), filled = false) { store.goTo(store.rites.steps.lastIndex) }
        Spacer(Modifier.height(8.dp))
        BigAction("صفحة البداية", palette, Modifier.fillMaxWidth(), filled = false) { store.leave() }
    }
}
