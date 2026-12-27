package com.example.live

import org.json.JSONArray
import org.json.JSONObject
import java.util.Base64

/** What the server says during a call. */
sealed interface LiveEvent {
    data object Ready : LiveEvent
    class Audio(val pcm: ByteArray) : LiveEvent
    /** A piece of what the user said. */
    data class Heard(val text: String) : LiveEvent
    /** A piece of what the assistant says. */
    data class Said(val text: String) : LiveEvent
    /** The user spoke over the assistant: whatever is still queued must not be played. */
    data object Interrupted : LiveEvent
    data object TurnDone : LiveEvent
    data class Call(val id: String, val name: String, val args: JSONObject) : LiveEvent
    data class CallsCancelled(val ids: List<String>) : LiveEvent
    /** With this the next connection continues the same conversation. */
    data class Resume(val handle: String) : LiveEvent
    data object GoingAway : LiveEvent
}

/** The messages of the Gemini Live API (BidiGenerateContent) as JSON. */
object LiveProtocol {
    const val URL = "https://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    const val MIC_RATE = 16_000
    const val VOICE_RATE = 24_000

    /** Used when the list of models cannot be read, best first. */
    val MODELS = listOf("gemini-3.8-live", "gemini-3.1-flash-live-preview", "gemini-2.5-flash-native-audio-preview-12-2025")

    private fun obj(vararg p: Pair<String, Any?>) = JSONObject().apply { p.forEach { put(it.first, it.second) } }

    fun setup(model: String, voice: String, rules: String, functions: JSONArray, resume: String?): JSONObject = obj(
        "setup" to obj(
            "model" to "models/$model",
            "generationConfig" to obj(
                "responseModalities" to JSONArray(listOf("AUDIO")),
                "speechConfig" to obj("voiceConfig" to obj("prebuiltVoiceConfig" to obj("voiceName" to voice)))
            ),
            "systemInstruction" to obj("parts" to JSONArray().put(obj("text" to rules))),
            "tools" to JSONArray().put(obj("functionDeclarations" to declarations(functions, model))),
            "inputAudioTranscription" to JSONObject(),
            "outputAudioTranscription" to JSONObject(),
            // A long talk drops its oldest words instead of being cut after a quarter of an hour.
            "contextWindowCompression" to obj("slidingWindow" to JSONObject()),
            "sessionResumption" to JSONObject().apply { if (resume != null) put("handle", resume) }
        )
    )

    /** Newer models go on talking while a function runs; here the answer has to wait for it. */
    private fun declarations(functions: JSONArray, model: String): JSONArray {
        val version = Regex("gemini-(\\d+(?:\\.\\d+)?)").find(model)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
        return JSONArray().apply {
            for (i in 0 until functions.length()) {
                val f = upperTypes(JSONObject(functions.getJSONObject(i).toString())) as JSONObject
                if (version >= 3.5) f.put("behavior", "BLOCKING")
                // An object without fields is refused.
                if ((f.optJSONObject("parameters")?.optJSONObject("properties")?.length() ?: 0) == 0) f.remove("parameters")
                put(f)
            }
        }
    }

    /** "integer" → "INTEGER": the names of the API's own type list. */
    private fun upperTypes(v: Any?): Any? {
        when (v) {
            is JSONObject -> v.keys().asSequence().toList().forEach { k ->
                val inner = v.get(k)
                if (k == "type" && inner is String) v.put(k, inner.uppercase()) else upperTypes(inner)
            }
            is JSONArray -> for (i in 0 until v.length()) upperTypes(v.get(i))
        }
        return v
    }

    fun audio(pcm: ByteArray, length: Int = pcm.size): String =
        obj("realtimeInput" to obj("audio" to obj("data" to Base64.getEncoder().encodeToString(if (length == pcm.size) pcm else pcm.copyOf(length)), "mimeType" to "audio/pcm;rate=$MIC_RATE"))).toString()

    /** The microphone was closed: what was said so far is complete. */
    fun audioPaused(): String = obj("realtimeInput" to obj("audioStreamEnd" to true)).toString()

    fun text(words: String): String = obj("realtimeInput" to obj("text" to words)).toString()

    fun answer(id: String, name: String, result: JSONObject): String =
        obj("toolResponse" to obj("functionResponses" to JSONArray().put(obj("id" to id, "name" to name, "response" to result)))).toString()

    /** One message can carry several things at once: sound, words and the end of the turn. */
    fun parse(message: String): List<LiveEvent> {
        val m = runCatching { JSONObject(message) }.getOrNull() ?: return emptyList()
        val out = ArrayList<LiveEvent>()
        if (m.has("setupComplete")) out += LiveEvent.Ready
        m.optJSONObject("serverContent")?.let { c ->
            if (c.optBoolean("interrupted")) out += LiveEvent.Interrupted
            c.optJSONObject("inputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { out += LiveEvent.Heard(it) }
            c.optJSONObject("modelTurn")?.optJSONArray("parts")?.let { parts ->
                for (i in 0 until parts.length()) {
                    val d = parts.optJSONObject(i)?.optJSONObject("inlineData") ?: continue
                    if (!d.optString("mimeType", "audio/pcm").startsWith("audio/")) continue
                    runCatching { Base64.getDecoder().decode(d.optString("data")) }.getOrNull()?.takeIf { it.isNotEmpty() }?.let { out += LiveEvent.Audio(it) }
                }
            }
            c.optJSONObject("outputTranscription")?.optString("text")?.takeIf { it.isNotEmpty() }?.let { out += LiveEvent.Said(it) }
            if (c.optBoolean("turnComplete")) out += LiveEvent.TurnDone
        }
        m.optJSONObject("toolCall")?.optJSONArray("functionCalls")?.let { calls ->
            for (i in 0 until calls.length()) calls.optJSONObject(i)?.let { out += LiveEvent.Call(it.optString("id"), it.optString("name"), it.optJSONObject("args") ?: JSONObject()) }
        }
        m.optJSONObject("toolCallCancellation")?.optJSONArray("ids")?.let { ids -> out += LiveEvent.CallsCancelled((0 until ids.length()).map { ids.optString(it) }) }
        m.optJSONObject("sessionResumptionUpdate")?.let { u ->
            if (u.optBoolean("resumable")) u.optString("newHandle").takeIf { it.isNotEmpty() }?.let { out += LiveEvent.Resume(it) }
        }
        if (m.has("goAway")) out += LiveEvent.GoingAway
        return out
    }

    /** The models of a key that can hold a call, best first, from the answer of /v1beta/models. */
    fun liveModels(list: JSONObject): List<String> {
        val arr = list.optJSONArray("models") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optJSONObject(it) }
            .filter { m -> m.optJSONArray("supportedGenerationMethods")?.let { s -> (0 until s.length()).any { s.optString(it) == "bidiGenerateContent" } } == true }
            .map { it.optString("name").removePrefix("models/") }
            // Models for one job only, and one that cannot wait for a function.
            .filter { id -> id.startsWith("gemini") && listOf("translate", "transcribe", "robotics", "extended", "thinking", "image").none { it in id } }
            .sortedWith(compareByDescending<String> { Regex("(\\d+(?:\\.\\d+)?)").find(it)?.value?.toDoubleOrNull() ?: 0.0 }
                .thenBy { if ("preview" in it || "exp" in it) 1 else 0 }.thenBy { it.length })
    }
}
