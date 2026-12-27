package com.example.ui.teacher

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.daily.HifzPart
import com.example.daily.HifzPlanStore
import com.example.data.hifz.ReviewGrade
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.epochDayOf
import com.example.data.stats.ReadingStats
import com.example.teacher.Dose
import com.example.teacher.Lesson
import com.example.teacher.Pace
import com.example.teacher.Step
import com.example.teacher.StepKind
import com.example.teacher.Teacher
import com.example.teacher.TeacherState
import com.example.teacher.TeacherStore
import com.example.ui.daily.Choice
import com.example.ui.daily.Choices
import com.example.ui.daily.DailyPage
import com.example.ui.daily.Ring
import com.example.ui.daily.SwitchRow
import com.example.ui.daily.clock
import com.example.ui.daily.surahName
import com.example.ui.deep.BigAction
import com.example.ui.deep.DeepViewModel
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.widget.NoorWidgets

/** The lesson of today, drawn again whenever anything it is made of changes. */
@Composable
private fun rememberLesson(store: TeacherStore, viewModel: NoorMainViewModel): Pair<Lesson, Dose?> {
    val context = LocalContext.current
    val plans = remember { HifzPlanStore.get(context) }
    val today = epochDayOf(System.currentTimeMillis())
    LaunchedEffect(today) { plans.refresh(); plans.syncReviews() }
    val plan by plans.state.collectAsState()
    val khatmat by viewModel.khatmat.collectAsState()
    val stats by remember { ReadingStats.get(context) }.snapshot.collectAsState()
    val state by store.state.collectAsState()
    return remember(plan, khatmat, stats, state, today) { store.lesson() to if (plan.settings.active) store.dose(plan.settings.halvesPerDay) else null }
}

