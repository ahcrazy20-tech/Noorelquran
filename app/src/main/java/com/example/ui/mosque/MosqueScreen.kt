package com.example.ui.mosque

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as Ink
import android.graphics.PorterDuff
import android.opengl.GLSurfaceView
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.domain.Prayer
import com.example.mosque.HeadPose
import com.example.mosque.HeadTracker
import com.example.mosque.MosqueLight
import com.example.mosque.MosqueRenderer
import com.example.mosque.MosqueScene
import com.example.mosque.MosqueSound
import com.example.mosque.MosqueSpot
import com.example.sky.SkyMath
import com.example.sky.SkyPlace
import com.example.studio.AyahPainter
import com.example.studio.Caption
import com.example.ui.daily.surahName
import com.example.ui.studio.RoundButton
import com.example.ui.studio.rememberRecited
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/** The hours the mosque can be visited in; null is now. */
private enum class Hour(val arabicName: String, val prayer: Prayer?, val shiftMinutes: Int) {
    NOW("دلوقتي", null, 0),
    DAWN("الفجر", Prayer.SUNRISE, -25),
    MORNING("الضحى", Prayer.SUNRISE, 95),
    NOON("الظهر", Prayer.DHUHR, 30),
    AFTERNOON("العصر", Prayer.ASR, 20),
    SUNSET("قبل المغرب", Prayer.MAGHRIB, -35),
    NIGHT("الليل", Prayer.ISHA, 60)
}

private const val TEXT_WIDE = 1080
private const val TEXT_TOP = 168
private const val TEXT_TALL = 736

