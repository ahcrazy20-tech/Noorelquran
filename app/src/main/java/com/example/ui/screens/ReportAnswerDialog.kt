package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import com.example.BuildConfig
import com.example.ui.theme.NoorPalette

/** Why an answer of the assistant is reported. */
enum class ReportReason(val arabicName: String) {
    WRONG("معلومة دينية غلط"),
    FAKE("آية أو حديث مش صحيح"),
    OFFENSIVE("كلام مسيء أو ضار"),
    OTHER("سبب تاني")
}

/** What a report holds: the answer and its model, and never the question, which may be private. */
internal fun reportText(answer: String, model: String?, reason: ReportReason): String =
    "بلاغ عن رد من المساعد\nالسبب: ${reason.arabicName}\nالموديل: ${model ?: "غير معروف"}\n" +
        "الإصدار: ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n\nالرد:\n${answer.take(4000)}"

/** Reports an answer: it is hidden at once, and the user sends the report the way they choose. */
@Composable
internal fun ReportAnswerDialog(answer: String, model: String?, palette: NoorPalette, onDismiss: () -> Unit, onReported: () -> Unit) {
    val context = LocalContext.current
    var reason by remember { mutableStateOf(ReportReason.WRONG) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surface,
        title = { Text("بلّغ عن الرد", color = palette.accent) },
        text = {
            Column {
                ReportReason.entries.forEach { r ->
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { reason = r }) {
                        RadioButton(selected = reason == r, onClick = { reason = r }, colors = RadioButtonDefaults.colors(selectedColor = palette.accent, unselectedColor = palette.textSecondary))
                        Text(r.arabicName, color = palette.text, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                Text("الرد هيتخفى من المحادثة. البلاغ فيه الرد واسم الموديل بس، من غير سؤالك.", color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onReported(); share(context, reportText(answer, model, reason)) }, modifier = Modifier.testTag("ai_report_send")) { Text("ابعت البلاغ", color = palette.accent) }
        },
        dismissButton = {
            TextButton(onClick = { onDismiss(); onReported() }, modifier = Modifier.testTag("ai_report_hide")) { Text("اخفيه بس", color = palette.textSecondary) }
        }
    )
}

private fun share(context: Context, text: String) {
    val send = Intent(Intent.ACTION_SEND).setType("text/plain")
        .putExtra(Intent.EXTRA_SUBJECT, "بلاغ عن رد من مساعد نور المرتل")
        .putExtra(Intent.EXTRA_TEXT, text)
    runCatching { context.startActivity(Intent.createChooser(send, "ابعت البلاغ").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
