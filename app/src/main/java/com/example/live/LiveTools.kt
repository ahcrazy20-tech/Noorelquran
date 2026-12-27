package com.example.live

import android.content.Context
import com.example.agent.AgentAction
import com.example.agent.AgentTools
import com.example.agent.DayBrief
import com.example.data.local.QuranStaticCatalog
import com.example.data.quran.QuranTextStore
import org.json.JSONArray
import org.json.JSONObject

/** The parts of the app a call can reach. */
interface LiveHost {
    fun livePause()
    fun liveResume()
    fun liveStop()
    val liveReciting: Boolean
    fun liveRun(action: AgentAction)
    suspend fun liveTafsir(surah: Int, ayah: Int): Pair<String, String>?
    /** Today's prayer times and the next prayer in words, or null without a place. */
    fun livePrayers(): String?
}

/** Something to see during the call. */
sealed interface LiveCard {
    data class Ayah(val surah: Int, val ayah: Int, val text: String) : LiveCard
    /** Waits for the user's tap; the assistant cannot agree in the user's place. */
    data class Ask(val action: AgentAction) : LiveCard
    data class Done(val action: AgentAction) : LiveCard
}

/** What a function answered: words for the model, a card for the user, and what to do once the voice is silent. */
class LiveResult(val answer: JSONObject, val cards: List<LiveCard> = emptyList(), val after: AgentAction? = null, val hangUp: Boolean = false)

object LiveTools {
    const val RULES = """أنت "نور"، صوت تطبيق المصحف «نور المرتل»، في مكالمة صوتية مباشرة مع المستخدم.
- اتكلم بالعامية المصرية الدافئة، جمل قصيرة، زي صاحب فاهم. لو المستخدم كلمك بلهجة أو لغة تانية رد عليه بيها.
- مهم جداً: ممنوع تتلو القرآن بصوتك أو تنطق نص آية حتى لو طلب منك. لما تحتاج آية استدعِ show_ayah فتظهر مكتوبة على الشاشة، ولما يحب يسمعها استدعِ play_surah فيقرأها قارئ حقيقي. قول اسم السورة ورقم الآية ومعناها بس.
- أي رقم آية أو معلومة عن نص القرآن لازم تتأكد منه بـ find_ayat أو show_ayah قبل ما تقوله. التفسير من get_tafsir وانسبه للمصدر اللي يرجع لك.
- مواقيت الصلاة من prayer_times فقط، وحال يومه من my_day فقط. متخمّنش.
- لو سأل عن حديث ومش متأكد من لفظه أو درجته قول كده صراحة. في الفتوى والمسائل الخلافية وضّح باختصار إن فيه أقوال وانصحه يسأل أهل العلم.
- لو طلب تنفيذ حاجة استدعِ الدالة المناسبة. اللي بيرجع waiting_for_tap مستني لمسة من المستخدم على زر «نفّذ» في الشاشة، فقوله يلمسه ومتقولش إنه اتنفذ.
- لما تشغّل تلاوة قول كلمة واحدة زي «اتفضل» واسكت، التلاوة هتبدأ بعد ما تسكت.
- لو قال سلام أو كفاية أو اقفل، ودّعه بجملة واستدعِ end_call."""

    private fun fn(name: String, description: String, required: List<String>, vararg props: Pair<String, JSONObject>) = JSONObject()
        .put("name", name).put("description", description)
        .put("parameters", JSONObject().put("type", "object").put("properties", JSONObject().apply { props.forEach { put(it.first, it.second) } }).put("required", JSONArray(required)))

    private fun p(type: String, d: String) = JSONObject().put("type", type).put("description", d)

