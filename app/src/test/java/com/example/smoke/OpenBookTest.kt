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
import androidx.compose.ui.semantics.getOrNull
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
    /** A coroutine that failed in an earlier test is reported by the next Compose test, without saying what it was. */
    @get:Rule(order = 0) val leaks = org.junit.rules.TestRule { base, _ ->
        object : org.junit.runners.model.Statement() {
            override fun evaluate() = try { base.evaluate() } catch (e: Throwable) {
                e.suppressed.firstOrNull()?.let { throw AssertionError("Failed in an earlier test: ${it.stackTraceToString().take(4000)}", e) }
                throw e
            }
        }
    }

    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    @Test
    fun theSheetFollowsTheFingerAndLands() {
        val leaf = 700f
        val height = 1000f
        listOf(true, false).forEach { two ->
            var before = Float.MAX_VALUE
            var held = Float.MAX_VALUE
            for (i in 0..200) {
                val s = PageCurl.shape(i / 200f, leaf, height, 0.9f, two)
                // The outer edge of the roll and the held edge of the sheet never go back.
                assertTrue("the roll goes back at $i", s.fold + s.radius <= before + 0.5f)
                before = s.fold + s.radius
                assertTrue("the sheet goes back at $i", 2 * s.fold + PI.toFloat() * s.radius <= held + 0.5f)
                held = 2 * s.fold + PI.toFloat() * s.radius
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

    /** What is on every window, for the message of a failure. */
    private fun onScreen(): String {
        val all = compose.onAllNodes(androidx.compose.ui.test.SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        return all.mapNotNull { n ->
            val tag = n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.TestTag)
            val text = n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString("") { it.text }?.take(40)
            if (tag == null && text == null) null else "${tag.orEmpty()}:${text.orEmpty()}@${n.boundsInRoot}"
        }.take(80).joinToString("\n")
    }

    @Test
    fun aPhoneHeldSidewaysOpensTwoFacingPages() {
        fun there(tag: String) = compose.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        // Robolectric does not run the player's service: say so to the app instead of handing it a null one.
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, com.example.playback.QuranPlaybackService::class.java))
        val prefs = NoorPreferences.get(app)
        // Page 50 begins with the first ayah of Al Imran: the app opens at the ayah, and the page follows it.
        prefs.update { it.copy(hasSeenOnboarding = true, lastSurah = 3, lastAyah = 1, lastPage = 50) }
        // The player is one for the whole process, and the mushaf follows a recitation that an earlier test began.
        val player = com.example.playback.QuranPlayer.get(app)
        val recited = player.nowPlaying.value
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().runOnMainSync { player.stop() }
        val trail = linkedSetOf<String>()
        fun note() = trail.add("${prefs.current.lastSurah}:${prefs.current.lastAyah} page ${prefs.current.lastPage}, reciting ${player.nowPlaying.value}")
        note()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitUntil(20_000) { note(); there("nav_mushaf") }
        compose.onNodeWithTag("nav_mushaf").performClick()
        try {
            compose.waitUntil(20_000) { note(); there("mushaf_open_book") && there("mushaf_page_49") && there("mushaf_page_50") }
        } catch (e: androidx.compose.ui.test.ComposeTimeoutException) {
            throw AssertionError("The book did not open. Before: $recited. Then: $trail. ${prefs.current}\nOn screen: ${onScreen()}", e)
        }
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
