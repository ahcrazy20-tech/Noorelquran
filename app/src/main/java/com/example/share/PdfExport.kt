package com.example.share

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.data.highlights.AyahHighlightStore
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.MUSHAF_PAGES
import com.example.data.khatmah.epochDayOf
import com.example.data.local.NoorLocalDatabase
import com.example.data.local.QuranStaticCatalog
import com.example.data.quran.QuranTextStore
import com.example.domain.ArabicText
import com.example.library.Reflection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A printable A4 PDF of the user's own work: the tadabbur notebook, highlighted ayat, bookmarks with
 * notes and a report of each khatmah. Arabic is laid out right-to-left with the app's fonts.
 */
object PdfExport {
    private const val W = 595
    private const val H = 842
    private const val M = 44

    private class Writer(val context: Context) {
        val doc = PdfDocument()
        var page: PdfDocument.Page? = null
        var y = 0f
        var number = 0
        val body: Typeface = ResourcesCompat.getFont(context, R.font.amiri_regular) ?: Typeface.SERIF
        val bold: Typeface = ResourcesCompat.getFont(context, R.font.amiri_bold) ?: Typeface.DEFAULT_BOLD
        val quran: Typeface = ResourcesCompat.getFont(context, R.font.uthmanic_hafs) ?: body
        val gold = Color.rgb(0xA6, 0x7C, 0x1A)
        val ink = Color.rgb(0x1E, 0x24, 0x22)
        val grey = Color.rgb(0x6B, 0x72, 0x70)

