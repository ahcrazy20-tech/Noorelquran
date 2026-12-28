package com.example.data.khatmah

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.util.TimeZone
import kotlin.math.ceil

enum class KhatmahKind(val arabicName: String, val verb: String) {
    READING("ختمة قراءة", "اقرأ"),
    LISTENING("ختمة استماع", "استمع إلى"),
    HIFZ("ختمة حفظ", "احفظ")
}

const val MUSHAF_PAGES = 604

/**
 * One khatmah. Pages are tracked individually (not just a counter), so reading out of order,
 * listening and memorising all count correctly and nothing is counted twice.
 */
data class Khatmah(
    val id: String,
    val title: String,
    val kind: KhatmahKind,
    val startDay: Long,
    val targetDay: Long,
    val pages: String = "0".repeat(MUSHAF_PAGES),
    /** epochDay to pages completed that day. */
    val log: Map<Long, Int> = emptyMap(),
    val finishedAt: Long? = null,
    val lastPage: Int = 0,
    /** Exact place to continue from (the last ayah read or heard), 0 when unknown. */
    val resumeSurah: Int = 0,
    val resumeAyah: Int = 0,
    val resumeAt: Long = 0L
) {
    val done: Int get() = pages.count { it == '1' }
    val remaining: Int get() = MUSHAF_PAGES - done
    val isFinished: Boolean get() = finishedAt != null
    fun hasPage(p: Int): Boolean = p in 1..MUSHAF_PAGES && pages[p - 1] == '1'

    /** First page not yet covered (where to continue). */
    val nextPage: Int get() = (pages.indexOf('0') + 1).takeIf { it > 0 } ?: MUSHAF_PAGES

    fun daysLeft(today: Long): Int = (targetDay - today + 1).coerceAtLeast(1).toInt()

    /** Today's target, recalculated every day from what is really left: catches up after a missed day, relaxes after reading extra. */
    fun todayTarget(today: Long): Int {
        val doneToday = log[today] ?: 0
        val leftAtStartOfToday = remaining + doneToday
        return ceil(leftAtStartOfToday.toDouble() / daysLeft(today)).toInt().coerceAtLeast(if (remaining > 0) 1 else 0)
    }

    fun doneToday(today: Long): Int = log[today] ?: 0

    /** Positive = pages ahead of the ideal straight-line plan, negative = behind. */
    fun aheadBy(today: Long): Int {
        val total = (targetDay - startDay + 1).coerceAtLeast(1)
        val elapsed = (today - startDay + 1).coerceIn(0, total)
        val expected = (MUSHAF_PAGES * elapsed / total).toInt()
        return done - expected
    }

    fun durationDays(): Int? = finishedAt?.let { (epochDayOf(it) - startDay + 1).toInt() }
}

fun epochDayOf(millis: Long, tz: TimeZone = TimeZone.getDefault()): Long =
    Math.floorDiv(millis + tz.getOffset(millis), 86_400_000L)

data class KhatmahHistoryStats(val finishedCount: Int, val fastestDays: Int?, val averageDays: Int?, val perYear: Double)

