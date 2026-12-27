package com.example.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Over the sea the moon stands beside the ayah, not behind it. */
private const val MOON_X = 0.82f

/** The living backgrounds of the video studio and the cinematic listening page. */
enum class Scene(val arabicName: String, val glyph: String) {
    NIGHT("سماء الليل", "🌙"),
    DAWN("الفجر", "🌅"),
    SEA("بحر ساكن", "🌊"),
    DESERT("غروب الصحراء", "🏜️"),
    RAIN("مطر", "🌧️"),
    ORNAMENT("زخرفة", "✨"),
    PHOTO("صورة من عندك", "🖼️"),
    /** The places of the prophets' stories; only for ayat that tell them. Drawn by StoryPainter, not here. */
    STORY("مشهد القصة", "🎞️")
}

/**
 * Draws one background at any moment in time. The same code runs on screen and in the exported
 * video, so what is previewed is what is saved. Everything that doesn't move is drawn once.
 */
class SceneRenderer(val scene: Scene, private val w: Int, private val h: Int, private val photo: Bitmap? = null) {

    /** One design pixel of a 1080-wide portrait (or 1080-high landscape) frame. */
    private val u = min(w, h) / 1080f
    private val fw = w.toFloat()
    private val fh = h.toFloat()
    private val rnd = Random(scene.ordinal * 31 + 7)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val blit = Paint(Paint.FILTER_BITMAP_FLAG)
    private val path = Path()

    private class Dot(val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float)

    private fun dots(n: Int, maxY: Float = 1f, rMin: Float, rMax: Float) = List(n) {
        Dot(rnd.nextFloat(), rnd.nextFloat() * maxY, rMin + (rMax - rMin) * rnd.nextFloat() * rnd.nextFloat(), 0.4f + rnd.nextFloat(), rnd.nextFloat())
    }

    private val moving: List<Dot> = when (scene) {
        Scene.NIGHT -> dots(80, 0.72f, 1.4f, 4.2f)
        Scene.SEA -> dots(50, 0.42f, 1.2f, 3f)
        Scene.DESERT -> dots(46, 1f, 1.5f, 4.5f)
        Scene.RAIN -> dots(150, 1f, 0.5f, 1.6f)
        Scene.ORNAMENT -> dots(70, 1f, 1.5f, 5f)
        else -> dots(30, 1f, 1.5f, 4f)
    }

    private val clouds: List<Bitmap> = if (scene == Scene.DAWN) List(3) { cloud() } else emptyList()

    /** The still part of the scene. */
    private val still: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { paintStill(Canvas(it)) }

    fun draw(c: Canvas, ms: Long) {
        val t = ms / 1000f
        if (scene == Scene.PHOTO && photo != null) drawPhoto(c, t) else c.drawBitmap(still, 0f, 0f, null)
        when (scene) {
            Scene.NIGHT -> { twinkle(c, t); shootingStar(c, t) }
            Scene.DAWN -> dawn(c, t)
            Scene.SEA -> { twinkle(c, t); sea(c, t) }
            Scene.DESERT -> dust(c, t, 0xFFFFE3B0.toInt(), drift = 0.012f, rise = 0.004f)
            Scene.RAIN -> rain(c, t)
            Scene.ORNAMENT -> { ornament(c, t); dust(c, t, 0xFFE9C46A.toInt(), drift = 0.002f, rise = 0.018f) }
            Scene.PHOTO, Scene.STORY -> dust(c, t, 0xFFFFFFFF.toInt(), drift = 0.004f, rise = 0.008f)
        }
        // Quiets the picture behind the words.
        fill.shader = null
        fill.color = Color.argb(if (scene == Scene.PHOTO) 105 else if (scene == Scene.DAWN || scene == Scene.DESERT) 62 else 22, 0, 0, 0)
        c.drawRect(0f, 0f, fw, fh, fill)
    }

    // ------------------------------------------------------------------ still parts

    private fun sky(c: Canvas, colors: IntArray, stops: FloatArray?, to: Float = fh) {
        fill.shader = LinearGradient(0f, 0f, 0f, to, colors, stops, Shader.TileMode.CLAMP)
        fill.isDither = true
        c.drawRect(0f, 0f, fw, fh, fill)
        fill.shader = null
    }

