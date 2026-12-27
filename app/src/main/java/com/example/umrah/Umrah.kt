package com.example.umrah

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Words said at a step, with where they are narrated. */
data class UmrahWords(val whenSaid: String, val text: String, val source: String)

/** One rite. [laps] is 7 for the tawaf, the sa'i and the pebbles of a jamrah day, which are counted. */
data class UmrahStep(
    val key: String,
    val glyph: String,
    val title: String,
    val summary: String,
    val points: List<String>,
    val words: List<UmrahWords> = emptyList(),
    val laps: Int = 0,
    /** What is counted: "شوط" by default. */
    val counted: String = "شوط"
)

/** A journey told rite by rite; the umrah and the hajj are the two there are. */
interface Rites {
    val prefs: String
    val name: String
    val intro: String
    val packing: List<String>
    val steps: List<UmrahStep>
    val doneTitle: String
    val doneWords: String
}

object Umrah : Rites {
    override val prefs = "noor_umrah"
    override val name = "العمرة"
    override val intro = "خطوة بخطوة من الإحرام لحد التحلل، بالأدعية ومصادرها، وعدّاد للطواف والسعي بيفضل محفوظ حتى لو قفلت البرنامج. وكله شغال من غير نت."
    override val doneTitle = "عمرة مقبولة وذنب مغفور"
    override val doneWords = "«العمرة إلى العمرة كفارة لما بينهما» متفق عليه"
    const val LAPS = 7
    const val TAWAF = "tawaf"
    const val SAI = "sai"

    private const val SAFA_DHIKR = "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ، لَهُ الْمُلْكُ وَلَهُ الْحَمْدُ وَهُوَ عَلَى كُلِّ شَيْءٍ قَدِيرٌ، " +
        "لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ، أَنْجَزَ وَعْدَهُ، وَنَصَرَ عَبْدَهُ، وَهَزَمَ الْأَحْزَابَ وَحْدَهُ"

    /** Things to have ready before travelling; ticked off on the first page. */
    override val packing = listOf(
        "الجواز والتأشيرة وتصريح العمرة", "ملابس الإحرام (إزار ورداء للرجل)", "صابون ومزيل عرق بدون ريحة", "شبشب مريح للطواف",
        "الأدوية وروشتاتها", "شاحن وباور بنك", "سداد الديون أو كتابتها", "تعلّم المناسك قبل السفر"
    )

