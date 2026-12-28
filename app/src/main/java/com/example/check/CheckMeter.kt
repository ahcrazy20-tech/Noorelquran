package com.example.check

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.HandlerThread
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.view.FrameMetrics
import android.view.Window
import com.example.BuildConfig
import kotlin.math.abs
import kotlin.math.roundToInt

/** Every 3D scene says here when it draws a picture. Costs nothing while no check is running. */
object SceneBeat {
    private val beats = LongArray(8192)
    private var size = 0

    fun drawn() { if (PhoneCheck.running) note(SystemClock.uptimeMillis()) }

    @Synchronized internal fun note(at: Long) { if (size < beats.size) beats[size++] = at }
    @Synchronized internal fun clear() { size = 0 }
    @Synchronized internal fun times(): LongArray = beats.copyOf(size)
}

/** The sums of the check, apart from the phone so that they can be tested. */
internal object CheckMath {
    /** A pause that the eye sees: three pictures of a 60 Hz screen or more. */
    const val HITCH_MS = 50

    fun percentile(sorted: LongArray, part: Float): Long = if (sorted.isEmpty()) 0 else sorted[((sorted.size - 1) * part).roundToInt()]

    /** [totals] in nanoseconds. */
    fun frames(totals: LongArray, late: Int): FrameStats {
        val s = totals.sortedArray()
        fun ms(n: Long) = (n / 1_000_000).toInt()
        return FrameStats(s.size, late, ms(percentile(s, 0.95f)), ms(s.lastOrNull() ?: 0), s.count { it >= HITCH_MS * 1_000_000L })
    }

    /** Building the scene ends with its longest wait; what comes after [from] is the scene itself. */
    fun ready(times: LongArray, opened: Long): Int {
        if (times.size < 2) return 0
        var at = 0; var gap = 0L
        for (i in 1 until times.size) if (times[i] - times[i - 1] > gap) { gap = times[i] - times[i - 1]; at = i }
        return (times[if (gap >= 100) at else 0] - opened).toInt().coerceAtLeast(0)
    }

    fun scene(times: LongArray, readyMs: Int): SceneStats? {
        if (times.size < 3) return null
        val gaps = LongArray(times.size - 1) { times[it + 1] - times[it] }.sortedArray()
        val span = (times.last() - times.first()).coerceAtLeast(1)
        return SceneStats(gaps.size * 1000f / span, percentile(gaps, 0.95f).toInt(), gaps.last().toInt(), readyMs)
    }

    /**
     * What the battery gives, in milliamperes. Android asks for microamperes, but many Samsung phones answer in
     * milliamperes. With the screen on no phone lives on less than ten, so a small number can only be the second.
     */
    fun milliAmps(raw: Long): Int? {
        if (raw == 0L || raw == Long.MIN_VALUE || abs(raw) == Int.MAX_VALUE.toLong() || raw == Int.MIN_VALUE.toLong()) return null
        val ma = if (abs(raw) >= 10_000) abs(raw) / 1000 else abs(raw)
        return ma.toInt().takeIf { it in 5..15_000 }
    }

    fun median(all: List<Int>): Int? = if (all.isEmpty()) null else all.sorted()[all.size / 2]

    /** The size of a full battery from what is left in it, when the phone tells. */
    fun capacity(chargeMicroAh: Long, percent: Int): Int? =
        if (chargeMicroAh <= 0 || percent !in 10..100) null else (chargeMicroAh / 10 / percent).toInt().takeIf { it in 1_500..15_000 }

    /** Where the main thread stood: the place itself, then the app's own line that led to it. */
    fun place(stack: Array<StackTraceElement>): String {
        fun name(e: StackTraceElement) = "${e.className.removePrefix("com.example.")}.${e.methodName}:${e.lineNumber}"
        val top = stack.firstOrNull() ?: return "?"
        val ours = stack.firstOrNull { it.className.startsWith("com.example.") && !it.className.startsWith("com.example.check.") }
        return if (ours == null || ours == top) name(top) else "${name(top)} < ${name(ours)}"
    }
}

/** Looks at the main thread from outside: when it does not answer, notes what holds it. */
private class StallWatch {
    @Volatile var on = false
    @Volatile private var alive = true
    @Volatile private var answered = 0
    private val main = Handler(Looper.getMainLooper())
    private val mainThread = Looper.getMainLooper().thread
    private var worst = 0L
    private var where = ""
    private val thread = Thread({ watch() }, "noor-check").apply { isDaemon = true; start() }

