package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.notifications.AlertSettings
import com.example.notifications.SalawatVoice
import com.example.ui.components.NoorCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.arabicNumber
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel

private fun hourLabel(h: Int): String {
    val hour12 = when { h == 0 || h == 24 -> 12; h > 12 -> h - 12; else -> h }
    val suffix = if (h in 12..23) "م" else "ص"
    return "${arabicNumber(hour12)} $suffix"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdhanSettingsCard(viewModel: NoorMainViewModel, palette: NoorPalette) {
    val alerts by viewModel.alertSettings.collectAsState()
    val pickAdhan = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            viewModel.persistAudioPermission(uri)
            viewModel.updateAlerts { it.copy(adhanSound = AlertSettings.SOUND_CUSTOM, customAdhanUri = uri.toString()) }
        }
    }
    val pickFajr = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            viewModel.persistAudioPermission(uri)
            viewModel.updateAlerts { it.copy(fajrAdhanSound = AlertSettings.SOUND_CUSTOM, customFajrUri = uri.toString()) }
        }
    }
    NoorCard {
        SectionHeader(title = "صوت الأذان", subtitle = "يُرفع الأذان كاملاً عند دخول الوقت مع زر إيقاف", icon = Icons.Default.NotificationsActive)
        Spacer(modifier = Modifier.height(8.dp))
        Text("صوت الأذان للصلوات", color = palette.text, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AlertChip("نغمة المنبّه", alerts.adhanSound == AlertSettings.SOUND_SYSTEM, palette) {
                viewModel.updateAlerts { it.copy(adhanSound = AlertSettings.SOUND_SYSTEM) }
            }
            AlertChip(
                if (alerts.customAdhanUri != null) "ملف الأذان المختار ✓" else "اختر ملف أذان…",
                alerts.adhanSound == AlertSettings.SOUND_CUSTOM, palette
            ) {
                if (alerts.customAdhanUri == null || alerts.adhanSound == AlertSettings.SOUND_CUSTOM) pickAdhan.launch(arrayOf("audio/*"))
                else viewModel.updateAlerts { it.copy(adhanSound = AlertSettings.SOUND_CUSTOM) }
            }
        }
        Text("أذان الفجر", color = palette.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AlertChip("نفس أذان الصلوات", alerts.fajrAdhanSound == AlertSettings.SOUND_SAME, palette) {
                viewModel.updateAlerts { it.copy(fajrAdhanSound = AlertSettings.SOUND_SAME) }
            }
            AlertChip(
                if (alerts.customFajrUri != null) "أذان فجر مخصص ✓" else "اختر أذان الفجر…",
                alerts.fajrAdhanSound == AlertSettings.SOUND_CUSTOM, palette
            ) { pickFajr.launch(arrayOf("audio/*")) }
        }
        Text(
            "اختار أي ملف أذان صوتي على موبايلك (mp3 مثلاً) بصوت المؤذن اللي تحبه.",
            color = palette.textSecondary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp)
        )
        AlertSwitch("احترام وضع الصامت", "مقفول: الأذان والصلاة على النبي ﷺ يطلعوا بصوت حتى والموبايل صامت. مفتوح: إشعار واهتزاز بس", alerts.respectSilentMode, palette) { on ->
            viewModel.updateAlerts { it.copy(respectSilentMode = on) }
        }
        AlertSwitch("شاشة الأذان الكاملة", "تنوّر الشاشة فوق القفل باسم الصلاة وزر إيقاف كبير (زر الصوت يوقفه كمان)", alerts.adhanFullScreen, palette) { on ->
            viewModel.updateAlerts { it.copy(adhanFullScreen = on) }
        }
        AlertSwitch("بداية هادئة للأذان", "يبدأ الصوت منخفضاً ويعلو تدريجياً خلال ٨ ثوانٍ", alerts.adhanFadeIn, palette) { on ->
            viewModel.updateAlerts { it.copy(adhanFadeIn = on) }
        }
        AlertSwitch("التكبير فقط", "يرفع أول الأذان (حوالي ٢٥ ثانية) ثم يخفت بهدوء", alerts.adhanTakbeerOnly, palette) { on ->
            viewModel.updateAlerts { it.copy(adhanTakbeerOnly = on) }
        }
        Text(
            "مستوى صوت الأذان: ${arabicNumber(alerts.adhanVolume)}٪",
            color = palette.text,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 4.dp)
        )
        Slider(
            value = alerts.adhanVolume.toFloat(),
            onValueChange = { v -> viewModel.updateAlerts { it.copy(adhanVolume = (v / 10).toInt() * 10) } },
            valueRange = 30f..100f,
            steps = 6,
            colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
        )
        Text("تنبيه قبل الأذان", color = palette.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 5, 10, 15, 20, 30).forEach { m ->
                AlertChip(if (m == 0) "بدون" else "${arabicNumber(m)} د", alerts.preReminderMinutes == m, palette) {
                    viewModel.updateAlerts { it.copy(preReminderMinutes = m) }
                }
            }
        }
        Text("تنبيه الإقامة بعد الأذان", color = palette.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(0, 10, 15, 20, 25).forEach { m ->
                AlertChip(if (m == 0) "بدون" else "${arabicNumber(m)} د", alerts.iqamaMinutes == m, palette) {
                    viewModel.updateAlerts { it.copy(iqamaMinutes = m) }
                }
            }
        }
        AlertSwitch("تذكير بصيام السنن", "مساء اليوم السابق: الاثنين والخميس، الأيام البيض، عرفة، عاشوراء، الست من شوال", alerts.fastingReminders, palette) { on ->
            viewModel.updateAlerts { it.copy(fastingReminders = on) }
        }
        AlertSwitch("تذكير السحور في رمضان", "قبل الفجر بـ ${arabicNumber(alerts.suhoorMinutes)} دقيقة", alerts.suhoorReminder, palette) { on ->
            viewModel.updateAlerts { it.copy(suhoorReminder = on) }
        }
        AlertSwitch("النشرة الصباحية الصوتية", "كل يوم: آية بصوت القارئ، وذكر، وورد ختمتك، والصلاة القادمة", alerts.briefingEnabled, palette) { on ->
            viewModel.updateAlerts { it.copy(briefingEnabled = on) }
        }
        if (alerts.briefingEnabled) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5, 6, 7, 8, 9).forEach { h ->
                    AlertChip(hourLabel(h), alerts.briefingHour == h, palette) { viewModel.updateAlerts { it.copy(briefingHour = h, briefingMinute = 0) } }
                }
            }
        }
        AlertSwitch("دقيقة تدبّر يومية", "آية اليوم مع وقفة تدبّر قصيرة ومقطع مرئي", alerts.tadabburEnabled, palette) { on ->
            viewModel.updateAlerts { it.copy(tadabburEnabled = on) }
        }
        if (alerts.tadabburEnabled) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(6, 13, 17, 20, 21, 22).forEach { h ->
                    AlertChip(hourLabel(h), alerts.tadabburHour == h, palette) { viewModel.updateAlerts { it.copy(tadabburHour = h) } }
                }
            }
        }
        Button(
            onClick = viewModel::testAdhan,
            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
        ) {
            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(" جرّب الأذان الآن")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SalawatSettingsCard(viewModel: NoorMainViewModel, palette: NoorPalette) {
    val alerts by viewModel.alertSettings.collectAsState()
    val counters by viewModel.todayCounters.collectAsState()
    val pickClip = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) {
            viewModel.persistAudioPermission(uri)
            viewModel.updateAlerts { it.copy(salawatVoice = SalawatVoice.CUSTOM, salawatCustomUri = uri.toString()) }
        }
    }
    val todayCount = counters[com.example.notifications.SalawatReminder.COUNTER_KEY] ?: 0
    NoorCard(highlighted = alerts.salawatEnabled) {
        SectionHeader(
            title = "الصلاة على النبي ﷺ",
            subtitle = "تذكير بالصوت طوال اليوم • صلّيت اليوم ${arabicNumber(todayCount)} مرة",
            icon = Icons.Default.Favorite
        ) {
            Switch(
                checked = alerts.salawatEnabled,
                onCheckedChange = { on -> viewModel.updateAlerts { it.copy(salawatEnabled = on) } },
                colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
            )
        }
        if (alerts.salawatEnabled) {
            Spacer(modifier = Modifier.height(8.dp))
            Text("كل قد إيه؟", color = palette.text, style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(15 to "ربع ساعة", 30 to "نص ساعة", 60 to "ساعة", 120 to "ساعتين", 180 to "٣ ساعات").forEach { (m, label) ->
                    AlertChip(label, alerts.salawatIntervalMinutes == m, palette) { viewModel.updateAlerts { it.copy(salawatIntervalMinutes = m) } }
                }
            }
            Text(
                "من ${hourLabel(alerts.salawatStartHour)} إلى ${hourLabel(alerts.salawatEndHour)}",
                color = palette.text,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.padding(top = 6.dp)
            )
            RangeSlider(
                value = alerts.salawatStartHour.toFloat()..alerts.salawatEndHour.toFloat(),
                onValueChange = { r ->
                    val start = r.start.toInt()
                    val end = r.endInclusive.toInt().coerceAtLeast(start + 1)
                    viewModel.updateAlerts { it.copy(salawatStartHour = start, salawatEndHour = end) }
                },
                valueRange = 0f..24f,
                steps = 23,
                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
            )
            AlertSwitch("مضاعفة يوم الجمعة", "التذكير يتكرر ضعف المرات يوم الجمعة «أكثروا عليّ من الصلاة يوم الجمعة»", alerts.salawatFridayBoost, palette) { on ->
                viewModel.updateAlerts { it.copy(salawatFridayBoost = on) }
            }
            Text("الصوت", color = palette.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                AlertChip("صوت يقول «صلّوا على رسول الله»", alerts.salawatVoice == SalawatVoice.SPOKEN, palette) {
                    viewModel.updateAlerts { it.copy(salawatVoice = SalawatVoice.SPOKEN) }
                }
                AlertChip(if (alerts.salawatCustomUri != null) "تسجيلي المختار ✓" else "اختر تسجيلاً…", alerts.salawatVoice == SalawatVoice.CUSTOM, palette) {
                    pickClip.launch(arrayOf("audio/*"))
                }
                AlertChip("إشعار صامت", alerts.salawatVoice == SalawatVoice.SILENT, palette) {
                    viewModel.updateAlerts { it.copy(salawatVoice = SalawatVoice.SILENT) }
                }
            }
            if (alerts.salawatVoice != SalawatVoice.SILENT) {
                Text(
                    "مستوى الصوت: ${arabicNumber(alerts.salawatVolume)}٪",
                    color = palette.text,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
                Slider(
                    value = alerts.salawatVolume.toFloat(),
                    onValueChange = { v -> viewModel.updateAlerts { it.copy(salawatVolume = (v / 10).toInt() * 10) } },
                    valueRange = 20f..100f,
                    steps = 7,
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                )
                AlertSwitch("سكوت أثناء التلاوة", "لا يتكلم فوق الشيخ وأنت بتسمع القرآن (الإشعار يظهر عادي)", alerts.salawatQuietDuringRecitation, palette) { on ->
                    viewModel.updateAlerts { it.copy(salawatQuietDuringRecitation = on) }
                }
            }
            Text(
                "الصوت يستخدم محرك النطق العربي في الموبايل، ويمكنك اختيار تسجيل قصير (أقل من ٩ ثوانٍ) بصوت تحبه. وأي فيديو شغال صوته بيوطى لحظياً بدل ما يتداخل.",
                color = palette.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 4.dp)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = viewModel::testSalawat, modifier = Modifier.weight(1f)) { Text("جرّب التذكير", color = palette.accent) }
                Button(
                    onClick = { viewModel.countSalawat(1) },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    modifier = Modifier.weight(1f)
                ) { Text("صلّيتُ عليه ﷺ") }
            }
        }
    }
}

