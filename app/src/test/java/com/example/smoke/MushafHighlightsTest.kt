package com.example.smoke

import com.example.data.highlights.AyahHighlightStore
import com.example.data.highlights.HighlightColor
import com.example.domain.ArabicText
import com.example.notifications.NoorAlert
import com.example.ui.screens.MushafIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MushafHighlightsTest {

    @Test
    fun highlightsRoundTrip() {
        val map = mapOf(1 to HighlightColor.GOLD, 262 to HighlightColor.GREEN, 6236 to HighlightColor.VIOLET)
        assertEquals(map, AyahHighlightStore.decode(AyahHighlightStore.encode(map)))
        assertTrue(AyahHighlightStore.decode("garbage,7:99,").isEmpty())
    }

    @Test
    fun mushafIdsInvert() {
        for ((s, a) in listOf(1 to 1, 1 to 7, 2 to 1, 2 to 255, 2 to 286, 18 to 10, 114 to 6)) {
            assertEquals(s to a, MushafIds.ref(MushafIds.of(s, a)))
        }
        assertEquals(6236, MushafIds.of(114, 6))
        assertNull(MushafIds.ref(0))
        assertNull(MushafIds.ref(6237))
    }

    @Test
    fun recitedAyahMatchesForVoiceReveal() {
        val ayah = "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ"
        assertTrue(ArabicText.matchRecitation(ayah, "الحمد لله رب العالمين").accuracyPercent >= 80)
        assertTrue(ArabicText.matchRecitation(ayah, "قل هو الله احد").accuracyPercent < 50)
    }

    @Test
    fun everyAlertHasItsOwnChannel() {
        assertEquals(NoorAlert.entries.size, NoorAlert.entries.map { it.channelId }.toSet().size)
    }
}
