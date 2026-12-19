package com.example.ui.deep

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.theme.LocalNoorPalette

/**
 * "Shazam for the Quran": hold the phone near the imam or a recording, and the app finds the ayah
 * and opens it. "Follow the imam" keeps listening and moves along with the recitation.
 */
@Composable
fun ShazamScreen(vm: DeepViewModel, onOpenAyah: (Int, Int) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val state by vm.listen.collectAsState()
    val corpus by vm.corpus.collectAsState()
    var follow by rememberSaveable { mutableStateOf(false) }
    var permissionDenied by rememberSaveable { mutableStateOf(false) }
    val mic = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) vm.startListening(follow) else permissionDenied = true
    }
    DisposableEffect(Unit) { onDispose { vm.stopListening() } }

    fun start() {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) vm.startListening(follow)
        else mic.launch(Manifest.permission.RECORD_AUDIO)
    }

    val listening = state is DeepViewModel.Listen.Listening || (state as? DeepViewModel.Listen.Found)?.follow == true
    val level = (state as? DeepViewModel.Listen.Listening)?.level ?: 0f
    val pulse = rememberInfiniteTransition(label = "pulse")
    val ring by pulse.animateFloat(0f, 1f, infiniteRepeatable(tween(1600, easing = LinearEasing), RepeatMode.Restart), label = "ring")
    val boost by animateFloatAsState(((level + 2f) / 12f).coerceIn(0f, 1f), label = "lvl")

    LazyColumn(
        Modifier.fillMaxSize().background(palette.background).padding(horizontal = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(vertical = 16.dp)
    ) {
        item {
            Text(
                when {
                    listening && follow -> "بتابع الإمام… سيب الموبايل قريب من الصوت"
                    listening -> "بسمع… خلّي الموبايل قريب من التلاوة"
                    else -> "اضغط واسمعني آية من الإمام أو أي تلاوة"
                },
                color = palette.text, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
        item {
            Box(Modifier.size(230.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val c = Offset(size.width / 2, size.height / 2)
                    val base = size.minDimension * 0.28f
                    if (listening) for (k in 0 until 3) {
                        val t = (ring + k / 3f) % 1f
                        drawCircle(palette.accent.copy(alpha = (1f - t) * 0.45f), radius = base + t * size.minDimension * 0.24f * (0.6f + boost), center = c, style = Stroke(width = 3f))
                    }
                    drawCircle(palette.accent.copy(alpha = 0.16f), radius = base * (1.12f + boost * 0.18f), center = c)
                }
                Box(
                    Modifier.size(128.dp).clip(CircleShape).background(if (listening) palette.accent else palette.card)
                        .clickable(onClickLabel = if (listening) "إيقاف الاستماع" else "ابدأ التعرف على الآية") { if (listening) vm.stopListening() else start() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(if (listening) "■" else "۝", color = if (listening) palette.background else palette.accent, fontSize = 52.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column0(Modifier.weight(1f)) {
                    Text("تابع الإمام", color = palette.accent, fontWeight = FontWeight.Bold)
                    Label("يفضل يسمع ويحرّك المصحف مع القراءة آية بآية (في التراويح والقيام)", palette)
                }
                Switch(
                    checked = follow, onCheckedChange = { follow = it; if (listening) vm.startListening(it) },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                )
            }
        }
        if (permissionDenied) item { Label("محتاج صلاحية الميكروفون عشان أسمع التلاوة.", palette) }
        val s = state
        when (s) {
            is DeepViewModel.Listen.Listening -> if (s.heard.isNotBlank()) item {
                Label("سمعت: «${s.heard.takeLast(160)}»", palette, Modifier.fillMaxWidth())
            }
            is DeepViewModel.Listen.Failed -> item { Text(s.message, color = palette.error, textAlign = TextAlign.Center) }
            is DeepViewModel.Listen.Found -> {
                val best = s.matches.first()
                if (s.follow) {
                    item {
                        val c = corpus
                        val next = c?.verses?.getOrNull(best.endVerse.globalNumber)
                        Panel(palette, highlighted = true, onClick = { onOpenAyah(best.endVerse.surah, best.endVerse.ayah) }) {
                            Title("الآن: ${vm.surahName(best.endVerse.surah)} • ${ar(best.endVerse.ayah)}", palette)
                            QuranLine(AnnotatedString(best.endVerse.text), palette, 24, Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite })
                            if (next != null) {
                                Label("بعدها:", palette, Modifier.padding(top = 8.dp))
                                QuranLine(AnnotatedString(next.text), palette, 18)
                            }
                        }
                    }
                } else {
                    item {
                        Panel(palette, highlighted = true) {
                            Title("${vm.surahName(best.verse.surah)} • الآية ${ar(best.verse.ayah)}" +
                                if (best.endVerse.globalNumber != best.verse.globalNumber) " – ${ar(best.endVerse.ayah)}" else "", palette)
                            Label("ثقة ${ar((best.confidence * 100).toInt())}٪ • صفحة ${ar(best.verse.page)}", palette)
                            QuranLine(AnnotatedString(best.verse.text), palette, 22, Modifier.padding(vertical = 6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                BigAction("افتح في المصحف", palette, Modifier.weight(1f)) { onOpenAyah(best.endVerse.surah, best.endVerse.ayah) }
                                BigAction("اسمع تاني", palette, Modifier.weight(1f), filled = false) { start() }
                            }
                        }
                    }
                    val others = s.matches.drop(1)
                    if (others.isNotEmpty()) {
                        item { Label("أو يمكن تكون:", palette, Modifier.fillMaxWidth()) }
                        items(others, key = { it.verse.globalNumber }) { m ->
                            Panel(palette, onClick = { onOpenAyah(m.verse.surah, m.verse.ayah) }) {
                                Text("${vm.surahName(m.verse.surah)} • ${ar(m.verse.ayah)} (${ar((m.confidence * 100).toInt())}٪)", color = palette.accent)
                                QuranLine(AnnotatedString(m.verse.text.take(140)), palette, 17)
                            }
                        }
                    }
                }
            }
            DeepViewModel.Listen.Idle -> item {
                Label("بيشتغل حتى لو القارئ مكمّل من نص آية لآية بعدها، وبيستحمل كلمات فايتة أو مش واضحة. التعرف على الكلام بيستخدم خدمة جوجل على موبايلك.", palette, Modifier.fillMaxWidth().semantics { contentDescription = "شرح الميزة" })
            }
        }
    }
}

@Composable
private fun Column0(modifier: Modifier, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) =
    androidx.compose.foundation.layout.Column(modifier, content = content)
