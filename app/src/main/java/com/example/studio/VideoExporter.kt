package com.example.studio

import android.graphics.Bitmap
import android.graphics.Canvas
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLExt
import android.opengl.GLES20
import android.opengl.GLUtils
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/** Encoded sound ready to be put in the file. */
class EncodedAudio(val format: MediaFormat, val samples: List<Sample>) {
    class Sample(val bytes: ByteArray, val timeUs: Long, val flags: Int)
}

/** One stretch of the sound of a video. */
sealed interface SoundPiece {
    class Silence(val ms: Long) : SoundPiece
    /** [fromUs]‥[toUs] of the recording that [part] was cut from. */
    class Recited(val part: Mp3Part, val fromUs: Double, val toUs: Double) : SoundPiece
}

/** Turns stretches of MP3 into AAC, cut to the sample, with soft edges. */
object AudioTranscoder {

    /** Keeps [fromUs]‥[toUs] of the recording that [part] was cut from. */
    fun toAac(part: Mp3Part, fromUs: Double, toUs: Double, work: File, checkActive: () -> Unit): EncodedAudio =
        toAac(listOf(SoundPiece.Recited(part, fromUs, toUs)), work, checkActive)

    /** Joins [pieces] into one sound. The first recording decides its rate and channels; the others are brought to them. */
    fun toAac(pieces: List<SoundPiece>, work: File, checkActive: () -> Unit): EncodedAudio {
        var encoder: Aac? = null
        var quietMs = 0L
        try {
            pieces.forEach { piece ->
                when (piece) {
                    is SoundPiece.Silence -> encoder?.silence(piece.ms, checkActive) ?: run { quietMs += piece.ms }
                    is SoundPiece.Recited -> {
                        var fit: Fit? = null
                        decode(piece, work, checkActive) { pcm, rate, channels ->
                            // Old low-rate recordings are brought up to 44.1 kHz.
                            val enc = encoder ?: Aac(if (rate < 44_100) 44_100 else rate, channels).also { encoder = it; it.silence(quietMs, checkActive) }
                            enc.write((fit ?: Fit(rate, channels, enc.rate, enc.channels).also { fit = it }).of(pcm))
                        }
                    }
                }
            }
            return encoder?.finish() ?: error("ملف التلاوة فاضي")
        } finally {
            encoder?.release()
        }
    }

    private fun decode(piece: SoundPiece.Recited, work: File, checkActive: () -> Unit, sink: (ShortArray, rate: Int, channels: Int) -> Unit) {
        val part = piece.part
        work.writeBytes(part.bytes)
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(work.absolutePath)
            val track = (0 until extractor.trackCount).first { extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME).orEmpty().startsWith("audio/") }
            extractor.selectTrack(track)
            val input = extractor.getTrackFormat(track)
            val dec = MediaCodec.createDecoderByType(input.getString(MediaFormat.KEY_MIME)!!)
            decoder = dec
            dec.configure(input, null, null, 0)
            dec.start()
            var rate = input.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = input.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            val info = MediaCodec.BufferInfo()
            var fed = false
            var frame = 0L // decoded so far, per channel
            while (true) {
                checkActive()
                if (!fed) {
                    val i = dec.dequeueInputBuffer(WAIT_US)
                    if (i >= 0) {
                        val n = extractor.readSampleData(dec.getInputBuffer(i)!!, 0)
                        if (n < 0) { dec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true }
                        else { dec.queueInputBuffer(i, 0, n, extractor.sampleTime, 0); extractor.advance() }
                    }
                }
                val o = dec.dequeueOutputBuffer(info, WAIT_US)
                if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    rate = dec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    channels = dec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                } else if (o >= 0) {
                    if (info.size > 0) {
                        val pcm = dec.getOutputBuffer(o)!!.apply { position(info.offset); limit(info.offset + info.size) }.order(ByteOrder.nativeOrder()).asShortBuffer()
                        val frames = pcm.remaining() / channels
                        val first = ((piece.fromUs - part.firstFrameUs) * rate / 1e6).toLong().coerceAtLeast(0)
                        val last = ((piece.toUs - part.firstFrameUs) * rate / 1e6).toLong()
                        val a = (first - frame).coerceIn(0, frames.toLong()).toInt()
                        val b = (last - frame).coerceIn(0, frames.toLong()).toInt()
                        if (b > a) {
                            val out = ShortArray((b - a) * channels)
                            val fadeIn = rate * FADE_IN_MS / 1000f
                            val fadeOut = rate * FADE_OUT_MS / 1000f
                            for (f in a until b) {
                                val at = frame + f
                                val gain = min(1f, min((at - first) / fadeIn, (last - at) / fadeOut))
                                for (ch in 0 until channels) out[(f - a) * channels + ch] = (pcm.get(f * channels + ch) * gain).toInt().toShort()
                            }
                            sink(out, rate, channels)
                        }
                        frame += frames
                    }
                    dec.releaseOutputBuffer(o, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            runCatching { decoder?.stop() }; decoder?.release()
            extractor.release()
            work.delete()
        }
    }

