package com.example.ui.library

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.domain.ArabicText
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Backup file export / import and the automatic weekly backup (Downloads + optional Drive file). */
@Composable
fun BackupScreen(vm: LibraryViewModel) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val status by vm.backup.status.collectAsState()
    val busy by vm.busy.collectAsState()
    val pending by vm.pendingRestore.collectAsState()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.exportBackup(uri)
    }
    val autoTargetLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "ملف مختار"
            vm.backup.setAutoTarget(uri, name)
            vm.backupNow()
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.openBackup(uri)
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Text(
            "كل اللي بنيته في التطبيق في ملف واحد: الختمات وخطة الحفظ والعلامات والملاحظات والتظليل ودفتر التدبّر وقوائم التشغيل والإحصائيات والإعدادات والتنبيهات.",
            color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium
        )
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth(), color = palette.accent, trackColor = palette.accent.copy(alpha = 0.15f))

        Section("نسخة يدوية", palette) {
            Button(
                onClick = { exportLauncher.launch(vm.backup.fileName()) },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                modifier = Modifier.fillMaxWidth()
            ) { Text("💾 احفظ نسخة في ملف…") }
            OutlinedButton(onClick = {
                vm.shareBackup { file ->
                    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = "application/json"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "ابعت النسخة الاحتياطية"))
                }
            }, enabled = !busy, modifier = Modifier.fillMaxWidth()) { Text("📤 ابعتها (واتساب، Drive، إيميل…)", color = palette.accent) }
        }

        Section("نسخة تلقائية", palette) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("نسخة تلقائية كل ${ArabicText.toArabicDigits(status.everyDays.toString())} أيام", color = palette.text, fontWeight = FontWeight.Bold)
                    Text("بتتحفظ في Downloads/NoorAlMurattil وتفضل حتى لو مسحت التطبيق (آخر ٤ نسخ).", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = status.autoEnabled,
                    onCheckedChange = { on -> vm.backup.update { it.copy(autoEnabled = on) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 3, 7, 14).forEach { d ->
                    val on = status.everyDays == d
                    TextButton(
                        onClick = { vm.backup.update { it.copy(everyDays = d) } },
                        modifier = Modifier.clip(RoundedCornerShape(50)).background(if (on) palette.accent.copy(alpha = 0.18f) else palette.card)
                    ) {
                        Text(if (d == 1) "يومياً" else if (d == 7) "أسبوعياً" else "كل ${ArabicText.toArabicDigits(d.toString())} يوم", color = if (on) palette.accent else palette.textSecondary)
                    }
                }
            }
            Text(
                if (status.driveName != null) "☁️ وكمان بتتحدّث على: ${status.driveName}"
                else "☁️ تقدر كمان تختار ملف على Google Drive (أو أي مكان) والتطبيق يحدّثه لوحده كل مرة.",
                color = palette.text, style = MaterialTheme.typography.bodyMedium
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { autoTargetLauncher.launch(vm.backup.fileName().replace(Regex("-\\d{4}-\\d{2}-\\d{2}"), "")) }) {
                    Text(if (status.driveName != null) "غيّر الملف" else "اختار ملف على Drive", color = palette.accent)
                }
                if (status.driveName != null) TextButton(onClick = { vm.backup.setAutoTarget(null, null) }) { Text("إلغاء", color = palette.textSecondary) }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("ضمّ مفاتيح الذكاء الاصطناعي", color = palette.text)
                    Text("مقفولة افتراضياً عشان لو بعت الملف لحد ميوصلهوش مفتاحك.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = status.includeAiKeys,
                    onCheckedChange = { on -> vm.backup.update { it.copy(includeAiKeys = on) } },
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                )
            }
            val last = if (status.lastAutoAt > 0) SimpleDateFormat("d MMMM yyyy - h:mm a", Locale("ar")).format(Date(status.lastAutoAt)) else "لسه"
            Text("آخر نسخة تلقائية: $last" + (if (status.lastAutoWhere.isNotBlank()) " • ${status.lastAutoWhere}" else ""), color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
            status.lastError?.let { Text("⚠️ $it", color = palette.error, style = MaterialTheme.typography.bodySmall) }
            OutlinedButton(onClick = vm::backupNow, enabled = !busy) { Text("اعمل نسخة دلوقتي", color = palette.accent) }
        }

        Section("استرجاع", palette) {
            Text("اختار ملف نسخة احتياطية وهتشوف فيه إيه قبل ما يترجع. الاسترجاع بيستبدل البيانات الحالية.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
            Button(
                onClick = { restoreLauncher.launch(arrayOf("application/json", "application/octet-stream", "text/plain", "*/*")) },
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = palette.card, contentColor = palette.accent),
                modifier = Modifier.fillMaxWidth()
            ) { Text("📂 استرجع من ملف…") }
        }
    }

    pending?.let { (_, s) ->
        val date = SimpleDateFormat("d MMMM yyyy - h:mm a", Locale("ar")).format(Date(s.createdAt))
        fun n(v: Int) = ArabicText.toArabicDigits(v.toString())
        AlertDialog(
            onDismissRequest = vm::cancelRestore,
            containerColor = palette.surface,
            title = { Text("استرجاع النسخة؟", fontFamily = AmiriFontFamily, color = palette.accent, fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "نسخة يوم $date" + (if (s.appVersion.isNotBlank()) " (إصدار ${s.appVersion})" else "") + "\n\n" +
                        "• ختمات: ${n(s.khatmat)}\n• علامات وملاحظات: ${n(s.bookmarks)}\n• تظليل: ${n(s.highlights)}\n" +
                        "• تأملات في دفتر التدبّر: ${n(s.reflections)}\n• صفحات محفوظة: ${n(s.hifzPages)}\n• قوائم تشغيل: ${n(s.playlists)}\n\n" +
                        "البيانات الحالية هتتبدل بالنسخة دي والتطبيق هيفتح من جديد.",
                    color = palette.text
                )
            },
            confirmButton = { TextButton(onClick = vm::confirmRestore) { Text("استرجع", color = palette.accent, fontWeight = FontWeight.Bold) } },
            dismissButton = { TextButton(onClick = vm::cancelRestore) { Text("إلغاء", color = palette.textSecondary) } }
        )
    }
}

@Composable
private fun Section(title: String, palette: NoorPalette, content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(palette.surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(title, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, color = palette.accent, style = MaterialTheme.typography.titleMedium)
        content()
    }
}
