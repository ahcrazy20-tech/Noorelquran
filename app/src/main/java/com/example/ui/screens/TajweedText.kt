package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.unit.dp
import com.example.domain.TajweedRule
import com.example.domain.TajweedRules
import com.example.ui.theme.NoorPalette

/** Appends [text], colouring tajweed rules when [enabled]. */
fun AnnotatedString.Builder.appendTajweed(text: String, enabled: Boolean, base: SpanStyle? = null) {
    val start = length
    append(text)
    if (base != null) addStyle(base, start, length)
    if (!enabled) return
    TajweedRules.spans(text).forEach { span ->
        addStyle(SpanStyle(color = Color(span.rule.argb)), start + span.start, start + span.end)
    }
}

fun tajweedString(text: String, enabled: Boolean): AnnotatedString =
    AnnotatedString.Builder().apply { appendTajweed(text, enabled) }.toAnnotatedString()

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TajweedLegend(palette: NoorPalette, modifier: Modifier = Modifier) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = modifier) {
        TajweedRule.entries.forEach { rule ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(rule.argb)))
                Spacer(modifier = Modifier.width(4.dp))
                Text(rule.arabicName, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, modifier = Modifier.padding(end = 2.dp))
            }
        }
    }
}
