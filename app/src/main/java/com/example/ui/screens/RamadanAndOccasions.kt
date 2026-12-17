package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ArabicText
import com.example.domain.FastingCalendar
import com.example.domain.HijriOccasions
import com.example.domain.Prayer
import com.example.ui.components.NoorCard
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.ui.viewmodel.PrayerDay
import kotlinx.coroutines.delay
import java.util.Locale
import java.util.TimeZone

private fun countdown(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return ArabicText.toArabicDigits(String.format(Locale.US, "%02d:%02d:%02d", s / 3600, (s % 3600) / 60, s % 60))
}

/**
 * Ramadan mode: shown automatically during Ramadan (and as a "Ramadan is coming" card in the
 * last ten days of Sha'ban). Imsak / iftar countdown, the daily khatmah portion, and duas.
 */
@Composable
fun RamadanCard(viewModel: NoorMainViewModel, day: PrayerDay, palette: NoorPalette, onOpenMushaf: () -> Unit) {
    val h = day.hijri
    val inRamadan = h.month == FastingCalendar.RAMADAN
    val comingSoon = h.month == 8 && h.day >= 20
    if (!inRamadan && !comingSoon) return

    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(1000) } }

    val moonGold = Color(0xFFE9C46A)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF14213D), Color(0xFF1B3A4B), Color(0xFF0B2027))))
            .border(1.dp, moonGold.copy(alpha = 0.6f), RoundedCornerShape(24.dp))
            .padding(18.dp)
            .testTag("ramadan_card")
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            if (!inRamadan) {
                Text("🌙 رمضان على الأبواب", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = moonGold)
                val left = (30 - h.day).coerceAtLeast(1)
                Text("بقي نحو ${arabicNumber(left)} يوماً — «اللهم بلّغنا رمضان»", color = Color.White, textAlign = TextAlign.Center)
                Text("ابدأ الآن بوردٍ يومي وصيام من شعبان، فقد كان النبي ﷺ يكثر الصيام فيه.", style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.75f), textAlign = TextAlign.Center)
                return@Column
            }
            Text("🌙 رمضان كريم • اليوم ${arabicNumber(h.day)}", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = moonGold)
            val fajr = day.today.epochMillis(Prayer.FAJR)
            val imsak = fajr - 10 * 60_000L
            val maghrib = day.today.epochMillis(Prayer.MAGHRIB)
            val (label, target) = when {
                now < imsak -> "باقٍ على الإمساك" to imsak
                now < maghrib -> "باقٍ على الإفطار" to maghrib
                else -> "باقٍ على إمساك الغد" to (day.tomorrow.epochMillis(Prayer.FAJR) - 10 * 60_000L)
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(label, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelLarge)
            Text(countdown(target - now), style = MaterialTheme.typography.headlineMedium, color = Color.White, modifier = Modifier.testTag("ramadan_countdown"))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), modifier = Modifier.padding(top = 4.dp)) {
                Text("الإمساك ${ArabicText.toArabicDigits(formatClock(imsak, day.place.timeZoneId))}", color = moonGold, style = MaterialTheme.typography.bodyMedium)
                Text("الإفطار ${ArabicText.toArabicDigits(day.today.formatted(Prayer.MAGHRIB))}", color = moonGold, style = MaterialTheme.typography.bodyMedium)
            }
            val fastProgress = ((now - fajr).toFloat() / (maghrib - fajr).coerceAtLeast(1)).coerceIn(0f, 1f)
            if (now in fajr..maghrib) {
                LinearProgressIndicator(progress = { fastProgress }, color = moonGold, trackColor = Color.White.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))
            val dua = if (h.day >= 21) {
                "ليلة القدر في الوتر من العشر الأواخر:\n«اللهم إنك عفوّ تحب العفو فاعفُ عني» (رواه الترمذي)"
            } else {
                "دعاء الإفطار:\n«ذهب الظمأ وابتلّت العروق وثبت الأجر إن شاء الله» (رواه أبو داود)"
            }
            Text(dua, fontFamily = AmiriFontFamily, fontSize = 17.sp, color = Color.White, textAlign = TextAlign.Center)
            Spacer(modifier = Modifier.height(10.dp))
            val pages = FastingCalendar.ramadanPages(h.day)
            Text(
                "ختمة رمضان: ورد اليوم من صفحة ${arabicNumber(pages.first)} إلى ${arabicNumber(pages.last)} (${arabicNumber(pages.last - pages.first + 1)} صفحة)",
                color = Color.White.copy(alpha = 0.9f),
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = { viewModel.openPage(pages.first); onOpenMushaf() },
                colors = ButtonDefaults.buttonColors(containerColor = moonGold, contentColor = Color(0xFF14213D)),
                modifier = Modifier.padding(top = 6.dp)
            ) { Text("افتح ورد اليوم") }
        }
    }
}

private fun formatClock(millis: Long, tzId: String): String {
    val f = java.text.SimpleDateFormat("HH:mm", Locale.US)
    f.timeZone = TimeZone.getTimeZone(tzId)
    return f.format(java.util.Date(millis))
}

/** Upcoming Hijri occasions with a countdown in days. */
@Composable
fun OccasionsCard(day: PrayerDay, adjustment: Int, palette: NoorPalette) {
    val tz = remember(day.place.timeZoneId) { TimeZone.getTimeZone(day.place.timeZoneId) }
    val upcoming = remember(day.hijri, adjustment) { HijriOccasions.upcoming(System.currentTimeMillis(), tz, adjustment, count = 5) }
    if (upcoming.isEmpty()) return
    NoorCard {
        Text("المناسبات الهجرية القادمة", style = MaterialTheme.typography.titleMedium, color = palette.accent)
        Spacer(modifier = Modifier.height(6.dp))
        upcoming.forEach { u ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape).background(palette.accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (u.daysAway == 0) "اليوم" else arabicNumber(u.daysAway),
                        color = palette.accent,
                        style = if (u.daysAway == 0) MaterialTheme.typography.labelMedium else MaterialTheme.typography.titleMedium
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        u.occasion.name + if (u.occasion.fasting) " • يُستحب الصيام" else "",
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.text
                    )
                    Text("${u.hijri.formatArabic()} — ${u.occasion.note}", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                }
            }
        }
        Text("الأيام بالتقويم الهجري (أم القرى) وقد تختلف يوماً حسب رؤية الهلال في بلدك.", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, modifier = Modifier.padding(top = 4.dp))
    }
}
