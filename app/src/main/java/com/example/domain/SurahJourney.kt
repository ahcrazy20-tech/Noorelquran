package com.example.domain

import com.example.data.quran.QuranVerse
import org.json.JSONArray
import org.json.JSONObject

data class JourneyCause(val ayat: String, val story: String, val source: String)
data class JourneyTheme(val title: String, val from: Int, val to: Int, val summary: String)
data class JourneyPlace(val name: String, val note: String, val pin: QuranPlace?)
data class JourneyPerson(val name: String, val role: String, val ayat: String)
data class JourneyVirtue(val text: String, val source: String)

/** The interactive "journey with the surah" content (written by the AI once, then cached). */
data class SurahJourney(
    val surah: Int,
    val nameMeaning: String,
    val overview: String,
    val context: String,
    val asbab: List<JourneyCause>,
    val themes: List<JourneyTheme>,
    val places: List<JourneyPlace>,
    val people: List<JourneyPerson>,
    val lessons: List<String>,
    val virtues: List<JourneyVirtue>
) {
    companion object {
        private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
        private fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }.filter { it.isNotBlank() }

        fun parse(surah: Int, j: JSONObject) = SurahJourney(
            surah = surah,
            nameMeaning = j.optString("nameMeaning"),
            overview = j.optString("overview"),
            context = j.optString("context"),
            asbab = j.optJSONArray("asbab").objects().map { JourneyCause(it.optString("ayat"), it.optString("story"), it.optString("source")) }.filter { it.story.isNotBlank() },
            themes = j.optJSONArray("themes").objects().map { JourneyTheme(it.optString("title"), it.optInt("from", 1), it.optInt("to", it.optInt("from", 1)), it.optString("summary")) }
                .filter { it.title.isNotBlank() }.sortedBy { it.from },
            places = j.optJSONArray("places").objects().map { JourneyPlace(it.optString("name"), it.optString("note"), QuranPlaces.find(it.optString("name"))) }.filter { it.name.isNotBlank() },
            people = j.optJSONArray("people").objects().map { JourneyPerson(it.optString("name"), it.optString("role"), it.optString("ayat")) }.filter { it.name.isNotBlank() },
            lessons = j.optJSONArray("lessons").strings(),
            virtues = j.optJSONArray("virtues").objects().map { JourneyVirtue(it.optString("text"), it.optString("source")) }.filter { it.text.isNotBlank() }
        )
    }
}

data class QuranPlace(val name: String, val lat: Double, val lon: Double, val aliases: List<String> = emptyList())

/** Places mentioned in the Quran or its stories, for the journey map. */
object QuranPlaces {
    val all = listOf(
        QuranPlace("مكة المكرمة", 21.42, 39.83, listOf("مكة", "بكة", "البيت الحرام", "المسجد الحرام", "الكعبة", "أم القرى", "الصفا والمروة")),
        QuranPlace("المدينة المنورة", 24.47, 39.61, listOf("المدينة", "يثرب", "الخندق")),
        QuranPlace("المسجد الأقصى", 31.78, 35.24, listOf("بيت المقدس", "القدس", "الأقصى", "الأرض المقدسة", "فلسطين")),
        QuranPlace("مصر", 30.04, 31.24, listOf("أرض مصر", "فرعون", "النيل", "اليم")),
        QuranPlace("سيناء وجبل الطور", 28.54, 33.97, listOf("طور سيناء", "الطور", "سيناء", "الوادي المقدس", "طوى")),
        QuranPlace("مدين", 28.4, 35.0, listOf("أصحاب الأيكة")),
        QuranPlace("الحجر (ديار ثمود)", 26.8, 37.95, listOf("الحجر", "ثمود", "مدائن صالح")),
        QuranPlace("الأحقاف (ديار عاد)", 18.5, 50.0, listOf("الأحقاف", "عاد", "إرم")),
        QuranPlace("سبأ ومأرب", 15.46, 45.32, listOf("سبأ", "مأرب", "سيل العرم", "اليمن")),
        QuranPlace("قرى قوم لوط", 31.2, 35.5, listOf("سدوم", "المؤتفكة", "قوم لوط", "البحر الميت")),
        QuranPlace("بابل", 32.54, 44.42, listOf("هاروت وماروت", "العراق")),
        QuranPlace("نينوى", 36.36, 43.15, listOf("قوم يونس", "الموصل")),
        QuranPlace("جبل الجودي", 37.37, 42.35, listOf("الجودي", "سفينة نوح")),
        QuranPlace("الشام", 33.5, 36.3, listOf("بلاد الشام", "رحلة الصيف", "الروم")),
        QuranPlace("بدر", 23.78, 38.79, listOf("غزوة بدر", "يوم الفرقان")),
        QuranPlace("أحد", 24.5, 39.62, listOf("غزوة أحد")),
        QuranPlace("حنين", 21.5, 40.1, listOf("غزوة حنين")),
        QuranPlace("تبوك", 28.38, 36.57, listOf("غزوة تبوك", "العسرة")),
        QuranPlace("الحديبية", 21.44, 39.62, listOf("صلح الحديبية", "بيعة الرضوان")),
        QuranPlace("خيبر", 25.7, 39.29),
        QuranPlace("الطائف", 21.27, 40.42, listOf("القريتين")),
        QuranPlace("عرفات والمشعر الحرام", 21.35, 39.98, listOf("عرفات", "المشعر الحرام", "مزدلفة", "منى")),
        QuranPlace("غار ثور", 21.38, 39.85, listOf("الغار", "ثاني اثنين")),
        QuranPlace("غار حراء", 21.46, 39.86, listOf("حراء")),
        QuranPlace("الحبشة", 13.0, 39.5, listOf("النجاشي"))
    )

