package com.example.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.ArabicText
import java.io.File

/** Visual style of a shared ayah card. */
enum class AyahCardStyle(val arabicName: String, val top: Int, val bottom: Int, val text: Int, val accent: Int) {
    EMERALD("زمردي", 0xFF0D2E26.toInt(), 0xFF071E19.toInt(), 0xFFF7F4EB.toInt(), 0xFFD4AF37.toInt()),
    PARCHMENT("رقّ المصحف", 0xFFFBF3DE.toInt(), 0xFFEFE2C0.toInt(), 0xFF1C160B.toInt(), 0xFF8A6A12.toInt()),
    NIGHT("ليل", 0xFF0B1026.toInt(), 0xFF000000.toInt(), 0xFFEDEFF7.toInt(), 0xFF8FB8FF.toInt()),
    ROSE("وردي هادئ", 0xFF3B1E2B.toInt(), 0xFF1E0F16.toInt(), 0xFFFFF1F5.toInt(), 0xFFF2B8C6.toInt())
}

/** Renders an ayah as a beautiful square image (1080×1350) and opens the share sheet. */
object AyahImageShare {

    fun render(context: Context, ayahText: String, reference: String, style: AyahCardStyle): Bitmap {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bg = Paint().apply { shader = LinearGradient(0f, 0f, 0f, h.toFloat(), style.top, style.bottom, Shader.TileMode.CLAMP) }
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        // Double ornamental frame.
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.style = Paint.Style.STROKE; color = style.accent; strokeWidth = 6f }
        c.drawRoundRect(RectF(48f, 48f, w - 48f, h - 48f), 40f, 40f, frame)
        frame.strokeWidth = 2f
        frame.alpha = 150
        c.drawRoundRect(RectF(70f, 70f, w - 70f, h - 70f), 30f, 30f, frame)
        drawStar(c, w / 2f, 150f, 34f, style.accent)

        val quranFont = runCatching { ResourcesCompat.getFont(context, R.font.amiri_quran) }.getOrNull() ?: Typeface.SERIF
        val uiFont = runCatching { ResourcesCompat.getFont(context, R.font.amiri_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD

        val text = "﴿ $ayahText ﴾"
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = quranFont; color = style.text }
        val maxWidth = w - 200
        // Shrink the font until the ayah fits the card.
        var size = 66f
        var layout: StaticLayout
        while (true) {
            paint.textSize = size
            layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, maxWidth)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(TextDirectionHeuristics.RTL)
                .setLineSpacing(size * 0.55f, 1f)
                .build()
            if (layout.height < h - 520 || size <= 26f) break
            size -= 3f
        }
        c.save()
        c.translate(100f, (h - layout.height) / 2f - 30f)
        layout.draw(c)
        c.restore()

        val refPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = uiFont; color = style.accent; textSize = 46f; textAlign = Paint.Align.CENTER
        }
        c.drawText(reference, w / 2f, h - 210f, refPaint)
        val footer = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = uiFont; color = style.text; alpha = 160; textSize = 32f; textAlign = Paint.Align.CENTER
        }
        c.drawText("نور المرتل", w / 2f, h - 120f, footer)
        return bmp
    }

    private fun drawStar(c: Canvas, cx: Float, cy: Float, r: Float, color: Int) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; style = Paint.Style.STROKE; strokeWidth = 4f }
        c.drawRect(cx - r * 0.7f, cy - r * 0.7f, cx + r * 0.7f, cy + r * 0.7f, p)
        c.save()
        c.rotate(45f, cx, cy)
        c.drawRect(cx - r * 0.7f, cy - r * 0.7f, cx + r * 0.7f, cy + r * 0.7f, p)
        c.restore()
        p.style = Paint.Style.FILL
        c.drawCircle(cx, cy, r * 0.18f, p)
    }

    fun share(context: Context, ayahText: String, surahName: String, ayahNumber: Int, style: AyahCardStyle) {
        val reference = "سورة $surahName • الآية ${ArabicText.toArabicDigits(ayahNumber.toString())}"
        val bmp = render(context, ayahText, reference, style)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "ayah.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "﴿$ayahText﴾ [$reference]")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة الآية كصورة").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
