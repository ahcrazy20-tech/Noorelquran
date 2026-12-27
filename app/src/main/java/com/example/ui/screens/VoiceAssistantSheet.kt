package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel

private val EXAMPLES = listOf(
    "شغّل سورة الكهف بصوت المنشاوي",
    "فين وقفت؟",
    "كمّل القراءة",
    "الصلاة الجاية امتى؟",
    "افتح صفحة ٢٥٠",
    "اقفل بعد ٢٠ دقيقة",
    "فسّر الآية",
    "دوّر على آيات عن الصبر",
    "افتح جزء عم",
    "رحلة مع السورة",
    "سجّل إني صليت العصر جماعة",
    "كل يوم بعد الفجر شغّل سورة يس",
    "صحيني للقيام",
    "فاضلي إيه النهارده"
)

/** "Hey Noor": talk to the app in Egyptian or standard Arabic; it acts and answers by voice. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun VoiceAssistantSheet(viewModel: NoorMainViewModel, palette: NoorPalette, onLive: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val state by viewModel.voice.collectAsState()
    var typed by remember { mutableStateOf("") }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) viewModel.openVoiceAssistant() else viewModel.showMessage("اسمح بالميكروفون لتتكلم مع المساعد، أو اكتب طلبك")
    }
    val hasMic = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    LaunchedEffect(Unit) {
        if (hasMic) viewModel.openVoiceAssistant() else micPermission.launch(Manifest.permission.RECORD_AUDIO)
    }

    ModalBottomSheet(
        onDismissRequest = { viewModel.closeVoiceAssistant(); onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = palette.surface
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("المساعد الصوتي", fontFamily = AmiriFontFamily, fontSize = 24.sp, color = palette.accent)
            Text("تكلّم بالمصري أو بالفصحى، وأنا أنفّذ وأرد عليك بالصوت", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
            Spacer(modifier = Modifier.height(18.dp))

            val pulse by animateFloatAsState(if (state.listening) 1f + (state.level.coerceIn(0f, 10f) / 30f) else 1f, label = "pulse")
            Box(
                modifier = Modifier
                    .size(120.dp)
                    .scale(pulse)
                    .clip(CircleShape)
                    .background(Brush.radialGradient(listOf(palette.accent, palette.accent.copy(alpha = 0.55f))))
                    .border(3.dp, palette.accentLight.copy(alpha = if (state.listening) 0.9f else 0.3f), CircleShape)
                    .clickable {
                        when {
                            !hasMic -> micPermission.launch(Manifest.permission.RECORD_AUDIO)
                            state.listening -> viewModel.stopVoiceListening()
                            else -> viewModel.startVoiceListening()
                        }
                    }
                    .testTag("voice_mic"),
                contentAlignment = Alignment.Center
            ) {
                if (state.thinking) CircularProgressIndicator(color = palette.background, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
                else Icon(Icons.Default.Mic, contentDescription = "تكلّم", tint = palette.background, modifier = Modifier.size(54.dp))
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                when {
                    state.listening -> "أسمعك…"
                    state.thinking -> "لحظة…"
                    else -> "اضغط وتكلّم"
                },
                color = palette.accent,
                style = MaterialTheme.typography.titleSmall
            )
            val heardLine = state.partial.ifBlank { state.heard }
            if (heardLine.isNotBlank()) {
                Text("«$heardLine»", color = palette.text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 10.dp))
            }
            if (state.reply.isNotBlank()) {
                Text(
                    state.reply,
                    color = palette.text,
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .padding(top = 12.dp)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.accent.copy(alpha = 0.1f))
                        .padding(14.dp)
                )
            }

            Text(
                "📞 كلّم نور مكالمة مباشرة",
                color = palette.background,
                style = MaterialTheme.typography.titleSmall,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 14.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.accent)
                    .clickable { viewModel.closeVoiceAssistant(); onLive() }
                    .padding(12.dp)
                    .testTag("voice_live")
            )

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(top = 14.dp)) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("محادثة مستمرة", color = palette.text, style = MaterialTheme.typography.titleSmall)
                    Text("بعد كل رد يسمعك تاني من غير ما تلمس الشاشة", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                }
                Switch(
                    checked = state.continuous,
                    onCheckedChange = viewModel::setVoiceContinuous,
                    colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent)
                )
            }

            OutlinedTextField(
                value = typed,
                onValueChange = { typed = it },
                placeholder = { Text("أو اكتب طلبك هنا") },
                singleLine = true,
                trailingIcon = {
                    IconButton(onClick = { if (typed.isNotBlank()) { viewModel.handleVoiceText(typed); typed = "" } }) {
                        Icon(Icons.Default.Send, contentDescription = "إرسال", tint = palette.accent)
                    }
                },
                colors = noorFieldColors(palette),
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            )

            Text("جرّب تقول:", color = palette.textSecondary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                EXAMPLES.forEach { ex ->
                    Text(
                        ex,
                        color = palette.text,
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .background(palette.card)
                            .clickable { viewModel.handleVoiceText(ex) }
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.width(1.dp))
        }
    }
}
