package com.example.smoke

import com.example.data.local.QuranStaticCatalog
import com.example.domain.VoiceCommand
import com.example.domain.VoiceCommandParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandParserTest {
    private val parser = VoiceCommandParser(
        QuranStaticCatalog.allSurahs.associate { it.number to it.nameArabic },
        QuranStaticCatalog.worldReciters.associate { it.id to it.nameArabic }
    )

    @Test
    fun egyptianCommands() {
        val play = parser.parse("شغل سورة الكهف بصوت المنشاوي")
        assertTrue(play is VoiceCommand.PlaySurah && play.surah == 18 && play.reciterId != null)
        assertEquals(VoiceCommand.WhereDidIStop, parser.parse("فين وقفت؟"))
        assertEquals(VoiceCommand.OpenSurah(2, 255), parser.parse("افتح سورة البقرة آية ٢٥٥"))
        assertEquals(VoiceCommand.NextPrayer, parser.parse("الصلاة الجاية امتى"))
        assertEquals(VoiceCommand.OpenPage(50), parser.parse("افتح صفحة 50"))
        assertEquals(VoiceCommand.SleepTimer(20), parser.parse("اقفل بعد عشرين دقيقة"))
        assertTrue(parser.parse("شغلي يس").let { it is VoiceCommand.PlaySurah && it.surah == 36 })
        assertEquals(VoiceCommand.OpenJuz(30), parser.parse("جزء عم"))
        assertTrue(parser.parse("ما معنى الصمد") is VoiceCommand.Unknown)
    }
}
