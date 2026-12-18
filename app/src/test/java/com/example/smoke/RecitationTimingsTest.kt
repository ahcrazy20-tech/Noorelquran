package com.example.smoke

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.remote.RecitationTimings
import com.example.mushaf.Quran
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecitationTimingsTest {
    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Al-Fatiha by al-Afasy, as Quran.com's audio API returns it (with its malformed [1] entries). */
    private val fatiha = """{"audio_files":[{"id":911,"chapter_id":1,"file_size":839808.0,"format":"mp3","audio_url":"https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/1.mp3","duration":46000,"verse_timings":[{"verse_key":"1:1","timestamp_from":0,"timestamp_to":6090,"duration":6090,"segments":[[1,0,580],[2,580,1409],[3,1409,2502],[4,2502,5840]]},{"verse_key":"1:2","timestamp_from":6090,"timestamp_to":11680,"duration":5590,"segments":[[1,6025,7025],[2,7025,7885],[3,7885,8515],[4,8515,11550]]},{"verse_key":"1:3","timestamp_from":11680,"timestamp_to":16300,"duration":4620,"segments":[[1,11615,12855],[1],[2,12855,16180],[2],[1]]},{"verse_key":"1:4","timestamp_from":16300,"timestamp_to":20950,"duration":4650,"segments":[[1,16245,17065],[2,17065,17665],[3,17665,20830]]},{"verse_key":"1:5","timestamp_from":20950,"timestamp_to":27660,"duration":6710,"segments":[[1,20885,21875],[2,21875,22645],[3,22645,23765],[4,23765,27520]]},{"verse_key":"1:6","timestamp_from":27660,"timestamp_to":33250,"duration":5590,"segments":[[1,27585,28325],[2,28325,29225],[3,29225,33110]]},{"verse_key":"1:7","timestamp_from":33250,"timestamp_to":46490,"duration":13250,"segments":[[1,33185,33935],[2,33935,34855],[3,34855,35875],[4,35875,36805],[5,36805,37395],[6,37395,38565],[7,38565,39565],[8,39565,39855],[9,39855,46360]]}]}]}"""

    @Test
    fun parsesAyahAndWordTimings() {
        val t = RecitationTimings.parse(7, 1, fatiha)
        assertNotNull(t)
        t!!
        assertEquals(7, t.verses.size)
        assertEquals("https://download.quranicaudio.com/qdc/mishari_al_afasy/murattal/1.mp3", t.audioUrl)
        assertEquals(1, t.verseAt(0)!!.ayah)
        assertEquals(2, t.verseAt(6_090)!!.ayah)
        assertEquals(7, t.verseAt(45_000)!!.ayah)
        // Word 3 of ayah 1 runs 1409..2502.
        assertEquals(3, t.verse(1)!!.wordAt(1_500))
        assertEquals(0, t.verse(1)!!.wordAt(-1))
        // Malformed entries are skipped: ayah 3 has two words.
        assertEquals(2, t.verse(3)!!.wordCount)
        assertEquals(0L, t.startOf(1))
        assertEquals(11_680L, t.startOf(3))
        assertEquals(16_300L, t.endOf(3))
        assertNull(t.endOf(7))
        assertNull(RecitationTimings.parse(7, 1, "{}"))
    }

    @Test
    fun mushafWordsMatchTheRecordingWords() {
        val t = RecitationTimings.parse(7, 1, fatiha)!!
        for (v in t.verses) {
            val words = Quran.ayah(context, 1, v.ayah)!!.text.split(' ').count { w -> w.any(Char::isLetter) }
            assertEquals("ayah ${v.ayah}", v.wordCount, words)
        }
    }
}
