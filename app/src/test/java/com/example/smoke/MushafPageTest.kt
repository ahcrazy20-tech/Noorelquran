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
import com.example.data.quran.QuranTextStore
import com.example.mushaf.MushafLineIndex
import com.example.mushaf.Quran
import com.example.mushaf.buildPageTokens
import com.example.ui.screens.MushafIds
import com.example.ui.screens.parseAyahReference
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The printed-page mushaf: every page lays out line-for-line and ids agree with the app's own text. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MushafPageTest {

    @get:Rule
    val compose = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun everyPageMatchesThePrintedLineLayout() {
        val all = Quran.ayahs(context)
        assertEquals(6236, all.size)
        val byPage = all.groupBy { it.page }
        for (page in 1..604) {
            val lines = MushafLineIndex.forPage(context, page)
            assertNotNull("no line layout for page $page", lines)
            val (tokens, _) = buildPageTokens(byPage.getValue(page)) { it.toString() }
            assertNotNull("token count differs on page $page", lines!!.sliceTokens(tokens))
        }
    }

    @Test
    fun mushafIdsMatchTheAppText() = runBlocking {
        val store = QuranTextStore.get(context)
        store.ensureLoaded()
        val all = Quran.ayahs(context)
        listOf(1 to 1, 2 to 255, 18 to 10, 36 to 1, 114 to 6).forEach { (s, a) ->
            val id = MushafIds.of(s, a)
            val v = store.verse(s, a)!!
            assertEquals(v.globalNumber, id)
            assertEquals(s, all[id - 1].surah)
            assertEquals(a, all[id - 1].number)
            assertEquals(v.page, all[id - 1].page)
        }
        assertEquals(240, store.quarterStarts().size)
        assertEquals(30, store.juzStarts().size)
    }

    @Test
    fun ayahReferencesAreUnderstood() {
        assertEquals(2 to 255, parseAyahReference("2:255"))
        assertEquals(2 to 255, parseAyahReference("٢:٢٥٥"))
        assertEquals(18 to 10, parseAyahReference("18 10"))
        assertEquals(2 to 255, parseAyahReference("البقرة 255"))
        assertEquals(36 to 1, parseAyahReference("سورة يس ١"))
        assertNull(parseAyahReference("1:8"))
        assertNull(parseAyahReference("الحي القيوم"))
    }

    @Test
    fun mushafPageAndIndexOpen() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        compose.waitForIdle()
        runCatching { compose.onNodeWithTag("enter_app_from_dua_button").performScrollTo().performClick() }
        compose.waitForIdle()
        compose.onNodeWithTag("nav_mushaf").performClick()
        compose.waitForIdle()
        compose.waitUntil(15_000) { compose.onAllNodesWithTag("mushaf_pager").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("surah_picker").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("index_surah_search").assertExists()
        scenario.close()
        assertTrue(true)
    }
}
