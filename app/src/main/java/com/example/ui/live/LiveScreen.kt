package com.example.ui.live

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.ai.AiProvider
import com.example.data.local.QuranStaticCatalog
import com.example.live.LiveCall
import com.example.live.LiveCard
import com.example.live.LivePhase
import com.example.live.LiveState
import com.example.mushaf.MushafFont
import com.example.ui.components.arabicNumber
import com.example.ui.mosque.Chip
import com.example.ui.mosque.Chips
import com.example.ui.mosque.GOLD
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.ui.viewmodel.QuranAiCompanionViewModel
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private val NIGHT = listOf(Color(0xFF07131F), Color(0xFF0B2A2B), Color(0xFF050B14))
private val SOFT = Color.White.copy(alpha = 0.72f)

private fun wordFor(s: LiveState) = when (s.phase) {
    LivePhase.IDLE -> ""
    LivePhase.CONNECTING -> "بتصل…"
    LivePhase.LISTENING -> if (s.muted) "الميكروفون مقفول" else "سامعك، اتكلم"
    LivePhase.THINKING -> "لحظة…"
    LivePhase.SPEAKING -> "المس النور لو عايز تقاطع"
    LivePhase.RECITING -> "الميكروفون مقفول أثناء التلاوة. المس النور عشان تتكلم"
}

/** «كلّم نور»: a spoken call with the assistant. */
@Composable
fun LiveScreen(viewModel: NoorMainViewModel, ai: QuranAiCompanionViewModel, onKey: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val call = viewModel.live
    val state by call.state.collectAsState()
    val settings by ai.aiSettings.collectAsState()
    val hasKey = settings.keyFor(AiProvider.GEMINI) != null
    var refused by remember { mutableStateOf(false) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok -> refused = !ok; if (ok) call.start() }

    fun close() { call.end(); onClose() }
    BackHandler(onBack = ::close)

    // The call lives only while it is on screen: no microphone in the background.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val watcher = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP && (context as? Activity)?.isChangingConfigurations != true) call.end() }
        lifecycle.addObserver(watcher)
        onDispose { lifecycle.removeObserver(watcher) }
    }
    DisposableEffect(state.open) {
        view.keepScreenOn = state.open
        onDispose { view.keepScreenOn = false }
    }
    // Opening another page or a video ends the call and leaves this screen.
    LaunchedEffect(Unit) { viewModel.navRequests.collect { onClose() } }
    LaunchedEffect(Unit) { viewModel.videoRequests.collect { onClose() } }

    Box(
        Modifier.fillMaxSize().background(Brush.verticalGradient(NIGHT)).testTag("live")
            .clickable(remember { MutableInteractionSource() }, indication = null) {}
    ) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("كلّم نور", fontFamily = AmiriFontFamily, fontSize = 26.sp, color = GOLD, modifier = Modifier.weight(1f))
                if (!state.open) Round(Icons.Default.Close, "إغلاق", Color.White.copy(alpha = 0.14f), 44, "live_close", ::close)
            }
            Light(
                call, state,
                Modifier.fillMaxWidth().weight(1f).clickable(remember { MutableInteractionSource() }, indication = null, role = Role.Button, enabled = state.open) { call.interrupt() }
                    .semantics { contentDescription = wordFor(state).ifEmpty { "نور" } }.testTag("live_light")
            )
            if (state.open) Talk(viewModel, call, state) else Before(
                state, hasKey, refused, call, ai,
                onCall = {
                    if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) call.start()
                    else mic.launch(Manifest.permission.RECORD_AUDIO)
                },
                onKey = { call.end(); onKey() }
            )
        }
    }
}

