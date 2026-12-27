package com.example.ui.screens

import android.content.Context
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RenderEffect
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.zIndex
import kotlin.math.PI
import kotlin.math.asin

/** The shape of a sheet while it is turned; lengths in pixels, [tilt] in radians. See curl.agsl. */
internal data class SheetShape(val fold: Float, val radius: Float, val tilt: Float)

/** How a sheet of paper lifts, rolls over and lands. */
internal object PageCurl {
    private fun smooth(a: Float, b: Float, v: Float): Float {
        val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    /**
     * @param turned 0 = lying flat, 1 = turned over.
     * @param grab where the finger holds the sheet, 0 = top edge, 1 = bottom edge.
     * @param twoPages the sheet lands on the facing page; otherwise it leaves the screen.
     */
    fun shape(turned: Float, leaf: Float, height: Float, grab: Float, twoPages: Boolean): SheetShape {
        val t = turned.coerceIn(0f, 1f)
        val lift = smooth(0f, 0.15f, t) * smooth(0f, 0.15f, 1f - t)
        val radius = 0.11f * minOf(leaf, height) * lift
        // The held edge stays under the finger: over two pages it travels twice the width of a sheet.
        val travel = if (twoPages) t else 0.5f * t + 0.5f * t * t * t
        val fold = leaf * (1f - travel) - PI.toFloat() * radius / 2f
        // The corner nearest the finger leads, but the binding never comes loose.
        val wanted = 0.38f * lift * (1f - 0.5f * t) * ((grab - 0.5f) * 3.4f).coerceIn(-1f, 1f)
        val most = asin((0.8f * fold / height).coerceIn(0f, 1f))
        return SheetShape(fold, radius, wanted.coerceIn(-most, most))
    }
}

/** The pages of the mushaf (0‥603), shown one at a time or as an open book of two. */
@Stable
internal class BookState(val pager: PagerState, val twoPages: Boolean) {
    /** Where the finger holds the sheet, 0 = top, 1 = bottom. */
    var grab by mutableFloatStateOf(RESTING_GRAB)

    private val perScreen = if (twoPages) 2 else 1

    /** The first (right-hand) page on screen. */
    val currentPage: Int get() = pager.currentPage * perScreen
    val settledPage: Int get() = pager.settledPage * perScreen

    fun shows(page: Int): Boolean = page / perScreen == pager.currentPage

    suspend fun scrollToPage(page: Int) = pager.scrollToPage(page / perScreen)

    /** Turns to [page] without a finger, lifting the sheet by its lower corner. */
    suspend fun animateScrollToPage(page: Int) {
        val target = (page / perScreen).coerceIn(0, pager.pageCount - 1)
        if (target == pager.currentPage && pager.currentPageOffsetFraction == 0f) return
        grab = RESTING_GRAB
        pager.animateScrollToPage(target, animationSpec = tween(700, easing = FastOutSlowInEasing))
    }

    /** One sheet forward (1) or back (-1). */
    suspend fun turn(by: Int) {
        val target = pager.currentPage + by
        if (target in 0 until pager.pageCount) animateScrollToPage(target * perScreen)
    }

    /** 0 = resting; (0,1] = this earlier sheet is being turned away; [-1,0) = it lies underneath. */
    fun turned(index: Int): Float = (pager.currentPage - index) + pager.currentPageOffsetFraction

    companion object {
        const val RESTING_GRAB = 0.8f
    }
}

/** Remembers how high the finger holds the sheet, without taking the touch from anyone. */
internal fun Modifier.holdsSheet(book: BookState): Modifier = pointerInput(book) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val start = down.position.y / size.height
        var following = false
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
            if (!change.pressed) break
            // A tap must not move a sheet that is still landing from the previous turn.
            if (!following && kotlin.math.abs(change.position.x - down.position.x) > viewConfiguration.touchSlop) {
                following = true
                book.grab = start.coerceIn(0f, 1f)
            } else if (following) {
                val now = (change.position.y / size.height).coerceIn(0f, 1f)
                book.grab += (now - book.grab) * 0.25f
            }
        }
    }
}

