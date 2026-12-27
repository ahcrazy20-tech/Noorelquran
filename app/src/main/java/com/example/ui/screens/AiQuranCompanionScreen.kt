package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MenuBook
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ai.AiModel
import com.example.data.ai.AiProvider
import com.example.data.ai.AiSettings
import com.example.ui.components.MarkdownText
import com.example.ui.components.NoorCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.AiChatMessage
import com.example.ui.viewmodel.AiInsightState
import com.example.ui.viewmodel.NoorMainViewModel
import com.example.ui.viewmodel.QuranAiCompanionViewModel

private val QUICK_PROMPTS = listOf(
    "فاضلي إيه النهارده",
    "فسّر لي الآية التي أقرؤها الآن",
    "ما أحكام التجويد في هذه الآية؟",
    "اقترح لي خطة حفظ لجزء عمّ في شهر",
    "ما فضل سورة الملك؟",
    "كيف أتدبر القرآن في وقت قصير يومياً؟",
    "اشرح المد المتصل والمنفصل بأمثلة"
)

@Composable
fun AiQuranCompanionScreen(aiViewModel: QuranAiCompanionViewModel, mainViewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val ai by aiViewModel.aiSettings.collectAsState()
    val localStatus by aiViewModel.localStatus.collectAsState()
    var showAiSettings by remember { mutableStateOf(false) }

    // Without a key the assistant still does what it is asked; only its answers need a model.
    val messages by aiViewModel.messages.collectAsState()
    var commandsOnly by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    if (!ai.hasAnyKey && localStatus !is com.example.data.ai.LocalAi.Status.Ready && !commandsOnly && messages.size <= 1) {
        AiSetupScreen(aiViewModel, palette) { commandsOnly = true }
    } else {
        AiChatScreen(aiViewModel, mainViewModel, ai, palette, onOpenSettings = { showAiSettings = true })
    }
    if (showAiSettings) {
        AiSettingsSheet(aiViewModel, palette, onDismiss = { showAiSettings = false })
    }
}

// =====================================================================================
// First-time setup
// =====================================================================================

@Composable
private fun AiSetupScreen(aiViewModel: QuranAiCompanionViewModel, palette: NoorPalette, onCommands: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(Brush.linearGradient(listOf(palette.elevated, palette.card)))
                .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                .padding(18.dp)
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("فعّل المساعد القرآني", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 24.sp, color = palette.accent)
                }
                Text(
                    "المساعد يعمل بأقوى موديلات Google Gemini و xAI Grok. أضف مفتاحك مرة واحدة وسيظهر لك كل موديل متاح، ولو توقف موديل ينتقل المساعد تلقائياً للي بعده.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.text,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }
        }
        NoorCard(highlighted = true) {
            Text("اطلب من غير مفتاح ولا إنترنت", style = MaterialTheme.typography.titleMedium, color = palette.accent)
            Text("«سجّل إني صليت العصر جماعة»، «صحيني للقيام»، «كل يوم بعد الفجر شغّل سورة يس»، «فاضلي إيه النهارده»", style = MaterialTheme.typography.bodyMedium, color = palette.text, modifier = Modifier.padding(vertical = 6.dp))
            Button(onClick = onCommands, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background), modifier = Modifier.fillMaxWidth().testTag("ai_commands")) { Text("جرّب دلوقتي") }
        }
        LocalAiCard(palette, showSpeech = false)
        Text("أو استخدم موديلات السحابة الأقوى بمفتاح مجاني:", color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
        AiProvider.entries.forEach { provider -> KeyEditorCard(aiViewModel, provider, palette) }
        HowToGetKey(palette)
    }
}

@Composable
private fun HowToGetKey(palette: NoorPalette) {
    NoorCard {
        SectionHeader(title = "إزاي تجيب مفتاح مجاني؟", icon = Icons.Default.Info)
        Text(
            "Gemini (مجاني): افتح Google AI Studio ← Get API key ← Create API key، وانسخه هنا.\n" +
                "Grok: افتح console.x.ai ← API Keys ← Create.\n" +
                "المفتاح بيتحفظ على موبايلك بس، ومابيتبعتش غير لـ Google أو xAI مباشرة.",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textSecondary,
            modifier = Modifier.padding(top = 6.dp)
        )
    }
}

