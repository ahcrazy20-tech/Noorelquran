package com.example.ui.deep

import android.os.Build
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.deep.LivePrayer
import com.example.ui.theme.NoorPalette

/** Settings of the look, motion, accessibility and lock-screen countdown. */
@Composable
fun DeepSettingsCard(palette: NoorPalette, onOpenAccessible: () -> Unit) {
    val vm: DeepViewModel = viewModel()
    val s by vm.settings.collectAsState()
    val context = LocalContext.current
    Panel(palette) {
        Title("الشكل والحركة والإتاحة", palette)
        Toggle("ألوان حسب وقت اليوم", "سماء خفيفة أعلى الشاشة: بنفسجي الفجر، ذهبي الضحى، برتقالي المغرب، ونجوم بالليل", s.timeOfDayColors, palette) { v -> vm.updateSettings { it.copy(timeOfDayColors = v) } }
        Toggle("اهتزازات لطيفة", "عند آية السجدة، والعثور على آية، وإنجازات الختمة", s.haptics, palette) { v -> vm.updateSettings { it.copy(haptics = v) } }
        Toggle(
            "العد التنازلي للصلاة على شاشة القفل",
            "عدّاد حيّ قبل الأذان بـ${ar(s.liveMinutesBefore)} دقيقة" + if (Build.VERSION.SDK_INT >= 36) " (Live Updates في أندرويد ١٦ والـNow Bar في سامسونج)" else "",
            s.livePrayerCountdown, palette
        ) { v -> vm.updateSettings { it.copy(livePrayerCountdown = v) } }
        if (s.livePrayerCountdown) {
            Slider(
                value = s.liveMinutesBefore.toFloat(), onValueChange = { v -> vm.updateSettings { it.copy(liveMinutesBefore = v.toInt()) } },
                valueRange = 10f..90f, steps = 7,
                colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
            )
            if (Build.VERSION.SDK_INT >= 36 && !LivePrayer.canPromote(context)) {
                BigAction("اسمح بالتحديثات الحية (Live Updates)", palette, filled = false) { LivePrayer.openPromotionSettings(context) }
            }
        }
        Toggle("وضع الإتاحة للمكفوفين وضعاف البصر", "خط كبير جداً بتباين عالي، وأزرار كبيرة، وقراءة واضحة مع TalkBack", s.accessibleMode, palette) { v -> vm.updateSettings { it.copy(accessibleMode = v) } }
        BigAction("افتح القارئ الميسّر", palette, Modifier.padding(top = 6.dp), filled = false) { onOpenAccessible() }
    }
}

@Composable
private fun Toggle(title: String, subtitle: String, checked: Boolean, palette: NoorPalette, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text, fontWeight = FontWeight.Bold)
            Label(subtitle, palette)
        }
        Switch(checked = checked, onCheckedChange = onChange, colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent))
    }
}
