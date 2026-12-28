package com.example.shots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.KhatmahKind
import com.example.data.remote.SurahTimings
import com.example.data.remote.VerseTiming
import com.example.data.stats.Heard
import com.example.i18n.Language
import com.example.i18n.Tongue
import com.example.i18n.say
import com.example.journey.Journey
import com.example.journey.JourneyCaptions
import com.example.journey.JourneyFilm
import com.example.journey.JourneyPainter
import com.example.journey.Records
import com.example.journey.Span
import com.example.mushaf.Quran
import com.example.studio.AyahTimeline
import com.example.studio.Caption
import com.example.studio.SceneRenderer
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders the moments of the journey film with real Skia to build/journey-shots (visual check, not part of the smoke run). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class)
class JourneyShots {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val today = 20_000L

    private fun line(surah: Int, from: Int, to: Int, ayahMs: Long, letters: Int) = AyahTimeline.build(
        SurahTimings(7, surah, "https://x/1.mp3", 300 * ayahMs, Quran.ayahsOfSurah(context, surah).map { VerseTiming(it.number, (it.number - 1) * ayahMs, it.number * ayahMs, LongArray(0)) }),
        from, Quran.ayahsOfSurah(context, surah).filter { it.number in from..to }.map { it.text }, letters
    )!!

    @Test
    fun render() {
        val records = Records(
            pageDays = (0L..70L).filter { it % 9 != 4L }.associate { d -> today - d to setOf((d * 7 % 604 + 1).toInt(), (d * 7 % 604 + 2).toInt()) },
            opened = (1..240).toSet(),
            heard = (0L..40L).map { Heard(today - it, if (it % 3 == 0L) 2 else 18, "a", 23 * 60_000L) },
            hifz = (582..604).toSet(),
            khatmat = listOf(Khatmah("k", "", KhatmahKind.LISTENING, today - 60, today, finishedAt = (today - 5) * 86_400_000L))
        )
        val journey = Journey.of(records, Span.ALL, today) { listOf(18) }
        val out = File("build/journey-shots").apply { mkdirs() }
        for ((name, w, h) in listOf(Triple("wide_ar", 960, 540), Triple("wide_en", 960, 540), Triple("tall_en", 540, 960))) {
            Tongue.set(context, if (name.endsWith("en")) Language.ENGLISH else Language.ARABIC)
            val letters = if (w > h) 80 else 62
            val film = JourneyFilm(journey, 18, line(10, 57, 58, 16_000, letters), line(18, 1, 3, 9_000, letters))
            val painter = JourneyPainter(
                context, film,
                JourneyCaptions(say("سورة يونس"), Caption(say("سورة الكهف"), say("بصوت مشاري راشد العفاسي")), "مشاري راشد العفاسي", "سورة الكهف") { "٣٠ أكتوبر ٢٠٢٦" },
                w, h, true
            )
            film.shots.forEachIndexed { i, shot ->
                val ms = shot.startMs + shot.lengthMs * 7 / 10
                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                SceneRenderer(film.look(ms).world.instead, w, h).draw(Canvas(b), ms)
                painter.draw(Canvas(b), ms)
                File(out, "${name}_$i.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        Tongue.set(context, Language.ARABIC)
    }
}
