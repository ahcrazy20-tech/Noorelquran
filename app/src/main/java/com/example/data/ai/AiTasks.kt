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

    fun hasAnyEngine(context: Context): Boolean = hasKey(context) || LocalAi.get(context).isReady

    /** The explanations follow the language of the interface; the words of an ayah and the names in a given list stay Arabic. */
    fun languageRule(): String = if (com.example.i18n.Tongue.arabic) "" else
        "\n- اكتب كل الشروح والإجابات والعناوين باللغة ${com.example.i18n.Tongue.language.name} فقط. أما نص الآيات وكلماتها والأسماء المختارة من قائمة معطاة فتبقى بالعربية كما هي."

    suspend fun runJson(context: Context, prompt: String, timeoutMs: Long = 90_000L, imageJpegBase64: String? = null, system: String = SYSTEM + languageRule()): Outcome {
        val settings = AiSettingsStore.get(context).current
        val local = LocalAi.get(context)
        // The phone model reads text only; photos always need the cloud.
        val localUsable = imageJpegBase64 == null && local.isReady
        val localFirst = localUsable && (local.preferLocal.value || !settings.hasAnyKey || !LocalAi.isOnline(context))
        val failures = mutableListOf<String>()
        if (localFirst) {
            runLocal(local, system, prompt)?.let { return it }
            failures += "الموديل المحلي: ${local.lastEngineError ?: "لم يرجع نتيجة"}"
        }
        val attempts = settings.attemptOrder().let { all ->
            if (imageJpegBase64 == null) all
            else all.filter { it.provider == AiProvider.GEMINI } +
                all.filter { it.provider == AiProvider.GROK && (it.id.contains("vision") || it.id.contains("grok-4")) }
        }
        if (attempts.isEmpty() && failures.isEmpty()) {
            return if (settings.hasAnyKey) Outcome.Failed("لا يوجد موديل يقرأ الصور بمفتاحك: أضف مفتاح Gemini المجاني") else Outcome.NoKey
        }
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
        if (localUsable && !localFirst) runLocal(local, system, prompt)?.let { return it }
        return Outcome.Failed(failures.take(3).joinToString("\n").ifBlank { "تعذر الاتصال بالمساعد" })
    }

    private suspend fun runLocal(local: LocalAi, system: String, prompt: String): Outcome? = try {
        Outcome.Ok(withTimeout(LOCAL_TIMEOUT_MS) { local.generateJson(system, prompt) })
    } catch (e: TimeoutCancellationException) {
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        android.util.Log.w("AiTasks", "local model failed", e)
        null
    }

    private const val LOCAL_TIMEOUT_MS = 180_000L
}
