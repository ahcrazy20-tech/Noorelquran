package com.example.seerah

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** One picture of the journey: where the eye is (kilometres on a land, metres in the mosque) and how far the road has been travelled. */
class SeerahView(val land: Land?, val x: Float, val y: Float, val z: Float, val head: Float, val pitch: Float, val travelled: Float)

/** Draws the land from its measured heights with the road on it, and the Prophet's Mosque as it was first built. */
class SeerahRenderer(private val context: Context) : GLSurfaceView.Renderer {
    @Volatile var view: SeerahView? = null
    @Volatile var zoom = 0.85f
    /** Filled by the screen, off the main thread. */
    @Volatile var lands: Map<Land, LandHeights> = emptyMap()
    var onReady: (Boolean) -> Unit = {}
    var onSize: (Int) -> Unit = {}

    private class Program(val id: Int) { val at = HashMap<String, Int>() }
    /** What the graphics chip keeps of a land. */
    private class Ground(val heights: Int, val relief: Int, val points: IntArray, val indices: Int, val count: Int, val road: Int, val roadCount: Int)

    private var programs: Map<String, Program> = emptyMap()
    private val grounds = HashMap<Land, Ground>()
    private var empty = 0
    private var ribbon = 0
    private var broken = false
    /** Empty pictures before the shaders are made, so that the main thread never waits for them (see MosqueRenderer). */
    private var empties = 0
    private var width = 1
    private var height = 1
    private var fade = 0f
    private var shown: SeerahView? = null
    private var last = 0L
    private var frames = 0
    private var timed: Boolean? = null
    private var spent = 0L
    private var size = FULL
    private var told = false
    private val pixel = ByteBuffer.allocateDirect(4)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        broken = false; told = false; fade = 0f; frames = 0; grounds.clear(); programs = emptyMap()
        empties = EMPTIES
    }

    private fun prepare() {
        try {
            val common = "#version 300 es\n" + asset("haram/common.glsl")
            programs = mapOf(
                "land" to program(asset("seerah/land.vert.glsl"), common + asset("seerah/land.frag.glsl")),
                "sky" to program(VERTEX, common + asset("seerah/sky.frag.glsl")),
                "road" to program(asset("seerah/road.vert.glsl"), asset("seerah/road.frag.glsl")),
                "mosque" to program(VERTEX, common + asset("seerah/mosque.glsl"))
            )
            val id = IntArray(2)
            GLES30.glGenVertexArrays(2, id, 0); empty = id[0]; ribbon = id[1]
        } catch (e: Exception) {
            Log.w(TAG, "This phone cannot draw the journey", e)
            broken = true
            onReady(false)
        }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { width = w; height = h; frames = 0 }

    override fun onDrawFrame(gl: GL10?) {
        com.example.check.SceneBeat.drawn()
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        GLES30.glDepthMask(true)
        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)
        if (empties > 0) { if (--empties == 0) prepare(); return }
        val now = SystemClock.uptimeMillis()
        val dt = min((now - last).coerceAtLeast(1), 100L) / 1000f
        last = now
        val want = view
        if (broken || want == null) return
        // From one land to another: close the eyes for a moment, and open them when the new one is there.
        val old = shown
        val spot = when {
            old != null && old.land != want.land && fade > 0f -> { fade = (fade - dt * 2.5f).coerceAtLeast(0f); old }
            want.land != null && lands[want.land] == null -> { fade = 0f; shown = null; return }
            else -> { fade = min(1f, fade + dt * 1.2f); want }
        }
        shown = spot
        // A land and the mosque do not cost the same: time each when it comes.
        if (timed != (spot.land == null)) { timed = spot.land == null; frames = 0 }
        val from = SystemClock.elapsedRealtimeNanos()
        GLES30.glViewport(0, 0, width, height)
        GLES30.glEnable(GLES30.GL_DEPTH_TEST)
        GLES30.glDepthFunc(GLES30.GL_LEQUAL)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        if (spot.land == null) {
            use("mosque", SeerahLight.NOON, spot)
            GLES30.glBindVertexArray(empty)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        } else drawLand(spot, spot.land)
        measure(from)
    }

    private fun drawLand(spot: SeerahView, land: Land) {
        val g = grounds.getOrPut(land) { upload(lands.getValue(land)) }
        GLES30.glBindVertexArray(empty)
        GLES30.glDepthMask(false)
        use("sky", land.light, spot)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glDepthMask(true)

        val p = use("land", land.light, spot)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, g.heights)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE1); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, g.relief)
        GLES30.glUniform1i(at(p, "uHeight"), 0); GLES30.glUniform1i(at(p, "uRelief"), 1)
        GLES30.glUniform2i(at(p, "uGrid"), g.points[0], g.points[1])
        GLES30.glUniform2f(at(p, "uSpan"), land.wide, land.long)
        one(p, "uTall", land.tall); one(p, "uHaze", land.haze); one(p, "uFine", land.fine)
        three(p, "uLava", land.lava)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, g.indices)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, g.count, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)

        val r = use("road", land.light, spot)
        one(r, "uWide", 0.0055f); one(r, "uAt", spot.travelled); one(r, "uDash", if (land == Land.ROAD) 160f else 900f)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFuncSeparate(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA, GLES30.GL_ONE, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glBindVertexArray(ribbon)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, g.road)
        for ((i, n, start) in listOf(Triple(0, 4, 0), Triple(1, 3, 16))) {
            GLES30.glEnableVertexAttribArray(i)
            GLES30.glVertexAttribPointer(i, n, GLES30.GL_FLOAT, false, 28, start)
        }
        GLES30.glDrawArrays(GLES30.GL_TRIANGLE_STRIP, 0, g.roadCount)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
    }

    private fun upload(h: LandHeights): Ground {
        val id = IntArray(2)
        GLES30.glGenTextures(2, id, 0)
        GLES30.glPixelStorei(GLES30.GL_UNPACK_ALIGNMENT, 1)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[0])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_R32F, h.columns, h.rows, 0, GLES30.GL_RED, GLES30.GL_FLOAT, h.heights)
        edges(GLES30.GL_NEAREST, GLES30.GL_NEAREST)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id[1])
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA8, h.columns, h.rows, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, h.relief)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        edges(GLES30.GL_LINEAR_MIPMAP_LINEAR, GLES30.GL_LINEAR)

        val w = h.columns / 2; val d = h.rows / 2
        val index = ByteBuffer.allocateDirect((w - 1) * (d - 1) * 6 * 4).order(ByteOrder.nativeOrder())
        val ints = index.asIntBuffer()
        val row = IntArray((w - 1) * 6)
        for (y in 0 until d - 1) {
            for (x in 0 until w - 1) {
                val a = y * w + x; val k = x * 6
                row[k] = a; row[k + 1] = a + w; row[k + 2] = a + 1; row[k + 3] = a + 1; row[k + 4] = a + w; row[k + 5] = a + w + 1
            }
            ints.put(row)
        }
        val road = roadOn(h)
        val points = ByteBuffer.allocateDirect(road.size * 4).order(ByteOrder.nativeOrder())
        points.asFloatBuffer().put(road)
        val buffer = IntArray(2)
        GLES30.glGenBuffers(2, buffer, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, buffer[0])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, index.capacity(), index, GLES30.GL_STATIC_DRAW)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, 0)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, buffer[1])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, points.capacity(), points, GLES30.GL_STATIC_DRAW)
        return Ground(id[0], id[1], intArrayOf(w, d), buffer[0], (w - 1) * (d - 1) * 6, buffer[1], road.size / 7)
    }

    private fun edges(small: Int, large: Int) {
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, small)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, large)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
    }

    /** Times whole frames when a new kind of place comes, and asks for a smaller picture until one takes 14 ms or less. */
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
            Log.i(TAG, "The journey: ${width}x$height in ${ms.toInt()} ms on ${GLES30.glGetString(GLES30.GL_RENDERER)}")
            if (ms > 14f && size > SMALLEST) {
                size = (min(size, min(width, height)) * sqrt(11f / ms)).toInt().coerceIn(SMALLEST, FULL)
                onSize(size)
            }
        }
        if (!told && frames >= 2) { told = true; onReady(true); Log.i(TAG, "The journey can be seen") }
    }

    private fun use(name: String, l: SeerahLight, spot: SeerahView): Program {
        val p = programs.getValue(name)
        GLES30.glUseProgram(p.id)
        GLES30.glUniformMatrix3fv(at(p, "uLook"), 1, false, look(spot.head, spot.pitch), 0)
        GLES30.glUniform2f(at(p, "uScreen"), width.toFloat(), height.toFloat())
        val z = if (width > height) zoom * 0.62f else zoom
        one(p, "uZoom", z); one(p, "uPixel", 2 * z / height)
        // An axis that is exactly 0 would divide by zero in the boxes.
        GLES30.glUniform3f(at(p, "uEye"), spot.x + 1e-4f, spot.y, spot.z + 1e-4f)
        one(p, "uTime", (SystemClock.uptimeMillis() % 3_600_000L) / 1000f)
        one(p, "uFade", fade * fade * (3 - 2 * fade))
        three(p, "uSun", l.sun); three(p, "uSunTrue", l.sun); three(p, "uSunColor", l.sunColor)
        three(p, "uSkyTop", l.skyTop); three(p, "uSkyLow", l.skyLow); three(p, "uAmbient", l.ambient)
        one(p, "uExposure", l.exposure)
        one(p, "uLamps", 0f); one(p, "uStars", 0f); one(p, "uMoonLit", 0f)
        return p
    }

    private fun one(p: Program, name: String, v: Float) = GLES30.glUniform1f(at(p, name), v)
    private fun three(p: Program, name: String, v: FloatArray) = GLES30.glUniform3f(at(p, name), v[0], v[1], v[2])
    private fun at(p: Program, name: String): Int = p.at.getOrPut(name) { GLES30.glGetUniformLocation(p.id, name) }
    private fun asset(name: String) = context.assets.open(name).bufferedReader().use { it.readText() }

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
        private const val TAG = "Seerah"
        const val FULL = 1080
        private const val SMALLEST = 270
        private const val EMPTIES = 4
        private const val VERTEX = "#version 300 es\nvoid main() { vec2 p = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 4.0 - 1.0; gl_Position = vec4(p, 1.0, 1.0); }"

        /** Right, up and forward for a [head] clockwise from north and a [pitch] upwards, in degrees. */
        fun look(head: Float, pitch: Float): FloatArray {
            val h = head * PI.toFloat() / 180; val t = pitch * PI.toFloat() / 180
            val f = floatArrayOf(sin(h) * cos(t), sin(t), -cos(h) * cos(t))
            val r = floatArrayOf(cos(h), 0f, sin(h))
            return r + floatArrayOf(r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]) + f
        }

        /** The ribbon of the road on [h]: two points for each place that lies on this land. Seven numbers a point: x, y, z, how far along, across x and z, which edge. */
        fun roadOn(h: LandHeights, pieces: Int = 1200): FloatArray {
            val x = FloatArray(pieces + 1); val z = FloatArray(pieces + 1)
            for (i in 0..pieces) Seerah.road(i / pieces.toFloat()).let { (lat, lon) -> x[i] = h.land.x(lon); z[i] = h.land.z(lat) }
            val out = ArrayList<Float>()
            for (i in 0..pieces) if (h.inside(x[i], z[i])) {
                val a = (i - 1).coerceAtLeast(0); val b = min(i + 1, pieces)
                val l = hypot(x[b] - x[a], z[b] - z[a]).coerceAtLeast(1e-6f)
                val y = h.ground(x[i], z[i])
                for (e in listOf(-1f, 1f)) out += listOf(x[i], y, z[i], i / pieces.toFloat(), -(z[b] - z[a]) / l, (x[b] - x[a]) / l, e)
            }
            return out.toFloatArray()
        }
    }
}
