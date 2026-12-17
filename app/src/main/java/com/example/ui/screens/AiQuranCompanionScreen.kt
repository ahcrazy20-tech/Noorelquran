package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    "ما أحكام النون الساكنة والتنوين؟",
    "اقترح لي خطة حفظ لجزء عمّ في شهر",
    "ما فضل سورة الملك؟",
    "كيف أتدبر القرآن في وقت قصير يومياً؟",
    "اشرح معنى المد المتصل والمنفصل"
)

@Composable
fun AiQuranCompanionScreen(aiViewModel: QuranAiCompanionViewModel, mainViewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val messages by aiViewModel.messages.collectAsState()
    val isGenerating by aiViewModel.isGeneratingChat.collectAsState()
    val chatError by aiViewModel.chatError.collectAsState()
    val insightState by aiViewModel.insightState.collectAsState()
    val surah by mainViewModel.selectedSurah.collectAsState()
    val settings by mainViewModel.settings.collectAsState()
    val ayahs by mainViewModel.ayahs.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    if (!aiViewModel.isAvailable) {
        Box(modifier = Modifier.fillMaxSize().background(palette.background).padding(20.dp), contentAlignment = Alignment.Center) {
            NoorCard {
                SectionHeader(title = "المساعد القرآني", subtitle = "غير مفعّل في هذه النسخة", icon = Icons.Default.AutoAwesome)
                Spacer(modifier = Modifier.height(10.dp))
                Text(QuranAiCompanionViewModel.UNAVAILABLE_MESSAGE, style = MaterialTheme.typography.bodyMedium, color = palette.textSecondary)
            }
        }
        return
    }

    val itemCount = messages.size + 2
    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(itemCount - 1)
    }

    Column(modifier = Modifier.fillMaxSize().background(palette.background).imePadding()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                // Structured insight for an ayah (opened from the mushaf, or the current reading position).
                when (val state = insightState) {
                    AiInsightState.Idle -> NoorCard {
                        SectionHeader(title = "تدبّر آية", subtitle = "اختر أي آية من المصحف واضغط «تدبّر مع المساعد»", icon = Icons.Default.AutoAwesome)
                        val current = ayahs.firstOrNull { it.numberInSurah == settings.lastAyah && it.surahNumber == settings.lastSurah }
                        if (current != null) {
                            AssistChip(
                                onClick = { aiViewModel.analyzeAyahStructured(surah.nameArabic, current.numberInSurah, current.textUthmani) },
                                label = { Text("تدبّر آخر آية قرأتها (${surah.nameArabic}: ${current.numberInSurah})") },
                                colors = AssistChipDefaults.assistChipColors(labelColor = palette.accent),
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                    AiInsightState.Loading -> NoorCard(highlighted = true) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), color = palette.accent, strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                            Text("يتدبّر المساعد الآية الآن…", color = palette.text)
                        }
                    }
                    is AiInsightState.Error -> NoorCard {
                        Text(state.message, color = palette.error)
                        IconButton(onClick = aiViewModel::clearInsight) { Icon(Icons.Default.Close, contentDescription = "إغلاق", tint = palette.textSecondary) }
                    }
                    is AiInsightState.Success -> InsightCard(state, palette, onClose = aiViewModel::clearInsight)
                }
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(QUICK_PROMPTS) { prompt ->
                        AssistChip(
                            onClick = { if (!isGenerating) aiViewModel.sendChatMessage(prompt) },
                            label = { Text(prompt, style = MaterialTheme.typography.labelMedium) },
                            colors = AssistChipDefaults.assistChipColors(labelColor = palette.accent)
                        )
                    }
                }
            }
            items(messages, key = { it.id }) { message -> ChatBubble(message, palette) }
        }

        chatError?.let {
            Text(it, color = palette.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 16.dp))
        }
        Row(verticalAlignment = Alignment.Top, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp).padding(start = 6.dp)) {
            Icon(Icons.Default.Info, contentDescription = null, tint = palette.textSecondary, modifier = Modifier.size(14.dp).padding(top = 2.dp))
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                "إجابات المساعد للاستئناس وقد تخطئ؛ ارجع للتفاسير المعتمدة ولأهل العلم في الفتوى.",
                style = MaterialTheme.typography.labelSmall,
                color = palette.textSecondary
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it.take(1000) },
                placeholder = { Text("اسأل عن آية، حكم تجويد، أو خطة حفظ…") },
                maxLines = 4,
                colors = noorFieldColors(palette),
                shape = RoundedCornerShape(20.dp),
                modifier = Modifier.weight(1f).testTag("ai_input")
            )
            Spacer(modifier = Modifier.width(6.dp))
            IconButton(
                onClick = {
                    if (input.isNotBlank() && !isGenerating) {
                        aiViewModel.sendChatMessage(input)
                        input = ""
                    }
                },
                enabled = input.isNotBlank() && !isGenerating,
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .background(if (input.isNotBlank() && !isGenerating) palette.accent else palette.accent.copy(alpha = 0.3f))
                    .testTag("ai_send")
            ) {
                if (isGenerating) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = palette.background, strokeWidth = 2.dp)
                else Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "إرسال", tint = palette.background)
            }
        }
    }
}

@Composable
private fun ChatBubble(message: AiChatMessage, palette: NoorPalette) {
    val shape = if (message.isUser) RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp) else RoundedCornerShape(4.dp, 18.dp, 18.dp, 18.dp)
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = if (message.isUser) Arrangement.Start else Arrangement.End) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(shape)
                .background(if (message.isUser) palette.accent.copy(alpha = 0.18f) else palette.card)
                .border(1.dp, palette.accent.copy(alpha = if (message.isUser) 0.35f else 0.12f), shape)
                .padding(12.dp)
        ) {
            if (message.isUser) {
                Text(message.text, color = palette.text, style = MaterialTheme.typography.bodyLarge)
            } else if (message.text.isBlank() && message.isStreaming) {
                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
            } else {
                MarkdownText(markdown = message.text, color = palette.text)
            }
        }
    }
}

@Composable
private fun InsightCard(state: AiInsightState.Success, palette: NoorPalette, onClose: () -> Unit) {
    val insight = state.insight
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
        InsightSection("المعنى الإجمالي", insight.coreMeaning, palette)
        if (insight.tajweedRules.isNotEmpty()) {
            InsightSection("أحكام التجويد", insight.tajweedRules.joinToString("\n") { "• $it" }, palette)
        }
        InsightSection("عمل تطبيقي اليوم", insight.practicalAction, palette)
        InsightSection("نصيحة للحفظ", insight.memorizationTip, palette)
    }
}

@Composable
private fun InsightSection(title: String, body: String, palette: NoorPalette) {
    if (body.isBlank()) return
    Text(title, style = MaterialTheme.typography.titleSmall, color = palette.accentLight, modifier = Modifier.padding(top = 10.dp))
    Text(body, style = MaterialTheme.typography.bodyMedium, color = palette.text)
}