    /** Brings blocks of one recording to another rate and number of channels, without a seam between them. */
    internal class Fit(private val fromRate: Int, private val fromChannels: Int, private val rate: Int, private val channels: Int) {
        /** Position in the source of the next output sample, and the last source frame of the block before. */
        private var phase = 0.0
        private var tail: ShortArray? = null

        fun of(pcm: ShortArray): ShortArray {
            val same = if (fromChannels == channels) pcm else ShortArray(pcm.size / fromChannels * channels) { i ->
                val f = i / channels
                if (channels == 1) ((0 until fromChannels).sumOf { pcm[f * fromChannels + it].toInt() } / fromChannels).toShort()
                else pcm[f * fromChannels + min(i % channels, fromChannels - 1)]
            }
            if (fromRate == rate || same.isEmpty()) return same
            val before = tail
            val src = if (before == null) same else before + same
            val frames = src.size / channels
            val step = fromRate / rate.toDouble()
            val out = ShortArray(((frames / step).toInt() + 2) * channels)
            var n = 0
            var p = phase
            while (p < frames - 1) {
                val k = p.toInt()
                val f = p - k
                for (ch in 0 until channels) {
                    val a = src[k * channels + ch]
                    val b = src[(k + 1) * channels + ch]
                    out[n++] = (a + (b - a) * f).toInt().toShort()
                }
                p += step
            }
            phase = p - (frames - 1)
            tail = src.copyOfRange((frames - 1) * channels, frames * channels)
            return out.copyOf(n)
        }
    }

    /** An AAC encoder fed with 16-bit samples. */
    private class Aac(val rate: Int, val channels: Int) {
        private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC).apply {
            configure(
                MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, channels).apply {
                    setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                    setInteger(MediaFormat.KEY_BIT_RATE, if (channels == 1) 128_000 else 192_000)
                    setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 1 shl 16)
                }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE
            )
            start()
        }
        private val info = MediaCodec.BufferInfo()
        private val samples = ArrayList<EncodedAudio.Sample>()
        private var written = 0L
        private var format: MediaFormat? = null

        fun silence(ms: Long, checkActive: () -> Unit) {
            var left = ms * rate / 1000
            while (left > 0) {
                checkActive()
                val n = min(left, 8192L).toInt()
                write(ShortArray(n * channels))
                left -= n
            }
        }

        fun write(data: ShortArray) {
            var at = 0
            while (at < data.size) {
                val i = codec.dequeueInputBuffer(WAIT_US)
                if (i >= 0) {
                    val buf = codec.getInputBuffer(i)!!.apply { clear() }.order(ByteOrder.nativeOrder())
                    val n = min(buf.remaining() / 2, data.size - at) / channels * channels
                    buf.asShortBuffer().put(data, at, n)
                    codec.queueInputBuffer(i, 0, n * 2, written * 1_000_000L / rate, 0)
                    written += n / channels
                    at += n
                }
                drain(false)
            }
        }

        fun finish(): EncodedAudio {
            while (true) {
                val i = codec.dequeueInputBuffer(WAIT_US)
                if (i >= 0) { codec.queueInputBuffer(i, 0, 0, written * 1_000_000L / rate, MediaCodec.BUFFER_FLAG_END_OF_STREAM); break }
                drain(false)
            }
            drain(true)
            return EncodedAudio(format ?: error("تعذر تجهيز الصوت"), samples)
        }

        private fun drain(untilEnd: Boolean) {
            while (true) {
                val o = codec.dequeueOutputBuffer(info, if (untilEnd) WAIT_US else 0L)
                when {
                    o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> format = codec.outputFormat
                    o == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!untilEnd) return
                    o >= 0 -> {
                        if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                            val bytes = ByteArray(info.size)
                            codec.getOutputBuffer(o)!!.apply { position(info.offset) }.get(bytes)
                            samples += EncodedAudio.Sample(bytes, info.presentationTimeUs, info.flags and MediaCodec.BUFFER_FLAG_KEY_FRAME)
                        }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }
        }

        fun release() { runCatching { codec.stop() }; codec.release() }
    }

    private const val WAIT_US = 5_000L
    private const val FADE_IN_MS = 60
    private const val FADE_OUT_MS = 350
}