/** Bends a drawn sheet with curl.agsl. Null where the phone cannot (before Android 13). */
internal class SheetBender private constructor(private val shader: Any) {
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun effect(shape: SheetShape, width: Float, height: Float, leaf: Float, grab: Float, twoPages: Boolean, paper: Color): RenderEffect {
        val s = shader as RuntimeShader
        s.setFloatUniform("uSize", width, height)
        s.setFloatUniform("uSpine", leaf)
        s.setFloatUniform("uLeaf", leaf)
        s.setFloatUniform("uFold", shape.fold)
        s.setFloatUniform("uRadius", shape.radius)
        s.setFloatUniform("uTilt", shape.tilt)
        s.setFloatUniform("uGrab", grab * height)
        s.setFloatUniform("uTwoPages", if (twoPages) 1f else 0f)
        s.setFloatUniform("uPaper", paper.red, paper.green, paper.blue, 1f)
        return android.graphics.RenderEffect.createRuntimeShaderEffect(s, "content").asComposeRenderEffect()
    }

    companion object {
        fun create(context: Context): SheetBender? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
            return try {
                val source = context.assets.open("mushaf/curl.agsl").bufferedReader().use { it.readText() }
                SheetBender(RuntimeShader(source)).also { Log.i("Mushaf", "The sheets of the mushaf bend") }
            } catch (e: Throwable) {
                Log.w("Mushaf", "The sheets of the mushaf stay flat", e)
                null
            }
        }
    }
}

private const val STILL = 0.001f

/** One page at a time: the sheet rolls off towards the binding on its right. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun Modifier.rollingSheet(book: BookState, index: Int, onTop: Boolean, bender: SheetBender, paper: Color): Modifier = this
    .zIndex(if (onTop) 1f else 0f)
    .graphicsLayer {
        val o = book.turned(index)
        // Cancel the pager's slide so the sheets stay stacked in place.
        translationX = -o * size.width
        alpha = if (o >= 0.999f || o <= -0.999f) 0f else 1f
        renderEffect = if (o > STILL && o < 0.999f && size.width > 0f) {
            val shape = PageCurl.shape(o, size.width, size.height, book.grab, twoPages = false)
            bender.effect(shape, size.width, size.height, size.width, book.grab, twoPages = false, paper = paper)
        } else null
    }

/** The drawn pages of the open book, so that a sheet can carry the next page on its back. */
internal class DrawnPages {
    val layers = mutableStateMapOf<Int, GraphicsLayer>()
}

/**
 * Two facing pages of an open mushaf. Sheet [index] holds page 2·index on the right and the next
 * one on the left; while it is turned the left one rolls over and lands on the right, showing the
 * following page on its back like a printed copy.
 */
@Composable
internal fun OpenBook(
    book: BookState,
    index: Int,
    drawn: DrawnPages,
    bender: SheetBender?,
    paper: Color,
    page: @Composable (Int) -> Unit
) {
    val onTop by remember(book, index) { derivedStateOf { book.turned(index) >= -STILL } }
    val rolling = rememberGraphicsLayer()
    fun turning(): Boolean = bender != null && book.turned(index) > STILL && book.turned(index) < 0.999f

    Row(
        Modifier
            .fillMaxSize()
            .zIndex(if (onTop) 1f else 0f)
            .graphicsLayer {
                if (bender != null) {
                    val o = book.turned(index)
                    translationX = -o * size.width
                    alpha = if (o >= 0.999f || o <= -0.999f) 0f else 1f
                }
            }
            .drawWithContent {
                drawContent()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && bender != null && turning()) {
                    val face = drawn.layers[index * 2 + 1]
                    val back = drawn.layers[index * 2 + 2]
                    val leaf = size.width / 2f
                    rolling.record {
                        if (face != null) drawLayer(face)
                        if (back != null) {
                            drawContext.canvas.save()
                            drawContext.canvas.translate(leaf, 0f)
                            drawLayer(back)
                            drawContext.canvas.restore()
                        }
                    }
                    val shape = PageCurl.shape(book.turned(index), leaf, size.height, book.grab, twoPages = true)
                    rolling.renderEffect = bender.effect(shape, size.width, size.height, leaf, book.grab, twoPages = true, paper = paper)
                    drawLayer(rolling)
                }
            }
    ) {
        // The app reads right to left, so the first page of the row is the right-hand one.
        for (half in 0..1) {
            val number = index * 2 + half
            val layer = rememberGraphicsLayer()
            DisposableEffect(layer, number) {
                drawn.layers[number] = layer
                onDispose { if (drawn.layers[number] === layer) drawn.layers.remove(number) }
            }
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        // While it rolls, the left-hand page is drawn by the book above.
                        if (half == 0 || !turning()) drawLayer(layer)
                    }
                    // Keeps the page's own drawing, so a turning sheet never lays out its text again.
                    .graphicsLayer { }
            ) { page(number) }
        }
    }
}
