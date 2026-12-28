package com.example.ui.check

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.graphics.Rect
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.withResumed
import com.example.check.CheckHands
import com.example.check.CheckMeter
import com.example.check.CheckRecord
import com.example.check.CheckReport
import com.example.check.CheckRunner
import com.example.check.CheckStep
import com.example.check.Gesture
import com.example.check.Grade
import com.example.check.PhoneCheck
import com.example.data.prefs.MushafDisplayMode
import com.example.data.prefs.NoorPreferences
import com.example.domain.ArabicText
import com.example.i18n.Text
import com.example.i18n.say
import com.example.ui.daily.DailyPage
import com.example.ui.daily.Hub
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/** The pages that the check opens. */
internal object CheckSteps {
    /** These ask for the camera or the microphone, or ask the assistant something, which may cost money. */
    private val LEFT_OUT = setOf("camera", "arqibla", "shazam", "live", "journey", "topics", "phonecheck")

    /** [pages] are the pages that open over the tabs: the rest of the features are actions or scenes. */
    fun all(pages: Set<String>, byPage: Boolean = true): List<CheckStep> = listOf(
        CheckStep(CheckReport.STILL, "الشاشة وهي ساكنة", Gesture.NONE, long = true),
        CheckStep("TODAY", "اليوم"), CheckStep("TARTEEL_KHATMAH", "الترتيل والختمة"), CheckStep("AI_COMPANION", "المساعد القرآني"), CheckStep("PRAYER_ADHKAR", "الصلاة والأذكار"),
        CheckStep("hub", "كل المميزات"), CheckStep("search", "البحث")
    ) + Hub.items.filter { it.key in pages && it.key !in LEFT_OUT }.map { CheckStep(it.key, it.title) } + listOf(
        // The heavy ones last, from the lightest to the heaviest, so that the heat of one does not blame another.
        CheckStep("MUSHAF", "المصحف وانت بتقلّب", if (byPage) Gesture.TURN else Gesture.SCROLL, long = true),
        CheckStep("MUSHAF", "المصحف مع الشيخ", long = true, voice = true),
        CheckStep("cinema", "الوضع السينمائي", Gesture.NONE, long = true, voice = true),
        CheckStep("story", "قصص القرآن فيديو", Gesture.NONE, long = true, voice = true, scene = true),
        CheckStep("seerah", "رحلة السيرة", Gesture.LOOK, long = true, scene = true),
        CheckStep("haram", "في رحاب الحرم", Gesture.LOOK, long = true, scene = true),
        CheckStep("mosque", "مجلس النور", Gesture.LOOK, long = true, voice = true, scene = true)
    )
}

/** Real fingers are kept off the pages while the check runs, except on its own strip. */
internal object CheckGuard {
    val strip = Rect()
    fun blocks(x: Float, y: Float) = PhoneCheck.running && !strip.contains(x.toInt(), y.toInt())
}

