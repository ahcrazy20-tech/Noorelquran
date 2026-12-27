package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.example.BuildConfig
import com.example.notifications.AdhanPlayerService
import com.example.notifications.AdhanScheduler
import com.example.notifications.AlertSettingsStore
import com.example.notifications.NoorAlert
import com.example.notifications.NoorGroup
import com.example.notifications.NoorNotifications
import com.example.notifications.SalawatReminder
import com.example.ui.components.NoorCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private data class HealthItem(val title: String, val ok: Boolean, val okText: String, val badText: String, val fixLabel: String, val fix: () -> Unit)

/**
 * "Notification centre": checks everything Android needs for the adhan and reminders to arrive
 * on time and pop up on the screen (with a one-tap fix for each), lists the organised channels
 * with a test button each, and shows what will ring next.
 */
@Composable
fun NotificationCenterCard(viewModel: NoorMainViewModel, palette: NoorPalette) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        tick++
        onPauseOrDispose { }
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.rescheduleAlarms() else openAppNotificationSettings(context)
        tick++
    }
    var showChannels by remember { mutableStateOf(false) }

    // Re-read on every resume (the user may come back from Android settings).
    val items = remember(tick) { healthItems(context) { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) } }
    val problems = items.count { !it.ok }

    NoorCard(highlighted = problems > 0) {
        SectionHeader(
            title = "مركز الإشعارات",
            subtitle = if (problems == 0) "كل شيء جاهز: الأذان والتذكيرات هتوصلك في وقتها وتظهر على الشاشة"
            else "فيه ${com.example.ui.components.arabicNumber(problems)} ${if (problems == 1) "إعداد يحتاج" else "إعدادات تحتاج"} تفعيل عشان الإشعارات تظهر صح",
            icon = Icons.Default.Notifications
        )
        Spacer(Modifier.height(6.dp))
        items.forEach { HealthRow(it, palette) }

        if (Build.MANUFACTURER.equals("samsung", ignoreCase = true)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.accent.copy(alpha = 0.10f))
                    .padding(10.dp)
            ) {
                Text("موبايل سامسونج؟", style = MaterialTheme.typography.titleSmall, color = palette.accent)
                Text(
                    "سامسونج بتعرض الإشعار كأيقونة صغيرة فوق لو «شكل الإشعار المنبثق» على «مختصر». " +
                        "خليه «مفصّل»: الإعدادات ← الإشعارات ← نمط الإشعار المنبثق ← مفصّل (أو أضف نور المرتل للتطبيقات اللي تظهر مفصّلة).",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.text
                )
                TextButton(onClick = { openSystemNotificationSettings(context) }) { Text("افتح إعدادات الإشعارات", color = palette.accent) }
            }
        }

        // ---- Upcoming ----
        val upcoming = remember(tick) { upcomingAlerts(context) }
        if (upcoming.isNotEmpty()) {
            Text("التنبيهات القادمة", style = MaterialTheme.typography.titleSmall, color = palette.text, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp))
            upcoming.forEach { (at, alert, title) ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape).background(Color(alert.color).copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) { Text(alert.glyph, style = MaterialTheme.typography.labelMedium) }
                    Spacer(Modifier.width(8.dp))
                    Text(title, style = MaterialTheme.typography.bodyMedium, color = palette.text, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(formatWhen(at), style = MaterialTheme.typography.labelMedium, color = palette.accent)
                }
            }
        }

        // ---- Channels ----
        TextButton(onClick = { showChannels = !showChannels }, modifier = Modifier.padding(top = 4.dp)) {
            Text(if (showChannels) "إخفاء أنواع الإشعارات" else "أنواع الإشعارات (${com.example.ui.components.arabicNumber(NoorAlert.entries.size)}) — جرّب أو عدّل كل نوع", color = palette.accent)
        }
        if (showChannels) {
            NoorGroup.entries.forEach { group ->
                Text(group.arabicName, style = MaterialTheme.typography.titleSmall, color = palette.accent, modifier = Modifier.padding(top = 8.dp))
                Text(group.description, style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                NoorAlert.entries.filter { it.group == group }.forEach { alert ->
                    ChannelRow(alert, palette, tick, onTest = { testAlert(context, viewModel, alert) })
                }
            }
            Text(
                "اضغط اسم النوع لتغيير صوته أو اهتزازه أو إيقافه من إعدادات أندرويد.",
                style = MaterialTheme.typography.bodySmall,
                color = palette.textSecondary,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}

@Composable
private fun HealthRow(item: HealthItem, palette: NoorPalette) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Icon(
            if (item.ok) Icons.Default.CheckCircle else Icons.Default.Info,
            contentDescription = null,
            tint = if (item.ok) Color(0xFF3FB27F) else palette.error,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, style = MaterialTheme.typography.bodyMedium, color = palette.text)
            Text(if (item.ok) item.okText else item.badText, style = MaterialTheme.typography.bodySmall, color = if (item.ok) palette.textSecondary else palette.error)
        }
        if (!item.ok) TextButton(onClick = item.fix) { Text(item.fixLabel, color = palette.accent) }
    }
}

