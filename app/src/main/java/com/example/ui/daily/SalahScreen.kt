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
import com.example.daily.SalahLog
import com.example.daily.SalahStatus
import com.example.daily.SalahState
import com.example.daily.Sunnah
import com.example.widget.NoorWidgets

private val STATUSES = listOf(SalahStatus.JAMAAH, SalahStatus.ON_TIME, SalahStatus.LATE, SalahStatus.MISSED)

/** The prayer log: today and past days, the sunnah prayers, a month map and the qada balance. */
@Composable
fun SalahScreen(viewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val log = remember { SalahLog.get(context) }
    val state by log.state.collectAsState()
    val prayerDay by viewModel.prayerDay.collectAsState()
    val now by rememberNow()
    val today = epochDayOf(now)
    var back by rememberSaveable { mutableStateOf(0) }
    val day = today - back

    DailyPage(palette) {
        Panel(palette) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                Stat(ar(state.streak(today)), "يوم كامل\nمتواصل", palette)
                Stat("${ar((state.rate(today, 30) * 100).toInt())}٪", "التزام\nآخر شهر", palette)
                Stat(ar(state.qadaTotal), "صلاة\nقضاء", palette)
            }
        }
        Panel(palette) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton("→", palette) { if (back < 60) back++ }
                Text(dayTitle(day, today), color = palette.accent, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                if (back > 0) StepButton("←", palette) { back-- } else Spacer(Modifier.width(44.dp))
            }
            SalahLog.OBLIGATORY.forEach { p ->
                val status = state.day(day).of(p)
                val at = prayerDay?.today?.epochMillis(p)
                val open = day < today || at == null || at <= now
                Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(p.arabicName, color = palette.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (day == today && at != null) Label(clock(at), palette)
                        if (open) Text(
                            "عذر", color = if (status == SalahStatus.EXCUSED) palette.accent else palette.textSecondary.copy(alpha = 0.7f),
                            fontWeight = if (status == SalahStatus.EXCUSED) FontWeight.Bold else FontWeight.Normal,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { log.set(day, p, if (status == SalahStatus.EXCUSED) SalahStatus.NONE else SalahStatus.EXCUSED) }.padding(horizontal = 10.dp, vertical = 8.dp)
                        )
                    }
                    if (open) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        STATUSES.forEach { s ->
                            Choice(s.arabicName, status == s, palette, Modifier.weight(1f), color = statusColor(s, palette)) {
                                log.set(day, p, if (status == s) SalahStatus.NONE else s)
                                NoorWidgets.updateAll(context)
                            }
                        }
                    } else Label("لسه وقتها مجاش", palette)
                }
            }
            Title("السنن", palette, Modifier.padding(top = 14.dp))
            Choices(Sunnah.entries.map { it to it.arabicName }, { state.day(day).has(it) }, palette) { log.toggleSunnah(day, it) }
        }
        MonthMap(state, today, palette) { back = (today - it).toInt() }
        QadaCard(log, state, palette)
        Spacer(Modifier.height(12.dp))
    }
}

private fun dayTitle(day: Long, today: Long): String = when (today - day) {
    0L -> "النهارده"
    1L -> "امبارح"
    else -> java.text.SimpleDateFormat("EEEE d MMMM", java.util.Locale.forLanguageTag("ar-EG"))
        .apply { timeZone = java.util.TimeZone.getTimeZone("UTC") }.format(java.util.Date(day * 86_400_000L))
}

private fun statusColor(s: SalahStatus, palette: NoorPalette): Color = when (s) {
    SalahStatus.JAMAAH -> palette.accent
    SalahStatus.ON_TIME -> palette.highlight
    SalahStatus.LATE -> palette.accentMuted
    SalahStatus.MISSED -> palette.error
    else -> palette.textSecondary
}

/** The last five weeks: the fuller the square, the more prayers. Tap a day to open it. */
@Composable
private fun MonthMap(state: SalahState, today: Long, palette: NoorPalette, onPick: (Long) -> Unit) {
    Panel(palette) {
        Title("آخر ٥ أسابيع", palette)
        Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (4 downTo 0).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (6 downTo 0).forEach { i ->
                        val d = today - week * 7 - i
                        val day = state.day(d)
                        val n = day.prayedCount
                        Box(
                            Modifier.weight(1f).height(30.dp).clip(RoundedCornerShape(8.dp))
                                .background(if (n == 0) palette.surface else palette.highlight.copy(alpha = 0.15f + 0.17f * n))
                                .border(1.dp, if (day.of(Prayer.FAJR).prayed) palette.accent.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(8.dp))
                                .clickable { onPick(d) },
                            contentAlignment = Alignment.Center
                        ) { if (n > 0) Text(ar(n), color = palette.text, style = MaterialTheme.typography.labelSmall) }
                    }
                }
            }
        }
        Label("الإطار الذهبي يعني الفجر اتصلى.", palette, Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun QadaCard(log: SalahLog, state: SalahState, palette: NoorPalette) {
    var adding by rememberSaveable { mutableStateOf(false) }
    Panel(palette) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("القضاء", palette)
                Label("أي صلاة تعلّم عليها «فاتتني» بتتضاف هنا لوحدها.", palette)
            }
            Choice(if (adding) "تمام" else "أضف فوائت قديمة", adding, palette) { adding = !adding }
        }
        if (adding) {
            Label("قدّر عدد الأيام اللي فاتتك، وهيتضاف لكل صلاة.", palette, Modifier.padding(top = 8.dp))
            Choices(listOf(1 to "يوم", 7 to "أسبوع", 30 to "شهر", 365 to "سنة"), { false }, palette) { log.addQadaDays(it) }
        }
        SalahLog.OBLIGATORY.forEach { p ->
            val n = state.qada[p] ?: 0
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(p.arabicName, color = palette.text, modifier = Modifier.weight(1f))
                Text(ar(n), color = if (n > 0) palette.accent else palette.textSecondary, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.widthIn(min = 40.dp))
                StepButton("+", palette) { log.madeUp(p, -1) }
                Choice("قضيت واحدة", false, palette) { if (n > 0) log.madeUp(p) }
            }
        }
        if (state.qadaTotal > 0) {
            val most = state.qada.values.max()
            Label("لو قضيت مع كل صلاة صلاة، تخلّص بعد ${ar(most)} يوم بإذن الله.", palette, Modifier.padding(top = 10.dp))
        }
    }
}
