package com.example.smoke

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import com.example.data.prefs.NoorPreferences
import com.example.ui.screens.PageCurl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/** The rolling sheets and the two facing pages of a phone held sideways. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w832dp-h384dp-land")
class OpenBookTest {
    @get:Rule val compose = createEmptyComposeRule()

    @Test
    fun theSheetFollowsTheFingerAndLands() {
        val leaf = 700f
        val height = 1000f
        listOf(true, false).forEach { two ->
            var before = Float.MAX_VALUE
            for (i in 0..200) {
                val s = PageCurl.shape(i / 200f, leaf, height, 0.9f, two)
                assertTrue("the fold goes back at $i", s.fold <= before + 0.5f)
                before = s.fold
                // The binding stays in place: the fold never crosses it at the far corner.
                assertTrue("torn at $i", s.fold <= 0f || abs(sin(s.tilt)) * height * 0.9f <= s.fold)
            }
            val rest = PageCurl.shape(0f, leaf, height, 0.9f, two)
            assertEquals(leaf, rest.fold, 0.01f); assertEquals(0f, rest.radius, 0.001f)
            val over = PageCurl.shape(1f, leaf, height, 0.9f, two)
            assertEquals(0f, over.fold, 0.01f); assertEquals(0f, over.radius, 0.001f); assertEquals(0f, over.tilt, 0.001f)
        }
        // Over two pages the held edge is exactly as far as the finger went.
        val half = PageCurl.shape(0.5f, leaf, height, 0.5f, true)
        assertEquals(0f, 2 * half.fold + PI.toFloat() * half.radius - leaf, 0.5f)
        // The corner that is held leads.
        assertTrue(PageCurl.shape(0.4f, leaf, height, 0.9f, true).tilt > 0f)
        assertTrue(PageCurl.shape(0.4f, leaf, height, 0.1f, true).tilt < 0f)
    }

    @Test
    fun aPhoneHeldSidewaysOpensTwoFacingPages() {
        fun there(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        // Robolectric does not run the player's service: say so to the app instead of handing it a null one.
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, com.example.playback.QuranPlaybackService::class.java))
        val prefs = NoorPreferences.get(app)
        prefs.update { it.copy(hasSeenOnboarding = true, lastPage = 50) }
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(20_000) { there("nav_mushaf") }
        compose.onNodeWithTag("nav_mushaf").performClick()
        compose.waitUntil(20_000) { there("mushaf_open_book") && there("mushaf_page_49") && there("mushaf_page_50") }
        // The whole screen belongs to the book.
        assertTrue(!there("nav_mushaf"))
        // The right-hand page is the odd one.
        val right = compose.onNodeWithTag("mushaf_page_49", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val left = compose.onNodeWithTag("mushaf_page_50", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("$right $left", right.left >= left.right - 1f)
        compose.onNodeWithTag("mushaf_open_book").performTouchInput { swipeRight() }
        compose.waitUntil(10_000) { prefs.current.lastPage == 51 }
        scenario.close()
    }
}
