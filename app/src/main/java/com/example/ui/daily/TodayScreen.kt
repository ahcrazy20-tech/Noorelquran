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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import com.example.i18n.Icon
import androidx.compose.material3.MaterialTheme
import com.example.i18n.Text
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
import com.example.daily.HifzPart
import com.example.daily.HomeCard
import com.example.daily.HomeLayoutStore
import com.example.daily.HifzPlanStore
import com.example.daily.NightTimes
import com.example.daily.QiyamLog
import com.example.daily.QiyamPlanner
import com.example.daily.SalahLog
import com.example.daily.SalahStatus
import com.example.data.khatmah.Khatmah
import com.example.data.khatmah.KhatmahKind
import com.example.data.khatmah.MUSHAF_PAGES
import com.example.ui.deep.DayPhase
import com.example.ui.viewmodel.PrayerDay
import com.example.widget.NoorWidgets
import java.util.Calendar

/**
 * The home page: what is next, and everything the day still asks for, each with one button that
 * gets the user straight to it.
 */
@Composable
fun TodayScreen(viewModel: NoorMainViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val now by rememberNow()
    val day by viewModel.prayerDay.collectAsState()
    val khatmat by viewModel.khatmat.collectAsState()
    val ready by viewModel.quranReady.collectAsState()
    val settings by viewModel.settings.collectAsState()
    val night = remember(settings, now / 600_000L) { QiyamPlanner.night(settings, now) }

    val context = LocalContext.current
    val layout by remember { HomeLayoutStore.get(context) }.layout.collectAsState()

    DailyPage(palette) {
        SearchBar(palette) { onOpen("search") }
        TravelNotice(viewModel, palette, onOpen)
        layout.visible.forEach { card ->
            key(card) {
                when (card) {
                    HomeCard.PRAYER -> NextPrayerCard(day, now, palette, onOpen)
                    HomeCard.MOSQUE -> PlaceCard(com.example.R.drawable.mosque_card, "مجلس النور", "ادخل المسجد، ولف حواليك، واسمع بصداه", "ادخل المسجد", "today_mosque", palette) { onOpen("mosque") }
                    HomeCard.HARAM -> PlaceCard(com.example.R.drawable.haram_card, "في رحاب الحرم", "طوف حوالين الكعبة، واتدرّب على العمرة", "ادخل الحرم", "today_haram", palette) { onOpen("haram") }
                    HomeCard.RAMADAN -> com.example.ui.ramadan.RamadanToday(settings, now, palette, onOpen)
                    HomeCard.TEACHER -> com.example.ui.teacher.TeacherToday(viewModel, palette, onOpen)
                    HomeCard.WIRD -> WirdCard(viewModel, khatmat, palette, onOpen)
                    HomeCard.HIFZ -> HifzCardToday(palette, onOpen)
                    HomeCard.APPOINTMENTS -> AppointmentsToday(viewModel, now, palette, onOpen)
                    HomeCard.QIYAM -> if (night != null) QiyamToday(night, now, palette, onOpen)
                    HomeCard.SHORTCUTS -> Shortcuts(layout.shortcuts, palette, onOpen)
                    HomeCard.AYAH -> if (ready) AyahOfTheDay(viewModel, palette, onOpen)
                }
            }
        }
        BigAction("رتّب الصفحة دي", palette, Modifier.fillMaxWidth().testTag("today_edit"), filled = false) { onOpen("home") }
        Spacer(Modifier.height(8.dp))
    }
}

/** Looks like a search box, and opens the search of the whole app. */
@Composable
private fun SearchBar(palette: NoorPalette, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(palette.card).border(1.dp, palette.accent.copy(alpha = 0.2f), shape)
            .clickable(onClick = onClick).testTag("today_search").padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Default.Search, contentDescription = null, tint = palette.accent)
        Text("دوّر على آية أو سورة أو شيخ أو ميزة", color = palette.textSecondary, modifier = Modifier.padding(horizontal = 10.dp))
    }
}

