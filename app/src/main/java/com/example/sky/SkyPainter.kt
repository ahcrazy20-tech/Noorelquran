package com.example.sky

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.RadialGradient
import android.graphics.Shader
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Paints the real sky of a place: the sun and the moon where they are, the colour of the hour, the
 * stars when it is dark enough, and a mosque on the skyline. The page, the wallpaper and the
 * screen saver all use it.
 *
 * The view faces the equator (south from Egypt and Arabia): what is east is on the left there.
 */
class SkyPainter(private val w: Int, private val h: Int, private val southern: Boolean = false, private val horizonAt: Float = 0.80f) {
    private val fw = w.toFloat()
    private val fh = h.toFloat()
    private val u = min(w, h) / 1080f
    private val horizon = fh * horizonAt
    private val top = fh * 0.13f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { isDither = true }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val path = Path()

    private class Star(val x: Float, val y: Float, val r: Float, val phase: Float)

    private val stars = Random(1448).let { rnd -> List(190) { Star(rnd.nextFloat(), rnd.nextFloat(), 0.8f + 2.4f * rnd.nextFloat() * rnd.nextFloat(), rnd.nextFloat()) } }

    private val skyline: Bitmap = Bitmap.createBitmap(max(1, w), max(1, (620 * u).toInt()), Bitmap.Config.ARGB_8888).also { b -> mosque(Canvas(b), b.height.toFloat() - 60 * u) }
    private val tint = Paint(Paint.FILTER_BITMAP_FLAG)

    /** Where a body is drawn: the half of the sky in front of the viewer, seen flat. */
    fun place(b: SkyBody): Pair<Float, Float> {
        val across = Math.toRadians(b.azimuth - if (southern) 0.0 else 180.0)
        val alt = Math.toRadians(b.altitude)
        return (fw * (0.5 + 0.44 * cos(alt) * sin(across))).toFloat() to (horizon - (horizon - top) * sin(alt)).toFloat()
    }

    fun draw(c: Canvas, s: SkyNow, seconds: Float = 0f) {
        val colors = colorsAt(s.sun.altitude)
        fill.shader = LinearGradient(0f, 0f, 0f, horizon, colors, floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, fw, fh, fill)
        fill.shader = null

        val dark = ((-4 - s.sun.altitude) / 9).coerceIn(0.0, 1.0).toFloat()
        // A bright moon hides the faint stars.
        val moonUp = if (s.moon.altitude > 0) s.moonLight.toFloat() else 0f
        if (dark > 0f) stars.forEach { d ->
            val k = 0.62f + 0.38f * sin(seconds * 1.3f + d.phase * 40f)
            val a = 230 * dark * k * (1f - 0.55f * moonUp * (1f - d.r / 3.2f))
            fill.color = Color.argb(a.toInt().coerceIn(0, 255), 236, 241, 255)
            c.drawCircle(d.x * fw, d.y * horizon * 0.97f, d.r * u, fill)
        }

        sun(c, s)
        if (s.moon.altitude > -3) moon(c, s, dark)

        // The ground, the haze over it, and the skyline.
        val ground = mix(colors[2], 0xFF05080F.toInt(), if (s.sun.altitude > 0) 0.62f else 0.84f)
        fill.color = ground
        c.drawRect(0f, horizon, fw, fh, fill)
        tint.colorFilter = PorterDuffColorFilter(ground, PorterDuff.Mode.SRC_IN)
        c.drawBitmap(skyline, 0f, horizon - skyline.height + 60 * u, tint)
        if (s.sun.altitude < -1) windows(c, ((-1 - s.sun.altitude) / 5).coerceIn(0.0, 1.0).toFloat())
        fill.shader = LinearGradient(0f, horizon, 0f, fh, ground, mix(ground, 0xFF000000.toInt(), 0.55f), Shader.TileMode.CLAMP)
        c.drawRect(0f, horizon, fw, fh, fill)
        fill.shader = null
    }

    private fun sun(c: Canvas, s: SkyNow) {
        val a = s.sun.altitude
        if (a < -16) return
        val (x, y) = place(s.sun)
        // Close to the horizon the light is wide and warm; high up it is small and white.
        val low = (1 - abs(a) / 18).coerceIn(0.0, 1.0).toFloat()
        val glowColor = mix(0xFFFFF6D8.toInt(), 0xFFFF9A4D.toInt(), low)
        val strength = if (a < 0) (1 + a / 16).coerceIn(0.0, 1.0).toFloat() else 1f
        glow(c, x, min(y, horizon), (330 + 420 * low) * u, glowColor, (190 * strength).toInt())
        if (a > -1.2) {
            fill.color = mix(0xFFFFFDF2.toInt(), 0xFFFFC36B.toInt(), low)
            c.drawCircle(x, y, (44 + 12 * low) * u, fill)
        }
    }

