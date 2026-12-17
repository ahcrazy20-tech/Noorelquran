package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.model.KhatmahPlan
import com.example.domain.ArabicText
import com.example.ui.components.NoorCard
import com.example.ui.components.Pill
import com.example.ui.components.SectionHeader
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.theme.QuranFontFamily
import com.example.ui.viewmodel.FirestoreListState
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.ui.viewmodel.SELF_REPORTED_ACCURACY
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

private const val MUSHAF_PAGES = 604

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TarteelAndKhatmahScreen(viewModel: NoorMainViewModel, onOpenMushaf: () -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val surah by viewModel.selectedSurah.collectAsState()
    val ayahs by viewModel.ayahs.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val isListening by viewModel.isListeningMic.collectAsState()
    val transcript by viewModel.liveSpokenTranscript.collectAsState()
    val match by viewModel.lastRecitationMatch.collectAsState()
    val micLevel by viewModel.micLevel.collectAsState()
    val hideWords by viewModel.hideWordsForMemorization.collectAsState()
    val shadowing by viewModel.shadowingModeEnabled.collectAsState()
    val plansState by viewModel.khatmahPlansState.collectAsState()
    val sessionsState by viewModel.recitationSessionsState.collectAsState()

    var ayahIndex by remember(surah.number) {
        mutableIntStateOf(if (settings.lastSurah == surah.number) (settings.lastAyah - 1).coerceAtLeast(0) else 0)
    }
    val target = ayahs.getOrNull(ayahIndex.coerceIn(0, (ayahs.size - 1).coerceAtLeast(0)))
    var showCreateDialog by remember { mutableStateOf(false) }

    LaunchedEffect(ayahIndex, surah.number) { viewModel.resetRecitationResult() }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) target?.let(viewModel::startLiveVoiceRecitation)
        else viewModel.showMessage("نحتاج إذن الميكروفون لتسميع تلاوتك — لا يتم حفظ أو إرسال أي تسجيل صوتي")
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ===================== Memorization & follow-along =====================
        item { HifzCardSection(viewModel, palette) }
        item { FollowAlongSection(viewModel, palette) }

        // ===================== Recitation practice =====================
        item {
            NoorCard(highlighted = isListening) {
                SectionHeader(
                    title = "التسميع الصوتي",
                    subtitle = "سورة ${surah.nameArabic} • اقرأ الآية وسيتم مقارنة كل كلمة",
                    icon = Icons.Default.RecordVoiceOver
                ) {
                    IconButton(onClick = viewModel::toggleHideWordsForMemorization) {
                        Icon(
                            if (hideWords) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (hideWords) "إظهار الكلمات" else "إخفاء الكلمات للحفظ",
                            tint = palette.accent
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                if (target == null) {
                    CircularProgressIndicator(color = palette.accent)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (ayahIndex > 0) ayahIndex-- }, enabled = ayahIndex > 0) {
                            Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = "الآية السابقة", tint = palette.accent)
                        }
                        Text(
                            "الآية ${arabicNumber(target.numberInSurah)} من ${arabicNumber(ayahs.size)}",
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.text,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { if (ayahIndex < ayahs.size - 1) ayahIndex++ }, enabled = ayahIndex < ayahs.size - 1) {
                            Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = "الآية التالية", tint = palette.accent)
                        }
                    }

                    // Word-by-word view: green = recited correctly, hidden words reveal as you recite.
                    val words = remember(target) { ArabicText.words(target.textUthmani) }
                    FlowRow(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(palette.surface)
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        words.forEachIndexed { i, w ->
                            val ok = match?.wordMatches?.getOrNull(i) == true
                            val attempted = match != null
                            val hidden = hideWords && !ok && i > 0
                            Text(
                                text = if (hidden) "•••" else w,
                                fontFamily = QuranFontFamily,
                                fontSize = 24.sp,
                                color = when {
                                    ok -> palette.highlight
                                    attempted && !isListening -> palette.error
                                    hidden -> palette.textSecondary
                                    else -> palette.text
                                }
                            )
                        }
                        Text(ArabicText.ayahMarker(target.numberInSurah), fontFamily = QuranFontFamily, fontSize = 24.sp, color = palette.accent)
                    }

                    Spacer(modifier = Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        MicButton(
                            listening = isListening,
                            level = micLevel,
                            palette = palette,
                            onClick = {
                                if (isListening) viewModel.stopLiveVoiceRecitation()
                                else if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                    viewModel.startLiveVoiceRecitation(target)
                                } else {
                                    micPermission.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            }
                        )
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                when {
                                    isListening -> "أستمع إليك الآن…"
                                    match != null -> "نتيجة التسميع"
                                    else -> "اضغط على الميكروفون واقرأ الآية"
                                },
                                style = MaterialTheme.typography.titleSmall,
                                color = palette.accent
                            )
                            if (transcript.isNotBlank()) {
                                Text(transcript, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, maxLines = 2)
                            }
                        }
                        match?.let { AccuracyRing(it.accuracyPercent, palette) }
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = { viewModel.playAyah(target) }) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Text(" استمع للشيخ", color = palette.accent)
                        }
                        OutlinedButton(onClick = { viewModel.markAyahReadBySelf(target); viewModel.showMessage("سُجّلت قراءتك — بارك الله فيك") }) {
                            Icon(Icons.Default.Check, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                            Text(" قرأتها بنفسي", color = palette.accent)
                        }
                        if ((match?.accuracyPercent ?: 0) >= 80 && ayahIndex < ayahs.size - 1) {
                            Button(
                                onClick = { ayahIndex++ },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.highlight, contentColor = palette.background)
                            ) { Text("الآية التالية") }
                        }
                    }
                    Text(
                        "التعرف على الكلام يتم عبر خدمة Google على جهازك، والنتيجة تقريبية لمساعدتك على الحفظ وليست حكماً على التجويد.",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }

        // ===================== Shadowing =====================
        item {
            NoorCard(highlighted = shadowing) {
                SectionHeader(
                    title = "الترديد خلف الشيخ",
                    subtitle = "يتوقف الشيخ بعد كل آية لتردّدها، ثم تكمل بضغطة",
                    icon = Icons.Default.GraphicEq
                ) {
                    androidx.compose.material3.Switch(
                        checked = shadowing,
                        onCheckedChange = { viewModel.toggleShadowingMode() },
                        colors = androidx.compose.material3.SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("تكرار كل آية: ${arabicNumber(settings.ayahRepeatCount)} ${if (settings.ayahRepeatCount == 1) "مرة" else "مرات"}", color = palette.text, style = MaterialTheme.typography.bodyMedium)
                Slider(
                    value = settings.ayahRepeatCount.toFloat(),
                    onValueChange = { viewModel.setRepeatCount(it.toInt()) },
                    valueRange = 1f..10f,
                    steps = 8,
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                )
                Button(
                    onClick = { viewModel.playFullSurah(target?.numberInSurah ?: 1) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                    Text(" ابدأ من الآية ${arabicNumber(target?.numberInSurah ?: 1)}")
                }
            }
        }

        // ===================== Khatmah =====================
        item {
            SectionHeader(title = "ختماتي", subtitle = "خطة يومية بعدد الصفحات حتى تتم الختمة", icon = Icons.Default.AutoStories) {
                TextButton(onClick = { showCreateDialog = true }, modifier = Modifier.testTag("create_khatmah")) {
                    Icon(Icons.Default.Add, contentDescription = null, tint = palette.accent)
                    Text("ختمة جديدة", color = palette.accent)
                }
            }
        }
        when (val s = plansState) {
            is FirestoreListState.Loading -> item { CircularProgressIndicator(color = palette.accent) }
            is FirestoreListState.Error -> item { Text(s.message, color = palette.error) }
            is FirestoreListState.Success -> {
                if (s.items.isEmpty()) {
                    item {
                        NoorCard {
                            Text("لم تبدأ ختمة بعد. ابدأ الآن واجعل لك ورداً يومياً ثابتاً.", color = palette.textSecondary)
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { showCreateDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background)
                            ) { Text("ابدأ ختمة") }
                        }
                    }
                }
                items(s.items, key = { it.id }) { plan ->
                    KhatmahCard(
                        plan = plan,
                        palette = palette,
                        currentPage = settings.lastPage,
                        onAdvance = { pages -> viewModel.advanceKhatmahProgress(plan, pages) },
                        onSync = { viewModel.syncKhatmahToReadingPosition(plan) },
                        onContinue = {
                            viewModel.openAyah(plan.currentSurahNumber.toInt(), plan.currentAyahNumber.toInt())
                            onOpenMushaf()
                        },
                        onDelete = { viewModel.deleteKhatmahPlan(plan.id) }
                    )
                }
            }
        }

        // ===================== Sessions =====================
        item { SectionHeader(title = "سجل التسميع", subtitle = "آخر محاولاتك", icon = Icons.Default.Mic) }
        val sessions = (sessionsState as? FirestoreListState.Success)?.items.orEmpty().take(15)
        if (sessions.isEmpty()) {
            item { Text("لا يوجد تسميع مسجل بعد.", color = palette.textSecondary, modifier = Modifier.padding(horizontal = 4.dp)) }
        }
        items(sessions, key = { it.id }) { session ->
            val dateFormat = remember { SimpleDateFormat("d MMM، h:mm a", Locale("ar")) }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.card)
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("سورة ${session.surahName} • الآية ${arabicNumber(session.fromAyah.toInt())}", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${session.mode}${session.createdAt?.toDate()?.let { " • " + dateFormat.format(it) } ?: ""}",
                        color = palette.textSecondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                if (session.accuracyScore == SELF_REPORTED_ACCURACY) {
                    Pill("قراءة ذاتية")
                } else {
                    Pill("${arabicNumber(session.accuracyScore.toInt())}٪", emphasized = session.accuracyScore >= 80)
                }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showCreateDialog) {
        CreateKhatmahDialog(
            palette = palette,
            onDismiss = { showCreateDialog = false },
            onCreate = { title, days, mode ->
                viewModel.createNewKhatmahPlan(title, days, mode)
                showCreateDialog = false
            }
        )
    }
}

@Composable
private fun MicButton(listening: Boolean, level: Float, palette: NoorPalette, onClick: () -> Unit) {
    val pulse by animateFloatAsState(if (listening) 1f + level.coerceIn(0f, 1f) * 0.35f else 1f, animationSpec = tween(120), label = "mic")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(76.dp)) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .scale(pulse)
                .clip(CircleShape)
                .background(if (listening) palette.highlight.copy(alpha = 0.25f) else palette.accent.copy(alpha = 0.15f))
        )
        IconButton(
            onClick = onClick,
            modifier = Modifier
                .size(56.dp)
                .clip(CircleShape)
                .background(if (listening) palette.highlight else palette.accent)
                .testTag("mic_button")
        ) {
            Icon(
                if (listening) Icons.Default.Stop else Icons.Default.Mic,
                contentDescription = if (listening) "إيقاف" else "ابدأ التسميع",
                tint = palette.background
            )
        }
    }
}

