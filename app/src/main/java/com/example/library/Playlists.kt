package com.example.library

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * One thing to listen to. [appReciterId] + [surah] = a surah by one of the app's reciters (plays with
 * word timings, and offline if downloaded). Otherwise [url] is played as is (another riwayah, audio
 * tafsir, a recorded radio…).
 */
data class PlayItem(
    val title: String,
    val subtitle: String,
    val url: String = "",
    val appReciterId: String? = null,
    val surah: Int = 0
) {
    val key: String get() = appReciterId?.let { "$it/$surah" } ?: url
}

data class Playlist(val id: String, val name: String, val items: List<PlayItem>)

/** The user's playlists, favourite radios and the "listen later" queue. */
class PlaylistStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_playlists", Context.MODE_PRIVATE)

    private val _lists = MutableStateFlow(loadLists())
    val lists: StateFlow<List<Playlist>> = _lists.asStateFlow()

    private val _favRadios = MutableStateFlow(prefs.getStringSet("fav_radios", emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet())
    val favoriteRadios: StateFlow<Set<Int>> = _favRadios.asStateFlow()

    fun toggleRadio(id: Int) {
        val next = if (id in _favRadios.value) _favRadios.value - id else _favRadios.value + id
        _favRadios.value = next
        prefs.edit().putStringSet("fav_radios", next.map { it.toString() }.toSet()).apply()
    }

    fun create(name: String, now: Long = System.currentTimeMillis()): Playlist {
        val p = Playlist("p" + now.toString(36), name.trim().ifBlank { "قائمتي" }.take(40), emptyList())
        save(_lists.value + p)
        return p
    }

    fun rename(id: String, name: String) = save(_lists.value.map { if (it.id == id) it.copy(name = name.trim().take(40).ifBlank { it.name }) else it })

    fun delete(id: String) = save(_lists.value.filterNot { it.id == id })

    fun add(id: String, item: PlayItem) = save(_lists.value.map { p ->
        if (p.id != id || p.items.any { it.key == item.key }) p else p.copy(items = p.items + item)
    })

    fun remove(id: String, index: Int) = save(_lists.value.map { p ->
        if (p.id != id) p else p.copy(items = p.items.filterIndexed { i, _ -> i != index })
    })

    fun move(id: String, from: Int, to: Int) = save(_lists.value.map { p ->
        if (p.id != id || from !in p.items.indices || to !in p.items.indices) p
        else p.copy(items = p.items.toMutableList().apply { add(to, removeAt(from)) })
    })

    /** "Favourites" list, created on first use. */
    fun favorites(): Playlist = _lists.value.firstOrNull { it.id == FAVORITES } ?: Playlist(FAVORITES, "المفضلة", emptyList()).also { save(listOf(it) + _lists.value) }

    fun isFavorite(item: PlayItem): Boolean = _lists.value.firstOrNull { it.id == FAVORITES }?.items?.any { it.key == item.key } == true

    fun toggleFavorite(item: PlayItem) {
        val fav = favorites()
        val idx = fav.items.indexOfFirst { it.key == item.key }
        if (idx >= 0) remove(FAVORITES, idx) else add(FAVORITES, item)
    }

    private fun save(list: List<Playlist>) {
        _lists.value = list
        val arr = JSONArray()
        list.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id); put("name", p.name)
                put("items", JSONArray().apply {
                    p.items.forEach { i ->
                        put(JSONObject().put("t", i.title).put("st", i.subtitle).put("u", i.url).put("r", i.appReciterId ?: "").put("s", i.surah))
                    }
                })
            })
        }
        prefs.edit().putString("lists", arr.toString()).apply()
    }

    private fun loadLists(): List<Playlist> {
        val arr = runCatching { JSONArray(prefs.getString("lists", "[]")) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val items = o.optJSONArray("items") ?: JSONArray()
            Playlist(o.optString("id"), o.optString("name"), (0 until items.length()).mapNotNull { j ->
                val it = items.optJSONObject(j) ?: return@mapNotNull null
                PlayItem(it.optString("t"), it.optString("st"), it.optString("u"), it.optString("r").ifBlank { null }, it.optInt("s"))
            })
        }
    }

    companion object {
        const val FAVORITES = "fav"
        @Volatile private var instance: PlaylistStore? = null
        fun get(context: Context): PlaylistStore = instance ?: synchronized(this) {
            instance ?: PlaylistStore(context.applicationContext).also { instance = it }
        }
    }
}
