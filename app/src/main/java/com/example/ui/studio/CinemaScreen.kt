package com.example.ui.studio

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.data.remote.RecitationTimings
import com.example.data.remote.SurahTimings
import com.example.data.remote.VerseTiming
import com.example.mushaf.Quran
import com.example.playback.NowPlaying
import com.example.playback.PlayClock
import com.example.studio.AyahTimeline
import com.example.studio.Caption
import com.example.studio.Scene
import com.example.ui.daily.surahName
import com.example.ui.deep.DayPhase
import com.example.ui.deep.ar
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** The scene that suits the time of day. */
internal fun sceneOf(phase: DayPhase): Scene = when (phase) {
    DayPhase.FAJR, DayPhase.MORNING -> Scene.DAWN
    DayPhase.NOON -> Scene.SEA
    DayPhase.ASR, DayPhase.MAGHRIB -> Scene.DESERT
    DayPhase.NIGHT -> Scene.NIGHT
}

/** A whole surah, and whether its times are the recording's own (or only shares of each ayah). */
private class SurahOnScreen(val timeline: AyahTimeline, val exact: Boolean, val timings: SurahTimings)

/**
 * Listening without the app around it: the ayat over a living sky, lit word by word. A tap shows
 * the controls.
 */
@Composable
fun CinemaScreen(viewModel: NoorMainViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val settings by viewModel.settings.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val reciter by viewModel.selectedReciter.collectAsState()
    var picked by rememberSaveable { mutableStateOf<Scene?>(null) }
    val byTime = remember { sceneOf(DayPhase.now()) }
    val scene = picked ?: byTime
    var controls by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    LaunchedEffect(controls, touches, isPlaying) { if (controls && isPlaying) { delay(4_000); controls = false } }
    BackHandler(onBack = onClose)

    LaunchedEffect(Unit) { if (nowPlaying == null) viewModel.playFrom(settings.lastSurah, settings.lastAyah) }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val bars = (context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { view.keepScreenOn = false; bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    val recited = rememberRecited(viewModel)
    val shown = recited.shown

    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("cinema")
            .clickable(remember { MutableInteractionSource() }, indication = null) { controls = !controls }
    ) {
        SceneView(
            scene, null, recited.timeline,
            Caption("سورة ${surahName(shown.surah)}", if (controls) "" else reciter.nameArabic), highlight = recited.byWord, Modifier.fillMaxSize()
        ) { recited.place() }

        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(18.dp)) {
                RoundButton(Icons.Default.Close, "إغلاق", 46.dp, Modifier.align(Alignment.TopStart).testTag("cinema_close"), onClose)
                Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        RoundButton(Icons.Default.SkipPrevious, "الآية السابقة", 54.dp) { touches++; viewModel.skipAyah(-1) }
                        RoundButton(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (isPlaying) "إيقاف مؤقت" else "تشغيل", 70.dp) {
                            touches++
                            if (nowPlaying == null) viewModel.playFrom(shown.surah, shown.ayah) else viewModel.togglePause()
                        }
                        RoundButton(Icons.Default.SkipNext, "الآية التالية", 54.dp) { touches++; viewModel.skipAyah(1) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Scene.entries.filter { it != Scene.PHOTO && it != Scene.STORY }.forEach { s ->
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(Color.White.copy(alpha = if (s == scene) 0.38f else 0.14f))
                                    .clickable(onClickLabel = s.arabicName) { touches++; picked = s }.testTag("cinema_${s.name}"),
                                contentAlignment = Alignment.Center
                            ) { Text(s.glyph) }
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        listOf(15, 30, 60).forEach { m ->
                            Text(
                                "نوم ${ar(m)} د", color = Color.White, style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.14f)).clickable { touches++; viewModel.setSleepTimer(m) }.padding(horizontal = 14.dp, vertical = 8.dp)
                            )
                        }
                    }
                    Spacer(Modifier.size(4.dp))
                }
            }
        }
    }
}

/** What is being recited, ready to be written word by word. */
internal class Recited(val shown: NowPlaying, val timeline: AyahTimeline?, /** The recording times its words. */ val byWord: Boolean, /** Where the reciter is now, on the clock of [timeline]. */ val place: () -> Long)

@Composable
internal fun rememberRecited(viewModel: NoorMainViewModel): Recited {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val clock by viewModel.playClock.collectAsState()
    val reciter by viewModel.selectedReciter.collectAsState()
    // The last ayah stays on screen when the recitation ends.
    var last by remember { mutableStateOf(NowPlaying(settings.lastSurah, settings.lastAyah)) }
    LaunchedEffect(nowPlaying) { nowPlaying?.let { last = it } }
    val shown = nowPlaying ?: last
    val surah by produceState<SurahOnScreen?>(null, shown.surah, reciter.id) {
        value = null
        value = withContext(Dispatchers.Default) { surahOnScreen(context, shown.surah, reciter.qdcId) }
    }
    val current = surah?.takeIf { it.timeline.surah == shown.surah }
    val timed = current != null && current.exact && clock?.continuous == true && clock?.durationMs == current.timings.durationMs
    // The player reports its place a few times a second; in between, time simply goes on.
    val heard = remember(clock, isPlaying) { System.nanoTime() }

    fun heardPlace(): Long {
        val s = current ?: return 0
        val c: PlayClock? = clock
        val v = s.timings.verse(shown.ayah) ?: return s.timeline.startMs
        if (nowPlaying == null || c == null) return v.fromMs
        val since = if (isPlaying) ((System.nanoTime() - heard) / 1_000_000 * settings.playbackSpeed).toLong().coerceIn(0, 900) else 0L
        if (timed) return c.positionMs + since
        val part = if (c.durationMs > 0 && !c.continuous) (c.positionMs + since) / c.durationMs.toFloat() else 0f
        return v.fromMs + ((v.toMs - v.fromMs - 1) * part.coerceIn(0f, 1f)).toLong()
    }
    // While nothing is recited the words rest in full light instead of halfway through a fade.
    fun place(): Long = heardPlace().let { if (isPlaying && nowPlaying != null) it else current?.timeline?.settled(it) ?: it }
    return Recited(shown, current?.timeline, timed && reciter.timesWords, ::place)
}

private suspend fun surahOnScreen(context: android.content.Context, surah: Int, qdcId: Int?): SurahOnScreen? {
    val texts = Quran.ayahsOfSurah(context, surah).map { it.text }
    val real = qdcId?.let { RecitationTimings.get(context, it, surah) }
    if (real != null) AyahTimeline.build(real, 1, texts)?.let { return SurahOnScreen(it, true, real) }
    // No word times for this reciter: each ayah gets a stretch as long as its text.
    var at = 0L
    val shares = SurahTimings(0, surah, "", 0, texts.mapIndexed { i, t ->
        val from = at
        at += 1_000L + t.length * 60L
        VerseTiming(i + 1, from, at, LongArray(0))
    })
    return AyahTimeline.build(shares, 1, texts)?.let { SurahOnScreen(it, false, shares) }
}

@Composable
internal fun RoundButton(icon: ImageVector, label: String, size: Dp, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(modifier.size(size).clip(CircleShape).background(Color.White.copy(alpha = 0.16f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(size * 0.5f))
    }
}