@Composable
private fun ChannelRow(alert: NoorAlert, palette: NoorPalette, tick: Int, onTest: () -> Unit) {
    val context = LocalContext.current
    val blocked = remember(tick) { NoorNotifications.isChannelBlocked(context, alert) }
    val pops = remember(tick) { NoorNotifications.popsUp(context, alert) }
    val status = when {
        blocked -> "متوقف"
        alert.importance >= android.app.NotificationManager.IMPORTANCE_HIGH && !pops -> "لا يظهر على الشاشة"
        alert.importance >= android.app.NotificationManager.IMPORTANCE_HIGH -> "يظهر على الشاشة"
        else -> "هادئ"
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable { openChannelSettings(context, alert) }
            .padding(horizontal = 4.dp, vertical = 4.dp)
    ) {
        Box(
            Modifier.size(26.dp).clip(CircleShape).background(Color(alert.color).copy(alpha = 0.22f)),
            contentAlignment = Alignment.Center
        ) { Text(alert.glyph, style = MaterialTheme.typography.labelSmall) }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(alert.channelName, style = MaterialTheme.typography.bodyMedium, color = palette.text)
            Text(status, style = MaterialTheme.typography.labelSmall, color = if (blocked || status == "لا يظهر على الشاشة") palette.error else palette.textSecondary)
        }
        if (alert != NoorAlert.PLAYBACK) {
            TextButton(onClick = onTest) { Text("تجربة", color = palette.accent) }
        }
    }
}

