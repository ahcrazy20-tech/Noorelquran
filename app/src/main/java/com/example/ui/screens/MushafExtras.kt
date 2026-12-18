package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.highlights.HighlightColor
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.epochDayOf
import com.example.data.local.QuranStaticCatalog
import com.example.data.quran.QuranVerse
import com.example.domain.ArabicText
import com.example.speech.SpeechRecitationManager
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.NoorPalette
import com.example.ui.theme.QuranFontFamily
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// =====================================================================
// Recite to reveal: the memorisation test listens and unveils each ayah as it is recited.
// =====================================================================

/**
 * Listens continuously while the user recites the veiled page from memory. Each time the next
 * hidden ayah is recited well enough it is revealed, so the page "opens" under the reciter's
 * voice. Works with the on-device recogniser when offline (see [SpeechRecitationManager]).
 */
class PageRecitation(context: Context, private val scope: CoroutineScope) {
    var active by mutableStateOf(false)
        private set
    /** How much of the next hidden ayah was recited correctly so far, 0‥100. */
    var progress by mutableIntStateOf(0)
        private set
    /** The last few words heard, shown live under the bar. */
    var heard by mutableStateOf("")
        private set
    var level by mutableFloatStateOf(0f)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var revealedByVoice by mutableIntStateOf(0)
        private set

    private val speech = SpeechRecitationManager(context)
    private var target: () -> QuranVerse? = { null }
    private var onMatched: (QuranVerse) -> Unit = {}
    /** Finished utterances since the current target became the target. */
    private var finals = ""
    /** Words of the running utterance that belonged to an ayah already revealed. */
    private var utteranceSkip = 0
    private var lastPartialWords = 0

    fun start(target: () -> QuranVerse?, onMatched: (QuranVerse) -> Unit) {
        this.target = target
        this.onMatched = onMatched
        error = null
        revealedByVoice = 0
        finals = ""
        utteranceSkip = 0
        progress = 0
        heard = ""
        active = true
        listen()
    }

    fun stop() {
        active = false
        speech.stop()
        progress = 0
        level = 0f
        heard = ""
    }

    private fun listen() {
        if (!active) return
        utteranceSkip = 0
        lastPartialWords = 0
        speech.start(
            onPartial = { p ->
                val words = ArabicText.words(p)
                lastPartialWords = words.size
                evaluate((ArabicText.words(finals) + words.drop(utteranceSkip)).joinToString(" "))
            },
            onFinal = { f ->
                val words = ArabicText.words(f).drop(utteranceSkip)
                finals = (ArabicText.words(finals) + words).takeLast(MAX_WORDS).joinToString(" ")
                utteranceSkip = 0
                evaluate(finals)
                if (active) scope.launch { delay(150); listen() }
            },
            onError = { err ->
                error = err
                stop()
            },
            onLevel = { level = it },
            onErrorCode = { code ->
                val silent = code == android.speech.SpeechRecognizer.ERROR_NO_MATCH ||
                    code == android.speech.SpeechRecognizer.ERROR_SPEECH_TIMEOUT ||
                    code == android.speech.SpeechRecognizer.ERROR_RECOGNIZER_BUSY
                if (silent && active) scope.launch { delay(250); listen() }
                silent
            }
        )
    }

    private fun evaluate(spoken: String) {
        if (!active) return
        val t = target() ?: return stop()
        val expectedWords = ArabicText.words(t.text)
        val words = ArabicText.words(spoken)
        heard = words.takeLast(6).joinToString(" ")
        // Compare with the most recent words only, so earlier ayat don't count twice.
        val tail = words.takeLast(expectedWords.size + 6).joinToString(" ")
        val m = ArabicText.matchRecitation(t.text, tail)
        progress = m.accuracyPercent
        val reachedEnd = m.wordMatches.takeLast(2).any { it }
        val enough = m.accuracyPercent >= 80 || (m.accuracyPercent >= 65 && reachedEnd && expectedWords.size >= 4)
        if (enough) {
            onMatched(t)
            revealedByVoice++
            finals = ""
            utteranceSkip = lastPartialWords
            progress = 0
            heard = ""
            if (target() == null) stop()
        }
    }

    private companion object {
        const val MAX_WORDS = 120
    }
}

