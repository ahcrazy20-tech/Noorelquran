package com.example.ui.legal

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.legal.Legal
import com.example.ui.components.NoorCard
import com.example.ui.components.SectionHeader
import com.example.ui.theme.LocalNoorPalette

/** What happens to the user's data, where the texts and recitations come from, and the licences. */
@Composable
fun PrivacyScreen() {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LazyColumn(
        modifier = Modifier.fillMaxSize().background(palette.background).testTag("privacy_page"),
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            NoorCard {
                SectionHeader(title = "سياسة الخصوصية")
                Legal.privacy.forEach { (title, text) -> Part(title, text) }
            }
        }
        item {
            NoorCard {
                SectionHeader(title = "المصادر", subtitle = "جزى الله أصحابها خيرًا")
                Legal.sources.forEach { Part(it.title, it.credit) }
            }
        }
        item {
            NoorCard {
                SectionHeader(title = "الرخص", subtitle = "دوس على أي رخصة عشان تقراها")
                Legal.licences.forEach { (title, file) ->
                    Text(
                        title, color = palette.accent, style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.fillMaxWidth().clickable { open = if (open == file) null else file }.padding(vertical = 12.dp).testTag("licence_$file")
                    )
                    if (open == file) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Text(remember(file) { Legal.licence(context, file) }, color = palette.textSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun Part(title: String, text: String) {
    val palette = LocalNoorPalette.current
    Column(Modifier.fillMaxWidth().padding(top = 10.dp)) {
        Text(title, color = palette.text, style = MaterialTheme.typography.titleSmall)
        Text(text, color = palette.textSecondary, style = MaterialTheme.typography.bodyMedium)
    }
}
