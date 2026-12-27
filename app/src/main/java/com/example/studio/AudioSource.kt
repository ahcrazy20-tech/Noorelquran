package com.example.studio

import com.example.data.remote.SurahTimings
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * Gets just the needed minute of a surah recording. With a constant bitrate the place of any moment
 * in the file is known, so only that part is downloaded; otherwise the file is read from its start.
 */
object AudioSource {

    private val http: OkHttpClient by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()
    }

    /** [local] is the downloaded surah, when there is one. Blocking: call it off the main thread. */
    fun fetch(timings: SurahTimings, fromMs: Long, toMs: Long, local: File?, onProgress: (Float) -> Unit): Mp3Part {
        val fromUs = fromMs * 1000.0
        val toUs = toMs * 1000.0
        val part = if (local != null && local.length() > 10_000) {
            local.inputStream().buffered(1 shl 16).use { fromStart(it, fromUs, toUs, onProgress) }
        } else remote(timings, fromUs, toUs, onProgress)
        return part ?: throw IOException("تعذرت قراءة ملف التلاوة")
    }

    private fun fromStart(input: InputStream, fromUs: Double, toUs: Double, onProgress: (Float) -> Unit): Mp3Part? {
        val head = ByteArray(10)
        var n = 0
        while (n < 10) { val r = input.read(head, n, 10 - n); if (r < 0) return null; n += r }
        val tag = Mp3Cutter.id3Length(head)
        val stream = if (tag == 0) java.io.SequenceInputStream(head.inputStream(), input) else {
            var left = (tag - 10).toLong()
            while (left > 0) { val s = input.skip(left); if (s > 0) left -= s else if (input.read() >= 0) left-- else return null }
            input
        }
        return Mp3Cutter.cut(stream, fromUs, toUs, onTime = { onProgress((it / toUs).toFloat().coerceIn(0f, 1f)) })
    }

    private fun remote(timings: SurahTimings, fromUs: Double, toUs: Double, onProgress: (Float) -> Unit): Mp3Part? {
        val url = timings.audioUrl
        var (head, total) = range(url, 0, PROBE - 1)
        val tag = Mp3Cutter.id3Length(head)
        if (total > 0 && tag + 4096 > head.size) head = range(url, tag.toLong(), tag + PROBE - 1).first
        else head = head.copyOfRange(tag.coerceAtMost(head.size), head.size)
        // The first frame may be the encoder's info frame, with a bitrate of its own: look at the second.
        val first = Mp3Cutter.header(head, 0)
        val h = first?.let { Mp3Cutter.header(head, it.bytes) }
        val lengthMs = max(timings.durationMs, timings.verses.lastOrNull()?.toMs ?: 0L)
        val constant = h != null && total > 0 && abs((total - tag) * 8.0 / h.kbps - lengthMs) < max(1500.0, lengthMs / 200.0)
        if (h == null || !constant) {
            return http.newCall(Request.Builder().url(url).build()).execute().use { r ->
                if (!r.isSuccessful) throw IOException("تعذر تحميل التلاوة (HTTP ${r.code})")
                fromStart(r.body?.byteStream() ?: return null, fromUs, toUs, onProgress)
            }
        }
        val skipFrames = max(0.0, floor(fromUs / h.durationUs) - 12)
        val offset = floor(skipFrames * h.averageBytes).toLong()
        val last = (tag + (toUs / h.durationUs + 12) * h.averageBytes).toLong().coerceAtMost(total - 1)
        return http.newCall(Request.Builder().url(url).header("Range", "bytes=${tag + offset}-$last").build()).execute().use { r ->
            val stream = r.body?.byteStream()
            if (!r.isSuccessful || stream == null) throw IOException("تعذر تحميل التلاوة (HTTP ${r.code})")
            // A server that ignores ranges sends the file from its start.
            if (r.code != 206) return fromStart(stream, fromUs, toUs, onProgress)
            Mp3Cutter.cut(
                stream, fromUs, toUs,
                timeOfFirst = { skipped -> ((offset + skipped) / h.averageBytes).roundToLong() * h.durationUs },
                onTime = { onProgress(((it - fromUs) / (toUs - fromUs)).toFloat().coerceIn(0f, 1f)) }
            )
        }
    }

    /** The bytes of a range and the size of the whole file (0 when unknown). */
    private fun range(url: String, from: Long, to: Long): Pair<ByteArray, Long> {
        http.newCall(Request.Builder().url(url).header("Range", "bytes=$from-$to").build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("تعذر تحميل التلاوة (HTTP ${r.code})")
            if (r.code != 206) return ByteArray(0) to 0L
            return (r.body?.bytes() ?: ByteArray(0)) to (r.header("Content-Range")?.substringAfter('/')?.toLongOrNull() ?: 0L)
        }
    }

    private const val PROBE = 16_384L
}
