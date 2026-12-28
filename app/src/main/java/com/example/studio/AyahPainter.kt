package com.example.studio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.Typeface
import android.text.Layout
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.style.ForegroundColorSpan
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.ArabicText
import kotlin.math.min

/** What is written over the scene. */
data class Caption(val title: String = "", val subtitle: String = "")

/**
 * Writes the ayat over a scene, lighting each word as it is recited. The words are drawn into a
 * bitmap that is redrawn only when their colours change: the soft shadow is the slow part.
 */
class AyahPainter(context: Context, private val w: Int, private val h: Int, private val highlight: Boolean = true, /** A soft shade behind the words, for bright films. */ private val shade: Boolean = false, /** Smaller and near the bottom, where something else has the middle. */ private val low: Boolean = false) {

    private fun font(context: Context, id: Int, or: Typeface): Typeface = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: or
    private val quran = font(context, R.font.uthmanic_hafs, Typeface.SERIF)
    private val amiri = font(context, R.font.amiri_bold, Typeface.DEFAULT_BOLD)
    private val cairo = font(context, R.font.cairo_semibold, Typeface.DEFAULT)

    private val u = min(w, h) / 1080f
    private val textWidth = (w * if (w > h) 0.78f else 0.84f).toInt()
    private val maxHeight = h * if (low) 0.19f else if (w > h) 0.52f else 0.5f
    private val middle = h * if (!low) 0.47f else if (w > h) 0.75f else 0.765f
    private val margin = (46 * u).toInt()

    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = quran; setShadowLayer(16 * u, 0f, 3 * u, 0xE6000000.toInt()) }
    private val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; setShadowLayer(10 * u, 0f, 2 * u, 0xCC000000.toInt()) }
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val blit = Paint(Paint.FILTER_BITMAP_FLAG)
    private val veil = Paint(Paint.DITHER_FLAG)
    private var shadeHalf = 0f
    /** Words still to come. */
    private val next = if (shade) 0xB8FFFCF2.toInt() else NEXT

    private var layer: Bitmap? = null
    private var layerKey = ""
    private var layerHeight = 0
    private var sizeOf: Pair<Slide, Float>? = null

    fun draw(c: Canvas, timeline: AyahTimeline, ms: Long, caption: Caption) {
        caption(c, caption)
        val i = timeline.indexAt(ms)
        val slide = timeline.slides[i]
        val word = if (highlight) slide.wordAt(ms) else slide.words.size
        // How far the light has moved onto the current word, in a few steps.
        val since = if (word in slide.words.indices) ms - slide.words[word].startMs else 1_000L
        val step = (since * STEPS / GLIDE_MS).coerceIn(0, STEPS.toLong()).toInt()
        render(i, slide, word, step)
        val inMs = (ms - slide.startMs).coerceAtLeast(0)
        val outMs = (slide.endMs - ms).coerceAtLeast(0)
        val fade = min(1f, min((inMs + 40) / FADE_MS, if (i == timeline.slides.lastIndex) 1f else outMs / FADE_MS))
        blit.alpha = (255 * fade.coerceIn(0f, 1f)).toInt()
        val b = layer ?: return
        val x = (w - b.width) / 2f
        val top = middle - layerHeight / 2f
        if (shade) {
            // It stretches slowly with the length of the ayah and never blinks between two of them.
            val half = layerHeight / 2f + 150 * u
            shadeHalf = if (shadeHalf == 0f) half else shadeHalf + (half - shadeHalf) * 0.08f
            veil.shader = android.graphics.LinearGradient(0f, middle - shadeHalf, 0f, middle + shadeHalf + 60 * u, intArrayOf(0, 0x54000000, 0x54000000, 0), floatArrayOf(0f, 0.3f, 0.7f, 1f), android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(0f, middle - shadeHalf, w.toFloat(), middle + shadeHalf + 60 * u, veil)
        }
        c.save()
        c.clipRect(0f, top, w.toFloat(), top + layerHeight)
        c.drawBitmap(b, x, top, blit)
        c.restore()
        star(c, w / 2f, top + layerHeight + 34 * u, slide.ayah, fade)
    }

    /** Changes whenever [draw] would draw something else. */
    fun look(timeline: AyahTimeline, ms: Long): Int {
        val i = timeline.indexAt(ms)
        val slide = timeline.slides[i]
        val word = if (highlight) slide.wordAt(ms) else slide.words.size
        val since = if (word in slide.words.indices) ms - slide.words[word].startMs else 1_000L
        val step = (since * STEPS / GLIDE_MS).coerceIn(0, STEPS.toLong()).toInt()
        val near = minOf((ms - slide.startMs).coerceAtLeast(0) + 40, if (i == timeline.slides.lastIndex) 1_000L else (slide.endMs - ms).coerceAtLeast(0), FADE_MS.toLong())
        return ((i * 512 + word + 1) * 8 + step) * 32 + (near * 10 / FADE_MS.toLong()).toInt()
    }

    private fun render(index: Int, slide: Slide, word: Int, step: Int) {
        val key = "$index:${slide.ayah}:$word:$step"
        if (key == layerKey && layer != null) return
        layerKey = key
        ink.textSize = sizeOf?.takeIf { it.first === slide }?.second ?: fit(slide).also { sizeOf = slide to it }
        val layout = layout(colored(slide, word, step))
        layerHeight = layout.height + 2 * margin
        var b = layer
        if (b == null || b.height < layerHeight) {
            b = Bitmap.createBitmap(textWidth + 2 * margin, maxOf(layerHeight, (maxHeight + 2 * margin).toInt()), Bitmap.Config.ARGB_8888)
            layer = b
        }
        val c = Canvas(b)
        c.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
        c.translate(margin.toFloat(), margin.toFloat())
        layout.draw(c)
    }

    private fun colored(slide: Slide, word: Int, step: Int): SpannableString {
        val s = SpannableString(slide.words.joinToString(" ") { it.text })
        var at = 0
        slide.words.forEachIndexed { i, w ->
            val p = step / STEPS.toFloat()
            val color = when {
                !highlight || i < word - 1 -> READ
                i == word - 1 -> mix(NOW, READ, p)
                i == word -> mix(next, NOW, p)
                else -> next
            }
            s.setSpan(ForegroundColorSpan(color), at, at + w.text.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            at += w.text.length + 1
        }
        return s
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = (((a ushr shift) and 255) + (((b ushr shift) and 255) - ((a ushr shift) and 255)) * t).toInt() shl shift
        return ch(24) or ch(16) or ch(8) or ch(0)
    }

    /** The largest size at which the slide fits. */
    private fun fit(slide: Slide): Float {
        val text = slide.words.joinToString(" ") { it.text }
        var size = (if (low) 62 else 92) * u
        while (size > 34 * u) {
            ink.textSize = size
            if (layout(text).height <= maxHeight) break
            size -= 4 * u
        }
        return size
    }

    private fun layout(text: CharSequence): StaticLayout {
        val m = ink.fontMetricsInt
        return StaticLayout.Builder.obtain(text, 0, text.length, ink, textWidth)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setLineSpacing(maxOf(0f, ink.textSize * 1.9f - (m.descent - m.ascent)), 1f)
            .build()
    }

    /** The ayah number in an eight-pointed star. */
    private fun star(c: Canvas, x: Float, y: Float, number: Int, fade: Float) {
        val r = 30 * u
        line.color = (GOLD and 0xFFFFFF) or ((210 * fade).toInt().coerceIn(0, 255) shl 24)
        line.strokeWidth = 2.6f * u
        repeat(2) { k ->
            c.save(); c.rotate(45f * k, x, y); c.drawRect(x - r, y - r, x + r, y + r, line); c.restore()
        }
        small.typeface = cairo
        small.textSize = (if (number > 99) 26 else 32) * u
        small.color = GOLD
        small.alpha = (255 * fade).toInt().coerceIn(0, 255)
        c.drawText(ArabicText.toArabicDigits(number.toString()), x, y + small.textSize * 0.36f, small)
    }

    private fun caption(c: Canvas, caption: Caption) {
        if (caption.title.isNotBlank()) {
            small.typeface = amiri
            small.textSize = 60 * u
            small.color = GOLD
            val y = h * if (w > h) 0.13f else 0.145f
            c.drawText(caption.title, w / 2f, y, small)
            val half = small.measureText(caption.title) / 2 + 34 * u
            line.color = (GOLD and 0xFFFFFF) or (0x90 shl 24)
            line.strokeWidth = 2.4f * u
            c.drawLine(w / 2f - half - 110 * u, y - 20 * u, w / 2f - half, y - 20 * u, line)
            c.drawLine(w / 2f + half, y - 20 * u, w / 2f + half + 110 * u, y - 20 * u, line)
        }
        if (caption.subtitle.isNotBlank()) {
            small.typeface = cairo
            small.textSize = 36 * u
            small.color = 0xFFF1EBD8.toInt()
            small.alpha = 215
            c.drawText(caption.subtitle, w / 2f, h * if (low) 0.95f else if (w > h) 0.92f else if (h > w) 0.785f else 0.86f, small)
        }
    }

    companion object {
        private const val STEPS = 5
        private const val GLIDE_MS = 170L
        private const val FADE_MS = 260f
        private const val READ = 0xFFFFFCF2.toInt()
        private const val NOW = 0xFFFFD25E.toInt()
        private const val NEXT = 0x8CFFFCF2.toInt()
        private const val GOLD = 0xFFEBC766.toInt()
    }
}
