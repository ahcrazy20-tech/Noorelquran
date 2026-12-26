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
import com.example.daily.DailySettingsStore
import com.example.daily.NightTimes
import com.example.daily.QiyamAlarm
import com.example.daily.QiyamLog
import com.example.daily.QiyamPlanner
import com.example.daily.QiyamRank
import com.example.daily.RakahReading
import com.example.ui.deep.AyahPicker

private const val AL_MULK = 5242

/** Qiyam al-layl: the parts of tonight, an alarm, and the ayat shared out over the rak'ahs. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun QiyamScreen(viewModel: NoorMainViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { DailySettingsStore.get(context) }
    val log = remember { QiyamLog.get(context) }
    val daily by store.settings.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val ready by viewModel.quranReady.collectAsState()
    val nights by log.nights.collectAsState()
    val now by rememberNow()
    val night = remember(settings, now / 600_000L) { QiyamPlanner.night(settings, now) }
    var start by rememberSaveable { mutableIntStateOf(log.startAyah) }
    LaunchedEffect(nights) { start = log.startAyah }
    val plan = remember(ready, start, daily.qiyamAyat, daily.qiyamRakaat) {
        QiyamPlanner.split(viewModel.versesFrom(start, daily.qiyamAyat), 0, daily.qiyamAyat, daily.qiyamRakaat)
    }

    DailyPage(palette) {
        if (night == null) Panel(palette) {
            Label("حدّد مدينتك عشان نحسبلك نص الليل والثلث الأخير.", palette, Modifier.padding(bottom = 8.dp))
            BigAction("اختار مدينتي", palette, Modifier.fillMaxWidth()) { onOpen("PRAYER_ADHKAR") }
        } else NightCard(night, now, palette)

        Panel(palette) {
            Title("صحّيني للقيام", palette)
            Choices(QiyamAlarm.entries.map { it to it.arabicName }, { it == daily.qiyamAlarm }, palette) { a ->
                store.update { it.copy(qiyamAlarm = a) }
                viewModel.rescheduleAlarms()
            }
            if (night != null) QiyamPlanner.alarmAt(daily.qiyamAlarm, night)?.let {
                Label(if (it > now) "المنبّه الجاي ${clock(it)}" else "المنبّه بكرة إن شاء الله في نفس الوقت تقريبًا", palette)
            }
        }

        Panel(palette) {
            Title("هتقوم بكام آية؟", palette)
            Choices(listOf(10, 50, 100, 200, 500, 1000).map { it to ar(it) }, { it == daily.qiyamAyat }, palette) { n -> store.update { it.copy(qiyamAyat = n) } }
            QiyamRank.of(daily.qiyamAyat).takeIf { it != QiyamRank.NONE }?.let {
                Text("⭐ ${it.arabicName}", color = palette.highlight, fontWeight = FontWeight.Bold)
            }
            Label(QiyamRank.HADITH, palette, Modifier.padding(top = 4.dp))
            Title("عدد الركعات", palette, Modifier.padding(top = 10.dp))
            Choices(listOf(2, 4, 6, 8, 10, 12, 20).map { it to ar(it) }, { it == daily.qiyamRakaat }, palette) { n -> store.update { it.copy(qiyamRakaat = n) } }
            Title("تبدأ منين؟", palette, Modifier.padding(top = 6.dp))
            Choices(listOf(AL_MULK to "من سورة الملك", 1 to "من أول المصحف"), { it == start }, palette) { start = it; log.startAyah = it }
            val first = remember(ready, start) { viewModel.versesFrom(start, 1).firstOrNull() }
            if (first != null) AyahPicker(first.surah, first.ayah, palette) { s, a ->
                viewModel.verse(s, a)?.let { start = it.globalNumber; log.startAyah = it.globalNumber }
            }
        }

        if (plan.isNotEmpty()) Panel(palette) {
            Title("تقسيم الركعات", palette)
            Label("بعد الفاتحة في كل ركعة", palette)
            plan.forEach { r ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(32.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                        Text(ar(r.rakah), color = palette.accent, fontWeight = FontWeight.Bold)
                    }
                    Text(rangeText(r), color = palette.text, modifier = Modifier.weight(1f).padding(horizontal = 10.dp))
                    Label("${ar(r.verses.size)} آية", palette)
                }
            }
            BigAction("ابدأ الصلاة 🌌", palette, Modifier.fillMaxWidth().padding(top = 12.dp).testTag("qiyam_start")) { QiyamSession.plan = plan }
            Label("شاشة سودا بخط كبير، والموبايل مش هيقفل لحد ما تخلص.", palette, Modifier.padding(top = 6.dp))
        }

        Panel(palette) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat(ar(log.streak(now)), "ليلة متواصلة", palette)
                Stat(ar(nights.size), "ليلة قيام", palette)
                Stat(ar(nights.values.sum()), "آية", palette)
            }
            Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.Bottom) {
                val tonight = QiyamLog.nightOf(now)
                (13 downTo 0).forEach { i ->
                    val n = nights[tonight - i] ?: 0
                    val h = if (n == 0) 4 else (10 + 50 * (kotlin.math.log10(n.toFloat()) / 3f).coerceIn(0f, 1f)).toInt()
                    Box(Modifier.weight(1f).height(h.dp).clip(RoundedCornerShape(4.dp)).background(if (n == 0) palette.surface else palette.accent))
                }
            }
            Label("آخر ١٤ ليلة", palette, Modifier.padding(top = 4.dp))
        }
        Spacer(Modifier.height(12.dp))
    }

}

/** The rak'ahs being prayed now; set by the qiyam page and drawn over the whole app. */
private object QiyamSession {
    var plan by mutableStateOf<List<RakahReading>?>(null)
}

