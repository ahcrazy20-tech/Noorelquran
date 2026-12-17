package com.example.smoke

import com.example.domain.TajweedRule
import com.example.domain.TajweedRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TajweedRulesTest {
    private fun rules(text: String) = TajweedRules.spans(text).map { text.substring(it.start, it.end) to it.rule }

    @Test
    fun ikhlasRules() {
        // قُلۡ هُوَ ٱللَّهُ أَحَدٌ — lam of ٱللَّه is silent, final dal bounces.
        val r = rules("قُلۡ هُوَ ٱللَّهُ أَحَدٌ")
        assertTrue(r.contains("ل" to TajweedRule.SILENT))
        assertEquals(TajweedRule.QALQALAH, r.last().second)
    }

    @Test
    fun noonRules() {
        val r = rules("مِن شَرِّ مَا خَلَقَ").map { it.second }
        assertEquals(TajweedRule.IKHFA, r.first())
        val ghunnah = rules("إِنَّ ٱلَّذِینَ").map { it.second }
        assertTrue(TajweedRule.GHUNNAH in ghunnah)
        val iqlab = rules("عَذَابٌ أَلِیمُۢ بِمَا").map { it.second }
        assertTrue(TajweedRule.IQLAB in iqlab)
        val madd = rules("سَوَاۤءٌ").map { it.second }
        assertTrue(TajweedRule.MADD in madd)
    }
}
