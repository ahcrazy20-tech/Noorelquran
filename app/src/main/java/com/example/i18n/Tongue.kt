package com.example.i18n

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The languages of the interface. The app is written in Arabic; the others are read from a file. */
enum class Language(val code: String, val ownName: String, val rightToLeft: Boolean) {
    ARABIC("ar", "العربية", true),
    ENGLISH("en", "English", false)
}

/**
 * Says the app's own sentences in the chosen language. The Arabic sentence is the key, so a screen is written once.
 * What is not in the dictionary stays as it is, and the words of the Quran, the hadith and the duas are never touched.
 */
object Tongue {
    private const val PREFS = "noor_language"
    private const val KEY = "interface"

    var language by mutableStateOf(Language.ARABIC)
        private set

    val arabic: Boolean get() = language == Language.ARABIC

    fun load(context: Context) {
        val code = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        choose(Language.entries.firstOrNull { it.code == code } ?: Language.ARABIC)
        loaded = true
    }

    fun set(context: Context, to: Language) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, to.code).apply()
        choose(to)
    }

    internal fun choose(to: Language) {
        if (to != Language.ARABIC && dictionary?.code != to.code) dictionary = Dictionary.read(to.code)
        language = to
    }

    @Volatile internal var dictionary: Dictionary? = null
        private set

    /** The name of a surah alone, where "the Night" and "Surah al-Layl" would be the same word. */
    fun surah(number: Int, arabicName: String): String = if (arabic) arabicName else dictionary?.surahs?.getOrNull(number - 1) ?: arabicName

    @Volatile private var loaded = false

    /** For what lives outside the screens, such as notifications and widgets, and may start before them. */
    fun say(context: Context, text: String): String {
        if (!loaded) load(context.applicationContext)
        return say(text)
    }

    fun say(text: String): String = if (arabic) text else dictionary?.say(text) ?: text
}

fun say(text: String): String = Tongue.say(text)

class Dictionary(val code: String, words: Map<String, String>, val surahs: List<String>) {
    /** A sentence with places to fill: "سورة {} • آية {}". */
    private class Pattern(val parts: List<String>, val result: List<String>) {
        val weight = parts.sumOf { p -> p.count(::isArabicLetter) }

        /** What stands in the places, or null if [s] is another sentence. */
        fun fit(s: String): List<String>? {
            if (!s.startsWith(parts.first()) || !s.endsWith(parts.last()) || s.length < parts.sumOf { it.length }) return null
            val found = ArrayList<String>(parts.size)
            var at = parts.first().length
            val end = s.length - parts.last().length
            for (i in 1 until parts.size) {
                val next = if (i == parts.lastIndex) end else if (parts[i].isEmpty()) -1 else s.indexOf(parts[i], at)
                if (next < at || next > end) return null
                found += s.substring(at, next)
                at = next + parts[i].length
            }
            return found
        }
    }

    private val exact = HashMap<String, String>(words.size * 2)
    private val patterns: List<Pattern>
    private val longest: Int
    /** Sentences without a translation, collected in debug builds only so that a test can list them. */
    internal val unknown = LinkedHashSet<String>()

