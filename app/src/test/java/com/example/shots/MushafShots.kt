package com.example.shots

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.data.quran.QuranTextStore
import com.example.mushaf.Quran
import com.example.ui.screens.MushafIds
import com.example.ui.screens.MushafPageFrame
import com.example.ui.screens.mushafColorsFor
import com.example.ui.theme.AmoledNightPalette
import com.example.ui.theme.EmeraldNightPalette
import com.example.ui.theme.ParchmentDayPalette
import com.example.ui.theme.SepiaReadingPalette
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Renders mushaf pages with real Skia to build/mushaf-shots (visual check, not part of the smoke run). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], application = Application::class, qualifiers = "w411dp-h860dp-420dpi")
class MushafShots {

    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private data class Shot(val name: String, val page: Int, val palette: Int, val tajweed: Boolean = false, val hidden: Boolean = false, val playing: Pair<Int, Int>? = null)

    @Test
    fun render() {
        val context = ApplicationProvider.getApplicationContext<Application>()
        val store = QuranTextStore.get(context)
        runBlocking { store.ensureLoaded() }
        val all = Quran.ayahs(context)
        val palettes = listOf(ParchmentDayPalette, EmeraldNightPalette, SepiaReadingPalette, AmoledNightPalette)
        val quarters = store.quarterStarts().map { it.globalNumber }.toSet()
        val shots = listOf(
            Shot("p001_day", 1, 0),
            Shot("p003_day_playing", 3, 0, playing = 2 to 7),
            Shot("p050_emerald", 50, 1),
            Shot("p077_sepia_tajweed", 77, 2, tajweed = true),
            Shot("p255_amoled_tajweed", 42, 3, tajweed = true),
            Shot("p604_day_hifz", 604, 0, hidden = true)
        )
        val shown = mutableStateOf(shots.first())
        val textShot = mutableStateOf(false)
        rule.setContent {
            if (textShot.value) {
                androidx.compose.foundation.layout.Column(Modifier.size(411.dp, 760.dp).background(ParchmentDayPalette.mushafPage)) {
                    com.example.mushaf.QuranText(
                        ayahs = all.filter { it.surah == 2 && it.number in 255..256 },
                        fontSize = androidx.compose.ui.unit.TextUnit(24f, androidx.compose.ui.unit.TextUnitType.Sp),
                        tajweed = true,
                        colors = mushafColorsFor(ParchmentDayPalette)
                    )
                }
                return@setContent
            }
            val s = shown.value
            val palette = palettes[s.palette]
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Box(Modifier.size(411.dp, 760.dp).background(palette.background)) {
                    val ayahs = all.filter { it.page == s.page }
                    MushafPageFrame(
                        pageNumber = s.page,
                        ayahs = ayahs,
                        verses = store.page(s.page),
                        quarterStarts = quarters,
                        palette = palette,
                        colors = mushafColorsFor(palette),
                        tajweed = s.tajweed,
                        naturalMadd = false,
                        playingIds = s.playing?.let { setOf(MushafIds.of(it.first, it.second)) } ?: emptySet(),
                        bookmarkedIds = setOf(MushafIds.of(2, 5)),
                        selectedIds = emptySet(),
                        hiddenIds = if (s.hidden) ayahs.drop(2).map { it.id }.toSet() else emptySet(),
                        hintFirstWord = true,
                        immersive = false,
                        onAyahTap = {},
                        onAyahLongPress = {},
                        onTajweedTap = null,
                        onToggleChrome = {}
                    )
                }
            }
        }
        val outDir = File("build/mushaf-shots").apply { mkdirs() }
        shots.forEach { s ->
            rule.runOnUiThread { shown.value = s }
            rule.waitForIdle()
            val view = rule.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            rule.runOnUiThread { view.draw(Canvas(bitmap)) }
            File(outDir, "${s.name}.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        rule.runOnUiThread { textShot.value = true }
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { view.draw(Canvas(bitmap)) }
        File(outDir, "quran_text.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
