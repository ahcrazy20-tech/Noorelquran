package com.example.domain

/** What the user asked the voice assistant to do. */
sealed interface VoiceCommand {
    data class PlaySurah(val surah: Int, val reciterId: String?, val fromAyah: Int?) : VoiceCommand
    data class OpenSurah(val surah: Int, val ayah: Int?) : VoiceCommand
    data class OpenPage(val page: Int) : VoiceCommand
    data class OpenJuz(val juz: Int) : VoiceCommand
    data object WhereDidIStop : VoiceCommand
    data object ContinueReading : VoiceCommand
    data object NextPrayer : VoiceCommand
    data object Pause : VoiceCommand
    data object Resume : VoiceCommand
    data object Stop : VoiceCommand
    data class SleepTimer(val minutes: Int) : VoiceCommand
    data object TafsirCurrent : VoiceCommand
    data class Adhkar(val evening: Boolean) : VoiceCommand
    data object Qibla : VoiceCommand
    data object HijriDate : VoiceCommand
    data class SearchMeaning(val query: String) : VoiceCommand
    data class SetReciter(val reciterId: String) : VoiceCommand
    data object SurahJourney : VoiceCommand
    data object CameraMushaf : VoiceCommand
    data class Unknown(val text: String) : VoiceCommand
}

/**
 * Rule-based Arabic (Egyptian and Modern Standard) command parser. Works offline; anything it
 * cannot place is returned as [VoiceCommand.Unknown] for the AI to interpret.
 */