/** Runs the check when it is asked for, and shows a strip with a way out. Stands last in the app, over everything. */
@Composable
internal fun CheckHost(viewModel: NoorMainViewModel, pages: Set<String>, onBegin: () -> Unit, show: (String) -> Unit) {
    val context = LocalContext.current
    val activity = context as? ComponentActivity ?: return
    val check = remember { PhoneCheck.get(context) }
    val wanted by check.wanted.collectAsState()
    val progress by check.progress.collectAsState()
    val go by rememberUpdatedState(show)

    LaunchedEffect(wanted) {
        val only = wanted ?: return@LaunchedEffect
        val prefs = NoorPreferences.get(context)
        val before = prefs.current
        val oldTurn = activity.requestedOrientation
        var away = false
        val watch = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_PAUSE) away = true }
        onBegin(); viewModel.stopAudioPlayback()
        PhoneCheck.running = true
        activity.lifecycle.addObserver(watch)
        activity.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LOCKED
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val runner = CheckRunner(activity, check, object : CheckHands {
            override fun show(step: CheckStep) = go(step.key)
            override fun recite() = viewModel.playFrom(before.lastSurah, before.lastAyah)
            override fun quiet() = viewModel.stopAudioPlayback()
            override val reciting get() = viewModel.isPlaying.value
            override fun wasAway() = away.also { away = false }
            override suspend fun untilHere() = activity.lifecycle.withResumed { }
        })
        try {
            runner.run(CheckSteps.all(pages, before.displayMode == MushafDisplayMode.PAGE_BY_PAGE).filter { only.isEmpty() || it.key in only })
        } finally {
            runner.close()
            viewModel.stopAudioPlayback()
            go("phonecheck")
            // The mushaf goes back to where the person stopped, as if nobody had turned its pages.
            if (prefs.current.lastPage != before.lastPage || prefs.current.lastSurah != before.lastSurah || prefs.current.lastAyah != before.lastAyah) viewModel.openAyah(before.lastSurah, before.lastAyah)
            prefs.update { before }
            PhoneCheck.running = false
            activity.lifecycle.removeObserver(watch)
            activity.requestedOrientation = oldTurn
            activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            check.progress.value = null
            check.wanted.value = null
        }
    }

    val p = progress ?: return
    // Made anew on every page, so that it hears "back" before the page does.
    key(p.index) { BackHandler { check.stop() } }
    Box(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().background(Color(0xF0101418)).statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)
                .onGloballyPositioned { c -> c.boundsInWindow().let { CheckGuard.strip.set(it.left.toInt(), it.top.toInt(), it.right.toInt(), it.bottom.toInt()) } }
                .testTag("check_strip"),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("بفحص موبايلك • ${ar(p.index)} من ${ar(p.total)}", color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                Text(p.title, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Box(
                Modifier.clip(RoundedCornerShape(12.dp)).border(1.dp, Color.White.copy(alpha = 0.6f), RoundedCornerShape(12.dp))
                    .clickable { check.stop() }.padding(horizontal = 16.dp, vertical = 10.dp).testTag("check_stop")
            ) { Text("وقّف الفحص", color = Color.White, style = MaterialTheme.typography.labelLarge) }
        }
    }
}

/** What the check is, its button, and the report of the last one. */
@Composable
fun CheckScreen() {
    val context = LocalContext.current
    val palette = LocalNoorPalette.current
    val check = remember { PhoneCheck.get(context) }
    val record by check.record.collectAsState()
    val wanted by check.wanted.collectAsState()
    // While it runs this page is the still screen that the others are compared with: nothing on it may change.
    val busy = wanted != null
    val plugged by produceState(CheckMeter.plugged(context), busy) { while (!busy) { value = CheckMeter.plugged(context); delay(2_000) } }
    DailyPage(palette) {
        Panel(palette, highlighted = true) {
            Title("افحص موبايلي", palette)
            Label("البرنامج هيفتح صفحاته لوحده ويحرّكها، ويقيس التقطيع والسخونة والبطارية على موبايلك انت. بياخد حوالي ١٠ دقايق.", palette, Modifier.padding(top = 4.dp))
            Label("سيب الموبايل على الترابيزة ومتلمسهوش. هتسمع تلاوة في نص الفحص، ده طبيعي.", palette, Modifier.padding(top = 6.dp))
            Label("مش هيتحسب عليك ورد ولا ختمة، ومكانك في المصحف هيفضل زي ما هو.", palette, Modifier.padding(top = 6.dp))
            if (plugged) Text("شيل الشاحن الأول، عشان نقدر نقيس البطارية.", color = palette.accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 8.dp).testTag("check_plugged"))
            BigAction("ابدأ الفحص", palette, Modifier.fillMaxWidth().padding(top = 12.dp).testTag("check_start")) { check.start() }
        }
        val r = record
        if (r != null && !busy) Report(r, palette)
    }
}

