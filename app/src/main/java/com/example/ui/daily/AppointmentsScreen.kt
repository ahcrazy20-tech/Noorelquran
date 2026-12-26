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
import com.example.daily.SurahAppointment
import java.util.Calendar

/** Surahs read at fixed times: Al-Kahf on Fridays, Al-Mulk every night, and the user's own. */
@Composable
fun AppointmentsScreen(viewModel: NoorMainViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { DailySettingsStore.get(context) }
    val settings by store.settings.collectAsState()
    val version by store.doneVersion.collectAsState()
    val today = epochDayOf(System.currentTimeMillis())
    val dow = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    fun change(a: SurahAppointment) {
        store.update { s -> s.copy(appointments = s.appointments.map { if (it.id == a.id) a else it }) }
        viewModel.rescheduleAlarms()
    }

    DailyPage(palette) {
        Label("اختار السورة ومعادها، وهيجيلك تنبيه يفتحها على طول.", palette)
        settings.appointments.forEach { a ->
            val done = remember(version, today) { store.isAppointmentDone(a.id, today) }
            Panel(palette, highlighted = a.enabled && a.isOn(today, dow)) {
                SwitchRow("سورة ${surahName(a.surah)}", "${repeatText(a)} • ${clock(a.hour, a.minute)}", a.enabled, palette, Modifier.testTag("appointment_${a.id}")) { on ->
                    change(a.copy(enabled = on, anchorDay = if (on && a.weekDays.isEmpty()) today else a.anchorDay))
                }
                if (a.virtue.isNotBlank()) Label(a.virtue, palette)
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Choice("اقرأها", false, palette) { viewModel.openAyah(a.surah, 1); onOpen("MUSHAF") }
                    Choice("اسمعها", false, palette) { viewModel.playFrom(a.surah, 1) }
                    Choice(if (editing == a.id) "تمام" else "تعديل", editing == a.id, palette) { editing = if (editing == a.id) null else a.id }
                    if (a.enabled && a.isOn(today, dow)) CheckDot(done, palette, "قرأت سورة ${surahName(a.surah)}") { store.setAppointmentDone(a.id, today, !done) }
                }
                if (editing == a.id) Editor(a, palette, ::change) {
                    store.update { s -> s.copy(appointments = s.appointments.filter { it.id != a.id }) }
                    viewModel.rescheduleAlarms()
                    editing = null
                }
            }
        }
        BigAction("+ أضف سورة", palette, Modifier.fillMaxWidth(), filled = false) {
            val id = "u${System.currentTimeMillis()}"
            store.update { it.copy(appointments = it.appointments + SurahAppointment(id, 36, everyDays = 1, anchorDay = today, hour = 6)) }
            viewModel.rescheduleAlarms()
            editing = id
        }
        Spacer(Modifier.height(12.dp))
    }
}

private fun repeatText(a: SurahAppointment): String = when {
    a.weekDays.size == 7 -> "كل يوم"
    a.weekDays.isNotEmpty() -> "كل " + WEEK_DAYS.filter { it.first in a.weekDays }.joinToString(" و") { it.second }
    a.everyDays <= 1 -> "كل يوم"
    a.everyDays == 2 -> "يوم ويوم"
    else -> "كل ${ar(a.everyDays)} أيام"
}

@Composable
private fun Editor(a: SurahAppointment, palette: NoorPalette, onChange: (SurahAppointment) -> Unit, onDelete: () -> Unit) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 10.dp)) {
        Box {
            Choice("السورة: ${surahName(a.surah)} ▾", false, palette) { picking = true }
            androidx.compose.material3.DropdownMenu(expanded = picking, onDismissRequest = { picking = false }, containerColor = palette.surface) {
                com.example.data.local.QuranStaticCatalog.allSurahs.forEach { s ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text("${ar(s.number)}. ${s.nameArabic}", color = palette.text) },
                        // The hadith belongs to its own surah only.
                        onClick = { picking = false; onChange(a.copy(surah = s.number, virtue = if (s.number == a.surah) a.virtue else "")) }
                    )
                }
            }
        }
        Label("كل كام يوم؟", palette, Modifier.padding(top = 8.dp))
        Choices(listOf(1 to "كل يوم", 2 to "يوم ويوم", 3 to "كل ٣ أيام", 7 to "كل أسبوع"), { a.weekDays.isEmpty() && it == a.everyDays }, palette) { n ->
            onChange(a.copy(everyDays = n, weekDays = emptySet(), anchorDay = epochDayOf(System.currentTimeMillis())))
        }
        Label("أو في أيام معينة", palette)
        Choices(WEEK_DAYS, { it in a.weekDays }, palette) { d -> onChange(a.copy(weekDays = if (d in a.weekDays) a.weekDays - d else a.weekDays + d)) }
        Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("⏰ ${clock(a.hour, a.minute)}", false, palette) {
                android.app.TimePickerDialog(context, { _, h, m -> onChange(a.copy(hour = h, minute = m)) }, a.hour, a.minute, false).show()
            }
            Choice("حذف", false, palette, color = palette.error, onClick = onDelete)
        }
    }
}