class KhatmahStore private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("noor_khatmat", Context.MODE_PRIVATE)
    private val _all = MutableStateFlow(load())
    val all: StateFlow<List<Khatmah>> = _all.asStateFlow()

    /** Set when a khatmah has just been completed, for the celebration screen. */
    private val _justFinished = MutableStateFlow<Khatmah?>(null)
    val justFinished: StateFlow<Khatmah?> = _justFinished.asStateFlow()
    fun consumeFinished() { _justFinished.value = null }

    val migrated: Boolean get() = prefs.getBoolean("migrated", false)
    fun setMigrated() = prefs.edit().putBoolean("migrated", true).apply()

    fun create(title: String, kind: KhatmahKind, days: Int, alreadyDonePages: Int = 0, now: Long = System.currentTimeMillis()): Khatmah {
        val today = epochDayOf(now)
        val pages = CharArray(MUSHAF_PAGES) { if (it < alreadyDonePages) '1' else '0' }.concatToString()
        val k = Khatmah(
            id = "k" + now.toString(36) + (0..999).random(),
            title = title.ifBlank { kind.arabicName },
            kind = kind,
            startDay = today,
            targetDay = today + days.coerceIn(1, 3650) - 1,
            pages = pages
        )
        save(_all.value + k)
        return k
    }

    fun delete(id: String) = save(_all.value.filterNot { it.id == id })

    fun setTargetDay(id: String, targetDay: Long) = save(_all.value.map { if (it.id == id) it.copy(targetDay = targetDay) else it })

    /** Marks [page] in every active khatmah of [kind]. */
    fun record(kind: KhatmahKind, page: Int, now: Long = System.currentTimeMillis()) {
        if (page !in 1..MUSHAF_PAGES) return
        val today = epochDayOf(now)
        var changed = false
        val next = _all.value.map { k ->
            if (k.kind != kind || k.isFinished || k.hasPage(page)) return@map k
            changed = true
            val chars = k.pages.toCharArray().also { it[page - 1] = '1' }
            var updated = k.copy(pages = chars.concatToString(), log = k.log + (today to (k.log[today] ?: 0) + 1), lastPage = page)
            if (updated.remaining == 0) {
                updated = updated.copy(finishedAt = now)
                _justFinished.value = updated
            }
            updated
        }
        if (changed) save(next)
    }

    /** Manual adjust: marks the next [count] uncovered pages. */
    fun advance(id: String, count: Int, now: Long = System.currentTimeMillis()) {
        undoSnapshot = _all.value.firstOrNull { it.id == id }
        repeat(count.coerceIn(1, MUSHAF_PAGES)) {
            val cur = _all.value.firstOrNull { it.id == id } ?: return
            if (cur.isFinished) return
            recordOne(cur, cur.nextPage, now)
        }
    }

    private fun recordOne(k: Khatmah, page: Int, now: Long) {
        val today = epochDayOf(now)
        if (k.hasPage(page)) return
        val chars = k.pages.toCharArray().also { it[page - 1] = '1' }
        var updated = k.copy(pages = chars.concatToString(), log = k.log + (today to (k.log[today] ?: 0) + 1), lastPage = page)
        if (updated.remaining == 0) {
            updated = updated.copy(finishedAt = now)
            _justFinished.value = updated
        }
        save(_all.value.map { if (it.id == k.id) updated else it })
    }

    /** Remembers the exact ayah reached in every active khatmah of [kind] (for "continue where I stopped"). */
    fun setResume(kind: KhatmahKind, surah: Int, ayah: Int, now: Long = System.currentTimeMillis()) {
        if (com.example.check.PhoneCheck.running) return
        var changed = false
        val next = _all.value.map { k ->
            if (k.kind != kind || k.isFinished || (k.resumeSurah == surah && k.resumeAyah == ayah)) k
            else { changed = true; k.copy(resumeSurah = surah, resumeAyah = ayah, resumeAt = now) }
        }
        if (changed) save(next)
    }

    /** The khatmah as it was before the last manual correction, for "undo". */
    private var undoSnapshot: Khatmah? = null
    val canUndo: Boolean get() = undoSnapshot != null

    fun undoLastCorrection(): Boolean {
        val snap = undoSnapshot ?: return false
        undoSnapshot = null
        save(_all.value.map { if (it.id == snap.id) snap else it })
        return true
    }

    /**
     * Manual correction: marks pages [from]..[to] as done (or not done). New pages count for today;
     * removed pages are taken off the most recent days first, so the daily log stays truthful.
     */
    fun setPages(id: String, from: Int, to: Int, done: Boolean, now: Long = System.currentTimeMillis()) {
        val k = _all.value.firstOrNull { it.id == id } ?: return
        val lo = minOf(from, to).coerceIn(1, MUSHAF_PAGES)
        val hi = maxOf(from, to).coerceIn(1, MUSHAF_PAGES)
        val chars = k.pages.toCharArray()
        var delta = 0
        for (p in lo..hi) {
            val was = chars[p - 1] == '1'
            if (was != done) { chars[p - 1] = if (done) '1' else '0'; delta += if (done) 1 else -1 }
        }
        if (delta == 0) return
        undoSnapshot = k
        val today = epochDayOf(now)
        val log = k.log.toMutableMap()
        if (delta > 0) log[today] = (log[today] ?: 0) + delta
        else {
            var left = -delta
            for (day in log.keys.sortedDescending()) {
                if (left == 0) break
                val take = minOf(left, log[day] ?: 0)
                log[day] = (log[day] ?: 0) - take
                left -= take
            }
            log.entries.removeAll { it.value <= 0 }
        }
        var updated = k.copy(pages = chars.concatToString(), log = log, lastPage = if (done) hi else k.lastPage)
        updated = when {
            updated.remaining == 0 && updated.finishedAt == null -> updated.copy(finishedAt = now).also { _justFinished.value = it }
            updated.remaining > 0 && updated.finishedAt != null -> updated.copy(finishedAt = null)
            else -> updated
        }
        save(_all.value.map { if (it.id == id) updated else it })
    }

    fun history(now: Long = System.currentTimeMillis()): KhatmahHistoryStats {
        val finished = _all.value.filter { it.isFinished }
        val durations = finished.mapNotNull { it.durationDays() }
        val firstStart = _all.value.minOfOrNull { it.startDay }
        val years = firstStart?.let { ((epochDayOf(now) - it + 1).coerceAtLeast(30)) / 365.0 } ?: 1.0
        return KhatmahHistoryStats(
            finishedCount = finished.size,
            fastestDays = durations.minOrNull(),
            averageDays = durations.takeIf { it.isNotEmpty() }?.average()?.toInt(),
            perYear = if (finished.isEmpty()) 0.0 else finished.size / years.coerceAtLeast(1.0 / 12)
        )
    }

    private fun save(list: List<Khatmah>) {
        _all.value = list
        val arr = JSONArray()
        list.forEach { k ->
            arr.put(JSONObject().apply {
                put("id", k.id); put("title", k.title); put("kind", k.kind.name)
                put("start", k.startDay); put("target", k.targetDay); put("pages", k.pages)
                put("last", k.lastPage)
                put("rs", k.resumeSurah); put("ra", k.resumeAyah); put("rt", k.resumeAt)
                k.finishedAt?.let { put("finished", it) }
                put("log", JSONObject().apply { k.log.entries.sortedBy { it.key }.takeLast(400).forEach { put(it.key.toString(), it.value) } })
            })
        }
        prefs.edit().putString("list", arr.toString()).apply()
    }

    private fun load(): List<Khatmah> {
        val arr = runCatching { JSONArray(prefs.getString("list", "[]")) }.getOrNull() ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            val logObj = o.optJSONObject("log")
            val log = logObj?.keys()?.asSequence()?.associate { it.toLong() to logObj.optInt(it) }.orEmpty()
            Khatmah(
                id = o.optString("id"),
                title = o.optString("title"),
                kind = KhatmahKind.entries.firstOrNull { it.name == o.optString("kind") } ?: KhatmahKind.READING,
                startDay = o.optLong("start"),
                targetDay = o.optLong("target"),
                pages = o.optString("pages").takeIf { it.length == MUSHAF_PAGES } ?: "0".repeat(MUSHAF_PAGES),
                log = log,
                finishedAt = if (o.has("finished")) o.optLong("finished") else null,
                lastPage = o.optInt("last"),
                resumeSurah = o.optInt("rs"),
                resumeAyah = o.optInt("ra"),
                resumeAt = o.optLong("rt")
            )
        }
    }

    companion object {
        @Volatile private var instance: KhatmahStore? = null
        fun get(context: Context): KhatmahStore = instance ?: synchronized(this) {
            instance ?: KhatmahStore(context.applicationContext).also { instance = it }
        }
    }
}
