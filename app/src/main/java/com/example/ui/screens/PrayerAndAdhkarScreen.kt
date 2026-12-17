package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.data.local.QuranStaticCatalog
import com.example.data.model.ZekrItem
import com.example.domain.ArabicText
import com.example.domain.Prayer
import com.example.ui.components.NoorCard
import com.example.ui.components.Pill
import com.example.ui.components.SectionHeader
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.ui.viewmodel.PrayerDay
import com.example.util.LocationAndQiblaManager
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PrayerAndAdhkarScreen(viewModel: NoorMainViewModel, onOpenMushaf: () -> Unit = {}) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val day by viewModel.prayerDay.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val updatingLocation by viewModel.isUpdatingLocation.collectAsState()
    val counters by viewModel.todayCounters.collectAsState()
    var showCityPicker by remember { mutableStateOf(false) }
    var adhkarCategory by remember { mutableStateOf(QuranStaticCatalog.adhkarCatalog.first().category) }

    val locationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result.values.any { it }) viewModel.updateDeviceLocationFromGps()
        else viewModel.showMessage("بدون إذن الموقع يمكنك اختيار مدينتك من القائمة")
    }
    val requestGps = {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (granted) viewModel.updateDeviceLocationFromGps()
        else locationPermission.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION))
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---------- Location ----------
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.card)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.LocationOn, contentDescription = null, tint = palette.accent)
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(settings.place?.nameArabic ?: "لم يتم تحديد الموقع", style = MaterialTheme.typography.titleSmall, color = palette.text)
                    Text(settings.effectiveMethod.arabicName, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
                if (updatingLocation) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.accent)
                } else {
                    IconButton(onClick = requestGps, modifier = Modifier.testTag("gps_button")) {
                        Icon(Icons.Default.MyLocation, contentDescription = "تحديد موقعي", tint = palette.accent)
                    }
                }
                TextButton(onClick = { showCityPicker = true }) { Text("تغيير", color = palette.accent) }
            }
        }

        val prayerDay = day
        if (prayerDay == null) {
            item {
                NoorCard(highlighted = true) {
                    Text("حدّد موقعك لحساب مواقيت الصلاة واتجاه القبلة بدقة", style = MaterialTheme.typography.titleMedium, color = palette.text)
                    Text("الحساب يتم على جهازك بدون إنترنت، وفق طريقة بلدك تلقائياً.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = requestGps, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background)) {
                            Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(" موقعي الحالي")
                        }
                        OutlinedButton(onClick = { showCityPicker = true }) { Text("اختيار مدينة", color = palette.accent) }
                    }
                }
            }
        } else {
            item { NextPrayerHero(prayerDay, palette) }
            item { RamadanCard(viewModel, prayerDay, palette, onOpenMushaf) }
            item {
                NoorCard {
                    Prayer.entries.forEach { prayer ->
                        PrayerRow(
                            prayer = prayer,
                            time = prayerDay.today.formatted(prayer),
                            alertOn = prayer in settings.prayerAlerts,
                            palette = palette,
                            onToggleAlert = { viewModel.setPrayerAlert(prayer, prayer !in settings.prayerAlerts) }
                        )
                    }
                }
            }
            item { QiblaCompassCard(viewModel, prayerDay, palette) }
            item { OccasionsCard(prayerDay, settings.hijriAdjustment, palette) }
        }

        // ---------- Morning briefing ----------
        item {
            val playing by viewModel.briefingPlaying.collectAsState()
            NoorCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("☀️ النشرة الصباحية الصوتية", style = MaterialTheme.typography.titleSmall, color = palette.accent)
                        Text("آية اليوم بصوت القارئ، ومعناها، وذكر، وورد ختمتك، والصلاة القادمة. اسمعها وانت بتلبس.", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                    Button(
                        onClick = { if (playing) viewModel.stopMorningBriefing() else viewModel.playMorningBriefing() },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                        modifier = Modifier.testTag("briefing_play")
                    ) { Text(if (playing) "إيقاف" else "استمع") }
                }
            }
        }

        // ---------- Sebha ----------
        item { SebhaCard(count = counters["sebha"] ?: 0, palette = palette, onCount = { viewModel.setCounter("sebha", it) }) }

        // ---------- Adhkar ----------
        item { SectionHeader(title = "الأذكار", subtitle = "اضغط على الذكر للعدّ، ويُحفظ تقدمك لليوم", icon = Icons.Default.TouchApp) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                QuranStaticCatalog.adhkarCatalog.map { it.category }.distinct().forEach { cat ->
                    FilterChip(
                        selected = adhkarCategory == cat,
                        onClick = { adhkarCategory = cat },
                        label = { Text(cat) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent, labelColor = palette.textSecondary)
                    )
                }
            }
        }
        items(QuranStaticCatalog.adhkarCatalog.filter { it.category == adhkarCategory }, key = { it.id }) { zekr ->
            ZekrCard(
                zekr = zekr,
                count = counters[zekr.id] ?: 0,
                palette = palette,
                onCount = { newCount ->
                    viewModel.setCounter(zekr.id, newCount)
                    if (newCount == zekr.targetCount) {
                        viewModel.recordAdhkarCompleted(zekr.category, zekr.arabicText.take(40), newCount, zekr.targetCount)
                    }
                }
            )
        }

        // ---------- Daily checklist ----------
        item { SectionHeader(title = "وردي اليومي", subtitle = "يتجدد كل يوم تلقائياً", icon = Icons.Default.CheckCircle) }
        item {
            NoorCard {
                QuranStaticCatalog.dailyDhikrChecklist.forEach { (id, label) ->
                    val done = (counters[id] ?: 0) > 0
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { viewModel.setCounter(id, if (done) 0 else 1) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (done) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            contentDescription = null,
                            tint = if (done) palette.highlight else palette.textSecondary
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(label, color = if (done) palette.textSecondary else palette.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                val doneCount = QuranStaticCatalog.dailyDhikrChecklist.count { (counters[it.first] ?: 0) > 0 }
                Text(
                    "أنجزت ${arabicNumber(doneCount)} من ${arabicNumber(QuranStaticCatalog.dailyDhikrChecklist.size)}",
                    style = MaterialTheme.typography.labelMedium,
                    color = palette.accent,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }

    if (showCityPicker) {
        CityPickerDialog(
            palette = palette,
            onDismiss = { showCityPicker = false },
            onSelect = { city ->
                showCityPicker = false
                viewModel.selectCityForPrayer(city)
            },
            onUseGps = {
                showCityPicker = false
                requestGps()
            }
        )
    }
}

@Composable
private fun NextPrayerHero(day: PrayerDay, palette: NoorPalette) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    val upcoming = Prayer.entries.firstOrNull { day.today.epochMillis(it) > now }
    val (nextPrayer, nextMillis) = if (upcoming != null) upcoming to day.today.epochMillis(upcoming)
    else Prayer.FAJR to day.tomorrow.epochMillis(Prayer.FAJR)
    val remaining = ((nextMillis - now) / 1000).coerceAtLeast(0)
    val h = remaining / 3600
    val m = (remaining % 3600) / 60
    val s = remaining % 60
    val countdown = ArabicText.toArabicDigits(String.format(java.util.Locale.US, "%02d:%02d:%02d", h, m, s))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(listOf(palette.elevated, palette.card, palette.surface)))
            .border(1.dp, palette.accent.copy(alpha = 0.45f), RoundedCornerShape(24.dp))
            .padding(18.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Text(day.hijri.formatArabic(), fontFamily = AmiriFontFamily, fontSize = 18.sp, color = palette.accentLight)
            Spacer(modifier = Modifier.height(6.dp))
            Text("الصلاة القادمة", style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
            Text(
                nextPrayer.arabicName,
                fontFamily = AmiriFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 34.sp,
                color = palette.accent
            )
            Text(countdown, style = MaterialTheme.typography.headlineMedium, color = palette.text, modifier = Modifier.testTag("prayer_countdown"))
            Text(
                "عند ${ArabicText.toArabicDigits(if (upcoming != null) day.today.formatted(nextPrayer) else day.tomorrow.formatted(Prayer.FAJR))}",
                style = MaterialTheme.typography.bodyMedium,
                color = palette.textSecondary
            )
        }
    }
}

@Composable
private fun PrayerRow(prayer: Prayer, time: String, alertOn: Boolean, palette: NoorPalette, onToggleAlert: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(prayer.arabicName, style = MaterialTheme.typography.titleMedium, color = palette.text, modifier = Modifier.weight(1f))
        Text(ArabicText.toArabicDigits(time), style = MaterialTheme.typography.titleMedium, color = palette.accent)
        IconButton(onClick = onToggleAlert) {
            Icon(
                if (alertOn) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                contentDescription = if (alertOn) "إيقاف تنبيه ${prayer.arabicName}" else "تفعيل تنبيه ${prayer.arabicName}",
                tint = if (alertOn) palette.accent else palette.textSecondary.copy(alpha = 0.5f)
            )
        }
    }
}

@Composable
private fun QiblaCompassCard(viewModel: NoorMainViewModel, day: PrayerDay, palette: NoorPalette) {
    val haptics = LocalHapticFeedback.current
    val qibla = remember(day.place) { LocationAndQiblaManager.qiblaBearing(day.place.latitude, day.place.longitude) }
    val distance = remember(day.place) { LocationAndQiblaManager.distanceToKaabaKm(day.place.latitude, day.place.longitude) }
    var heading by remember { mutableStateOf<Float?>(null) }
    var accuracy by remember { mutableStateOf(3) }
    var continuous by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(day.place) {
        viewModel.compassFlow().collect { reading ->
            val target = reading.headingDegrees
            // Shortest-path rotation so the dial never spins the long way around 0°/360°.
            val delta = ((target - continuous) % 360f + 540f) % 360f - 180f
            continuous += delta
            heading = target
            accuracy = reading.accuracy
        }
    }
    val dialRotation by animateFloatAsState(-continuous, animationSpec = spring(stiffness = 120f), label = "dial")
    val diff = heading?.let { ((qibla - it) % 360f + 540f) % 360f - 180f }
    val aligned = diff != null && abs(diff) < 4f
    var wasAligned by remember { mutableStateOf(false) }
    LaunchedEffect(aligned) {
        if (aligned && !wasAligned) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        wasAligned = aligned
    }
    val ringColor by animateColorAsState(if (aligned) palette.highlight else palette.accent, label = "ring")
    val accent = palette.accent
    val text = palette.textSecondary
    val highlight = palette.highlight

    NoorCard(highlighted = aligned) {
        SectionHeader(
            title = "اتجاه القبلة",
            subtitle = "${arabicNumber(qibla.toInt())}° من الشمال الحقيقي • ${arabicNumber(distance)} كم إلى الكعبة",
            icon = Icons.Default.Explore
        )
        Spacer(modifier = Modifier.height(12.dp))
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(240.dp).rotate(dialRotation)) {
                val r = size.minDimension / 2
                val c = Offset(size.width / 2, size.height / 2)
                drawCircle(ringColor.copy(alpha = 0.12f), radius = r)
                drawCircle(ringColor, radius = r - 2.dp.toPx(), style = Stroke(3.dp.toPx()))
                for (deg in 0 until 360 step 10) {
                    val major = deg % 90 == 0
                    val len = if (major) 16.dp.toPx() else 8.dp.toPx()
                    val a = Math.toRadians(deg.toDouble() - 90)
                    val outer = Offset(c.x + (r - 6.dp.toPx()) * cos(a).toFloat(), c.y + (r - 6.dp.toPx()) * sin(a).toFloat())
                    val inner = Offset(c.x + (r - 6.dp.toPx() - len) * cos(a).toFloat(), c.y + (r - 6.dp.toPx() - len) * sin(a).toFloat())
                    drawLine(if (deg == 0) highlight else text, inner, outer, strokeWidth = if (major) 3.dp.toPx() else 1.5.dp.toPx(), cap = StrokeCap.Round)
                }
                // Qibla needle with a Kaaba marker.
                rotate(qibla, pivot = c) {
                    val tip = Offset(c.x, c.y - r + 26.dp.toPx())
                    val path = Path().apply {
                        moveTo(tip.x, tip.y)
                        lineTo(c.x - 10.dp.toPx(), c.y)
                        lineTo(c.x + 10.dp.toPx(), c.y)
                        close()
                    }
                    drawPath(path, accent)
                    val kaabaSize = 22.dp.toPx()
                    drawRect(
                        color = androidx.compose.ui.graphics.Color(0xFF111111),
                        topLeft = Offset(tip.x - kaabaSize / 2, tip.y - kaabaSize - 2.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(kaabaSize, kaabaSize)
                    )
                    drawRect(
                        color = accent,
                        topLeft = Offset(tip.x - kaabaSize / 2, tip.y - kaabaSize + 4.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(kaabaSize, 3.dp.toPx())
                    )
                }
                drawCircle(accent, radius = 7.dp.toPx(), center = c)
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            when {
                heading == null -> "البوصلة غير متاحة على هذا الجهاز — استخدم الزاوية ${arabicNumber(qibla.toInt())}° من الشمال"
                aligned -> "أنت متجه إلى القبلة ✓"
                diff!! > 0 -> "استدر يميناً ${arabicNumber(abs(diff).toInt())}°"
                else -> "استدر يساراً ${arabicNumber(abs(diff).toInt())}°"
            },
            style = MaterialTheme.typography.titleMedium,
            color = if (aligned) palette.highlight else palette.text,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
        if (heading != null && accuracy < 2) {
            Text(
                "دقة البوصلة منخفضة: حرّك الهاتف على شكل رقم ٨ لمعايرتها وابتعد عن المعادن",
                style = MaterialTheme.typography.bodySmall,
                color = palette.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            )
        }
    }
}

@Composable
private fun SebhaCard(count: Int, palette: NoorPalette, onCount: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    var target by remember { mutableStateOf(33) }
    val progress by animateFloatAsState((count % target) / target.toFloat(), animationSpec = tween(200), label = "sebha")
    val rounds = count / target
    val accent = palette.accent
    val track = palette.accent.copy(alpha = 0.15f)
    NoorCard {
        SectionHeader(title = "السبحة الإلكترونية", subtitle = "اضغط على الدائرة للتسبيح", icon = Icons.Default.TouchApp) {
            IconButton(onClick = { onCount(0) }) { Icon(Icons.Default.Refresh, contentDescription = "تصفير", tint = palette.accent) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            listOf(33, 99, 100).forEach { t ->
                FilterChip(
                    selected = target == t,
                    onClick = { target = t },
                    label = { Text(arabicNumber(t)) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent)
                )
            }
        }
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    .size(170.dp)
                    .clip(CircleShape)
                    .clickable {
                        val next = count + 1
                        onCount(next)
                        haptics.performHapticFeedback(if (next % target == 0) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
                    }
                    .testTag("sebha_button"),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 10.dp.toPx()
                    drawCircle(track, radius = size.minDimension / 2 - stroke / 2, style = Stroke(stroke))
                    drawArc(
                        accent, -90f, 360f * progress, false,
                        topLeft = Offset(stroke / 2, stroke / 2),
                        size = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke),
                        style = Stroke(stroke, cap = StrokeCap.Round)
                    )
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(arabicNumber(count % target), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = palette.text)
                    Text("الدورات: ${arabicNumber(rounds)} • المجموع ${arabicNumber(count)}", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
            }
        }
    }
}

@Composable
private fun ZekrCard(zekr: ZekrItem, count: Int, palette: NoorPalette, onCount: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    val done = count >= zekr.targetCount
    val progress by animateFloatAsState((count.toFloat() / zekr.targetCount).coerceAtMost(1f), label = "zekr")
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (done) palette.highlight.copy(alpha = 0.10f) else palette.card)
            .border(1.dp, if (done) palette.highlight.copy(alpha = 0.5f) else palette.accent.copy(alpha = 0.18f), RoundedCornerShape(18.dp))
            .clickable(enabled = !done) {
                onCount(count + 1)
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
            .padding(14.dp)
    ) {
        Text(zekr.arabicText, fontFamily = AmiriFontFamily, fontSize = 19.sp, lineHeight = 34.sp, color = palette.text)
        if (zekr.virtue.isNotBlank()) {
            Text(zekr.virtue, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary, modifier = Modifier.padding(top = 6.dp))
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            androidx.compose.material3.LinearProgressIndicator(
                progress = { progress },
                color = if (done) palette.highlight else palette.accent,
                trackColor = palette.accent.copy(alpha = 0.12f),
                strokeCap = StrokeCap.Round,
                modifier = Modifier.weight(1f).height(6.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Pill("${arabicNumber(count.coerceAtMost(zekr.targetCount))} / ${arabicNumber(zekr.targetCount)}", emphasized = done)
            if (count > 0) {
                TextButton(onClick = { onCount(0) }) { Text("إعادة", color = palette.textSecondary, style = MaterialTheme.typography.labelSmall) }
            }
        }
    }
}

@Composable
private fun CityPickerDialog(
    palette: NoorPalette,
    onDismiss: () -> Unit,
    onSelect: (QuranStaticCatalog.City) -> Unit,
    onUseGps: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = QuranStaticCatalog.supportedCities.filter { query.isBlank() || ArabicText.normalize(it.nameArabic).contains(ArabicText.normalize(query)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("اختر مدينتك", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, color = palette.accent) },
        text = {
            Column {
                OutlinedButton(onClick = onUseGps, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Default.MyLocation, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                    Text(" استخدم موقعي الحالي (الأدق)", color = palette.accent)
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("ابحث عن مدينة") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    colors = noorFieldColors(palette),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
                )
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                    items(filtered, key = { it.nameArabic }) { city ->
                        Text(
                            city.nameArabic,
                            color = palette.text,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onSelect(city) }
                                .padding(vertical = 10.dp, horizontal = 6.dp)
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("إغلاق", color = palette.accent) } }
    )
}