    override val steps = listOf(
        UmrahStep(
            "ihram", "🤍", "الإحرام من الميقات", "نية الدخول في العمرة قبل ما تعدّي الميقات",
            listOf(
                "اغتسل واتنضّف، والرجل يتطيّب في بدنه قبل النية، مش في ملابس الإحرام.",
                "الرجل يلبس إزار ورداء، والمرأة تلبس ملابسها الساترة العادية من غير نقاب ولا قفازين.",
                "انوِ العمرة بقلبك وقول النسك، وبعدها ابدأ التلبية وكرّرها لحد ما تبدأ الطواف.",
                "في الطيارة البس الإحرام بدري، وانوِ لما يعلنوا محاذاة الميقات أو قبلها بشوية.",
                "المواقيت: ذو الحليفة لأهل المدينة، والجحفة (والناس بتحرم من رابغ) لمصر والشام والمغرب، وقرن المنازل لنجد، ويلملم لليمن، وذات عرق للعراق. واللي بيعدّي على ميقات غيره يحرم منه.",
                "بعد النية ممنوع: قص الشعر والأظافر، والطيب، والصيد، وعقد الزواج، والجماع ومقدماته. وللرجل: الملابس المفصّلة وتغطية الراس."
            ),
            listOf(
                UmrahWords("عند النية", "لَبَّيْكَ عُمْرَةً", "ثبت الإهلال بالنسك عن النبي ﷺ، رواه مسلم (١٢٣٢)"),
                UmrahWords("لو خايف عذر يمنعك", "اللَّهُمَّ مَحِلِّي حَيْثُ حَبَسْتَنِي", "حديث ضُباعة، متفق عليه"),
                UmrahWords("التلبية", "لَبَّيْكَ اللَّهُمَّ لَبَّيْكَ، لَبَّيْكَ لَا شَرِيكَ لَكَ لَبَّيْكَ، إِنَّ الْحَمْدَ وَالنِّعْمَةَ لَكَ وَالْمُلْكَ، لَا شَرِيكَ لَكَ", "متفق عليه")
            )
        ),
        UmrahStep(
            "haram", "🕌", "دخول المسجد الحرام", "ادخل برجلك اليمين، وعلى وضوء",
            listOf(
                "اتوضّى قبل الدخول، لأن الطواف محتاج طهارة عند جمهور العلماء.",
                "ادخل برجلك اليمين وقول دعاء دخول المسجد.",
                "روح لمكان الحجر الأسود عشان تبدأ منه الطواف."
            ),
            listOf(UmrahWords("عند الدخول", "اللَّهُمَّ افْتَحْ لِي أَبْوَابَ رَحْمَتِكَ", "رواه مسلم (٧١٣)"))
        ),
        UmrahStep(
            TAWAF, "🕋", "الطواف", "سبع أشواط، من الحجر الأسود للحجر الأسود",
            listOf(
                "خلّي الكعبة على شمالك طول الطواف، وطوف من برّه الحِجر (حِجر إسماعيل) لأنه من الكعبة.",
                "الرجل يكشف كتفه اليمين (الاضطباع)، ويسرّع خطوته في أول ٣ أشواط لو الدنيا مش زحمة (الرَّمَل).",
                "عند الحجر الأسود: قبّله أو المسه لو سهل، وإلا شاور عليه وكبّر. ما تزاحمش الناس.",
                "المس الركن اليماني بإيدك لو قدرت من غير تقبيل، ولو زحمة عدّي من غير ما تشاور.",
                "مفيش دعاء معيّن لكل شوط: ادعُ بأي حاجة، واقرأ قرآن واذكر ربنا.",
                "لو شكّيت في العدد، احسب الأقل وكمّل."
            ),
            listOf(
                UmrahWords("كل ما تحاذي الحجر الأسود", "اللَّهُ أَكْبَرُ", "رواه البخاري (١٦١٣)"),
                UmrahWords("بين الركن اليماني والحجر الأسود", "رَبَّنَا آتِنَا فِي الدُّنْيَا حَسَنَةً وَفِي الْآخِرَةِ حَسَنَةً وَقِنَا عَذَابَ النَّارِ", "البقرة ٢٠١ — والحديث رواه أبو داود (١٨٩٢)")
            ),
            laps = LAPS
        ),
        UmrahStep(
            "maqam", "🧎", "ركعتين عند المقام وزمزم", "غطّي كتفك وصلّي ركعتين",
            listOf(
                "بعد الطواف الرجل يغطّي كتفيه.",
                "صلّي ركعتين ورا مقام إبراهيم لو تيسّر، ولو زحمة ففي أي مكان في المسجد.",
                "اقرأ بعد الفاتحة «الكافرون» في الأولى و«الإخلاص» في التانية.",
                "بعدها اشرب من زمزم وادعُ باللي نفسك فيه."
            ),
            listOf(UmrahWords("وانت رايح للمقام", "وَاتَّخِذُوا مِن مَّقَامِ إِبْرَاهِيمَ مُصَلًّى", "البقرة ١٢٥ — رواه مسلم (١٢١٨)"))
        ),
        UmrahStep(
            SAI, "⛰️", "السعي بين الصفا والمروة", "سبع أشواط: تبدأ بالصفا وتخلص بالمروة",
            listOf(
                "من الصفا للمروة شوط، ومن المروة للصفا شوط تاني، فالسابع بيخلص عند المروة.",
                "على الصفا استقبل القبلة وارفع إيديك، وقول الذكر ٣ مرات وادعُ بينهم. وكرّر نفس الكلام على المروة.",
                "الرجل يجري بين العلمين الأخضرين لو قادر، والمرأة تمشي عادي.",
                "الطهارة مستحبة في السعي مش شرط، وتقدر ترتاح في النص لو تعبت."
            ),
            listOf(
                UmrahWords("لما تقرّب من الصفا أول مرة", "إِنَّ الصَّفَا وَالْمَرْوَةَ مِن شَعَائِرِ اللَّهِ — أَبْدَأُ بِمَا بَدَأَ اللَّهُ بِهِ", "البقرة ١٥٨ — رواه مسلم (١٢١٨)"),
                UmrahWords("على الصفا وعلى المروة: كبّر وبعدين قول ٣ مرات", SAFA_DHIKR, "رواه مسلم (١٢١٨)")
            ),
            laps = LAPS
        ),
        UmrahStep(
            "halq", "✂️", "الحلق أو التقصير", "وبكده تحللت من الإحرام",
            listOf(
                "الرجل يحلق شعره كله وده الأفضل، أو يقصّر من كل الراس.",
                "المرأة تقصّ من أطراف شعرها قد عقلة الصباع.",
                "بعدها كل اللي كان ممنوع بالإحرام بقى حلال، والعمرة تمّت."
            )
        )
    )
}