class VoiceCommandParser(
    /** surah number to Arabic name, e.g. 18 to "الكهف". */
    surahNames: Map<Int, String>,
    /** reciter id to Arabic full name. */
    reciters: Map<String, String>
) {
    private val surahKeys: List<Pair<String, Int>> = surahNames.flatMap { (n, name) ->
        val norm = ArabicText.normalize(name)
        val bare = norm.removePrefix("ال")
        listOfNotNull(norm to n, if (bare.length >= 2 && bare != norm) bare to n else null)
    }.sortedByDescending { it.first.length }

    private val reciterKeys: List<Pair<String, String>> = reciters.flatMap { (id, name) ->
        val norm = ArabicText.normalize(name)
        val words = norm.split(' ')
        val tokens = words.filter { it.length >= 4 && it !in RECITER_STOP }
        val prefix = if (words.size >= 2 && words[0] == "عبد") listOf(words[0] + " " + words[1], words[0] + words[1]) else emptyList()
        (tokens + prefix).map { it to id } + (norm.replace(" ", "") to id)
    }.sortedByDescending { it.first.length }

    /** Short surah names (يس، طه) only count as a whole word. */
    private val shortSurahs: Map<String, Int> = surahNames.entries
        .associate { ArabicText.normalize(it.value) to it.key }
        .filterKeys { it.length in 2..3 }

    fun parse(raw: String): VoiceCommand {
        val numbers = numbersIn(raw)
        val t = " " + ArabicText.normalize(raw) + " "
        val compact = t.replace(" ", "")
        fun has(vararg words: String) = words.any { t.contains(it) }

        val surah = findSurah(t)
        val reciter = com.example.data.local.Reciters.namedIn(raw) ?: reciterKeys.firstOrNull { (key, _) -> if (key.contains(' ')) t.contains(key) else t.contains(" $key ") || compact.contains(key) && key.length >= 8 }?.second

        // Playback control first (short phrases).
        if (has("وقف التلاوه", "اوقف التلاوه", "اقفل الصوت", "ستوب", "اسكت") && surah == null) return VoiceCommand.Stop
        if (has("مؤقت", "نام بعد", "نوم بعد", "اقفل بعد", "وقف بعد") && numbers.isNotEmpty()) return VoiceCommand.SleepTimer(numbers.first().coerceIn(1, 180))
        if (has(" كمل التلاوه", " كمل الصوت", "استمر", "شغل تاني", "رجع الصوت") && surah == null) return VoiceCommand.Resume
        if (has("ايقاف مؤقت", " بوز ", "وقف شويه", "استني") && surah == null) return VoiceCommand.Pause

        if (has("فين وقفت", "وين وقفت", "اين توقفت", "اخر قراءه", "اخر مكان", "وقفت فين", "اخر ايه قريتها")) return VoiceCommand.WhereDidIStop
        if (has("كمل القراءه", "كمل من مكان", "كمل من حيث", "تابع القراءه", "افتح اخر")) return VoiceCommand.ContinueReading

        if (has("الصلاه الجايه", "الصلاه القادمه", "الصلاه الجاي", "امتي الاذان", "امتى الاذان", "متى الاذان", "مواقيت", "موعد الصلاه", "الاذان امتي", "الاذان امتى", "فاضل كام علي", "باقي كم علي", "كام علي الاذان")) return VoiceCommand.NextPrayer
        if (has("اذكار المساء", "ذكر المساء")) return VoiceCommand.Adhkar(evening = true)
        if (has("اذكار الصباح", "ذكر الصباح", "الاذكار")) return VoiceCommand.Adhkar(evening = false)
        if (has("القبله", "اتجاه الكعبه")) return VoiceCommand.Qibla
        if (has("هجري", "التاريخ الهجري", "الشهر العربي")) return VoiceCommand.HijriDate
        if (has("رحله", "قصه السوره", "اسباب النزول")) return VoiceCommand.SurahJourney
        if (has("الكاميرا", "كاميرا", "المصحف الورقي")) return VoiceCommand.CameraMushaf
        if (has("فسر", "تفسير", "معني الايه", "معنى الايه") && surah == null) return VoiceCommand.TafsirCurrent

        val searchIdx = listOf("دور علي ايات عن", "ابحث عن ايات عن", "ايات عن", "دور علي", "ابحث عن", "ابحث في القران عن")
            .firstNotNullOfOrNull { k -> t.indexOf(" $k ").takeIf { it >= 0 }?.let { it + k.length + 2 } }
        if (searchIdx != null && surah == null) {
            val q = t.substring(searchIdx.coerceAtMost(t.length)).trim()
            if (q.isNotBlank()) return VoiceCommand.SearchMeaning(q)
        }

        if (has("صفحه") && numbers.isNotEmpty()) return VoiceCommand.OpenPage(numbers.first().coerceIn(1, 604))
        if ((has(" جزء ", " الجزء ") || has("جزء عم", "جزء تبارك")) && surah == null) {
            if (has("جزء عم")) return VoiceCommand.OpenJuz(30)
            if (has("جزء تبارك")) return VoiceCommand.OpenJuz(29)
            juzWord(t)?.let { return VoiceCommand.OpenJuz(it) }
            if (numbers.isNotEmpty()) return VoiceCommand.OpenJuz(numbers.first().coerceIn(1, 30))
        }

        val wantsPlay = has("شغل", "شغلي", "اسمع", "سمعني", "اقرا لي", "اقرالي", "تلاوه", "بصوت", "شغّل")
        if (surah != null) {
            val ayah = numbers.firstOrNull { it > 0 }
            return if (wantsPlay || reciter != null) VoiceCommand.PlaySurah(surah, reciter, ayah)
            else VoiceCommand.OpenSurah(surah, ayah)
        }
        if (reciter != null) return VoiceCommand.SetReciter(reciter)
        if (has("وقف", "اوقف", "ايقاف")) return VoiceCommand.Stop
        if (has("كمل", "شغل")) return VoiceCommand.Resume
        return VoiceCommand.Unknown(raw.trim())
    }

    private fun findSurah(t: String): Int? {
        // Prefer an explicit "سوره X".
        val afterSurah = Regex(" سوره ([^ ]+(?: [^ ]+)?)").find(t)?.groupValues?.get(1)
        if (afterSurah != null) {
            surahKeys.firstOrNull { (k, _) -> afterSurah == k || afterSurah.startsWith("$k ") || afterSurah.startsWith(k) && k.length >= 3 }?.let { return it.second }
        }
        surahKeys.firstOrNull { (k, _) -> k.length >= 4 && t.contains(" $k ") }?.let { return it.second }
        return shortSurahs.entries.firstOrNull { t.contains(" ${it.key} ") }?.value
    }

    private fun juzWord(t: String): Int? {
        val ordinals = listOf(
            "الاول", "الثاني", "الثالث", "الرابع", "الخامس", "السادس", "السابع", "الثامن", "التاسع", "العاشر"
        )
        ordinals.forEachIndexed { i, w -> if (t.contains("الجزء $w ") || t.contains("جزء $w ")) return i + 1 }
        return null
    }

    companion object {
        private val RECITER_STOP = setOf("الصمد", "الرحمن", "راشد", "خليل", "صديق", "محمود", "محمد", "احمد", "سعود", "ماهر", "مشاري")
        private val WORD_NUMBERS = mapOf(
            "واحد" to 1, "اتنين" to 2, "اثنين" to 2, "تلاته" to 3, "ثلاثه" to 3, "اربعه" to 4, "خمسه" to 5,
            "سته" to 6, "سبعه" to 7, "تمانيه" to 8, "ثمانيه" to 8, "تسعه" to 9, "عشره" to 10, "عشر" to 10,
            "ربع ساعه" to 15, "عشرين" to 20, "تلاتين" to 30, "ثلاثين" to 30, "نص ساعه" to 30, "نصف ساعه" to 30,
            "اربعين" to 40, "خمسين" to 50, "ساعه" to 60, "ستين" to 60, "ساعتين" to 120
        )

        fun numbersIn(raw: String): List<Int> {
            val ascii = raw.map { c -> if (c in '٠'..'٩') ('0' + (c - '٠')) else if (c in '۰'..'۹') ('0' + (c - '۰')) else c }.joinToString("")
            val digits = Regex("\\d+").findAll(ascii).mapNotNull { it.value.toIntOrNull() }.toList()
            if (digits.isNotEmpty()) return digits
            val t = " " + ArabicText.normalize(raw) + " "
            return WORD_NUMBERS.entries.sortedByDescending { it.key.length }.firstOrNull { t.contains(" ${it.key} ") }?.let { listOf(it.value) } ?: emptyList()
        }
    }
}
