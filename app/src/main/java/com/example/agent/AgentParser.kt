package com.example.agent

import com.example.daily.HifzOrder
import com.example.daily.QiyamAlarm
import com.example.daily.SalahStatus
import com.example.data.local.QuranStaticCatalog
import com.example.domain.ArabicText
import com.example.domain.Prayer
import com.example.domain.VoiceCommand
import com.example.domain.VoiceCommandParser
import com.example.ramadan.FastKind
import java.util.Calendar

/**
 * Understands everyday Egyptian and standard requests on the phone itself, with no key and no
 * internet. Anything it isn't sure about is left (an empty list) for the model.
 */
object AgentParser {
    private val voice by lazy {
        VoiceCommandParser(QuranStaticCatalog.allSurahs.associate { it.number to it.nameArabic }, QuranStaticCatalog.worldReciters.associate { it.id to it.nameArabic })
    }

    private val PRAYERS = listOf(
        Prayer.FAJR to listOf("الفجر", "الصبح"), Prayer.DHUHR to listOf("الظهر", "الضهر", "الجمعه"), Prayer.ASR to listOf("العصر"),
        Prayer.MAGHRIB to listOf("المغرب"), Prayer.ISHA to listOf("العشاء", "العشا")
    )
    private val WEEK = listOf(
        "سبت" to Calendar.SATURDAY, "حد" to Calendar.SUNDAY, "احد" to Calendar.SUNDAY, "اتنين" to Calendar.MONDAY, "اثنين" to Calendar.MONDAY, "تلات" to Calendar.TUESDAY,
        "ثلاثاء" to Calendar.TUESDAY, "اربع" to Calendar.WEDNESDAY, "اربعاء" to Calendar.WEDNESDAY, "خميس" to Calendar.THURSDAY, "جمعه" to Calendar.FRIDAY
    )
    private val QUESTION = listOf(" هل ", " ما ", " ماذا ", " ازاي ", " كيف ", " ليه ", " لماذا ", " امتي ", " متي ", " كام ", " حكم ", " فضل ", " اقترح ", " لو ", " لازم ", " ينفع ", " يجوز ")

    /** «إيه» is a question; «آية» written without its dots is not told apart once normalized. */
    private val WHAT = Regex("(^|\\s)[إا]يه(\\s|$)")

