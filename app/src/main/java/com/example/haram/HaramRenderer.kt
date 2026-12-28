package com.example.haram

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.SystemClock
import android.util.Log
import androidx.core.content.res.ResourcesCompat
import com.example.R
import com.example.mosque.MosqueLight
import com.example.mushaf.Quran
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Where one stands and looks. A change of [place] is a jump, and is hidden behind a blink. */
class HaramView(val x: Float, val y: Float, val z: Float, val yaw: Float, val pitch: Float, val place: Int, val masaa: Boolean)

/**
 * Draws the Haram: a full-screen shader finds the building by exact intersection and writes its
 * depth, then the pilgrims are drawn into it, one picture each.
 */
class HaramRenderer(private val context: Context) : GLSurfaceView.Renderer {
    /** Written by the screen, on every frame. */
    @Volatile var view: HaramView? = null
    @Volatile var zoom = 0.85f
    @Volatile var light: MosqueLight? = null
    @Volatile var crowd = true
    @Volatile var guide = true
    var onReady: (Boolean) -> Unit = {}
    /** Asks for a smaller picture, with its short side this long. */
    var onSize: (Int) -> Unit = {}

    private class Program(val id: Int) { val at = HashMap<String, Int>() }

    private var mataf: Program? = null
    private var hall: Program? = null
    private var people: Program? = null
    private var broken = false
    /** Empty pictures before the shaders are made, so that the main thread never waits for them (see MosqueRenderer). */
    private var empties = 0
    private var width = 1
    private var height = 1
    private var empty = 0
    private var each = 0
    private var buffer = 0
    private var cloth = 0
    private var fade = 0f
    private var shown: HaramView? = null
    private var last = 0L
    private var frames = 0
    private var spent = 0L
    private var size = FULL
    private var told = false
    private val around = Pilgrims(240, masaa = false)
    private val between = Pilgrims(110, masaa = true)
    private val sorted = FloatArray(240 * Pilgrims.STRIDE)
    private val bytes = ByteBuffer.allocateDirect(sorted.size * 4).order(ByteOrder.nativeOrder())
    private val pixel = ByteBuffer.allocateDirect(4)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        broken = false; told = false; fade = 0f; frames = 0
        empties = EMPTIES
    }

    private fun prepare() {
        try {
            val common = "#version 300 es\n" + asset("common.glsl")
            mataf = program(VERTEX, common + asset("mataf.glsl"))
            hall = program(VERTEX, common + asset("masaa.glsl"))
            people = program("#version 300 es\nprecision highp float;\n" + asset("people.vert.glsl"), common + asset("people.frag.glsl"))
        } catch (e: Exception) {
            Log.w(TAG, "This phone cannot draw the Haram", e)
            broken = true
            onReady(false)
            return
        }
        val id = IntArray(2)
        GLES30.glGenVertexArrays(2, id, 0); empty = id[0]; each = id[1]
        GLES30.glGenBuffers(1, id, 0); buffer = id[0]
        GLES30.glBindVertexArray(each)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffer)
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, bytes.capacity(), null, GLES30.GL_STREAM_DRAW)
        for ((i, n, from) in listOf(Triple(0, 4, 0), Triple(1, 2, 16))) {
            GLES30.glEnableVertexAttribArray(i)
            GLES30.glVertexAttribPointer(i, n, GLES30.GL_FLOAT, false, Pilgrims.STRIDE * 4, from)
            GLES30.glVertexAttribDivisor(i, 1)
        }
        GLES30.glGenTextures(1, id, 0); cloth = id[0]
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, cloth)
        val b = embroidery(context)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, b, 0)
        b.recycle()
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { width = w; height = h; frames = 0 }

    override fun onDrawFrame(gl: GL10?) {
        com.example.check.SceneBeat.drawn()
        if (empties > 0) {
            GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            if (--empties > 0) return
            prepare()
        }
        val now = SystemClock.uptimeMillis()
        val dt = min((now - last).coerceAtLeast(1), 100L) / 1000f
        last = now
        val l = light
        val want = view
        if (broken || l == null || want == null) { GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        // From one place to another: close the eyes for a moment.
        val old = shown
        val spot = if (old != null && old.place != want.place && fade > 0f) { fade = (fade - dt * 3f).coerceAtLeast(0f); old } else { fade = min(1f, fade + dt * 1.4f); want }
        shown = spot
        val here = spot.masaa
        val from = SystemClock.elapsedRealtimeNanos()

        val scene = (if (here) hall else mataf) ?: return
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthMask(true)
        GLES30.glDepthFunc(GLES30.GL_ALWAYS)
        GLES30.glBindVertexArray(empty)
        use(scene, l, spot, here)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, cloth)
        GLES30.glUniform1i(at(scene, "uCloth"), 0)
        one(scene, "uGuide", if (guide) 1f else 0f)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)

        val group = if (here) between else around
        group.move(dt)
        val count = if (crowd) group.size else group.size / 6
        group.farFirst(spot.x, spot.z, sorted, count)
        bytes.clear()
        bytes.asFloatBuffer().put(sorted, 0, count * Pilgrims.STRIDE)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffer)
        GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, count * Pilgrims.STRIDE * 4, bytes)
        GLES30.glBindVertexArray(each)
        val p = people ?: return
        use(p, l, spot, here)
        one(p, "uShade", if (here) 0f else 1f)
        GLES30.glDepthMask(false)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ONE, GLES30.GL_ONE)
        one(p, "uFlat", 1f)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, count)
        one(p, "uFlat", 0f)
        GLES30.glDrawArraysInstanced(GLES30.GL_TRIANGLE_STRIP, 0, 4, count)
        measure(from)
    }

    /** Times whole frames now and then, and asks for a smaller picture until one takes 14 ms or less. */
    private fun measure(from: Long) {
        frames++
        if (frames in 3..6) {
            pixel.clear()
            GLES30.glReadPixels(0, 0, 1, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixel)
            val ns = SystemClock.elapsedRealtimeNanos() - from
            spent = if (frames == 3) ns else min(spent, ns)
        }
        if (frames == 6) {
            val ms = spent / 1e6f
            val short = min(width, height)
            Log.i(TAG, "The Haram: ${width}x$height in ${ms.toInt()} ms on ${GLES30.glGetString(GLES30.GL_RENDERER)}")
            if (ms > 14f && size > SMALLEST) {
                size = (min(size, short) * kotlin.math.sqrt(11f / ms)).toInt().coerceIn(SMALLEST, FULL)
                onSize(size)
            }
        }
        if (!told && frames >= 2) { told = true; onReady(true); Log.i(TAG, "The Haram can be seen") }
    }

    private fun use(p: Program, l: MosqueLight, spot: HaramView, inside: Boolean) {
        GLES30.glUseProgram(p.id)
        val y = spot.yaw; val t = spot.pitch
        val f = floatArrayOf(sin(y) * cos(t), sin(t), cos(y) * cos(t))
        val r = floatArrayOf(-cos(y), 0f, sin(y))
        val u = floatArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0])
        GLES30.glUniformMatrix3fv(at(p, "uLook"), 1, false, r + u + f, 0)
        GLES30.glUniform2f(at(p, "uScreen"), width.toFloat(), height.toFloat())
        val z = if (width > height) zoom * 0.62f else zoom
        one(p, "uZoom", z); one(p, "uPixel", 2 * z / height)
        // An axis that is exactly 0 would divide by zero in the boxes.
        GLES30.glUniform3f(at(p, "uEye"), spot.x + 1e-4f, spot.y, spot.z + 1e-4f)
        one(p, "uTime", (SystemClock.uptimeMillis() % 3_600_000L) / 1000f)
        one(p, "uFade", fade * fade * (3 - 2 * fade))
        three(p, "uSun", l.sun)
        three(p, "uSunColor", if (inside) DARK else l.sunColor)
        three(p, "uSkyTop", l.skyTop); three(p, "uSkyLow", l.skyLow); three(p, "uAmbient", l.ambient)
        three(p, "uMoon", l.moon); three(p, "uSunTrue", l.trueSun)
        one(p, "uMoonLit", l.moonLit); one(p, "uStars", l.stars)
        one(p, "uLamps", if (inside) 1f else HaramLight.lamps(l))
        one(p, "uExposure", if (inside) 0.75f else HaramLight.exposure(l))
    }

    private fun one(p: Program, name: String, v: Float) = GLES30.glUniform1f(at(p, name), v)
    private fun three(p: Program, name: String, v: FloatArray) = GLES30.glUniform3f(at(p, name), v[0], v[1], v[2])
    private fun at(p: Program, name: String): Int = p.at.getOrPut(name) { GLES30.glGetUniformLocation(p.id, name) }
    private fun asset(name: String) = context.assets.open("haram/$name").bufferedReader().use { it.readText() }

    private fun program(vertex: String, fragment: String): Program {
        val p = GLES30.glCreateProgram()
        val ok = IntArray(1)
        for ((type, source) in listOf(GLES30.GL_VERTEX_SHADER to vertex, GLES30.GL_FRAGMENT_SHADER to fragment)) {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, source)
            GLES30.glCompileShader(s)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { GLES30.glGetShaderInfoLog(s) }
            GLES30.glAttachShader(p, s)
        }
        GLES30.glLinkProgram(p)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { GLES30.glGetProgramInfoLog(p) }
        return Program(p)
    }

    companion object {
        private const val TAG = "Haram"
        /** The height of the eyes. */
        const val EYE = 1.65f
        const val FULL = 1080
        private const val SMALLEST = 270
        private const val EMPTIES = 4
        private val DARK = floatArrayOf(0f, 0f, 0f)
        private const val VERTEX = "#version 300 es\nvoid main() { vec2 p = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 4.0 - 1.0; gl_Position = vec4(p, 0.0, 1.0); }"

        /**
         * The words that are stitched on the cloth, white on black. They are ayat about the House,
         * from the app's own mushaf text; the choice and the lettering are not those of the real cloth.
         */
        fun embroidery(context: Context): Bitmap {
            val b = Bitmap.createBitmap(2048, 2048, Bitmap.Config.ARGB_8888)
            val c = Canvas(b)
            c.drawColor(Color.BLACK)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 150f; textAlign = Paint.Align.CENTER; typeface = ResourcesCompat.getFont(context, R.font.uthmanic_hafs) }
            fun write(words: String, middle: Float, wide: Float, most: Float, flat: Float) {
                val k = min(most, wide / paint.measureText(words).coerceAtLeast(1f))
                c.save(); c.translate(1024f, middle); c.scale(k, min(1f, k * flat)); c.drawText(words, 0f, 42f, paint); c.restore()
            }
            // The curtain is narrow and tall, so its half of the picture is squeezed upright.
            BELT.forEachIndexed { i, (s, a, n) -> write(words(context, s, a, n), i * 256f + 128f, 1960f, 1.6f, 1.35f) }
            CURTAIN.forEachIndexed { i, (s, a, n) -> write(words(context, s, a, n), 1024f + 130f + i * 95f, 1450f, 2f, 0.32f) }
            return b
        }

        /** From the start of an ayah up to a place where one may stop. */
        private fun words(context: Context, surah: Int, ayah: Int, count: Int): String =
            Quran.ayahsOfSurah(context, surah).first { it.number == ayah }.text.split(' ').let { w -> if (count == 0) w else w.take(count) }.joinToString(" ")

        private val BELT = listOf(Triple(2, 125, 6), Triple(3, 96, 0), Triple(22, 29, 0), Triple(106, 3, 0))
        private val CURTAIN = listOf(Triple(112, 1, 0), Triple(112, 2, 0))
    }
}
