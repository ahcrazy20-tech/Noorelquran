package com.example.ui.studio

import android.content.Intent
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import com.example.studio.Scene
import com.example.studio.SceneRenderer
import com.example.studio.StudioState
import com.example.studio.StudioViewModel
import com.example.studio.VideoFormat
import com.example.stories.StoryFilm
import com.example.ui.daily.Choice
import com.example.ui.daily.Choices
import com.example.ui.daily.DailyPage
import com.example.ui.daily.SwitchRow
import com.example.ui.deep.AyahPicker
import com.example.ui.deep.BigAction
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.StepButton
import com.example.ui.deep.Title
import com.example.ui.deep.ar
import com.example.ui.screens.clockText
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Makes a shareable video of a few ayat. */
@Composable
fun StudioScreen(studio: StudioViewModel) {
    val palette = LocalNoorPalette.current
    val spec by studio.spec.collectAsState()
    val timeline by studio.timeline.collectAsState()
    val problem by studio.problem.collectAsState()
    val state by studio.state.collectAsState()
    LaunchedEffect(Unit) { if (timeline == null) studio.load() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> uri?.let(studio::usePhoto) }
    val view = LocalView.current
    val working = state is StudioState.Working
    DisposableEffect(working) { view.keepScreenOn = working; onDispose { view.keepScreenOn = false } }

    DailyPage(palette) {
        val done = state as? StudioState.Done
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            val shape = RoundedCornerShape(22.dp)
            val frame = Modifier
                .then(if (spec.format == VideoFormat.WIDE) Modifier.fillMaxWidth() else Modifier.height(if (spec.format == VideoFormat.TALL) 430.dp else 330.dp))
                .aspectRatio(spec.format.width / spec.format.height.toFloat())
                .clip(shape).border(1.dp, palette.accent.copy(alpha = 0.4f), shape).testTag("studio_preview")
            if (done != null) Player(done.file, frame)
            else if (spec.scene == Scene.STORY) StoryView(spec.surah, timeline, studio.caption(spec), spec.highlight, frame) { t ->
                timeline?.let { it.startMs + t % it.lengthMs.coerceAtLeast(1) } ?: 0L
            }
            else SceneView(spec.scene, spec.photo, timeline, studio.caption(spec), spec.highlight, frame) { t ->
                timeline?.let { it.startMs + t % it.lengthMs.coerceAtLeast(1) } ?: 0L
            }
        }

        when (val s = state) {
            is StudioState.Working -> Panel(palette, highlighted = true) {
                Title("${s.stage}… ${ar((s.progress * 100).toInt())}٪", palette)
                LinearProgressIndicator(progress = { s.progress }, color = palette.accent, trackColor = palette.accent.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp))
                Label("سيب البرنامج مفتوح لحد ما يخلص.", palette)
                BigAction("إلغاء", palette, Modifier.fillMaxWidth().padding(top = 8.dp), filled = false) { studio.cancel() }
            }
            is StudioState.Done -> Panel(palette, highlighted = true) {
                Title("الفيديو جاهز 🎉", palette)
                Label(
                    if (s.inGallery) "اتحفظ في المعرض في مجلد NoorAlMurattil. مدته ${ar(s.seconds)} ثانية، ومن غير علامة مائية." else "مدته ${ar(s.seconds)} ثانية. ابعته دلوقتي عشان تحتفظ بيه.",
                    palette, Modifier.padding(vertical = 4.dp)
                )
                val context = LocalContext.current
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                    BigAction("مشاركة", palette, Modifier.weight(1f).testTag("studio_share")) { shareVideo(context, s.file) }
                    BigAction("فيديو تاني", palette, Modifier.weight(1f), filled = false) { studio.dismiss() }
                }
            }
            else -> {
                val length = timeline?.lengthMs ?: 0L
                val tooLong = length > StudioViewModel.MAX_MS
                (state as? StudioState.Failed)?.let { Text(it.message, color = palette.error, style = MaterialTheme.typography.bodyMedium) }
                problem?.let { Text(it, color = palette.error, style = MaterialTheme.typography.bodyMedium) }
                if (tooLong) Text("المقطع ${clockText(length)}، والحد الأقصى ٥ دقايق. قلّل عدد الآيات.", color = palette.error, style = MaterialTheme.typography.bodyMedium)
                BigAction(if (length > 0) "اعمل الفيديو • ${clockText(length)}" else "اعمل الفيديو", palette, Modifier.fillMaxWidth().testTag("studio_export")) {
                    if (timeline != null && !tooLong) studio.export()
                }
            }
        }

        if (!working) {
            Panel(palette) {
                Title("الآيات", palette, Modifier.padding(bottom = 6.dp))
                AyahPicker(spec.surah, spec.from, palette) { s, a -> studio.update { it.copy(surah = s, from = a, to = if (s != it.surah) a + 2 else a + (it.to - it.from)) } }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    Text("لحد آية", color = palette.text, modifier = Modifier.weight(1f))
                    StepButton("−", palette) { studio.update { it.copy(to = it.to - 1) } }
                    Text(ar(spec.to), color = palette.text, fontWeight = FontWeight.Bold)
                    StepButton("+", palette) { studio.update { it.copy(to = it.to + 1) } }
                }
            }
            Panel(palette) {
                Title("الخلفية", palette)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val told = StoryFilm.covers(spec.surah, spec.from, spec.to)
                    Scene.entries.filter { it != Scene.STORY || told }.sortedBy { it != Scene.STORY }.forEach { scene ->
                        SceneTile(scene, spec.scene == scene, palette) {
                            if (scene == Scene.PHOTO) pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                            else studio.update { it.copy(scene = scene) }
                        }
                    }
                }
            }
            Panel(palette) {
                Title("القارئ", palette)
                var picking by remember { mutableStateOf(false) }
                val chosen = remember(spec.reciterId) { com.example.data.local.Reciters.byId(spec.reciterId) }
                Choice("${chosen?.nameArabic.orEmpty()}  ▾", false, palette, Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag("studio_reciter")) { picking = true }
                if (picking) com.example.ui.components.ReciterPicker(spec.reciterId, onDismiss = { picking = false }) { r -> picking = false; studio.update { it.copy(reciterId = r.id) } }
                Title("الشكل", palette)
                Choices(VideoFormat.entries.map { it to "${it.arabicName} (${it.use})" }, { it == spec.format }, palette) { f -> studio.update { it.copy(format = f) } }
                SwitchRow("نوّر الكلمات مع الصوت", if (chosen?.timesWords == false) "القارئ ده متوقّت آية بآية، فالكلمات مش هتنوّر واحدة واحدة." else null, spec.highlight, palette) { on -> studio.update { it.copy(highlight = on) } }
                SwitchRow("اكتب اسم القارئ", null, spec.showReciter, palette) { on -> studio.update { it.copy(showReciter = on) } }
            }
        }
    }
}