private fun healthItems(context: Context, requestPermission: () -> Unit): List<HealthItem> {
    val out = ArrayList<HealthItem>()
    val permissionOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    val enabled = NoorNotifications.canPost(context)
    out += HealthItem(
        "السماح بالإشعارات", enabled, "مسموحة", "الإشعارات مقفولة للتطبيق — مش هيوصلك أذان ولا تذكير", "السماح"
    ) { if (!permissionOk) requestPermission() else openAppNotificationSettings(context) }
    out += HealthItem(
        "المنبهات الدقيقة", AdhanScheduler.canScheduleExact(context), "الأذان في الدقيقة نفسها",
        "أندرويد ممكن يأخّر الأذان دقائق", "السماح"
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) }
        }
    }
    val pm = context.getSystemService(PowerManager::class.java)
    val batteryOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.M || pm?.isIgnoringBatteryOptimizations(context.packageName) == true
    out += HealthItem(
        "استثناء من توفير البطارية", batteryOk, "التنبيهات تشتغل والموبايل نايم",
        "توفير البطارية ممكن يمنع الأذان أو يأخّره", "استثناء"
    ) {
        // Google Play does not allow the direct question, so its build opens the system list.
        val ok = !BuildConfig.STORE && runCatching {
            context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${context.packageName}")))
        }.isSuccess
        if (!ok) runCatching { context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
    }
    if (Build.VERSION.SDK_INT >= 34 && AlertSettingsStore.get(context).current.adhanFullScreen) {
        out += HealthItem(
            "شاشة الأذان فوق القفل", AdhanPlayerService.canUseFullScreen(context), "الأذان ينوّر الشاشة ويظهر فوق القفل",
            "أندرويد ١٤ قافل الإشعارات بملء الشاشة للتطبيق", "السماح"
        ) {
            runCatching {
                context.startActivity(Intent("android.settings.MANAGE_APP_USE_FULL_SCREEN_INTENT", Uri.parse("package:${context.packageName}")))
            }
        }
    }
    val audio = context.getSystemService(android.media.AudioManager::class.java)
    if (audio != null) {
        val alarmVol = audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM)
        out += HealthItem(
            "صوت المنبّه (اللي بيطلع عليه الأذان)", alarmVol > 0, "مسموع",
            "صوت المنبّه على الصفر، الأذان مش هيتسمع", "علّيه"
        ) {
            val max = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM)
            runCatching {
                audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, (max * 0.7f).toInt().coerceAtLeast(1), android.media.AudioManager.FLAG_SHOW_UI)
            }
        }
    }
    val blockedImportant = listOf(NoorAlert.ADHAN, NoorAlert.PRAYER, NoorAlert.ADHKAR, NoorAlert.SALAWAT)
        .filter { NoorNotifications.isChannelBlocked(context, it) }
    if (enabled) {
        out += HealthItem(
            "أنواع الإشعارات المهمة", blockedImportant.isEmpty(), "الأذان والأذكار والصلاة على النبي ﷺ مفعّلة",
            "متوقف: " + blockedImportant.joinToString("، ") { it.channelName }, "تفعيل"
        ) { blockedImportant.firstOrNull()?.let { openChannelSettings(context, it) } }
    }
    return out
}

private fun upcomingAlerts(context: Context): List<Triple<Long, NoorAlert, String>> {
    val plan = runCatching { AdhanScheduler.plan(context) }.getOrDefault(emptyList())
        .map { Triple(it.at, it.alert, it.title) }
    val alerts = AlertSettingsStore.get(context).current
    val salawat = if (alerts.salawatEnabled) listOf(Triple(SalawatReminder.scheduledAt(context) ?: SalawatReminder.nextTime(alerts), NoorAlert.SALAWAT, "الصلاة على النبي ﷺ")) else emptyList()
    return (plan + salawat).sortedBy { it.first }.take(6)
}

private fun formatWhen(at: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = at }
    val time = SimpleDateFormat("h:mm a", Locale.forLanguageTag("ar")).format(Date(at))
    val sameDay = now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR) && now.get(Calendar.YEAR) == then.get(Calendar.YEAR)
    return if (sameDay) time else "بكرة $time"
}

private fun testAlert(context: Context, viewModel: NoorMainViewModel, alert: NoorAlert) {
    when (alert) {
        NoorAlert.ADHAN -> viewModel.testAdhan()
        NoorAlert.SALAWAT -> viewModel.testSalawat()
        else -> {
            val ok = NoorNotifications.post(context, 4300 + alert.ordinal, alert, "تجربة: ${alert.channelName}", alert.description)
            if (!ok) viewModel.showMessage("الإشعارات مقفولة — اضغط «السماح» فوق")
        }
    }
}

private fun openAppNotificationSettings(context: Context) {
    val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
    } else {
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
    }
    runCatching { context.startActivity(intent) }
}

private fun openChannelSettings(context: Context, alert: NoorAlert) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return openAppNotificationSettings(context)
    NoorNotifications.ensureChannels(context)
    val intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        .putExtra(Settings.EXTRA_CHANNEL_ID, alert.channelId)
    if (runCatching { context.startActivity(intent) }.isFailure) openAppNotificationSettings(context)
}

private fun openSystemNotificationSettings(context: Context) {
    val tries = listOf(
        Intent("android.settings.NOTIFICATION_SETTINGS"),
        Intent(Settings.ACTION_SETTINGS)
    )
    for (i in tries) {
        if (runCatching { context.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
    }
}