    fun find(name: String): QuranPlace? {
        val n = ArabicText.normalize(name)
        if (n.isBlank()) return null
        return all.firstOrNull { p -> (listOf(p.name) + p.aliases).any { a -> val k = ArabicText.normalize(a); k == n || n.contains(k) || k.contains(n) && n.length >= 3 } }
    }
}

data class TopicBranch(val title: String, val verses: List<QuranVerse>)
data class TopicGraph(val topic: String, val branches: List<TopicBranch>, val related: List<String>)

object QuranTopics {
    /** Starter topics for the topic map. */
    val starters = listOf(
        "التوحيد", "الصبر", "الرحمة", "التوبة", "الشكر", "الدعاء", "الرزق", "بر الوالدين",
        "الجنة", "النار", "يوم القيامة", "قصص الأنبياء", "العدل", "العلم", "الصلاة", "الأخلاق"
    )

    /** Offline fallback: each branch is a word family found by plain search. */
    private val offline = mapOf(
        "الصبر" to listOf("الصابرين", "واصبر", "صبروا", "صبر جميل"),
        "الرحمة" to listOf("الرحمن الرحيم", "رحمتي", "رحمه الله", "ارحم"),
        "التوبة" to listOf("التوابين", "توبوا", "تاب", "يغفر الذنوب"),
        "الشكر" to listOf("الشاكرين", "اشكروا", "شكرتم", "لئن شكرتم"),
        "الدعاء" to listOf("ادعوني", "ربنا اتنا", "دعوه الداع", "رب اغفر"),
        "الرزق" to listOf("يرزق من يشاء", "رزقكم", "الرزاق", "يبسط الرزق"),
        "بر الوالدين" to listOf("بالوالدين احسانا", "لوالديك", "اف", "والديه"),
        "الجنة" to listOf("جنات تجري", "الفردوس", "جنه عرضها", "نعيم"),
        "النار" to listOf("جهنم", "عذاب النار", "سعير", "الجحيم"),
        "يوم القيامة" to listOf("يوم القيامه", "الساعه", "الصور", "يوم الدين"),
        "التوحيد" to listOf("لا اله الا", "قل هو الله", "لا شريك", "الحي القيوم"),
        "العدل" to listOf("بالعدل", "القسط", "اعدلوا", "الميزان"),
        "العلم" to listOf("العلم", "اولوا الالباب", "يعلمون", "رب زدني"),
        "الصلاة" to listOf("اقيموا الصلاه", "الصلاه الوسطي", "خاشعون", "يقيمون الصلاه"),
        "الأخلاق" to listOf("خلق عظيم", "الكاظمين الغيظ", "قولوا للناس", "لا يسخر"),
        "قصص الأنبياء" to listOf("ابراهيم", "موسي", "يوسف", "نوح", "عيسي")
    )

    suspend fun offlineGraph(topic: String, search: suspend (String) -> List<QuranVerse>): TopicGraph {
        val terms = offline.entries.firstOrNull { ArabicText.normalize(it.key) == ArabicText.normalize(topic) }?.value ?: listOf(topic)
        val branches = terms.mapNotNull { t -> search(t).take(3).takeIf { it.isNotEmpty() }?.let { TopicBranch(t, it) } }
        return TopicGraph(topic, branches, starters.filter { it != topic }.shuffled().take(4))
    }
}
