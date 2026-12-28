package com.example.ui.studio

import android.app.ActivityManager
import android.content.Context
import android.opengl.GLSurfaceView
import android.os.SystemClock
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.stories.Look
import com.example.stories.StoryFilm
import com.example.stories.StoryRenderer
import com.example.studio.AyahTimeline
import com.example.studio.Caption

/** The place that goes with the ayah of [surah] being recited, with its words over it. */
@Composable
internal fun StoryView(surah: Int, timeline: AyahTimeline?, caption: Caption, highlight: Boolean, modifier: Modifier = Modifier, clock: (elapsedMs: Long) -> Long) =
    FilmView(timeline, caption, highlight, modifier, { ms ->
        val (ayah, word) = timeline?.wordAt(ms) ?: (1 to 1)
        if (timeline == null) null else StoryFilm.at(surah, ayah, word)
    }, clock = clock)

/**
 * A film with words over it. [lookAt] is asked on every frame for what to show at that moment of the
 * recording. A phone that cannot draw it gets the studio's painted scenes instead.
 */
@Composable
internal fun FilmView(
    timeline: AyahTimeline?, caption: Caption, highlight: Boolean, modifier: Modifier = Modifier,
    lookAt: (placeMs: Long) -> Look?, over: ((canvas: android.graphics.Canvas, width: Int, height: Int, placeMs: Long) -> Unit)? = null, clock: (elapsedMs: Long) -> Long
) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val capable = remember { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion >= 0x30000 }
    var drawn by remember { mutableStateOf(capable) }
    var instead by remember { mutableStateOf(com.example.studio.Scene.NIGHT) }
    val renderer = remember { StoryRenderer(context.applicationContext) }
    var surface by remember { mutableStateOf<GLSurfaceView?>(null) }
    Box(modifier.clipToBounds().background(Color.Black)) {
        if (drawn) AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { c ->
                GLSurfaceView(c).apply {
                    setEGLContextClientVersion(3)
                    setEGLConfigChooser(8, 8, 8, 0, 0, 0)
                    preserveEGLContextOnPause = true
                    var limit = renderer.size
                    fun narrow() {
                        val short = minOf(width, height)
                        if (short > limit) holder.setFixedSize(width * limit / short, height * limit / short) else if (short > 0) holder.setSizeFromLayout()
                    }
                    addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob -> if (r - l != or - ol || b - t != ob - ot) narrow() }
                    renderer.onReady = { ok -> post { if (!ok) drawn = false } }
                    renderer.onSize = { s -> post { limit = s; narrow() } }
                    setRenderer(renderer)
                    // Drawn when the words are: thirty times a second.
                    renderMode = GLSurfaceView.RENDERMODE_WHEN_DIRTY
                    surface = this
                }
            }
        )
        SceneView(if (drawn) null else instead, null, timeline, caption, highlight, Modifier.fillMaxSize(), onFrame = { ms ->
            lookAt(ms)?.let { look -> renderer.look = look; if (!drawn) instead = look.world.instead }
            if (drawn && SystemClock.uptimeMillis() >= renderer.due) surface?.requestRender()
        }, over, clock)
    }
    DisposableEffect(surface, lifecycle) {
        val s = surface
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) s?.onResume() else if (e == Lifecycle.Event.ON_PAUSE) s?.onPause() }
        if (s != null) lifecycle.addObserver(watch)
        onDispose { lifecycle.removeObserver(watch) }
    }
}