@Composable
private fun KeyEditorCard(aiViewModel: QuranAiCompanionViewModel, provider: AiProvider, palette: NoorPalette) {
    val context = LocalContext.current
    val ai by aiViewModel.aiSettings.collectAsState()
    val checking by aiViewModel.isCheckingKey.collectAsState()
    val keyMessage by aiViewModel.keyCheckMessage.collectAsState()
    val saved = ai.keyFor(provider)
    var input by remember(provider) { mutableStateOf("") }
    var visible by remember { mutableStateOf(false) }

    NoorCard(highlighted = saved != null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(provider.arabicName, style = MaterialTheme.typography.titleMedium, color = palette.accent)
                Text(
                    if (saved != null) "مفعّل • ${ai.models[provider]?.size ?: 0} موديل • ••••${saved.takeLast(4)}" else "غير مفعّل",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (saved != null) palette.highlight else palette.textSecondary
                )
            }
            if (saved != null) {
                IconButton(onClick = { aiViewModel.refreshModels(provider) }) { Icon(Icons.Default.Refresh, contentDescription = "تحديث الموديلات", tint = palette.accent) }
                IconButton(onClick = { aiViewModel.removeKey(provider) }) { Icon(Icons.Default.DeleteOutline, contentDescription = "حذف المفتاح", tint = palette.textSecondary) }
            }
        }
        OutlinedTextField(
            value = input,
            onValueChange = { input = it.trim() },
            placeholder = { Text(if (saved != null) "مفتاح جديد (اختياري)" else "الصق مفتاح API هنا") },
            singleLine = true,
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailingIcon = {
                IconButton(onClick = { visible = !visible }) {
                    Icon(if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = null)
                }
            },
            colors = noorFieldColors(palette),
            modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("key_${provider.name}")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
            Button(
                onClick = { aiViewModel.saveKey(provider, input); input = "" },
                enabled = input.length > 10 && !checking,
                colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background),
                modifier = Modifier.weight(1f)
            ) { Text(if (checking) "جارٍ التحقق…" else "حفظ وتفعيل") }
            OutlinedButton(
                onClick = { runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(provider.keyUrl))) } },
                modifier = Modifier.weight(1f)
            ) { Text("احصل على مفتاح", color = palette.accent) }
        }
        keyMessage?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = palette.accentLight, modifier = Modifier.padding(top = 6.dp)) }
    }
}

// =====================================================================================
// Chat
// =====================================================================================

