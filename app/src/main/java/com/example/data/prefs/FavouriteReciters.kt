package com.example.data.prefs

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The reciters the user starred; they come first in every list of reciters. */
class FavouriteReciters private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_reciters", Context.MODE_PRIVATE)
    private val _ids = MutableStateFlow(prefs.getStringSet("favourites", null)?.toSet() ?: emptySet())
    val ids: StateFlow<Set<String>> = _ids.asStateFlow()

    fun toggle(id: String) {
        _ids.value = if (id in _ids.value) _ids.value - id else _ids.value + id
        prefs.edit().putStringSet("favourites", _ids.value).apply()
    }

    companion object {
        @Volatile private var instance: FavouriteReciters? = null
        fun get(context: Context): FavouriteReciters = instance ?: synchronized(this) {
            instance ?: FavouriteReciters(context.applicationContext).also { instance = it }
        }
    }
}