@Composable
private fun Report(r: CheckRecord, palette: NoorPalette) {
    val context = LocalContext.current
    val troubles = remember(r) { CheckReport.troubles(r) }
    var copied by remember(r) { mutableStateOf(false) }
    var all by remember(r) { mutableStateOf(false) }

    Title("نتيجة الفحص", palette, Modifier.testTag("check_report"))
    when (r.end) {
        null -> Panel(palette, highlighted = true) {
            Text("البرنامج اتقفل في نص الفحص. التقرير فيه الصفحة اللي قفل عندها، ابعته زي ما هو.", color = palette.text, style = MaterialTheme.typography.bodyMedium)
        }
        CheckRecord.End.HOT -> Label("الموبايل سخن جامد فوقّفت الفحص. اللي اتقاس موجود في التقرير.", palette)
        CheckRecord.End.STOPPED -> Label("الفحص وقف قبل ما يخلص. اللي اتقاس موجود في التقرير.", palette)
        CheckRecord.End.DONE -> Unit
    }
    Panel(palette) {
        Line("الحركة", when (CheckReport.smooth(r)) { Grade.GOOD -> "سلسة"; Grade.FAIR -> "فيها تقطيع بسيط"; Grade.BAD -> "بتقطّع"; null -> "ملحقتش تتقاس" }, CheckReport.smooth(r), palette)
        val heat = CheckReport.heat(r)
        Line("الحرارة", heat?.let { "من ${ar(r.facts.temp!!.roundToInt())} لـ ${ar(r.facts.tempEnd!!.roundToInt())} درجة" } ?: "الموبايل مقالش", heat, palette)
        val hour = CheckReport.batteryPerHour(r)
        Line("البطارية مع التلاوة", when {
            hour != null -> "حوالي ${ar(hour.roundToInt())}٪ في الساعة"
            r.facts.charging -> "متقاستش، كان على الشاحن"
            else -> "الموبايل مقالش"
        }, CheckReport.battery(r), palette)
    }
    BigAction("ابعت التقرير", palette, Modifier.fillMaxWidth().testTag("check_share")) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, say("افحص موبايلي")).putExtra(Intent.EXTRA_TEXT, CheckReport.text(r))
        context.startActivity(Intent.createChooser(send, say("ابعت التقرير")))
    }
    BigAction(if (copied) "اتنسخ، الصقه في المحادثة" else "انسخ التقرير", palette, Modifier.fillMaxWidth().testTag("check_copy"), filled = false) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("noor", CheckReport.text(r)))
        copied = true
    }
    Label("التقرير أرقام عن الموبايل والبرنامج بس، ومفيهوش حاجة من بياناتك. ومبيتبعتش غير لما تبعته انت.", palette)
    if (troubles.isEmpty()) {
        if (r.results.isNotEmpty()) Panel(palette) { Text("مفيش صفحة فيها مشكلة واضحة.", color = palette.text, style = MaterialTheme.typography.bodyMedium) }
    } else {
        Title("اللي محتاج تصليح", palette)
        Panel(palette) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                (if (all) troubles else troubles.take(6)).forEach { t ->
                    Column {
                        Text(t.title, color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        Label(ArabicText.toArabicDigits(t.what), palette)
                    }
                }
            }
        }
        if (!all && troubles.size > 6) BigAction("وريني الباقي", palette, Modifier.fillMaxWidth(), filled = false) { all = true }
    }
}

@Composable
private fun Line(name: String, says: String, grade: Grade?, palette: NoorPalette) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val color = when (grade) { Grade.GOOD -> Color(0xFF4CAF7A); Grade.FAIR -> Color(0xFFE0A93B); Grade.BAD -> Color(0xFFD9604F); null -> palette.textSecondary }
        Box(Modifier.size(12.dp).clip(CircleShape).background(color))
        Text(name, color = palette.text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(says, color = palette.text, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
    }
}