@Composable
private fun AiChatScreen(
    aiViewModel: QuranAiCompanionViewModel,
    mainViewModel: NoorMainViewModel,
    ai: AiSettings,
    palette: NoorPalette,
    onOpenSettings: () -> Unit
) {
    val messages by aiViewModel.messages.collectAsState()
    val isGenerating by aiViewModel.isGeneratingChat.collectAsState()
    val chatError by aiViewModel.chatError.collectAsState()
    val insightState by aiViewModel.insightState.collectAsState()
    val surah by mainViewModel.selectedSurah.collectAsState()
    val settings by mainViewModel.settings.collectAsState()
    val ayahs by mainViewModel.ayahs.collectAsState()
    var input by remember { mutableStateOf("") }
    var useReadingContext by remember { mutableStateOf(true) }
    val listState = rememberLazyListState()

    val currentAyah = ayahs.firstOrNull { it.surahNumber == settings.lastSurah && it.numberInSurah == settings.lastAyah }
        ?: ayahs.firstOrNull()
    val readingContext = currentAyah?.let { a ->
        buildString {
            append("سورة ${surah.nameArabic}، الآية ${a.numberInSurah}: ﴿${a.textUthmani}﴾")
            a.tafsir?.let { append("\n${settings.tafsirSource.arabicName}: $it") }
        }
    }
    val contextToSend = if (useReadingContext) readingContext else null
    val refSurah = if (useReadingContext) currentAyah?.surahNumber else null
    val refAyah = if (useReadingContext) currentAyah?.numberInSurah else null

    val chosen = ai.availableModels().firstOrNull { it.key == ai.preferredModelKey }
    val itemCount = messages.size + 2
    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.size > 1) listState.animateScrollToItem(itemCount - 1)
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.background).imePadding()) {
        // Model bar
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(palette.card)
                    .clickable(onClick = onOpenSettings)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .testTag("ai_model_picker"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        chosen?.displayName ?: if (ai.hasAnyKey) "تلقائي: أفضل موديل متاح" else aiViewModel.localAi.label,
                        style = MaterialTheme.typography.titleSmall,
                        color = palette.text,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "${ai.availableModels().size} موديل • ${if (ai.autoFallback) "تحويل تلقائي عند التوقف" else "بدون تحويل"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textSecondary
                    )
                }
                Icon(Icons.Default.ExpandMore, contentDescription = "اختيار الموديل", tint = palette.accent)
            }
            IconButton(onClick = aiViewModel::clearChat) { Icon(Icons.Default.DeleteOutline, contentDescription = "محادثة جديدة", tint = palette.textSecondary) }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, contentDescription = "إعدادات المساعد", tint = palette.accent) }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                when (val state = insightState) {
                    AiInsightState.Idle -> NoorCard {
                        SectionHeader(title = "تدبّر آية", subtitle = "من المصحف اضغط على أي آية ثم «تدبّر مع المساعد»", icon = Icons.Default.AutoAwesome)
                        if (currentAyah != null) {
                            AssistChip(
                                onClick = { aiViewModel.analyzeAyahStructured(surah.nameArabic, currentAyah.numberInSurah, currentAyah.textUthmani, currentAyah.tafsir) },
                                label = { Text("تدبّر آخر آية قرأتها (${surah.nameArabic}: ${currentAyah.numberInSurah})") },
                                colors = AssistChipDefaults.assistChipColors(labelColor = palette.accent),
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                    AiInsightState.Loading -> NoorCard(highlighted = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = palette.accent, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("يتدبّر المساعد الآية الآن…", color = palette.text, modifier = Modifier.weight(1f))
                            IconButton(onClick = aiViewModel::clearInsight) { Icon(Icons.Default.Close, contentDescription = "إلغاء", tint = palette.textSecondary) }
                        }
                    }
                    is AiInsightState.Error -> NoorCard {
                        Row {
                            Text(state.message, color = palette.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                            IconButton(onClick = aiViewModel::clearInsight) { Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = palette.textSecondary) }
                        }
                    }
                    is AiInsightState.Success -> InsightCard(state, palette, onClose = aiViewModel::clearInsight)
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(QUICK_PROMPTS) { prompt ->
                        AssistChip(
                            onClick = { if (!isGenerating) aiViewModel.sendChatMessage(prompt, contextToSend, refSurah, refAyah) },
                            label = { Text(prompt, style = MaterialTheme.typography.labelMedium) },
                            colors = AssistChipDefaults.assistChipColors(labelColor = palette.accent)
                        )
                    }
                }
            }
            items(messages, key = { it.id }) { message ->
                ChatBubble(
                    message = message,
                    palette = palette,
                    isLastAnswer = !message.isUser && message == messages.lastOrNull() && message.id != "welcome",
                    onRegenerate = { aiViewModel.regenerateLast(contextToSend, refSurah, refAyah) },
                    onOpenAyah = { s, a -> mainViewModel.openAyah(s, a); mainViewModel.navigate("MUSHAF") },
                    onConfirm = { aiViewModel.confirmActions(message.id) },
                    onDecline = { aiViewModel.declineActions(message.id) },
                    onReported = { aiViewModel.hideReported(message.id) }
                )
            }
        }

        chatError?.let {
            Text(it, color = palette.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
        }
        val knowsMyDay by aiViewModel.knowsMyDay.collectAsState()
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp)) {
            FilterChip(
                selected = knowsMyDay,
                onClick = {
                    aiViewModel.setKnowsMyDay(!knowsMyDay)
                    mainViewModel.showMessage(if (knowsMyDay) "المساعد مش هيشوف سجلاتك" else "صلاتك ووردك وصيامك هيتبعتوا مع أسئلتك للموديل اللي بترد بيه")
                },
                label = { Text("يعرف يومي", style = MaterialTheme.typography.labelSmall) },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent, labelColor = palette.textSecondary)
            )
            FilterChip(
                selected = useReadingContext,
                onClick = { useReadingContext = !useReadingContext },
                leadingIcon = { Icon(Icons.Default.MenuBook, contentDescription = null, modifier = Modifier.size(16.dp)) },
                label = {
                    Text(
                        if (currentAyah != null) "اربط بالآية الحالية (${surah.nameArabic}: ${currentAyah.numberInSurah})" else "اربط بالآية الحالية",
                        style = MaterialTheme.typography.labelSmall
                    )
                },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = palette.accent.copy(alpha = 0.2f), selectedLabelColor = palette.accent, selectedLeadingIconColor = palette.accent, labelColor = palette.textSecondary)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(2000) },
                placeholder = { Text("اسأل، أو اطلب حاجة تتعمل…") },
                maxLines = 5,
                colors = noorFieldColors(palette),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f).testTag("ai_input")
            )
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = {
                    if (isGenerating) aiViewModel.stopGenerating()
                    else if (input.isNotBlank()) {
                        aiViewModel.sendChatMessage(input, contextToSend, refSurah, refAyah)
                        input = ""
                    }
                },
                enabled = isGenerating || input.isNotBlank(),
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (isGenerating || input.isNotBlank()) palette.accent else palette.accent.copy(alpha = 0.3f))
                    .testTag("ai_send")
            ) {
                if (isGenerating) Icon(Icons.Default.Stop, contentDescription = "إيقاف", tint = palette.background)
                else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = palette.background)
            }
        }
        Text(
            "إجابات المساعد للاستئناس وقد تخطئ؛ ارجع للتفاسير المعتمدة ولأهل العلم في الفتوى.",
            style = MaterialTheme.typography.labelSmall,
            color = palette.textSecondary,
            modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp)
        )
    }
}

