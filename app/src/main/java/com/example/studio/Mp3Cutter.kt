package com.example.studio

import java.io.ByteArrayOutputStream
import java.io.InputStream

/** A run of whole MP3 frames cut out of a recording; [firstFrameUs] is where the first one sits in it. */
class Mp3Part(val bytes: ByteArray, val firstFrameUs: Double)

/**
 * Cuts a stretch out of an MP3 by counting its frames, which is exact, unlike seeking: the word
 * timings are only useful if the cut lands where they say.
 */
object Mp3Cutter {

    class Header(val versionBits: Int, val kbps: Int, val sampleRate: Int, val padded: Boolean) {
        private val mpeg1 get() = versionBits == 3
        val durationUs: Double get() = (if (mpeg1) 1152 else 576) * 1_000_000.0 / sampleRate
        /** Average length of a frame at this bitrate (the padding bit makes up the fraction). */
        val averageBytes: Double get() = (if (mpeg1) 144 else 72) * kbps * 1000.0 / sampleRate
        val bytes: Int get() = averageBytes.toInt() + if (padded) 1 else 0
    }

    private val KBPS_1 = intArrayOf(0, 32, 40, 48, 56, 64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
    private val KBPS_2 = intArrayOf(0, 8, 16, 24, 32, 40, 48, 56, 64, 80, 96, 112, 128, 144, 160)
    private val RATES = intArrayOf(44100, 48000, 32000)

    /** The Layer III frame header at [at], or null when there isn't one there. */
    fun header(b: ByteArray, at: Int): Header? {
        if (at < 0 || at + 4 > b.size) return null
        val b1 = b[at + 1].toInt() and 0xFF
        val b2 = b[at + 2].toInt() and 0xFF
        if (b[at].toInt() and 0xFF != 0xFF || b1 and 0xE0 != 0xE0) return null
        val version = (b1 shr 3) and 3
        val layer = (b1 shr 1) and 3
        val rate = (b2 shr 4) and 15
        val freq = (b2 shr 2) and 3
        if (version == 1 || layer != 1 || rate == 0 || rate == 15 || freq == 3) return null
        return Header(
            version, (if (version == 3) KBPS_1 else KBPS_2)[rate],
            RATES[freq] / when (version) { 3 -> 1; 2 -> 2; else -> 4 },
            (b2 shr 1) and 1 == 1
        )
    }

    /** Length of the ID3v2 tag at the start of [b] (0 when there is none). */
    fun id3Length(b: ByteArray): Int {
        if (b.size < 10 || b[0] != 'I'.code.toByte() || b[1] != 'D'.code.toByte() || b[2] != '3'.code.toByte()) return 0
        return 10 + ((b[6].toInt() and 0x7F) shl 21) + ((b[7].toInt() and 0x7F) shl 14) + ((b[8].toInt() and 0x7F) shl 7) + (b[9].toInt() and 0x7F)
    }

    /**
     * Reads frames from [input] (positioned after any ID3 tag) and keeps those between [fromUs] and
     * [toUs], plus a few before: a frame may lean on the ones ahead of it.
     *
     * [timeOfFirst] gives the time of the first whole frame from the number of bytes skipped to find it.
     */
    fun cut(input: InputStream, fromUs: Double, toUs: Double, timeOfFirst: (skipped: Int) -> Double = { 0.0 }, onTime: (Double) -> Unit = {}): Mp3Part? {
        val buf = ByteArray(1 shl 16)
        var start = 0
        var end = 0
        fun ensure(n: Int): Boolean {
            while (end - start < n) {
                if (start > 0) { System.arraycopy(buf, start, buf, 0, end - start); end -= start; start = 0 }
                val r = input.read(buf, end, buf.size - end)
                if (r < 0) return false
                end += r
            }
            return true
        }
        val out = ByteArrayOutputStream()
        var firstAt = 0.0
        var time = -1.0
        var skipped = 0
        var locked = false
        var frames = 0
        while (time < toUs) {
            if (!ensure(4)) break
            val h = header(buf, start)
            // A real frame is followed by another one; the same bits in the middle of sound are not.
            if (h == null || (!locked && ensure(h.bytes + 4) && header(buf, start + h.bytes) == null)) {
                start++; skipped++; locked = false
                continue
            }
            if (!ensure(h.bytes)) break
            locked = true
            if (time < 0) time = timeOfFirst(skipped)
            if (time + h.durationUs > fromUs - LEAD_IN_US) {
                if (out.size() == 0) firstAt = time
                out.write(buf, start, h.bytes)
            }
            start += h.bytes
            time += h.durationUs
            if (++frames % 400 == 0) onTime(time)
        }
        return if (out.size() == 0) null else Mp3Part(out.toByteArray(), firstAt)
    }

    private const val LEAD_IN_US = 130_000.0
}