    fun parse(raw: String, isRamadan: Boolean = false): List<AgentAction> {
        val t = (" " + ArabicText.normalize(raw).trim() + " ").replace(" ما صليتش ", " ماصليتش ")
        if ('؟' in raw || '?' in raw || QUESTION.any { it in t } || WHAT.containsMatchIn(raw) || t.length > 220) return emptyList()
        fun has(vararg w: String) = w.any { it in t }
        val numbers = VoiceCommandParser.numbersIn(raw)
        val yesterday = has(" امبارح ", " البارحه ", " امس ")

        // «سجّل إني صليت العصر جماعة» — a wish or a reminder about a prayer is not a record of one.
        val prayers = PRAYERS.filter { (_, names) -> names.any { " $it " in t || " و$it " in t } }.map { it.first }
        val missed = has(" فاتتني ", " فاتني ", " مصلتش ", " ماصلتش ", " ما صليتش ", " مصليتش ", " ماصليتش ")
        if ((missed || has(" صليت ", " صلينا ")) && !has(" فكرني ", " نبهني ", " عايز ", " عاوز ", " تراويح ", " قيام ") && prayers.isNotEmpty()) {
            val status = when {
                missed -> SalahStatus.MISSED
                has(" جماعه ", " المسجد ", " الجامع ") -> SalahStatus.JAMAAH
                has(" قضاء ", " قضا ", " متاخر ", " متاخره ", " متاخرين ") -> SalahStatus.LATE
                else -> SalahStatus.ON_TIME
            }
            return prayers.map { AgentAction.LogPrayer(it, status, yesterday) }
        }

        if (has(" عليا ", " علي ", " عليه ") && has(" قضاء ", " قضا ", " صيام ", " صوم ") && has(" يوم ", " ايام ") && numbers.isNotEmpty() && !has(" صلا")) {
            return listOf(AgentAction.SetFastsOwed(numbers.first()))
        }
        if (has(" صمت ", " صايم ", " صائم ", " فطرت ", " افطرت ") && !has(" نبهني ", " فكرني ", " عايز ")) {
            val kind = when {
                has(" فطرت ", " افطرت ") -> if (isRamadan) FastKind.BROKEN else return emptyList()
                has(" قضاء ", " قضا ") -> FastKind.QADA
                isRamadan -> FastKind.RAMADAN
                else -> FastKind.SUNNAH
            }
            return listOf(AgentAction.LogFast(kind, yesterday))
        }

        val remind = has(" صحيني ", " نبهني ", " فكرني ", " ذكرني ", " منبه ", " تذكير ", " ايقظني ")
        val cancel = has(" الغي ", " الغ ", " شيل ", " اقفل ", " وقف ")
        if ((remind || cancel) && has("قيام", "تهجد", "الثلث الاخير", "قبل الفجر")) {
            return listOf(
                AgentAction.SetQiyamAlarm(
                    when {
                        cancel -> QiyamAlarm.OFF
                        has("قبل الفجر") -> QiyamAlarm.BEFORE_FAJR
                        has("نص الليل", "نصف الليل", "منتصف") -> QiyamAlarm.MIDNIGHT
                        else -> QiyamAlarm.LAST_THIRD
                    }
                )
            )
        }
        if (remind && has("قبل الصلاه", "قبل كل صلاه", "قبل الاذان", "قبل كل اذان") && numbers.isNotEmpty() && numbers.first() in 1..60) {
            return listOf(AgentAction.SetPrayerReminder(numbers.first()))
        }
        if (remind) {
            val surah = surahIn(raw)
            if (surah != null) {
                val days = WEEK.filter { (w, _) -> " ال$w " in t || " $w " in t || " وال$w " in t }.map { it.second }.toSet()
                val time = timeIn(raw, t)
                // Al-Kahf has its own day; for the rest a time is needed.
                return when {
                    time != null -> listOf(AgentAction.AddAppointment(surah, if (surah == 18 && days.isEmpty()) setOf(Calendar.FRIDAY) else days, time.first, time.second))
                    surah == 18 -> listOf(AgentAction.AddAppointment(18, setOf(Calendar.FRIDAY), 10, 0))
                    else -> emptyList()
                }
            }
        }

        if (has(" ختمه ", " الختمه ", " اختم ") && has(" يوم ", " ايام ", " شهر ", " اسبوع ", " اسابيع ", " شهرين ", " اسبوعين ")) {
            val n = numbers.firstOrNull()
            val days = when {
                has(" شهرين ") -> 60
                has(" اسبوعين ") -> 14
                has(" شهر ") -> 30 * (n ?: 1)
                has(" اسبوع ", " اسابيع ") -> 7 * (n ?: 1)
                else -> n ?: return emptyList()
            }
            if (days in 1..3650) return listOf(AgentAction.StartKhatmah(days))
        }
        if (has(" احفظ ", " خطه حفظ ", " خطه الحفظ ") && has(" صفحه ", " صفحتين ", " صفحات ")) {
            val halves = when {
                has(" نص صفحه ", " نصف صفحه ") -> 1
                has(" صفحه ونص ", " صفحه ونصف ") -> 3
                has(" صفحتين ") -> 4
                has(" صفحات ") -> 2 * (numbers.firstOrNull() ?: return emptyList())
                else -> 2
            }
            if (halves in 1..10) return listOf(AgentAction.StartHifz(halves, if (has(" البقره ", " اول المصحف ")) HifzOrder.FROM_BAQARAH else HifzOrder.FROM_AMMA))
        }

        if (has(" فيديو ")) {
            val surah = surahIn(raw) ?: return emptyList()
            val max = QuranStaticCatalog.allSurahs[surah - 1].ayahCount
            val from = numbers.getOrNull(0)?.takeIf { it in 1..max } ?: 1
            val to = numbers.getOrNull(1)?.takeIf { it in from..max } ?: if (numbers.isEmpty()) minOf(max, 5) else from
            return listOf(AgentAction.MakeVideo(surah, from, to))
        }
        if (listOf(" شغل ", " شغلي ", " سمعني ", " شغللي ").any { t.startsWith(it) }) {
            (voice.parse(raw) as? VoiceCommand.PlaySurah)?.let { return listOf(AgentAction.Play(it.surah, it.fromAyah ?: 1, it.reciterId)) }
        }
        if (listOf(" افتح ", " افتحلي ", " وديني ").any { t.startsWith(it) }) {
            val name = t.trim().substringAfter(' ').removePrefix("صفحه ").trim()
            AgentTools.PAGES.entries.firstOrNull { ArabicText.normalize(it.value) == name || ArabicText.normalize(it.value).removePrefix("ال") == name.removePrefix("ال") }
                ?.let { return listOf(AgentAction.Open(it.key, it.value)) }
        }
        return emptyList()
    }

    private fun surahIn(raw: String): Int? {
        val named = Regex("سور[ةه]\\s+(\\S+(?:\\s+\\S+)?)").find(raw)?.groupValues?.get(1)
        if (named == null) {
            val t = " " + ArabicText.normalize(raw) + " "
            return when { " الكهف " in t || " بالكهف " in t -> 18; " تبارك " in t || " بتبارك " in t -> 67; else -> null }
        }
        return (voice.parse("افتح سورة $named") as? VoiceCommand.OpenSurah)?.surah
    }

    /** "الساعة ٩ ونص بالليل" → 21:30. */
    internal fun timeIn(raw: String, t: String = " " + ArabicText.normalize(raw).trim() + " "): Pair<Int, Int>? {
        val latin = raw.map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("")
        val exact = Regex("(\\d{1,2}):(\\d{2})").find(latin)
        var h: Int
        var m = 0
        if (exact != null) { h = exact.groupValues[1].toInt(); m = exact.groupValues[2].toInt() }
        else {
            val after = latin.split(Regex("الساع[ةه]"), 2).getOrNull(1).orEmpty()
            h = when {
                after.isNotBlank() -> VoiceCommandParser.numbersIn(after).firstOrNull() ?: return null
                " قبل النوم " in t -> return 22 to 30
                " بعد الفجر " in t -> return 6 to 0
                else -> return null
            }
            if (" ونص " in t || " ونصف " in t) m = 30 else if (" وربع " in t) m = 15
        }
        val evening = listOf(" بالليل ", " مساء ", " المسا ", " المغرب ", " العصر ", " الضهر ", " الظهر ", " العشا ").any { it in t }
        val morning = listOf(" الصبح ", " صباحا ", " الفجر ").any { it in t }
        if (h !in 0..23 || m !in 0..59) return null
        if (h < 12 && evening) h += 12 else if (h == 12 && (morning || " بالليل " in t)) h = 0 else if (h in 1..5 && !morning && !evening) h += 12
        return h to m
    }
}