@Composable
internal fun RecitationStrip(rec: PageRecitation, palette: NoorPalette) {
    if (!rec.active && rec.error == null) return
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(palette.highlight.copy(alpha = 0.10f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        val err = rec.error
        if (err != null && !rec.active) {
            Text(err, style = MaterialTheme.typography.bodySmall, color = palette.error)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val pulse = (rec.level.coerceIn(0f, 10f) / 10f)
            Box(
                Modifier
                    .size((10 + pulse * 8).dp)
                    .clip(CircleShape)
                    .background(palette.error.copy(alpha = 0.85f))
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "سمّع من حفظك… الآية التالية ${arabicNumber(rec.progress)}٪",
                style = MaterialTheme.typography.labelMedium,
                color = palette.accent,
                modifier = Modifier.weight(1f)
            )
            if (rec.revealedByVoice > 0) {
                Text("✓ ${arabicNumber(rec.revealedByVoice)}", style = MaterialTheme.typography.labelMedium, color = palette.highlight)
            }
        }
        LinearProgressIndicator(
            progress = { rec.progress / 100f },
            color = palette.highlight,
            trackColor = palette.accent.copy(alpha = 0.15f),
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(4.dp).clip(RoundedCornerShape(2.dp))
        )
        if (rec.heard.isNotBlank()) {
            Text(
                "«${rec.heard}»",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp)
            )
        }
    }
}

// =====================================================================
// Highlighter pens
// =====================================================================

@Composable
internal fun HighlightPicker(current: HighlightColor?, palette: NoorPalette, onPick: (HighlightColor?) -> Unit) {
    Column(modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(
            current?.let { "مظلّلة بالـ${it.arabicName} • ${it.meaning}" } ?: "ظلّل الآية بقلم ملوّن",
            style = MaterialTheme.typography.labelMedium,
            color = palette.textSecondary
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            HighlightColor.entries.forEach { c ->
                val selected = c == current
                Box(
                    modifier = Modifier
                        .size(if (selected) 36.dp else 30.dp)
                        .clip(CircleShape)
                        .background(Color(c.argb))
                        .border(if (selected) 3.dp else 1.dp, if (selected) palette.text else palette.accent.copy(alpha = 0.4f), CircleShape)
                        .clickable { onPick(if (selected) null else c) },
                    contentAlignment = Alignment.Center
                ) { if (selected) Text("✓", color = Color.Black, fontWeight = FontWeight.Bold) }
            }
            if (current != null) {
                Text(
                    "إزالة",
                    color = palette.accent,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onPick(null) }.padding(6.dp)
                )
            }
        }
    }
}

/** "My highlights" tab of the index: every coloured ayah, filterable by colour. */
@Composable
internal fun HighlightsIndex(
    viewModel: NoorMainViewModel,
    highlights: Map<Int, HighlightColor>,
    palette: NoorPalette,
    onOpenVerse: (QuranVerse) -> Unit
) {
    var filter by remember { mutableStateOf<HighlightColor?>(null) }
    if (highlights.isEmpty()) {
        Text(
            "لسه ما ظلّلتش أي آية. اضغط على أي آية في المصحف واختار لون من «ظلّل الآية» — ذهبي لآيات تحبها، أخضر للمحفوظ، وردي للي محتاجة مراجعة…",
            style = MaterialTheme.typography.bodyMedium,
            color = palette.textSecondary,
            modifier = Modifier.padding(vertical = 16.dp)
        )
        Spacer(Modifier.height(200.dp))
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 6.dp)) {
        Text(
            "الكل ${arabicNumber(highlights.size)}",
            style = MaterialTheme.typography.labelMedium,
            color = if (filter == null) palette.accent else palette.textSecondary,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { filter = null }.padding(4.dp)
        )
        HighlightColor.entries.forEach { c ->
            val n = highlights.values.count { it == c }
            if (n > 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (filter == c) Color(c.argb).copy(alpha = 0.25f) else Color.Transparent)
                        .clickable { filter = if (filter == c) null else c }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(c.argb)))
                    Spacer(Modifier.width(4.dp))
                    Text(arabicNumber(n), style = MaterialTheme.typography.labelMedium, color = palette.text)
                }
            }
        }
    }
    val rows = remember(highlights, filter) {
        highlights.entries.filter { filter == null || it.value == filter }.sortedBy { it.key }
            .mapNotNull { (id, c) -> MushafIds.ref(id)?.let { (s, a) -> viewModel.verse(s, a)?.let { it to c } } }
    }
    LazyColumn(modifier = Modifier.heightIn(max = 520.dp)) {
        items(rows, key = { it.first.globalNumber }) { (v, c) ->
            val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == v.surah }?.nameArabic.orEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onOpenVerse(v) }
                    .padding(vertical = 8.dp, horizontal = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.width(6.dp).height(40.dp).clip(RoundedCornerShape(3.dp)).background(Color(c.argb)))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(v.text, fontFamily = QuranFontFamily, fontSize = 18.sp, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("$name ${arabicNumber(v.ayah)} • ${c.meaning}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
                Text("ص ${arabicNumber(v.page)}", style = MaterialTheme.typography.labelMedium, color = palette.accentMuted)
            }
        }
    }
}