    private fun glow(c: Canvas, x: Float, y: Float, r: Float, color: Int, alpha: Int) {
        fill.shader = RadialGradient(
            x, y, max(1f, r),
            intArrayOf(withAlpha(color, alpha), withAlpha(color, alpha / 3), withAlpha(color, 0)), floatArrayOf(0f, 0.4f, 1f), Shader.TileMode.CLAMP
        )
        c.drawCircle(x, y, r, fill)
        fill.shader = null
    }

    private fun withAlpha(color: Int, a: Int) = (color and 0xFFFFFF) or (a.coerceIn(0, 255) shl 24)

    private fun paintStill(c: Canvas) {
        when (scene) {
            Scene.NIGHT -> {
                sky(c, intArrayOf(0xFF03050F.toInt(), 0xFF081430.toInt(), 0xFF12305A.toInt(), 0xFF2A4F7A.toInt()), floatArrayOf(0f, 0.42f, 0.8f, 1f))
                milkyWay(c)
                moon(c, fw * 0.875f, fh * 0.1f + 20 * u, 58 * u, 0xFF081430.toInt())
                hills(c, fh - 210 * u, 60 * u, 0xFF0B1D38.toInt(), 1)
                mosque(c, fh, 0xFF040A18.toInt())
            }
            Scene.DAWN -> {
                sky(c, intArrayOf(0xFF14204A.toInt(), 0xFF4B3F7D.toInt(), 0xFFB0628A.toInt(), 0xFFF0997A.toInt(), 0xFFFFD79A.toInt()), floatArrayOf(0f, 0.32f, 0.58f, 0.78f, 1f), fh * 0.9f)
                glow(c, fw * 0.5f, fh * 0.83f, 620 * u, 0xFFFFE9B8.toInt(), 210)
            }
            Scene.SEA -> {
                sky(c, intArrayOf(0xFF030B16.toInt(), 0xFF0A2A3F.toInt(), 0xFF1F5B6C.toInt(), 0xFF5E9AA0.toInt()), floatArrayOf(0f, 0.5f, 0.85f, 1f), horizon)
                glow(c, fw * MOON_X, fh * 0.1f + 30 * u, 420 * u, 0xFFD9F1EC.toInt(), 90)
                fill.color = 0xFFF3F7EC.toInt()
                c.drawCircle(fw * MOON_X, fh * 0.1f + 30 * u, 62 * u, fill)
                fill.shader = LinearGradient(0f, horizon, 0f, fh, intArrayOf(0xFF2C6A77.toInt(), 0xFF0A2C3D.toInt(), 0xFF031019.toInt()), null, Shader.TileMode.CLAMP)
                c.drawRect(0f, horizon, fw, fh, fill)
                fill.shader = null
            }
            Scene.DESERT -> {
                sky(c, intArrayOf(0xFF25123A.toInt(), 0xFF6B2B4C.toInt(), 0xFFC4573F.toInt(), 0xFFF2A65A.toInt()), floatArrayOf(0f, 0.36f, 0.72f, 1f), horizon + 60 * u)
                glow(c, fw * 0.34f, horizon - 5 * u, 520 * u, 0xFFFFD08A.toInt(), 170)
                fill.color = 0xFFFFE2AE.toInt()
                c.drawCircle(fw * 0.34f, horizon - 5 * u, 74 * u, fill)
                dune(c, horizon - 10 * u, 60 * u, 0.4f, 0xFF9C4A3A.toInt(), 0xFF6E2F36.toInt())
                dune(c, horizon + 110 * u, 85 * u, 2.1f, 0xFF7A3633.toInt(), 0xFF471C2B.toInt())
                dune(c, horizon + 270 * u, 100 * u, 4.4f, 0xFF4F2130.toInt(), 0xFF1D0C1B.toInt())
            }
            Scene.RAIN -> {
                sky(c, intArrayOf(0xFF070D12.toInt(), 0xFF14242D.toInt(), 0xFF24404A.toInt(), 0xFF101C22.toInt()), floatArrayOf(0f, 0.4f, 0.78f, 1f))
                // City lights out of focus behind the glass.
                repeat(26) {
                    val x = rnd.nextFloat() * fw
                    val y = fh * (0.62f + 0.3f * rnd.nextFloat())
                    val r = (22 + 70 * rnd.nextFloat()) * u
                    fill.color = withAlpha(intArrayOf(0xFFFFC46B.toInt(), 0xFFFFE1A8.toInt(), 0xFF8FD0D9.toInt())[rnd.nextInt(3)], 14 + rnd.nextInt(34))
                    c.drawCircle(x, y, r, fill)
                }
            }
            Scene.ORNAMENT, Scene.PHOTO, Scene.STORY -> {
                sky(c, intArrayOf(0xFF031713.toInt(), 0xFF0A352B.toInt(), 0xFF072720.toInt(), 0xFF020F0C.toInt()), floatArrayOf(0f, 0.45f, 0.7f, 1f))
                glow(c, fw / 2, fh * 0.46f, 700 * u, 0xFF2F8F73.toInt(), 80)
                frame(c)
            }
        }
    }

