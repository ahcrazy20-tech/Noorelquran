package com.example.ui.daily

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.khatmah.epochDayOf
import com.example.domain.Prayer
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.StepButton
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.theme.quranTextStyle
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.daily.HifzOrder
import com.example.daily.HifzPart
import com.example.daily.HifzPlanState
import com.example.daily.HifzPlanStore
import com.example.daily.HifzPlanner
import com.example.daily.HifzTask
import com.example.data.hifz.ReviewGrade
import com.example.ui.deep.DeepViewModel
import com.example.widget.NoorWidgets

private val AMOUNTS = listOf(1 to "نص صفحة", 2 to "صفحة", 3 to "صفحة ونص", 4 to "صفحتين", 6 to "٣ صفحات", 8 to "٤ صفحات")

/** The daily hifz plan: today's new part, the near review and the far review. */
@Composable
fun HifzPlanScreen(viewModel: NoorMainViewModel, deep: DeepViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { HifzPlanStore.get(context) }
    LaunchedEffect(epochDayOf(System.currentTimeMillis())) { store.refresh(); store.syncReviews() }
    val state by store.state.collectAsState()
    val hifz by viewModel.hifz.collectAsState()
    var editing by rememberSaveable { mutableStateOf(false) }

    DailyPage(palette) {
        if (!state.settings.active || editing) {
            PlanSetup(state, hifz.cards.keys, viewModel, store, palette) {
                store.updateSettings { it.copy(active = true) }
                NoorWidgets.updateAll(context)
                editing = false
            }
            if (state.settings.active) BigAction("إيقاف الخطة", palette, Modifier.fillMaxWidth(), filled = false, color = palette.error) {
                store.updateSettings { it.copy(active = false) }; NoorWidgets.updateAll(context); editing = false
            }
        } else {
            PlanHeader(state, hifz.cards.size, palette) { editing = true }
            val day = state.today
            if (day == null || day.tasks.isEmpty()) {
                Panel(palette) { Text("النهارده راحة من الجديد، ومفيش مراجعة مستحقة. استغل اليوم في التلاوة.", color = palette.text) }
            } else {
                if (day.complete) Panel(palette, highlighted = true) {
                    Text("خلّصت خطة النهارده 🌟", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                    Label("ثبّت حفظك بأنك تصلّي بيه.", palette)
                }
                HifzPart.entries.forEach { part ->
                    val tasks = day.of(part)
                    if (tasks.isNotEmpty()) PartCard(part, tasks, viewModel, deep, store, palette, onOpen)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun PlanHeader(state: HifzPlanState, memorized: Int, palette: NoorPalette, onEdit: () -> Unit) {
    val today = epochDayOf(System.currentTimeMillis())
    val days = HifzPlanner.daysToFinish(state.settings, memorized, state.halfPage != 0)
    Panel(palette) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Ring(memorized / 604f, palette, size = 84.dp, stroke = 8.dp) {
                Text("${ar(memorized * 100 / 604)}٪", color = palette.accent, fontWeight = FontWeight.Bold)
            }
            Row(Modifier.weight(1f).padding(start = 8.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat(ar(memorized), "صفحة محفوظة", palette)
                Stat(ar(state.streak(today)), "يوم متواصل", palette)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
            Label(if (days == 0) "ختمت الحفظ، بارك الله لك" else "بالمعدل ده تختم الحفظ بعد ${span(days)} بإذن الله", palette, Modifier.weight(1f))
            Choice("تعديل", false, palette, onClick = onEdit)
        }
    }
}

private fun span(days: Int): String = when {
    days < 60 -> "${ar(days)} يوم"
    days < 730 -> "${ar((days + 15) / 30)} شهر"
    else -> { val y = days / 365; val m = (days % 365) / 30; "${ar(y)} سنين" + if (m > 0) " و${ar(m)} شهور" else "" }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PartCard(part: HifzPart, tasks: List<HifzTask>, viewModel: NoorMainViewModel, deep: DeepViewModel, store: HifzPlanStore, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val ready by viewModel.quranReady.collectAsState()
    var openPage by rememberSaveable(part) { mutableStateOf<Int?>(null) }
    val current = openPage ?: tasks.firstOrNull { !it.done }?.page
    Panel(palette) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Title(part.arabicName, palette); Label(part.hint, palette) }
            Text("${ar(tasks.count { it.done })}/${ar(tasks.size)}", color = palette.accent, fontWeight = FontWeight.Bold)
        }
        tasks.forEach { t ->
            val verses = remember(ready, t.page) { viewModel.pageVerses(t.page) }
            Column(
                Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(palette.surface)
                    .clickable { openPage = if (current == t.page) 0 else t.page }.padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "صفحة ${ar(t.page)}" + when (t.half) { 1 -> " • النص الأول"; 2 -> " • النص التاني"; else -> "" },
                            color = palette.text, fontWeight = FontWeight.Bold
                        )
                        verses.firstOrNull()?.let { v -> Label("${surahName(v.surah)} من آية ${ar(v.ayah)}", palette) }
                    }
                    if (t.done) Text("✓", color = palette.highlight, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                }
                if (!t.done && current == t.page) {
                    verses.firstOrNull()?.let { v ->
                        Text(v.text.removePrefix("۞ "), fontFamily = AmiriFontFamily, fontSize = 19.sp, lineHeight = 34.sp, color = palette.text, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis, modifier = Modifier.padding(vertical = 4.dp))
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Choice("افتح الصفحة", false, palette) { viewModel.openPage(t.page); onOpen("MUSHAF") }
                        Choice(if (part == HifzPart.NEW) "كررها ٥ مرات" else "اسمعها", false, palette) { viewModel.playPageLoop(t.page, if (part == HifzPart.NEW) 5 else 1) }
                        if (part != HifzPart.NEW) Choice("اختبرني كلمة بكلمة", false, palette) { deep.startReview(t.page); onOpen("review") }
                    }
                    if (part == HifzPart.NEW) {
                        BigAction(if (t.half == 1) "حفظت النص الأول ✓" else "حفظتها ✓", palette, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            store.complete(t); openPage = null; NoorWidgets.updateAll(context)
                        }
                    } else {
                        Label("راجعتها؟ قول كانت عاملة إزاي:", palette, Modifier.padding(top = 8.dp))
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            ReviewGrade.entries.forEach { g ->
                                Choice(g.arabicName, false, palette, Modifier.weight(1f), color = if (g == ReviewGrade.FORGOT) palette.error else palette.highlight) {
                                    store.complete(t, g); openPage = null; NoorWidgets.updateAll(context)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanSetup(state: HifzPlanState, memorized: Set<Int>, viewModel: NoorMainViewModel, store: HifzPlanStore, palette: NoorPalette, onStart: () -> Unit) {
    val s = state.settings
    Panel(palette) {
        Text("خطة الحفظ", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp)
        Label("زي الحلقات بالظبط: كل يوم جزء جديد، ومراجعة اللي حفظته قريب، ودور على باقي محفوظك عشان ميتنسيش.", palette)
    }
    Panel(palette) {
        Title("هتحفظ قد إيه في اليوم؟", palette)
        Choices(AMOUNTS, { it == s.halvesPerDay }, palette) { n -> store.updateSettings { it.copy(halvesPerDay = n) } }
        val days = HifzPlanner.daysToFinish(s, memorized.size, state.halfPage != 0)
        if (days > 0) Label("بالمعدل ده تختم الحفظ بعد ${span(days)} بإذن الله", palette)
    }
    Panel(palette) {
        Title("تبدأ منين؟", palette)
        Choices(HifzOrder.entries.map { it to it.arabicName }, { it == s.order }, palette) { o -> store.updateSettings { it.copy(order = o) } }
    }
    Panel(palette) {
        Title("حافظ أجزاء قبل كده؟", palette)
        Label("علّم عليها عشان تدخل في المراجعة ومتتكررش في الجديد.", palette)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 8.dp)) {
            (30 downTo 1).forEach { juz ->
                val pages = remember(juz) { viewModel.pagesOfJuz(juz) }
                val known = memorized.containsAll(pages)
                Choice(ar(juz), known, palette, Modifier.widthIn(min = 48.dp)) {
                    if (known) viewModel.unmarkMemorized(pages) else viewModel.markMemorized(pages)
                    if (s.active) store.updateSettings { it }
                }
            }
        }
    }
    Panel(palette) {
        Title("أيام من غير جديد", palette)
        Label("في الأيام دي مراجعة بس.", palette)
        Choices(WEEK_DAYS, { it in s.restDays }, palette) { d ->
            // At least one day must stay for new memorisation.
            store.updateSettings { val r = if (d in it.restDays) it.restDays - d else it.restDays + d; if (r.size < 7) it.copy(restDays = r) else it }
        }
        Title("المراجعة البعيدة", palette, Modifier.padding(top = 8.dp))
        Choices(listOf(7 to "كل المحفوظ في أسبوع", 14 to "في أسبوعين", 30 to "في شهر"), { it == s.farCycleDays }, palette) { n -> store.updateSettings { it.copy(farCycleDays = n) } }
    }
    BigAction(if (s.active) "تمام" else "ابدأ الخطة", palette, Modifier.fillMaxWidth().testTag("hifz_start"), onClick = onStart)
}
