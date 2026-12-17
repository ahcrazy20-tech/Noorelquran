package com.example.data.ai

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

/**
 * Small one-shot AI jobs used outside the chat screen (word meanings, search by meaning).
 * Uses the same keys, model order and automatic fallback as the AI companion.
 */
object AiTasks {

    sealed interface Outcome {
        data class Ok(val json: JSONObject) : Outcome
        data object NoKey : Outcome
        data class Failed(val message: String) : Outcome
    }

    private const val SYSTEM = "أنت عالم متخصص في علوم القرآن واللغة العربية. التزم بالدقة ولا تخترع آيات أو أرقاماً. أجب بكائن JSON فقط."

    fun hasKey(context: Context): Boolean = AiSettingsStore.get(context).current.hasAnyKey

    suspend fun runJson(context: Context, prompt: String, timeoutMs: Long = 90_000L, imageJpegBase64: String? = null, system: String = SYSTEM): Outcome {
        val settings = AiSettingsStore.get(context).current
        val attempts = settings.attemptOrder().let { all ->
            if (imageJpegBase64 == null) all
            else all.filter { it.provider == AiProvider.GEMINI } +
                all.filter { it.provider == AiProvider.GROK && (it.id.contains("vision") || it.id.contains("grok-4")) }
        }
        if (attempts.isEmpty()) return if (settings.hasAnyKey) Outcome.Failed("لا يوجد موديل يقرأ الصور بمفتاحك: أضف مفتاح Gemini المجاني") else Outcome.NoKey
        val failures = mutableListOf<String>()
        val skipped = mutableSetOf<AiProvider>()
        for (model in attempts.take(8)) {
            if (model.provider in skipped) continue
            val key = settings.keyFor(model.provider) ?: continue
            try {
                return Outcome.Ok(withTimeout(timeoutMs) { AiClient.generateJson(model, key, system, prompt, imageJpegBase64) })
            } catch (e: TimeoutCancellationException) {
                failures += "${model.id}: انتهت المهلة"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failures += "${model.id}: ${e.message}"
                if (e is AiCallException && e.skipProvider) skipped += model.provider
            }
        }
        return Outcome.Failed(failures.take(3).joinToString("\n").ifBlank { "تعذر الاتصال بالمساعد" })
    }
}
