package com.example.domain

/**
 * Rule-based tajweed colouring for the bundled Uthmani (Madani) text.
 *
 * The bundled script already encodes most rules in its marks: an explicit sukun (ۡ) means
 * izhar, a bare noon / open tanween (ࣰ ࣱ ࣲ) means ikhfa or idgham, the small meem (ۢ ۭ)
 * means iqlab, ۤ marks a long madd and ۟ a silent letter. This reads those marks; it does not
 * try to be a full tajweed engine.
 */
enum class TajweedRule(val arabicName: String, val argb: Long) {
    MADD("مدّ لازم/واجب/جائز", 0xFFE0412F),
    GHUNNAH("غُنّة", 0xFF2E9E44),
    IKHFA("إخفاء", 0xFFEF8A00),
    IDGHAM("إدغام", 0xFFA145C2),
    IQLAB("إقلاب", 0xFF0FA3D8),
    QALQALAH("قلقلة", 0xFF2F6FDE),
    SILENT("لا يُنطق", 0xFF8D8D8D)
}

data class TajweedSpan(val start: Int, val end: Int, val rule: TajweedRule)

object TajweedRules {

    private const val SUKUN = '\u06E1'
    private const val SUKUN_PLAIN = '\u0652'
    private const val SHADDA = '\u0651'
    private const val MADDA_HIGH = '\u06E4'
    private const val MADDA = '\u0653'
    private const val SILENT_ZERO = '\u06DF'
    private val OPEN_TANWEEN = setOf('\u08F0', '\u08F1', '\u08F2')
    private val SMALL_MEEM = setOf('\u06E2', '\u06ED')
    private val VOWELS = setOf('\u064E', '\u064F', '\u0650', '\u064B', '\u064C', '\u064D', '\u08F0', '\u08F1', '\u08F2')
    private val QALQALAH_LETTERS = setOf('ق', 'ط', 'ب', 'ج', 'د')
    private val IKHFA_LETTERS = setOf('ت', 'ث', 'ج', 'د', 'ذ', 'ز', 'س', 'ش', 'ص', 'ض', 'ط', 'ظ', 'ف', 'ق', 'ك')
    private val IDGHAM_LETTERS = setOf('ي', 'ی', 'ن', 'م', 'و', 'ل', 'ر')
    private val LONG_CARRIERS = setOf('ا', 'و', 'ي', 'ی', 'ى')

    private fun isMark(c: Char): Boolean {
        val code = c.code
        return code in 0x064B..0x065F || code == 0x0670 || code in 0x06D6..0x06ED || code in 0x08F0..0x08FF
    }

    private fun isLetter(c: Char): Boolean = !isMark(c) && c.code in 0x0621..0x06D3 && c != '\u0640'

    private class Cluster(val start: Int, val end: Int, val base: Char, val marks: String)

    private fun clusters(text: String): List<Cluster> {
        val out = mutableListOf<Cluster>()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            var j = i + 1
            while (j < text.length && isMark(text[j])) j++
            if (isLetter(c)) out += Cluster(i, j, c, text.substring(i + 1, j))
            i = j
        }
        return out
    }

    /** Returns non-overlapping spans, ordered by start. [isAyahEnd] enables qalqalah on the final letter. */
    fun spans(text: String, isAyahEnd: Boolean = true): List<TajweedSpan> {
        val cl = clusters(text)
        val out = mutableListOf<TajweedSpan>()
        // The last real letter of the text (for qalqalah when stopping at the ayah end).
        val lastLetterIndex = cl.indices.lastOrNull { cl[it].base !in LONG_CARRIERS || cl[it].marks.isNotEmpty() } ?: -1

        for ((k, c) in cl.withIndex()) {
            val next = nextPronounced(cl, k)
            val m = c.marks
            val isLast = isAyahEnd && k == lastLetterIndex
            val rule: TajweedRule? = when {
                SILENT_ZERO in m -> TajweedRule.SILENT
                // Stopping at the ayah end: the final qalqalah letter is bounced, whatever wasl marks it carries.
                isLast && c.base in QALQALAH_LETTERS && SHADDA !in m -> TajweedRule.QALQALAH
                MADDA_HIGH in m || MADDA in m -> TajweedRule.MADD
                m.any { it in SMALL_MEEM } -> TajweedRule.IQLAB
                (c.base == 'ن' || c.base == 'م') && SHADDA in m -> TajweedRule.GHUNNAH
                m.any { it in OPEN_TANWEEN } -> when {
                    next == null -> null
                    next.base in IKHFA_LETTERS -> TajweedRule.IKHFA
                    else -> TajweedRule.IDGHAM
                }
                c.base == 'ن' && m.none { it in VOWELS || it == SUKUN || it == SUKUN_PLAIN || it == SHADDA } && next != null -> when {
                    next.base in IKHFA_LETTERS -> TajweedRule.IKHFA
                    next.base in IDGHAM_LETTERS -> TajweedRule.IDGHAM
                    else -> null
                }
                c.base == 'م' && m.isEmpty() && next != null && next.base == 'ب' -> TajweedRule.IKHFA
                c.base in QALQALAH_LETTERS && (SUKUN in m || SUKUN_PLAIN in m) -> TajweedRule.QALQALAH
                // A consonant with no mark at all before a doubled letter is merged into it
                // (lam shamsiyyah, idgham mutajanisayn/mutamathilayn).
                m.isEmpty() && c.base !in LONG_CARRIERS && c.base != 'ٱ' && next != null && SHADDA in next.marks &&
                    next.start - c.end <= 1 -> if (c.base == 'م') TajweedRule.IDGHAM else TajweedRule.SILENT
                else -> null
            }
            if (rule != null) out += TajweedSpan(c.start, c.end, rule)
        }
        return out
    }

    /** The next cluster that is actually pronounced (skips silent alef / alef maksura carriers). */
    private fun nextPronounced(cl: List<Cluster>, k: Int): Cluster? {
        var n = k + 1
        while (n < cl.size) {
            val c = cl[n]
            val silentCarrier = (c.base == 'ا' || c.base == 'ى') && c.marks.isEmpty()
            if (!silentCarrier && SILENT_ZERO !in c.marks) return c
            n++
        }
        return null
    }
}
