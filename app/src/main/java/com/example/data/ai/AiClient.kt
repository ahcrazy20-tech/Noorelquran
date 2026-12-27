package com.example.data.ai

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

enum class AiProvider(val arabicName: String, val keyUrl: String) {
    GEMINI("Google Gemini", "https://aistudio.google.com/apikey"),
    GROK("xAI Grok", "https://console.x.ai")
}

data class AiModel(val provider: AiProvider, val id: String, val displayName: String) {
    val key: String get() = "${provider.name}:$id"
}

/** One message; [imageJpegBase64] attaches a photo (used by the camera mushaf). */
data class AiTurn(val isUser: Boolean, val text: String, val imageJpegBase64: String? = null)

/** Thrown when a model can't answer. [skipProvider] = the key itself is wrong, so no model of this provider will work. */
class AiCallException(message: String, val httpCode: Int, val skipProvider: Boolean) : IOException(message)

/**
 * Talks directly to the Gemini API and the xAI (Grok) API with the user's own key, so the
 * assistant works in any build without Firebase or a google-services.json file.
 */
object AiClient {

    private val json = "application/json; charset=utf-8".toMediaType()

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    private const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
    private const val XAI_BASE = "https://api.x.ai/v1"

    /** Used until the live list is fetched, best first. Aliases keep working when versions retire. */
    val defaultModels: Map<AiProvider, List<String>> = mapOf(
        AiProvider.GEMINI to listOf(
            "gemini-flash-latest", "gemini-pro-latest", "gemini-2.5-flash", "gemini-2.5-pro",
            "gemini-flash-lite-latest", "gemini-2.0-flash"
        ),
        AiProvider.GROK to listOf("grok-4", "grok-4-fast", "grok-3", "grok-3-mini")
    )

    // ------------------------------------------------------------------ models

    suspend fun listModels(provider: AiProvider, apiKey: String): List<AiModel> = withContext(Dispatchers.IO) {
        when (provider) {
            AiProvider.GEMINI -> {
                val req = Request.Builder().url("$GEMINI_BASE/models?pageSize=1000").header("x-goog-api-key", apiKey).get().build()
                val body = execute(req, provider)
                val arr = JSONObject(body).optJSONArray("models") ?: JSONArray()
                (0 until arr.length()).map { arr.getJSONObject(it) }
                    .filter { m ->
                        val methods = m.optJSONArray("supportedGenerationMethods")
                        val canGenerate = methods != null && (0 until methods.length()).any { methods.getString(it) == "generateContent" }
                        val id = m.optString("name").removePrefix("models/")
                        canGenerate && id.startsWith("gemini") && EXCLUDED.none { id.contains(it) }
                    }
                    .map { m ->
                        val id = m.optString("name").removePrefix("models/")
                        AiModel(provider, id, m.optString("displayName").ifBlank { id })
                    }
                    .sortedWith(modelRanking)
            }
            AiProvider.GROK -> {
                val req = Request.Builder().url("$XAI_BASE/models").header("Authorization", "Bearer $apiKey").get().build()
                val body = execute(req, provider)
                val arr = JSONObject(body).optJSONArray("data") ?: JSONArray()
                (0 until arr.length()).map { arr.getJSONObject(it).optString("id") }
                    .filter { it.startsWith("grok") && EXCLUDED.none { ex -> it.contains(ex) } }
                    .map { AiModel(provider, it, it) }
                    .sortedWith(modelRanking)
            }
        }
    }

    private val EXCLUDED = listOf("embedding", "tts", "image", "imagen", "live", "audio", "vision", "robotics", "computer-use", "aqa", "veo")

    private fun versionOf(id: String): Double =
        Regex("(\\d+(?:\\.\\d+)?)").find(id)?.value?.toDoubleOrNull() ?: if (id.contains("latest")) 99.0 else 0.0

    private fun tierOf(id: String): Int = when {
        id.contains("lite") || id.contains("mini") -> 2
        id.contains("pro") || id.matches(Regex("grok-\\d+(\\.\\d+)?")) -> 0
        else -> 1
    }

    private val modelRanking = compareByDescending<AiModel> { versionOf(it.id) }
        .thenBy { if (it.id.contains("preview") || it.id.contains("exp")) 1 else 0 }
        .thenBy { tierOf(it.id) }
        .thenBy { it.id }

    // ------------------------------------------------------------------ chat