/** The teacher's card on the home page. */
@Composable
internal fun TeacherToday(viewModel: NoorMainViewModel, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { TeacherStore.get(context) }
    val state by store.state.collectAsState()
    val (lesson, _) = rememberLesson(store, viewModel)
    Panel(palette, Modifier.testTag("today_teacher"), highlighted = state.on && !lesson.finished, onClick = { onOpen("teacher") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("معلّمي", palette)
                if (!state.on) Label("قول عندك كام دقيقة للحفظ، وهجهّزلك درس على قدّها وأعدّله كل يوم.", palette)
                else Text(remember(lesson) { store.summary() }, color = palette.text)
            }
            if (state.on) Ring(lesson.steps.count { it.done } / lesson.steps.size.coerceAtLeast(1).toFloat(), palette) {
                Text("${ar(lesson.steps.count { it.done })}/${ar(lesson.steps.size)}", color = palette.accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            } else Text("ابدأ ←", color = palette.accent, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
    }
}

@Composable
fun TeacherScreen(viewModel: NoorMainViewModel, deep: DeepViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { TeacherStore.get(context) }
    val state by store.state.collectAsState()
    val (lesson, dose) = rememberLesson(store, viewModel)
    val plan by remember { HifzPlanStore.get(context) }.state.collectAsState()

    DailyPage(palette) {
        if (!state.on) Welcome(state, store, palette) { viewModel.rescheduleAlarms(); NoorWidgets.updateAll(context) }
        else {
            Word(lesson, dose, state, store, palette)
            lesson.steps.forEachIndexed { i, s ->
                StepCard(i + 1, s, open = s == lesson.left.firstOrNull(), viewModel, deep, palette, onOpen)
            }
            if (!plan.settings.active) Panel(palette) {
                Title("عايز تحفظ كمان؟", palette)
                Label("ابدأ خطة حفظ، والمعلّم هيقسّم الجديد والمراجعة على وقتك.", palette, Modifier.padding(vertical = 4.dp))
                BigAction("ابدأ خطة حفظ", palette, Modifier.fillMaxWidth(), filled = false) { onOpen("hifzplan") }
            }
            KhatmahAdvice(store, viewModel, palette)
            Settings(state, store, palette) { viewModel.rescheduleAlarms() }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Welcome(state: TeacherState, store: TeacherStore, palette: NoorPalette, onStart: () -> Unit) {
    Panel(palette, highlighted = true) {
        Text("معلّمك الشخصي", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        Text(
            "كل يوم هجهّزلك درس واحد فيه المراجعة والجديد والقراءة بالترتيب. لو غبت هرجّعك بالراحة، ولو صفحة بتتنسي هقدّمها، ولو ماشي كويس هزوّدلك.",
            color = palette.text, modifier = Modifier.padding(top = 6.dp)
        )
    }
    Panel(palette) {
        Title("عندك كام دقيقة للحفظ والمراجعة؟", palette)
        Choices(Teacher.MINUTES.map { it to Teacher.minutes(it) }, { it == state.minutes }, palette) { m -> store.update { it.copy(minutes = m) } }
        Label("ولو مش بتحفظ دلوقتي، الوقت ده هيبقى للقراءة.", palette)
    }
    Label("كل حاجة بتتحسب على موبايلك من غير نت.", palette)
    BigAction("ابدأ مع معلّمي", palette, Modifier.fillMaxWidth().testTag("teacher_start")) { store.update { it.copy(on = true) }; onStart() }
}

/** What the teacher noticed, and what it changed because of it. */
@Composable
private fun Word(lesson: Lesson, dose: Dose?, state: TeacherState, store: TeacherStore, palette: NoorPalette) {
    val today = epochDayOf(System.currentTimeMillis())
    Panel(palette, Modifier.testTag("teacher_word"), highlighted = true) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    when {
                        lesson.finished -> "خلّصت درس النهارده 🌟"
                        dose == null -> "درس النهارده"
                        dose.pace == Pace.RETURN -> "نوّرت، وحشتنا"
                        dose.pace == Pace.FIRM -> "يوم تثبيت"
                        dose.pace == Pace.LIGHT -> "يوم خفيف"
                        dose.pace == Pace.MORE -> "خطوة لقدام"
                        else -> "درس النهارده"
                    }, color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp
                )
                if (!lesson.finished) {
                    // The khatmah sets how much is read, so its time stands beside the minutes the user gave.
                    val reading = lesson.left.filter { it.kind == StepKind.READ }.sumOf { it.minutes }
                    val hifz = lesson.minutesLeft - reading
                    if (hifz > 0) Label("الحفظ والمراجعة: حوالي ${Teacher.minutes(hifz)}", palette)
                    if (reading > 0) Label("القراءة: حوالي ${Teacher.minutes(reading)}", palette)
                }
            }
            Ring(lesson.steps.count { it.done } / lesson.steps.size.coerceAtLeast(1).toFloat(), palette) {
                Text("${ar(lesson.steps.count { it.done })}/${ar(lesson.steps.size)}", color = palette.accent, fontWeight = FontWeight.Bold)
            }
        }
        if (lesson.finished) Text("ثبّت حفظك بأنك تصلّي بيه، وأشوفك بكرة بإذن الله.", color = palette.text, modifier = Modifier.padding(top = 6.dp))
        else if (dose != null) {
            Text(dose.why, color = palette.text, modifier = Modifier.padding(top = 6.dp))
            if (dose.pace == Pace.RETURN || dose.pace == Pace.FIRM || dose.pace == Pace.LIGHT || dose.pace == Pace.MORE)
                Choice("لأ، خلّي النهارده على خطتي", false, palette, Modifier.padding(top = 8.dp).testTag("teacher_as_planned")) { store.update { it.copy(asPlanned = today) } }
        } else if (state.asPlanned == today) Label("النهارده على خطتك زي ما انت حاططها. بكرة أرجع أعدّل.", palette, Modifier.padding(top = 6.dp))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepCard(number: Int, s: Step, open: Boolean, viewModel: NoorMainViewModel, deep: DeepViewModel, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val ready by viewModel.quranReady.collectAsState()
    val first = remember(ready, s.page) { viewModel.pageVerses(s.page).firstOrNull() }
    fun finish(grade: ReviewGrade) {
        val plans = HifzPlanStore.get(context)
        plans.state.value.today?.tasks?.firstOrNull { it.page == s.page && it.half == s.half && !it.done && (it.part == HifzPart.NEW) == (s.kind == StepKind.NEW) }?.let { plans.complete(it, grade) }
        NoorWidgets.updateAll(context)
    }
    Panel(palette, Modifier.testTag("teacher_step_$number"), highlighted = open) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "${ar(number)}. " + when (s.kind) {
                        StepKind.REVIEW -> "راجع صفحة ${ar(s.page)}"
                        StepKind.NEW -> "احفظ صفحة ${ar(s.page)}" + when (s.half) { 1 -> " • النص الأول"; 2 -> " • النص التاني"; else -> "" }
                        StepKind.READ -> "اقرأ ${Teacher.pages(s.pages)}"
                    }, color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium
                )
                Label((first?.let { "${surahName(it.surah)} من آية ${ar(it.ayah)} • " } ?: "") + Teacher.minutes(s.minutes), palette)
            }
            if (s.done) Text("✓", color = palette.highlight, fontWeight = FontWeight.Bold, fontSize = 22.sp)
        }
        if (!open) return@Panel
        Text(s.why, color = palette.textSecondary, modifier = Modifier.padding(top = 2.dp, bottom = 8.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            when (s.kind) {
                StepKind.READ -> {}
                StepKind.NEW -> Choice("اسمعها ٥ مرات", false, palette) { viewModel.playPageLoop(s.page, 5) }
                StepKind.REVIEW -> {
                    Choice("اختبرني كلمة بكلمة", false, palette) { deep.startReview(s.page); onOpen("review") }
                    Choice("اسمعها", false, palette) { viewModel.playPageLoop(s.page, 1) }
                }
            }
            if (s.kind != StepKind.READ) Choice("افتح الصفحة", false, palette) { viewModel.openPage(s.page); onOpen("MUSHAF") }
        }
        when (s.kind) {
            StepKind.READ -> BigAction("افتح المصحف", palette, Modifier.fillMaxWidth().testTag("teacher_read")) {
                val k = TeacherStore.get(context).khatmah()
                if (k == null) viewModel.openPage(s.page) else viewModel.resumeKhatmah(k)
                if (k?.kind != KhatmahKind.LISTENING) onOpen("MUSHAF")
            }
            StepKind.NEW -> BigAction(if (s.half == 1) "حفظت النص الأول ✓" else "حفظتها ✓", palette, Modifier.fillMaxWidth().padding(top = 8.dp).testTag("teacher_done")) { finish(ReviewGrade.GOOD) }
            StepKind.REVIEW -> {
                Label("سمّعها من غير ما تبص، وقول كانت عاملة إزاي:", palette, Modifier.padding(top = 8.dp))
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ReviewGrade.entries.forEach { g ->
                        Choice(g.arabicName, false, palette, Modifier.weight(1f).testTag("teacher_${g.name}"), color = if (g == ReviewGrade.FORGOT) palette.error else palette.highlight) { finish(g) }
                    }
                }
            }
        }
    }
}

