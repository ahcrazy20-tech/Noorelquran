package com.example.stories

import android.content.Context
import com.example.data.quran.QuranTextStore
import com.example.data.quran.QuranVerse
import com.example.domain.ArabicText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One scene of a story: ayat that stand together in a surah. */
data class StoryPart(val title: String, val surah: Int, val from: Int, val to: Int)

data class Story(val key: String, val glyph: String, val name: String, val prophet: Boolean, val parts: List<StoryPart>) {
    val ayat: Int get() = parts.sumOf { it.to - it.from + 1 }
    fun verses(store: QuranTextStore): List<QuranVerse> = parts.flatMap { it.verses(store) }
}

fun StoryPart.verses(store: QuranTextStore): List<QuranVerse> = store.surah(surah).filter { it.ayah in from..to }

/**
 * The stories of the Quran, told only by its ayat and put in the order of the events. The titles
 * name what the ayat say and add nothing to them.
 */
object Stories {
    private fun p(title: String, surah: Int, from: Int, to: Int = from) = StoryPart(title, surah, from, to)
    private fun prophet(key: String, glyph: String, name: String, vararg parts: StoryPart) = Story(key, glyph, name, true, parts.toList())
    private fun tale(key: String, glyph: String, name: String, vararg parts: StoryPart) = Story(key, glyph, name, false, parts.toList())