    private fun moon(c: Canvas, s: SkyNow, dark: Float) {
        val (x, y) = place(s.moon)
        val r = 46 * u
        val seen = 0.35f + 0.65f * dark
        glow(c, x, y, r * 5.2f, 0xFFF4EBC8.toInt(), (120 * dark * s.moonLight).toInt())
        moonFace(c, x, y, r, s, seen)
    }

    /** The moon's face with its lit part turned to the sun, as it really hangs in the sky. */
    fun moonFace(c: Canvas, x: Float, y: Float, r: Float, s: SkyNow, seen: Float = 1f) {
        fill.color = Color.argb((58 * seen).toInt(), 190, 200, 225)
        c.drawCircle(x, y, r, fill)
        c.save()
        c.rotate(SkyMath.litSide(s).toFloat() - 90f, x, y)
        path.reset()
        path.moveTo(x, y - r)
        path.arcTo(x - r, y - r, x + r, y + r, -90f, 180f, false)
        // The edge of the light is half an ellipse: bulging to the dark side after the first quarter.
        val k = (1 - 2 * s.moonLight).toFloat()
        val rx = max(0.01f, abs(k) * r)
        path.arcTo(x - rx, y - r, x + rx, y + r, 90f, if (k > 0) -180f else 180f, false)
        path.close()
        fill.color = Color.argb((255 * seen).toInt(), 252, 244, 214)
        c.drawPath(path, fill)
        c.save()
        c.clipPath(path)
        fill.color = Color.argb((26 * seen).toInt(), 110, 100, 80)
        c.drawCircle(x + r * 0.32f, y - r * 0.3f, r * 0.27f, fill)
        c.drawCircle(x - r * 0.25f, y - r * 0.12f, r * 0.34f, fill)
        c.drawCircle(x + r * 0.2f, y + r * 0.42f, r * 0.2f, fill)
        c.restore()
        c.restore()
        path.reset()
    }