@Composable
private fun Before(state: LiveState, hasKey: Boolean, refused: Boolean, call: LiveCall, ai: QuranAiCompanionViewModel, onCall: () -> Unit, onKey: () -> Unit) {
    var voice by remember { mutableStateOf(call.voice) }
    val knows by ai.knowsMyDay.collectAsState()
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 18.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val note = state.problem ?: if (refused) "اسمح بالميكروفون من إعدادات الموبايل عشان نتكلم" else null
        if (note != null) Text(note, color = Color(0xFFFFC9A3), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.testTag("live_problem"))
        if (hasKey) {
            Text("اتكلم عادي وقاطع براحتك: «شغّل الكهف بصوت المنشاوي»، «هات آية عن الصبر وفسّرها»، «سجّل إني صليت العصر»", color = SOFT, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Chips { LiveCall.VOICES.forEach { (id, name) -> Chip(name, voice == id, "live_voice_$id") { voice = id; call.voice = id } } }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text("نور يعرف يومي", color = Color.White, style = MaterialTheme.typography.titleSmall)
                    Text("يقدر يشوف صلواتك ووردك وحفظك لما تسأله", color = SOFT, style = MaterialTheme.typography.bodySmall)
                }
                Switch(knows, ai::setKnowsMyDay, colors = SwitchDefaults.colors(checkedTrackColor = GOLD, checkedThumbColor = Color(0xFF1B1406)))
            }
            Wide("📞 ابدأ المكالمة", "live_call", onCall)
            if (state.badKey) Text("راجع المفتاح", color = GOLD, style = MaterialTheme.typography.titleSmall, modifier = Modifier.clickable(onClick = onKey).padding(8.dp))
        } else {
            Text("المكالمة محتاجة مفتاح Gemini، وده مجاني من جوجل. حطه مرة واحدة في صفحة المساعد.", color = SOFT, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Wide("حط المفتاح", "live_key", onKey)
        }
        Text(
            "صوتك بيروح لجوجل طول المكالمة. مع المفتاح المجاني جوجل ممكن تستخدم الكلام في تحسين خدماتها، فمتقولش حاجة خاصة. نور برنامج وممكن يغلط، والفتوى من أهل العلم.",
            color = Color.White.copy(alpha = 0.55f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun Talk(viewModel: NoorMainViewModel, call: LiveCall, state: LiveState) {
    val now by viewModel.nowPlaying.collectAsState()
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(wordFor(state), color = GOLD, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center, modifier = Modifier.testTag("live_phase"))
        Spacer(Modifier.height(10.dp))
        val scroll = rememberScrollState()
        LaunchedEffect(state.lines, state.cards) { scroll.animateScrollTo(scroll.maxValue) }
        Column(Modifier.fillMaxWidth().heightIn(max = 300.dp).verticalScroll(scroll), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val playing = now?.takeIf { state.phase == LivePhase.RECITING }
            if (playing != null) viewModel.verse(playing.surah, playing.ayah)?.let { AyahCard(it.surah, it.ayah, it.text) }
            else {
                state.lines.takeLast(2).forEach { l ->
                    Text(l.text, color = if (l.mine) SOFT else Color.White, style = if (l.mine) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                state.cards.forEach { c ->
                    when (c) {
                        is LiveCard.Ayah -> AyahCard(c.surah, c.ayah, c.text)
                        is LiveCard.Done -> Text("✓ ${c.action.summary}", color = GOLD, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        is LiveCard.Ask -> Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = 0.10f)).padding(14.dp).testTag("live_ask")) {
                            Text(c.action.summary, color = Color.White, style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 10.dp)) {
                                Chip("نفّذ", true, "live_yes") { call.agree(c) }
                                Chip("لأ", false, "live_no") { call.decline(c) }
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.padding(vertical = 18.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
            Round(if (state.muted) Icons.Default.MicOff else Icons.Default.Mic, if (state.muted) "افتح الميكروفون" else "اقفل الميكروفون", Color.White.copy(alpha = if (state.muted) 0.34f else 0.14f), 64, "live_mute") { call.mute(!state.muted) }
            Round(Icons.Default.CallEnd, "إنهاء المكالمة", Color(0xFFC8372D), 64, "live_end") { call.end() }
        }
    }
}

@Composable
private fun AyahCard(surah: Int, ayah: Int, text: String) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color(0xFFFBF5E4)).border(1.5.dp, GOLD, RoundedCornerShape(18.dp)).padding(14.dp).testTag("live_ayah"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(text, fontFamily = MushafFont, fontSize = 24.sp, lineHeight = 44.sp, color = Color(0xFF1B1406), textAlign = TextAlign.Center)
        Text("سورة ${QuranStaticCatalog.allSurahs[surah - 1].nameArabic} • ${arabicNumber(ayah)}", style = MaterialTheme.typography.labelMedium, color = Color(0xFF7A5A1E))
    }
}

@Composable
private fun Wide(text: String, tag: String, onClick: () -> Unit) = Text(
    text, color = Color(0xFF1B1406), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(GOLD).clickable(role = Role.Button, onClick = onClick).padding(15.dp).testTag(tag)
)

@Composable
private fun Round(icon: ImageVector, name: String, color: Color, size: Int, tag: String, onClick: () -> Unit) = Box(
    Modifier.size(size.dp).clip(CircleShape).background(color).clickable(role = Role.Button, onClick = onClick).testTag(tag), contentAlignment = Alignment.Center
) { Icon(icon, contentDescription = name, tint = Color.White, modifier = Modifier.size((size * 0.42f).dp)) }

/** An eight-pointed star of light that breathes with whoever is talking. */
@Composable
private fun Light(call: LiveCall, state: LiveState, modifier: Modifier) {
    var time by remember { mutableFloatStateOf(0f) }
    var loud by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = withFrameNanos { it }
        while (true) withFrameNanos { n ->
            val dt = ((n - last) / 1e9f).coerceIn(0f, 0.1f); last = n
            time += dt
            // Rises at once with the voice and falls softly.
            val target = call.level
            loud += (target - loud) * (1f - kotlin.math.exp(-dt * if (target > loud) 22f else 6f))
        }
    }
    val tint = when (state.phase) {
        LivePhase.SPEAKING -> Color(0xFFFFD98A)
        LivePhase.RECITING -> Color(0xFF8CF0C0)
        LivePhase.LISTENING -> if (state.muted) Color(0xFF8A94A0) else Color(0xFF8FD8FF)
        LivePhase.THINKING, LivePhase.CONNECTING -> Color(0xFFD9C2FF)
        LivePhase.IDLE -> GOLD
    }
    val star = remember { Path() }
    Canvas(modifier) {
        val c = center
        val base = size.minDimension * 0.24f
        val v = if (state.phase == LivePhase.RECITING) 0.35f + 0.25f * sin(time * 1.7f) else loud
        val r = base * (1f + 0.06f * sin(time * 1.1f) + 0.35f * v)
        drawCircle(Brush.radialGradient(listOf(tint.copy(alpha = 0.34f + 0.3f * v), tint.copy(alpha = 0.08f), Color.Transparent), c, r * 2.1f), r * 2.1f, c)
        for (ring in 0 until 5) {
            val spin = time * (0.10f + 0.05f * ring) * (if (ring % 2 == 0) 1 else -1)
            val far = r * (0.42f + 0.2f * ring + 0.10f * v * sin(time * 5f + ring))
            star.rewind()
            // {8/3}: the star of Islamic ornament, two turned squares with their sides carried on.
            for (k in 0 until 16) {
                val a = spin + k * PI.toFloat() / 8f
                val d = far * (if (k % 2 == 0) 1f else 0.765f)
                val p = Offset(c.x + d * cos(a), c.y + d * sin(a))
                if (k == 0) star.moveTo(p.x, p.y) else star.lineTo(p.x, p.y)
            }
            star.close()
            drawPath(star, lerp(tint, Color.White, 0.25f).copy(alpha = (0.75f - ring * 0.13f).coerceAtLeast(0.1f)), style = Stroke((2.4f - ring * 0.3f).dp.toPx(), join = StrokeJoin.Round), blendMode = BlendMode.Plus)
        }
        drawCircle(Brush.radialGradient(listOf(Color.White, tint.copy(alpha = 0.7f), Color.Transparent), c, r * (0.42f + 0.2f * v)), r * (0.42f + 0.2f * v), c)
    }
}
