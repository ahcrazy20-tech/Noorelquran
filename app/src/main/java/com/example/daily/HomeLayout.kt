package com.example.daily

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** The cards of the Today page. */
enum class HomeCard(val title: String) {
    PRAYER("الصلاة القادمة"),
    MOSQUE("مجلس النور"),
    HARAM("في رحاب الحرم"),
    RAMADAN("رمضان"),
    TEACHER("معلّمي"),
    WIRD("الورد والختمة"),
    HIFZ("الحفظ"),
    APPOINTMENTS("سور النهارده"),
    QIYAM("قيام الليل"),
    SHORTCUTS("الاختصارات"),
    AYAH("آية اليوم")
}

data class HomeLayout(val order: List<HomeCard> = HomeCard.entries, val hidden: Set<HomeCard> = emptySet(), val shortcuts: List<String> = DEFAULT_SHORTCUTS) {
    val visible: List<HomeCard> get() = order.filter { it !in hidden }

    fun move(card: HomeCard, by: Int): HomeLayout {
        val from = order.indexOf(card)
        val to = (from + by).coerceIn(0, order.lastIndex)
        return copy(order = order.toMutableList().apply { removeAt(from); add(to, card) })
    }

    fun toggle(card: HomeCard) = copy(hidden = if (card in hidden) hidden - card else hidden + card)

    /** Three shortcuts at most: a new one takes the place of the oldest. */
    fun pickShortcut(key: String) = copy(shortcuts = if (key in shortcuts) shortcuts - key else (shortcuts + key).takeLast(MAX_SHORTCUTS))

    companion object {
        const val MAX_SHORTCUTS = 3
        val DEFAULT_SHORTCUTS = listOf("cinema", "studio", "kids")

        /** Cards that a later version adds go to the end instead of disappearing. */
        fun parse(order: String?, hidden: String?, shortcuts: String?): HomeLayout {
            fun cards(s: String?) = s.orEmpty().split(',').mapNotNull { n -> HomeCard.entries.firstOrNull { it.name == n } }.distinct()
            val saved = cards(order)
            val all = (saved + (HomeCard.entries - saved.toSet())).toMutableList()
            // The places are shown near the top also to those who arranged the page before they came.
            for (c in listOf(HomeCard.HARAM, HomeCard.MOSQUE)) if (saved.isNotEmpty() && c !in saved) { all.remove(c); all.add(minOf(2, all.size), c) }
            // The teacher speaks before the hifz that it plans.
            if (saved.isNotEmpty() && HomeCard.TEACHER !in saved) { all.remove(HomeCard.TEACHER); all.add(all.indexOf(HomeCard.HIFZ), HomeCard.TEACHER) }
            return HomeLayout(all, cards(hidden).toSet(), shortcuts?.split(',')?.filter { it.isNotBlank() }?.take(MAX_SHORTCUTS) ?: DEFAULT_SHORTCUTS)
        }
    }
}

class HomeLayoutStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_home", Context.MODE_PRIVATE)
    private val _layout = MutableStateFlow(HomeLayout.parse(prefs.getString("order", null), prefs.getString("hidden", null), prefs.getString("shortcuts", null)))
    val layout: StateFlow<HomeLayout> = _layout.asStateFlow()

    fun update(change: (HomeLayout) -> HomeLayout) {
        val l = change(_layout.value)
        _layout.value = l
        prefs.edit().putString("order", l.order.joinToString(",") { it.name }).putString("hidden", l.hidden.joinToString(",") { it.name })
            .putString("shortcuts", l.shortcuts.joinToString(",")).apply()
    }

    /** The place where the user said that the saved city should stay. */
    var keepCityAt: String?
        get() = prefs.getString("keep_city_at", null)
        set(v) = prefs.edit().putString("keep_city_at", v).apply()

    companion object {
        @Volatile private var instance: HomeLayoutStore? = null
        fun get(context: Context): HomeLayoutStore = instance ?: synchronized(this) {
            instance ?: HomeLayoutStore(context.applicationContext).also { instance = it }
        }
    }
}