    /** The way of the sun over the day, as a thin line with a dot at each of [marks]. */
    fun sunPath(c: Canvas, points: List<SkyBody>, marks: List<SkyBody>) {
        line.color = 0x66FFFFFF
        line.strokeWidth = 2.6f * u
        path.reset()
        var pen = false
        points.forEach { p ->
            if (p.altitude < -1) { pen = false; return@forEach }
            val (x, y) = place(p)
            if (pen) path.lineTo(x, y) else path.moveTo(x, y)
            pen = true
        }
        c.drawPath(path, line)
        path.reset()
        marks.filter { it.altitude > -1.5 }.forEach { m ->
            val (x, y) = place(m)
            fill.color = 0xCCFFFFFF.toInt()
            c.drawCircle(x, y, 8 * u, fill)
        }
    }

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Int) {
        if (alpha <= 0) return
        fun a(k: Int) = (color and 0xFFFFFF) or (k.coerceIn(0, 255) shl 24)
        fill.shader = RadialGradient(x, y, max(1f, r), intArrayOf(a(alpha), a(alpha / 3), a(0)), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x, y, r, fill)
        fill.shader = null
    }

    private fun windows(c: Canvas, k: Float) {
        for (i in -3..3) {
            val x = fw / 2 + i * 74 * u
            glow(c, x, horizon - 44 * u, 44 * u, 0xFFFFC46B.toInt(), (80 * k).toInt())
            fill.color = Color.argb((255 * k).toInt(), 255, 207, 125)
            arch(x, horizon - 14 * u, 10 * u, 50 * u)
            c.drawPath(path, fill)
        }
        path.reset()
    }

    private fun arch(x: Float, base: Float, half: Float, tall: Float) {
        path.reset()
        path.moveTo(x - half, base)
        path.lineTo(x - half, base - tall * 0.6f)
        path.quadTo(x - half * 0.9f, base - tall * 0.84f, x, base - tall)
        path.quadTo(x + half * 0.9f, base - tall * 0.84f, x + half, base - tall * 0.6f)
        path.lineTo(x + half, base)
        path.close()
    }

    /** Drawn once in plain black; its colour follows the hour. */
    private fun mosque(c: Canvas, base: Float) {
        val cx = fw / 2
        fill.color = Color.BLACK
        // Low houses to both sides.
        val rnd = Random(37)
        var x = -20 * u
        while (x < fw) {
            val width = (60 + 90 * rnd.nextFloat()) * u
            c.drawRect(x, base - (26 + 70 * rnd.nextFloat()) * u, x + width, base + 60 * u, fill)
            x += width
        }
        fun dome(px: Float, y: Float, r: Float) {
            path.reset()
            path.moveTo(px - r, y)
            path.cubicTo(px - r * 1.18f, y - r * 0.75f, px - r * 0.42f, y - r * 1.12f, px, y - r * 1.6f)
            path.cubicTo(px + r * 0.42f, y - r * 1.12f, px + r * 1.18f, y - r * 0.75f, px + r, y)
            path.close()
            c.drawPath(path, fill)
            c.drawRect(px - 2.5f * u, y - r * 1.6f - 30 * u, px + 2.5f * u, y - r * 1.55f, fill)
            c.drawCircle(px, y - r * 1.6f - 34 * u, 6 * u, fill)
        }
        fun minaret(px: Float, up: Float) {
            c.drawRect(px - 16 * u, up + 90 * u, px + 16 * u, base, fill)
            c.drawRect(px - 26 * u, up + 150 * u, px + 26 * u, up + 163 * u, fill)
            c.drawRect(px - 24 * u, up + 84 * u, px + 24 * u, up + 96 * u, fill)
            c.drawRect(px - 11 * u, up + 40 * u, px + 11 * u, up + 90 * u, fill)
            path.reset(); path.moveTo(px - 13 * u, up + 42 * u); path.lineTo(px, up - 14 * u); path.lineTo(px + 13 * u, up + 42 * u); path.close()
            c.drawPath(path, fill)
        }
        c.drawRect(cx - 300 * u, base - 110 * u, cx + 300 * u, base + 60 * u, fill)
        c.drawRect(cx - 150 * u, base - 158 * u, cx + 150 * u, base, fill)
        dome(cx, base - 156 * u, 112 * u)
        dome(cx - 222 * u, base - 108 * u, 54 * u)
        dome(cx + 222 * u, base - 108 * u, 54 * u)
        minaret(cx - 346 * u, base - 440 * u)
        minaret(cx + 346 * u, base - 440 * u)
        path.reset()
    }

    companion object {
        /** Sun height → colour of the top, the middle and the foot of the sky. */
        private val HOURS = listOf(
            -18.0 to intArrayOf(0xFF02040C.toInt(), 0xFF071330.toInt(), 0xFF12264A.toInt()),
            -12.0 to intArrayOf(0xFF050A1E.toInt(), 0xFF122450.toInt(), 0xFF33446F.toInt()),
            -7.0 to intArrayOf(0xFF0D1A42.toInt(), 0xFF3A4180.toInt(), 0xFFB0657A.toInt()),
            -2.0 to intArrayOf(0xFF20336B.toInt(), 0xFF7A5C93.toInt(), 0xFFF08A5B.toInt()),
            2.0 to intArrayOf(0xFF33559A.toInt(), 0xFFA5839F.toInt(), 0xFFFFB56B.toInt()),
            10.0 to intArrayOf(0xFF2F6DB5.toInt(), 0xFF7DAFD8.toInt(), 0xFFFFDDA6.toInt()),
            28.0 to intArrayOf(0xFF1F6BC0.toInt(), 0xFF5CA4DE.toInt(), 0xFFCBE6F5.toInt()),
            60.0 to intArrayOf(0xFF1765BE.toInt(), 0xFF4C9BDD.toInt(), 0xFFBFE1F6.toInt())
        )

        fun colorsAt(sunAltitude: Double): IntArray {
            if (sunAltitude <= HOURS.first().first) return HOURS.first().second
            if (sunAltitude >= HOURS.last().first) return HOURS.last().second
            val i = HOURS.indexOfLast { it.first <= sunAltitude }
            val (a, from) = HOURS[i]
            val (b, to) = HOURS[i + 1]
            val k = ((sunAltitude - a) / (b - a)).toFloat()
            return IntArray(3) { mix(from[it], to[it], k) }
        }

        fun mix(a: Int, b: Int, k: Float): Int {
            fun ch(shift: Int) = (((a ushr shift) and 255) + (((b ushr shift) and 255) - ((a ushr shift) and 255)) * k).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
    }
}