    private val horizon get() = fh * 0.66f

    private fun milkyWay(c: Canvas) {
        repeat(26) { i ->
            val k = i / 25f
            glow(c, fw * (1.1f - 1.2f * k) + (rnd.nextFloat() - 0.5f) * 160 * u, fh * (0.04f + 0.62f * k), (150 + 150 * rnd.nextFloat()) * u, 0xFF8FA8E8.toInt(), 16)
        }
        repeat(420) {
            val k = rnd.nextFloat()
            val near = rnd.nextBoolean()
            val x = if (near) fw * (1.1f - 1.2f * k) + (rnd.nextFloat() - 0.5f) * 420 * u else rnd.nextFloat() * fw
            val y = if (near) fh * (0.04f + 0.62f * k) + (rnd.nextFloat() - 0.5f) * 220 * u else rnd.nextFloat() * fh * 0.8f
            fill.color = Color.argb(50 + rnd.nextInt(130), 225, 232, 255)
            c.drawCircle(x, y, (0.6f + 1.2f * rnd.nextFloat()) * u, fill)
        }
    }

    private fun moon(c: Canvas, x: Float, y: Float, r: Float, sky: Int) {
        glow(c, x, y, r * 4.6f, 0xFFF6E7B4.toInt(), 105)
        path.reset()
        path.addCircle(x, y, r, Path.Direction.CW)
        val bite = Path().apply { addCircle(x + r * 0.46f, y - r * 0.22f, r * 0.86f, Path.Direction.CW) }
        path.op(bite, Path.Op.DIFFERENCE)
        fill.color = 0xFFFBF0C9.toInt()
        c.drawPath(path, fill)
        path.reset()
    }

    private fun hills(c: Canvas, y: Float, amp: Float, color: Int, seed: Int) {
        path.reset()
        path.moveTo(0f, fh)
        var x = 0f
        while (x <= fw + 20 * u) {
            val k = x / (420 * u) + seed * 1.7f
            path.lineTo(x, y - amp * (sin(k) + 0.5f * sin(k * 2.3f + 1f)))
            x += 14 * u
        }
        path.lineTo(fw, fh); path.close()
        fill.color = color
        c.drawPath(path, fill)
    }