@Composable
private fun ChatBubble(message: AiChatMessage, palette: NoorPalette, isLastAnswer: Boolean, onRegenerate: () -> Unit, onOpenAyah: (Int, Int) -> Unit = { _, _ -> }, onConfirm: () -> Unit = {}, onDecline: () -> Unit = {}, onReported: () -> Unit = {}) {
    var reporting by remember(message.id) { mutableStateOf(false) }
    if (reporting) ReportAnswerDialog(message.text, message.modelLabel, palette, onDismiss = { reporting = false }, onReported = onReported)
    val clipboard = LocalClipboardManager.current
    val shape = if (message.isUser) RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp) else RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (message.isUser) Arrangement.Start else Arrangement.End) {
        Column(
            modifier = Modifier
                .widthIn(max = 330.dp)
                .clip(shape)
                .background(if (message.isUser) palette.accent.copy(alpha = 0.18f) else palette.card)
                .border(1.dp, palette.accent.copy(alpha = if (message.isUser) 0.35f else 0.12f), shape)
                .padding(12.dp)
        ) {
            if (message.isUser) {
                Text(message.text, color = palette.text, style = MaterialTheme.typography.bodyLarge)
            } else if (message.reported) {
                Text("بلّغت عن الرد ده، فاتخفى من المحادثة.", color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("ai_reported"))
            } else if (message.text.isBlank() && message.isStreaming) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(message.modelLabel?.let { "يكتب: $it" } ?: "يكتب…", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
                }
            } else {
                MarkdownText(markdown = message.text, color = palette.text)
                if (message.actions.isNotEmpty()) ActionsCard(message, palette, onConfirm, onDecline)
                if (message.unverified.isNotEmpty()) {
                    Text(
                        "⚠️ تنبيه: هذا النص ليس مطابقاً لنص المصحف، لا تعتمد عليه: " + message.unverified.joinToString(" • ") { "«${it.take(80)}»" },
                        color = palette.error,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
                if (message.sources.isNotEmpty() && !message.isStreaming) {
                    com.example.ui.deep.SourcesRow(message.sources, palette, onOpenAyah)
                }
                if (!message.isStreaming && message.id != "welcome") {
                    HorizontalDivider(color = palette.accent.copy(alpha = 0.12f), modifier = Modifier.padding(vertical = 6.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(message.modelLabel.orEmpty(), style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        TextButton(onClick = { clipboard.setText(AnnotatedString(message.text)) }) { Text("نسخ", style = MaterialTheme.typography.labelSmall, color = palette.accent) }
                        TextButton(onClick = { reporting = true }, modifier = Modifier.testTag("ai_report")) { Text("بلّغ", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary) }
                        if (isLastAnswer) TextButton(onClick = onRegenerate) { Text("إجابة أخرى", style = MaterialTheme.typography.labelSmall, color = palette.accent) }
                    }
                }
            }
        }
    }
}

/** What the assistant offers to do, and the user's yes or no. */
@Composable
private fun ActionsCard(message: AiChatMessage, palette: NoorPalette, onConfirm: () -> Unit, onDecline: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).clip(RoundedCornerShape(14.dp)).background(palette.surface).padding(10.dp).testTag("ai_actions"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        message.actions.forEach { Text(it.summary, color = palette.text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
        when (message.actionsState) {
            com.example.ui.viewmodel.ActionsState.WAITING -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onConfirm, colors = ButtonDefaults.buttonColors(containerColor = palette.accent, contentColor = palette.background), modifier = Modifier.weight(1f).testTag("ai_actions_yes")) { Text("نفّذ") }
                OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f)) { Text("لأ", color = palette.accent) }
            }
            com.example.ui.viewmodel.ActionsState.DONE -> Text("✓ اتنفّذ", color = palette.highlight, style = MaterialTheme.typography.labelLarge)
            com.example.ui.viewmodel.ActionsState.DECLINED -> Text("اتلغى", color = palette.textSecondary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun InsightCard(state: AiInsightState.Success, palette: NoorPalette, onClose: () -> Unit) {
    val insight = state.insight
    var reporting by remember(insight) { mutableStateOf(false) }
    if (reporting) ReportAnswerDialog(
        listOf(insight.ayahReference, insight.coreMeaning, insight.tajweedRules.joinToString("\n"), insight.practicalAction, insight.memorizationTip).filter { it.isNotBlank() }.joinToString("\n\n"),
        insight.modelLabel, palette, onDismiss = { reporting = false }, onReported = onClose
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(palette.elevated, palette.card)))
            .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(20.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = palette.accent)
            Spacer(modifier = Modifier.width(8.dp))
            Text(insight.ayahReference, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = palette.accent, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = palette.textSecondary) }
        }
        InsightSection("المعنى والتدبر", insight.coreMeaning, palette)
        if (insight.tajweedRules.isNotEmpty()) InsightSection("أحكام التجويد", insight.tajweedRules.joinToString("\n") { "• $it" }, palette)
        InsightSection("عمل تطبيقي اليوم", insight.practicalAction, palette)
        InsightSection("نصيحة للحفظ", insight.memorizationTip, palette)
        if (insight.relatedAyat.isNotEmpty()) InsightSection("آيات ذات صلة", insight.relatedAyat.joinToString("\n") { "• $it" }, palette)
        insight.modelLabel?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, modifier = Modifier.padding(top = 8.dp)) }
        TextButton(onClick = { reporting = true }) { Text("بلّغ عن الرد", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary) }
    }
}