data class UmrahState(
    /** The step on screen; the number of steps means finished. */
    val step: Int = 0,
    val laps: Map<String, Int> = emptyMap(),
    val packed: Set<Int> = emptySet(),
    val started: Boolean = false
) {
    fun lapsOf(step: UmrahStep): Int = (laps[step.key] ?: 0).coerceIn(0, step.laps)
    fun finished(rites: Rites): Boolean = step >= rites.steps.size

    /** A counted step can only be left once its seven laps are done. */
    fun canLeave(s: UmrahStep): Boolean = lapsOf(s) >= s.laps
}

/** Where the pilgrim has got to. Kept on the phone, so a closed app never loses a lap. */
class UmrahStore private constructor(context: Context, val rites: Rites) {
    private val prefs = context.getSharedPreferences(rites.prefs, Context.MODE_PRIVATE)
    private val counters = rites.steps.filter { it.laps > 0 }.map { it.key }
    private val _state = MutableStateFlow(
        UmrahState(
            step = prefs.getInt("step", 0).coerceIn(0, rites.steps.size),
            laps = counters.associateWith { prefs.getInt(it, 0) },
            packed = prefs.getStringSet("packed", null).orEmpty().mapNotNull { it.toIntOrNull() }.toSet(),
            started = prefs.getBoolean("started", false)
        )
    )
    val state: StateFlow<UmrahState> = _state.asStateFlow()

    fun start() = save(UmrahState(started = true, packed = _state.value.packed))
    fun resume() = save(_state.value.copy(started = true))
    fun leave() = save(_state.value.copy(started = false))
    fun goTo(step: Int) = save(_state.value.copy(step = step.coerceIn(0, rites.steps.size)))
    fun lap(step: UmrahStep, delta: Int) = save(_state.value.let { it.copy(laps = it.laps + (step.key to (it.lapsOf(step) + delta).coerceIn(0, step.laps))) })
    fun togglePacked(i: Int) = save(_state.value.let { it.copy(packed = if (i in it.packed) it.packed - i else it.packed + i) })

    private fun save(s: UmrahState) {
        _state.value = s
        prefs.edit().putInt("step", s.step).apply { counters.forEach { putInt(it, s.laps[it] ?: 0) } }
            .putStringSet("packed", s.packed.map { it.toString() }.toSet()).putBoolean("started", s.started).apply()
    }

    companion object {
        @Volatile private var instance: UmrahStore? = null
        @Volatile private var hajj: UmrahStore? = null
        fun get(context: Context): UmrahStore = instance ?: synchronized(this) {
            instance ?: UmrahStore(context.applicationContext, Umrah).also { instance = it }
        }
        fun hajj(context: Context): UmrahStore = hajj ?: synchronized(this) {
            hajj ?: UmrahStore(context.applicationContext, Hajj).also { hajj = it }
        }
    }
}
