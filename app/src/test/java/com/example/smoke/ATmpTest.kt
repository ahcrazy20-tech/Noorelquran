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

    private fun visit(english: Boolean, first: List<String>, pages: List<String>) {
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
            println("TMP $key preview=${compose.onAllNodesWithTag("journey_preview").fetchSemanticsNodes().size} empty=${compose.onAllNodesWithTag("journey_empty").fetchSemanticsNodes().size}")
        }
        compose.onNodeWithTag("nav_today").performClick(); compose.waitForIdle()
        scenario.close()
        Tongue.set(context, Language.ARABIC)
    }

    @Test fun studioLast() = visit(false, listOf("nav_mushaf"), listOf("studio"))
    @Test fun filmLast() = visit(false, listOf("nav_mushaf"), listOf("myfilm"))
    @Test fun filmThenZakat() = visit(false, listOf("nav_mushaf"), listOf("myfilm", "zakat"))
    @Test fun filmLastEnglish() = visit(true, listOf("nav_mushaf"), listOf("myfilm"))
    @Test fun filmEmpty() = visit(false, emptyList(), listOf("myfilm"))
    @Test fun zakatOnly() = visit(false, listOf("nav_mushaf"), listOf("zakat"))
}
