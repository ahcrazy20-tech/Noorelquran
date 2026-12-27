package com.example.mosque

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * What the mosque screen asks of the sound, and what the sound tells it. Written by the screen,
 * read by the player's audio thread.
 */
object MosqueSound {
    /** The echo is on only while the mosque is open. */
    @Volatile var open = false
    @Volatile var echo = true
    @Volatile var outdoors = false
    /** Where the mihrab is from the listener's face, radians to the right. */
    @Volatile var side = 0f

    private val levels = FloatArray(64)
    @Volatile private var written = 0
    private const val STEP_MS = 20

    /** One loudness for every [STEP_MS] of sound. */
    internal fun push(level: Float) { levels[written and 63] = level; written++ }
    internal val stepMs get() = STEP_MS

    /** How loud the voice is now, 0..1. The player hands over the sound this much before it is heard. */
    fun voice(aheadMs: Int = 320): Float {
        val i = written - 1 - aheadMs / STEP_MS
        return if (i < 0) 0f else levels[i and 63]
    }
}

/** Turns a dry recording into one recited in a large stone hall. Pure arithmetic, 16-bit or not. */
class HallEcho(private val rate: Int) {
    private class Line(size: Int) { val data = FloatArray(size); var at = 0; var low = 0f }

    private fun length(ms: Double) = max(1, (ms * rate / 1000).toInt()) or 1
    private val lines = doubleArrayOf(31.7, 36.1, 41.3, 47.9, 53.3, 59.9, 66.7, 73.1).map { Line(length(it)) }.toTypedArray()
    private val diffusers = doubleArrayOf(5.1, 7.7, 10.3, 13.9).map { Line(length(it)) }.toTypedArray()
    private val before = Line(length(24.0))
    private val gain = FloatArray(8)
    private val out = FloatArray(8)
    private var damp = 0.3f
    private var lowCut = 0f
    private var outdoors: Boolean? = null
    var left = 0f; private set
    var right = 0f; private set

    fun room(court: Boolean) {
        if (outdoors == court) return
        outdoors = court
        val seconds = if (court) 0.9 else 2.3
        lines.forEachIndexed { i, l -> gain[i] = 10.0.pow(-3.0 * l.data.size / rate / seconds).toFloat() }
        damp = if (court) 0.45f else 0.28f
    }

    fun step(x: Float) {
        // Stone halls blur the low end of a close microphone: keep it out of the echo.
        lowCut += (x - lowCut) * (2 * PI * 170 / rate).toFloat()
        var v = before.data[before.at]
        before.data[before.at] = x - lowCut
        before.at = (before.at + 1) % before.data.size
        for (d in diffusers) {
            val held = d.data[d.at]
            val y = held - 0.62f * v
            d.data[d.at] = v + 0.62f * y
            d.at = (d.at + 1) % d.data.size
            v = y
        }
        var sum = 0f
        for (i in 0 until 8) {
            val l = lines[i]
            l.low += (l.data[l.at] - l.low) * (1 - damp)
            out[i] = l.low * gain[i]
            sum += out[i]
        }
        sum *= 0.25f
        for (i in 0 until 8) {
            val l = lines[i]
            // The tiny offset keeps the numbers from fading into very slow ones.
            l.data[l.at] = v * 0.6f + out[i] - sum + 1e-18f
            l.at = (l.at + 1) % l.data.size
        }
        left = out[0] - out[2] + out[4] - out[6] + out[1] * 0.4f
        right = out[1] - out[3] + out[5] - out[7] + out[0] * 0.4f
    }

    fun clear() {
        (lines + diffusers + before).forEach { it.data.fill(0f); it.low = 0f }
        lowCut = 0f; left = 0f; right = 0f
    }
}

/**
 * Sits in the player all the time. While the mosque is closed the samples pass untouched; when it
 * opens, the voice moves to the mihrab and the hall answers, both faded in over a second.
 */
