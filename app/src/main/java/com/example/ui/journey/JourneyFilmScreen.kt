package com.example.ui.journey

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.i18n.Text
import com.example.journey.JourneyFilm
import com.example.journey.JourneyPainter
import com.example.journey.JourneyViewModel
import com.example.journey.Span
import com.example.studio.Caption
import com.example.studio.StudioState
import com.example.studio.VideoFormat
import com.example.ui.components.ReciterPicker
import com.example.ui.daily.Choice
import com.example.ui.daily.Choices
import com.example.ui.daily.DailyPage
import com.example.ui.daily.surahName
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.screens.clockText
import com.example.ui.studio.FilmView
import com.example.ui.studio.Player
import com.example.ui.studio.shareVideo
import com.example.ui.theme.LocalNoorPalette

/** The user's own way with the Quran, as a film. */
@Composable
fun JourneyFilmScreen(model: JourneyViewModel = viewModel()) {
    val palette = LocalNoorPalette.current
    val choice by model.choice.collectAsState()
    val journey by model.journey.collectAsState()
    val film by model.film.collectAsState()
    val reciter by model.reciter.collectAsState()
    val problem by model.problem.collectAsState()
    val state by model.state.collectAsState()
    // The logs may have grown since the page was last open.
    LaunchedEffect(Unit) { if (model.state.value is StudioState.Idle || model.state.value is StudioState.Failed) model.load() }
    val view = LocalView.current
    val working = state is StudioState.Working
    DisposableEffect(working) { view.keepScreenOn = working; onDispose { view.keepScreenOn = false } }

    DailyPage(palette) {
        val j = journey
        if (j != null && j.isEmpty) {
            Panel(palette, Modifier.testTag("journey_empty"), highlighted = true) {
                Title("الفيلم مستني أول صفحة", palette)
                Label(
                    if (choice.span == Span.ALL) "اقرا صفحة من المصحف أو اسمع سورة، وارجع هنا تلاقي رحلتك ابتدت." else "مفيش حاجة متسجّلة في المدة دي. جرّب «من أول يوم».",
                    palette, Modifier.padding(top = 4.dp)
                )
            }
        } else {
            val done = state as? StudioState.Done
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val shape = RoundedCornerShape(22.dp)
                val frame = Modifier
                    .then(if (choice.format == VideoFormat.WIDE) Modifier.fillMaxWidth() else Modifier.height(460.dp))
                    .aspectRatio(choice.format.width / choice.format.height.toFloat())
                    .clip(shape).border(1.dp, palette.accent.copy(alpha = 0.4f), shape).testTag("journey_preview")
                val f = film
                when {
                    done != null -> Player(done.file, frame)
                    // The phone gives all its strength to the film being saved.
                    working -> Box(frame, contentAlignment = Alignment.Center) { Text("🌠", style = MaterialTheme.typography.displayMedium) }
                    f != null -> Preview(model, f, frame)
                    else -> Box(frame, contentAlignment = Alignment.Center) { Label(if (problem == null) "بجمع رحلتك…" else "", palette) }
                }
            }
            when (val s = state) {
                is StudioState.Working -> Panel(palette, highlighted = true) {
                    Title("${s.stage}… ${ar((s.progress * 100).toInt())}٪", palette)
                    LinearProgressIndicator(progress = { s.progress }, color = palette.accent, trackColor = palette.accent.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                    Label("سيب البرنامج مفتوح لحد ما يخلص.", palette)
                    BigAction("إلغاء", palette, Modifier.fillMaxWidth().padding(top = 8.dp), filled = false) { model.cancel() }
                }
                is StudioState.Done -> Panel(palette, highlighted = true) {
                    Title("فيلمك جاهز 🎉", palette)
                    Label(
                        if (s.inGallery) "اتحفظ في المعرض في مجلد NoorAlMurattil. مدته ${ar(s.seconds)} ثانية، ومن غير علامة مائية." else "مدته ${ar(s.seconds)} ثانية. ابعته دلوقتي عشان تحتفظ بيه.",
                        palette, Modifier.padding(vertical = 4.dp)
                    )
                    val context = LocalContext.current
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        BigAction("مشاركة", palette, Modifier.weight(1f)) { shareVideo(context, s.file) }
                        BigAction("فيلم تاني", palette, Modifier.weight(1f), filled = false) { model.dismiss() }
                    }
                }
                else -> {
                    (s as? StudioState.Failed)?.let { Text(it.message, color = palette.error, style = MaterialTheme.typography.bodyMedium) }
                    problem?.let {
                        Text(it, color = palette.error, style = MaterialTheme.typography.bodyMedium)
                        BigAction("جرّب تاني", palette, Modifier.fillMaxWidth(), filled = false) { model.load() }
                    }
                    film?.let { f ->
                        BigAction("احفظ الفيلم بالصوت • ${clockText(f.lengthMs)}", palette, Modifier.fillMaxWidth().testTag("journey_export")) { model.export() }
                        Label("المعاينة من غير صوت. صوت الشيخ بيتركّب والفيلم بيتحفظ.", palette)
                    }
                }
            }
        }

        if (!working) {
            Panel(palette) {
                Title("الرحلة", palette)
                Choices(Span.entries.map { it to it.arabicName }, { it == choice.span }, palette) { s -> model.update { it.copy(span = s, surah = null) } }
                if (j != null && !j.isEmpty) {
                    val surahs = model.surahs(j, reciter)
                    if (surahs.size > 1) {
                        Title("سورة النهاية", palette, Modifier.padding(top = 6.dp))
                        Label("السور اللي عشت معاها أيام أكتر", palette)
                        Choices(surahs.map { it to surahName(it) }, { it == film?.surah }, palette) { s -> model.update { it.copy(surah = s) } }
                    }
                    Title("القارئ", palette, Modifier.padding(top = 6.dp))
                    var picking by remember { mutableStateOf(false) }
                    Choice("${reciter.nameArabic}  ▾", false, palette, Modifier.fillMaxWidth().padding(vertical = 8.dp)) { picking = true }
                    if (picking) ReciterPicker(reciter.id, onDismiss = { picking = false }) { r -> picking = false; model.update { it.copy(reciterId = r.id) } }
                    Title("الشكل", palette)
                    Choices(listOf(VideoFormat.TALL, VideoFormat.WIDE).map { it to "${it.arabicName} (${it.use})" }, { it == choice.format }, palette) { f -> model.update { it.copy(format = f) } }
                }
            }
            Panel(palette) {
                Title("🔒 بياناتك على موبايلك", palette)
                Label("الأرقام من سجل قرايتك وسماعك وحفظك، والفيلم بيتعمل هنا على الموبايل. محدش بيشوفه إلا لو انت بعته.", palette, Modifier.padding(top = 4.dp))
                Label("وقت السماع بدأ يتحسب مع أول نسخة فيها الفيلم، فاللي سمعته قبلها مش محسوب.", palette, Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun Preview(model: JourneyViewModel, film: JourneyFilm, modifier: Modifier) {
    val made = remember(film) { arrayOfNulls<Pair<Pair<Int, Int>, JourneyPainter>>(1) }
    androidx.compose.runtime.key(film) {
        FilmView(
            null, Caption(), false, modifier, lookAt = film::look,
            over = { c, w, h, ms ->
                val painter = made[0]?.takeIf { it.first == (w to h) }?.second ?: model.painter(film, w, h).also { made[0] = (w to h) to it }
                painter.draw(c, ms)
            }
        ) { t -> t % film.lengthMs }
    }
}
