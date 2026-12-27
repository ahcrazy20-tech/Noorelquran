package com.example.ui.seerah

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.util.Log
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.seerah.Land
import com.example.seerah.LandHeights
import com.example.seerah.Seerah
import com.example.seerah.SeerahCamera
import com.example.seerah.SeerahRenderer
import com.example.seerah.SeerahStop
import com.example.seerah.SeerahView
import com.example.ui.daily.surahName
import com.example.ui.deep.ar
import com.example.ui.mosque.Chip
import com.example.ui.mosque.GOLD
import com.example.ui.studio.RoundButton
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.sin

/** Between two stops of the same land, or two places in the mosque; a head turns the short way round. */
internal fun between(a: SeerahCamera, b: SeerahCamera, t: Float): SeerahCamera {
    val s = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
    fun mix(x: Float, y: Float) = x + (y - x) * s
    val turn = Math.floorMod((b.head - a.head + 180f).toInt(), 360) - 180f
    return SeerahCamera(mix(a.at, b.at), mix(a.far, b.far), mix(a.x, b.x), mix(a.z, b.z), if (s >= 1f) b.head else a.head + turn * s, mix(a.pitch, b.pitch))
}

/** The eye for [c]: on a land it looks at the road from afar and stays above the ground. */
internal fun stand(land: Land?, heights: LandHeights?, c: SeerahCamera, turn: Float, tilt: Float): SeerahView? {
    if (land == null) return SeerahView(null, c.x, 1.65f, c.z, c.head + turn, (c.pitch + tilt).coerceIn(-80f, 85f), 1f)
    val h = heights ?: return null
    val (lat, lon) = Seerah.road(c.at)
    val x = land.x(lon); val z = land.z(lat)
    val head = c.head + turn; val pitch = (c.pitch + tilt).coerceIn(-80f, 25f)
    val look = SeerahRenderer.look(head, pitch)
    val ex = x - look[6] * c.far; val ez = z - look[8] * c.far
    val ey = h.ground(x, z) - look[7] * c.far
    return SeerahView(land, ex, maxOf(ey, h.ground(ex, ez) + c.far * 0.06f), ez, head, pitch, c.at)
}

/** The journey: from Makkah to Madinah over the real shape of the land, then through the Prophet's Mosque as it was built. Places only; nobody is shown. */
@Composable
fun SeerahScreen(viewModel: NoorMainViewModel, onMushaf: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val prefs = remember { context.getSharedPreferences("noor_seerah", Context.MODE_PRIVATE) }
    val stops = Seerah.stops
    var index by rememberSaveable { mutableIntStateOf(prefs.getInt("stop", 0).coerceIn(0, stops.lastIndex)) }
    val stop = stops[index]
    var reading by rememberSaveable { mutableStateOf(true) }
    var about by remember { mutableStateOf(false) }
    val capable = remember { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x30000 }
    var ready by remember { mutableStateOf(if (capable) null else false) }
    val renderer = remember { SeerahRenderer(context.applicationContext) }
    BackHandler { if (about) about = false else onClose() }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val bars = (context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { view.keepScreenOn = false; bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    if (capable) LaunchedEffect(Unit) {
        // The land that is needed first, first.
        (listOfNotNull(stop.land) + Land.entries).distinct().forEach { l ->
            val h = withContext(Dispatchers.Default) { runCatching { LandHeights.read(context, l).also { it.relief } }.getOrNull() }
            if (h != null) renderer.lands += (l to h) else { Log.w("Seerah", "The heights of ${l.file} cannot be read"); ready = false }
        }
    }
    LaunchedEffect(index) { prefs.edit().putInt("stop", index).apply() }

    val dragged = remember { FloatArray(2) }
    // Where the eye was when the next stop was asked for.
    val from = remember { arrayOf<Pair<SeerahStop, SeerahCamera>?>(null) }
    if (capable) LaunchedEffect(index) {
        val old = from[0]
        val jump = old == null || old.first.land != stop.land
        val seconds = if (jump) 0f else if (stop.land == Land.ROAD) 7f else 4.5f
        val turn = dragged[0]; val tilt = dragged[1]
        var start = 0L
        while (true) withFrameNanos { now ->
            if (start == 0L) start = now
            val t = (now - start) / 1e9f
            val c = if (jump || t >= seconds) stop.camera else between(old!!.second, stop.camera, t / seconds)
            // The view that the finger turned comes back while one travels.
            if (jump) { if (t < 0.05f) dragged.fill(0f) } else if (t < 1f) { dragged[0] = turn * (1 - t); dragged[1] = tilt * (1 - t) }
            from[0] = stop to c
            val sway = if (stop.land == null) 1.5f * sin(t * 0.25f) else 6f * sin(t * 0.12f)
            stand(stop.land, stop.land?.let { renderer.lands[it] }, c, dragged[0] + sway, dragged[1])?.let { renderer.view = it }
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("seerah")
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { dragged.fill(0f); renderer.zoom = 0.85f }) { if (about) about = false else reading = !reading } }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    renderer.zoom = (renderer.zoom / zoom).coerceIn(0.25f, 1.25f)
                    val k = 2 * renderer.zoom / size.height * 57.3f
                    dragged[0] -= pan.x * k
                    dragged[1] = (dragged[1] + pan.y * k).coerceIn(-70f, 70f)
                }
            }
    ) {
        if (capable && ready != false) Place(renderer, lifecycle) { ready = it }
        if (ready == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = GOLD)
        if (ready == false) Text(
            "الموبايل ده مايقدرش يرسم الرحلة، بس تقدر تقراها محطة محطة.",
            color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(start = 40.dp, end = 40.dp, bottom = 160.dp).testTag("seerah_unavailable")
        )

        Column(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))).statusBarsPadding().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Default.Close, "إغلاق", 46.dp, Modifier.testTag("seerah_close"), onClose)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(stop.title, color = GOLD, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 25.sp, modifier = Modifier.testTag("seerah_title"))
                    Text(
                        (if (stop.land != null) "طريق الهجرة" else "المسجد النبوي") + " • ${ar(index + 1)} من ${ar(stops.size)}",
                        color = Color.White, style = MaterialTheme.typography.bodyMedium
                    )
                }
                RoundButton(Icons.Default.Info, "عن الرحلة ومصادرها", 46.dp, Modifier.testTag("seerah_about")) { about = !about }
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                stops.forEachIndexed { i, _ -> Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(if (i <= index) GOLD else Color.White.copy(alpha = 0.25f))) }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                .navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 36.dp, bottom = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(about) { Card("seerah_sources") { About() } }
            AnimatedVisibility(reading && !about) {
                Card("seerah_words") {
                    Text(stop.note, color = Color.White, textAlign = TextAlign.Center)
                    stop.ayah?.let { (s, a) -> Ayah(viewModel, s, a, onMushaf) }
                    val words = remember { Seerah.hadith(context) }
                    stop.hadith.mapNotNull(words::get).forEach { h ->
                        val long = h.text.length > 170
                        Text(
                            h.text, color = GOLD, fontFamily = AmiriFontFamily, fontSize = if (long) 18.sp else 22.sp, lineHeight = if (long) 33.sp else 40.sp,
                            textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp)
                        )
                        Text("صحيح البخاري ${ar(h.number)}", color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (index > 0) Action("اللي قبلها", false, "seerah_back", Modifier.weight(1f)) { index--; reading = true }
                if (index < stops.lastIndex) Action(if (stops[index + 1].land == null && stop.land != null) "ادخل المسجد" else "كمّل الطريق", true, "seerah_next", Modifier.weight(2f)) { index++; reading = true }
                else Action("من الأول", true, "seerah_again", Modifier.weight(2f)) { index = 0; reading = true }
            }
        }
    }
}