    /** Streams one answer. Calls [onDelta] with each new piece of text. Returns the full answer. */
    suspend fun streamChat(
        model: AiModel,
        apiKey: String,
        systemPrompt: String,
        turns: List<AiTurn>,
        /** Function declarations the model may call instead of (or besides) writing. */
        tools: JSONArray? = null,
        onCall: (name: String, args: JSONObject) -> Unit = { _, _ -> },
        onDelta: (String) -> Unit
    ): String = withContext(Dispatchers.IO) {
        val request = when (model.provider) {
            AiProvider.GEMINI -> Request.Builder()
                .url("$GEMINI_BASE/models/${model.id}:streamGenerateContent?alt=sse")
                .header("x-goog-api-key", apiKey)
                .post(geminiBody(systemPrompt, turns, jsonOutput = false).apply {
                    if (tools != null) put("tools", JSONArray().put(JSONObject().put("functionDeclarations", tools)))
                }.toString().toRequestBody(json))
                .build()
            AiProvider.GROK -> Request.Builder()
                .url("$XAI_BASE/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .post(grokBody(model.id, systemPrompt, turns, stream = true, jsonOutput = false).apply {
                    if (tools != null) put("tools", JSONArray().apply { (0 until tools.length()).forEach { put(JSONObject().put("type", "function").put("function", tools.getJSONObject(it))) } })
                }.toString().toRequestBody(json))
                .build()
        }
        val call = http.newCall(request)
        coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion { if (it != null) call.cancel() }
        val out = StringBuilder()
        var called = false
        // Grok may send a call's arguments in pieces, by index.
        val grokCalls = sortedMapOf<Int, Pair<String, StringBuilder>>()
        call.execute().use { response ->
            if (!response.isSuccessful) throw errorFor(response.code, response.body?.string().orEmpty(), model.provider)
            val source = response.body?.source() ?: throw AiCallException("استجابة فارغة", response.code, false)
            while (true) {
                coroutineContext.ensureActive()
                val line = source.readUtf8Line() ?: break
                if (!line.startsWith("data:")) continue
                val data = line.removePrefix("data:").trim()
                if (data.isEmpty() || data == "[DONE]") continue
                val piece = runCatching {
                    val obj = JSONObject(data)
                    when (model.provider) {
                        AiProvider.GEMINI -> {
                            geminiCalls(obj).forEach { called = true; onCall(it.optString("name"), it.optJSONObject("args") ?: JSONObject()) }
                            geminiText(obj)
                        }
                        AiProvider.GROK -> {
                            val delta = obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                            delta?.optJSONArray("tool_calls")?.let { calls ->
                                for (i in 0 until calls.length()) {
                                    val c = calls.getJSONObject(i)
                                    val f = c.optJSONObject("function") ?: continue
                                    val at = c.optInt("index", i)
                                    val had = grokCalls[at]
                                    if (had == null) grokCalls[at] = f.optString("name") to StringBuilder(f.optString("arguments")) else had.second.append(f.optString("arguments"))
                                }
                            }
                            if (delta == null || delta.isNull("content")) "" else delta.optString("content")
                        }
                    }
                }.getOrDefault("")
                if (piece.isNotEmpty()) {
                    out.append(piece)
                    onDelta(piece)
                }
            }
        }
        grokCalls.values.forEach { (name, args) -> called = true; onCall(name, parseJsonLoosely(args.toString()) ?: JSONObject()) }
        if (out.isBlank() && !called) throw AiCallException("أعاد الموديل إجابة فارغة", 200, false)
        out.toString()
    }

    /** One-shot request that must return a JSON object. */
    suspend fun generateJson(model: AiModel, apiKey: String, systemPrompt: String, prompt: String, imageJpegBase64: String? = null): JSONObject = withContext(Dispatchers.IO) {
        val turns = listOf(AiTurn(true, prompt, imageJpegBase64))
        val request = when (model.provider) {
            AiProvider.GEMINI -> Request.Builder()
                .url("$GEMINI_BASE/models/${model.id}:generateContent")
                .header("x-goog-api-key", apiKey)
                .post(geminiBody(systemPrompt, turns, jsonOutput = true).toString().toRequestBody(json))
                .build()
            AiProvider.GROK -> Request.Builder()
                .url("$XAI_BASE/chat/completions")
                .header("Authorization", "Bearer $apiKey")
                .post(grokBody(model.id, systemPrompt, turns, stream = false, jsonOutput = true).toString().toRequestBody(json))
                .build()
        }
        val call = http.newCall(request)
        coroutineContext[kotlinx.coroutines.Job]?.invokeOnCompletion { if (it != null) call.cancel() }
        call.execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) throw errorFor(response.code, body, model.provider)
            val obj = JSONObject(body)
            val text = when (model.provider) {
                AiProvider.GEMINI -> geminiText(obj)
                AiProvider.GROK -> obj.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("message")?.optString("content").orEmpty()
            }
            parseJsonLoosely(text) ?: throw AiCallException("لم يُرجع الموديل نتيجة منظمة", 200, false)
        }
    }

    private fun geminiBody(system: String, turns: List<AiTurn>, jsonOutput: Boolean) = JSONObject().apply {
        put("systemInstruction", JSONObject().put("parts", JSONArray().put(JSONObject().put("text", system))))
        put("contents", JSONArray().apply {
            turns.forEach { t ->
                val parts = JSONArray().put(JSONObject().put("text", t.text))
                t.imageJpegBase64?.let { img ->
                    parts.put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", img)))
                }
                put(JSONObject().put("role", if (t.isUser) "user" else "model").put("parts", parts))
            }
        })
        put("generationConfig", JSONObject().apply {
            put("temperature", if (jsonOutput) 0.4 else 0.7)
            put("maxOutputTokens", 8192)
            if (jsonOutput) put("responseMimeType", "application/json")
        })
    }

    private fun grokBody(model: String, system: String, turns: List<AiTurn>, stream: Boolean, jsonOutput: Boolean) = JSONObject().apply {
        put("model", model)
        put("stream", stream)
        put("temperature", if (jsonOutput) 0.4 else 0.7)
        put("messages", JSONArray().apply {
            put(JSONObject().put("role", "system").put("content", system))
            turns.forEach { t ->
                val content: Any = if (t.imageJpegBase64 == null) t.text else JSONArray()
                    .put(JSONObject().put("type", "text").put("text", t.text))
                    .put(JSONObject().put("type", "image_url").put("image_url", JSONObject().put("url", "data:image/jpeg;base64,${t.imageJpegBase64}")))
                put(JSONObject().put("role", if (t.isUser) "user" else "assistant").put("content", content))
            }
        })
        if (jsonOutput) put("response_format", JSONObject().put("type", "json_object"))
    }

    private fun geminiCalls(obj: JSONObject): List<JSONObject> {
        val parts = obj.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return emptyList()
        return (0 until parts.length()).mapNotNull { parts.optJSONObject(it)?.optJSONObject("functionCall") }
    }

    private fun geminiText(obj: JSONObject): String {
        val parts = obj.optJSONArray("candidates")?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts") ?: return ""
        return buildString {
            for (i in 0 until parts.length()) {
                val p = parts.optJSONObject(i) ?: continue
                if (p.optBoolean("thought", false)) continue
                append(p.optString("text"))
            }
        }
    }

    internal fun parseJsonLoosely(text: String): JSONObject? {
        val trimmed = text.trim().removePrefix("```json").removePrefix("```").removeSuffix("```").trim()
        runCatching { return JSONObject(trimmed) }
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        if (start >= 0 && end > start) runCatching { return JSONObject(trimmed.substring(start, end + 1)) }
        return null
    }

    private fun execute(req: Request, provider: AiProvider): String =
        http.newCall(req).execute().use { r ->
            val body = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw errorFor(r.code, body, provider)
            body
        }

    private fun errorFor(code: Int, body: String, provider: AiProvider): AiCallException {
        val apiMessage = runCatching {
            val o = JSONObject(body)
            o.optJSONObject("error")?.optString("message") ?: o.optString("error")
        }.getOrNull().orEmpty()
        val badKey = code == 401 || apiMessage.contains("API key not valid", true) ||
            apiMessage.contains("API_KEY_INVALID", true) || apiMessage.contains("Incorrect API key", true)
        val message = when {
            badKey -> "مفتاح ${provider.arabicName} غير صحيح"
            code == 429 -> "تم تجاوز الحد المسموح لهذا الموديل حالياً"
            code == 404 -> "الموديل غير متاح أو تم إيقافه"
            code == 403 -> "لا تملك صلاحية لهذا الموديل"
            code >= 500 -> "خادم ${provider.arabicName} مشغول الآن"
            else -> apiMessage.ifBlank { "خطأ $code" }
        }
        return AiCallException(message, code, skipProvider = badKey)
    }
}
