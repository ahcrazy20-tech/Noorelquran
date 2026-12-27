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

    @Test
    fun everyScreenOpens() {
        // Robolectric does not run the player's service: say so to the app instead of handing it a null one.
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        org.robolectric.Shadows.shadowOf(app).declareComponentUnbindable(android.content.ComponentName(app, com.example.playback.QuranPlaybackService::class.java))
        // First launch shows the dedication intro; entering must open the main app.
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
        // v4.0 daily pages, and the reciters page that moved from the tabs to the hub.
        listOf("salah", "qiyam", "appointments", "hifzplan", "reciters").forEach { key ->
            compose.onNodeWithTag("open_more").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("menu_$key").performScrollTo().performClick()
            compose.waitForIdle()
        }
        // v7.0 pages.
        listOf("sky", "routines", "stories", "hajj").forEach { key ->
            compose.onNodeWithTag("open_more").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("menu_$key").performScrollTo().performClick()
            compose.waitForIdle()
        }
        // v6.0 pages. "search" is not a tile: it opens from the Today page and from the hub.
        listOf("hisn", "umrah", "kids", "home").forEach { key ->
            compose.onNodeWithTag("open_more").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("menu_$key").performScrollTo().performClick()
            compose.waitForIdle()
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
        listOf("ramadan", "zakat", "studio").forEach { key ->
            compose.onNodeWithTag("open_more").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("menu_$key").performScrollTo().performClick()
            compose.waitForIdle()
        }
        // New pages from the hub (camera is skipped: no camera under Robolectric).
        listOf("khatmat", "journey", "ask", "topics").forEach { key ->
            compose.onNodeWithTag("open_more").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("menu_$key").performScrollTo().performClick()
            compose.waitForIdle()
        }
        // v3.0 library pages (offline-safe ones).
        listOf("journal", "books", "riwayat", "backup").forEach { key ->
            compose.onNodeWithTag("open_more").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("menu_$key").performScrollTo().performClick()
            compose.waitForIdle()
        }
        // v3.4 pages (shazam is opened but never starts the microphone here).
        listOf("mutashabihat", "shazam", "review", "compare", "galaxy", "a11y").forEach { key ->
            compose.onNodeWithTag("open_more").performClick()
            compose.waitForIdle()
            compose.onNodeWithTag("menu_$key").performScrollTo().performClick()
            compose.waitForIdle()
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