@Composable
private fun Card(tag: String, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.52f)).heightIn(max = 300.dp)
            .verticalScroll(rememberScrollState()).padding(14.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally
    ) { content() }
}

@Composable
private fun Ayah(viewModel: NoorMainViewModel, surah: Int, ayah: Int, onMushaf: () -> Unit) {
    val context = LocalContext.current
    val text = remember(surah, ayah) { com.example.mushaf.Quran.ayahsOfSurah(context, surah).first { it.number == ayah }.text }
    Text("﴿$text﴾", color = Color.White, fontFamily = AmiriFontFamily, fontSize = 20.sp, lineHeight = 38.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
    Chip("سورة ${surahName(surah)} • آية ${ar(ayah)} • افتحها", false, "seerah_ayah") { viewModel.openAyah(surah, ayah); onMushaf() }
}

@Composable
private fun About() {
    listOf(
        "الكلام كله من القرآن وصحيح البخاري بنصّه، ورقم كل حديث تحته. أي قصة مشهورة ملهاش سند عندنا سيبناها.",
        "الجبال والساحل من قياسات حقيقية للارتفاعات، ومكبّرة شوية عشان تبان. الألوان والنخل من الرسم.",
        "خط الطريق تقريبي، لأن الحديث بيقول طريق الساحل ومبيحددش كل محطة. وشكل المسجد من وصف الحديث، والمقاسات وأماكن التفاصيل جواه تقريبية.",
        "مفيش أي شخص مرسوم أو متمثّل. ولسه محتاجة مراجعة من شيخ.",
        "Terrain: Mapzen / AWS Terrain Tiles (SRTM, courtesy of the U.S. Geological Survey; ETOPO1, NOAA)."
    ).forEach { Text(it, color = Color.White, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(vertical = 4.dp)) }
}

@Composable
private fun Action(text: String, filled: Boolean, tag: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (filled) GOLD else Color.White.copy(alpha = 0.2f)).clickable(onClick = onClick).testTag(tag).padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (filled) Color(0xFF1B1406) else Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun Place(renderer: SeerahRenderer, lifecycle: Lifecycle, onReady: (Boolean) -> Unit) {
    val told by rememberUpdatedState(onReady)
    var surface by remember { mutableStateOf<GLSurfaceView?>(null) }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            GLSurfaceView(c).apply {
                setEGLContextClientVersion(3)
                setEGLConfigChooser(8, 8, 8, 0, 24, 0)
                preserveEGLContextOnPause = true
                var limit = SeerahRenderer.FULL
                fun narrow() {
                    val short = minOf(width, height)
                    if (short > limit) holder.setFixedSize(width * limit / short, height * limit / short)
                }
                addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) narrow() }
                renderer.onReady = { ok -> post { told(ok) } }
                renderer.onSize = { s -> post { limit = s; narrow() } }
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
