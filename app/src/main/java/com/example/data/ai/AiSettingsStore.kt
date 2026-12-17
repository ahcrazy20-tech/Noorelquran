package com.example.data.ai

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class AiSettings(
    val keys: Map<AiProvider, String> = emptyMap(),
    /** "PROVIDER:modelId" of the model the user picked, or null for automatic (best available). */
    val preferredModelKey: String? = null,
    val autoFallback: Boolean = true,
    val models: Map<AiProvider, List<AiModel>> = emptyMap()
) {
    val hasAnyKey: Boolean get() = keys.values.any { it.isNotBlank() }
    fun keyFor(p: AiProvider): String? = keys[p]?.takeIf { it.isNotBlank() }

    /** Every model the user can reach right now, best first. */
    fun availableModels(): List<AiModel> = AiProvider.entries.filter { keyFor(it) != null }.flatMap { p ->
        models[p]?.takeIf { it.isNotEmpty() } ?: AiClient.defaultModels.getValue(p).map { AiModel(p, it, it) }
    }

    /** Order in which models are tried: the chosen one first, then the rest (if fallback is on). */
    fun attemptOrder(): List<AiModel> {
        val all = availableModels()
        val preferred = all.firstOrNull { it.key == preferredModelKey }
        if (preferred == null) return if (autoFallback) all else all.take(1)
        if (!autoFallback) return listOf(preferred)
        val sameProvider = all.filter { it.provider == preferred.provider && it != preferred }
        val others = all.filter { it.provider != preferred.provider }
        return listOf(preferred) + sameProvider + others
    }
}

/** Keys and model choice are stored only on this device, in the app's private storage. */
class AiSettingsStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_ai", Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AiSettings> = _settings.asStateFlow()
    val current: AiSettings get() = _settings.value

    fun update(transform: (AiSettings) -> AiSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        save(next)
    }

    private fun load(): AiSettings {
        val keys = AiProvider.entries.associateWith { prefs.getString("key_${it.name}", "").orEmpty() }.filterValues { it.isNotBlank() }
        val models = AiProvider.entries.associateWith { p ->
            runCatching {
                val arr = JSONArray(prefs.getString("models_${p.name}", "[]"))
                (0 until arr.length()).map { arr.getJSONObject(it) }.map { AiModel(p, it.getString("id"), it.optString("name", it.getString("id"))) }
            }.getOrDefault(emptyList())
        }.filterValues { it.isNotEmpty() }
        return AiSettings(
            keys = keys,
            preferredModelKey = prefs.getString("preferred", null),
            autoFallback = prefs.getBoolean("fallback", true),
            models = models
        )
    }

    private fun save(s: AiSettings) {
        prefs.edit().apply {
            AiProvider.entries.forEach { p -> putString("key_${p.name}", s.keys[p].orEmpty()) }
            putString("preferred", s.preferredModelKey)
            putBoolean("fallback", s.autoFallback)
            AiProvider.entries.forEach { p ->
                val arr = JSONArray()
                s.models[p].orEmpty().forEach { arr.put(JSONObject().put("id", it.id).put("name", it.displayName)) }
                putString("models_${p.name}", arr.toString())
            }
        }.apply()
    }

    companion object {
        @Volatile private var instance: AiSettingsStore? = null
        fun get(context: Context): AiSettingsStore = instance ?: synchronized(this) {
            instance ?: AiSettingsStore(context.applicationContext).also { instance = it }
        }
    }
}