/** The door of a place that is walked into: the mosque, the Haram. */
@Composable
private fun PlaceCard(picture: Int, title: String, about: String, action: String, tag: String, palette: NoorPalette, onClick: () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    androidx.compose.foundation.layout.Box(
        Modifier.fillMaxWidth().aspectRatio(2.35f).clip(shape).border(1.dp, palette.accent.copy(alpha = 0.4f), shape)
            .clickable(onClickLabel = com.example.i18n.say(action), onClick = onClick).testTag(tag)
    ) {
        androidx.compose.foundation.Image(
            androidx.compose.ui.res.painterResource(picture), contentDescription = null,
            contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.matchParentSize()
        )
        Column(
            Modifier.align(Alignment.BottomStart).fillMaxWidth()
                .background(Brush.verticalGradient(listOf(androidx.compose.ui.graphics.Color.Transparent, androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.78f))))
                .padding(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 12.dp)
        ) {
            Text(title, color = androidx.compose.ui.graphics.Color(0xFFEBC766), fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp)
            Text(about, color = androidx.compose.ui.graphics.Color.White, fontSize = 14.sp)
        }
    }
}

/** Prayer times follow the saved city, so say so when the phone is somewhere else. */
@Composable
private fun TravelNotice(viewModel: NoorMainViewModel, palette: NoorPalette, onOpen: (String) -> Unit) {
    LaunchedEffect(Unit) { viewModel.checkTravel() }
    val away by viewModel.travel.collectAsState()
    val t = away ?: return
    Panel(palette, Modifier.testTag("travel_notice"), highlighted = true) {
        Title("✈️ شكلك مسافر", palette)
        Text(
            (if (t.km != null) "انت على بُعد ${ar(t.km)} كم من ${t.city}" else "توقيت موبايلك مختلف عن توقيت ${t.city}") + "، والمواقيت لسه محسوبة عليها.",
            color = palette.text, modifier = Modifier.padding(vertical = 6.dp)
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigAction("حدّث مكاني", palette, Modifier.weight(1f).testTag("travel_update")) { if (t.km != null) viewModel.updateDeviceLocationFromGps() else onOpen("PRAYER_ADHKAR") }
            BigAction("خلّيها زي ما هي", palette, Modifier.weight(1f), filled = false) { viewModel.keepCity() }
        }
    }
}

@Composable
private fun NextPrayerCard(day: PrayerDay?, now: Long, palette: NoorPalette, onOpen: (String) -> Unit) {
    val phase = remember(now / 60_000L) { DayPhase.now() }
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(palette.card)
            .background(Brush.verticalGradient(listOf(phase.tint.copy(alpha = if (palette.isDark) 0.42f else 0.30f), palette.accent.copy(alpha = 0.05f))))
            .border(1.dp, palette.accent.copy(alpha = 0.3f), shape)
            .clickable(onClickLabel = com.example.i18n.say("افتح سماء الصلاة")) { onOpen("sky") }
            .testTag("today_prayer")
            .padding(16.dp)
    ) {
        if (day == null) {
            Text("أهلاً بيك 🌿", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp)
            Label("حدّد مدينتك عشان تظهر مواقيت الصلاة والقيام هنا.", palette, Modifier.padding(vertical = 6.dp))
            BigAction("اختار مدينتي", palette, Modifier.fillMaxWidth()) { onOpen("PRAYER_ADHKAR") }
            return@Column
        }
        val nextToday = Prayer.entries.firstOrNull { it.isObligatory && day.today.epochMillis(it) > now }
        val next = nextToday ?: Prayer.FAJR
        val at = if (nextToday != null) day.today.epochMillis(next) else day.tomorrow.epochMillis(Prayer.FAJR)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(day.hijri.formatArabic(), color = palette.text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
            Text("📍 ${day.place.nameArabic}", color = palette.textSecondary, style = MaterialTheme.typography.labelMedium)
        }
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
            Column(Modifier.weight(1f)) {
                Text("صلاة ${next.arabicName}", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 30.sp)
                Text("بعد ${gap(at - now)}", color = palette.text, style = MaterialTheme.typography.titleMedium)
            }
            Text(clock(at), color = palette.text, fontWeight = FontWeight.Bold, fontSize = 26.sp)
        }
        Spacer(Modifier.height(12.dp))
        PrayerDots(day, now, palette)
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("سجل الصلاة", false, palette, Modifier.weight(1f)) { onOpen("salah") }
            Choice("المواقيت والأذكار", false, palette, Modifier.weight(1f)) { onOpen("PRAYER_ADHKAR") }
        }
    }
}