// =====================================================================
// Tafsir of the whole page
// =====================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PageTafsirSheet(
    viewModel: NoorMainViewModel,
    palette: NoorPalette,
    page: Int,
    tafsirName: String,
    onOpenAyah: (QuranVerse) -> Unit,
    onDismiss: () -> Unit
) {
    val verses = remember(page) { viewModel.pageVerses(page) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = palette.surface) {
        Column(modifier = Modifier.padding(horizontal = 18.dp)) {
            Text("تفسير الصفحة ${arabicNumber(page)}", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.accent)
            Text(
                "$tafsirName • ${arabicNumber(verses.size)} آية — اضغط أي آية لخيارات أكثر",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary
            )
            LazyColumn(modifier = Modifier.heightIn(max = 640.dp).padding(top = 6.dp)) {
                items(verses, key = { it.globalNumber }) { v ->
                    val tafsir by produceState<String?>(initialValue = null, v.surah, v.ayah) { value = viewModel.tafsirFor(v.surah, v.ayah) ?: "" }
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(palette.card)
                            .clickable { onOpenAyah(v) }
                            .padding(12.dp)
                    ) {
                        val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == v.surah }?.nameArabic.orEmpty()
                        Text("$name • ${arabicNumber(v.ayah)}", style = MaterialTheme.typography.labelMedium, color = palette.accent)
                        Text(
                            v.text + " " + ArabicText.ayahMarker(v.ayah),
                            fontFamily = QuranFontFamily,
                            fontSize = 21.sp,
                            lineHeight = 38.sp,
                            color = palette.text,
                            textAlign = TextAlign.Justify,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        HorizontalDivider(color = palette.accent.copy(alpha = 0.15f), modifier = Modifier.padding(vertical = 6.dp))
                        when (val t = tafsir) {
                            null -> CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = palette.accent)
                            "" -> Text("التفسير يحتاج اتصالاً بالإنترنت أول مرة، أو نزّله كاملاً من الإعدادات.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                            else -> Text(t, style = MaterialTheme.typography.bodyMedium, color = palette.text)
                        }
                    }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }
}

// =====================================================================
// Today's wird on top of the mushaf
// =====================================================================

@Composable
internal fun WirdStrip(khatmat: List<Khatmah>, palette: NoorPalette, onOpenKhatmat: () -> Unit) {
    val k = khatmat.firstOrNull { !it.isFinished } ?: return
    val today = epochDayOf(System.currentTimeMillis())
    val target = k.todayTarget(today)
    val done = k.doneToday(today)
    if (target <= 0) return
    val reached = done >= target
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 3.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (reached) palette.highlight.copy(alpha = 0.12f) else palette.card)
            .clickable(onClick = onOpenKhatmat)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            if (reached) "أتممت ورد اليوم ✓" else "ورد اليوم",
            style = MaterialTheme.typography.labelMedium,
            color = if (reached) palette.highlight else palette.accent
        )
        Spacer(Modifier.width(8.dp))
        LinearProgressIndicator(
            progress = { (done.toFloat() / target).coerceIn(0f, 1f) },
            color = if (reached) palette.highlight else palette.accent,
            trackColor = palette.accent.copy(alpha = 0.15f),
            modifier = Modifier.weight(1f).height(5.dp).clip(RoundedCornerShape(3.dp))
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "${arabicNumber(done.coerceAtMost(target))}/${arabicNumber(target)} ص • ${k.title}",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(120.dp)
        )
    }
}
