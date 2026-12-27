package com.example.ui.haram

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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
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
import com.example.deep.Haptics
import com.example.haram.HaramEvent
import com.example.haram.HaramHour
import com.example.haram.HaramLight
import com.example.haram.HaramRenderer
import com.example.haram.HaramStage
import com.example.haram.HaramView
import com.example.haram.HaramWalk
import com.example.mosque.HeadPose
import com.example.mosque.HeadTracker
import com.example.ui.deep.ar
import com.example.ui.mosque.Chip
import com.example.ui.mosque.Chips
import com.example.ui.mosque.GOLD
import com.example.ui.studio.RoundButton
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.umrah.Umrah
import com.example.umrah.UmrahWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.sin

/** What is due now: something to do, and words to say with where they are narrated. */
private class Due(val note: String, val words: UmrahWords? = null)

private val haramStep = Umrah.steps.first { it.key == "haram" }
private val tawafStep = Umrah.steps.first { it.key == Umrah.TAWAF }
private val maqamStep = Umrah.steps.first { it.key == "maqam" }
private val saiStep = Umrah.steps.first { it.key == Umrah.SAI }

private enum class Pace(val arabicName: String, val metres: Float) { WALK("مشي عادي", 1.4f), QUICK("أسرع", 3f), FAST("سريع جداً", 6.5f) }

private fun titleOf(s: HaramStage) = when (s) {
    HaramStage.ARRIVE -> "دخول المسجد الحرام"
    HaramStage.TAWAF -> "الطواف"
    HaramStage.MAQAM -> "ركعتين عند المقام"
    HaramStage.SAFA -> "على الصفا"
    HaramStage.SAI -> "السعي"
    HaramStage.DONE -> "عند المروة"
}

private fun dueAt(s: HaramStage) = when (s) {
    HaramStage.ARRIVE -> Due("ادخل برجلك اليمين وقول دعاء الدخول، وبعدها امشي على الخط الأخضر لحد ما تحاذي الحجر الأسود.", haramStep.words[0])
    HaramStage.TAWAF -> Due("خلّي الكعبة على شمالك، وطوف من برّه الحِجر.", tawafStep.words[0])
    HaramStage.MAQAM -> Due("خلّصت السبع أشواط. غطّي كتفك وصلّي ركعتين: «الكافرون» في الأولى و«الإخلاص» في التانية. وبعدها اشرب من زمزم.", maqamStep.words[0])
    HaramStage.SAFA -> Due("استقبل القبلة، والكعبة من هنا ناحية الشمال وانت وشّك للمروة. ارفع إيديك، وكبّر، وقول الذكر ٣ مرات وادعُ بينهم.", saiStep.words[1])
    HaramStage.SAI -> Due("امشي للمروة. من الصفا للمروة شوط، والرجوع شوط تاني.", saiStep.words[0])
    HaramStage.DONE -> Due("خلّصت السعي. فاضل الحلق أو التقصير، وبكده تتحلل من الإحرام وتكون العمرة تمّت.")
}

