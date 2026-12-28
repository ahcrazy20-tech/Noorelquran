package com.example.check

import java.util.Locale

enum class Grade { GOOD, FAIR, BAD }

/** One thing wrong with one page. [weight] puts the worst first. */
data class Trouble(val title: String, val what: String, val weight: Float)

/** What the numbers mean, in the app's words, and the text that is sent. */
object CheckReport {
    const val STILL = "still"
    private const val THERMAL_MODERATE = 2

    private fun f(x: Float) = String.format(Locale.US, "%.1f", x)

    /** The screen alone: what is above it is the page's own doing. */
    private fun screenOnly(r: CheckRecord): Int? = r.results.firstOrNull { it.key == STILL }?.milliAmps

    /** The pictures the scene means to draw: films thirty a second, the rest sixty, and half of that on a hot or saving phone. */
    internal fun aim(r: StepResult, saving: Boolean): Float = if (r.key == "story" || saving || r.thermal >= THERMAL_MODERATE) 30f else 60f

    fun troubles(record: CheckRecord): List<Trouble> {
        val out = ArrayList<Trouble>()
        val still = screenOnly(record)
        var before = record.facts.temp
        for (r in record.results) {
            fun add(what: String, weight: Float) { out += Trouble(r.title, what, weight) }
            if (r.open.worst >= 300) add("بتقف ${r.open.worst} مللي ثانية وهي بتفتح", r.open.worst / 100f)
            val s = r.scene
            if (s != null) {
                val aim = aim(r, record.facts.powerSave)
                if (s.perSecond < aim * 0.8f) add("بترسم ${s.perSecond.toInt()} صورة في الثانية بدل ${aim.toInt()}", (aim - s.perSecond) / aim * 12f)
                if (s.readyMs >= 4_000) add("بتجهز في ${s.readyMs / 1000} ثانية", s.readyMs / 2000f)
            }
            if (r.moving.count >= 30 && r.moving.latePercent >= 15f) add("${r.moving.latePercent.toInt()}٪ من الحركة بتتأخر", r.moving.latePercent / 5f)
            else if (r.moving.hitches >= 3) add("وقفت ${r.moving.hitches} مرات وهي بتتحرك", r.moving.hitches.toFloat())
            r.restPerSecond?.let { if (it >= 8f) add("بترسم ${it.toInt()} صورة في الثانية وهي ساكنة", it / 8f) }
            if (still != null && r.milliAmps != null && r.key != STILL && r.milliAmps - still >= 400) add("بتسحب ${r.milliAmps - still} مللي أمبير فوق الشاشة", (r.milliAmps - still) / 100f)
            val was = before
            if (r.long && was != null && r.temp != null && r.temp - was >= 1.5f) add("سخّنت الموبايل ${f(r.temp - was)} درجة", (r.temp - was) * 3f)
            if (r.temp != null) before = r.temp
            if (r.heard == false) add("التلاوة مشتغلتش، غالباً من النت", 0.5f)
        }
        return out.sortedByDescending { it.weight }
    }

    /** null: the check ended before anything moved. */
    fun smooth(record: CheckRecord): Grade? {
        val moved = record.results.filter { it.moving.count >= 10 }
        if (moved.isEmpty()) return null
        val all = moved.sumOf { it.moving.count }.coerceAtLeast(1)
        val late = moved.sumOf { it.moving.late } * 100f / all
        val scenes = record.results.filter { r -> r.scene != null && r.scene.perSecond < aim(r, record.facts.powerSave) * 0.8f }.size
        val bad = record.results.count { it.moving.hitches >= 3 || it.open.worst >= 700 }
        return if (late < 5f && scenes == 0 && bad <= 1) Grade.GOOD else if (late < 15f && scenes <= 1 && bad <= 5) Grade.FAIR else Grade.BAD
    }

    fun heat(record: CheckRecord): Grade? {
        val end = record.facts.tempEnd ?: return null
        val rise = end - (record.facts.temp ?: return null)
        val worst = record.results.maxOfOrNull { it.thermal } ?: 0
        return if (worst >= 3 || end >= 42f) Grade.BAD else if (worst >= THERMAL_MODERATE || end >= 39f || rise >= 6f) Grade.FAIR else Grade.GOOD
    }

    /** Reading with the sheikh is what the app is used for, so its hour is the one that is told. */
    fun batteryPerHour(record: CheckRecord): Float? {
        val r = record.results.firstOrNull { it.key == "MUSHAF" && it.voice } ?: return null
        val ma = r.milliAmps ?: return null
        return record.facts.capacityMah?.let { ma * 100f / it }
    }

    fun battery(record: CheckRecord): Grade? = batteryPerHour(record)?.let { if (it < 9f) Grade.GOOD else if (it < 14f) Grade.FAIR else Grade.BAD }

    /** The whole of it as text: a few lines for a person, then a line for every page with all its numbers. */
    fun text(record: CheckRecord): String = buildString {
        val p = record.facts
        appendLine("تقرير «افحص موبايلي» — نور المرتل ${p.app}")
        appendLine("${p.model} • Android ${p.android} • ${p.chip} • ${p.screen} ${p.hz}Hz • RAM ${p.ramMb}MB")
        appendLine("battery ${p.battery}%>${p.batteryEnd}% cap ${p.capacityMah ?: "?"}mAh • temp ${p.temp ?: "?"}>${p.tempEnd ?: "?"}C • charging ${p.charging} • saver ${p.powerSave} • light ${p.brightness ?: "?"}/255")
        appendLine("end: ${record.end ?: "CLOSED"}" + (record.reached?.let { " at $it" } ?: "") + " • smooth ${smooth(record) ?: "?"} • heat ${heat(record) ?: "?"} • battery ${battery(record) ?: "?"}" + (batteryPerHour(record)?.let { " ${f(it)}%/h" } ?: ""))
        val t = troubles(record)
        if (t.isNotEmpty()) { appendLine(); t.take(12).forEach { appendLine("- ${it.title}: ${it.what}") } }
        appendLine()
        appendLine("f=pictures late% p95/worst ms h=hitches")
        for (r in record.results) appendLine(line(r))
    }.trimEnd()

    internal fun line(r: StepResult): String = buildString {
        fun s(x: FrameStats) = "f${x.count} ${f(x.latePercent)}% ${x.p95}/${x.worst} h${x.hitches}"
        append(r.key); if (r.voice) append("+voice")
        append(" | open ${s(r.open)} | move ${s(r.moving)}")
        r.restPerSecond?.let { append(" | rest ${f(it)}/s") }
        r.scene?.let { append(" | 3d ${f(it.perSecond)}/s ${it.p95}/${it.worst} ready ${it.readyMs}") }
        append(" | cpu ${r.cpu}%"); r.cpuRest?.let { append("/$it%") }
        append(" | ${r.memMb}MB | ${r.temp ?: "?"}C h${r.headroom?.let { String.format(Locale.US, "%.2f", it) } ?: "?"} s${r.thermal}")
        r.milliAmps?.let { append(" | ${it}mA") }
        if (r.heard == false) append(" | silent")
        r.stall?.let { append(" | stall $it") }
    }
}
