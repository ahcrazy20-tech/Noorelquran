package com.example.ui.deep

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.delay
import java.util.Calendar
import kotlin.math.sin

/** The part of the day the app's light follows. */
enum class DayPhase(val arabicName: String, val tint: Color, val glow: Color) {
    FAJR("الفجر", Color(0xFF8E7CC3), Color(0xFFF2A7C3)),
    MORNING("الضحى", Color(0xFFF6D365), Color(0xFFFFF1C1)),
    NOON("الظهيرة", Color(0xFF9AD0EC), Color(0xFFFFFFFF)),
    ASR("العصر", Color(0xFFF4A259), Color(0xFFFFD08A)),
    MAGHRIB("المغرب", Color(0xFFE76F51), Color(0xFFF4A261)),
    NIGHT("الليل", Color(0xFF1D3557), Color(0xFF7FA7D9));

    companion object {
        fun at(hour: Int, minute: Int = 0): DayPhase {
            val t = hour * 60 + minute
            return when {
                t < 4 * 60 + 15 -> NIGHT
                t < 6 * 60 + 15 -> FAJR
                t < 11 * 60 + 30 -> MORNING
                t < 15 * 60 -> NOON
                t < 17 * 60 + 30 -> ASR
                t < 19 * 60 -> MAGHRIB
                else -> NIGHT
            }
        }

        fun now(): DayPhase {
            val c = Calendar.getInstance()
            return at(c.get(Calendar.HOUR_OF_DAY), c.get(Calendar.MINUTE))
        }
    }
}

/**
 * A soft sky over the top of the screen that follows the time of day: violet-rose at dawn, warm
 * gold in the morning, amber at asr, orange at sunset and deep blue with a few twinkling stars at
 * night. Drawn over the content at low alpha and never takes touches.
 */
@Composable
fun AmbientSky(enabled: Boolean, isDark: Boolean, modifier: Modifier = Modifier) {
    if (!enabled) return
    var minuteTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(60_000); minuteTick++ } }
    val phase = remember(minuteTick) { DayPhase.now() }
    val stars = phase == DayPhase.NIGHT || phase == DayPhase.FAJR
    // This lies over every page: a real animation here would keep the phone drawing all day.
    // The stars change four times a second, only at night and only while someone looks.
    var t by remember { mutableFloatStateOf(0f) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    val calm = LocalContext.current.let { c -> remember(minuteTick) { 
        c.getSystemService(android.os.PowerManager::class.java)?.isPowerSaveMode == true ||
            android.provider.Settings.Global.getFloat(c.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
    } }
    LaunchedEffect(stars, calm, lifecycle) {
        if (stars && !calm) lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.RESUMED) {
            while (true) { delay(250); t = (t + 0.25f / 6f) % 1f }
        }
    }
    val strength = if (isDark) 0.16f else 0.10f
    Canvas(modifier.fillMaxSize()) {
        val h = size.height * 0.38f
        drawRect(
            brush = Brush.verticalGradient(
                0f to phase.tint.copy(alpha = strength),
                0.55f to phase.glow.copy(alpha = strength * 0.45f),
                1f to Color.Transparent,
                startY = 0f, endY = h
            ),
            size = androidx.compose.ui.geometry.Size(size.width, h)
        )
        if (stars) {
            // A handful of fixed stars that breathe slowly.
            for (i in 0 until 18) {
                val sx = ((i * 73 + 17) % 100) / 100f * size.width
                val sy = ((i * 37 + 11) % 100) / 100f * h * 0.8f
                val a = (0.25f + 0.35f * (0.5f + 0.5f * sin((t * 6.283f) + i))).coerceIn(0f, 0.6f)
                drawCircle(Color.White.copy(alpha = a * (if (phase == DayPhase.FAJR) 0.5f else 1f)), radius = if (i % 5 == 0) 2.2f else 1.3f, center = Offset(sx, sy))
            }
        }
    }
}

/**
 * How screens change: pages opened from the menu slide in from the reading side with a slight
 * zoom; switching tabs fades through. Springs keep it lively without feeling slow.
 */
fun noorScreenTransition(scope: AnimatedContentTransitionScope<String>, overlays: Set<String>): ContentTransform = with(scope) {
    val openingOverlay = targetState in overlays && initialState !in overlays
    val closingOverlay = initialState in overlays && targetState !in overlays
    when {
        openingOverlay -> (slideInHorizontally(spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)) { full -> -full / 5 } +
            fadeIn(tween(220)) + scaleIn(tween(260, easing = FastOutSlowInEasing), initialScale = 0.97f)) togetherWith
            (fadeOut(tween(140)) + scaleOut(tween(220), targetScale = 0.985f))
        closingOverlay -> (fadeIn(tween(220, delayMillis = 60)) + scaleIn(tween(260), initialScale = 1.015f)) togetherWith
            (slideOutHorizontallyCompat() + fadeOut(tween(160)))
        else -> (fadeIn(tween(240, delayMillis = 80)) + scaleIn(tween(300, delayMillis = 80, easing = FastOutSlowInEasing), initialScale = 0.98f)) togetherWith
            fadeOut(tween(90))
    }
}

private fun slideOutHorizontallyCompat() = androidx.compose.animation.slideOutHorizontally(tween(220)) { full -> -full / 6 }
