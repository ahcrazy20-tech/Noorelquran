package com.example.ui.ramadan

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.epochDayOf
import com.example.data.stats.ReadingStats
import com.example.domain.Prayer
import com.example.ramadan.Deed
import com.example.ramadan.FastKind
import com.example.ramadan.FastLog
import com.example.ramadan.ImsakiyahRow
import com.example.ramadan.Prep
import com.example.ramadan.RamadanCalendar
import com.example.ramadan.RamadanInfo
import com.example.ramadan.RamadanLog
import com.example.ui.daily.CheckDot
import com.example.ui.daily.Choice
import com.example.ui.daily.Choices
import com.example.ui.daily.DailyPage
import com.example.ui.daily.Ring
import com.example.ui.daily.Stat
import com.example.ui.daily.clock
import com.example.ui.daily.gap
import com.example.ui.daily.rememberNow
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.StepButton
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class RamadanTab(val title: String) { TODAY("النهارده"), TIMES("الإمساكية"), FASTS("الصيام والقضاء") }

/** "٨ فبراير" */
internal fun shortDate(at: Long): String = com.example.domain.ArabicText.toArabicDigits(SimpleDateFormat("d", Locale.US).format(Date(at))) +
    " " + listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")[SimpleDateFormat("M", Locale.US).format(Date(at)).toInt() - 1]

internal fun weekDay(at: Long): String =
    listOf("الأحد", "الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت")[java.util.Calendar.getInstance().apply { timeInMillis = at }.get(java.util.Calendar.DAY_OF_WEEK) - 1]

