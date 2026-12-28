package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import com.example.i18n.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import com.example.i18n.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.credentials.CredentialManager
import com.example.BuildConfig
import com.example.data.prefs.TafsirSource
import com.example.domain.AsrSchool
import com.example.domain.CalculationMethod
import com.example.domain.Prayer
import com.example.notifications.AdhanScheduler
import com.example.ui.auth.onGoogleSignInClicked
import com.example.ui.auth.signOut
import com.example.ui.components.NoorCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.paletteFor
import com.example.ui.theme.quranTextStyle
import com.example.ui.viewmodel.NoorMainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(viewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val settings by viewModel.settings.collectAsState()
    val tafsirProgress by viewModel.tafsirDownloadProgress.collectAsState()
    val signedInEmail by viewModel.signedInEmail.collectAsState()
    val syncing by viewModel.isSyncing.collectAsState()
    var cachedTafsir by remember { mutableIntStateOf(0) }
    LaunchedEffect(settings.tafsirSource, tafsirProgress) { cachedTafsir = viewModel.cachedTafsirCount() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // ---------- Themes ----------
        item {
            NoorCard {
                SectionHeader(title = "المظهر", subtitle = "اختر ثيم التطبيق كله", icon = Icons.Default.Palette)
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        ThemeSwatch(mode = mode, selected = settings.themeMode == mode, onClick = { viewModel.setThemeMode(mode) })
                    }
                }
            }
        }

        item {
            NoorCard {
                SectionHeader(title = "اللغة", subtitle = "الواجهة والترجمة", icon = Icons.Default.Info)
                OutlinedButton(onClick = { viewModel.navigate("language") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("settings_language")) {
                    Text((com.example.i18n.Tongue.language.ownName + (com.example.i18n.Meanings.chosen?.let { " • " + it.language } ?: "")), color = palette.accent)
                }
            }
        }

        item { com.example.ui.deep.DeepSettingsCard(palette, onOpenAccessible = { viewModel.navigate("a11y") }) }

        item {
            val daily = androidx.compose.runtime.remember { com.example.daily.DailySettingsStore.get(context) }
            val dailySettings by daily.settings.collectAsState()
            NoorCard {
                SettingSwitch("ابدأ بشاشة «اليوم»", "لو قفلتها البرنامج يفتح على المصحف على طول", dailySettings.startOnToday, palette) { on -> daily.update { it.copy(startOnToday = on) } }
            }
        }

        // ---------- Reading ----------
        item {
            NoorCard {
                SectionHeader(title = "القراءة والتفسير", icon = Icons.Default.FormatSize)
                Spacer(modifier = Modifier.height(8.dp))
                Text("حجم خط المصحف: ${arabicNumber(settings.mushafFontSize.toInt())}", color = palette.text, style = MaterialTheme.typography.titleSmall)
                Slider(
                    value = settings.mushafFontSize,
                    onValueChange = viewModel::setMushafFontSize,
                    valueRange = 18f..44f,
                    colors = SliderDefaults.colors(thumbColor = palette.accent, activeTrackColor = palette.accent)
                )
                Text("بِسۡمِ ٱللَّهِ ٱلرَّحۡمَٰنِ ٱلرَّحِيمِ", style = quranTextStyle(settings.mushafFontSize), color = palette.text, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                SettingSwitch("إظهار التفسير تحت كل آية", null, settings.showTafsirByDefault, palette, viewModel::setShowTafsirByDefault)
                Text("مصدر التفسير", color = palette.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TafsirSource.entries.forEach { src ->
                        Chip(src.arabicName, settings.tafsirSource == src && com.example.i18n.Meanings.chosen == null, palette) { viewModel.setTafsirSource(src) }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    "محفوظ على الجهاز: ${arabicNumber(cachedTafsir)} من ١١٤ سورة",
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodySmall
                )
                val p = tafsirProgress
                if (p != null) {
                    LinearProgressIndicator(
                        progress = { p / 114f },
                        color = palette.accent,
                        trackColor = palette.accent.copy(alpha = 0.15f),
                        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)
                    )
                    Text("جارٍ تنزيل التفسير… ${arabicNumber(p)}/١١٤", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                } else if (cachedTafsir < 114) {
                    OutlinedButton(onClick = viewModel::downloadAllTafsir, modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        Icon(Icons.Default.CloudDownload, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Text(" تنزيل التفسير كاملاً للعمل بدون إنترنت", color = palette.accent)
                    }
                }
            }
        }

        // ---------- Prayer ----------
        item {
            NoorCard {
                SectionHeader(title = "مواقيت الصلاة", subtitle = "تُحسب على جهازك بدون إنترنت", icon = Icons.Default.Alarm)
                Spacer(modifier = Modifier.height(8.dp))
                Text("طريقة الحساب", color = palette.text, style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Chip("تلقائي حسب البلد (${settings.effectiveMethod.arabicName})", settings.calculationMethod == null, palette) { viewModel.setCalculationMethod(null) }
                    CalculationMethod.entries.forEach { method ->
                        Chip(method.arabicName, settings.calculationMethod == method, palette) { viewModel.setCalculationMethod(method) }
                    }
                }
                Text("مذهب العصر", color = palette.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AsrSchool.entries.forEach { school ->
                        Chip(school.arabicName, settings.asrSchool == school, palette) { viewModel.setAsrSchool(school) }
                    }
                }
                Text("تعديل التاريخ الهجري", color = palette.text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (-2..2).forEach { d ->
                        Chip(if (d == 0) "بدون" else (if (d > 0) "+" else "−") + arabicNumber(kotlin.math.abs(d)) + " يوم", settings.hijriAdjustment == d, palette) {
                            viewModel.setHijriAdjustment(d)
                        }
                    }
                }
            }
        }

        // ---------- Notifications ----------
        item { NotificationCenterCard(viewModel, palette) }
        item {
            NoorCard {
                SectionHeader(title = "التنبيهات", icon = Icons.Default.NotificationsActive)
                Prayer.entries.filter { it.isObligatory }.forEach { prayer ->
                    SettingSwitch("تنبيه ${prayer.arabicName}", null, prayer in settings.prayerAlerts, palette) { viewModel.setPrayerAlert(prayer, it) }
                }
                SettingSwitch("تذكير أذكار الصباح والمساء", "بعد الفجر وبعد العصر بنصف ساعة", settings.adhkarReminders, palette, viewModel::setAdhkarReminders)
                SettingSwitch("تذكير الورد القرآني اليومي", "بعد العشاء بـ٤٥ دقيقة", settings.dailyWirdReminder, palette, viewModel::setDailyWirdReminder)
                if (!AdhanScheduler.canScheduleExact(context) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Text(
                        "لضمان وصول التنبيه في الدقيقة نفسها، اسمح للتطبيق بالمنبهات الدقيقة.",
                        color = palette.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    TextButton(onClick = {
                        val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))
                        runCatching { context.startActivity(intent) }
                    }) { Text("السماح بالمنبهات الدقيقة", color = palette.accent) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    OutlinedButton(onClick = { viewModel.sendTestNotification(true) }, modifier = Modifier.weight(1f)) { Text("تجربة الأذان", color = palette.accent) }
                    OutlinedButton(onClick = { viewModel.sendTestNotification(false) }, modifier = Modifier.weight(1f)) { Text("تجربة الأذكار", color = palette.accent) }
                }
            }
        }

        item { AdhanSettingsCard(viewModel, palette) }
        item { SalawatSettingsCard(viewModel, palette) }
        item { LocalAiCard(palette) }
        if (!BuildConfig.STORE) item { UpdatesCard(viewModel, palette) }

        // ---------- Account ----------
        item {
            NoorCard {
                SectionHeader(title = "الحساب والمزامنة", subtitle = "بياناتك محفوظة على جهازك دائماً", icon = Icons.Default.AccountCircle)
                Spacer(modifier = Modifier.height(8.dp))
                if (!viewModel.firebaseAvailable) {
                    Text(
                        "المزامنة السحابية غير مفعّلة في هذه النسخة. كل ختماتك وعلاماتك وسجلك محفوظة على الجهاز.",
                        style = MaterialTheme.typography.bodySmall,
                        color = palette.textSecondary
                    )
                } else if (signedInEmail == null) {
                    Button(
                        onClick = {
                            onGoogleSignInClicked(
                                context = context,
                                credentialManager = CredentialManager.create(context),
                                onAuthSuccess = viewModel::onSignedIn,
                                onAuthError = viewModel::showMessage,
                                scope = scope
                            )
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("تسجيل الدخول عبر Google للمزامنة") }
                } else {
                    Text("مسجّل باسم: $signedInEmail", color = palette.text, style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                        Button(
                            onClick = viewModel::syncNow,
                            enabled = !syncing,
                            colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(if (syncing) " جارٍ المزامنة…" else " زامن الآن")
                        }
                        OutlinedButton(
                            onClick = { signOut(CredentialManager.create(context), scope) { viewModel.onSignedOut() } },
                            modifier = Modifier.weight(1f)
                        ) { Text("تسجيل الخروج", color = palette.accent) }
                    }
                }
            }
        }

        // ---------- About ----------
        item {
            NoorCard {
                SectionHeader(title = "عن التطبيق", icon = Icons.Default.Info)
                Spacer(modifier = Modifier.height(6.dp))
                Text("نور المرتل • الإصدار ${BuildConfig.VERSION_NAME}", color = palette.text, style = MaterialTheme.typography.titleSmall)
                Text(
                    "نص المصحف: رواية حفص عن عاصم بالرسم العثماني، مدمج كاملاً في التطبيق.\n" +
                        "التفاسير: الميسر، المختصر، السعدي، الجلالين.\n" +
                        "التلاوات: Islamic Network و mp3quran.net و Quran.com.",
                    color = palette.textSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 4.dp)
                )
                OutlinedButton(onClick = { viewModel.navigate("privacy") }, modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("الخصوصية والمصادر والرخص", color = palette.accent)
                }
                Text(
                    "صدقة جارية — لا تنسونا من صالح دعائكم",
                    fontFamily = AmiriFontFamily,
                    fontSize = 17.sp,
                    color = palette.accent,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun ThemeSwatch(mode: ThemeMode, selected: Boolean, onClick: () -> Unit) {
    val p = paletteFor(mode, systemDark = true)
    val current = LocalNoorPalette.current
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(96.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(width = 88.dp, height = 64.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Brush.linearGradient(listOf(p.background, p.card)))
                .border(if (selected) 2.5.dp else 1.dp, if (selected) current.accent else p.accent.copy(alpha = 0.4f), RoundedCornerShape(14.dp)),
            contentAlignment = Alignment.Center
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(p.accent))
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(p.highlight))
                Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(p.mushafPage))
            }
            Text("ب", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, color = p.text, fontSize = 14.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp))
        }
        Text(
            mode.arabicName,
            style = MaterialTheme.typography.labelSmall,
            color = if (selected) current.accent else current.textSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}

@Composable
private fun Chip(label: String, selected: Boolean, palette: NoorPalette, onClick: () -> Unit) {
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
private fun SettingSwitch(title: String, subtitle: String?, checked: Boolean, palette: NoorPalette, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 6.dp),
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
