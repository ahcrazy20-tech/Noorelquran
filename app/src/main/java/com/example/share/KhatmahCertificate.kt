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
import com.example.data.khatmah.Khatmah
import com.example.domain.ArabicText
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A shareable certificate for completing a khatmah (1080×1350). */
object KhatmahCertificate {

    private fun ar(n: Number) = ArabicText.toArabicDigits(n.toString())

    fun render(context: Context, k: Khatmah, holderName: String): Bitmap {
        val w = 1080
        val h = 1350
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val gold = 0xFFC9A227.toInt()
        val ink = 0xFF1C2B1F.toInt()
        c.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(), 0xFFFFFBEF.toInt(), 0xFFF3E6C4.toInt(), Shader.TileMode.CLAMP)
        })
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; color = gold; strokeWidth = 10f }
        c.drawRoundRect(RectF(40f, 40f, w - 40f, h - 40f), 36f, 36f, frame)
        frame.strokeWidth = 3f
        c.drawRoundRect(RectF(66f, 66f, w - 66f, h - 66f), 26f, 26f, frame)
        // Corner ornaments.
        val orn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = gold }
        listOf(110f to 110f, w - 110f to 110f, 110f to h - 110f, w - 110f to h - 110f).forEach { (x, y) ->
            c.save(); c.rotate(45f, x, y); c.drawRect(x - 16f, y - 16f, x + 16f, y + 16f, orn); c.restore()
        }

        val title = runCatching { ResourcesCompat.getFont(context, R.font.amiri_bold) }.getOrNull() ?: Typeface.DEFAULT_BOLD
        val quran = runCatching { ResourcesCompat.getFont(context, R.font.amiri_quran) }.getOrNull() ?: Typeface.SERIF
        fun center(text: String, y: Float, size: Float, color: Int, tf: Typeface) {
            c.drawText(text, w / 2f, y, TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = tf; textSize = size; this.color = color; textAlign = Paint.Align.CENTER })
        }
        center("شهادة ختم القرآن الكريم", 230f, 76f, ink, title)
        center("﴿ إِنَّ هَٰذَا ٱلۡقُرۡءَانَ يَهۡدِي لِلَّتِي هِيَ أَقۡوَمُ ﴾", 330f, 44f, gold, quran)
        center("تشهد «نور المرتل» بأنّ", 460f, 42f, ink, title)
        center(holderName.ifBlank { "القارئ المبارك" }, 560f, 70f, gold, title)
        center("قد أتمّ ${k.kind.arabicName}", 660f, 46f, ink, title)
        center("«${k.title}»", 730f, 40f, ink, title)

        val fmt = SimpleDateFormat("d / M / yyyy", Locale.US)
        val start = fmt.format(Date(k.startDay * 86_400_000L))
        val end = fmt.format(Date(k.finishedAt ?: System.currentTimeMillis()))
        val days = k.durationDays() ?: 1
        center("من ${ArabicText.toArabicDigits(start)} إلى ${ArabicText.toArabicDigits(end)} • في ${ar(days)} يوماً", 820f, 36f, ink, title)

        val dua = "اللهم ارحمني بالقرآن، واجعله لي إماماً ونوراً وهدىً ورحمة، اللهم ذكّرني منه ما نسيت، وعلّمني منه ما جهلت، وارزقني تلاوته آناء الليل وأطراف النهار"
        val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = title; textSize = 34f; color = ink; alpha = 210 }
        val layout = StaticLayout.Builder.obtain(dua, 0, dua.length, p, w - 260)
            .setAlignment(Layout.Alignment.ALIGN_CENTER).setTextDirection(TextDirectionHeuristics.RTL).setLineSpacing(10f, 1f).build()
        c.save(); c.translate(130f, 900f); layout.draw(c); c.restore()
        center("نور المرتل", h - 120f, 34f, gold, title)
        return bmp
    }

    fun share(context: Context, k: Khatmah, holderName: String) {
        val bmp = render(context, k, holderName)
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "khatmah.png")
        file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "الحمد لله، أتممت ${k.kind.arabicName} «${k.title}» في ${ar(k.durationDays() ?: 1)} يوماً 🤍")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "مشاركة شهادة الختم").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