@OptIn(UnstableApi::class)
class MosqueAudioProcessor : BaseAudioProcessor() {
    private var channels = 2
    private var rate = 44_100
    private var echo: HallEcho? = null
    private var amount = 0f
    private var wet = 0f
    private var side = 0f
    private val ear = FloatArray(128)
    private var earAt = 0
    private var farLow = 0f
    private var loud = 0f
    private var peak = 0f
    private var counted = 0

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT || inputAudioFormat.channelCount !in 1..2) return AudioProcessor.AudioFormat.NOT_SET
        // Always two channels out, so that opening the mosque never restarts the sound.
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, 2, C.ENCODING_PCM_16BIT)
    }

    override fun onFlush() {
        channels = inputAudioFormat.channelCount.coerceIn(1, 2)
        if (rate != inputAudioFormat.sampleRate || echo == null) { rate = inputAudioFormat.sampleRate.coerceAtLeast(8_000); echo = null }
        echo?.clear()
        ear.fill(0f); farLow = 0f
    }

    override fun onReset() { echo = null; amount = 0f }

    override fun queueInput(inputBuffer: ByteBuffer) {
        // The player also hands over its shared empty buffer, which is the output buffer too before the first sound.
        if (!inputBuffer.hasRemaining()) return
        val frames = inputBuffer.remaining() / (2 * channels)
        val output = replaceOutputBuffer(frames * 4)
        val open = MosqueSound.open
        if (!open && amount <= 0f) {
            if (channels == 2) output.put(inputBuffer)
            else repeat(frames) { val s = inputBuffer.short; output.putShort(s); output.putShort(s) }
            inputBuffer.position(inputBuffer.limit())
            output.flip()
            return
        }
        val hall = echo ?: HallEcho(rate).also { echo = it }
        hall.room(MosqueSound.outdoors)
        val ramp = 1f / rate
        val turn = 1f / (rate * 0.12f)
        val stepFrames = rate * MosqueSound.stepMs / 1000
        val fall = exp(-1.0 / (rate * 0.09)).toFloat()
        val target = MosqueSound.side
        val wetTarget = if (MosqueSound.echo) if (MosqueSound.outdoors) 0.17f else 0.24f else 0f
        repeat(frames) {
            val l = inputBuffer.short / 32768f
            val r = if (channels == 2) inputBuffer.short / 32768f else l
            amount = if (open) minOf(1f, amount + ramp) else maxOf(0f, amount - ramp)
            wet += (wetTarget - wet) * ramp * 3
            side += (target - side) * turn
            val x = (l + r) * 0.5f
            hall.step(x)
            // The ear turned away hears the voice a little later, softer and duller.
            val s = sin(side)
            ear[earAt and 127] = x
            val delay = abs(s) * 0.00062f * rate
            val d = delay.toInt().coerceAtMost(126)
            val f = delay - d
            val late = ear[(earAt - d) and 127] * (1 - f) + ear[(earAt - d - 1) and 127] * f
            earAt++
            farLow += (late - farLow) * (1f - 0.62f * abs(s))
            val behind = 0.86f + 0.14f * cos(side)
            val near = x * behind * (1f + 0.12f * abs(s))
            val far = farLow * behind * (1f - 0.38f * abs(s))
            val dl = if (s > 0) far else near
            val dr = if (s > 0) near else far
            val a = amount
            val outL = l * (1 - a) + a * (dl * 0.84f + hall.left * wet)
            val outR = r * (1 - a) + a * (dr * 0.84f + hall.right * wet)
            output.putShort(pack(outL)); output.putShort(pack(outR))
            peak = max(abs(x), peak * fall)
            if (++counted >= stepFrames) {
                counted = 0
                loud += (peak - loud) * 0.6f
                MosqueSound.push((loud * 1.7f).coerceIn(0f, 1f))
            }
        }
        output.flip()
        if (!open && amount <= 0f) hall.clear()
    }

    /** Loud peaks are bent, not cut. */
    private fun pack(v: Float): Short {
        val a = abs(v)
        val y = if (a <= 0.8f) a else 0.8f + 0.2f * (1f - exp(-(a - 0.8f) / 0.2f))
        return ((if (v < 0) -y else y) * 32767f).toInt().toShort()
    }
}
