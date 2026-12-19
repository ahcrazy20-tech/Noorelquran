package com.example.deep

import android.content.Context
import com.example.data.local.QuranStaticCatalog
import com.example.data.prefs.TafsirSource
import com.example.data.quran.QuranTextStore
import com.example.domain.ArabicText
import com.example.library.AsbabStore
import com.example.library.HadithStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.ln

/** A numbered source the assistant may cite as [n]. Tapping an ayah source opens it in the mushaf. */
data class AiSource(
    val number: Int,
    val kind: Kind,
    val title: String,
    val text: String,
    val surah: Int = 0,
    val ayah: Int = 0
) {
    enum class Kind(val arabicName: String) { AYAH("آية"), TAFSIR("تفسير"), ASBAB("سبب نزول"), HADITH("حديث"), ENGINE("محرك المتشابهات") }
}

/** What the assistant is given before it answers. */
data class Grounding(
    val sources: List<AiSource>,
    /** A complete answer computed on the phone (no model needed), e.g. for mutashabihat. */
    val directAnswer: String? = null,
    /** The numbered sources as text for the model, or "" when there are none. */
    val contextBlock: String = ""
)

/**
 * Makes the assistant cite instead of invent: before a model writes anything, the question is
 * answered from the app's own verified data where possible (the mutashabihat engine), or the most
 * relevant ayat, tafsir, asbab al-nuzul and graded hadith are found on the phone and handed to the
 * model as numbered sources it must cite. After the answer, every quoted ayah ﴿…﴾ is checked
 * against the mushaf text.
 */
object GroundedAssistant {

    const val CITE_RULES = "\n- ستجد قبل السؤال \"المصادر\" مرقّمة: اعتمد عليها أولاً، واكتب رقم المصدر بين معقوفين بعد المعلومة مثل [١]." +
        "\n- لا تكتب نص آية بين ﴿ ﴾ إلا إذا كان منقولاً حرفياً من المصادر. وإن لم تكفِ المصادر فقل ذلك بوضوح."

    private val STOP = setOf(
        "ما", "ماذا", "هل", "كيف", "لماذا", "متي", "اين", "عن", "في", "من", "الي", "علي", "او", "ثم", "هو", "هي", "هذه", "هذا",
        "ذلك", "التي", "الذي", "اكثر", "اهم", "اعطني", "اريد", "اشرح", "وضح", "فسر", "تفسير", "معني", "ايه", "اية", "الايه",
        "ايات", "الايات", "القران", "القرآن", "الكريم", "سوره", "السوره", "سور", "عايز", "ممكن", "قل", "لي", "لو", "كل",
        "يعني", "شرح", "تكلم", "حديث", "احاديث", "عند", "بين", "مع", "انا", "انت", "نحن", "كان", "يكون", "ان", "لا", "لم", "بها", "به"
    )