/** Sitting in a mosque and listening: look around by turning the phone, the ayah hangs in the light of the mihrab. */
@Composable
fun MosqueScreen(viewModel: NoorMainViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val settings by viewModel.settings.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val reciter by viewModel.selectedReciter.collectAsState()
    val prefs = remember { context.getSharedPreferences("noor_mosque", Context.MODE_PRIVATE) }
    var spot by rememberSaveable { mutableStateOf(runCatching { MosqueSpot.valueOf(prefs.getString("spot", "")!!) }.getOrDefault(MosqueSpot.FIRST_ROW)) }
    var hour by rememberSaveable { mutableStateOf(Hour.NOW) }
    var echo by rememberSaveable { mutableStateOf(prefs.getBoolean("echo", true)) }
    var trueQibla by rememberSaveable { mutableStateOf(prefs.getBoolean("qibla", false)) }
    var controls by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }
    // null: still being built, false: this phone cannot draw it.
    val capable = remember { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x30000 }
    var ready by remember { mutableStateOf(if (capable) null else false) }
    BackHandler(onBack = onClose)

    LaunchedEffect(controls, touches, isPlaying, ready) { if (controls && isPlaying && ready == true) { delay(6_000); controls = false } }
    LaunchedEffect(Unit) { if (nowPlaying == null) viewModel.playFrom(settings.lastSurah, settings.lastAyah) }
    LaunchedEffect(spot, echo, trueQibla) {
        prefs.edit().putString("spot", spot.name).putBoolean("echo", echo).putBoolean("qibla", trueQibla).apply()
        MosqueSound.outdoors = spot.outdoors
        MosqueSound.echo = echo
    }
    DisposableEffect(Unit) {
        MosqueSound.open = true
        view.keepScreenOn = true
        val bars = (context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose {
            MosqueSound.open = false
            MosqueSound.side = 0f
            view.keepScreenOn = false
            bars?.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    val renderer = remember { MosqueRenderer(context.applicationContext) }
    val place = remember(settings) { SkyPlace.of(settings) }

    // Turning the head: the phone's own movement, and what the finger adds to it.
    var tracker by remember { mutableStateOf<HeadTracker?>(null) }
    val turned = remember { FloatArray(2) }
    val dragged = remember { FloatArray(2) }
    fun face() {
        renderer.yaw = turned[0] + dragged[0]
        renderer.pitch = (spot.rest + turned[1] + dragged[1]).coerceIn(-1.45f, 1.5f)
        MosqueSound.side = HeadPose.wrap(-renderer.yaw)
    }
    fun recentre() { dragged.fill(0f); tracker?.recentre(); if (!trueQibla) turned.fill(0f); renderer.zoom = 0.85f; face() }
    DisposableEffect(trueQibla, place, lifecycle) {
        turned.fill(0f); dragged.fill(0f)
        val head = HeadTracker(context, place, trueQibla) { yaw, pitch ->
            // The heading jumps from +180 to -180 degrees: keep turning the same way instead.
            turned[0] += HeadPose.wrap(yaw - turned[0]); turned[1] = pitch
            face()
        }
        tracker = head
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) head.start() else if (e == Lifecycle.Event.ON_PAUSE) head.stop() }
        lifecycle.addObserver(watch)
        onDispose { lifecycle.removeObserver(watch); head.stop(); tracker = null }
    }

    LaunchedEffect(spot) { face() }
    LaunchedEffect(spot, hour, place) {
        renderer.show(withContext(Dispatchers.Default) {
            val now = System.currentTimeMillis()
            val at = hour.prayer?.let { SkyPlace.times(settings, now).epochMillis(it) + hour.shiftMinutes * SkyMath.MINUTE } ?: now
            MosqueScene(spot, MosqueLight.at(at, place))
        })
    }

    // The ayah is painted off the screen, only when it changes, and handed to the renderer.
    val recited = rememberRecited(viewModel)
    // The whole object: two references to one local function are equal, so the state would keep the first one,
    // which knows nothing of the clock, and the words would stand still.
    val latest by rememberUpdatedState(recited)
    LaunchedEffect(recited.timeline, recited.byWord) {
        val timeline = recited.timeline ?: return@LaunchedEffect
        if (!capable) return@LaunchedEffect
        withContext(Dispatchers.Default) {
            val painter = AyahPainter(context, TEXT_WIDE, TEXT_WIDE, recited.byWord)
            var painted = -1
            var slide = -1
            while (isActive) {
                val ms = latest.place()
                val look = painter.look(timeline, ms)
                if (look != painted) {
                    painted = look
                    val b = renderer.spare.poll() ?: Bitmap.createBitmap(TEXT_WIDE, TEXT_TALL, Bitmap.Config.ARGB_8888)
                    val c = Canvas(b)
                    c.drawColor(Ink.TRANSPARENT, PorterDuff.Mode.CLEAR)
                    c.translate(0f, -TEXT_TOP.toFloat())
                    painter.draw(c, timeline, ms, Caption())
                    renderer.write(b)
                    val now = timeline.indexAt(ms)
                    if (now != slide) { slide = now; Log.i("Mosque", "The words: slide $now, ayah ${timeline.slides[now].ayah}") }
                }
                delay(30)
            }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("mosque")
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { recentre() }) { controls = !controls } }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    renderer.zoom = (renderer.zoom / zoom).coerceIn(0.32f, 1.25f)
                    val k = 2 * renderer.zoom / size.height
                    dragged[0] -= pan.x * k
                    dragged[1] = (dragged[1] + pan.y * k).coerceIn(-1.6f, 1.6f)
                    face()
                }
            }
    ) {
        if (capable && ready != false) Hall(renderer, lifecycle) { ready = it ?: false }

        if (ready == null) Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator(color = GOLD)
            Text("بننوّر القناديل…", color = Color.White, modifier = Modifier.padding(top = 14.dp))
        }
        if (ready == false) Text(
            "الموبايل ده مايقدرش يرسم المسجد. التلاوة شغالة بصدى المسجد عادي.",
            color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(40.dp).testTag("mosque_unavailable")
        )

        AnimatedVisibility(controls, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent)))
                        .statusBarsPadding().padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundButton(Icons.Default.Close, "إغلاق", 46.dp, Modifier.testTag("mosque_close"), onClose)
                    Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                        Text("سورة ${surahName(recited.shown.surah)}", color = GOLD, style = MaterialTheme.typography.titleLarge)
                        Text(reciter.nameArabic, color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                        .navigationBarsPadding().padding(top = 40.dp, bottom = 14.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        RoundButton(Icons.Default.SkipPrevious, "الآية السابقة", 52.dp) { touches++; viewModel.skipAyah(-1) }
                        RoundButton(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (isPlaying) "إيقاف مؤقت" else "تشغيل", 66.dp) {
                            touches++
                            if (nowPlaying == null) viewModel.playFrom(recited.shown.surah, recited.shown.ayah) else viewModel.togglePause()
                        }
                        RoundButton(Icons.Default.SkipNext, "الآية التالية", 52.dp) { touches++; viewModel.skipAyah(1) }
                    }
                    Chips {
                        MosqueSpot.entries.forEach { s -> Chip("${s.glyph} ${s.arabicName}", s == spot, "mosque_${s.name}") { touches++; spot = s; recentre() } }
                    }
                    Chips {
                        Hour.entries.forEach { h -> Chip(h.arabicName, h == hour, "mosque_hour_${h.name}") { touches++; hour = h } }
                    }
                    Chips {
                        Chip(if (echo) "🔊 صدى المسجد شغال" else "🔇 من غير صدى", echo, "mosque_echo") { touches++; echo = !echo }
                        Chip("🧭 المحراب ناحية القبلة", trueQibla, "mosque_qibla") { touches++; trueQibla = !trueQibla }
                    }
                    Text(
                        if (trueQibla) "لف لحد ما تشوف المحراب، دي القبلة. ابعد عن المعادن عشان البوصلة تظبط."
                        else "لف الموبايل حواليك، أو اسحب بصباعك. دوستين يرجّعوك للمحراب.",
                        color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                }
            }
        }
    }
}

