package com.example.ui.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.stories.Stories
import com.example.stories.StoriesStore
import com.example.stories.Story
import com.example.stories.StoryPart
import com.example.ui.daily.Choice
import com.example.ui.daily.DailyPage
import com.example.ui.daily.surahName
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import com.example.ui.theme.quranTextStyle
import com.example.ui.viewmodel.NoorMainViewModel

/** The stories of the Quran in its own words: pick one, read it scene by scene, or hear it whole. */
@Composable
fun StoriesScreen(viewModel: NoorMainViewModel, onOpen: (String) -> Unit) {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val store = remember { StoriesStore.get(context) }
    val done by store.done.collectAsState()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { viewModel.storyToOpen?.let { open = it }; viewModel.storyToOpen = null }
    val story = open?.let { Stories.byKey(it) }
    if (story != null) {
        BackHandler { open = null }
        StoryPage(viewModel, story, story.key in done, palette, { store.toggle(story.key) }, onOpen)
        return
    }
    DailyPage(palette) {
        Panel(palette, highlighted = true) {
            Text("📜 «نَحْنُ نَقُصُّ عَلَيْكَ أَحْسَنَ الْقَصَصِ»", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 22.sp)
            Text("كل قصة متجمعة من آياتها في كل المصحف بترتيب الأحداث، من غير أي كلام زيادة.", color = palette.text, modifier = Modifier.padding(top = 6.dp))
            Text("🎬 وكل قصة بقت فيلم: الآيات بصوت الشيخ فوق الأماكن اللي بتحكي عنها.", color = palette.text, modifier = Modifier.padding(top = 4.dp))
            Label("خلّصت ${ar(done.size)} من ${ar(Stories.all.size)}", palette, Modifier.padding(top = 4.dp))
        }
        listOf("الأنبياء" to true, "قصص تانية" to false).forEach { (title, prophets) ->
            Title(title, palette, Modifier.padding(top = 4.dp))
            Stories.all.filter { it.prophet == prophets }.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { s ->
                        Column(
                            Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(palette.card).clickable { open = s.key }.testTag("story_${s.key}")
                        ) {
                            StoryCard(s.key, Modifier.fillMaxWidth().height(96.dp))
                            Column(Modifier.padding(12.dp)) {
                            Text("${s.glyph} ${s.name}", color = palette.text, fontWeight = FontWeight.Bold)
                            Label((if (s.parts.size == 1) "مشهد واحد" else if (s.parts.size == 2) "مشهدين" else "${ar(s.parts.size)} ${if (s.parts.size <= 10) "مشاهد" else "مشهد"}") + " • ${ar(s.ayat)} آية" + if (s.key in done) " ✓" else "", palette)
                            }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun StoryPage(viewModel: NoorMainViewModel, story: Story, done: Boolean, palette: NoorPalette, onDone: () -> Unit, onOpen: (String) -> Unit) {
    val ready by viewModel.quranReady.collectAsState()
    val playing by viewModel.nowPlaying.collectAsState()
    LazyColumn(Modifier.fillMaxSize().background(palette.background), contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Panel(palette, highlighted = true) {
                Text("${story.glyph} ${story.name}", color = palette.accent, fontFamily = AmiriFontFamily, fontWeight = FontWeight.Bold, fontSize = 26.sp)
                Label("${ar(story.ayat)} آية من ${ar(story.parts.map { it.surah }.distinct().size)} سورة", palette, Modifier.padding(bottom = 8.dp))
                StoryCard(story.key, Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)).clickable { viewModel.watchStory(story.key) })
                BigAction("🎬 شاهد القصة", palette, Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("story_watch")) { viewModel.watchStory(story.key) }
                BigAction("▶ اسمع القصة كلها", palette, Modifier.fillMaxWidth().testTag("story_play"), filled = false) { viewModel.playParts(story.parts) }
            }
        }
        items(story.parts.size) { i ->
            val part = story.parts[i]
            Scene(viewModel, i, part, ready, playing?.takeIf { it.surah == part.surah }?.ayah, palette, onOpen, { viewModel.watchStory(story.key, i) }) { viewModel.playParts(story.parts.drop(i)) }
        }
        item { BigAction(if (done) "✓ قريتها" else "خلّصت القصة", palette, Modifier.fillMaxWidth().testTag("story_done"), filled = !done, onClick = onDone) }
    }
}

@Composable
private fun Scene(viewModel: NoorMainViewModel, index: Int, part: StoryPart, ready: Boolean, playingAyah: Int?, palette: NoorPalette, onOpen: (String) -> Unit, onWatch: () -> Unit, onPlay: () -> Unit) {
    val verses = remember(part, ready) { viewModel.surahVerses(part.surah).filter { it.ayah in part.from..part.to } }
    Panel(palette) {
        Title("${ar(index + 1)}. ${part.title}", palette)
        Label("سورة ${surahName(part.surah)} ${ar(part.from)}" + if (part.to > part.from) "–${ar(part.to)}" else "", palette)
        Text(
            buildAnnotatedString {
                verses.forEach { v ->
                    // The ayah being recited lights up.
                    withStyle(SpanStyle(color = if (v.ayah == playingAyah) palette.highlight else palette.text)) { append(v.text) }
                    withStyle(SpanStyle(color = palette.accent)) { append(" ﴿${ar(v.ayah)}﴾ ") }
                }
            },
            style = quranTextStyle(24f), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp)
        )
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Choice("🎬 شاهد", false, palette, onClick = onWatch)
            Choice("▶ اسمع", false, palette, onClick = onPlay)
            Choice("في المصحف", false, palette) { viewModel.openAyah(part.surah, part.from); onOpen("MUSHAF") }
            if (part.to - part.from < 20) Choice("احفظ فيديو", false, palette) { viewModel.makeVideo(part.surah, part.from, part.to, story = true) }
        }
    }
}

/** A still of the story's film, from assets/story/cards. */
@Composable
private fun StoryCard(key: String, modifier: Modifier) {
    val context = LocalContext.current
    val image by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, key) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            runCatching { context.assets.open("story/cards/$key.webp").use { android.graphics.BitmapFactory.decodeStream(it) }.asImageBitmap() }.getOrNull()
        }
    }
    androidx.compose.foundation.layout.Box(modifier.background(androidx.compose.ui.graphics.Color.Black)) {
        image?.let { androidx.compose.foundation.Image(it, contentDescription = null, contentScale = androidx.compose.ui.layout.ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
    }
}