    suspend fun prepare(context: Context, question: String, readingSurah: Int?, readingAyah: Int?): Grounding = withContext(Dispatchers.Default) {
        val q = ArabicText.normalize(question)
        val corpus = QuranCorpus.get(context)
        val explicit = parseRef(question)
        val ref = explicit ?: if (readingSurah != null && readingAyah != null) readingSurah to readingAyah else null

        // 1) Mutashabihat: answered exactly by the engine, no model guessing.
        if (q.contains("متشاب") || q.contains("تشابه") || q.contains("متشابه")) {
            val engine = MutashabihatEngine.get(context)
            val qWords = q.split(' ').toSet()
            val aboutThisAyah = explicit != null || listOf("هذه", "الحاليه", "دي", "ده", "هذي", "الايه").any { it in qWords }
            if (aboutThisAyah && ref != null) {
                val idx = corpus.indexOf(ref.first, ref.second)
                if (idx >= 0) return@withContext ayahSiblingsAnswer(corpus, engine, idx)
            }
            return@withContext topGroupsAnswer(corpus, engine)
        }

        // 2) Retrieval for everything else.
        val sources = ArrayList<AiSource>()
        fun add(kind: AiSource.Kind, title: String, text: String, s: Int = 0, a: Int = 0) {
            if (text.isBlank() || sources.size >= 8) return
            sources += AiSource(sources.size + 1, kind, title, text.trim().take(420), s, a)
        }
        val store = QuranTextStore.get(context)
        if (ref != null) {
            store.verse(ref.first, ref.second)?.let { v ->
                add(AiSource.Kind.AYAH, "${surahName(v.surah)} ${ArabicText.toArabicDigits(v.ayah.toString())}", "﴿${v.text}﴾", v.surah, v.ayah)
                val tafsir = withTimeoutOrNull(6_000) { store.tafsirForSurah(TafsirSource.MUYASSAR, v.surah)?.get(v.ayah) }
                if (!tafsir.isNullOrBlank()) add(AiSource.Kind.TAFSIR, "التفسير الميسر: ${surahName(v.surah)} ${ArabicText.toArabicDigits(v.ayah.toString())}", tafsir, v.surah, v.ayah)
                runCatching { AsbabStore.forAyah(context, v.surah, v.ayah) }.getOrNull()?.firstOrNull()?.let { s ->
                    add(AiSource.Kind.ASBAB, "أسباب النزول للواحدي (صحيح الإسناد)", s.occasions.joinToString(" • "), v.surah, v.ayah)
                }
                runCatching { HadithStore.forAyah(context, v.surah, v.ayah) }.getOrNull()?.take(2)?.forEach { h ->
                    add(AiSource.Kind.HADITH, "${h.book} ${h.number} — ${h.grade}", h.text, v.surah, v.ayah)
                }
            }
        }
        val related = searchAyat(corpus, q, exclude = ref, limit = if (ref != null) 3 else 5)
        related.forEach { i ->
            val v = corpus.verses[i]
            add(AiSource.Kind.AYAH, "${surahName(v.surah)} ${ArabicText.toArabicDigits(v.ayah.toString())}", "﴿${v.text}﴾", v.surah, v.ayah)
        }
        // Tafsir of the top related ayah when it is already on the phone.
        related.firstOrNull()?.let { i ->
            val v = corpus.verses[i]
            if (store.hasTafsirCached(TafsirSource.MUYASSAR, v.surah)) {
                store.tafsirForSurah(TafsirSource.MUYASSAR, v.surah)?.get(v.ayah)?.let {
                    add(AiSource.Kind.TAFSIR, "التفسير الميسر: ${surahName(v.surah)} ${ArabicText.toArabicDigits(v.ayah.toString())}", it, v.surah, v.ayah)
                }
            }
        }
        if (sources.isEmpty()) return@withContext Grounding(emptyList())
        val block = buildString {
            append("المصادر (من المصحف والتفسير والسنة المحفوظة في التطبيق):\n")
            sources.forEach { s -> append("[").append(ArabicText.toArabicDigits(s.number.toString())).append("] ").append(s.title).append(": ").append(s.text).append('\n') }
        }
        Grounding(sources, null, block.trim())
    }

    /** Ayat whose words best match the question's key words (rarer words weigh more). */
    private fun searchAyat(corpus: QuranCorpus, q: String, exclude: Pair<Int, Int>?, limit: Int): List<Int> {
        val keys = q.split(' ').map { stem(it) }.filter { it.length >= 3 && it !in STOP }.distinct().take(8)
        if (keys.isEmpty()) return emptyList()
        val df = keys.associateWith { k -> corpus.words.count { ws -> ws.any { stem(it).contains(k) } }.coerceAtLeast(1) }
        val scores = HashMap<Int, Double>()
        corpus.words.forEachIndexed { i, ws ->
            var s = 0.0
            for (k in keys) if (ws.any { stem(it).contains(k) }) s += ln(corpus.size.toDouble() / df.getValue(k))
            if (s > 0) scores[i] = s / (1 + ws.size / 40.0)
        }
        return scores.entries.asSequence()
            .filter { e -> exclude == null || corpus.verses[e.key].let { it.surah != exclude.first || it.ayah != exclude.second } }
            .sortedByDescending { it.value }.take(limit).map { it.key }.toList()
    }

    private fun stem(w: String): String {
        var s = w
        for (p in listOf("وال", "فال", "بال", "كال", "لل", "ال")) if (s.startsWith(p) && s.length - p.length >= 3) { s = s.substring(p.length); break }
        return s
    }

    private fun surahName(n: Int) = QuranStaticCatalog.allSurahs.firstOrNull { it.number == n }?.nameArabic ?: "سورة $n"

