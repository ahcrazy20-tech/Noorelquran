package com.example.check

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** What the check does with the finger on a page. */
enum class Gesture { NONE, SCROLL, TURN, LOOK }

/** One page to look at. [long] pages are watched long enough for the battery to say something. */
data class CheckStep(val key: String, val title: String, val gesture: Gesture = Gesture.SCROLL, val long: Boolean = false, val voice: Boolean = false, val scene: Boolean = false)

/** What the phone is, and how it was when the check began and ended. */
data class PhoneFacts(
    val app: String, val model: String, val android: String, val chip: String, val hz: Int, val screen: String, val ramMb: Int,
    val capacityMah: Int?, val charging: Boolean, val powerSave: Boolean, val brightness: Int?,
    val battery: Int, val temp: Float?, val batteryEnd: Int = battery, val tempEnd: Float? = temp
)

/** Pictures of the window: [late] came after their time, [hitches] are pauses that the eye sees. Times are in milliseconds. */
data class FrameStats(val count: Int = 0, val late: Int = 0, val p95: Int = 0, val worst: Int = 0, val hitches: Int = 0) {
    val latePercent: Float get() = if (count == 0) 0f else late * 100f / count
}

/** Pictures of a 3D scene, which are drawn apart from the window's. */
data class SceneStats(val perSecond: Float, val p95: Int, val worst: Int, val readyMs: Int)

data class StepResult(
    val key: String, val title: String, val long: Boolean, val voice: Boolean,
    val open: FrameStats, val moving: FrameStats, val restPerSecond: Float?, val scene: SceneStats?,
    val cpu: Int, val cpuRest: Int?, val memMb: Int, val temp: Float?, val headroom: Float?, val thermal: Int,
    val milliAmps: Int?, val heard: Boolean?, val stall: String?
)

/** [reached] is the page being looked at while the check runs: if the app dies there, the report says so. */
data class CheckRecord(val at: Long, val facts: PhoneFacts, val results: List<StepResult> = emptyList(), val reached: String? = null, val end: End? = null) {
    enum class End { DONE, STOPPED, HOT }
}

/** Where the check stands now. */
data class CheckProgress(val index: Int, val total: Int, val title: String)

/** «افحص موبايلي»: the state of the check and the record of the last one. */
class PhoneCheck private constructor(context: Context) {
    private val file = File(context.filesDir, "phone_check.json")
    private val _record = MutableStateFlow(runCatching { if (file.exists()) CheckJson.read(file.readText()) else null }.getOrNull())
    val record: StateFlow<CheckRecord?> = _record.asStateFlow()

    /** The pages asked for: empty is all of them, null is no check. */
    val wanted = MutableStateFlow<Set<String>?>(null)
    val progress = MutableStateFlow<CheckProgress?>(null)

    fun start(only: Set<String> = emptySet()) { if (wanted.value == null) wanted.value = only }
    fun stop() { wanted.value = null }

    /** Kept after every page, so that a page that closes the app is not forgotten. */
    fun keep(record: CheckRecord) {
        _record.value = record
        runCatching {
            val next = File(file.path + ".new")
            next.writeText(CheckJson.write(record))
            next.renameTo(file)
        }
    }

    companion object {
        /** While true nothing on screen is the person's own reading, so it must not be counted or remembered. */
        @Volatile var running = false

        @Volatile private var instance: PhoneCheck? = null
        fun get(context: Context): PhoneCheck = instance ?: synchronized(this) { instance ?: PhoneCheck(context.applicationContext).also { instance = it } }
    }
}

internal object CheckJson {
    fun write(r: CheckRecord): String = JSONObject().apply {
        put("at", r.at); put("facts", facts(r.facts)); putOpt("reached", r.reached); putOpt("end", r.end?.name)
        put("results", JSONArray().also { a -> r.results.forEach { a.put(result(it)) } })
    }.toString()

    fun read(s: String): CheckRecord {
        val o = JSONObject(s)
        val a = o.getJSONArray("results")
        return CheckRecord(
            o.getLong("at"), facts(o.getJSONObject("facts")), (0 until a.length()).map { result(a.getJSONObject(it)) },
            o.text("reached"), o.text("end")?.let(CheckRecord.End::valueOf)
        )
    }

    private fun JSONObject.text(k: String): String? = if (isNull(k)) null else getString(k)
    private fun JSONObject.int(k: String): Int? = if (isNull(k)) null else getInt(k)
    private fun JSONObject.float(k: String): Float? = if (isNull(k)) null else getDouble(k).toFloat()
    /** JSON has no word for "not a number". */
    private fun Float?.safe(): Double? = this?.takeIf { it.isFinite() }?.toDouble()

    private fun facts(f: PhoneFacts) = JSONObject().apply {
        put("app", f.app); put("model", f.model); put("android", f.android); put("chip", f.chip); put("hz", f.hz); put("screen", f.screen); put("ram", f.ramMb)
        putOpt("capacity", f.capacityMah); put("charging", f.charging); put("save", f.powerSave); putOpt("light", f.brightness)
        put("battery", f.battery); putOpt("temp", f.temp.safe()); put("batteryEnd", f.batteryEnd); putOpt("tempEnd", f.tempEnd.safe())
    }

    private fun facts(o: JSONObject) = PhoneFacts(
        o.getString("app"), o.getString("model"), o.getString("android"), o.getString("chip"), o.getInt("hz"), o.getString("screen"), o.getInt("ram"),
        o.int("capacity"), o.getBoolean("charging"), o.getBoolean("save"), o.int("light"), o.getInt("battery"), o.float("temp"), o.getInt("batteryEnd"), o.float("tempEnd")
    )

    private fun frames(f: FrameStats) = JSONArray(listOf(f.count, f.late, f.p95, f.worst, f.hitches))
    private fun frames(a: JSONArray) = FrameStats(a.getInt(0), a.getInt(1), a.getInt(2), a.getInt(3), a.getInt(4))

    private fun result(r: StepResult) = JSONObject().apply {
        put("key", r.key); put("title", r.title); put("long", r.long); put("voice", r.voice); put("open", frames(r.open)); put("moving", frames(r.moving))
        putOpt("rest", r.restPerSecond.safe())
        r.scene?.let { put("scene", JSONArray(listOf(it.perSecond.safe() ?: 0.0, it.p95, it.worst, it.readyMs))) }
        put("cpu", r.cpu); putOpt("cpuRest", r.cpuRest); put("mem", r.memMb); putOpt("temp", r.temp.safe()); putOpt("headroom", r.headroom.safe()); put("thermal", r.thermal)
        putOpt("ma", r.milliAmps); putOpt("heard", r.heard); putOpt("stall", r.stall)
    }

    private fun result(o: JSONObject) = StepResult(
        o.getString("key"), o.getString("title"), o.getBoolean("long"), o.getBoolean("voice"), frames(o.getJSONArray("open")), frames(o.getJSONArray("moving")),
        o.float("rest"), o.optJSONArray("scene")?.let { SceneStats(it.getDouble(0).toFloat(), it.getInt(1), it.getInt(2), it.getInt(3)) },
        o.getInt("cpu"), o.int("cpuRest"), o.getInt("mem"), o.float("temp"), o.float("headroom"), o.getInt("thermal"),
        o.int("ma"), if (o.isNull("heard")) null else o.getBoolean("heard"), o.text("stall")
    )
}