    /** A mosque on the skyline: dome, side domes, two minarets, and warm windows. */
    private fun mosque(c: Canvas, base: Float, color: Int) {
        val cx = fw * 0.5f
        fun dome(x: Float, y: Float, r: Float) {
            path.reset()
            path.moveTo(x - r, y)
            path.cubicTo(x - r * 1.18f, y - r * 0.75f, x - r * 0.42f, y - r * 1.12f, x, y - r * 1.6f)
            path.cubicTo(x + r * 0.42f, y - r * 1.12f, x + r * 1.18f, y - r * 0.75f, x + r, y)
            path.close()
            c.drawPath(path, fill)
            c.drawRect(x - 2.5f * u, y - r * 1.6f - 34 * u, x + 2.5f * u, y - r * 1.55f, fill)
            c.drawCircle(x, y - r * 1.6f - 38 * u, 7 * u, fill)
        }
        fun minaret(x: Float, top: Float) {
            c.drawRect(x - 17 * u, top + 90 * u, x + 17 * u, base, fill)
            c.drawRect(x - 27 * u, top + 150 * u, x + 27 * u, top + 164 * u, fill)
            c.drawRect(x - 25 * u, top + 84 * u, x + 25 * u, top + 96 * u, fill)
            c.drawRect(x - 11 * u, top + 40 * u, x + 11 * u, top + 90 * u, fill)
            path.reset(); path.moveTo(x - 13 * u, top + 42 * u); path.lineTo(x, top - 14 * u); path.lineTo(x + 13 * u, top + 42 * u); path.close()
            c.drawPath(path, fill)
            c.drawCircle(x, top - 20 * u, 6 * u, fill)
        }
        fill.color = color
        c.drawRect(0f, base - 46 * u, fw, base, fill)
        c.drawRect(cx - 300 * u, base - 130 * u, cx + 300 * u, base, fill)
        c.drawRect(cx - 150 * u, base - 178 * u, cx + 150 * u, base, fill)
        dome(cx, base - 176 * u, 118 * u)
        dome(cx - 222 * u, base - 128 * u, 56 * u)
        dome(cx + 222 * u, base - 128 * u, 56 * u)
        minaret(cx - 346 * u, base - 470 * u)
        minaret(cx + 346 * u, base - 470 * u)
        for (i in -3..3) {
            val x = cx + i * 74 * u
            glow(c, x, base - 62 * u, 46 * u, 0xFFFFC46B.toInt(), 70)
            fill.color = 0xFFFFCF7D.toInt()
            path.reset()
            path.moveTo(x - 11 * u, base - 36 * u); path.lineTo(x - 11 * u, base - 72 * u)
            path.quadTo(x - 10 * u, base - 86 * u, x, base - 96 * u); path.quadTo(x + 10 * u, base - 86 * u, x + 11 * u, base - 72 * u)
            path.lineTo(x + 11 * u, base - 36 * u); path.close()
            c.drawPath(path, fill)
        }
        path.reset()
    }

    private fun dune(c: Canvas, y: Float, amp: Float, phase: Float, light: Int, dark: Int) {
        path.reset()
        path.moveTo(0f, fh)
        var x = 0f
        while (x <= fw + 20 * u) {
            val k = x / (360 * u) + phase
            // Sharper on one side, like wind-blown sand.
            path.lineTo(x, y - amp * (1f - abs(sin(k * 0.8f + 0.35f * sin(k)))) - amp * 0.3f * sin(k * 0.5f))
            x += 8 * u
        }
        path.lineTo(fw + 20 * u, fh); path.close()
        fill.shader = LinearGradient(0f, y - amp, 0f, y + 330 * u, light, dark, Shader.TileMode.CLAMP)
        c.drawPath(path, fill)
        fill.shader = null
        path.reset()
    }

    private fun frame(c: Canvas) {
        line.color = withAlpha(0xFFD4AF37.toInt(), 150)
        line.strokeWidth = 3 * u
        c.drawRoundRect(RectF(44 * u, 44 * u, fw - 44 * u, fh - 44 * u), 46 * u, 46 * u, line)
        line.strokeWidth = 1.4f * u
        line.color = withAlpha(0xFFD4AF37.toInt(), 90)
        c.drawRoundRect(RectF(60 * u, 60 * u, fw - 60 * u, fh - 60 * u), 36 * u, 36 * u, line)
    }

    private fun cloud(): Bitmap {
        val cw = max(2, (720 * u).toInt())
        val ch = max(2, (240 * u).toInt())
        val b = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        repeat(18) {
            val k = rnd.nextFloat()
            val r = (60 + 60 * rnd.nextFloat()) * u * (1f - abs(k - 0.5f) * 1.1f)
            c.save()
            c.translate(cw * (0.12f + 0.76f * k), ch * (0.5f + 0.16f * (rnd.nextFloat() - 0.5f)))
            c.scale(1.6f, 0.62f)
            glow(c, 0f, 0f, r, 0xFFFFE8E0.toInt(), 60)
            c.restore()
        }
        return b
    }

    // ------------------------------------------------------------------ moving parts

    private fun twinkle(c: Canvas, t: Float) {
        moving.forEach { d ->
            val k = 0.5f + 0.5f * sin((t * d.speed + d.phase * 9f) * 1.6f)
            fill.color = Color.argb((60 + 190 * k).toInt(), 240, 244, 255)
            val x = d.x * fw
            val y = d.y * fh
            c.drawCircle(x, y, d.r * u, fill)
            if (d.r > 3.2f && scene == Scene.NIGHT) {
                fill.color = Color.argb((26 * k).toInt(), 200, 215, 255)
                c.drawCircle(x, y, d.r * u * 4, fill)
            }
        }
    }