@Composable
private fun InsightSection(title: String, body: String, palette: NoorPalette) {
    if (body.isBlank()) return
    Text(title, style = MaterialTheme.typography.titleSmall, color = palette.accentLight, modifier = Modifier.padding(top = 10.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium, color = palette.text)
}

// =====================================================================================
// Settings sheet: keys, model list, fallback
// =====================================================================================

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AiSettingsSheet(aiViewModel: QuranAiCompanionViewModel, palette: NoorPalette, onDismiss: () -> Unit) {
    val ai by aiViewModel.aiSettings.collectAsState()
    var showKeys by remember { mutableStateOf(!ai.hasAnyKey) }
    ModalBottomSheet(
        onDismissRequest = { aiViewModel.clearKeyMessage(); onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.surface
    ) {
        LazyColumn(
            modifier = Modifier.heightIn(max = 640.dp),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            item {
                Text("الموديلات", fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp, color = palette.accent)
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("تحويل تلقائي لموديل آخر", color = palette.text, style = MaterialTheme.typography.bodyLarge)
                        Text("لو الموديل اتقفل أو وصل للحد، المساعد يجرب اللي بعده (وبعدين المزوّد التاني)", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = ai.autoFallback,
                        onCheckedChange = aiViewModel::setAutoFallback,
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                    )
                }
                ModelRow(title = "تلقائي: أفضل موديل متاح", subtitle = "يختار الأحدث والأقوى ويتنقل لو حصلت مشكلة", selected = ai.preferredModelKey == null, palette = palette) {
                    aiViewModel.selectModel(null)
                }
            }
            item { LocalAiCard(palette, showSpeech = false) }
            AiProvider.entries.filter { ai.keyFor(it) != null }.forEach { provider ->
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp)) {
                        Text(provider.arabicName, style = MaterialTheme.typography.titleMedium, color = palette.accent, modifier = Modifier.weight(1f))
                        TextButton(onClick = { aiViewModel.refreshModels(provider) }) {
                            Icon(Icons.Default.Refresh, contentDescription = null, tint = palette.accent, modifier = Modifier.size(16.dp))
                            Text(" تحديث", color = palette.accent, style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
                val list: List<AiModel> = ai.availableModels().filter { it.provider == provider }
                items(list, key = { it.key }) { model ->
                    ModelRow(
                        title = model.displayName,
                        subtitle = model.id,
                        selected = ai.preferredModelKey == model.key,
                        palette = palette
                    ) { aiViewModel.selectModel(model) }
                }
            }
            item {
                TextButton(onClick = { showKeys = !showKeys }, modifier = Modifier.padding(top = 8.dp)) {
                    Text(if (showKeys) "إخفاء المفاتيح" else "إدارة المفاتيح (Gemini / Grok)", color = palette.accent)
                }
            }
            if (showKeys) {
                items(AiProvider.entries) { provider -> KeyEditorCard(aiViewModel, provider, palette) }
                item { HowToGetKey(palette) }
            }
        }
    }
}

@Composable
private fun ModelRow(title: String, subtitle: String, selected: Boolean, palette: NoorPalette, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) palette.accent.copy(alpha = 0.14f) else palette.card)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (selected) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (selected) palette.accent else palette.textSecondary
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = palette.text, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = palette.textSecondary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        }
    }
}
