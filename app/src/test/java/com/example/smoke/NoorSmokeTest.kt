package com.example.smoke

import android.content.Context
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.MainActivity
import com.example.data.prefs.NoorPreferences
import com.example.data.quran.QuranTextStore
import com.example.domain.CalculationMethod
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.TimeZone

/** Fast checks that the bundled data loads and the app opens every screen without crashing. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoorSmokeTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun bundledQuranHasEveryAyahAndPage() = runBlocking {
        val store = QuranTextStore.get(context)
        store.ensureLoaded()
        assertEquals(7, store.surah(1).size)
        assertEquals(286, store.surah(2).size)
        assertEquals(6, store.surah(114).size)
        assertTrue(store.page(604).isNotEmpty())
        assertTrue(store.search("الحي القيوم").any { it.surah == 2 && it.ayah == 255 })
    }

    @Test
    fun cairoPrayerTimesAreSensible() {
        val tz = TimeZone.getTimeZone("Africa/Cairo")
        val times = PrayerTimesCalculator.calculateFor(30.0444, 31.2357, 1_797_465_600_000L, tz, CalculationMethod.EGYPT, com.example.domain.AsrSchool.STANDARD)
        val fajr = times.minutes.getValue(Prayer.FAJR)
        val maghrib = times.minutes.getValue(Prayer.MAGHRIB)
        assertTrue(fajr in 4 * 60..6 * 60)
        assertTrue(maghrib in 16 * 60..20 * 60)
    }

    /** A message at the bottom of the screen covers the tiles under it: wait until it goes, like a person would. */
    private fun openFromHub(key: String) {
        compose.onNodeWithTag("open_more").performClick()
        compose.waitForIdle()
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("snackbar").fetchSemanticsNodes().isEmpty() }
        // The features page may still be on its way in after the last page's work: a person waits for it too.
        compose.waitUntil(20_000) { compose.onAllNodesWithTag("menu_$key").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("menu_$key").performScrollTo().performClick()
        compose.waitForIdle()
    }

    @Test
    fun everyScreenOpens() {
        // Robolectric does not run the player's service: say so to the app instead of handing it a null one.
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, com.example.playback.QuranPlaybackService::class.java))
        // First launch shows the dedication intro; entering must open the main app.
        // Another test in this process may have been past it already.
        NoorPreferences.get(context).update { it.copy(hasSeenOnboarding = false) }
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
        compose.onNodeWithTag("enter_app_from_dua_button").performScrollTo().performClick()
        compose.waitForIdle()
        assertTrue(NoorPreferences.get(context).current.hasSeenOnboarding)
        listOf("nav_mushaf", "nav_tarteel_khatmah", "nav_ai_companion", "nav_prayer_adhkar", "nav_today").forEach { tag ->
            compose.onNodeWithTag(tag).performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithTag("open_settings").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("nav_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("open_stats").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("open_stats").performClick()
        compose.waitForIdle()
        // v8.0: the mosque says so when there is no OpenGL ES 3, as here, and closes again.
        compose.onNodeWithTag("today_mosque").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("mosque_unavailable").assertExists()
        compose.onNodeWithTag("mosque_close").performClick()
        compose.waitForIdle()
        // v9.0: so does the Haram.
        compose.onNodeWithTag("today_haram").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("haram_unavailable").assertExists()
        compose.onNodeWithTag("haram_close").performClick()
        compose.waitForIdle()
        // v4.0 daily pages, and the reciters page that moved from the tabs to the hub.
        listOf("salah", "qiyam", "appointments", "hifzplan", "reciters").forEach { key ->
            openFromHub(key)
        }
        // v7.0 pages.
        listOf("sky", "routines", "stories", "hajj", "privacy", "phonecheck").forEach { key ->
            openFromHub(key)
        }
        // The seerah journey can be read stop by stop even where it cannot be drawn.
        openFromHub("seerah")
        compose.onNodeWithTag("seerah_unavailable").assertExists()
        compose.onNodeWithTag("seerah_words").assertExists()
        compose.onNodeWithTag("seerah_next").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("seerah_ayah").assertExists()
        compose.onNodeWithTag("seerah_about").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("seerah_sources").assertExists()
        compose.onNodeWithTag("seerah_close").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("nav_today").performClick()
        compose.waitForIdle()
        // v9.4: the teacher begins with one press and shows today's lesson.
        openFromHub("teacher")
        compose.onNodeWithTag("teacher_start").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("teacher_word").assertExists()
        compose.onNodeWithTag("teacher_step_1").assertExists()
        compose.onNodeWithTag("teacher_stop").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("teacher_start").assertExists()
        // v6.0 pages. "search" is not a tile: it opens from the Today page and from the hub.
        listOf("hisn", "umrah", "kids", "home").forEach { key ->
            openFromHub(key)
        }
        // Back goes to the page that opened this one, then out of it.
        compose.onNodeWithTag("nav_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hub_global").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("global_search").performTextInput("البقرة ٢٥٥")
        compose.waitForIdle()
        compose.onNodeWithTag("search_place").assertExists()
        compose.onNodeWithTag("nav_back").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hub_search").assertExists()
        compose.onNodeWithTag("nav_today").performClick()
        compose.waitForIdle()
        // v5.0 pages (the camera qibla is skipped like the camera mushaf).
        listOf("ramadan", "zakat", "studio", "myfilm").forEach { key ->
            openFromHub(key)
        }
        // v9.2: the call with Noor explains what it needs while there is no key.
        openFromHub("live")
        compose.onNodeWithTag("live_key").assertExists()
        compose.onNodeWithTag("live_close").performClick()
        compose.waitForIdle()
        // Closing the call returns to the features page it was opened from; its button would close that page.
        compose.onNodeWithTag("menu_live").assertExists()
        compose.onNodeWithTag("nav_today").performClick()
        compose.waitForIdle()
        // New pages from the hub (camera is skipped: no camera under Robolectric).
        listOf("khatmat", "journey", "ask", "topics").forEach { key ->
            openFromHub(key)
        }
        // v3.0 library pages (offline-safe ones).
        listOf("journal", "books", "riwayat", "backup").forEach { key ->
            openFromHub(key)
        }
        // v3.4 pages (shazam is opened but never starts the microphone here).
        listOf("mutashabihat", "shazam", "review", "compare", "galaxy", "a11y").forEach { key ->
            openFromHub(key)
        }
        compose.onNodeWithTag("nav_mushaf").performClick()
        compose.waitForIdle()
        // The printed-page mushaf and its index open.
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("mushaf_pager").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("surah_picker").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("index_surah_search").assertExists()
        scenario.close()
    }
}