        fun newPage() {
            finishPage()
            number++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, number).create())
            val c = page!!.canvas
            val frame = Paint().apply { color = gold; style = Paint.Style.STROKE; strokeWidth = 1.2f }
            c.drawRect(18f, 18f, W - 18f, H - 18f, frame)
            val foot = TextPaint().apply { color = grey; textSize = 9f; typeface = body; isAntiAlias = true }
            c.drawText("نور المرتل — ${ArabicText.toArabicDigits(number.toString())}", W / 2f - 40f, H - 26f, foot)
            y = M.toFloat()
        }

        fun finishPage() { page?.let { doc.finishPage(it) }; page = null }

        fun text(s: String, size: Float, face: Typeface = body, color: Int = ink, center: Boolean = false, gapAfter: Float = 6f) {
            if (s.isBlank()) return
            val paint = TextPaint().apply { this.color = color; textSize = size; typeface = face; isAntiAlias = true }
            val width = W - 2 * M
            val layout = StaticLayout.Builder.obtain(s, 0, s.length, paint, width)
                .setAlignment(if (center) Layout.Alignment.ALIGN_CENTER else Layout.Alignment.ALIGN_NORMAL)
                .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
                .setLineSpacing(0f, if (face == quran) 1.25f else 1.1f)
                .build()
            // Split long texts across pages line by line.
            var line = 0
            while (line < layout.lineCount) {
                if (page == null || y + (layout.getLineBottom(line) - layout.getLineTop(line)) > H - M) newPage()
                val room = H - M - y
                var last = line
                while (last + 1 < layout.lineCount && layout.getLineBottom(last + 1) - layout.getLineTop(line) <= room) last++
                val c = page!!.canvas
                c.save()
                c.translate(M.toFloat(), y - layout.getLineTop(line))
                c.clipRect(0f, layout.getLineTop(line).toFloat(), width.toFloat(), layout.getLineBottom(last).toFloat())
                layout.draw(c)
                c.restore()
                y += layout.getLineBottom(last) - layout.getLineTop(line)
                line = last + 1
            }
            y += gapAfter
        }

        fun rule() {
            if (page == null || y + 12 > H - M) newPage()
            page!!.canvas.drawLine(M.toFloat(), y + 4, (W - M).toFloat(), y + 4, Paint().apply { color = gold; strokeWidth = 0.6f })
            y += 12f
        }

        fun heading(s: String) {
            if (page == null || y > H - M - 80) newPage()
            y += 6f
            text(s, 18f, bold, gold, gapAfter = 2f)
            rule()
        }
    }

    suspend fun build(context: Context, reflections: List<Reflection>, khatmat: List<Khatmah>): File = withContext(Dispatchers.IO) {
        val store = QuranTextStore.get(context).also { it.ensureLoaded() }
        fun surahName(n: Int) = QuranStaticCatalog.allSurahs.firstOrNull { it.number == n }?.nameArabic.orEmpty()
        fun d(n: Int) = ArabicText.toArabicDigits(n.toString())
        val w = Writer(context)
        val date = SimpleDateFormat("d MMMM yyyy", Locale("ar")).format(Date())

        w.newPage()
        w.y = 160f
        w.text("دفتري مع القرآن", 30f, w.bold, w.gold, center = true, gapAfter = 10f)
        w.text("التدبّر • الآيات المظللة • العلامات • تقرير الختمات", 14f, w.body, w.grey, center = true)
        w.text(date, 12f, w.body, w.grey, center = true, gapAfter = 30f)
        w.text("﴿كِتَابٌ أَنزَلْنَاهُ إِلَيْكَ مُبَارَكٌ لِّيَدَّبَّرُوا آيَاتِهِ وَلِيَتَذَكَّرَ أُولُو الْأَلْبَابِ﴾", 20f, w.quran, w.ink, center = true)

        // Khatmah report
        if (khatmat.isNotEmpty()) {
            w.newPage()
            w.heading("تقرير الختمات")
            val today = epochDayOf(System.currentTimeMillis())
            khatmat.sortedBy { it.isFinished }.forEach { k ->
                w.text("${k.title} — ${k.kind.arabicName}", 15f, w.bold)
                val status = if (k.isFinished) "مكتملة في ${d(k.durationDays() ?: 1)} يوماً" else "منجز ${d(k.done)} من ${d(MUSHAF_PAGES)} صفحة • متبقي ${d(k.daysLeft(today))} يوماً • ورد اليوم ${d(k.todayTarget(today))} صفحة"
                w.text(status, 12f)
                val juz = (1..30).map { j ->
                    val pages = store.juzStarts().getOrNull(j - 1)?.page?.let { start -> start until (store.juzStarts().getOrNull(j)?.page ?: (MUSHAF_PAGES + 1)) } ?: IntRange.EMPTY
                    j to (if (pages.isEmpty()) 0 else pages.count { k.hasPage(it) } * 100 / pages.count())
                }
                w.text("الأجزاء: " + juz.joinToString("  ") { (j, pct) -> "${d(j)}${if (pct >= 100) "✓" else if (pct > 0) "(${d(pct)}٪)" else ""}" }, 11f, color = w.grey)
                val days = k.log.entries.sortedBy { it.key }.takeLast(14)
                if (days.isNotEmpty()) w.text("آخر الأيام: " + days.joinToString(" • ") { "${d(it.value)} ص" }, 11f, color = w.grey)
                w.rule()
            }
        }

        // Tadabbur notebook
        if (reflections.isNotEmpty()) {
            w.newPage()
            w.heading("دفتر التدبّر (${d(reflections.size)})")
            reflections.sortedWith(compareBy({ it.surah }, { it.ayah }, { it.createdAt })).forEach { r ->
                w.text("سورة ${surahName(r.surah)} • الآية ${d(r.ayah)}", 13f, w.bold, w.gold, gapAfter = 2f)
                store.verse(r.surah, r.ayah)?.let { w.text("﴿${it.text}﴾", 15f, w.quran, gapAfter = 4f) }
                w.text(r.text, 12.5f)
                if (r.tags.isNotEmpty()) w.text(r.tags.joinToString("  ") { "#$it" }, 10.5f, color = w.grey)
                w.rule()
            }
        }

        // Highlights
        val highlights = AyahHighlightStore.get(context).highlights.value
        if (highlights.isNotEmpty()) {
            w.newPage()
            w.heading("الآيات المظللة (${d(highlights.size)})")
            highlights.entries.groupBy { it.value }.forEach { (color, entries) ->
                w.text("${color.arabicName} — ${color.meaning}", 13f, w.bold, gapAfter = 2f)
                entries.sortedBy { it.key }.forEach { e ->
                    store.verseByGlobal(e.key)?.let { v -> w.text("﴿${v.text}﴾ [${surahName(v.surah)}: ${d(v.ayah)}]", 13f, w.quran, gapAfter = 3f) }
                }
                w.rule()
            }
        }

        // Bookmarks
        val bookmarks = runCatching { NoorLocalDatabase.getInstance(context).noorDao().snapshotBookmarks() }.getOrDefault(emptyList())
        if (bookmarks.isNotEmpty()) {
            w.newPage()
            w.heading("العلامات والملاحظات (${d(bookmarks.size)})")
            bookmarks.sortedWith(compareBy({ it.surahNumber }, { it.ayahNumber })).forEach { b ->
                w.text("سورة ${b.surahName} • الآية ${d(b.ayahNumber.toInt())} • صفحة ${d(b.pageNumber.toInt())}", 12.5f, w.bold, gapAfter = 2f)
                if (b.note.isNotBlank()) w.text(b.note, 12f)
                w.rule()
            }
        }
        w.finishPage()
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "noor-notebook.pdf")
        file.outputStream().use { w.doc.writeTo(it) }
        w.doc.close()
        file
    }
}
