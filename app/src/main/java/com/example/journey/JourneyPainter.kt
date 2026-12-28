package com.example.journey

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.ArabicText
import com.example.i18n.say
import com.example.studio.AyahPainter
import com.example.studio.Caption
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/** The words around the ayat: whose voice it is and the names of the surahs. */
data class JourneyCaptions(val under: String, val last: Caption, val heardMost: String?, val surahName: String, val date: (Long) -> String)

/**
 * Draws everything of the film that stands over the places: the numbers, the six hundred and four
 * lights of the mushaf, and the ayat. The screen and the saved video use the same code.
 */
class JourneyPainter(context: Context, private val film: JourneyFilm, private val captions: JourneyCaptions, private val w: Int, private val h: Int, highlight: Boolean) {
    private val u = min(w, h) / 1080f
    private val wide = w > h
    private val journey = film.journey

    private fun font(context: Context, id: Int, or: Typeface): Typeface = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: or
    private val amiri = font(context, R.font.amiri_bold, Typeface.DEFAULT_BOLD)
    private val cairo = font(context, R.font.cairo_semibold, Typeface.DEFAULT)
    private val cairoBold = font(context, R.font.cairo_bold, Typeface.DEFAULT_BOLD)

    private val under = AyahPainter(context, w, h, highlight, shade = true, low = true)
    private val last = AyahPainter(context, w, h, highlight, shade = true)

    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; setShadowLayer(16 * u, 0f, 3 * u, 0xD0000000.toInt()) }
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    private val blit = Paint(Paint.FILTER_BITMAP_FLAG)
    private val at = RectF()

    /** Where the picture of a number stands, and the middle of the words. */
    private val view = if (wide) RectF(w * .07f, h * .08f, w * .49f, h * .60f) else RectF(w * .09f, h * .085f, w * .91f, h * .40f)
    private val wordsX = if (wide) w * .73f else w / 2f
    private val wordsY = if (wide) h * .34f else h * .525f

    private val gold = light(0xFFFFD98A.toInt())
    private val green = light(0xFF9FF0C4.toInt())
    private val lines: Map<Act, Lines> = film.shots.associate { s ->
        s.act to if (s.act == Act.TITLE) JourneyWords.title(journey, captions.date) else JourneyWords.of(s.act, journey, captions.surahName, film.life, captions.heardMost)
    }

    /** A point of light with its glow. */
    private fun light(color: Int): Bitmap {
        val r = maxOf(4f, 24 * u)
        val b = Bitmap.createBitmap((2 * r).toInt(), (2 * r).toInt(), Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        fun a(k: Int) = (color and 0xFFFFFF) or (k shl 24)
        p.shader = RadialGradient(r, r, r, intArrayOf(0xFFFFFFFF.toInt(), a(255), a(70), a(0)), floatArrayOf(0f, .2f, .42f, 1f), Shader.TileMode.CLAMP)
        Canvas(b).drawCircle(r, r, r, p)
        return b
    }

    fun draw(c: Canvas, ms: Long) {
        val shot = film.shotAt(ms)
        val t = ms - shot.startMs
        val shown = shown(shot, t)
        if (shot.act != Act.AYAT) veil(c, shown)
        film.underMs(ms)?.let { under.draw(c, film.under, it, Caption(subtitle = captions.under)) }
        film.lastMs(ms)?.let { last.draw(c, film.last, it, captions.last) }
        if (shot.act != Act.AYAT && shown > 0f) {
            when (shot.act) {
                Act.PAGES -> mushaf(c, t, shown, journey.pages, gold)
                Act.HIFZ -> mushaf(c, t, shown, journey.hifz, green)
                Act.DAYS -> days(c, t, shown)
                Act.HEARD -> voice(c, t, shown)
                Act.KHATMAH -> ring(c, t, shown)
                else -> {}
            }
            words(c, shot, t, shown)
        }
        // The film ends in the dark.
        val left = film.lengthMs - ms
        if (left < END_FADE_MS) { fill.shader = null; fill.color = ((255 * (1 - left.coerceAtLeast(0) / END_FADE_MS.toFloat())).toInt() shl 24); c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fill) }
    }

    /** How much of a part is there: it comes after its place has appeared and goes before the place does. */
    private fun shown(shot: Shot, t: Long): Float = smooth((t - 350) / 800f) * smooth((shot.lengthMs - t) / 420f)

    private val dusk = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0x78000000, 0x66000000, 0x30000000, 0x66000000), floatArrayOf(0f, .5f, .7f, 1f), Shader.TileMode.CLAMP)

    /** Quiets the place, so that the words can be read over a bright sky. */
    private fun veil(c: Canvas, shown: Float) {
        if (shown <= 0f) return
        fill.shader = dusk
        fill.alpha = (255 * shown).toInt()
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), fill)
        fill.shader = null
        fill.alpha = 255
    }

    // ------------------------------------------------------------------ words

    private fun words(c: Canvas, shot: Shot, t: Long, shown: Float) {
        val l = lines.getValue(shot.act)
        val number = l.number
        val alone = shot.act == Act.TITLE || shot.act == Act.SURAH || shot.act == Act.END
        val x = if (alone) w / 2f else wordsX
        val y = if (alone) h * .46f else wordsY
        val rise = 26 * u * (1 - shown)
        if (l.top.isNotEmpty()) write(c, l.top, x, y - (if (number != null) 128 else 140) * u + rise, 48f, cairo, CREAM, shown)
        val big = if (number == null) l.big else ArabicText.toArabicDigits(counted(number, t, shot.lengthMs).toString())
        write(c, big, x, y + (if (number != null) 62 else 20) * u + rise, if (number != null) 190f else if (shot.act == Act.END) 84f else 128f, if (number != null) cairoBold else amiri, GOLD, shown)
        if (alone) rule(c, x, y + 74 * u, shown)
        // The rest comes a moment later.
        val later = shown * smooth((t - 1_100) / 700f)
        write(c, l.below, x, y + (if (number != null) 148 else 150) * u + rise, 54f, cairo, CREAM, if (number != null) shown else later)
        write(c, l.extra, x, y + (if (number != null) 222 else 226) * u + rise, 40f, cairo, SOFT, later)
    }

    private fun write(c: Canvas, text: String, x: Float, y: Float, size: Float, face: Typeface, color: Int, alpha: Float) {
        if (text.isBlank() || alpha <= 0f) return
        val said = say(text)
        ink.typeface = face
        ink.textSize = size * u
        val room = if (wide && x != w / 2f) w * .46f else w * .9f
        val width = ink.measureText(said)
        if (width > room) ink.textSize = size * u * room / width
        ink.color = color
        ink.alpha = (255 * alpha).toInt().coerceIn(0, 255)
        // A shadow does not follow the alpha of the words on every version.
        ink.setShadowLayer(16 * u, 0f, 3 * u, ((208 * alpha).toInt().coerceIn(0, 255) shl 24))
        c.drawText(said, x, y, ink)
    }

    private fun rule(c: Canvas, x: Float, y: Float, shown: Float) {
        line.color = tint(GOLD, 170 * shown)
        line.strokeWidth = 2.6f * u
        val half = 190 * u * shown
        c.drawLine(x - half, y, x - 22 * u, y, line)
        c.drawLine(x + 22 * u, y, x + half, y, line)
        repeat(2) { k -> c.save(); c.rotate(45f * k, x, y); c.drawRect(x - 9 * u, y - 9 * u, x + 9 * u, y + 9 * u, line); c.restore() }
    }

    // ------------------------------------------------------------------ pictures of the numbers

    /** An open mushaf made of its 604 pages: those of the user are lights that fall into their places. */
    private fun mushaf(c: Canvas, t: Long, shown: Float, mine: Set<Int>, light: Bitmap) {
        val cell = min(view.width() / (2 * COLUMNS + 2f), view.height() / (ROWS + 2.4f))
        val total = mine.size.coerceAtLeast(1)
        var order = 0
        for (page in 1..604) {
            val left = page > 302
            val i = if (left) page - 303 else page - 1
            val column = i / ROWS
            val k = (column + .5f) / COLUMNS
            // From the right, as it is read; every half is bent like paper.
            val x = view.centerX() + (if (left) -1 else 1) * cell * .9f + (if (left) -(column + .5f) else COLUMNS - column - .5f) * cell
            val away = if (left) k else 1 - k
            val y = view.centerY() + (i % ROWS - (ROWS - 1) / 2f) * cell - sin(away.toDouble().pow(.7) * PI).toFloat() * cell * 1.5f + away * cell * .7f
            if (page !in mine) {
                fill.color = tint(CREAM, 46 * shown)
                c.drawCircle(x, y, cell * .11f, fill)
                continue
            }
            val start = 500 + 1_700f * order++ / total
            val p = ((t - start) / 900f).coerceIn(0f, 1f)
            if (p <= 0f) continue
            val e = 1 - (1 - p).pow(3)
            val fromX = w * noise(page, 1)
            val fromY = -h * .12f * noise(page, 2)
            val glow = .82f + .18f * sin(t * .0021f + page * 1.7f)
            val r = cell * (.86f + .9f * (1 - e)) * glow
            val px = fromX + (x - fromX) * e
            val py = fromY + (y - fromY) * e
            at.set(px - r, py - r, px + r, py + r)
            blit.alpha = (255 * shown * min(1f, p * 3)).toInt()
            c.drawBitmap(light, null, at, blit)
        }
    }

    /** The last days, a column for each week, lit where the user was with the Quran. */
    private fun days(c: Canvas, t: Long, shown: Float) {
        val all = journey.calendar
        val rows = if (all.size > 40) 7 else 5
        val columns = (all.size + rows - 1) / rows
        val cell = min(view.width() / columns, view.height() / rows)
        all.forEachIndexed { i, on ->
            val x = view.centerX() + (columns / 2f - i / rows - .5f) * cell
            val y = view.centerY() + (i % rows - (rows - 1) / 2f) * cell
            fill.color = tint(CREAM, 40 * shown)
            c.drawCircle(x, y, cell * .13f, fill)
            if (!on) return@forEachIndexed
            val p = smooth((t - 500 - 1_800f * i / all.size) / 450f)
            if (p <= 0f) return@forEachIndexed
            val r = cell * .62f * (.6f + .4f * p) * (.92f + .08f * sin(t * .002f + i))
            at.set(x - r, y - r, x + r, y + r)
            blit.alpha = (255 * shown * p).toInt()
            c.drawBitmap(gold, null, at, blit)
        }
    }

    /** A voice as rising and falling bars. */
    private fun voice(c: Canvas, t: Long, shown: Float) {
        val n = 41
        val step = view.width() / n
        line.strokeWidth = step * .42f
        for (i in 0 until n) {
            val k = (i - n / 2) / (n / 2f)
            val s = t / 1000f
            val wave = .5f + .5f * sin(s * 2.1f + i * .55f) * sin(s * 1.3f - i * .31f)
            val tall = view.height() * .40f * (1 - k * k) * (.16f + .84f * wave) * smooth((t - 400 - abs(k) * 900) / 600f)
            line.color = tint(if (i % 2 == 0) GOLD else CREAM, (110 + 120 * (1 - abs(k))) * shown)
            val x = view.left + (i + .5f) * step
            c.drawLine(x, view.centerY() - tall, x, view.centerY() + tall, line)
        }
    }

    /** A ring that closes: the end of a khatmah is the beginning of the next. */
    private fun ring(c: Canvas, t: Long, shown: Float) {
        val r = min(view.width(), view.height()) * .42f
        val p = smooth((t - 500) / 2_200f)
        at.set(view.centerX() - r, view.centerY() - r, view.centerX() + r, view.centerY() + r)
        line.strokeWidth = 12 * u
        line.color = tint(CREAM, 40 * shown)
        c.drawOval(at, line)
        line.color = tint(GOLD, 235 * shown)
        if (p > 0f) c.drawArc(at, -90f, -360f * p, false, line)
        // Thirty ajza around it.
        for (i in 0 until 30) {
            val a = (-PI / 2 - 2 * PI * i / 30).toFloat()
            val x = view.centerX() + r * .8f * kotlin.math.cos(a)
            val y = view.centerY() + r * .8f * sin(a)
            val on = smooth((p * 30 - i) / 1.5f)
            val s = 22 * u * (.5f + .5f * on)
            at.set(x - s, y - s, x + s, y + s)
            blit.alpha = (255 * shown * (.15f + .85f * on)).toInt()
            c.drawBitmap(gold, null, at, blit)
        }
    }

    companion object {
        private const val COLUMNS = 16
        private const val ROWS = 19
        private const val END_FADE_MS = 1_200L
        private const val GOLD = 0xFFF2D27A.toInt()
        private const val CREAM = 0xFFFBF5E4.toInt()
        private const val SOFT = 0xFFE4DDC8.toInt()

        private fun smooth(x: Float): Float { val k = x.coerceIn(0f, 1f); return k * k * (3 - 2 * k) }
        private fun tint(color: Int, alpha: Float) = (color and 0xFFFFFF) or (alpha.toInt().coerceIn(0, 255) shl 24)
        private fun noise(n: Int, salt: Int): Float { val x = sin(n * 12.9898f + salt * 78.233f) * 43758.547f; return x - kotlin.math.floor(x) }

        /** The number on screen while it counts up; it stands still well before the part ends. */
        internal fun counted(n: Int, t: Long, lengthMs: Long): Int {
            val k = ((t - 500) / min(2_300f, lengthMs * .45f)).coerceIn(0f, 1f)
            return Math.round(n * (1 - (1 - k).pow(3)))
        }
    }
}