/** Encodes drawn frames and the sound into an MP4 file. */
object VideoExporter {

    const val FPS = 30

    fun export(
        out: File, width: Int, height: Int, lengthMs: Long, audio: EncodedAudio,
        film: com.example.stories.StoryShot? = null,
        onProgress: (Float) -> Unit, checkActive: () -> Unit, drawFrame: (Canvas, Long) -> Unit
    ) {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height).apply {
            setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
            setInteger(MediaFormat.KEY_BIT_RATE, 7_000_000)
            setInteger(MediaFormat.KEY_FRAME_RATE, FPS)
            setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        }
        val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)
        var surface: Surface? = null
        var gl: FrameSurface? = null
        var muxer: MediaMuxer? = null
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            val s = codec.createInputSurface().also { surface = it }
            codec.start()
            val target = FrameSurface(s, width, height, film).also { gl = it }
            val mux = MediaMuxer(out.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            val info = MediaCodec.BufferInfo()
            var videoTrack = -1
            var audioTrack = -1
            var nextSample = 0

            fun writeAudio(upToUs: Long) {
                while (nextSample < audio.samples.size && audio.samples[nextSample].timeUs <= upToUs) {
                    val a = audio.samples[nextSample++]
                    mux.writeSampleData(audioTrack, ByteBuffer.wrap(a.bytes), MediaCodec.BufferInfo().apply { set(0, a.bytes.size, a.timeUs, a.flags) })
                }
            }

            fun drain(untilEnd: Boolean) {
                while (true) {
                    val o = codec.dequeueOutputBuffer(info, if (untilEnd) 10_000L else 0L)
                    when {
                        o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                            videoTrack = mux.addTrack(codec.outputFormat)
                            audioTrack = mux.addTrack(audio.format)
                            mux.start()
                        }
                        o == MediaCodec.INFO_TRY_AGAIN_LATER -> if (!untilEnd) return else checkActive()
                        o >= 0 -> {
                            if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && videoTrack >= 0) {
                                writeAudio(info.presentationTimeUs)
                                mux.writeSampleData(videoTrack, codec.getOutputBuffer(o)!!, info)
                            }
                            codec.releaseOutputBuffer(o, false)
                            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                        }
                    }
                }
            }

            val canvas = Canvas(bitmap)
            val frames = (lengthMs * FPS / 1000).toInt().coerceAtLeast(1)
            for (n in 0 until frames) {
                checkActive()
                // Over a film the bitmap holds only the words.
                if (film != null) canvas.drawColor(0, android.graphics.PorterDuff.Mode.CLEAR)
                drawFrame(canvas, n * 1000L / FPS)
                target.push(bitmap, n * 1_000_000_000L / FPS)
                drain(false)
                if (n % 6 == 0) onProgress(n / frames.toFloat())
            }
            codec.signalEndOfInputStream()
            drain(true)
            writeAudio(Long.MAX_VALUE)
            mux.stop()
            onProgress(1f)
        } catch (e: Throwable) {
            out.delete()
            throw e
        } finally {
            gl?.release()
            runCatching { codec.stop() }; codec.release()
            surface?.release()
            runCatching { muxer?.release() }
            bitmap.recycle()
        }
    }

    /** Puts bitmaps on the encoder's surface with an exact time for every frame. */
    private class FrameSurface(surface: Surface, private val width: Int, private val height: Int, private val film: com.example.stories.StoryShot?) {
        private val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private val context: android.opengl.EGLContext
        private val window: android.opengl.EGLSurface
        private var ready = false
        private val program: Int
        private val tex = IntArray(1)
        /** Kept here because OpenGL only holds its address. */
        private val quad = ByteBuffer.allocateDirect(32).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0) }

        init {
            val v = IntArray(2)
            check(EGL14.eglInitialize(display, v, 0, v, 1)) { "EGL" }
            val configs = arrayOfNulls<EGLConfig>(1)
            val n = IntArray(1)
            EGL14.eglChooseConfig(
                display,
                intArrayOf(EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_RENDERABLE_TYPE, if (film != null) EGLExt.EGL_OPENGL_ES3_BIT_KHR else EGL14.EGL_OPENGL_ES2_BIT, EGL_RECORDABLE_ANDROID, 1, EGL14.EGL_NONE),
                0, configs, 0, 1, n, 0
            )
            check(n[0] > 0) { "EGL config" }
            context = EGL14.eglCreateContext(display, configs[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, if (film != null) 3 else 2, EGL14.EGL_NONE), 0)
            window = EGL14.eglCreateWindowSurface(display, configs[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            check(EGL14.eglMakeCurrent(display, window, window, context)) { "EGL surface" }
            film?.begin(width, height)
            if (film != null) GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
            program = GLES20.glCreateProgram()
            listOf(
                GLES20.GL_VERTEX_SHADER to "attribute vec2 p; varying vec2 t; void main(){ t = vec2(p.x*0.5+0.5, 0.5-p.y*0.5); gl_Position = vec4(p, 0.0, 1.0); }",
                GLES20.GL_FRAGMENT_SHADER to "precision mediump float; varying vec2 t; uniform sampler2D s; void main(){ gl_FragColor = ${if (film != null) "texture2D(s, t)" else "vec4(texture2D(s, t).rgb, 1.0)"}; }"
            ).forEach { (type, code) ->
                val sh = GLES20.glCreateShader(type)
                GLES20.glShaderSource(sh, code); GLES20.glCompileShader(sh); GLES20.glAttachShader(program, sh)
            }
            GLES20.glLinkProgram(program)
            GLES20.glUseProgram(program)
            GLES20.glGenTextures(1, tex, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
            // One texel per pixel, and sizes that need not be powers of two.
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_NEAREST)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            val at = GLES20.glGetAttribLocation(program, "p")
            GLES20.glEnableVertexAttribArray(at)
            GLES20.glVertexAttribPointer(at, 2, GLES20.GL_FLOAT, false, 0, quad)
            GLES20.glViewport(0, 0, width, height)
        }

        fun push(b: Bitmap, timeNs: Long) {
            if (film != null) {
                film.draw(timeNs / 1_000_000, width, height)
                GLES20.glUseProgram(program)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tex[0])
                GLES20.glEnable(GLES20.GL_BLEND)
                GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            }
            if (!ready) { GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, b, 0); ready = true } else GLUtils.texSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, b)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
            EGLExt.eglPresentationTimeANDROID(display, window, timeNs)
            check(EGL14.eglSwapBuffers(display, window)) { "EGL swap" }
        }

        fun release() {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            EGL14.eglDestroySurface(display, window)
            EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
        }
    }

    private const val EGL_RECORDABLE_ANDROID = 0x3142
}
