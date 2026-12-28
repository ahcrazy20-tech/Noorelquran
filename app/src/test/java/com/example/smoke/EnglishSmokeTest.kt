package com.example.smoke

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import com.example.data.prefs.NoorPreferences
import com.example.i18n.Language
import com.example.i18n.Meanings
import com.example.i18n.Tongue
import com.example.ui.daily.Hub
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Walks through the app in English and lists the sentences that are still Arabic. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EnglishSmokeTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @After fun back() = Tongue.set(context, Language.ARABIC)

    @Test
    fun thePagesSpeakEnglish() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, com.example.playback.QuranPlaybackService::class.java))
        NoorPreferences.get(context).update { it.copy(hasSeenOnboarding = true) }
        Tongue.set(context, Language.ENGLISH)
        Tongue.dictionary!!.unknown.clear()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
        if (compose.onAllNodesWithTag("enter_app_from_dua_button").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("enter_app_from_dua_button").performScrollTo().performClick()
            compose.waitForIdle()
        }
        listOf("nav_mushaf", "nav_tarteel_khatmah", "nav_ai_companion", "nav_prayer_adhkar", "nav_today").forEach { compose.onNodeWithTag(it).performClick(); compose.waitForIdle() }
        compose.onNodeWithTag("open_settings").performClick(); compose.waitForIdle()
        compose.onNodeWithTag("nav_back").performClick(); compose.waitForIdle()
        for (key in listOf("language", "salah", "qiyam", "appointments", "hifzplan", "reciters", "sky", "routines", "stories", "hajj", "umrah", "teacher", "hisn", "kids", "home", "ramadan", "zakat", "myfilm", "phonecheck")) {
            compose.onNodeWithTag("open_more").performClick(); compose.waitForIdle()
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("snackbar").fetchSemanticsNodes().isEmpty() }
            assertTrue(key, Hub.items.any { it.key == key })
            // The features page may still be on its way in after the last page's work: a person waits for it too.
            compose.waitUntil(20_000) { compose.onAllNodesWithTag("menu_$key").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("menu_$key").performScrollTo().performClick(); compose.waitForIdle()
        }
        compose.onNodeWithTag("nav_today").performClick(); compose.waitForIdle()
        compose.onNodeWithText("Today").assertIsDisplayed()
        scenario.close()
        // Names in their own writing, the heading of a surah and the letter that shows a colour stay as they are.
        val own = Meanings.all.flatMap { listOf(it.language, it.translator) } + Language.entries.map { it.ownName } + "ب"
        val left = Tongue.dictionary!!.unknown.filter { it !in own && !it.startsWith("سُورَةُ") }
        assertTrue("Still Arabic (${left.size}):\n" + left.joinToString("\n"), left.isEmpty())
    }
}