@Composable
fun UpdatesCard(viewModel: NoorMainViewModel, palette: NoorPalette) {
    val info by viewModel.updateInfo.collectAsState()
    val progress by viewModel.updateProgress.collectAsState()
    NoorCard(highlighted = info != null) {
        SectionHeader(title = "التحديثات", subtitle = "النسخة الحالية ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", icon = Icons.Default.Refresh)
        Text(
            "التحديث يتنزّل ويتثبّت من داخل التطبيق فوق النسخة الحالية بدون حذف، وهيوصلك إشعار لما تنزل نسخة جديدة.",
            color = palette.textSecondary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp)
        )
        val current = info
        if (current != null) {
            Button(
                onClick = viewModel::startUpdate,
                enabled = progress == null,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            ) { Text(progress?.let { "جارٍ التنزيل ${arabicNumber(it)}٪" } ?: "تحديث إلى ${current.versionName} الآن") }
        } else {
            OutlinedButton(onClick = { viewModel.checkForUpdates(manual = true) }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text("ابحث عن تحديث", color = palette.accent)
            }
        }
    }
}

@Composable
private fun AlertChip(label: String, selected: Boolean, palette: NoorPalette, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
        colors = FilterChipDefaults.filterChipColors(
            selectedContainerColor = palette.accent.copy(alpha = 0.2f),
            selectedLabelColor = palette.accent,
            labelColor = palette.textSecondary
        )
    )
}

@Composable
private fun AlertSwitch(title: String, subtitle: String?, checked: Boolean, palette: NoorPalette, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.text, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
        )
    }
}
