package com.example.sky

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.service.dreams.DreamService
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.prefs.NoorPreferences
import com.example.data.quran.QuranTextStore
import com.example.domain.ArabicText
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min
import kotlin.math.sin

/** The screen saver: the sky, a clock, the next prayer and an ayah, while the phone charges. */
class SkyDream : DreamService() {
    private var scope: CoroutineScope? = null

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        isInteractive = false
        isFullscreen = true
        // Dim at night, so that it can stand beside the bed.
        isScreenBright = SkyPlace.now(this).sun.altitude > -6
        val view = SkyClockView(this)
        setContentView(view)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { s ->
            s.launch {
                val store = QuranTextStore.get(applicationContext)
                runCatching { store.ensureLoaded() }
                while (true) {
                    view.ayah = withContext(Dispatchers.Default) { SkyClockView.ayahFor(store, System.currentTimeMillis()) }
                    view.invalidate()
                    delay(20_000)
                }
            }
        }
    }

    override fun onDetachedFromWindow() {
        scope?.cancel()
        scope = null
        super.onDetachedFromWindow()
    }
}

/** The picture of the screen saver; also shown inside the app as its preview. */
class SkyClockView(context: Context) : View(context) {
    var ayah: Pair<String, String>? = null
    private var painter: SkyPainter? = null

    private fun font(id: Int) = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT
    private val cairo = font(R.font.cairo_bold)
    private val amiri = font(R.font.amiri_quran)
    private val ink = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); setShadowLayer(14f, 0f, 2f, 0x99000000.toInt()) }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) { painter = null }

    override fun onDraw(canvas: Canvas) {
        if (width == 0 || height == 0) return
        val settings = NoorPreferences.get(context).current
        val place = SkyPlace.of(settings)
        val now = System.currentTimeMillis()
        val p = painter ?: SkyPainter(width, height, place.latitude < 0, horizonAt = 0.86f).also { painter = it }
        p.draw(canvas, SkyMath.at(now, place.latitude, place.longitude), now % 100_000 / 1000f)

        val u = min(width, height) / 1080f
        val wide = width > height
        // Moves a little all the time, so no pixel shows the same thing the whole night.
        val turn = now / 60_000L % 360 / 57.3f
        val dx = 26 * u * sin(turn * 7)
        var y = height * (if (wide) 0.12f else 0.17f) + 22 * u * sin(turn * 11)

        fun text(s: String, size: Float, face: Typeface, alpha: Int, lines: Int) {
            ink.typeface = face
            ink.textSize = size * u
            ink.alpha = alpha
            val box = (width * 0.84f).toInt()
            val l = StaticLayout.Builder.obtain(s, 0, s.length, ink, box).setAlignment(Layout.Alignment.ALIGN_CENTER).setMaxLines(lines).setIncludePad(true).build()
            canvas.save()
            canvas.translate((width - box) / 2f + dx, y)
            l.draw(canvas)
            canvas.restore()
            y += l.height
        }

        val c = Calendar.getInstance().apply { timeInMillis = now }
        text(ArabicText.toArabicDigits(SimpleDateFormat("h:mm", Locale.US).format(Date(now))), if (wide) 190f else 230f, cairo, 245, 1)
        val (prayer, at) = SkyPlace.nextPrayer(settings, now)
        val mins = ((at - now + 59_999) / 60_000).toInt()
        val left = if (mins < 60) "$mins دقيقة" else if (mins % 60 == 0) "${mins / 60} ساعة" else "${mins / 60} س و${mins % 60} د"
        text(ArabicText.toArabicDigits("${DAYS[c.get(Calendar.DAY_OF_WEEK) - 1]} • ${prayer.arabicName} بعد $left"), 46f, cairo, 225, 1)
        ayah?.let { (words, where) ->
            y += 46 * u
            text(words, if (wide) 50f else 58f, amiri, 235, if (wide) 2 else 5)
            text(where, 32f, cairo, 170, 1)
        }
    }

    companion object {
        private val DAYS = listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")

        /** A short ayah that changes every half hour. */
        fun ayahFor(store: QuranTextStore, now: Long): Pair<String, String>? {
            val n = store.totalVerses
            if (n == 0) return null
            var i = Math.floorMod(now / 1_800_000L * 2_654_435_761L, n.toLong()).toInt()
            repeat(400) {
                val v = store.verseByGlobal(i + 1)
                if (v != null && v.text.length in 40..170) {
                    val name = com.example.data.local.QuranStaticCatalog.allSurahs[v.surah - 1].nameArabic
                    return "﴿${v.text}﴾" to "سورة $name • ${ArabicText.toArabicDigits(v.ayah.toString())}"
                }
                i = (i + 1) % n
            }
            return null
        }
    }
}
