package com.example.data.local

import com.example.data.model.ReciterInfo
import com.example.data.remote.RecitationTimings
import com.example.domain.ArabicText

/**
 * Every reciter the app can play: the first ones in [QuranStaticCatalog] (timed word by word), and
 * more than two hundred recordings of the riwayah of Hafs from mp3quran.net, timed ayah by ayah.
 */
object Reciters {
    val main: List<ReciterInfo> get() = QuranStaticCatalog.worldReciters

    val more: List<ReciterInfo> by lazy {
        val lines = Reciters::class.java.getResourceAsStream("/noor/reciters.tsv")?.bufferedReader()?.use { it.readLines() }.orEmpty()
        lines.mapNotNull { line ->
            val p = line.split('\t')
            val read = p.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            if (p.size < 5) return@mapNotNull null
            ReciterInfo(
                id = "$PREFIX$read",
                nameArabic = p[1],
                titleArabic = "برواية حفص عن عاصم",
                style = p[2].removePrefix("المصحف "),
                country = "",
                surahAudioBaseUrl = "https://cdn.mp3quran.net/audio/${p[3]}",
                ayahAudioBaseUrl = "",
                qdcId = RecitationTimings.MP3QURAN + read,
                surahs = if (p[4] == "1-114") null else ranges(p[4])
            )
        }
    }

    val all: List<ReciterInfo> by lazy { main + more }

    private val byId by lazy { all.associateBy { it.id } }

    fun byId(id: String?): ReciterInfo? = byId[id]

    /** The folder of an mp3quran recording, for the address of its surahs. */
    fun folderOf(read: Int): String? = when (read) {
        MAHER -> "https://cdn.mp3quran.net/audio/maher-muaiqly/r1"
        AJMY -> "https://cdn.mp3quran.net/audio/ahmad-ajmi/r1"
        else -> byId["$PREFIX$read"]?.surahAudioBaseUrl
    }

    /** "عبد الله" and "عبدالله" are the same name. */
    private fun key(name: String) = ArabicText.normalize(name).replace(" ", "")

    fun search(query: String): List<ReciterInfo> {
        val words = ArabicText.normalize(query).split(' ').filter { it.isNotBlank() }
        if (words.isEmpty()) return all
        return all.filter { r -> key(r.nameArabic + r.style).let { k -> words.all { it in k } } }
    }

    private val fullNames by lazy { more.filter { it.style == "مرتل" }.map { key(it.nameArabic) to it.id }.sortedByDescending { it.first.length } }

    /** Last names that belong to one reciter only. */
    private val lastNames by lazy {
        more.filter { it.style == "مرتل" }.groupBy { ArabicText.normalize(it.nameArabic).substringAfterLast(' ') }
            .filter { (name, l) -> name.length >= 5 && l.size == 1 }.map { it.key to it.value.single().id }
    }

    /** The reciter whose whole name is said in [text]. */
    fun namedIn(text: String): String? = key(text).let { t -> fullNames.firstOrNull { it.first in t }?.second }

    fun lastNamedIn(text: String): String? = (" " + ArabicText.normalize(text) + " ").let { t -> lastNames.firstOrNull { " ${it.first} " in t }?.second }

    internal fun ranges(text: String): Set<Int> = text.split(',').flatMap { p ->
        val a = p.substringBefore('-').toInt()
        a..(p.substringAfter('-', "").toIntOrNull() ?: a)
    }.toSet()

    private const val PREFIX = "mq."
    private const val MAHER = 102
    private const val AJMY = 5
}