@Composable
private fun AccuracyRing(percent: Int, palette: NoorPalette) {
    val animated by animateFloatAsState(percent / 100f, animationSpec = tween(700), label = "acc")
    val color = when {
        percent >= 85 -> palette.highlight
        percent >= 60 -> palette.accent
        else -> palette.error
    }
    val track = palette.textSecondary.copy(alpha = 0.2f)
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(64.dp)) {
        Canvas(modifier = Modifier.size(60.dp)) {
            val stroke = 7.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, 0f, 360f, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke))
            drawArc(color, -90f, 360f * animated, false, topLeft = Offset(inset, inset), size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text("${arabicNumber(percent)}٪", style = MaterialTheme.typography.labelLarge, color = color)
    }
}

@Composable
private fun KhatmahCard(
    plan: KhatmahPlan,
    palette: NoorPalette,
    currentPage: Int,
    onAdvance: (Int) -> Unit,
    onSync: () -> Unit,
    onContinue: () -> Unit,
    onDelete: () -> Unit
) {
    val dailyPages = ceil(MUSHAF_PAGES / plan.targetDays.coerceAtLeast(1L).toDouble()).toInt()
    val progress = plan.completedPages.toFloat() / MUSHAF_PAGES
    val animated by animateFloatAsState(progress, animationSpec = tween(600), label = "khatmah")
    val remainingDays = ceil((MUSHAF_PAGES - plan.completedPages).coerceAtLeast(0L) / dailyPages.toDouble()).toInt()
    val done = plan.completedPages >= MUSHAF_PAGES
    var confirmDelete by remember { mutableStateOf(false) }

    NoorCard(highlighted = done) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(plan.title, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = palette.accent)
                Text(
                    "خطة ${arabicNumber(plan.targetDays.toInt())} يوماً • وردك اليومي ${arabicNumber(dailyPages)} صفحة",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textSecondary
                )
            }
            IconButton(onClick = { confirmDelete = true }) {
                Icon(Icons.Default.DeleteOutline, contentDescription = "حذف الختمة", tint = palette.textSecondary)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        LinearProgressIndicator(
            progress = { animated },
            color = if (done) palette.highlight else palette.accent,
            trackColor = palette.accent.copy(alpha = 0.15f),
            strokeCap = StrokeCap.Round,
            modifier = Modifier.fillMaxWidth().height(10.dp)
        )
        Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Text(
                "صفحة ${arabicNumber(plan.completedPages.toInt())} من ٦٠٤ (${arabicNumber((progress * 100).toInt())}٪)",
                style = MaterialTheme.typography.labelMedium,
                color = palette.text,
                modifier = Modifier.weight(1f)
            )
            Text(
                if (done) "تمت الختمة ✨" else "متبقٍ ~${arabicNumber(remainingDays)} يوم",
                style = MaterialTheme.typography.labelMedium,
                color = if (done) palette.highlight else palette.textSecondary
            )
        }
        if (!done) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { onAdvance(dailyPages) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    modifier = Modifier.weight(1f)
                ) { Text("أتممت وردي") }
                OutlinedButton(onClick = onContinue, modifier = Modifier.weight(1f)) {
                    Text("تابع القراءة", color = palette.accent)
                }
            }
            if (currentPage.toLong() != plan.completedPages && currentPage > 1) {
                TextButton(onClick = onSync) {
                    Text("اجعل التقدم = صفحتي الحالية (${arabicNumber(currentPage)})", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("حذف الختمة؟") },
            text = { Text("سيتم حذف «${plan.title}» وتقدمها نهائياً.") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete() }) { Text("حذف", color = palette.error) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") } },
            containerColor = palette.surface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateKhatmahDialog(palette: NoorPalette, onDismiss: () -> Unit, onCreate: (String, Int, String) -> Unit) {
    var title by remember { mutableStateOf("ختمة مباركة") }
    var days by remember { mutableIntStateOf(30) }
    var mode by remember { mutableStateOf("reading") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("ختمة جديدة", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, color = palette.accent) },
        text = {
            Column {
                OutlinedTextField(value = title, onValueChange = { title = it.take(60) }, label = { Text("اسم الختمة") }, singleLine = true, colors = noorFieldColors(palette))
                Spacer(modifier = Modifier.height(10.dp))
                Text("المدة: ${arabicNumber(days)} يوماً (${arabicNumber(ceil(MUSHAF_PAGES / days.toDouble()).toInt())} صفحة يومياً)", color = palette.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(7, 15, 30, 60, 90, 120).forEach { d ->
                        FilterChip(
                            selected = days == d,
                            onClick = { days = d },
                            label = { Text(arabicNumber(d)) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text("طريقة الختمة", color = palette.text)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("reading" to "قراءة", "listening" to "استماع", "shadowing" to "ترديد").forEach { (key, label) ->
                        FilterChip(
                            selected = mode == key,
                            onClick = { mode = key },
                            label = { Text(label) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent)
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onCreate(title, days, mode) }) { Text("ابدأ", color = palette.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}
