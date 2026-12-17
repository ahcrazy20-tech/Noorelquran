package com.example.smoke

import com.example.data.ai.AiModel
import com.example.data.ai.AiProvider
import com.example.data.ai.AiSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AiSettingsTest {
    private val gemini = listOf(AiModel(AiProvider.GEMINI, "gemini-2.5-pro", "Pro"), AiModel(AiProvider.GEMINI, "gemini-2.5-flash", "Flash"))
    private val grok = listOf(AiModel(AiProvider.GROK, "grok-4", "grok-4"))

    @Test
    fun noKeyMeansNoModels() {
        assertTrue(AiSettings().attemptOrder().isEmpty())
    }

    @Test
    fun chosenModelFirstThenSameProviderThenOther() {
        val s = AiSettings(
            keys = mapOf(AiProvider.GEMINI to "k1", AiProvider.GROK to "k2"),
            preferredModelKey = "GEMINI:gemini-2.5-flash",
            models = mapOf(AiProvider.GEMINI to gemini, AiProvider.GROK to grok)
        )
        assertEquals(listOf("gemini-2.5-flash", "gemini-2.5-pro", "grok-4"), s.attemptOrder().map { it.id })
        assertEquals(listOf("gemini-2.5-flash"), s.copy(autoFallback = false).attemptOrder().map { it.id })
    }

    @Test
    fun builtInListUsedBeforeFetching() {
        val s = AiSettings(keys = mapOf(AiProvider.GROK to "k"))
        assertTrue(s.attemptOrder().isNotEmpty())
        assertTrue(s.attemptOrder().all { it.provider == AiProvider.GROK })
    }
}