/** Everything about the month: getting ready for it, its times, its days and its nights. */
@Composable
fun RamadanScreen(viewModel: NoorMainViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val settings by viewModel.settings.collectAsState()
    val now by rememberNow()
    val info = remember(settings.hijriAdjustment, settings.place, now / 60_000L) { RamadanCalendar.info(settings, now) }
    val rows = remember(info.firstDay, settings) { RamadanCalendar.imsakiyah(info, settings) }
    var tab by rememberSaveable { mutableStateOf(RamadanTab.TODAY) }

    DailyPage(palette) {
        Hero(info, rows, now, palette)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
            RamadanTab.entries.forEach { t -> Choice(t.title, tab == t, palette, Modifier.weight(1f).testTag("ramadan_${t.name}")) { tab = t } }
        }
        when (tab) {
            RamadanTab.TODAY -> {
                if (info.inside) DayDeeds(info, now, palette) else Preparation(info, palette, onOpen)
                Nights(viewModel, info, rows, now, palette, onOpen)
                KhatmahPlan(viewModel, info, palette, onOpen)
            }
            RamadanTab.TIMES -> Times(viewModel, info, rows, palette, onOpen)
            RamadanTab.FASTS -> Fasts(info, palette)
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Hero(info: RamadanInfo, rows: List<ImsakiyahRow>, now: Long, palette: NoorPalette) {
    val shape = RoundedCornerShape(24.dp)
    val gold = Color(0xFFEBC766)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Brush.verticalGradient(listOf(Color(0xFF0B1433), Color(0xFF2A2458), Color(0xFF6B3F63)))).padding(18.dp).testTag("ramadan_hero"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("🌙 رمضان ${ar(info.hijriYear)}", color = gold, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp)
        if (!info.inside) {
            Text(if (info.daysLeft == 1) "بكرة" else "باقي ${ar(info.daysLeft)} يوم", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 34.sp)
            Text("المتوقع ${weekDay(info.firstNoon)} ${shortDate(info.firstNoon)}، والمؤكد بعد رؤية الهلال", color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            return@Column
        }
        Text("اليوم ${ar(info.dayNumber)} من ${ar(info.length)}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 24.sp)
        val times = rows.getOrNull(info.dayNumber - 1)?.times
        if (times != null) {
            val fajr = times.epochMillis(Prayer.FAJR)
            val maghrib = times.epochMillis(Prayer.MAGHRIB)
            Text(
                when {
                    now < fajr -> "السحور لحد ${clock(fajr)} • باقي ${gap(fajr - now)}"
                    now < maghrib -> "الإفطار ${clock(maghrib)} • باقي ${gap(maghrib - now)}"
                    else -> "تقبّل الله صيامك 🤲"
                }, color = gold, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 4.dp)
            )
            if (now >= maghrib) Text("«ذهب الظمأ وابتلّت العروق وثبت الأجر إن شاء الله» رواه أبو داود", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun Preparation(info: RamadanInfo, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val log = remember { RamadanLog.get(context) }
    val state by log.state.collectAsState()
    val owed = remember { FastLog.get(context) }.state.collectAsState().value.owed
    val list = Prep.entries.filter { it != Prep.QADA || owed > 0 || state.isReady(info.hijriYear, it) }
    val done = list.count { state.isReady(info.hijriYear, it) }
    Panel(palette) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("استعد من دلوقتي", palette)
                Label("خلصت ${ar(done)} من ${ar(list.size)}", palette)
            }
            Ring(done / list.size.toFloat(), palette, size = 54.dp) { Text(ar(done), color = palette.accent, fontWeight = FontWeight.Bold) }
        }
        list.forEach { p ->
            val ready = state.isReady(info.hijriYear, p)
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CheckDot(ready, palette, p.title) { log.togglePrep(info.hijriYear, p) }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text(if (p == Prep.QADA && owed > 0) "${p.title} (${ar(owed)} يوم)" else p.title, color = if (ready) palette.textSecondary else palette.text, fontWeight = FontWeight.Bold)
                    Label(if (info.daysLeft > p.from) "${p.hint} • وقته بعد ${ar(info.daysLeft - p.from)} يوم" else p.hint, palette)
                }
                p.opens?.let { key -> Choice("افتح", false, palette) { onOpen(key) } }
            }
        }
    }
}

@Composable
private fun DayDeeds(info: RamadanInfo, now: Long, palette: NoorPalette) {
    val context = LocalContext.current
    val fasts = remember { FastLog.get(context) }
    val fast by fasts.state.collectAsState()
    val log = remember { RamadanLog.get(context) }
    val state by log.state.collectAsState()
    Panel(palette, highlighted = true) {
        Title("يومك", palette)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 8.dp)) {
            listOf(FastKind.RAMADAN to "صايم الحمد لله", FastKind.BROKEN to "فطرت، عليّ قضاء").forEach { (k, label) ->
                Choice(label, fast.of(info.today) == k, palette, Modifier.weight(1f), if (k == FastKind.RAMADAN) palette.highlight else palette.error) {
                    fasts.set(info.today, if (fast.of(info.today) == k) FastKind.NONE else k)
                }
            }
        }
        Deed.entries.filter { it != Deed.ITIKAF || info.dayNumber >= info.length - 10 }.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                pair.forEach { d ->
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                        CheckDot(state.has(info.today, d), palette, d.arabicName) { log.toggle(info.today, d) }
                        Text("${d.glyph} ${d.arabicName}", color = palette.text, modifier = Modifier.padding(start = 8.dp))
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Nights(viewModel: NoorMainViewModel, info: RamadanInfo, rows: List<ImsakiyahRow>, now: Long, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val log = remember { RamadanLog.get(context) }
    val state by log.state.collectAsState()
    val night = RamadanCalendar.night(info, now, rows.getOrNull((info.dayNumber - 1).coerceAtLeast(0))?.times) ?: return
    val fastDay = info.firstDay + night - 1
    val lastTen = night > 20
    val odd = night % 2 == 1
    Panel(palette, highlighted = lastTen) {
        Title(if (lastTen && odd) "ليلة ${ar(night)} ✨ ليلة وترية" else "تراويح ليلة ${ar(night)}", palette)
        val juz = night.coerceIn(1, 30)
        val starts = ReadingStats.JUZ_START_PAGES
        val end = if (juz == 30) 604 else starts[juz] - 1
        Label("لو بتختم في التراويح: الجزء ${ar(juz)} (من صفحة ${ar(starts[juz - 1])} لـ ${ar(end)})", palette, Modifier.padding(vertical = 4.dp))
        Text("صليت كام ركعة؟", color = palette.text)
        val prayed = state.taraweeh[fastDay] ?: 0
        Choices(listOf(2, 4, 8, 10, 12, 20).map { it to ar(it) }, { it == prayed }, palette) { n -> log.setTaraweeh(fastDay, if (n == prayed) 0 else n) }
        if (lastTen) {
            Label("«تحرّوا ليلة القدر في الوتر من العشر الأواخر من رمضان» رواه البخاري", palette)
            Text("اللهم إنك عفوٌّ تحب العفو فاعفُ عني", color = palette.accent, fontFamily = AmiriFontFamily, fontSize = 22.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            BigAction("افتح الجزء", palette, Modifier.weight(1f)) { viewModel.openPage(starts[juz - 1]); onOpen("MUSHAF") }
            BigAction("قسّمه على الركعات", palette, Modifier.weight(1f), filled = false) { onOpen("qiyam") }
        }
    }
}

@Composable
private fun KhatmahPlan(viewModel: NoorMainViewModel, info: RamadanInfo, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val log = remember { RamadanLog.get(context) }
    val state by log.state.collectAsState()
    val khatmat by viewModel.khatmat.collectAsState()
    val days = if (info.inside) info.length - info.dayNumber + 1 else info.length
    val pages = RamadanCalendar.pagesPerDay(state.khatmat, days)
    Panel(palette) {
        Title("ناوي تختم كام مرة؟", palette)
        Choices(listOf(1, 2, 3, 4, 5).map { it to ar(it) }, { it == state.khatmat }, palette) { log.setKhatmat(it) }
        Text("${ar(pages)} صفحة في اليوم", color = palette.text, style = MaterialTheme.typography.titleMedium)
        Label("يعني ${ar(kotlin.math.ceil(pages / 5.0).toInt())} صفحات تقريباً بعد كل صلاة", palette)
        val title = "ختمة رمضان ${ar(info.hijriYear)}"
        when {
            khatmat.any { it.title == title } -> BigAction("افتح ختمتي", palette, Modifier.fillMaxWidth().padding(top = 8.dp)) { onOpen("khatmat") }
            info.inside -> BigAction("ابدأ ختمة رمضان", palette, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                viewModel.createKhatmah(title, KhatmahKind.READING, (days + state.khatmat - 1) / state.khatmat)
            }
            else -> Label("زرار البداية هيظهر هنا أول يوم رمضان.", palette, Modifier.padding(top = 6.dp))
        }
    }
}

@Composable
private fun Times(viewModel: NoorMainViewModel, info: RamadanInfo, rows: List<ImsakiyahRow>, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val settings by viewModel.settings.collectAsState()
    if (rows.isEmpty()) {
        Panel(palette) {
            Label("حدّد مدينتك عشان نحسبلك الإمساكية.", palette, Modifier.padding(bottom = 8.dp))
            BigAction("اختار مدينتي", palette, Modifier.fillMaxWidth()) { onOpen("PRAYER_ADHKAR") }
        }
        return
    }
    Panel(palette) {
        Title("إمساكية ${settings.place?.nameArabic.orEmpty()}", palette)
        Label("الأكل والشرب مباح لحد أذان الفجر.", palette, Modifier.padding(bottom = 6.dp))
        val columns = listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
            Cell("رمضان", palette.accent, 1.5f, true)
            columns.forEach { Cell(it.arabicName, palette.accent, 1f, true) }
        }
        rows.forEach { r ->
            val today = r.day == info.dayNumber
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                    .background(if (today) palette.accent.copy(alpha = 0.22f) else if (r.day % 2 == 0) palette.surface.copy(alpha = 0.6f) else Color.Transparent)
                    .padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Cell("${ar(r.day)} • ${shortDate(r.noon)}", palette.text, 1.5f, today)
                columns.forEach { p -> Cell(short(r.times.minutes.getValue(p)), if (p == Prayer.FAJR || p == Prayer.MAGHRIB) palette.accent else palette.text, 1f, today || p == Prayer.MAGHRIB) }
            }
        }
        BigAction("شارك الإمساكية كصورة", palette, Modifier.fillMaxWidth().padding(top = 10.dp).testTag("imsakiyah_share")) {
            ImsakiyahImage.share(context, info, rows, settings.place?.nameArabic.orEmpty())
        }
    }
    Panel(palette) {
        Title("ثبت الهلال في يوم تاني؟", palette)
        Label("قدّم أو أخّر التاريخ الهجري، وكل المواعيد هتتظبط عليه.", palette)
        Choices(listOf(-1 to "بعد بيوم", 0 to "زي الحساب", 1 to "قبل بيوم"), { it == settings.hijriAdjustment }, palette) { viewModel.setHijriAdjustment(it) }
    }
}

internal fun short(minutes: Int): String = com.example.domain.ArabicText.toArabicDigits("%d:%02d".format(Locale.US, (minutes / 60 + 11) % 12 + 1, minutes % 60))

@Composable
private fun androidx.compose.foundation.layout.RowScope.Cell(text: String, color: Color, weight: Float, bold: Boolean) {
    Text(text, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(weight))
}

@Composable
private fun Fasts(info: RamadanInfo, palette: NoorPalette) {
    val context = LocalContext.current
    val log = remember { FastLog.get(context) }
    val state by log.state.collectAsState()
    val today = epochDayOf(System.currentTimeMillis())
    Panel(palette, highlighted = state.owed > 0) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("أيام عليك قضاؤها", palette)
                Label(
                    when {
                        state.owed == 0 -> "مفيش حاجة عليك 🌿"
                        !info.inside && info.daysLeft < state.owed -> "الباقي على رمضان ${ar(info.daysLeft)} يوم بس، ابدأ النهارده"
                        !info.inside -> "قبل رمضان: يوم كل ${ar((info.daysLeft / state.owed).coerceAtLeast(1))} أيام تقريباً وتخلص"
                        else -> "بعد رمضان إن شاء الله"
                    }, palette
                )
            }
            StepButton("−", palette) { log.setOwed(state.owed - 1) }
            Text(ar(state.owed), color = palette.accent, fontWeight = FontWeight.Bold, fontSize = 26.sp, modifier = Modifier.width(54.dp), textAlign = TextAlign.Center)
            StepButton("+", palette) { log.setOwed(state.owed + 1) }
        }
        if (!info.inside) {
            Title("النهارده", palette, Modifier.padding(top = 12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                listOf(FastKind.QADA to "صايم قضاء", FastKind.SUNNAH to "صايم تطوّع").forEach { (k, label) ->
                    Choice(label, state.of(today) == k, palette, Modifier.weight(1f).testTag("fast_${k.name}")) { log.set(today, if (state.of(today) == k) FastKind.NONE else k) }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            Stat(ar(state.count(FastKind.RAMADAN)), "يوم رمضان", palette)
            Stat(ar(state.count(FastKind.QADA)), "قضاء", palette)
            Stat(ar(state.count(FastKind.SUNNAH)), "تطوّع", palette)
        }
    }

    // The month as a grid while it runs, otherwise the last five weeks.
    val range = if (info.inside) info.days else today - 34..today
    var picked by remember { mutableLongStateOf(-1L) }
    Panel(palette) {
        Title(if (info.inside) "أيام رمضان" else "آخر ٥ أسابيع", palette, Modifier.padding(bottom = 6.dp))
        range.toList().chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                week.forEach { d ->
                    val k = state.of(d)
                    val label = if (info.inside) ar((d - info.firstDay + 1).toInt()) else ar(dayOfMonth(d))
                    Box(
                        Modifier.weight(1f).aspectRatio(1f).clip(RoundedCornerShape(10.dp)).background(colorOf(k, palette))
                            .border(if (d == picked || d == today) 2.dp else 0.dp, if (d == picked) palette.text else if (d == today) palette.accent else Color.Transparent, RoundedCornerShape(10.dp))
                            .clickable(enabled = d <= today) { picked = if (picked == d) -1L else d },
                        contentAlignment = Alignment.Center
                    ) { Text(label, color = if (k == FastKind.NONE) palette.textSecondary else palette.background, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge) }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        if (picked in range) {
            val kinds = if (picked in info.days) listOf(FastKind.RAMADAN, FastKind.BROKEN, FastKind.NONE) else listOf(FastKind.SUNNAH, FastKind.QADA, FastKind.NONE)
            Choices(kinds.map { it to it.arabicName }, { it == state.of(picked) }, palette) { log.set(picked, it) }
        } else Label("دوس على أي يوم عشان تسجّله.", palette, Modifier.padding(top = 4.dp))
    }
}

private fun dayOfMonth(epochDay: Long): Int =
    java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("UTC")).apply { timeInMillis = epochDay * RamadanInfo.DAY_MS }.get(java.util.Calendar.DAY_OF_MONTH)

private fun colorOf(k: FastKind, palette: NoorPalette): Color = when (k) {
    FastKind.NONE -> palette.surface
    FastKind.RAMADAN, FastKind.SUNNAH -> palette.highlight
    FastKind.BROKEN -> palette.error
    FastKind.QADA -> palette.accent
}

/** The month on the home page: a countdown before it, and today's fast during it. */
@Composable
internal fun RamadanToday(settings: com.example.data.prefs.NoorSettings, now: Long, palette: NoorPalette, onOpen: (String) -> Unit) {
    val info = remember(settings.hijriAdjustment, settings.place, now / 600_000L) { RamadanCalendar.info(settings, now) }
    if (!info.inside && info.daysLeft > 60) return
    val context = LocalContext.current
    val fasts = remember { FastLog.get(context) }
    val state by fasts.state.collectAsState()
    Panel(palette, Modifier.testTag("today_ramadan"), highlighted = info.inside, onClick = { onOpen("ramadan") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title(if (info.inside) "اليوم ${ar(info.dayNumber)} من رمضان" else "رمضان بعد ${ar(info.daysLeft)} يوم", palette)
                Label(
                    when {
                        info.inside && state.of(info.today) == FastKind.NONE -> "سجّل صيام النهارده"
                        info.inside -> state.of(info.today).arabicName
                        state.owed > 0 -> "عليك ${ar(state.owed)} يوم قضاء قبله"
                        else -> "جهّز نفسك من دلوقتي"
                    }, palette
                )
            }
            if (info.inside) CheckDot(state.of(info.today) == FastKind.RAMADAN, palette, "صايم النهارده") {
                fasts.set(info.today, if (state.of(info.today) == FastKind.RAMADAN) FastKind.NONE else FastKind.RAMADAN)
            } else Text("🌙", fontSize = 26.sp)
        }
    }
}
