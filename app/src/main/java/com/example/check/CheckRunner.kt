package com.example.check

import android.app.Activity
import android.os.Process
import android.os.SystemClock
import android.util.Log
import android.view.InputDevice
import android.view.MotionEvent
import android.view.Window
import androidx.compose.runtime.withFrameNanos
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** What the check asks of the app around it. */
internal interface CheckHands {
    /** Shows this page alone, whatever was open before. */
    fun show(step: CheckStep)
    fun recite()
    fun quiet()
    val reciting: Boolean
    /** True once if the app left the screen since the last time this was asked. */
    fun wasAway(): Boolean
    suspend fun untilHere()
}

/** Goes through the pages one by one, moves them as a finger would, and writes down what the phone said. */
internal class CheckRunner(private val activity: Activity, private val check: PhoneCheck, private val hands: CheckHands) {
    private val meter = CheckMeter(activity)
    private var record = CheckRecord(System.currentTimeMillis(), meter.facts())

    suspend fun run(steps: List<CheckStep>) {
        for ((i, step) in steps.withIndex()) {
            check.progress.value = CheckProgress(i + 1, steps.size, step.title)
            check.keep(record.copy(reached = step.key))
            var result: StepResult? = null
            // A call or another app in the middle spoils the numbers: once more, then on to the next.
            for (attempt in 1..2) {
                hands.untilHere(); hands.wasAway()
                val r = measure(step)
                hands.quiet()
                if (!hands.wasAway()) { result = r; break }
            }
            if (result != null) { record = record.copy(results = record.results + result); Log.i(TAG, CheckReport.line(result)) }
            // Severe: Android itself asks apps to stop what is heavy.
            if (meter.thermal() >= 3) { finish(CheckRecord.End.HOT); return }
        }
        finish(CheckRecord.End.DONE)
    }

    private fun finish(end: CheckRecord.End) {
        record = record.copy(end = end, facts = record.facts.copy(batteryEnd = meter.level(), tempEnd = meter.temp(), charging = record.facts.charging || meter.charging()))
        check.keep(record)
        Log.i(TAG, "The check ended: $end")
    }

    /** Also when it was stopped in the middle. */
    fun close() {
        if (record.end == null) finish(CheckRecord.End.STOPPED)
        meter.close()
    }

    private fun cpu() = Process.getElapsedCpuTime()
    private fun share(cpu: Long, ms: Long) = (cpu * 100f / ms.coerceAtLeast(1)).roundToInt()

    private suspend fun measure(step: CheckStep): StepResult {
        meter.frames(); meter.stall(); SceneBeat.clear()
        meter.watching = true
        val opened = SystemClock.uptimeMillis()
        hands.show(step)
        delay(1_500)
        var ready = 0
        if (step.scene) {
            // A scene is built first: wait until it draws steadily.
            while (SystemClock.uptimeMillis() - opened < 25_000) {
                val now = SystemClock.uptimeMillis()
                val t = SceneBeat.times()
                if (t.count { it > now - 1_000 } >= 8 && (1 until t.size).none { t[it] > now - 1_000 && t[it] - t[it - 1] > 400 }) break
                delay(250)
            }
            ready = CheckMath.ready(SceneBeat.times(), opened)
        }
        val open = meter.frames()
        if (step.voice) {
            if (!hands.reciting) hands.recite()
            for (i in 1..40) { if (hands.reciting) break; delay(250) }
            delay(1_000)
            meter.frames()
        }

        SceneBeat.clear()
        val amps = ArrayList<Int>()
        val c0 = cpu(); val t0 = SystemClock.uptimeMillis()
        if (step.long) {
            val charging = meter.charging()
            coroutineScope {
                val reader = launch {
                    delay(4_000) // The gauge answers for the seconds before.
                    while (true) { if (!charging && !meter.charging()) meter.milliAmps()?.let(amps::add); delay(1_000) }
                }
                var n = 0
                while (SystemClock.uptimeMillis() - t0 < LONG_MS) {
                    // While the sheikh recites the page follows him: a finger would turn it away.
                    if (step.gesture != Gesture.NONE && !step.voice) move(step.gesture, n++)
                    delay(1_800)
                }
                reader.cancel()
            }
        } else repeat(4) { move(step.gesture, it); delay(650) }
        val took = SystemClock.uptimeMillis() - t0
        val cpu = share(cpu() - c0, took)
        val scene = if (step.scene) CheckMath.scene(SceneBeat.times(), ready) else null
        val heard = if (step.voice) hands.reciting else null
        delay(120)
        val moving = meter.frames()
        meter.watching = false
        val stall = meter.stall()

        var rest: Float? = null; var cpuRest: Int? = null
        if (!step.long) {
            delay(700); meter.frames()
            val c1 = cpu(); val t1 = SystemClock.uptimeMillis()
            delay(2_200)
            val ms = SystemClock.uptimeMillis() - t1
            cpuRest = share(cpu() - c1, ms); rest = meter.frames().count * 1000f / ms
        }
        return StepResult(
            step.key, step.title, step.long, step.voice, open, moving, rest, scene, cpu, cpuRest,
            meter.memMb(), meter.temp(), meter.headroom(), meter.thermal(), if (amps.size >= 5) CheckMath.median(amps) else null, heard, stall
        )
    }