/** Practising the umrah on foot: around the Kaaba and between the hills, with what to do and to say at its place. */
@Composable
fun HaramScreen(viewModel: NoorMainViewModel, onUmrah: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val isPlaying by viewModel.isPlaying.collectAsState()
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val prefs = remember { context.getSharedPreferences("noor_haram", Context.MODE_PRIVATE) }
    fun saved(): HaramWalk = HaramWalk(runCatching { HaramStage.valueOf(prefs.getString("stage", "")!!) }.getOrDefault(HaramStage.ARRIVE), prefs.getInt("laps", 0))

    var walker by remember { mutableStateOf(saved()) }
    // What the screen shows of the walker; it moves many times a second, these change now and then.
    var stage by remember { mutableStateOf(walker.stage) }
    var laps by remember { mutableIntStateOf(walker.counted) }
    var part by remember { mutableFloatStateOf(0f) }
    var walking by remember { mutableStateOf(false) }
    var due by remember { mutableStateOf(dueAt(walker.stage)) }
    var pace by rememberSaveable { mutableStateOf(runCatching { Pace.valueOf(prefs.getString("pace", "")!!) }.getOrDefault(Pace.WALK)) }
    var hour by rememberSaveable { mutableStateOf(HaramHour.NOW) }
    var crowd by rememberSaveable { mutableStateOf(prefs.getBoolean("crowd", true)) }
    var options by remember { mutableStateOf(false) }
    val capable = remember { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x30000 }
    var ready by remember { mutableStateOf(if (capable) null else false) }
    val renderer = remember { HaramRenderer(context.applicationContext) }
    BackHandler { if (options) options = false else onClose() }

    LaunchedEffect(pace, crowd) { prefs.edit().putString("pace", pace.name).putBoolean("crowd", crowd).apply(); renderer.crowd = crowd }
    LaunchedEffect(hour) { renderer.light = withContext(Dispatchers.Default) { HaramLight.at(HaramLight.time(hour, System.currentTimeMillis())) } }
    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val bars = (context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { view.keepScreenOn = false; bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // Turning the head: with the phone, and with the finger.
    val turned = remember { FloatArray(2) }
    val dragged = remember { FloatArray(2) }
    var tracker by remember { mutableStateOf<HeadTracker?>(null) }
    DisposableEffect(lifecycle) {
        val head = HeadTracker(context, HaramLight.MAKKAH, false) { yaw, pitch -> turned[0] += HeadPose.wrap(yaw - turned[0]); turned[1] = pitch }
        tracker = head
        val watch = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) head.start() else if (e == Lifecycle.Event.ON_PAUSE) { head.stop(); walking = false }
        }
        lifecycle.addObserver(watch)
        onDispose { lifecycle.removeObserver(watch); head.stop(); tracker = null }
    }
    fun recentre() { dragged.fill(0f); turned.fill(0f); tracker?.recentre(); renderer.zoom = 0.85f }

    fun keep() { prefs.edit().putString("stage", walker.stage.name).putInt("laps", walker.laps).apply() }
    fun show() { stage = walker.stage; laps = walker.counted; keep() }
    fun restart() { walker = HaramWalk(); due = dueAt(walker.stage); walking = false; recentre(); show() }
    fun next() { walker.next(); due = dueAt(walker.stage); walking = false; recentre(); show() }

    fun happened(e: HaramEvent) {
        Log.i("Haram", "On the way: $e, stage ${walker.stage}, laps ${walker.counted}")
        when (e) {
            HaramEvent.STONE -> {
                due = Due(
                    if (walker.laps == 0) "حاذيت الحجر الأسود. شاور عليه وكبّر، وابدأ الشوط الأول والكعبة على شمالك. أول ٣ أشواط الرجل يسرّع خطوته لو مفيش زحمة."
                    else "خلّصت ${ar(walker.laps)} من ${ar(HaramWalk.LAPS)}. شاور على الحجر وكبّر، وادعُ بأي حاجة نفسك فيها.",
                    tawafStep.words[0]
                )
                Haptics.play(context, Haptics.Kind.FOUND)
            }
            HaramEvent.CORNER -> due = Due("انت بين الركن اليماني والحجر الأسود.", tawafStep.words[1])
            HaramEvent.LAP -> {}
            HaramEvent.TAWAF_DONE -> { due = dueAt(HaramStage.MAQAM); walking = false; recentre(); Haptics.play(context, Haptics.Kind.MILESTONE) }
            HaramEvent.GREEN -> { due = Due("بين العلمين الأخضرين: الرجل يجري لو قادر، والمرأة تمشي عادي."); Haptics.play(context, Haptics.Kind.TICK) }
            HaramEvent.HILL -> {
                due = Due("وصلت ${if (walker.counted % 2 == 1) "المروة" else "الصفا"}، وخلّصت ${ar(walker.counted)} من ${ar(HaramWalk.LAPS)}. استقبل القبلة وقول الذكر وادعُ، وبعدها كمّل.", saiStep.words[1])
                walking = false
                Haptics.play(context, Haptics.Kind.FOUND)
            }
            HaramEvent.SAI_DONE -> { due = dueAt(HaramStage.DONE); walking = false; Haptics.play(context, Haptics.Kind.MILESTONE) }
        }
        show()
    }

    LaunchedEffect(walker, ready) {
        if (ready == false) return@LaunchedEffect
        var last = 0L
        var gone = 0f
        var facing = Float.NaN
        while (true) withFrameNanos { now ->
            val dt = if (last == 0L) 0f else ((now - last) / 1e9f).coerceAtMost(0.5f)
            last = now
            if (walking && ready == true) {
                val m = pace.metres * dt
                gone += m
                walker.walk(m).forEach(::happened)
                if (abs(walker.part - part) > 0.004f) part = walker.part
            }
            val s = walker.stand()
            // While going around, the eyes rest a little towards the House.
            val want = s.yaw + when (walker.stage) { HaramStage.TAWAF -> 0.55f; else -> 0f }
            val place = when { walker.inMasaa -> 2; walker.stage == HaramStage.MAQAM -> 1; else -> 0 }
            val jump = renderer.view?.place != place
            facing = if (facing.isNaN() || jump) want else facing + HeadPose.wrap(want - facing) * (dt * 2.2f).coerceAtMost(1f)
            val up = (if (walker.inMasaa) 0.02f else 0.10f) + turned[1] + dragged[1]
            renderer.view = HaramView(s.x, HaramRenderer.EYE + 0.022f * abs(sin(gone * 2.2f)), s.z, facing - turned[0] + dragged[0], up.coerceIn(-1.45f, 1.5f), place, walker.inMasaa)
        }
    }

    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("haram")
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { recentre() }) { options = false } }
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    renderer.zoom = (renderer.zoom / zoom).coerceIn(0.32f, 1.25f)
                    val k = 2 * renderer.zoom / size.height
                    dragged[0] += pan.x * k
                    dragged[1] = (dragged[1] + pan.y * k).coerceIn(-1.6f, 1.6f)
                }
            }
    ) {
        if (capable && ready != false) Place(renderer, lifecycle) { ready = it }
        if (ready == null) CircularProgressIndicator(Modifier.align(Alignment.Center), color = GOLD)
        if (ready == false) Text(
            "الموبايل ده مايقدرش يرسم الحرم. رفيق العمرة شغال عادي بالخطوات والأدعية والعدّاد.",
            color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(40.dp).testTag("haram_unavailable")
        )

        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.6f), Color.Transparent))).statusBarsPadding().padding(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundButton(Icons.Default.Close, "إغلاق", 46.dp, Modifier.testTag("haram_close"), onClose)
                Column(Modifier.weight(1f).padding(horizontal = 14.dp)) {
                    Text(titleOf(stage), color = GOLD, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp)
                    if (stage == HaramStage.TAWAF || stage == HaramStage.SAI) Text(
                        if (laps >= HaramWalk.LAPS) "خلّصت السبع أشواط" else "الشوط ${ar(laps + 1)} من ${ar(HaramWalk.LAPS)}" +
                            if (stage == HaramStage.TAWAF) "" else if (laps % 2 == 0) "، للمروة" else "، للصفا",
                        color = Color.White, style = MaterialTheme.typography.titleMedium, modifier = Modifier.testTag("haram_lap")
                    )
                }
                RoundButton(Icons.Default.Settings, "الاختيارات", 46.dp, Modifier.testTag("haram_options")) { options = !options }
            }
            if (stage == HaramStage.TAWAF || stage == HaramStage.SAI) Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                repeat(HaramWalk.LAPS) { i ->
                    Box(Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = 0.25f))) {
                        Box(Modifier.fillMaxWidth(if (i < laps) 1f else if (i == laps) part.coerceIn(0f, 1f) else 0f).height(5.dp).background(GOLD))
                    }
                }
            }
        }

        Column(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                .navigationBarsPadding().padding(top = 36.dp, bottom = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            AnimatedVisibility(!options) {
                Column(
                    Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = 0.46f))
                        .padding(14.dp).testTag("haram_due").semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    due.words?.let { w ->
                        Text(w.text, color = GOLD, fontFamily = AmiriFontFamily, fontSize = if (w.text.length > 90) 18.sp else 23.sp, lineHeight = if (w.text.length > 90) 32.sp else 40.sp, textAlign = TextAlign.Center)
                        Text(w.source, color = Color.White.copy(alpha = 0.65f), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center)
                    }
                    Text(due.note, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                }
            }
            AnimatedVisibility(options) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Chips { Pace.entries.forEach { p -> Chip(p.arabicName, p == pace, "haram_pace_${p.name}") { pace = p } } }
                    Chips { HaramHour.entries.forEach { h -> Chip(h.arabicName, h == hour, "haram_hour_${h.name}") { hour = h } } }
                    Chips {
                        Chip(if (crowd) "👥 زحمة" else "👥 هادي", crowd, "haram_crowd") { crowd = !crowd }
                        Chip(if (isPlaying) "🔊 التلاوة شغالة" else "🔈 شغّل تلاوة", isPlaying, "haram_sound") {
                            if (nowPlaying == null) viewModel.playFrom(settings.lastSurah, settings.lastAyah) else viewModel.togglePause()
                        }
                        Chip("↺ من الأول", false, "haram_restart") { options = false; restart() }
                    }
                    Text(
                        "المكان نموذج تقريبي للتدريب، والمسعى هنا أقصر من الحقيقي. لف الموبايل حواليك أو اسحب بصباعك، ودوستين يرجّعوا نظرك لقدام.",
                        color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp)
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                when (stage) {
                    HaramStage.MAQAM -> Action("صلّيت، يلا على الصفا", true, "haram_next", Modifier.weight(1f)) { next() }
                    HaramStage.SAFA -> Action("ابدأ السعي", true, "haram_next", Modifier.weight(1f)) { next(); walking = true }
                    HaramStage.DONE -> {
                        Action("رفيق العمرة", true, "haram_umrah", Modifier.weight(1f), onUmrah)
                        Action("من الأول", false, "haram_again", Modifier.weight(1f)) { restart() }
                    }
                    else -> {
                        Action(if (walking) "أقف" else "امشي", !walking, "haram_walk", Modifier.weight(2f)) { walking = !walking }
                        Action("تخطّي", false, "haram_skip", Modifier.weight(1f)) { next() }
                    }
                }
            }
        }
    }
}

@Composable
private fun Action(text: String, filled: Boolean, tag: String, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(50)).background(if (filled) GOLD else Color.White.copy(alpha = 0.2f)).clickable(onClick = onClick).testTag(tag).padding(vertical = 14.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (filled) Color(0xFF1B1406) else Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun Place(renderer: HaramRenderer, lifecycle: Lifecycle, onReady: (Boolean) -> Unit) {
    val told by rememberUpdatedState(onReady)
    var surface by remember { mutableStateOf<GLSurfaceView?>(null) }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { c ->
            GLSurfaceView(c).apply {
                setEGLContextClientVersion(3)
                setEGLConfigChooser(8, 8, 8, 0, 16, 0)
                preserveEGLContextOnPause = true
                var limit = HaramRenderer.FULL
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