    /** "سورة البقرة آية ٢٥٥" / "البقرة 255" → (2, 255). Takes the question as typed. */
    fun parseRef(question: String): Pair<Int, Int>? {
        val digits = question.map { c -> if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")
        val normalized = ArabicText.normalize(question)
        val surah = QuranStaticCatalog.allSurahs
            .map { it to ArabicText.normalize(it.nameArabic) }
            .filter { (_, n) -> n.length >= 3 && normalized.contains(n) }
            .maxByOrNull { it.second.length }?.first ?: return null
        val number = Regex("(\\d{1,3})").findAll(digits).map { it.value.toInt() }.firstOrNull { it in 1..surah.ayahCount }
            ?: return null
        return surah.number to number
    }

    private fun ayahSiblingsAnswer(corpus: QuranCorpus, engine: MutashabihatEngine, idx: Int): Grounding {
        val v = corpus.verses[idx]
        val sibs = engine.siblings(idx, 8)
        val sources = ArrayList<AiSource>()
        sources += AiSource(1, AiSource.Kind.AYAH, "${surahName(v.surah)} ${ArabicText.toArabicDigits(v.ayah.toString())}", "﴿${v.text}﴾", v.surah, v.ayah)
        val text = buildString {
            append("### متشابهات ${surahName(v.surah)} ${ArabicText.toArabicDigits(v.ayah.toString())}\n")
            append("﴿${v.text}﴾ [١]\n\n")
            if (sibs.isEmpty()) {
                append("لا توجد آيات شديدة الشبه بهذه الآية في المصحف.")
            } else {
                append("الكلمات **المكتوبة بالخط العريض** هي اللي بتفرق عن الآية الأصلية:\n\n")
                sibs.forEach { s ->
                    val n = sources.size + 1
                    sources += AiSource(n, AiSource.Kind.AYAH, "${surahName(s.verse.surah)} ${ArabicText.toArabicDigits(s.verse.ayah.toString())}", "﴿${s.verse.text}﴾", s.verse.surah, s.verse.ayah)
                    val marked = corpus.tokens[s.verse.globalNumber - 1].mapIndexed { i, t -> if (s.siblingSame.getOrElse(i) { true }) t else "**$t**" }.joinToString(" ")
                    append("• **${surahName(s.verse.surah)} ${ArabicText.toArabicDigits(s.verse.ayah.toString())}**: ﴿$marked﴾ [${ArabicText.toArabicDigits(n.toString())}]\n")
                }
                append("\nنصيحة: اربط كل كلمة مختلفة بموضوع سورتها، وراجعها من «محرك المتشابهات» في القائمة.")
            }
        }
        return Grounding(sources, text)
    }

    private fun topGroupsAnswer(corpus: QuranCorpus, engine: MutashabihatEngine): Grounding {
        val groups = engine.groups().take(10)
        val sources = ArrayList<AiSource>()
        val text = buildString {
            append("### أكثر الآيات تشابهاً في القرآن الكريم\n")
            append("محسوبة الآن من نص المصحف نفسه على جهازك (كل عائلة آيات متطابقة أو شبه متطابقة):\n\n")
            groups.forEachIndexed { gi, g ->
                val head = g.members.first()
                val n = sources.size + 1
                sources += AiSource(n, AiSource.Kind.AYAH, "${surahName(head.surah)} ${ArabicText.toArabicDigits(head.ayah.toString())}", "﴿${head.text}﴾", head.surah, head.ayah)
                val places = g.members.take(8).joinToString("، ") { "${surahName(it.surah)} ${ArabicText.toArabicDigits(it.ayah.toString())}" } +
                    if (g.size > 8) " و${ArabicText.toArabicDigits((g.size - 8).toString())} غيرها" else ""
                append("${ArabicText.toArabicDigits((gi + 1).toString())}. ﴿${head.text.take(90)}${if (head.text.length > 90) "…" else ""}﴾ [${ArabicText.toArabicDigits(n.toString())}]\n")
                append("   تكررت **${ArabicText.toArabicDigits(g.size.toString())} مرات**: $places\n\n")
            }
            append("افتح «محرك المتشابهات» من القائمة لترى الفروق ملوّنة كلمة بكلمة وتتدرب عليها.")
        }
        return Grounding(sources, text)
    }

    @Volatile private var skeletons: List<String>? = null

    /**
     * Quotes written as ﴿…﴾ that are not in the mushaf (wording invented or mixed up). Short quotes
     * (fewer than 3 words) are not checked.
     */
    suspend fun unverifiedQuotes(context: Context, answer: String): List<String> = withContext(Dispatchers.Default) {
        val quotes = Regex("﴿([^﴾]{6,400})﴾").findAll(answer).map { it.groupValues[1].replace("*", "").trim() }.toList()
        if (quotes.isEmpty()) return@withContext emptyList()
        val corpus = QuranCorpus.get(context)
        val sk = skeletons ?: corpus.words.map { ws -> ws.joinToString(" ") { QuranCorpus.skeleton(it) } }.also { skeletons = it }
        quotes.filter { quote ->
            val words = ArabicText.normalize(quote).split(' ').filter { it.isNotBlank() }
            if (words.size < 3) return@filter false
            val needle = words.joinToString(" ") { QuranCorpus.skeleton(it) }
            val found = sk.indices.any { i ->
                sk[i].contains(needle) || (i + 1 < sk.size && (sk[i] + " " + sk[i + 1]).contains(needle))
            }
            !found
        }
    }
}
