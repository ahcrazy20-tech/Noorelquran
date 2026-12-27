package com.example.ui.library

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.stories.Stories
import com.example.stories.StoriesStore
import com.example.stories.StoryFilm
import com.example.studio.Caption
import com.example.ui.daily.surahName
import com.example.ui.deep.ar
import com.example.ui.mosque.GOLD
import com.example.ui.studio.FilmView
import com.example.ui.studio.RoundButton
import com.example.ui.studio.rememberRecited
import com.example.ui.theme.AmiriFontFamily
import com.example.ui.viewmodel.NoorMainViewModel
import kotlinx.coroutines.delay

/** Watching a story: its ayat in the reciter's voice, over the places they speak of. */
@Composable
fun StoryCinema(viewModel: NoorMainViewModel, key: String, from: Int, onClose: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val story = remember(key) { Stories.byKey(key) } ?: return onClose()
    val store = remember { StoriesStore.get(context) }
    val nowPlaying by viewModel.nowPlaying.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val reciter by viewModel.selectedReciter.collectAsState()
    var part by remember { mutableIntStateOf(from.coerceIn(story.parts.indices)) }
    /** The recitation of this story has been heard; when it then falls silent, the story is over. */
    var begun by remember { mutableStateOf(false) }
    var over by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    var touches by remember { mutableIntStateOf(0) }

    fun play(i: Int) { part = i; begun = false; over = false; viewModel.playParts(story.parts.drop(i)) }
    fun close() { viewModel.stopAudioPlayback(); onClose() }
    BackHandler(onBack = ::close)
    LaunchedEffect(Unit) { play(part) }
    LaunchedEffect(controls, touches, isPlaying) { if (controls && isPlaying) { delay(4_000); controls = false } }
    LaunchedEffect(nowPlaying) {
        val now = nowPlaying
        if (now == null) { if (begun) { over = true; store.finish(story.key) }; return@LaunchedEffect }
        fun here(i: Int) = story.parts[i].let { it.surah == now.surah && now.ayah in it.from..it.to }
        val i = (part until story.parts.size).firstOrNull(::here) ?: story.parts.indices.firstOrNull(::here) ?: return@LaunchedEffect
        part = i; begun = true
    }

    DisposableEffect(Unit) {
        view.keepScreenOn = true
        val bars = (context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { view.keepScreenOn = false; bars?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    val recited = rememberRecited(viewModel)
    val scene = story.parts[part]
    val timeline = recited.timeline?.takeIf { begun && it.surah == scene.surah }

    Box(
        Modifier.fillMaxSize().background(Color.Black).testTag("story_cinema")
            .clickable(remember { MutableInteractionSource() }, indication = null) { controls = !controls }
    ) {
        FilmView(
            timeline.takeIf { !over }, Caption(if (over) "" else scene.title, if (controls || over) "" else "سورة ${surahName(scene.surah)} • ${reciter.nameArabic}"), recited.byWord, Modifier.fillMaxSize(),
            lookAt = { ms ->
                if (timeline == null) StoryFilm.at(scene.surah, if (begun) recited.shown.ayah else scene.from)
                else timeline.wordAt(ms).let { (ayah, word) -> StoryFilm.at(scene.surah, ayah.coerceIn(scene.from, scene.to), word) }
            }
        ) { recited.place() }

        AnimatedVisibility(controls && !over, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize()) {
                RoundButton(Icons.Default.Close, "إغلاق", 46.dp, Modifier.statusBarsPadding().padding(18.dp).align(Alignment.TopStart).testTag("story_cinema_close"), ::close)
                Column(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.72f))))
                        .navigationBarsPadding().padding(top = 30.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Text("${story.name} • ${ar(part + 1)} من ${ar(story.parts.size)}", color = Color.White, style = MaterialTheme.typography.titleMedium)
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        RoundButton(Icons.Default.SkipPrevious, "الآية السابقة", 54.dp) { touches++; viewModel.skipAyah(-1) }
                        RoundButton(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, if (isPlaying) "إيقاف مؤقت" else "تشغيل", 70.dp, Modifier.testTag("story_cinema_play")) {
                            touches++
                            if (nowPlaying == null) play(part) else viewModel.togglePause()
                        }
                        RoundButton(Icons.Default.SkipNext, "الآية التالية", 54.dp) { touches++; viewModel.skipAyah(1) }
                    }
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        story.parts.forEachIndexed { i, p -> Pill("${ar(i + 1)}. ${p.title}", i == part, Modifier.testTag("story_part_$i")) { touches++; play(i) } }
                    }
                    if (scene.to - scene.from < 20) Pill("🎬 احفظ المشهد ده فيديو", false, Modifier.testTag("story_save")) { close(); viewModel.makeVideo(scene.surah, scene.from, scene.to, story = true) }
                    Text("مشاهد للأماكن والطبيعة من الخيال، للتأمل بس. مفيش تصوير لأي نبي.", color = Color.White.copy(alpha = 0.7f), style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
                }
            }
        }

        AnimatedVisibility(over, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f)).padding(28.dp).testTag("story_over"),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically)
            ) {
                Text("«لَقَدْ كَانَ فِي قَصَصِهِمْ عِبْرَةٌ لِّأُولِي الْأَلْبَابِ»", color = GOLD, fontFamily = AmiriFontFamily, fontSize = 26.sp, lineHeight = 44.sp, textAlign = TextAlign.Center)
                Text("خلصت قصة ${story.name}", color = Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.height(34.dp))
                Stories.all.getOrNull(Stories.all.indexOf(story) + 1)?.let { next -> Pill("القصة اللي بعدها: ${next.name}", true, Modifier.testTag("story_next")) { viewModel.watchStory(next.key) } }
                Pill("من الأول", false) { play(0) }
                Pill("إغلاق", false) { close() }
            }
        }
    }
}

@Composable
private fun Pill(text: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, color = if (on) Color(0xFF1B1406) else Color.White, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal, style = MaterialTheme.typography.labelLarge,
        modifier = modifier.clip(RoundedCornerShape(50)).background(if (on) GOLD else Color.White.copy(alpha = 0.17f)).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp)
    )
}