    private suspend fun move(g: Gesture, n: Int) {
        val v = activity.window.decorView
        val w = v.width.toFloat(); val h = v.height.toFloat()
        if (w <= 0f || h <= 0f) return
        when (g) {
            Gesture.NONE -> Unit
            // Down the page three times, and once up.
            Gesture.SCROLL -> if (n % 4 != 3) swipe(w * .5f, h * .70f, w * .5f, h * .30f, 280) else swipe(w * .5f, h * .34f, w * .5f, h * .74f, 280)
            // To the next page and back again.
            Gesture.TURN -> if (n % 2 == 0) swipe(w * .2f, h * .55f, w * .85f, h * .52f, 420) else swipe(w * .85f, h * .55f, w * .2f, h * .52f, 420)
            Gesture.LOOK -> if (n % 2 == 0) swipe(w * .3f, h * .45f, w * .7f, h * .45f, 700, tap = false) else swipe(w * .7f, h * .45f, w * .3f, h * .45f, 700, tap = false)
        }
    }

    /**
     * A finger on the glass. It goes straight to the window, past the guard that keeps real fingers out.
     * [tap] false ends it as a cancelled touch, so that a scene that hears taps hears none.
     */
    private suspend fun swipe(x0: Float, y0: Float, x1: Float, y1: Float, ms: Long, tap: Boolean = true) {
        val window = activity.window
        val down = SystemClock.uptimeMillis()
        send(window, MotionEvent.ACTION_DOWN, down, down, x0, y0)
        var x = x0; var y = y0
        try {
            while (true) {
                withFrameNanos { }
                val now = SystemClock.uptimeMillis()
                val t = ((now - down) / ms.toFloat()).coerceAtMost(1f)
                x = x0 + (x1 - x0) * t; y = y0 + (y1 - y0) * t
                send(window, MotionEvent.ACTION_MOVE, down, now, x, y)
                if (t >= 1f) break
            }
            send(window, if (tap) MotionEvent.ACTION_UP else MotionEvent.ACTION_CANCEL, down, SystemClock.uptimeMillis(), x, y)
        } catch (e: Throwable) {
            send(window, MotionEvent.ACTION_CANCEL, down, SystemClock.uptimeMillis(), x, y) // Stopped in the middle: never leave a finger behind.
            throw e
        }
    }

    private fun send(window: Window, action: Int, down: Long, at: Long, x: Float, y: Float) {
        val e = MotionEvent.obtain(down, at, action, x, y, 0)
        e.source = InputDevice.SOURCE_TOUCHSCREEN
        window.superDispatchTouchEvent(e)
        e.recycle()
    }

    companion object {
        const val TAG = "PhoneCheck"
        private const val LONG_MS = 20_000L
    }
}
