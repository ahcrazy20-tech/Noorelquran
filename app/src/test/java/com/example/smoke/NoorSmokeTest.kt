package com.example.smoke

import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
    val compose = createAndroidComposeRule<MainActivity>()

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
        NoorPreferences.get(context).update { it.copy(hasSeenOnboarding = true) }
        compose.waitForIdle()
        // The intro may still be shown for the first composition; enter the app if so.
        runCatching { compose.onNodeWithTag("enter_app_from_dua_button").performClick() }
        compose.waitForIdle()
        listOf("nav_reciters", "nav_tarteel_khatmah", "nav_ai_companion", "nav_prayer_adhkar", "nav_mushaf").forEach { tag ->
            compose.onNodeWithTag(tag).performClick()
            compose.waitForIdle()
        }
        compose.onNodeWithTag("open_settings").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("open_settings").performClick()
        compose.waitForIdle()
    }
}
