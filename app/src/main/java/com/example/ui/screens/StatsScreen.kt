package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.stats.Badge
import com.example.ui.components.NoorCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.arabicNumber
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.viewmodel.NoorMainViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsScreen(viewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val stats by viewModel.stats.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshStats() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(palette.elevated, palette.card)))
                    .border(1.dp, palette.accent.copy(alpha = 0.5f), RoundedCornerShape(24.dp))
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("أيام متتالية مع القرآن", style = MaterialTheme.typography.labelLarge, color = palette.textSecondary)
                        Text("🔥 ${arabicNumber(stats.streak)}", fontSize = 44.sp, fontWeight = FontWeight.Bold, color = palette.accent)
                        Text("أفضل سلسلة: ${arabicNumber(stats.bestStreak)} يوم", style = MaterialTheme.typography.bodySmall, color = palette.textSecondary)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        StatPill("صفحات اليوم", stats.today.pages, palette)
                        Spacer(modifier = Modifier.height(6.dp))
                        StatPill("أذكار اليوم", stats.today.dhikr, palette)
                    }
                }
            }
        }

        item {
            NoorCard {
                SectionHeader(title = "تقرير الأسبوع", icon = Icons.Default.DateRange)
                Row(horizontalArrangement = Arrangement.SpaceEvenly, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    WeekStat("صفحة", stats.weekPages, palette)
                    WeekStat("تسميع", stats.weekRecitations, palette)
                    WeekStat("ذكر", stats.weekDhikr, palette)
                }
            }
        }

        item {
            NoorCard {
                SectionHeader(title = "خريطة أيامك", subtitle = "آخر ١٢ أسبوعاً — كل مربع يوم")
                Spacer(modifier = Modifier.height(10.dp))
                val maxScore = (stats.last84Days.maxOfOrNull { it.score } ?: 1).coerceAtLeast(1)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                    stats.last84Days.chunked(7).forEach { week ->
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.weight(1f)) {
                            week.forEach { day ->
                                val intensity = if (!day.active) 0f else 0.25f + 0.75f * (day.score.toFloat() / maxScore)
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (intensity == 0f) palette.textSecondary.copy(alpha = 0.12f) else palette.highlight.copy(alpha = intensity))
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            NoorCard {
                SectionHeader(title = "رحلتك في المصحف", subtitle = "${arabicNumber(stats.pagesEverRead)} صفحة من ٦٠٤ • ${arabicNumber(stats.juzCompleted.size)} جزء مكتمل")
                LinearProgressIndicator(
                    progress = { stats.pagesEverRead / 604f },
                    color = palette.accent,
                    trackColor = palette.accent.copy(alpha = 0.15f),
                    strokeCap = StrokeCap.Round,
                    modifier = Modifier.fillMaxWidth().height(10.dp).padding(top = 6.dp)
                )
                Spacer(modifier = Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    (1..30).forEach { j ->
                        val done = j in stats.juzCompleted
                        Box(
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (done) palette.accent else palette.card)
                                .border(1.dp, palette.accent.copy(alpha = 0.4f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(arabicNumber(j), style = MaterialTheme.typography.labelSmall, color = if (done) palette.background else palette.textSecondary)
                        }
                    }
                }
            }
        }

        item { SectionHeader(title = "إنجازاتي", subtitle = "${arabicNumber(stats.badges.count { it.earned })} من ${arabicNumber(stats.badges.size)}", icon = Icons.Default.Star) }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), maxItemsInEachRow = 2) {
                stats.badges.forEach { BadgeCard(it, palette, Modifier.weight(1f)) }
            }
        }
        item { Spacer(modifier = Modifier.height(24.dp)) }
    }
}

@Composable
private fun StatPill(label: String, value: Int, palette: NoorPalette) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(palette.background.copy(alpha = 0.5f)).padding(horizontal = 14.dp, vertical = 6.dp)
    ) {
        Text(arabicNumber(value), style = MaterialTheme.typography.titleLarge, color = palette.text)
        Text(label, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
    }
}

@Composable
private fun WeekStat(label: String, value: Int, palette: NoorPalette) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(arabicNumber(value), fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 28.sp, color = palette.accent)
        Text(label, style = MaterialTheme.typography.labelMedium, color = palette.textSecondary)
    }
}

@Composable
private fun BadgeCard(badge: Badge, palette: NoorPalette, modifier: Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (badge.earned) palette.accent.copy(alpha = 0.16f) else palette.card)
            .border(1.dp, palette.accent.copy(alpha = if (badge.earned) 0.6f else 0.15f), RoundedCornerShape(16.dp))
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(badge.emoji, fontSize = 30.sp, modifier = Modifier.alpha(if (badge.earned) 1f else 0.35f))
        Text(badge.title, style = MaterialTheme.typography.titleSmall, color = if (badge.earned) palette.accent else palette.text, textAlign = TextAlign.Center)
        Text(badge.description, style = MaterialTheme.typography.labelSmall, color = palette.textSecondary, textAlign = TextAlign.Center)
        if (!badge.earned) {
            LinearProgressIndicator(
                progress = { badge.progress },
                color = palette.accent,
                trackColor = palette.accent.copy(alpha = 0.12f),
                modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
            )
        }
    }
}