internal val GOLD = Color(0xFFEBC766)

@Composable
private fun Hall(renderer: MosqueRenderer, lifecycle: Lifecycle, onReady: (Boolean?) -> Unit) {
    val told by rememberUpdatedState(onReady)
    var surface by remember { mutableStateOf<GLSurfaceView?>(null) }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            GLSurfaceView(c).apply {
                setEGLContextClientVersion(3)
                setEGLConfigChooser(8, 8, 8, 0, 0, 0)
                preserveEGLContextOnPause = true
                fun narrow(limit: Int) {
                    val short = minOf(width, height)
                    if (short > limit) holder.setFixedSize(width * limit / short, height * limit / short)
                }
                var limit = 1080
                addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) narrow(limit) }
                renderer.onReady = { ok -> post { told(ok) } }
                renderer.onSlow = { post { limit = 540; narrow(limit) } }
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                surface = this
            }
        }
    )
    DisposableEffect(surface, lifecycle) {
        val s = surface
        val pacer = s?.let { com.example.ui.components.FramePacer(it) }
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) { s?.onResume(); pacer?.start() } else if (e == Lifecycle.Event.ON_PAUSE) { pacer?.stop(); s?.onPause() } }
        if (s != null) lifecycle.addObserver(watch)
        onDispose { pacer?.stop(); lifecycle.removeObserver(watch) }
    }
}

@Composable
internal fun Chips(content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) { content() }
}

@Composable
internal fun Chip(text: String, on: Boolean, tag: String, onClick: () -> Unit) {
    Text(
        text, color = if (on) Color(0xFF1B1406) else Color.White, style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) GOLD else Color.White.copy(alpha = 0.16f))
            .clickable(role = Role.Button, onClick = onClick).semantics { stateDescription = if (on) "مختار" else "" }
            .padding(horizontal = 14.dp, vertical = 9.dp).testTag(tag)
    )
}
