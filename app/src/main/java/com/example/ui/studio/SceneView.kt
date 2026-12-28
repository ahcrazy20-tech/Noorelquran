package com.example.ui.studio

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import com.example.studio.AyahPainter
import com.example.studio.AyahTimeline
import com.example.studio.Caption
import com.example.studio.Scene
import com.example.studio.SceneRenderer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/**
 * A living scene with the ayat over it. [clock] gives the moment of the recording to show, from the
 * milliseconds since the view appeared.
 */
@Composable
internal fun SceneView(
    /** Null: nothing is drawn behind the words. */ scene: Scene?, photo: Bitmap?, timeline: AyahTimeline?, caption: Caption, highlight: Boolean,
    modifier: Modifier = Modifier, onFrame: ((placeMs: Long) -> Unit)? = null,
    /** Draws something of its own over the scene. */ over: ((canvas: android.graphics.Canvas, width: Int, height: Int, placeMs: Long) -> Unit)? = null, clock: (elapsedMs: Long) -> Long
) {
    val context = LocalContext.current
    BoxWithConstraints(modifier.clipToBounds()) {
        val w = constraints.maxWidth.coerceAtLeast(2)
        val h = constraints.maxHeight.coerceAtLeast(2)
        val renderer by produceState<SceneRenderer?>(null, scene, photo, w, h) {
            value = if (scene == null) null else withContext(Dispatchers.Default) { SceneRenderer(scene, w, h, photo) }
        }
        val painter = remember(w, h, highlight, scene == null) { AyahPainter(context, w, h, highlight, shade = scene == null) }
        val told by rememberUpdatedState(onFrame)
        val place by rememberUpdatedState(clock)
        var elapsed by remember { mutableLongStateOf(0L) }
        LaunchedEffect(Unit) {
            val start = withFrameMillis { it }
            while (true) {
                withFrameMillis { elapsed = it - start }
                told?.invoke(place(elapsed))
                // Thirty pictures a second are plenty for clouds and stars, and kinder to the battery.
                delay(16)
            }
        }
        Canvas(Modifier.fillMaxSize()) {
            val t = elapsed
            drawIntoCanvas { c ->
                renderer?.draw(c.nativeCanvas, t)
                if (timeline != null) painter.draw(c.nativeCanvas, timeline, clock(t), caption)
                over?.invoke(c.nativeCanvas, w, h, clock(t))
            }
        }
    }
}