    private fun watch() {
        var asked = 0
        while (alive) try {
            if (!on) { Thread.sleep(60); continue }
            val n = ++asked
            val since = SystemClock.uptimeMillis()
            main.post { answered = n }
            Thread.sleep(16)
            val seen = HashMap<String, Int>()
            while (alive && on && answered < n) {
                if (SystemClock.uptimeMillis() - since > 60 && seen.values.sum() < 60) seen.merge(CheckMath.place(mainThread.stackTrace))
                Thread.sleep(12)
            }
            val took = SystemClock.uptimeMillis() - since
            if (seen.isNotEmpty()) note(took, seen.maxByOrNull { it.value }!!.key)
        } catch (_: InterruptedException) { return }
    }

    private fun HashMap<String, Int>.merge(k: String) { this[k] = (this[k] ?: 0) + 1 }

    @Synchronized private fun note(ms: Long, place: String) { if (ms > worst) { worst = ms; where = place } }
    @Synchronized fun take(): String? { val out = if (worst > 0) "${worst}ms $where" else null; worst = 0; where = ""; return out }
    fun close() { alive = false; on = false; thread.interrupt() }
}

/** Reads the phone while the check runs. */
internal class CheckMeter(private val activity: Activity) {
    private val app: Context = activity.applicationContext
    private val battery = app.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
    private val power = app.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private val listening = HandlerThread("noor-frames").apply { start() }
    private val stalls = StallWatch()
    private val period = 1_000_000_000L / refresh().coerceAtLeast(30)

    private var totals = LongArray(4096)
    private var size = 0
    private var late = 0

    private val listener = Window.OnFrameMetricsAvailableListener { _, m, _ ->
        val total = m.getMetric(FrameMetrics.TOTAL_DURATION)
        val time = if (Build.VERSION.SDK_INT >= 31) m.getMetric(FrameMetrics.DEADLINE).takeIf { it > 0 } ?: period else period
        add(total, total > time)
    }

    init { activity.window.addOnFrameMetricsAvailableListener(listener, Handler(listening.looper)) }

    @Synchronized private fun add(total: Long, isLate: Boolean) {
        if (size == totals.size) totals = totals.copyOf(size * 2)
        totals[size++] = total
        if (isLate) late++
    }

    /** The pictures since the last time this was asked. */
    @Synchronized fun frames(): FrameStats = CheckMath.frames(totals.copyOf(size), late).also { size = 0; late = 0 }

    /** Watching the main thread wakes it, so it is not done while the page rests. */
    var watching: Boolean
        get() = stalls.on
        set(v) { stalls.on = v }

    fun stall(): String? = stalls.take()

    fun close() {
        runCatching { activity.window.removeOnFrameMetricsAvailableListener(listener) }
        listening.quitSafely()
        stalls.close()
    }

    @Suppress("DEPRECATION")
    private fun refresh(): Int = activity.windowManager.defaultDisplay?.refreshRate?.roundToInt() ?: 60

    private fun sticky(): Intent? = app.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

    fun temp(): Float? = sticky()?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)?.takeIf { it != 0 }?.div(10f)
    fun level(): Int = sticky()?.let { it.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / it.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1) } ?: 0
    fun charging(): Boolean = plugged(app)
    fun milliAmps(): Int? = battery?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)?.let(CheckMath::milliAmps)
    fun thermal(): Int = if (Build.VERSION.SDK_INT >= 29) power?.currentThermalStatus ?: 0 else 0

    /** 1 is the heat at which Android slows the phone down. */
    fun headroom(): Float? = if (Build.VERSION.SDK_INT >= 30) power?.getThermalHeadroom(0)?.takeIf { it.isFinite() } else null

    /** The memory of the app. Slow to count, so never while something is measured. */
    fun memMb(): Int = Debug.MemoryInfo().also { Debug.getMemoryInfo(it) }.totalPss / 1024

    @Suppress("DEPRECATION")
    fun facts(): PhoneFacts {
        val m = activity.resources.displayMetrics
        val ram = ActivityManager.MemoryInfo().also { (app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }.totalMem
        val level = level()
        return PhoneFacts(
            app = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            model = "${Build.MANUFACTURER} ${Build.MODEL}",
            android = "${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
            chip = if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE,
            hz = refresh(), screen = "${m.widthPixels}x${m.heightPixels}", ramMb = (ram / 1_048_576).toInt(),
            capacityMah = battery?.getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.let { CheckMath.capacity(it, level) },
            charging = charging(), powerSave = power?.isPowerSaveMode == true,
            brightness = runCatching { Settings.System.getInt(app.contentResolver, Settings.System.SCREEN_BRIGHTNESS) }.getOrNull(),
            battery = level, temp = temp()
        )
    }

    companion object {
        fun plugged(context: Context): Boolean =
            (context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    }
}