    private fun shootingStar(c: Canvas, t: Float) {
        val every = 9f
        val p = (t % every) / 1.1f
        if (p >= 1f || t < 2f) return
        val n = (t / every).toInt()
        val x0 = fw * (0.25f + 0.5f * ((n * 37 % 100) / 100f))
        val y0 = fh * (0.08f + 0.2f * ((n * 53 % 100) / 100f))
        val x = x0 - 520 * u * p
        val y = y0 + 260 * u * p
        val a = sin(p * PI.toFloat())
        val tail = 190 * u
        line.strokeWidth = 3.4f * u
        line.shader = LinearGradient(x, y, x + tail, y - tail / 2, Color.argb((240 * a).toInt(), 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        c.drawLine(x, y, x + tail, y - tail / 2, line)
        line.shader = null
    }

    private fun dawn(c: Canvas, t: Float) {
        clouds.forEachIndexed { i, b ->
            val span = fw + b.width
            val x = ((t * (9 + 5 * i) * u + span * (0.25f + 0.33f * i)) % span) - b.width
            blit.alpha = 150 - 25 * i
            c.drawBitmap(b, x, fh * (0.1f + 0.17f * i), blit)
        }
        blit.alpha = 255
        mountains.forEach { (p, color) -> fill.color = color; c.drawPath(p, fill) }
        // A small flock crossing the sky.
        line.color = withAlpha(0xFF2A1D3C.toInt(), 190)
        line.strokeWidth = 3.6f * u
        val lead = ((t * 34 * u) % (fw + 500 * u)) - 200 * u
        for (i in 0 until 7) {
            val side = if (i % 2 == 0) 1 else -1
            val rank = (i + 1) / 2
            val x = lead - rank * 46 * u
            val y = fh * 0.26f + side * rank * 22 * u + 8 * u * sin(t * 0.9f + i)
            val flap = 11 * u * sin(t * 6.5f + i * 0.7f)
            path.reset()
            path.moveTo(x - 17 * u, y - flap); path.quadTo(x - 7 * u, y - 6 * u, x, y); path.quadTo(x + 7 * u, y - 6 * u, x + 17 * u, y - flap)
            c.drawPath(path, line)
        }
        path.reset()
    }

    private val mountains: List<Pair<Path, Int>> = if (scene != Scene.DAWN) emptyList() else listOf(
        ridge(fh * 0.84f, 90f, 3) to 0xFF8A5377.toInt(), ridge(fh * 0.9f, 80f, 11) to 0xFF523A63.toInt(), ridge(fh * 0.96f, 60f, 23) to 0xFF221B3B.toInt()
    )

    private fun ridge(y: Float, amp: Float, seed: Int): Path = Path().apply {
        moveTo(0f, fh)
        var x = 0f
        while (x <= fw + 12 * u) {
            val k = x / (150 * u) + seed
            lineTo(x, y - amp * u * (sin(k * 0.6f) + 0.55f * sin(k * 1.3f + 2f) + 0.2f * sin(k * 3.7f)))
            x += 12 * u
        }
        lineTo(fw + 12 * u, fh); close()
    }

    private fun sea(c: Canvas, t: Float) {
        // The moon's path on the water.
        for (i in 0 until 34) {
            val k = i / 33f
            val y = horizon + 8 * u + (fh - horizon) * 0.86f * k * k
            val width = (46 + 210 * k) * u * (0.55f + 0.45f * sin(t * 1.3f + i * 1.9f))
            val x = fw * MOON_X + 26 * u * k * sin(t * 0.8f + i * 2.4f)
            line.color = Color.argb((130 * (1f - 0.75f * k)).toInt(), 226, 244, 236)
            line.strokeWidth = (2.5f + 4f * k) * u
            c.drawLine(x - width / 2, y, x + width / 2, y, line)
        }
        for (layer in 0 until 4) {
            val y = horizon + (fh - horizon) * (0.22f + 0.22f * layer)
            val amp = (9 + 8 * layer) * u
            path.reset()
            path.moveTo(0f, fh)
            var x = 0f
            while (x <= fw + 24 * u) {
                val k = x / ((230 + 70 * layer) * u)
                path.lineTo(x, y + amp * sin(k + t * (0.55f + 0.12f * layer) + layer) + amp * 0.45f * sin(k * 2.1f - t * 0.7f))
                x += 24 * u
            }
            path.lineTo(fw + 24 * u, fh); path.close()
            fill.color = Color.argb(70, 4 + 2 * (3 - layer), 30 + 8 * (3 - layer), 44 + 10 * (3 - layer))
            c.drawPath(path, fill)
        }
        path.reset()
    }

    private fun dust(c: Canvas, t: Float, color: Int, drift: Float, rise: Float) {
        moving.forEach { d ->
            val x = frac(d.x + t * drift * d.speed + 0.01f * sin(t * 0.7f + d.phase * 6f)) * fw
            val y = frac(d.y - t * rise * d.speed) * fh
            val k = 0.5f + 0.5f * sin(t * 1.1f * d.speed + d.phase * 8f)
            fill.color = withAlpha(color, (30 + 120 * k).toInt())
            c.drawCircle(x, y, d.r * u, fill)
        }
    }

    private fun rain(c: Canvas, t: Float) {
        moving.forEach { d ->
            val y = frac(d.y + t * (0.75f + 0.55f * d.r)) * (fh + 200 * u) - 100 * u
            val x = d.x * (fw + 120 * u) - y * 0.05f
            line.color = Color.argb((40 + 60 * d.phase).toInt(), 200, 226, 235)
            line.strokeWidth = (1.1f + d.r) * u
            c.drawLine(x, y, x - 3.5f * u, y + (44 + 40 * d.r) * u, line)
        }
        // Drops landing at the bottom.
        for (i in 0 until 14) {
            val p = frac(t * 0.8f + i * 0.371f)
            val n = (t * 0.8f + i * 0.371f).toInt()
            val x = frac(i * 0.618f + n * 0.27f) * fw
            val y = fh * (0.9f + 0.09f * frac(i * 0.43f))
            line.color = Color.argb((90 * (1 - p)).toInt(), 205, 230, 238)
            line.strokeWidth = 2f * u
            c.drawOval(x - 46 * u * p, y - 11 * u * p, x + 46 * u * p, y + 11 * u * p, line)
        }
    }

    private val star8: Path = Path().apply {
        // The eight-pointed star of mosque tilework, and the lattice around it.
        fun ring(points: Int, step: Int, r: Float, turn: Float) {
            for (s in 0 until points) {
                val a = 2 * PI * s / points + turn
                val b = 2 * PI * (s + step) / points + turn
                moveTo((r * cos(a)).toFloat(), (r * sin(a)).toFloat())
                lineTo((r * cos(b)).toFloat(), (r * sin(b)).toFloat())
            }
        }
        ring(8, 2, 430 * u, 0f)
        ring(8, 3, 430 * u, 0f)
        ring(16, 5, 560 * u, 0.1f)
    }

    private fun ornament(c: Canvas, t: Float) {
        val cy = fh * 0.46f
        line.color = withAlpha(0xFFD4AF37.toInt(), 46)
        line.strokeWidth = 2.2f * u
        c.save(); c.translate(fw / 2, cy); c.rotate(t * 2.2f); c.drawPath(star8, line); c.restore()
        line.color = withAlpha(0xFF7FD1B5.toInt(), 26)
        c.save(); c.translate(fw / 2, cy); c.rotate(-t * 1.4f); c.scale(1.35f, 1.35f); c.drawPath(star8, line); c.restore()
    }

    private fun drawPhoto(c: Canvas, t: Float) {
        val b = photo ?: return
        // Slow zoom in and out, always covering the frame.
        val zoom = 1.06f + 0.06f * sin(t * 2 * PI.toFloat() / 40f - PI.toFloat() / 2)
        val s = max(fw / b.width, fh / b.height) * zoom
        val m = Matrix()
        m.postScale(s, s)
        m.postTranslate((fw - b.width * s) / 2, (fh - b.height * s) / 2)
        c.drawBitmap(b, m, blit)
    }

    private fun frac(x: Float): Float { val f = x - x.toInt(); return if (f < 0) f + 1 else f }

    /** The whole picture at [ms] at a small size, for the scene picker. */
    fun thumbnail(ms: Long): Bitmap {
        val full = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        draw(Canvas(full), ms)
        return full
    }
}