@Composable
private fun SceneTile(scene: Scene, selected: Boolean, palette: NoorPalette, onClick: () -> Unit) {
    val image by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, scene) {
        if (scene != Scene.PHOTO && scene != Scene.STORY) value = withContext(Dispatchers.Default) { SceneRenderer(scene, 180, 300).thumbnail(3_000).asImageBitmap() }
    }
    val shape = RoundedCornerShape(14.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(84.dp).clickable(onClick = onClick).testTag("scene_${scene.name}")) {
        Box(
            Modifier.fillMaxWidth().height(130.dp).clip(shape).background(palette.surface)
                .border(if (selected) 3.dp else 1.dp, if (selected) palette.accent else palette.accent.copy(alpha = 0.25f), shape),
            contentAlignment = Alignment.Center
        ) {
            image?.let { androidx.compose.foundation.Image(it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize()) }
                ?: Text(scene.glyph, style = MaterialTheme.typography.headlineMedium)
        }
        Text(scene.arabicName, color = if (selected) palette.accent else palette.text, style = MaterialTheme.typography.labelMedium, maxLines = 1, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun Player(file: File, modifier: Modifier) {
    AndroidView(
        factory = { ctx -> VideoView(ctx).apply { setOnPreparedListener { it.isLooping = true; start() } } },
        update = { v -> if (v.tag != file.path) { v.tag = file.path; v.setVideoPath(file.path) } },
        onRelease = { it.stopPlayback() },
        modifier = modifier
    )
}

private fun shareVideo(context: android.content.Context, file: File) {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "video/mp4"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, "مشاركة الفيديو").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
