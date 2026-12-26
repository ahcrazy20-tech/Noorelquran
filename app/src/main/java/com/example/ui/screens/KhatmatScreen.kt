package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.MUSHAF_PAGES
import com.example.data.khatmah.epochDayOf
import com.example.share.KhatmahCertificate
import com.example.ui.components.NoorCard
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel

const val KHATM_DUA = "اللهم ارحمني بالقرآن، واجعله لي إماماً ونوراً وهدىً ورحمة. اللهم ذكّرني منه ما نسيت، وعلّمني منه ما جهلت، " +
    "وارزقني تلاوته آناء الليل وأطراف النهار، واجعله لي حجةً يا رب العالمين."

private fun holderName(context: Context) = context.getSharedPreferences("noor_khatmat", Context.MODE_PRIVATE).getString("holder", "").orEmpty()
private fun saveHolder(context: Context, name: String) = context.getSharedPreferences("noor_khatmat", Context.MODE_PRIVATE).edit().putString("holder", name).apply()

/** Parallel smart khatmat with auto-tracking, a deadline that re-plans itself, history, dua and certificate. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun KhatmatScreen(viewModel: NoorMainViewModel, onOpenMushaf: () -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val list by viewModel.khatmat.collectAsState()
    var showCreate by remember { mutableStateOf(false) }
    var certificateFor by remember { mutableStateOf<Khatmah?>(null) }
    val today = epochDayOf(System.currentTimeMillis())
    val active = list.filter { !it.isFinished }
    val juzStartPages = remember { viewModel.juzStarts().map { it.page } }
    val reciter by viewModel.selectedReciter.collectAsState()
    val finished = list.filter { it.isFinished }.sortedByDescending { it.finishedAt }
    val history = remember(list) { viewModel.khatmahHistory() }
    var correcting by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NoorCard(highlighted = true) {
                Text("ختماتي الذكية", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = palette.accent)
                Text(
                    "كل صفحة تقرؤها في المصحف أو تسمعها من القارئ أو تحفظها تُحسب تلقائياً في ختمتها. ولو فاتك يوم أو قرأت زيادة، ورد اليوم يتظبط لوحده عشان تختم في موعدك.",
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
                Button(
                    onClick = { showCreate = true },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    modifier = Modifier.padding(top = 8.dp).testTag("new_khatmah")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null)
                    Text(" ختمة جديدة")
                }
            }
        }
        if (active.isEmpty()) {
            item { Text("لا توجد ختمة جارية. ابدأ ختمة قراءة أو استماع أو حفظ، ويمكن تشغيلها معاً.", color = palette.textSecondary, modifier = Modifier.padding(4.dp)) }
        }
        items(active, key = { it.id }) { k ->
            val resume = remember(k.resumeSurah, k.resumeAyah, k.nextPage) { viewModel.resumeVerse(k) }
            ActiveKhatmahCard(k, today, palette,
                resumeText = resume?.let { r -> "تكمّل من: سورة ${com.example.data.local.QuranStaticCatalog.allSurahs.firstOrNull { it.number == r.surah }?.nameArabic.orEmpty()} • آية ${arabicNumber(r.ayah)} • صفحة ${arabicNumber(r.page)}" } ?: "تكمّل من صفحة ${arabicNumber(k.nextPage)}",
                onCorrect = { correcting = k.id },
                onContinue = { viewModel.resumeKhatmah(k); onOpenMushaf() },
                onAdvance = { viewModel.advanceKhatmah(k.id, it) },
                onDelete = { viewModel.deleteKhatmah(k.id) },
                onExtend = { viewModel.extendKhatmah(k.id, k.targetDay + 7) },
                juzStartPages = juzStartPages,
                onOpenPage = { p -> viewModel.openPage(p); onOpenMushaf() },
                reciterName = reciter.nameArabic,
                onStartWithSheikh = { viewModel.startKhatmahSession(k); onOpenMushaf() })
        }
        item {
            NoorCard {
                Text("سجل الختمات", style = MaterialTheme.typography.titleMedium, color = palette.accent)
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    StatBox(arabicNumber(history.finishedCount), "ختمة مكتملة", palette)
                    StatBox(history.fastestDays?.let { "${arabicNumber(it)} يوم" } ?: "—", "أسرع ختمة", palette)
                    StatBox(history.averageDays?.let { "${arabicNumber(it)} يوم" } ?: "—", "متوسط المدة", palette)
                    StatBox(if (history.finishedCount == 0) "—" else com.example.domain.ArabicText.toArabicDigits(String.format(java.util.Locale.US, "%.1f", history.perYear)), "ختمة في السنة", palette)
                }
                finished.forEach { k ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${k.title} • ${k.kind.arabicName}", color = palette.text, style = MaterialTheme.typography.titleSmall)
                            Text("في ${arabicNumber(k.durationDays() ?: 1)} يوماً", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                        }
                        IconButton(onClick = { certificateFor = k }) { Icon(Icons.Default.Share, contentDescription = "شهادة الختم", tint = palette.accent) }
                    }
                }
            }
        }
        item {
            NoorCard {
                Text("دعاء ختم القرآن", style = MaterialTheme.typography.titleMedium, color = palette.accent)
                Text(KHATM_DUA, fontFamily = AmiriFontFamily, fontSize = 19.sp, color = palette.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp))
                Text(
                    "دعاء مأثور عن السلف وليس بصيغة مخصوصة. وكان أنس بن مالك رضي الله عنه إذا ختم القرآن جمع أهله ودعا (رواه الدارمي).",
                    color = palette.textSecondary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
    }

    correcting?.let { id ->
        list.firstOrNull { it.id == id }?.let { k ->
            KhatmahCorrectionDialog(k, juzStartPages, palette,
                canUndo = viewModel.canUndoKhatmah(),
                onSet = { from, to, done -> viewModel.setKhatmahPages(k.id, from, to, done) },
                onUndo = { viewModel.undoKhatmahCorrection() },
                onDismiss = { correcting = null })
        }
    }
    if (showCreate) CreateSmartKhatmahDialog(palette, onDismiss = { showCreate = false }) { title, kind, days ->
        viewModel.createKhatmah(title, kind, days); showCreate = false
    }
    certificateFor?.let { k ->
        CertificateDialog(k, palette, onDismiss = { certificateFor = null }) { name ->
            saveHolder(context, name)
            KhatmahCertificate.share(context, k, name)
            certificateFor = null
        }
    }
}

@Composable
private fun StatBox(value: String, label: String, palette: NoorPalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = palette.accent, style = MaterialTheme.typography.titleMedium)
        Text(label, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ActiveKhatmahCard(k: Khatmah, today: Long, palette: NoorPalette, resumeText: String, onCorrect: () -> Unit, onContinue: () -> Unit, onAdvance: (Int) -> Unit, onDelete: () -> Unit, onExtend: () -> Unit, juzStartPages: List<Int>, onOpenPage: (Int) -> Unit, reciterName: String, onStartWithSheikh: () -> Unit) {
    var showInsights by remember(k.id) { mutableStateOf(true) }
    val target = k.todayTarget(today)
    val doneToday = k.doneToday(today)
    val ahead = k.aheadBy(today)
    val accent = palette.accent
    val track = palette.accent.copy(alpha = 0.12f)
    NoorCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(k.title, style = MaterialTheme.typography.titleMedium, color = palette.text)
                Text("${k.kind.arabicName} • باقي ${arabicNumber(k.daysLeft(today))} يوم", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
            }
            IconButton(onClick = onDelete) { Icon(Icons.Default.Delete, contentDescription = "حذف", tint = palette.textSecondary) }
        }
        LinearProgressIndicator(progress = { k.done / MUSHAF_PAGES.toFloat() }, color = accent, trackColor = track, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        Text("${arabicNumber(k.done)} من ${arabicNumber(MUSHAF_PAGES)} صفحة", color = palette.text, style = MaterialTheme.typography.labelMedium)
        // 604-page strip: every page that's been covered lights up.
        Canvas(modifier = Modifier.fillMaxWidth().height(22.dp).padding(top = 4.dp).clip(RoundedCornerShape(6.dp))) {
            val cols = 151
            val cell = size.width / cols
            val rowH = size.height / 4
            for (i in 0 until MUSHAF_PAGES) {
                val col = cols - 1 - (i % cols) // right-to-left
                val row = i / cols
                drawRect(if (k.pages[i] == '1') accent else track, Offset(col * cell, row * rowH), Size(cell * 0.9f, rowH * 0.85f))
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        val todayLine = if (doneToday >= target) "✅ أنجزت ورد اليوم (${arabicNumber(doneToday)} صفحة)" else "ورد اليوم: ${arabicNumber(doneToday)} / ${arabicNumber(target)} صفحة — ${k.kind.verb} من صفحة ${arabicNumber(k.nextPage)}"
        Text(todayLine, color = palette.text, style = MaterialTheme.typography.bodyMedium)
        Text("📍 $resumeText", color = palette.accent, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 2.dp))
        Text(
            when {
                ahead > 2 -> "متقدم عن خطتك بـ ${arabicNumber(ahead)} صفحة، بارك الله فيك"
                ahead < -2 -> "متأخر ${arabicNumber(-ahead)} صفحة، ورد اليوم زاد شوية عشان تلحق موعدك"
                else -> "ماشي على الخطة تمام"
            },
            color = if (ahead < -2) palette.highlight else palette.textSecondary,
            style = MaterialTheme.typography.bodySmall
        )
        // The heart of the khatmah: the sheikh recites today's wird on the mushaf page while you read along.
        Button(
            onClick = onStartWithSheikh,
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).heightIn(min = 64.dp).testTag("khatmah_with_sheikh")
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (doneToday >= target) "  اقرأ صفحات زيادة مع الشيخ" else "  ابدأ ورد اليوم مع الشيخ", fontWeight = FontWeight.Bold)
                Text("بصوت $reciterName • الصفحة بتقلب لوحدها", style = MaterialTheme.typography.labelSmall)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
            OutlinedButton(onClick = onContinue) { Text(if (k.kind == KhatmahKind.LISTENING) "كمّل من آخر آية" else "كمّل لوحدي من آخر آية", color = palette.accent) }
            OutlinedButton(onClick = onCorrect) { Text("✏️ تصحيح الصفحات", color = palette.accent) }
            OutlinedButton(onClick = { onAdvance(1) }) { Text("+ صفحة", color = palette.accent) }
            OutlinedButton(onClick = { onAdvance(20) }) { Text("+ جزء", color = palette.accent) }
            if (ahead < -20) TextButton(onClick = onExtend) { Text("مدّ الموعد أسبوع", color = palette.accent) }
            TextButton(onClick = { showInsights = !showInsights }) {
                Text(if (showInsights) "إخفاء خريطة الختمة" else "📊 خريطة الختمة والإحصاءات", color = palette.accent)
            }
        }
        if (showInsights) KhatmahInsights(k, today, palette, juzStartPages, onOpenPage)
    }
}

@Composable
private fun CreateSmartKhatmahDialog(palette: NoorPalette, onDismiss: () -> Unit, onCreate: (String, KhatmahKind, Int) -> Unit) {
    var title by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf(KhatmahKind.READING) }
    var days by remember { mutableFloatStateOf(30f) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("ختمة جديدة", fontFamily = AmiriFontFamily, color = palette.accent) },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it.take(60) }, placeholder = { Text("اسم الختمة (اختياري)") }, colors = noorFieldColors(palette), singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
                    KhatmahKind.entries.forEach { k ->
                        FilterChip(
                            selected = kind == k, onClick = { kind = k },
                            label = { Text(k.arabicName.removePrefix("ختمة ")) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent)
                        )
                    }
                }
                val d = days.toInt()
                Text("الختم خلال ${arabicNumber(d)} يوم (≈ ${arabicNumber((MUSHAF_PAGES + d - 1) / d)} صفحة يومياً)", color = palette.text, modifier = Modifier.padding(top = 8.dp))
                Slider(value = days, onValueChange = { days = it }, valueRange = 3f..365f, colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 15, 30, 60, 120).forEach { n -> TextButton(onClick = { days = n.toFloat() }) { Text(arabicNumber(n), color = palette.accent) } }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(title, kind, days.toInt()) }) { Text("ابدأ", color = palette.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = palette.textSecondary) } }
    )
}

@Composable
private fun CertificateDialog(k: Khatmah, palette: NoorPalette, onDismiss: () -> Unit, onShare: (String) -> Unit) {
    val context = LocalContext.current
    var name by remember { mutableStateOf(holderName(context)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("شهادة ختم «${k.title}»", fontFamily = AmiriFontFamily, color = palette.accent) },
        text = {
            Column {
                Text("الاسم الذي يظهر في الشهادة:", color = palette.text)
                OutlinedTextField(value = name, onValueChange = { name = it.take(40) }, singleLine = true, colors = noorFieldColors(palette))
            }
        },
        confirmButton = { TextButton(onClick = { onShare(name.trim()) }) { Text("مشاركة الشهادة", color = palette.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = palette.textSecondary) } }
    )
}

/** Celebration shown the moment a khatmah is completed. */
@Composable
fun KhatmahCompletedDialog(k: Khatmah, palette: NoorPalette, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var askName by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("🎉 مبارك! أتممت ${k.kind.arabicName}", fontFamily = AmiriFontFamily, color = palette.accent) },
        text = {
            Column {
                Text("«${k.title}» في ${arabicNumber(k.durationDays() ?: 1)} يوماً. تقبّل الله منك.", color = palette.text)
                Text(KHATM_DUA, fontFamily = AmiriFontFamily, fontSize = 18.sp, color = palette.text, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp)
                    .border(1.dp, palette.accent.copy(alpha = 0.3f), RoundedCornerShape(12.dp)).padding(10.dp))
            }
        },
        confirmButton = { TextButton(onClick = { askName = true }) { Text("شهادة الختم", color = palette.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("الحمد لله", color = palette.textSecondary) } }
    )
    if (askName) CertificateDialog(k, palette, onDismiss = { askName = false; onDismiss() }) { name ->
        saveHolder(context, name)
        KhatmahCertificate.share(context, k, name)
        askName = false
        onDismiss()
    }
}

/** Small summary card for the Tarteel screen. */
@Composable
fun KhatmatSummaryCard(viewModel: NoorMainViewModel, palette: NoorPalette, onOpenKhatmat: () -> Unit) {
    val list by viewModel.khatmat.collectAsState()
    val today = epochDayOf(System.currentTimeMillis())
    val active = list.filter { !it.isFinished }
    NoorCard(highlighted = true) {
        Text("ختماتي", style = MaterialTheme.typography.titleMedium, color = palette.accent)
        if (active.isEmpty()) {
            Text("ابدأ ختمة قراءة أو استماع أو حفظ، والتقدم يتسجل تلقائياً", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
        active.take(3).forEach { k ->
            Text("${k.title}: ${arabicNumber(k.done)}/٦٠٤ • ورد اليوم ${arabicNumber(k.doneToday(today))}/${arabicNumber(k.todayTarget(today))}", color = palette.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
        }
        Spacer(modifier = Modifier.width(1.dp))
        Button(onClick = onOpenKhatmat, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background), modifier = Modifier.padding(top = 8.dp).testTag("open_khatmat")) {
            Text("افتح ختماتي")
        }
    }
}
