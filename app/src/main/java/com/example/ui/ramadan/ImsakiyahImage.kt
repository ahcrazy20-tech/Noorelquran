package com.example.ui.ramadan

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.domain.Prayer
import com.example.ramadan.ImsakiyahRow
import com.example.ramadan.RamadanInfo
import com.example.ui.deep.ar
import java.io.File

/** The month's times as one tall picture for sharing. */
object ImsakiyahImage {
    private const val W = 1080
    private const val ROW = 58f
    private const val TOP = 330f

    fun render(context: Context, info: RamadanInfo, rows: List<ImsakiyahRow>, place: String): Bitmap {
        val h = (TOP + ROW * (rows.size + 1) + 130).toInt()
        val b = Bitmap.createBitmap(W, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(0xFF0B1433.toInt(), 0xFF1D1B45.toInt(), 0xFF3B2550.toInt()), null, Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, W.toFloat(), h.toFloat(), p)
        p.shader = null
        fun font(id: Int) = runCatching { ResourcesCompat.getFont(context, id) }.getOrNull() ?: Typeface.DEFAULT
        val amiri = font(R.font.amiri_bold)
        val cairo = font(R.font.cairo_semibold)
        val gold = 0xFFEBC766.toInt()
        p.textAlign = Paint.Align.CENTER
        fun text(s: String, x: Float, y: Float, size: Float, color: Int, face: Typeface = cairo) { p.typeface = face; p.textSize = size; p.color = color; c.drawText(s, x, y, p) }
        text("إمساكية رمضان ${ar(info.hijriYear)}", W / 2f, 120f, 74f, gold, amiri)
        text(place, W / 2f, 190f, 40f, 0xFFFFFFFF.toInt())
        text("المتوقع ${weekDay(info.firstNoon)} ${shortDate(info.firstNoon)}، والمؤكد بعد رؤية الهلال", W / 2f, 245f, 28f, 0xCCFFFFFF.toInt())
        val prayers = listOf(Prayer.FAJR, Prayer.SUNRISE, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        // Right to left: the day first.
        val xs = listOf(960f, 790f) + prayers.indices.map { 650f - it * 112f }
        (listOf("رمضان", "التاريخ") + prayers.map { it.arabicName }).forEachIndexed { i, s -> text(s, xs[i], TOP, 30f, gold) }
        rows.forEachIndexed { i, r ->
            val y = TOP + ROW * (i + 1)
            if (i % 2 == 0) { p.color = 0x14FFFFFF; c.drawRoundRect(34f, y - 40f, W - 34f, y + 16f, 14f, 14f, p) }
            text("${ar(r.day)} ${weekDay(r.noon)}", xs[0], y, 27f, 0xFFFFFFFF.toInt())
            text(shortDate(r.noon), xs[1], y, 27f, 0xD9FFFFFF.toInt())
            prayers.forEachIndexed { k, pr ->
                text(short(r.times.minutes.getValue(pr)), xs[k + 2], y, 29f, if (pr == Prayer.FAJR || pr == Prayer.MAGHRIB) gold else 0xFFFFFFFF.toInt())
            }
        }
        text("نور المرتل", W / 2f, h - 46f, 32f, 0x99FFFFFF.toInt(), amiri)
        return b
    }

    fun share(context: Context, info: RamadanInfo, rows: List<ImsakiyahRow>, place: String) {
        val file = File(File(context.cacheDir, "shared").apply { mkdirs() }, "imsakiyah.png")
        val b = render(context, info, rows, place)
        file.outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        b.recycle()
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).setType("image/png").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(send, "مشاركة الإمساكية").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
