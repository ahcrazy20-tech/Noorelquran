package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.ai.LocalAi
import com.example.speech.SpeechRecitationManager
import com.example.ui.components.NoorCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.arabicNumber
import com.example.ui.theme.NoorPalette
import kotlinx.coroutines.launch

/** Download / manage the on-device model so the assistant works with no key and no internet. */
@Composable
fun LocalAiCard(palette: NoorPalette, showSpeech: Boolean = true) {
    val context = LocalContext.current
    val local = remember { LocalAi.get(context) }
    val status by local.status.collectAsState()
    val engineState by local.engineState.collectAsState()
    val preferLocal by local.preferLocal.collectAsState()
    val useGpu by local.useGpu.collectAsState()
    val blocked by local.blocked.collectAsState()
    val scope = rememberCoroutineScope()
    var message by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var diagnosis by remember { mutableStateOf<String?>(null) }
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            message = "جارٍ نسخ الملف…"
            scope.launch { message = local.importModel(uri).fold({ "تم تركيب الموديل ✓" }, { it.message }) }
        }
    }

    NoorCard(highlighted = status is LocalAi.Status.Ready) {
        SectionHeader(
            title = "الذكاء الاصطناعي على الجهاز",
            subtitle = "المساعد يشتغل من غير نت ومن غير مفتاح",
            icon = Icons.Default.PhoneAndroid
        )
        Text(
            "بتنزّل الموديل مرة واحدة (${local.spec.title})، وبعدها المساعد ومعاني الكلمات والبحث بالمعنى واسأل المصحف والمساعد الصوتي يشتغلوا على الموبايل نفسه. " +
                "لو عندك مفتاح ونت هيستخدم Gemini/Grok الأقوى، ولو النت قطع أو مفيش مفتاح يتحول للموديل المحلي تلقائياً.",
            color = palette.textSecondary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp)
        )
        // Model choice: Qwen 2.5 (lighter) or Qwen 3 (stronger in Arabic).
        Text("اختار الموديل:", color = palette.accent, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = 8.dp))
        com.example.data.ai.LocalModels.all.forEach { m ->
            val chosen = local.spec.id == m.id
            Column(
                Modifier.fillMaxWidth().padding(top = 6.dp)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
                    .background(if (chosen) palette.accent.copy(alpha = 0.16f) else palette.surface)
                    .clickable(enabled = !chosen) {
                        message = "جارٍ التحويل إلى ${m.title}… الموديل القديم هيتمسح والجديد هيتنزل."
                        local.chooseModel(m)
                    }
                    .padding(10.dp)
            ) {
                Text((if (chosen) "● " else "○ ") + m.title, color = if (chosen) palette.accent else palette.text, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                Text(m.description, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
            }
        }
        val ram = local.totalRamBytes()
        if (ram in 1 until local.spec.minRamBytes) {
            Text(
                "تنبيه: رامات جهازك حوالي ${LocalAi.gb(ram)} جيجا، الموديل ممكن يبقى بطيء أو ما يشتغلش.",
                color = palette.highlight,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 6.dp)
            )
        }

        when (val s = status) {
            LocalAi.Status.NotDownloaded -> {
                Text(
                    "الحجم حوالي ${LocalAi.gb(local.spec.approxBytes)} جيجا • المساحة الفاضية ${LocalAi.gb(local.freeSpaceBytes())} جيجا. يُفضّل التنزيل على واي فاي.",
                    color = palette.text,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Button(
                    onClick = local::startDownload,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) { Text("نزّل الموديل المحلي") }
                OutlinedButton(onClick = { importer.launch(arrayOf("*/*")) }, modifier = Modifier.fillMaxWidth()) {
                    Text("عندي ملف ‎.litertlm‎ جاهز", color = palette.accent)
                }
            }
            is LocalAi.Status.Downloading -> {
                Text(
                    "جارٍ التنزيل ${arabicNumber(s.percent)}٪ (${LocalAi.gb(s.downloaded)} من ${LocalAi.gb(s.total)} جيجا). سيب التطبيق مفتوح لحد ما يخلص.",
                    color = palette.text,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
                LinearProgressIndicator(
                    progress = { s.percent / 100f },
                    color = palette.accent,
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
                OutlinedButton(onClick = local::pauseDownload, modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Text("إيقاف مؤقت", color = palette.accent)
                }
            }
            is LocalAi.Status.Paused -> {
                val pct = if (s.total > 0) ((s.downloaded * 100) / s.total).toInt() else 0
                Text(
                    (s.error?.let { "$it\n" } ?: "") + "اتنزّل ${arabicNumber(pct)}٪ — كمّل من نفس المكان.",
                    color = if (s.error != null) palette.highlight else palette.text,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
                LinearProgressIndicator(progress = { pct / 100f }, color = palette.accent, modifier = Modifier.fillMaxWidth().padding(top = 6.dp))
                Button(
                    onClick = local::startDownload,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                ) { Text("استكمال التنزيل") }
                OutlinedButton(onClick = local::deleteModel, modifier = Modifier.fillMaxWidth()) {
                    Text("إلغاء وحذف الجزء المتنزّل", color = palette.textSecondary)
                }
            }
            is LocalAi.Status.Ready -> {
                if (blocked) {
                    Text(
                        "⚠️ الموديل قفل التطبيق آخر مرة وهو بيتحمّل في الذاكرة، فوقّفته تلقائياً عشان التطبيق ما يقفلش تاني. " +
                            "غالباً رامات الموبايل مش مكفّية الموديل وهو شغال مع باقي التطبيقات. المساعد هيستخدم Gemini/Grok بمفتاحك لحد ما تجرّب تاني.",
                        color = palette.highlight,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                        OutlinedButton(onClick = { local.unblock(); message = "اقفل التطبيقات التانية وبعدين اضغط «جرّبه»" }, modifier = Modifier.weight(1f)) {
                            Text("جرّب تاني", color = palette.accent)
                        }
                        OutlinedButton(onClick = local::deleteModel, modifier = Modifier.weight(1f)) {
                            Text("احذف الموديل", color = palette.textSecondary)
                        }
                    }
                    return@NoorCard
                }
                Text(
                    "جاهز ✓ ${s.file.name.substringBefore(".litertlm")} • ${LocalAi.gb(s.file.length())} جيجا" +
                        when (engineState) {
                            LocalAi.EngineState.Loading -> " • جارٍ التحميل في الذاكرة…"
                            LocalAi.EngineState.Loaded -> " • شغّال"
                            LocalAi.EngineState.Failed -> " • فشل التشغيل: ${local.lastEngineError.orEmpty()}"
                            LocalAi.EngineState.Idle -> ""
                        },
                    color = palette.accent,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp)
                )
                ToggleRow("استخدم الموديل المحلي دائماً", "حتى لو فيه مفتاح ونت (خصوصية أكتر ومن غير استهلاك باقة)، والسحابة احتياطي", preferLocal, palette, local::setPreferLocal)
                ToggleRow("تسريع بكارت الشاشة (GPU)", "أسرع على أغلب الموبايلات الحديثة، ولو ما اشتغلش بيرجع للمعالج تلقائياً", useGpu, palette, local::setUseGpu)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Button(
                        onClick = {
                            testing = true
                            message = "جارٍ التجربة… أول مرة بتاخد ثواني لتحميل الموديل"
                            scope.launch {
                                message = runCatching {
                                    local.generate("أنت مساعد قرآني. أجب بجملة واحدة قصيرة.", "ما فضل قراءة سورة الإخلاص؟")
                                }.fold({ "رد الموديل: $it" }, { "فشلت التجربة: ${it.message}" })
                                testing = false
                            }
                        },
                        enabled = !testing,
                        colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                        modifier = Modifier.weight(1f)
                    ) {
                        if (testing) CircularProgressIndicator(strokeWidth = 2.dp, color = palette.background, modifier = Modifier.size(16.dp))
                        else Text("جرّبه")
                    }
                    OutlinedButton(onClick = local::deleteModel, modifier = Modifier.weight(1f)) {
                        Text("احذف الموديل", color = palette.textSecondary)
                    }
                }
                OutlinedButton(
                    onClick = {
                        testing = true
                        diagnosis = null
                        message = "جارٍ التشخيص… ممكن ياخد دقيقة"
                        scope.launch {
                            val report = runCatching { local.diagnose() }.getOrElse { "فشل التشخيص: ${it.message}" }
                            diagnosis = report
                            message = null
                            testing = false
                        }
                    },
                    enabled = !testing,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
                ) {
                    Text("🩺 تشخيص الموديل (لو الردود غلط)", color = palette.accent)
                }
            }
        }
        message?.let {
            Text(it, color = palette.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
        }
        diagnosis?.let { report ->
            androidx.compose.foundation.text.selection.SelectionContainer {
                Text(report, color = palette.text, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
            }
            OutlinedButton(
                onClick = {
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND)
                        .setType("text/plain")
                        .putExtra(android.content.Intent.EXTRA_TEXT, "تشخيص الموديل المحلي - نور المرتل\n\n$report")
                    context.startActivity(android.content.Intent.createChooser(send, "مشاركة التشخيص"))
                },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) { Text("مشاركة التشخيص", color = palette.accent) }
        }

        if (showSpeech) {
            Text(
                "التسميع والمساعد الصوتي من غير نت: نزّل حزمة التعرف على الكلام العربي مرة واحدة، والتطبيق هيستخدمها تلقائياً لما النت يقطع.",
                color = palette.textSecondary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(top = 12.dp)
            )
            OutlinedButton(
                onClick = { message = SpeechRecitationManager.openOfflineSpeechSetup(context) },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) {
                androidx.compose.material3.Icon(Icons.Default.CloudDownload, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Text("  حزمة الكلام العربي بدون نت", color = palette.accent)
            }
        }
    }
}

@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, palette: NoorPalette, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.text, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
        )
    }
}