    val all: List<Story> = listOf(
        prophet("adam", "🌱", "آدم عليه السلام",
            p("خلق الإنسان من طين", 15, 26, 29), p("خليفة في الأرض وسجود الملائكة", 2, 30, 34), p("إبليس يرفض السجود", 7, 11, 18),
            p("الشجرة والنزول إلى الأرض", 7, 19, 25), p("توبة آدم", 20, 115, 123), p("ابنا آدم", 5, 27, 31)),
        prophet("idris", "📖", "إدريس عليه السلام", p("مكانًا عليًّا", 19, 56, 57), p("من الصابرين", 21, 85, 86)),
        prophet("nuh", "🚢", "نوح عليه السلام",
            p("دعوة بالليل والنهار", 71, 1, 20), p("قومه يكذبونه", 26, 105, 118), p("صناعة السفينة", 11, 36, 41), p("الطوفان وابن نوح", 11, 42, 48), p("النجاة", 54, 9, 16)),
        prophet("hud", "🌬️", "هود عليه السلام", p("دعوته لعاد", 7, 65, 72), p("«إني توكلت على الله»", 11, 50, 57), p("الريح", 46, 21, 25), p("سبع ليال وثمانية أيام", 69, 6, 8)),
        prophet("salih", "🐪", "صالح عليه السلام", p("ناقة الله", 7, 73, 79), p("تسعة رهط يفسدون", 27, 45, 53), p("عقر الناقة والصيحة", 54, 23, 31)),
        prophet("ibrahim", "🔥", "إبراهيم عليه السلام",
            p("الكوكب والقمر والشمس", 6, 74, 83), p("حواره مع أبيه", 19, 41, 50), p("كسر الأصنام والنار", 21, 51, 70), p("مع الذي حاجّه في ربه", 2, 258),
            p("إحياء الطير", 2, 260), p("وادٍ غير ذي زرع", 14, 35, 41), p("الذبيح", 37, 99, 111), p("بناء البيت", 2, 125, 129), p("الضيوف المكرمون", 51, 24, 30)),
        prophet("lut", "🏚️", "لوط عليه السلام", p("ينهى قومه عن الفاحشة", 29, 28, 30), p("الملائكة في بيت لوط", 11, 77, 83), p("الصيحة", 15, 61, 75)),
        prophet("ismail", "🕋", "إسماعيل عليه السلام", p("عند البيت المحرم", 14, 37), p("«يا أبت افعل ما تؤمر»", 37, 101, 107), p("يرفع القواعد مع أبيه", 2, 127), p("صادق الوعد", 19, 54, 55)),
        prophet("ishaq", "🌿", "إسحاق ويعقوب عليهما السلام", p("البشرى", 11, 69, 73), p("نبيًّا من الصالحين", 37, 112, 113), p("أئمة يهدون", 21, 72, 73), p("وصية يعقوب", 2, 132, 133)),
        prophet("yusuf", "⭐", "يوسف عليه السلام",
            p("الرؤيا", 12, 4, 6), p("إخوته والجبّ", 12, 7, 18), p("إلى مصر", 12, 19, 22), p("امرأة العزيز", 12, 23, 35), p("في السجن", 12, 36, 42),
            p("رؤيا الملك", 12, 43, 57), p("إخوته يدخلون عليه", 12, 58, 87), p("«أنا يوسف»", 12, 88, 101)),
        prophet("shuayb", "⚖️", "شعيب عليه السلام", p("الكيل والميزان", 7, 85, 93), p("حواره مع قومه", 11, 84, 95), p("أصحاب الأيكة", 26, 176, 190)),
        prophet("ayyub", "💧", "أيوب عليه السلام", p("«أني مسني الضر»", 21, 83, 84), p("«إنا وجدناه صابرًا»", 38, 41, 44)),
        prophet("dhulkifl", "🤲", "ذو الكفل عليه السلام", p("من الصابرين", 21, 85, 86), p("من الأخيار", 38, 48)),
        prophet("musa", "🌊", "موسى عليه السلام",
            p("مولده واليمّ", 28, 3, 14), p("خروجه من المدينة", 28, 15, 21), p("في مدين", 28, 22, 28), p("النار والوادي المقدس", 20, 9, 36),
            p("مع فرعون والسحرة", 26, 10, 51), p("الآيات على آل فرعون", 7, 130, 136), p("انفلاق البحر", 26, 52, 68), p("ميقات ربه", 7, 142, 145),
            p("السامري والعجل", 20, 83, 98), p("البقرة", 2, 67, 73), p("الأرض المقدسة والتيه", 5, 20, 26), p("مع العبد الصالح", 18, 60, 82)),
        prophet("harun", "🤝", "هارون عليه السلام", p("وزيرًا لأخيه", 20, 29, 36), p("مع قومه في غيبة موسى", 20, 90, 94), p("نبيًّا رحمةً لموسى", 19, 51, 53)),
        prophet("dawud", "🏔️", "داود عليه السلام", p("طالوت وجالوت", 2, 246, 251), p("الجبال يسبحن معه", 38, 17, 20), p("الخصمان", 38, 21, 26), p("وألنّا له الحديد", 34, 10, 11)),
        prophet("sulayman", "🐜", "سليمان عليه السلام",
            p("وادي النمل", 27, 15, 19), p("الهدهد", 27, 20, 28), p("ملكة سبأ", 27, 29, 44), p("الحكم في الحرث", 21, 78, 82), p("ملكٌ لا ينبغي لأحد", 38, 30, 40), p("موته", 34, 12, 14)),
        prophet("ilyas", "🌄", "إلياس عليه السلام", p("«أتدعون بعلًا»", 37, 123, 132)),
        prophet("alyasa", "🌾", "اليسع عليه السلام", p("من الأخيار", 38, 48), p("فضّلنا على العالمين", 6, 86)),
        prophet("yunus", "🐋", "يونس عليه السلام", p("في بطن الحوت", 37, 139, 148), p("نداء الظلمات", 21, 87, 88), p("«ولا تكن كصاحب الحوت»", 68, 48, 50), p("قومه آمنوا", 10, 98)),
        prophet("zakariyya", "🕯️", "زكريا عليه السلام", p("في المحراب مع مريم", 3, 37, 41), p("نداء خفي", 19, 2, 11), p("«لا تذرني فردًا»", 21, 89, 90)),
        prophet("yahya", "🍃", "يحيى عليه السلام", p("البشرى به", 19, 7), p("«خذ الكتاب بقوة»", 19, 12, 15), p("سيدًا وحصورًا", 3, 39)),
        prophet("isa", "🌴", "عيسى عليه السلام",
            p("بشارة مريم", 3, 42, 47), p("عند جذع النخلة", 19, 16, 26), p("يتكلم في المهد", 19, 27, 36), p("معجزاته والحواريون", 3, 48, 54),
            p("المائدة", 5, 112, 115), p("«وما قتلوه وما صلبوه»", 4, 157, 158), p("«ما قلت لهم إلا ما أمرتني به»", 5, 116, 118)),
        prophet("muhammad", "🌙", "محمد ﷺ",
            p("اقرأ", 96, 1, 5), p("قم فأنذر", 74, 1, 7), p("ما ودّعك ربك", 93, 1, 11), p("الإسراء", 17, 1), p("«لقد رأى من آيات ربه الكبرى»", 53, 1, 18), p("الهجرة والغار", 9, 40),
            p("بدر", 8, 9, 12), p("الأحزاب", 33, 9, 13), p("الفتح", 48, 1, 3), p("دخول المسجد الحرام", 48, 27, 29), p("إذا جاء نصر الله", 110, 1, 3)),

        tale("kahf", "🏞️", "أصحاب الكهف", p("الفتية والكهف", 18, 9, 16), p("نومهم", 18, 17, 18), p("بعثهم", 18, 19, 21), p("كم لبثوا", 18, 22, 26)),
        tale("jannatayn", "🌳", "صاحب الجنتين", p("الجنتان والحوار", 18, 32, 41), p("بعد فوات الأوان", 18, 42, 44)),
        tale("dhulqarnayn", "🧱", "ذو القرنين", p("المغرب والمشرق", 18, 83, 91), p("يأجوج ومأجوج والسد", 18, 92, 98)),
        tale("maryam", "🌸", "مريم", p("نذر امرأة عمران", 3, 35, 37), p("اصطفاؤها", 3, 42, 44), p("مثلًا للذين آمنوا", 66, 12)),
        tale("luqman", "💬", "لقمان ووصاياه", p("وصيته لابنه", 31, 12, 19)),
        tale("qarun", "💰", "قارون", p("كنوزه وقومه", 28, 76, 79), p("الخسف", 28, 80, 82)),
        tale("saba", "🏝️", "سبأ", p("جنتان وسيل العرم", 34, 15, 19)),
        tale("ganna", "🌑", "أصحاب الجنة", p("أقسموا ليصرمنّها", 68, 17, 25), p("ندمهم", 68, 26, 33)),
        tale("ukhdud", "🔥", "أصحاب الأخدود", p("النار ذات الوقود", 85, 4, 10)),
        tale("yasin", "🏃", "أصحاب القرية", p("المرسلون", 36, 13, 19), p("رجل من أقصى المدينة", 36, 20, 29)),
        tale("fil", "🐘", "أصحاب الفيل", p("طير أبابيل", 105, 1, 5))
    )

    fun byKey(key: String): Story? = all.firstOrNull { it.key == key }

    fun search(query: String): List<Story> {
        val q = ArabicText.normalize(query)
        if (q.length < 2) return emptyList()
        return all.filter { s -> q in ArabicText.normalize(s.name) || s.parts.any { q in ArabicText.normalize(it.title) } }
    }
}

/** Which stories the user has finished. */
class StoriesStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_stories", Context.MODE_PRIVATE)
    private val _done = MutableStateFlow(prefs.getStringSet("done", null).orEmpty().toSet())
    val done: StateFlow<Set<String>> = _done.asStateFlow()

    fun toggle(key: String) {
        val now = _done.value.let { if (key in it) it - key else it + key }
        _done.value = now
        prefs.edit().putStringSet("done", now).apply()
    }

    fun finish(key: String) { if (key !in _done.value) toggle(key) }

    companion object {
        @Volatile private var instance: StoriesStore? = null
        fun get(context: Context): StoriesStore = instance ?: synchronized(this) { instance ?: StoriesStore(context.applicationContext).also { instance = it } }
    }
}
