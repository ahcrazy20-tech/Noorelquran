package com.example.ui.ramadan

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.ArabicText
import com.example.ramadan.Zakat
import com.example.ramadan.ZakatInput
import com.example.ui.daily.DailyPage
import com.example.ui.deep.Label
import com.example.ui.deep.Panel
import com.example.ui.deep.Title
import com.example.ui.screens.noorFieldColors
import com.example.ui.theme.LocalNoorPalette
import com.example.ui.theme.NoorPalette
import java.util.Locale

internal const val ZAKAT_PREFS = "noor_zakat"

private fun money(v: Double): String = ArabicText.toArabicDigits(String.format(Locale.US, "%,.0f", v)).replace(',', '٬')

/** Zakat on money and gold, and zakat al-fitr. Everything typed stays on the phone. */
@Composable
fun ZakatScreen() {
    val palette = LocalNoorPalette.current
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(ZAKAT_PREFS, Context.MODE_PRIVATE) }
    val fields = remember { mutableStateMapOf<String, String>().apply { prefs.all.forEach { (k, v) -> put(k, v.toString()) } } }
    fun n(k: String) = Zakat.number(fields[k].orEmpty())
    val set: (String, String) -> Unit = { k, v -> fields[k] = v; prefs.edit().putString(k, v).apply() }
    val input = ZakatInput(n("cash"), n("g24"), n("g21"), n("g18"), n("silver"), n("goods"), n("lent"), n("debts"), n("gold_price"), n("silver_price"))
    val r = Zakat.of(input)

    DailyPage(palette) {
        Panel(palette, Modifier.testTag("zakat_result"), highlighted = r.reached) {
            when {
                r.nisab == 0.0 -> {
                    Title("ابدأ بسعر الذهب", palette)
                    Label("اكتب سعر جرام الذهب عيار ٢٤ النهارده، لأن النصاب بيتحسب بيه.", palette)
                }
                !r.reached -> {
                    Title("مالك أقل من النصاب", palette)
                    Label("النصاب النهارده ${money(r.nisab)} (قيمة ٨٥ جرام ذهب عيار ٢٤)، ومجموع مالك ${money(r.total)}. مفيش زكاة واجبة.", palette)
                }
                else -> {
                    Label("زكاة مالك", palette)
                    Text(money(r.due), color = palette.accent, fontWeight = FontWeight.Bold, fontSize = 36.sp)
                    Label("ربع العُشر (٢٫٥٪) من ${money(r.total)}. النصاب ${money(r.nisab)}.", palette)
                }
            }
        }
        Panel(palette) {
            Title("الأسعار النهارده", palette)
            Pair2("gold_price", "جرام ذهب ٢٤", "silver_price", "جرام فضة", fields, palette, set)
        }
        Panel(palette) {
            Title("اللي عندك", palette)
            Pair2("cash", "فلوس (بنك وكاش)", "goods", "بضاعة للتجارة", fields, palette, set)
            Pair2("g24", "جرامات عيار ٢٤", "g21", "جرامات عيار ٢١", fields, palette, set)
            Pair2("g18", "جرامات عيار ١٨", "silver", "جرامات فضة", fields, palette, set)
            Pair2("lent", "ليك عند الناس", "debts", "عليك دلوقتي", fields, palette, set)
            Label("الزكاة على مال بلغ النصاب وعدّى عليه حول هجري كامل. ذهب الزينة اللي بيتلبس فيه خلاف بين العلماء، فاسأل دار الإفتاء عن حالتك.", palette, Modifier.padding(top = 8.dp))
        }
        Panel(palette) {
            Title("زكاة الفطر", palette)
            Pair2("people", "عدد الأفراد", "fitr", "قيمة الفرد", fields, palette, set)
            val total = n("people") * n("fitr")
            if (total > 0) Text("المجموع ${money(total)}", color = palette.accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(top = 6.dp))
            Label("صاع من طعام أهل البلد عن كل فرد، حوالي ٢٫٥ كيلو. القيمة بتعلنها دار الإفتاء كل سنة، وتتدفع قبل صلاة العيد.", palette, Modifier.padding(top = 6.dp))
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Pair2(k1: String, l1: String, k2: String, l2: String, fields: Map<String, String>, palette: NoorPalette, set: (String, String) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(k1 to l1, k2 to l2).forEach { (k, l) ->
            OutlinedTextField(
                value = fields[k].orEmpty(), onValueChange = { set(k, it.take(14)) }, label = { Text(l, maxLines = 1) }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal), colors = noorFieldColors(palette), modifier = Modifier.weight(1f).testTag("zakat_$k")
            )
        }
    }
}
