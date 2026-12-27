package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.domain.ArabicText
import com.example.ui.theme.EmeraldCard
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.EmeraldElevated
import com.example.ui.theme.GoldLight
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.TealHighlight

/** Standard rounded card with a thin golden outline used across the app. */
@Composable
fun NoorCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = EmeraldCard),
        shape = RoundedCornerShape(20.dp),
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = if (highlighted) 1.5.dp else 1.dp,
                color = if (highlighted) GoldPrimary.copy(alpha = 0.6f) else GoldPrimary.copy(alpha = 0.22f),
                shape = RoundedCornerShape(20.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), content = content)
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null, icon: ImageVector? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            if (icon != null) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(GoldPrimary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(10.dp))
            }
            Column {
                Text(title, style = MaterialTheme.typography.titleMedium, color = GoldPrimary, fontWeight = FontWeight.Bold)
                if (subtitle != null) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        trailing?.invoke()
    }
}

/** Small pill label. */
@Composable
fun Pill(text: String, modifier: Modifier = Modifier, emphasized: Boolean = false) {
    Surface(
        color = if (emphasized) TealHighlight.copy(alpha = 0.18f) else GoldPrimary.copy(alpha = 0.14f),
        shape = RoundedCornerShape(50),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (emphasized) TealHighlight else GoldPrimary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
        )
    }
}

/** Mini player shown above the bottom bar while a recitation is active. */
@Composable
fun MiniPlayerBar(
    visible: Boolean,
    title: String,
    subtitle: String,
    isPlaying: Boolean,
    awaitingRepeat: Boolean,
    onPlayPause: () -> Unit,
    onNextAfterRepeat: () -> Unit,
    onStop: () -> Unit,
    /** Read only while drawing: the clock moves many times a second. */
    progress: (() -> Float?)? = null,
    onPrevAyah: (() -> Unit)? = null,
    onNextAyah: (() -> Unit)? = null,
    onOpen: (() -> Unit)? = null
) {
    AnimatedVisibility(visible = visible) {
        Surface(
            color = EmeraldElevated,
            shape = RoundedCornerShape(18.dp),
            shadowElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 6.dp)
                .border(1.dp, GoldPrimary.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(GoldPrimary),
                    contentAlignment = Alignment.Center
                ) {
                    IconButton(onClick = if (awaitingRepeat) onNextAfterRepeat else onPlayPause) {
                        Icon(
                            imageVector = when {
                                awaitingRepeat -> Icons.Default.SkipNext
                                isPlaying -> Icons.Default.Pause
                                else -> Icons.Default.PlayArrow
                            },
                            contentDescription = if (isPlaying) "إيقاف مؤقت" else "تشغيل",
                            tint = EmeraldDeep
                        )
                    }
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f).then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)) {
                    Text(title, style = MaterialTheme.typography.titleSmall, color = GoldLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (awaitingRepeat) "دورك الآن: ردّد الآية ثم اضغط التالي" else subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (awaitingRepeat) TealHighlight else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (progress != null) {
                        androidx.compose.material3.LinearProgressIndicator(
                            progress = { (progress() ?: 0f).coerceIn(0f, 1f) },
                            color = GoldPrimary,
                            trackColor = GoldPrimary.copy(alpha = 0.15f),
                            modifier = Modifier.fillMaxWidth().padding(top = 4.dp).height(3.dp).clip(RoundedCornerShape(2.dp))
                        )
                    }
                }
                if (onPrevAyah != null) IconButton(onClick = onPrevAyah) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = "الآية السابقة", tint = GoldLight)
                }
                if (onNextAyah != null) IconButton(onClick = onNextAyah) {
                    Icon(Icons.Default.SkipNext, contentDescription = "الآية التالية", tint = GoldLight)
                }
                IconButton(onClick = onStop) {
                    Icon(Icons.Default.Close, contentDescription = "إيقاف التلاوة", tint = GoldLight)
                }
            }
        }
    }
}

/** Lightweight Markdown renderer for AI answers: **bold**, headings (#) and bullet lists. */
@Composable
fun MarkdownText(markdown: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier = Modifier) {
    val accent = GoldPrimary
    Column(modifier = modifier) {
        markdown.lines().forEach { rawLine ->
            val line = rawLine.trimEnd()
            when {
                line.isBlank() -> Spacer(modifier = Modifier.height(6.dp))
                line.trimStart().startsWith("#") -> Text(
                    text = inlineMarkdown(line.trimStart().trimStart('#').trim(), accent),
                    style = MaterialTheme.typography.titleSmall,
                    color = accent,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
                line.trimStart().startsWith("* ") || line.trimStart().startsWith("- ") || line.trimStart().startsWith("• ") -> Row {
                    Text("•  ", color = accent, style = MaterialTheme.typography.bodyMedium)
                    Text(
                        text = inlineMarkdown(line.trimStart().drop(2), accent),
                        style = MaterialTheme.typography.bodyMedium,
                        color = color
                    )
                }
                else -> Text(text = inlineMarkdown(line, accent), style = MaterialTheme.typography.bodyMedium, color = color)
            }
        }
    }
}

private fun inlineMarkdown(text: String, accent: androidx.compose.ui.graphics.Color): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        val start = text.indexOf("**", i)
        if (start < 0) {
            append(text.substring(i))
            break
        }
        val end = text.indexOf("**", start + 2)
        if (end < 0) {
            append(text.substring(i).replace("**", ""))
            break
        }
        append(text.substring(i, start))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = accent)) { append(text.substring(start + 2, end)) }
        i = end + 2
    }
}

fun arabicNumber(n: Int): String = ArabicText.toArabicDigits(n.toString())
