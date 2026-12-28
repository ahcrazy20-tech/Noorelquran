package com.example.ui.daily

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.ArabicText
import com.example.i18n.Icon
import com.example.i18n.Language
import com.example.i18n.Meaning
import com.example.i18n.Meanings
import com.example.i18n.Text
import com.example.i18n.Tongue
import com.example.ui.deep.Label
import com.example.ui.deep.Title
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.launch

/** The language of the interface, and the language in which the meanings of the ayat are read. */
@Composable
fun LanguageScreen(viewModel: NoorMainViewModel) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }
    val found = remember(query) {
        val q = ArabicText.normalize(query)
        Meanings.all.filter { query.isBlank() || it.language.contains(query.trim(), true) || it.translator.contains(query.trim(), true) || (q.isNotBlank() && q in ArabicText.normalize(it.arabicName)) }
    }
    DailyPage(palette) {
        Title("لغة البرنامج", palette)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Language.entries.forEach { l ->
                Choice(l.ownName, Tongue.language == l, palette, Modifier.testTag("language_${l.code}")) { Tongue.set(context, l); viewModel.languageChanged() }
            }
        }
        if (!Tongue.arabic) {
            Label("ترجمة الواجهة معمولة بالذكاء الاصطناعي، ولسه محتاجة مراجعة.", palette)
            Label("المساعد الصوتي بيفهم عربي بس لحد دلوقتي.", palette)
        }
        Title("معاني القرآن بلغة تانية", palette, Modifier.padding(top = 10.dp))
        Label("الترجمة بتنزل مرة واحدة (حوالي ١ م.ب) وبعدها تشتغل من غير نت. وهي ترجمة لمعاني القرآن، مش القرآن نفسه.", palette)
        if (failed) Text("مقدرتش أنزّل الترجمة. اتأكد من النت وجرّب تاني.", color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("meaning_failed"))
        Pick("التفسير العربي", null, Meanings.chosen == null, false, Modifier.testTag("meaning_none")) { Meanings.clear(context); viewModel.meaningChanged() }
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            placeholder = { Text("دوّر على لغة") }, leadingIcon = { Icon(Icons.Default.Search, null, tint = palette.accent) },
            modifier = Modifier.fillMaxWidth().testTag("meaning_search")
        )
        found.forEach { m: Meaning ->
            Pick(m.language, m.translator, Meanings.chosen == m, Meanings.coming == m, Modifier.testTag("meaning_${m.id}")) {
                if (Meanings.coming == null) scope.launch { failed = !Meanings.choose(context.applicationContext, m); if (!failed) viewModel.meaningChanged() }
            }
        }
        Label("النص من موقع Quran.com", palette)
    }
}

@Composable
private fun Pick(title: String, sub: String?, on: Boolean, busy: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val palette = LocalNoorPalette.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(if (on) palette.accent.copy(alpha = 0.18f) else palette.card).clickable(onClick = onClick).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = palette.text, fontWeight = FontWeight.Bold)
            if (sub != null) Label(sub, palette)
        }
        if (busy) CircularProgressIndicator(Modifier.size(22.dp), color = palette.accent, strokeWidth = 2.dp) else if (on) Text("✓", color = palette.accent, fontWeight = FontWeight.Bold)
    }
}