/** The five prayers of the day; a tap on one whose time has come logs it. */
@Composable
private fun PrayerDots(day: PrayerDay, now: Long, palette: NoorPalette) {
    val context = LocalContext.current
    val log = remember { SalahLog.get(context) }
    val state by log.state.collectAsState()
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        SalahLog.OBLIGATORY.forEach { p ->
            val logDay = SalahLog.dayFor(p, now)
            val status = state.day(logDay).of(p)
            val passed = day.today.epochMillis(p) <= now || logDay < epochDayOf(now)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape)
                        .background(
                            when {
                                status.prayed -> palette.highlight
                                status == SalahStatus.MISSED -> palette.error.copy(alpha = 0.7f)
                                else -> palette.surface.copy(alpha = 0.7f)
                            }
                        )
                        .border(1.5.dp, if (passed && status == SalahStatus.NONE) palette.accent else palette.accent.copy(alpha = 0.2f), CircleShape)
                        .clickable(enabled = passed, onClickLabel = com.example.i18n.say("سجّل صلاة ${p.arabicName}")) {
                            log.set(logDay, p, if (status == SalahStatus.NONE) SalahStatus.ON_TIME else SalahStatus.NONE)
                            NoorWidgets.updateAll(context)
                        }
                        .testTag("today_${p.name}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        when { status.prayed -> "✓"; status == SalahStatus.MISSED -> "✕"; status == SalahStatus.EXCUSED -> "—"; passed -> "؟"; else -> "" },
                        color = if (status == SalahStatus.NONE || status == SalahStatus.EXCUSED) palette.accent else palette.background, fontWeight = FontWeight.Bold
                    )
                }
                Text(p.arabicName, color = palette.text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 4.dp))
                Text(clock(day.today.epochMillis(p)), color = palette.textSecondary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun WirdCard(viewModel: NoorMainViewModel, khatmat: List<Khatmah>, palette: NoorPalette, onOpen: (String) -> Unit) {
    val settings by viewModel.settings.collectAsState()
    val today = epochDayOf(System.currentTimeMillis())
    val k = khatmat.filter { !it.isFinished && it.kind != KhatmahKind.HIFZ }.maxByOrNull { it.resumeAt }
    Panel(palette, Modifier.testTag("today_wird")) {
        if (k == null) {
            Title("كمّل من حيث وقفت", palette)
            Label("سورة ${surahName(settings.lastSurah)} • آية ${ar(settings.lastAyah)} • صفحة ${ar(settings.lastPage)}", palette, Modifier.padding(vertical = 4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                BigAction("افتح المصحف", palette, Modifier.weight(1f)) { viewModel.openAyah(settings.lastSurah, settings.lastAyah); onOpen("MUSHAF") }
                BigAction("ابدأ ختمة", palette, Modifier.weight(1f), filled = false) { onOpen("khatmat") }
            }
            return@Panel
        }
        val done = k.doneToday(today)
        val target = k.todayTarget(today).coerceAtLeast(1)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("ورد النهارده", palette)
                Text(
                    if (done >= target) "خلّصت وردك، ما شاء الله 🌟" else "فاضل ${ar(target - done)} من ${ar(target)} صفحة",
                    color = palette.text, style = MaterialTheme.typography.titleMedium
                )
                Label("${k.title} • ${ar(k.done * 100 / MUSHAF_PAGES)}٪ من الختمة", palette)
            }
            Ring(done / target.toFloat(), palette) {
                Text("${ar(done)}/${ar(target)}", color = palette.accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            BigAction("كمّل القراءة", palette, Modifier.weight(1f)) { viewModel.resumeKhatmah(k); if (k.kind != KhatmahKind.LISTENING) onOpen("MUSHAF") }
            BigAction("اسمعه", palette, Modifier.weight(1f), filled = false) { viewModel.startKhatmahSession(k) }
        }
    }
}

@Composable
private fun HifzCardToday(palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { HifzPlanStore.get(context) }
    LaunchedEffect(epochDayOf(System.currentTimeMillis())) { store.refresh(); store.syncReviews() }
    val state by store.state.collectAsState()
    val day = state.today
    Panel(palette, Modifier.testTag("today_hifz"), onClick = { onOpen("hifzplan") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("الحفظ", palette)
                when {
                    !state.settings.active || day == null -> Label("قول عايز تحفظ قد إيه في اليوم، والبرنامج يقسملك الجديد والمراجعة.", palette)
                    day.tasks.isEmpty() -> Label("النهارده راحة. مفيش جديد ولا مراجعة.", palette)
                    day.complete -> Text("خلّصت خطة النهارده 🌟", color = palette.text, style = MaterialTheme.typography.titleMedium)
                    else -> HifzPart.entries.forEach { part ->
                        val tasks = day.of(part)
                        if (tasks.isNotEmpty()) Text(
                            "${part.arabicName}: ${ar(tasks.count { it.done })} من ${ar(tasks.size)}",
                            color = palette.text, style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
            if (state.settings.active && day != null && day.tasks.isNotEmpty()) Ring(day.done / day.tasks.size.toFloat(), palette, color = palette.highlight) {
                Text("${ar(day.done)}/${ar(day.tasks.size)}", color = palette.highlight, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            } else if (!state.settings.active) Text("ابدأ ←", color = palette.accent, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun AppointmentsToday(viewModel: NoorMainViewModel, now: Long, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val store = remember { DailySettingsStore.get(context) }
    val settings by store.settings.collectAsState()
    val version by store.doneVersion.collectAsState()
    val today = epochDayOf(now)
    val dow = Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_WEEK)
    val due = settings.appointments.filter { it.enabled && it.isOn(today, dow) }
    if (due.isEmpty()) return
    Panel(palette) {
        Title("سور النهارده", palette)
        due.forEach { a ->
            val done = remember(version, today) { store.isAppointmentDone(a.id, today) }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                CheckDot(done, palette, "سورة ${surahName(a.surah)}") { store.setAppointmentDone(a.id, today, !done) }
                Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                    Text("سورة ${surahName(a.surah)}", color = palette.text, fontWeight = FontWeight.Bold)
                    Label("التنبيه ${clock(a.hour, a.minute)}", palette)
                }
                Choice("اقرأ", false, palette) { viewModel.openAyah(a.surah, 1); onOpen("MUSHAF") }
            }
        }
    }
}

@Composable
private fun QiyamToday(night: NightTimes, now: Long, palette: NoorPalette, onOpen: (String) -> Unit) {
    val context = LocalContext.current
    val nights by remember { QiyamLog.get(context) }.nights.collectAsState()
    val tonight = nights[QiyamLog.nightOf(now)] ?: 0
    Panel(palette, onClick = { onOpen("qiyam") }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Title("قيام الليل", palette)
                Label(
                    when {
                        tonight > 0 -> "قمت الليلة بـ${ar(tonight)} آية، تقبّل الله"
                        now in night.lastThird until night.fajr -> "إحنا في الثلث الأخير دلوقتي 🌌 باقي ${gap(night.fajr - now)} على الفجر"
                        else -> "الثلث الأخير يبدأ ${clock(night.lastThird)}"
                    }, palette
                )
            }
            Text("🌌", fontSize = 26.sp)
        }
    }
}

@Composable
private fun Shortcuts(keys: List<String>, palette: NoorPalette, onOpen: (String) -> Unit) {
    val items = keys.mapNotNull { k -> Hub.items.firstOrNull { it.key == k } }.map { Triple(it.key, it.glyph, it.title) } + Triple("hub", "🧩", "كل المميزات")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { (key, glyph, label) ->
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).background(palette.card)
                    .border(1.dp, palette.accent.copy(alpha = 0.16f), RoundedCornerShape(16.dp))
                    .clickable { onOpen(key) }.testTag("today_go_$key").padding(vertical = 12.dp, horizontal = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(glyph, fontSize = 22.sp)
                Text(label, color = palette.text, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, minLines = 2, maxLines = 2, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
}

@Composable
private fun AyahOfTheDay(viewModel: NoorMainViewModel, palette: NoorPalette, onOpen: (String) -> Unit) {
    val v = remember(epochDayOf(System.currentTimeMillis())) { viewModel.ayahOfTheDay() } ?: return
    Panel(palette, onClick = { viewModel.openAyah(v.surah, v.ayah); onOpen("MUSHAF") }) {
        Title("آية اليوم", palette)
        Text("﴿${v.text}﴾", style = quranTextStyle(22f), color = palette.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp))
        Label("سورة ${surahName(v.surah)} • آية ${ar(v.ayah)}", palette, Modifier.align(Alignment.CenterHorizontally))
    }
}
