package com.example.ui.daily

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.daily.HomeCard
import com.example.daily.HomeLayout
import com.example.daily.HomeLayoutStore
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette

/** Which cards the Today page shows, in what order, and the shortcuts on it. */
@Composable
fun HomeLayoutScreen() {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { HomeLayoutStore.get(context) }
    val layout by store.layout.collectAsState()
    DailyPage(palette) {
        Panel(palette) {
            Title("كروت صفحة اليوم", palette)
            Label("رتّبها بالأسهم، واقفل اللي مش محتاجه.", palette)
            layout.order.forEachIndexed { i, card ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(card.title, color = if (card in layout.hidden) palette.textSecondary else palette.text, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Arrow("▲", "ارفع ${card.title}", i > 0, palette, "home_up_${card.name}") { store.update { it.move(card, -1) } }
                    Arrow("▼", "نزّل ${card.title}", i < layout.order.lastIndex, palette, "home_down_${card.name}") { store.update { it.move(card, 1) } }
                    Switch(
                        checked = card !in layout.hidden, onCheckedChange = { store.update { it.toggle(card) } },
                        colors = SwitchDefaults.colors(checkedThumbColor = palette.background, checkedTrackColor = palette.accent),
                        modifier = Modifier.testTag("home_show_${card.name}").semantics { contentDescription = "إظهار ${card.title}" }
                    )
                }
            }
        }
        Panel(palette) {
            Title("الاختصارات", palette)
            Label("اختار لحد ${ar(HomeLayout.MAX_SHORTCUTS)}. لو زوّدت واحد، الأقدم يطلع.", palette)
            Choices(Hub.items.map { it.key to "${it.glyph} ${it.title}" }, { it in layout.shortcuts }, palette) { k -> store.update { it.pickShortcut(k) } }
        }
        BigAction("رجّع الترتيب الأصلي", palette, Modifier.fillMaxWidth().testTag("home_reset"), filled = false) { store.update { HomeLayout() } }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Arrow(glyph: String, label: String, enabled: Boolean, palette: NoorPalette, tag: String, onClick: () -> Unit) {
    Box(Modifier.size(44.dp).clickable(enabled = enabled, onClick = onClick).testTag(tag).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Text(glyph, color = palette.accent.copy(alpha = if (enabled) 1f else 0.25f), fontSize = 18.sp)
    }
}
