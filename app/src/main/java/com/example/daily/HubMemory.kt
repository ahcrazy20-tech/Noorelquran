package com.example.daily

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What this person really uses among all the features: the pinned ones, then the latest ones. */
data class HubUse(val pinned: List<String> = emptyList(), val recent: List<String> = emptyList()) {
    /** The features shown first, without repeating any. */
    val near: List<String> get() = (pinned + recent).distinct().take(maxOf(SHOWN, pinned.size))

    fun opened(key: String) = copy(recent = (listOf(key) + (recent - key)).take(KEPT))
    fun togglePin(key: String) = copy(pinned = if (key in pinned) pinned - key else (pinned + key).takeLast(MOST_PINS))

    companion object {
        const val SHOWN = 6
        const val MOST_PINS = 8
        /** More than are shown, so that pinning one brings up another. */
        const val KEPT = 14
    }
}

class HubMemory private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_hub", Context.MODE_PRIVATE)
    private fun list(key: String) = prefs.getString(key, "").orEmpty().split(',').filter { it.isNotBlank() }
    private val _use = MutableStateFlow(HubUse(list("pinned"), list("recent")))
    val use: StateFlow<HubUse> = _use.asStateFlow()

    fun update(change: (HubUse) -> HubUse) {
        val now = change(_use.value)
        if (now == _use.value) return
        _use.value = now
        prefs.edit().putString("pinned", now.pinned.joinToString(",")).putString("recent", now.recent.joinToString(",")).apply()
    }

    companion object {
        @Volatile private var instance: HubMemory? = null
        fun get(context: Context): HubMemory = instance ?: synchronized(this) { instance ?: HubMemory(context.applicationContext).also { instance = it } }
    }
}