/** A khatmah that runs away from the user every day is moved to a date they can keep, only when they say so. */
@Composable
private fun KhatmahAdvice(store: TeacherStore, viewModel: NoorMainViewModel, palette: NoorPalette) {
    val khatmat by viewModel.khatmat.collectAsState()
    val today = epochDayOf(System.currentTimeMillis())
    val k = remember(khatmat) { store.khatmah() } ?: return
    val days = remember(k, today) { Teacher.betterKhatmahDays(k, today) } ?: return
    var hidden by rememberSaveable(k.id, today) { mutableStateOf(false) }
    if (hidden) return
    Panel(palette, Modifier.testTag("teacher_khatmah")) {
        Title("ختمتك محتاجة وقت أطول", palette)
        Text(
            "بقت طالبة ${Teacher.pages(k.todayTarget(today))} في اليوم، وده أكتر من اللي بتقراه فعلاً. على معدلك هتخلص بعد ${Teacher.days(days)} بإذن الله.",
            color = palette.text, modifier = Modifier.padding(vertical = 6.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigAction("مدّها", palette, Modifier.weight(1f)) { viewModel.extendKhatmah(k.id, today + days - 1) }
            BigAction("خليها زي ما هي", palette, Modifier.weight(1f), filled = false) { hidden = true }
        }
    }
}

@Composable
private fun Settings(state: TeacherState, store: TeacherStore, palette: NoorPalette, onAlarms: () -> Unit) {
    Panel(palette) {
        Title("وقت الحفظ في اليوم", palette)
        Choices(Teacher.MINUTES.map { it to Teacher.minutes(it) }, { it == state.minutes }, palette) { m -> store.update { it.copy(minutes = m) } }
        val usual = remember { store.usualStart }
        SwitchRow(
            "فكّرني لو نسيت الدرس",
            if (usual == null) "الساعة ${clock(17, 30)} لحد ما أعرف معادك المعتاد" else "بعد معادك المعتاد بنص ساعة، حوالي ${clock(minOf(usual + 30, 23 * 60) / 60, minOf(usual + 30, 23 * 60) % 60)}",
            state.remind, palette, Modifier.testTag("teacher_remind")
        ) { on -> store.update { it.copy(remind = on) }; onAlarms() }
        BigAction("وقّف المعلّم", palette, Modifier.fillMaxWidth().padding(top = 8.dp).testTag("teacher_stop"), filled = false, color = palette.error) { store.update { it.copy(on = false) }; onAlarms() }
    }
}