    fun declarations(): JSONArray = AgentTools.declarations().apply {
        put(fn("show_ayah", "Show one or more consecutive ayat, written, on the user's screen. Returns their exact text", listOf("surah", "ayah"),
            "surah" to p("integer", "Surah number 1-114"), "ayah" to p("integer", "First ayah"), "to" to p("integer", "Last ayah, at most 5 ayat")))
        put(fn("find_ayat", "Search the text of the Quran for words. Returns surah, ayah and text", listOf("words"), "words" to p("string", "A word or phrase as written in the Quran, in Arabic")))
        put(fn("get_tafsir", "The tafsir of an ayah from the user's tafsir book", listOf("surah", "ayah"), "surah" to p("integer", "Surah number"), "ayah" to p("integer", "Ayah number")))
        put(fn("prayer_times", "Today's prayer times where the user is, and the time left to the next prayer", emptyList()))
        put(fn("my_day", "What the user prayed, read and memorised today and what is left", emptyList()))
        put(fn("recitation", "Pause, continue or stop the recitation that was played", listOf("do"), "do" to p("string", "What to do").put("enum", JSONArray(listOf("PAUSE", "CONTINUE", "STOP")))))
        put(fn("end_call", "End this call after saying goodbye", emptyList()))
    }

    private fun ok(vararg p: Pair<String, Any?>) = JSONObject().put("result", "ok").apply { p.forEach { put(it.first, it.second) } }
    private fun no(why: String) = LiveResult(JSONObject().put("error", why))

    suspend fun run(context: Context, host: LiveHost, name: String, a: JSONObject, knowsMyDay: Boolean): LiveResult {
        val store = QuranTextStore.get(context)
        store.ensureLoaded()
        fun nameOf(s: Int) = QuranStaticCatalog.allSurahs[s - 1].nameArabic
        when (name) {
            "show_ayah" -> {
                val s = a.optInt("surah")
                val from = a.optInt("ayah")
                val first = store.verse(s, from) ?: return no("There is no such ayah")
                val to = a.optInt("to", from).coerceIn(from, from + 4)
                val shown = listOf(first) + (from + 1..to).mapNotNull { store.verse(s, it) }
                return LiveResult(
                    ok("surah" to nameOf(s), "note" to "They are on the screen now. Do not read them aloud.", "ayat" to JSONArray(shown.map { JSONObject().put("ayah", it.ayah).put("text", it.text) })),
                    shown.map { LiveCard.Ayah(it.surah, it.ayah, it.text) }
                )
            }
            "find_ayat" -> {
                val hits = store.search(a.optString("words"), 200)
                return LiveResult(ok("count" to hits.size, "ayat" to JSONArray(hits.take(8).map { JSONObject().put("surah", it.surah).put("surah_name", nameOf(it.surah)).put("ayah", it.ayah).put("text", it.text) })))
            }
            "get_tafsir" -> {
                val s = a.optInt("surah"); val n = a.optInt("ayah")
                val v = store.verse(s, n) ?: return no("There is no such ayah")
                val (book, text) = host.liveTafsir(s, n) ?: return no("The tafsir is not on the phone and could not be fetched")
                return LiveResult(ok("book" to book, "tafsir" to text.take(3000)), listOf(LiveCard.Ayah(s, n, v.text)))
            }
            "prayer_times" -> return host.livePrayers()?.let { LiveResult(ok("times" to it)) } ?: no("The user has not set a place yet: the prayer page asks for it")
            "my_day" -> return if (knowsMyDay) LiveResult(ok("day" to DayBrief.text(context))) else no("The user has not allowed this. It is the switch «نور يعرف يومي» on the first page of the call")
            "recitation" -> {
                when (a.optString("do")) { "PAUSE" -> host.livePause(); "CONTINUE" -> host.liveResume(); "STOP" -> host.liveStop(); else -> return no("Unknown") }
                return LiveResult(ok())
            }
            "end_call" -> return LiveResult(ok(), hangUp = true)
        }
        val action = AgentTools.fromCall(name, a) ?: return no("The values make no sense, ask the user again")
        return when {
            action.needsYes -> LiveResult(JSONObject().put("result", "waiting_for_tap").put("shown", action.summary), listOf(LiveCard.Ask(action)))
            // The recitation and other pages wait until the assistant has finished its sentence.
            action is AgentAction.SleepTimer -> { host.liveRun(action); LiveResult(ok(), listOf(LiveCard.Done(action))) }
            else -> LiveResult(ok("note" to "It starts as soon as you are silent"), listOf(LiveCard.Done(action)), after = action)
        }
    }
}