/** Draws the prayer page over everything else while a qiyam is going on. */
@Composable
fun QiyamPrayerHost(viewModel: NoorMainViewModel) {
    val plan = QiyamSession.plan ?: return
    val log = QiyamLog.get(LocalContext.current)
    QiyamPrayer(plan, onStop = { QiyamSession.plan = null }) { done ->
        val ayat = plan.take(done).sumOf { it.verses.size }
        // Tomorrow continues after the last ayah recited tonight.
        val last = plan[done - 1].last.globalNumber
        log.startAyah = if (last >= 6236) 1 else last + 1
        log.record(ayat)
        viewModel.showMessage("تقبّل الله منك — ${ar(ayat)} آية في ${ar(done)} ركعات. بكرة تكمّل من بعدها.")
        QiyamSession.plan = null
    }
}

private fun rangeText(r: RakahReading): String =
    if (r.first.surah == r.last.surah) "${surahName(r.first.surah)} ${ar(r.first.ayah)} – ${ar(r.last.ayah)}"
    else "${surahName(r.first.surah)} ${ar(r.first.ayah)} – ${surahName(r.last.surah)} ${ar(r.last.ayah)}"

@Composable
private fun NightCard(night: NightTimes, now: Long, palette: NoorPalette) {
    val inLast = now in night.lastThird until night.fajr
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1436), Color(0xFF1D2F5E), Color(0xFF31406F)))).padding(16.dp)
    ) {
        Text(
            if (inLast) "إحنا في الثلث الأخير دلوقتي" else "الثلث الأخير ${clock(night.lastThird)}",
            color = Color(0xFFF5E6B8), fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp
        )
        Text(
            when {
                inLast -> "باقي ${gap(night.fajr - now)} على الفجر"
                now < night.lastThird -> "بعد ${gap(night.lastThird - now)}"
                else -> ""
            }, color = Color(0xFFCBD6F2)
        )
        Canvas(Modifier.fillMaxWidth().padding(vertical = 14.dp).height(22.dp)) {
            val y = size.height / 2
            val r = CornerRadius(6.dp.toPx())
            val h = 10.dp.toPx()
            // Right to left: Maghrib at the right edge, Fajr at the left one.
            drawRoundRect(Color(0x55CBD6F2), Offset(0f, y - h / 2), Size(size.width, h), r)
            drawRoundRect(Color(0xFFD4AF37), Offset(0f, y - h / 2), Size(size.width / 3f, h), r)
            drawCircle(Color(0xFFCBD6F2), 3.dp.toPx(), Offset(size.width / 2f, y))
            if (now in night.maghrib..night.fajr) {
                val f = (now - night.maghrib) / (night.fajr - night.maghrib).toFloat()
                drawCircle(Color.White, 8.dp.toPx(), Offset(size.width * (1f - f), y))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("المغرب" to night.maghrib, "نص الليل" to night.midnight, "الثلث الأخير" to night.lastThird, "الفجر" to night.fajr).forEach { (n, t) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(n, color = Color(0xFFCBD6F2), style = MaterialTheme.typography.labelMedium)
                    Text(clock(t), color = Color.White, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** The page to stand and read from: black, large text, one rak'ah at a time, screen kept on. */
@Composable
private fun QiyamPrayer(plan: List<RakahReading>, onStop: () -> Unit, onFinish: (Int) -> Unit) {
    var index by rememberSaveable { mutableIntStateOf(0) }
    var size by rememberSaveable { mutableFloatStateOf(32f) }
    val r = plan[index.coerceIn(0, plan.lastIndex)]
    val ink = Color(0xFFE9DDBE)
    val dim = Color(0xFF8D8468)
    androidx.activity.compose.BackHandler(onBack = onStop)
    Box(Modifier.fillMaxSize().background(Color.Black).clickable(remember { androidx.compose.foundation.interaction.MutableInteractionSource() }, indication = null) {}) {
        val view = androidx.compose.ui.platform.LocalView.current
        DisposableEffect(Unit) {
            view.keepScreenOn = true
            onDispose { view.keepScreenOn = false }
        }
        val scroll = rememberScrollState()
        LaunchedEffect(index) { scroll.scrollTo(0) }
        Column(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding().padding(horizontal = 18.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("الركعة ${ar(r.rakah)} من ${ar(plan.size)}", color = ink, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                PrayerButton("أصغر", dim) { size = (size - 3f).coerceAtLeast(22f) }
                PrayerButton("أكبر", dim) { size = (size + 3f).coerceAtMost(52f) }
                PrayerButton("خروج", dim, onStop)
            }
            Text(rangeText(r), color = dim, style = MaterialTheme.typography.labelMedium)
            Column(Modifier.weight(1f).verticalScroll(scroll).padding(vertical = 12.dp)) {
                r.verses.groupBy { it.surah }.forEach { (surah, verses) ->
                    if (verses.first().ayah == 1) {
                        Text("سورة ${surahName(surah)}", color = dim, fontFamily = AmiriFontFamily, fontSize = 20.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        if (surah != 1 && surah != 9) Text("بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ", style = quranTextStyle(size * 0.8f), color = dim, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                    }
                    Text(
                        verses.joinToString(" ") { "${it.text.removePrefix("۞ ")} ﴿${ar(it.ayah)}﴾" },
                        style = quranTextStyle(size), color = ink, textAlign = TextAlign.Justify, modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (index > 0) PrayerButton("السابقة", dim, Modifier.weight(1f)) { index-- }
                if (index < plan.lastIndex) PrayerButton("الركعة التالية", ink, Modifier.weight(2f).testTag("qiyam_next")) { index++ }
                PrayerButton(if (index == plan.lastIndex) "خلصت، تقبّل الله" else "كفاية كده", if (index == plan.lastIndex) ink else dim, Modifier.weight(if (index == plan.lastIndex) 2f else 1f).testTag("qiyam_finish")) { onFinish(index + 1) }
            }
        }
    }
}

@Composable
private fun PrayerButton(label: String, color: Color, onClick: () -> Unit) = PrayerButton(label, color, Modifier, onClick)

@Composable
private fun PrayerButton(label: String, color: Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center
    ) { Text(label, color = color, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}
