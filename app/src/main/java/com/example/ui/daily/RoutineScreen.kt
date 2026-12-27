package com.example.ui.daily

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.QuranStaticCatalog
import com.example.data.local.Reciters
import com.example.domain.Prayer
import com.example.playback.RecitationStartService
import com.example.routines.Routine
import com.example.routines.RoutineStore
import com.example.ui.components.ReciterPicker
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import java.util.Calendar

/** Recitations that start by themselves: made here, or by asking the assistant. */
@Composable
fun RoutineScreen(viewModel: NoorMainViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { RoutineStore.get(context) }
    val all by store.all.collectAsState()
    val settings by viewModel.settings.collectAsState()
    var editing by rememberSaveable { mutableStateOf<String?>(null) }

    fun change(r: Routine) { store.put(r); viewModel.rescheduleAlarms() }

    DailyPage(palette) {
        Panel(palette, highlighted = true) {
            Title("🎧 روتينك بيشتغل لوحده", palette)
            Text("اختار سورة ومعاد، والموبايل يشغّلها من غير ما تفتح البرنامج. أو قولها للمساعد: «كل يوم بعد الفجر بنص ساعة شغّل سورة يس بصوت المنشاوي».", color = palette.text, modifier = Modifier.padding(vertical = 6.dp))
            BigAction("كلّم المساعد", palette, Modifier.fillMaxWidth(), filled = false) { onOpen("AI_COMPANION") }
        }
        if (settings.place == null && all.any { it.prayer != null }) Panel(palette) {
            Text("الروتين المربوط بصلاة محتاج مدينتك عشان يعرف المواقيت.", color = palette.text)
            BigAction("اختار مدينتي", palette, Modifier.fillMaxWidth().padding(top = 8.dp)) { onOpen("PRAYER_ADHKAR") }
        }
        all.forEach { r ->
            Panel(palette, highlighted = r.enabled) {
                SwitchRow(r.whatText, r.whenText, r.enabled, palette, Modifier.testTag("routine_${r.surahs.first()}")) { change(r.copy(enabled = it)) }
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Choice("جرّبه دلوقتي", false, palette) { RecitationStartService.startRoutine(context, r.id) }
                    Choice(if (editing == r.id) "تمام" else "تعديل", editing == r.id, palette) { editing = if (editing == r.id) null else r.id }
                    Choice("حذف", false, palette, color = palette.error) { store.remove(r.id); viewModel.rescheduleAlarms(); editing = null }
                }
                if (editing == r.id) RoutineEditor(r, palette, ::change)
            }
        }
        if (all.size < Routine.MAX) {
            if (all.isEmpty()) {
                Title("ابدأ بواحد من دول", palette)
                READY.forEach { r -> Panel(palette, onClick = { change(r.copy(id = "r${System.currentTimeMillis()}")) }) { Text("+ ${r.whatText}", color = palette.text); Label(r.whenText, palette) } }
            }
            BigAction("+ روتين جديد", palette, Modifier.fillMaxWidth().testTag("routine_add"), filled = all.isEmpty()) {
                val id = "r${System.currentTimeMillis()}"
                change(Routine(id, listOf(36), Prayer.FAJR, 20))
                editing = id
            }
        }
        Label("لو مفيش إنترنت، السورة لازم تكون متحمّلة. ولو بتسمع حاجة تانية وقتها، الروتين مش هيقطعها.", palette)
        Spacer(Modifier.height(12.dp))
    }
}

private val READY = listOf(
    Routine("", listOf(36), Prayer.FAJR, 20),
    Routine("", listOf(18), null, 0, 10, 0, setOf(Calendar.FRIDAY)),
    Routine("", listOf(67), Prayer.ISHA, 60)
)

@Composable
private fun RoutineEditor(r: Routine, palette: NoorPalette, onChange: (Routine) -> Unit) {
    val context = LocalContext.current
    var adding by remember { mutableStateOf(false) }
    var picking by remember { mutableStateOf(false) }
    Column(Modifier.padding(top = 10.dp)) {
        Label("السور بالترتيب. دوس على سورة عشان تشيلها.", palette)
        Choices(r.surahs.map { it to surahName(it) }, { true }, palette) { s -> if (r.surahs.size > 1) onChange(r.copy(surahs = r.surahs - s)) }
        Box {
            Choice("+ سورة", false, palette) { adding = true }
            DropdownMenu(expanded = adding, onDismissRequest = { adding = false }, containerColor = palette.surface) {
                QuranStaticCatalog.allSurahs.filter { it.number !in r.surahs }.forEach { s ->
                    DropdownMenuItem(text = { Text("${ar(s.number)}. ${s.nameArabic}", color = palette.text) }, onClick = { adding = false; if (r.surahs.size < 10) onChange(r.copy(surahs = r.surahs + s.number)) })
                }
            }
        }
        Label("إمتى؟", palette, Modifier.padding(top = 8.dp))
        Choices(Prayer.entries.map { it to it.arabicName }, { it == r.prayer }, palette) { onChange(r.copy(prayer = it)) }
        if (r.prayer != null) Choices(listOf(-30 to "قبلها بـ٣٠ د", -15 to "قبلها بـ١٥ د", 10 to "بعدها بـ١٠ د", 20 to "بعدها بـ٢٠ د", 30 to "بعدها بـ٣٠ د", 60 to "بعدها بساعة"), { it == r.offset }, palette) { onChange(r.copy(offset = it)) }
        Choice(if (r.prayer == null) "⏰ ${clock(r.hour, r.minute)}" else "⏰ أو في ساعة معينة", r.prayer == null, palette) {
            android.app.TimePickerDialog(context, { _, h, m -> onChange(r.copy(prayer = null, hour = h, minute = m)) }, r.hour, r.minute, false).show()
        }
        Label("الأيام. لو ما اخترتش، يبقى كل يوم.", palette, Modifier.padding(top = 8.dp))
        Choices(Routine.DAYS, { it in r.weekDays }, palette) { d -> onChange(r.copy(weekDays = if (d in r.weekDays) r.weekDays - d else r.weekDays + d)) }
        Label("القارئ", palette, Modifier.padding(top = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 6.dp)) {
            Choice("قارئي المعتاد", r.reciterId == null, palette) { onChange(r.copy(reciterId = null)) }
            Choice(r.reciterId?.let { Reciters.byId(it)?.nameArabic } ?: "شيخ تاني", r.reciterId != null, palette) { picking = true }
        }
        Label("يقف بعد", palette, Modifier.padding(top = 8.dp))
        Choices(listOf(0 to "آخر السورة", 10 to "١٠ د", 20 to "٢٠ د", 30 to "٣٠ د", 60 to "ساعة"), { it == r.stopAfter }, palette) { onChange(r.copy(stopAfter = it)) }
    }
    if (picking) ReciterPicker(r.reciterId.orEmpty(), { picking = false }) { picking = false; onChange(r.copy(reciterId = it.id)) }
}
