package com.example.smoke

import android.content.Context
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import com.example.data.prefs.NoorPreferences
import com.example.i18n.Language
import com.example.i18n.Tongue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ATmpTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun visit(english: Boolean, first: List<String>, pages: List<String>, wait: Boolean = false) {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, com.example.playback.QuranPlaybackService::class.java))
        NoorPreferences.get(context).update { it.copy(hasSeenOnboarding = true) }
        if (english) Tongue.set(context, Language.ENGLISH)
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
        first.forEach { compose.onNodeWithTag(it).performClick(); compose.waitForIdle() }
        for (key in pages) {
            compose.onNodeWithTag("open_more").performClick(); compose.waitForIdle()
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("snackbar").fetchSemanticsNodes().isEmpty() }
            compose.onNodeWithTag("menu_$key").performScrollTo().performClick(); compose.waitForIdle()
            if (wait && key == "myfilm") { runCatching { compose.waitUntil(40_000) { compose.onAllNodesWithTag("journey_export").fetchSemanticsNodes().isNotEmpty() } }; println("TMP film ready=${compose.onAllNodesWithTag("journey_export").fetchSemanticsNodes().size}"); compose.waitForIdle() }
            println("TMP $key preview=${compose.onAllNodesWithTag("journey_preview").fetchSemanticsNodes().size} empty=${compose.onAllNodesWithTag("journey_empty").fetchSemanticsNodes().size}")
        }
        compose.onNodeWithTag("nav_today").performClick(); compose.waitForIdle()
        scenario.close()
        Tongue.set(context, Language.ARABIC)
    }

    private val tour = listOf("language", "salah", "qiyam", "appointments", "hifzplan", "reciters", "sky", "routines", "stories", "hajj", "umrah", "teacher", "hisn", "kids", "home", "ramadan", "zakat")
    private val tabs = listOf("nav_mushaf", "nav_tarteel_khatmah", "nav_ai_companion", "nav_prayer_adhkar", "nav_today")
    @Test fun loadedLast() = visit(false, listOf("nav_mushaf"), listOf("myfilm"), true)
    @Test fun loadedThenZakat() = visit(false, listOf("nav_mushaf"), listOf("myfilm", "zakat"), true)
    @Test fun tourThenFilm() = visit(true, tabs, tour + "myfilm")
    @Test fun tourThenStudio() = visit(true, tabs, tour + "studio")
    @Test fun tourOnly() = visit(true, tabs, tour)
    @Test fun zakatThenFilm() = visit(true, tabs, listOf("ramadan", "zakat", "myfilm"))
}