    private val told = object : LinkedHashMap<String, String>(512, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?) = size > 1500
    }

    init {
        val list = ArrayList<Pattern>()
        for ((a, b) in words) if ("{}" in a) list += Pattern(a.split("{}"), b.split("{}")) else exact[a] = b
        // The surest sentence first: the one that says the most by itself.
        patterns = list.filter { it.weight > 0 }.sortedByDescending { it.weight }
        // The names of surahs last, so that they never take the place of a sentence.
        com.example.data.local.QuranStaticCatalog.allSurahs.forEach { s -> surahs.getOrNull(s.number - 1)?.let { exact.putIfAbsent(s.nameArabic, it) } }
        longest = exact.keys.maxOfOrNull { k -> k.count { it == ' ' } + 1 } ?: 1
    }

    private val surahByName = com.example.data.local.QuranStaticCatalog.allSurahs.associate { it.nameArabic to surahs.getOrElse(it.number - 1) { _ -> it.nameArabic } }

    fun say(text: String): String {
        if (text.none { isArabicLetter(it) || it in '٠'..'٩' }) return text
        synchronized(told) { told[text] }?.let { return it }
        val out = find(text, 0)?.let { if (isArabicLetter(text.first())) it.replaceFirstChar(Char::uppercaseChar) else it }?.let(::one) ?: text.also(::missing)
        synchronized(told) { told[text] = out }
        return out
    }

    /** Remembers what stays Arabic, for the test. */
    private fun missing(s: String) {
        if (com.example.BuildConfig.DEBUG && !vowelled(s) && s.length < 240 && s.any(::isArabicLetter)) synchronized(unknown) { unknown += s.trim() }
    }

    /** null: not one of the app's sentences. */
    private fun find(raw: String, depth: Int): String? {
        val s = raw.trim()
        if (s.isEmpty()) return raw
        fun around(t: String) = raw.takeWhile { it.isWhitespace() } + t + raw.takeLastWhile { it.isWhitespace() }
        if (s.none(::isArabicLetter)) return around(digits(s))
        exact[s]?.let { return around(it) }
        TIME.matchEntire(s)?.let { return around(digits(it.groupValues[1]) + if (it.groupValues[2] == "ص") " AM" else " PM") }
        TIME.replace(s) { digits(it.groupValues[1]) + if (it.groupValues[2] == "ص") " AM" else " PM" }.let { if (it != s) return find(it, depth + 1)?.let(::around) }
        // Vowel marks belong to the Quran, the hadith and the duas.
        if (vowelled(s) && !s.contains('﴿')) return null
        if (depth > 6) return null
        // A sentence behind a sign or a number: "🎧 …", "٣. …".
        val lead = s.indexOfFirst(::isArabicLetter)
        // After a bare number the word is counted, "١٩ دقيقة", and "دقيقة" alone is "one minute".
        if (lead > 0 && !s.substring(0, lead).trimEnd().last().isDigit()) exact[s.substring(lead)]?.let { return around(digits(s.substring(0, lead)) + it) }
        for (p in patterns) {
            val places = p.fit(s) ?: continue
            fill(p, places, depth)?.let { return around(it) }
        }
        // Each line stands alone, so a line that begins with "Gemini" does not take the others with it.
        if ('\n' in s) s.split('\n').let { l -> l.map { find(it, depth + 1) }.let { said -> if (said.any { it != null }) return around(l.indices.joinToString("\n") { said[it] ?: l[it].also(::missing) }) } }
        if (lead > 0) find(s.substring(lead), depth + 1)?.let { return around(digits(s.substring(0, lead)) + it) }
        for (mark in JOINTS) if (mark in s) {
            val parts = s.split(mark)
            val said = parts.map { find(it, depth + 1) }
            // Beside a dot or on its own line each part stands alone. After a comma it may be in the middle of a tafsir, so all must be known.
            if (if (mark in SOFT) said.all { it != null } else said.any { it != null }) return around(parts.indices.joinToString(mark) { said[it] ?: parts[it].also(::missing) })
        }
        return words(s)?.let(::around)
    }

    private fun fill(p: Pattern, places: List<String>, depth: Int): String? {
        val said = places.mapIndexed { i, place ->
            val inner = place.trim()
            val surah = if (p.parts[i].trimEnd().endsWith("سورة")) surahByName[inner] else null
            when {
                place.isBlank() -> place
                surah != null -> place.replace(inner, surah)
                else -> find(place, depth + 1)?.also { if (p.weight <= WEAK && !vowelled(it) && '﴿' !in it && it.any(::isArabicLetter)) return null } ?: when {
                    '﴿' in p.parts[i] -> place
                    // "{} و{}" or "{} من {}" fits nearly everything, so nothing in it may stay Arabic, unless it is a name.
                    p.weight <= WEAK && NAMED.none { it in p.parts[i] } -> return null
                    // A short sentence fits too much. It is only believed when everything in it is known, or is a name.
                    p.weight < SURE && (place.length > NAME || vowelled(place)) -> return null
                    else -> place.also(::missing)
                }
            }
        }
        return buildString { p.result.forEachIndexed { i, part -> append(part); if (i < said.size) append(said[i]) } }
    }

    /** Every word must be known, from the longest run of words to the shortest. */
    private fun words(s: String): String? {
        val list = s.split(' ')
        if (list.size > 24) return null
        val out = ArrayList<String>()
        var i = 0
        while (i < list.size) {
            var n = minOf(longest, list.size - i)
            var hit: String? = null
            while (n > 0) {
                val run = list.subList(i, i + n).joinToString(" ")
                hit = if (run.none(::isArabicLetter)) digits(run) else exact[run] ?: run.trimEnd('،', ':', '.').takeIf { it != run }?.let { cut -> exact[cut]?.plus(digits(run.substring(cut.length))) }
                if (hit != null) break
                n--
            }
            out += hit ?: return null
            i += n
        }
        return out.joinToString(" ")
    }

    companion object {
        private const val SURE = 14
        private val ONE = Regex("(?<![\\d.,:/])1 (days|nights|hours|minutes|months|years|weeks|pages|surahs|prayers|times|chapters|scenes|people|ayat|adhkar)\\b")

        private val COUNTED = Regex("(\\d) one (minute|day|scene)\\b")

        /** "1 days" is "1 day", and "19 one minute" is "19 minutes". */
        internal fun one(s: String): String = COUNTED.replace(s, "$1 $2s").let { t -> if ("1 " !in t) t else ONE.replace(t) { "1 " + when (val n = it.groupValues[1]) { "ayat" -> "ayah"; "adhkar" -> "dhikr"; "people" -> "person"; else -> n.dropLast(1) } } }
        private const val WEAK = 5
        private val NAMED = listOf("بصوت", "ختمة", "الشيخ")
        private const val NAME = 34
        private val JOINTS = listOf(" • ", " — ", ": ", " - ", "، ")
        private val SOFT = setOf(": ", " - ", "، ")
        private val TIME = Regex("([٠-٩0-9]{1,2}:[٠-٩0-9]{2}) ?([صم])(?![\u0621-\u064A])")

        internal fun isArabicLetter(c: Char) = c in '\u0621'..'\u064A' || c in '\u0671'..'\u06D3'

        internal fun vowelled(s: String): Boolean {
            val marks = s.count { it in '\u064B'..'\u0650' || it == '\u0652' || it == '\u0670' || it in '\u06D6'..'\u06ED' }
            return marks > 3 && marks * 5 > s.count(::isArabicLetter)
        }

        internal fun digits(s: String): String = buildString(s.length) {
            for (c in s) append(when (c) { in '٠'..'٩' -> '0' + (c - '٠'); '٪' -> '%'; '٫' -> '.'; '،' -> ','; '؟' -> '?'; '؛' -> ';'; else -> c })
        }

        private fun lines(name: String) = Dictionary::class.java.getResourceAsStream("/noor/$name")?.bufferedReader()?.use { it.readLines() }.orEmpty()

        fun read(code: String): Dictionary {
            val words = LinkedHashMap<String, String>()
            lines("$code.tsv").forEach { l ->
                val t = l.indexOf('\t')
                if (t > 0) words[l.substring(0, t).replace("\\n", "\n")] = l.substring(t + 1).replace("\\n", "\n")
            }
            return Dictionary(code, words, lines("surahs_$code.txt").filter { it.isNotBlank() })
        }
    }
}
