package com.example.ramadan

/** What a person owns, in the currency they type and in grams. */
data class ZakatInput(
    val cash: Double = 0.0, val gold24: Double = 0.0, val gold21: Double = 0.0, val gold18: Double = 0.0, val silver: Double = 0.0,
    val goods: Double = 0.0, val owedToMe: Double = 0.0, val debts: Double = 0.0,
    /** Price of a gram of pure (24k) gold and of silver today. */
    val goldPrice: Double = 0.0, val silverPrice: Double = 0.0
)

data class ZakatResult(val total: Double, val nisab: Double, val due: Double) {
    val reached: Boolean get() = nisab > 0 && total >= nisab
}

object Zakat {
    /** Twenty mithqals of pure gold. */
    const val NISAB_GOLD_GRAMS = 85.0
    const val RATE = 0.025

    fun of(i: ZakatInput): ZakatResult {
        val pure = i.gold24 + i.gold21 * 21 / 24 + i.gold18 * 18 / 24
        val total = (i.cash + pure * i.goldPrice + i.silver * i.silverPrice + i.goods + i.owedToMe - i.debts).coerceAtLeast(0.0)
        val nisab = NISAB_GOLD_GRAMS * i.goldPrice
        return ZakatResult(total, nisab, if (nisab > 0 && total >= nisab) total * RATE else 0.0)
    }

    /** Reads a number typed with Arabic or Latin digits. */
    fun number(text: String): Double = text.map { c ->
        when (c) { in '٠'..'٩' -> '0' + (c - '٠'); '٫' -> '.'; else -> c }
    }.filter { it.isDigit() || it == '.' }.joinToString("").toDoubleOrNull() ?: 0.0
}
