package com.example.mosque

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.os.SystemClock
import android.util.Log
import java.util.concurrent.atomic.AtomicReference
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** What to show: where from, and in what light. */
class MosqueScene(val spot: MosqueSpot, val light: MosqueLight)

/**
 * Draws the mosque. The hall is ray marched into a cube map, once for each place and light, a tile
 * at a time so that nothing stutters: first a small quick one, then a sharp one in the background.
 * After that a frame costs little: it looks around in the cube map and adds what moves, which is
 * the ayah, its light, its glow on the marble, and the dust.
 */
class MosqueRenderer(private val context: Context) : GLSurfaceView.Renderer {
    /** The head: radians to the right and up. */
    @Volatile var yaw = 0f
    @Volatile var pitch = 0.12f
    @Volatile var zoom = 0.85f
    @Volatile var ayahOn = true
    /** Told on the GL thread: true when the hall can be seen, null when this phone cannot draw it. */
    var onReady: (Boolean?) -> Unit = {}
    /** Told once, when it turns out that this phone draws slowly. */
    var onSlow: () -> Unit = {}

    private val wanted = AtomicReference<MosqueScene?>()
    private val nextAyah = AtomicReference<Bitmap?>()
    /** Bitmaps that were uploaded and can be painted again. */
    val spare = java.util.concurrent.ConcurrentLinkedQueue<Bitmap>()

    fun show(scene: MosqueScene) { wanted.set(scene) }
    fun write(ayah: Bitmap) { nextAyah.getAndSet(ayah)?.let { spare.add(it) } }

    private class Cube(val size: Int, val room: Int, val shape: Int)

    private var bake = 0
    private var view = 0
    private var frame = 0
    private var vao = 0
    private var text = 0
    private var textSize = 0 to 0
    private val names = HashMap<Int, HashMap<String, Int>>()
    private var width = 1
    private var height = 1
    private var broken = false
    /**
     * Compiling takes seconds on a slow phone, and Android's main thread waits for the first picture of a new surface.
     * So a few empty pictures go out first, and the app keeps answering while the shaders are made.
     */
    private var empties = 0

    private var scene: MosqueScene? = null
    private var small: Cube? = null
    private var big: Cube? = null
    private var job: Job? = null
    private var sharp = 0f
    private var fade = 0f
    private var textOn = 0f
    private var voice = 0f
    private var seenYaw = 0f
    private var seenPitch = 0f
    private var started = false
    private var lastFrame = 0L
    private var pixelsPerMs = 0f
    private var frameMs = 16f

    private class Job(val scene: MosqueScene, val cube: Cube, val passes: Int, val quick: Boolean) { var pass = 0; var face = 0; var y = 0; var x = 0 }

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        // A new context: everything from the old one is gone.
        names.clear(); scene = null; small = null; big = null; job = null; textSize = 0 to 0; fade = 0f; sharp = 0f; started = false; broken = false
        empties = EMPTIES
    }

    private fun prepare() {
        try {
            val scene = asset("scene.glsl")
            bake = program("#version 300 es\nprecision highp float;\nprecision highp int;\n$scene${asset("bake.glsl")}")
            view = program("#version 300 es\n${asset("view.glsl")}")
        } catch (e: Exception) {
            Log.w(TAG, "This phone cannot draw the mosque", e)
            broken = true
            onReady(null)
            return
        }
        val id = IntArray(1)
        GLES30.glGenFramebuffers(1, id, 0); frame = id[0]
        GLES30.glGenVertexArrays(1, id, 0); vao = id[0]
        GLES30.glGenTextures(1, id, 0); text = id[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, text)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        val empty = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, empty, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glPixelStorei(GLES30.GL_PACK_ALIGNMENT, 1)
        lastPicture?.let { nextAyah.compareAndSet(null, it) }
    }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { width = w; height = h }

    override fun onDrawFrame(gl: GL10?) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glClearColor(0f, 0f, 0f, 1f)
        if (empties > 0) {
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT)
            if (--empties > 0) return
            prepare()
            lastFrame = SystemClock.uptimeMillis()
        }
        if (broken) { GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        val now = SystemClock.uptimeMillis()
        frameMs = (now - lastFrame).coerceIn(1, 1_000).toFloat()
        val dt = min(frameMs, 100f) / 1000f
        lastFrame = now
        GLES30.glBindVertexArray(vao)

        val want = wanted.get()
        if (want != null && want !== scene) {
            // Lower the light, then walk to the new place.
            fade = (fade - dt * 3f).coerceAtLeast(0f)
            if (fade == 0f || small == null) { scene = want; begin(want); fade = 0f }
        } else if (job?.quick != true && small != null) fade = min(1f, fade + dt * 1.1f)

        work()
        upload()

        textOn += ((if (ayahOn && textSize.first > 0) 1f else 0f) - textOn) * min(1f, dt * 3f)
        voice += (MosqueSound.voice() - voice) * min(1f, dt * 9f)
        if (!started) { seenYaw = yaw; seenPitch = pitch; started = true }
        val follow = min(1f, dt * 14f)
        seenYaw += (yaw - seenYaw) * follow
        seenPitch += (pitch - seenPitch) * follow
        look()
    }

    // ---- Baking ----

    private fun begin(want: MosqueScene) {
        val s = small ?: cube(SMALL).also { small = it }
        sharp = 0f
        job = Job(want, s, 1, quick = true)
        // Bake the quick one at once: a fraction of a second even on a modest phone.
        if (pixelsPerMs == 0f) measure(want, s)
        if (6f * SMALL * SMALL / pixelsPerMs < 500f) while (job?.quick == true) tile(job!!, SMALL)
    }

    /** How many pixels of the hall this phone draws in a millisecond. */
    private fun measure(want: MosqueScene, cube: Cube) {
        target(cube, 4); light(want, cube, 0)
        fun time(size: Int): Long {
            val from = SystemClock.elapsedRealtimeNanos()
            GLES30.glScissor(cube.size / 2 - size / 2, cube.size / 2 - size / 2, size, size)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
            finish()
            return SystemClock.elapsedRealtimeNanos() - from
        }
        time(8) // the first draw also pays for the last step of compiling
        val ms = time(64) / 1e6f
        pixelsPerMs = 64f * 64f / ms.coerceAtLeast(0.05f)
        if (pixelsPerMs < 1_500f) onSlow()
        Log.i(TAG, "The hall: ${pixelsPerMs.toInt()} pixels a millisecond on ${GLES30.glGetString(GLES30.GL_RENDERER)}")
    }

    private val pixel = java.nio.ByteBuffer.allocateDirect(4)
    /** Waits until everything is really drawn. */
    private fun finish() { pixel.clear(); GLES30.glReadPixels(0, 0, 1, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixel) }

    /** The sharpest cube map this phone bakes in a few seconds and has room for. */
    private fun bestSize(): Int {
        val memory = (context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager)
            .let { m -> android.app.ActivityManager.MemoryInfo().also { m.getMemoryInfo(it) } }
        val gb = memory.totalMem / 1e9
        val most = if (gb > 7) 2048 else if (gb > 3.5) 1024 else 512
        var size = 512
        while (size * 2 <= most && 6f * (size * 2) * (size * 2) / pixelsPerMs < 5_000f) size *= 2
        return size
    }

    /** Spends a slice of this frame on the bake. */
    private fun work() {
        val j = job ?: return
        // Nothing is on screen during the quick bake, so take most of the time. After it, never more
        // than about as long as the frame itself takes.
        val budget = pixelsPerMs * if (j.quick) 80f else (frameMs * 0.6f).coerceIn(7f, 500f)
        var spent = 0f
        while (job === j && spent < budget) {
            // Small enough for a slow phone, big enough not to waste a fast one.
            val side = when { budget < 40 * 40 -> 32; budget < 80 * 80 -> 64; budget < 160 * 160 -> 128; else -> 256 }
            spent += tile(j, side)
        }
    }

    private fun tile(j: Job, side: Int): Float {
        val n = j.cube.size
        target(j.cube, FACES[j.face])
        light(j.scene, j.cube, j.pass)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_CONSTANT_ALPHA, GLES30.GL_ONE_MINUS_CONSTANT_ALPHA)
        GLES30.glBlendColor(0f, 0f, 0f, 1f / (j.pass + 1))
        val w = min(side, n - j.x)
        val h = min(side, n - j.y)
        GLES30.glScissor(j.x, j.y, w, h)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_SCISSOR_TEST)
        j.x += side
        if (j.x >= n) { j.x = 0; j.y += side }
        if (j.y >= n) { j.y = 0; j.face++ }
        if (j.face == 6) {
            j.face = 0; j.pass++
            GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, j.cube.room)
            GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_CUBE_MAP)
            if (j.quick) {
                onReady(true)
                Log.i(TAG, "The hall can be seen")
                val size = bestSize()
                val seconds = 6f * size * size / pixelsPerMs / 1000
                // A very slow phone keeps the small one.
                if (seconds > 32) { job = null; Log.i(TAG, "The hall stays at ${j.cube.size}"); return (w * h).toFloat() }
                val b = big?.takeIf { it.size == size } ?: run { big?.let(::drop); cube(size) }
                big = b
                job = Job(j.scene, b, if (seconds > 5) 1 else PASSES, quick = false)
            } else {
                if (sharp == 0f) sharp = 0.001f
                if (j.pass >= j.passes) { job = null; Log.i(TAG, "The hall is ready at ${j.cube.size}") }
            }
        }
        return (w * h).toFloat()
    }

    private fun target(cube: Cube, face: Int) {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, frame)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, cube.room, 0)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT1, GLES30.GL_TEXTURE_CUBE_MAP_POSITIVE_X + face, cube.shape, 0)
        GLES30.glDrawBuffers(2, intArrayOf(GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_COLOR_ATTACHMENT1), 0)
        GLES30.glViewport(0, 0, cube.size, cube.size)
        GLES30.glEnable(GLES30.GL_SCISSOR_TEST)
        GLES30.glUseProgram(bake)
        GLES30.glUniform1i(at(bake, "uFace"), face)
    }

    private fun light(want: MosqueScene, cube: Cube, pass: Int) {
        val l = want.light
        three("uSun", l.sun); three("uSunColor", l.sunColor); three("uSkyTop", l.skyTop); three("uSkyLow", l.skyLow)
        three("uAmbient", l.ambient); three("uMoon", l.moon); three("uSunTrue", l.trueSun); three("uEye", want.spot.eye)
        GLES30.glUniform1f(at(bake, "uLamps"), l.lamps)
        GLES30.glUniform1f(at(bake, "uStars"), l.stars)
        GLES30.glUniform1f(at(bake, "uMoonLit"), l.moonLit)
        GLES30.glUniform1f(at(bake, "uSize"), cube.size.toFloat())
        GLES30.glUniform1f(at(bake, "uPixel"), (PI / 2 / cube.size).toFloat())
        GLES30.glUniform3f(at(bake, "uShift"), SHIFT_X[pass], SHIFT_Y[pass], pass.toFloat())
    }

    private fun three(name: String, v: FloatArray) = GLES30.glUniform3f(at(bake, name), v[0], v[1], v[2])

    // ---- The frame ----

    private fun look() {
        val s = scene
        val rough = small
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
        if (s == null || rough == null || fade <= 0f) { GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        val fine = big?.takeIf { sharp > 0f } ?: rough
        if (sharp > 0f) sharp = min(1f, sharp + 0.03f)
        GLES30.glUseProgram(view)
        cubeAt(0, "uRough", rough.room); cubeAt(1, "uRoom", fine.room); cubeAt(2, "uShape", fine.shape)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, text)
        GLES30.glUniform1i(at(view, "uText"), 3)
        val y = seenYaw.toDouble()
        val p = seenPitch.toDouble()
        val fx = (sin(y) * cos(p)).toFloat(); val fy = sin(p).toFloat(); val fz = (cos(y) * cos(p)).toFloat()
        val rx = cos(y).toFloat(); val rz = -sin(y).toFloat()
        GLES30.glUniformMatrix3fv(at(view, "uLook"), 1, false, floatArrayOf(rx, 0f, rz, fy * rz, fz * rx - fx * rz, -fy * rx, fx, fy, fz), 0)
        one("uSharp", sharp)
        GLES30.glUniform2f(at(view, "uScreen"), width.toFloat(), height.toFloat())
        // The same width of view when the phone lies on its side.
        one("uZoom", if (width > height) zoom * 0.62f else zoom)
        GLES30.glUniform3f(at(view, "uEye"), s.spot.eye[0], s.spot.eye[1], s.spot.eye[2])
        GLES30.glUniform4f(at(view, "uPanel"), s.spot.panel[0], s.spot.panel[1], s.spot.panel[2], s.spot.panel[3])
        one("uPanelTall", if (textSize.first > 0) textSize.second / textSize.first.toFloat() else 0.68f)
        one("uTextOn", textOn); one("uVoice", voice)
        one("uTime", (SystemClock.uptimeMillis() % 3_600_000L) / 1000f)
        one("uExposure", s.light.exposure(s.spot.outdoors)); one("uFadeIn", fade * fade * (3 - 2 * fade)); one("uDust", if (s.spot.outdoors) 0f else s.light.dust)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
    }

    private fun one(name: String, v: Float) = GLES30.glUniform1f(at(view, name), v)
    private fun cubeAt(unit: Int, name: String, id: Int) {
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0 + unit)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, id)
        GLES30.glUniform1i(at(view, name), unit)
    }

    private var lastPicture: Bitmap? = null

    private fun upload() {
        val b = nextAyah.getAndSet(null) ?: return
        GLES30.glActiveTexture(GLES30.GL_TEXTURE3)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, text)
        if (textSize != (b.width to b.height)) { GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, b, 0); textSize = b.width to b.height }
        else GLUtils.texSubImage2D(GLES30.GL_TEXTURE_2D, 0, 0, 0, b)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        // Kept in case Android takes the drawing surface away.
        lastPicture?.takeIf { it !== b }?.let { spare.add(it) }
        lastPicture = b
    }

    // ---- GL odds and ends ----

    private fun cube(size: Int): Cube {
        val ids = IntArray(2)
        GLES30.glGenTextures(2, ids, 0)
        ids.forEachIndexed { i, id ->
            GLES30.glBindTexture(GLES30.GL_TEXTURE_CUBE_MAP, id)
            GLES30.glTexStorage2D(GLES30.GL_TEXTURE_CUBE_MAP, if (i == 0) 32 - Integer.numberOfLeadingZeros(size) else 1, GLES30.GL_RGBA8, size, size)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_MIN_FILTER, if (i == 0) GLES30.GL_LINEAR_MIPMAP_LINEAR else GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_MAG_FILTER, if (i == 0) GLES30.GL_LINEAR else GLES30.GL_NEAREST)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE)
            GLES30.glTexParameteri(GLES30.GL_TEXTURE_CUBE_MAP, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE)
        }
        return Cube(size, ids[0], ids[1])
    }

    private fun drop(c: Cube) = GLES30.glDeleteTextures(2, intArrayOf(c.room, c.shape), 0)

    private fun asset(name: String) = context.assets.open("mosque/$name").bufferedReader().use { it.readText() }

    private fun at(program: Int, name: String): Int = names.getOrPut(program) { HashMap() }.getOrPut(name) { GLES30.glGetUniformLocation(program, name) }

    private fun program(fragment: String): Int {
        val p = GLES30.glCreateProgram()
        for ((type, source) in listOf(GLES30.GL_VERTEX_SHADER to VERTEX, GLES30.GL_FRAGMENT_SHADER to fragment)) {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, source)
            GLES30.glCompileShader(s)
            val ok = IntArray(1)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { GLES30.glGetShaderInfoLog(s) }
            GLES30.glAttachShader(p, s)
        }
        GLES30.glLinkProgram(p)
        val ok = IntArray(1)
        GLES30.glGetProgramiv(p, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { GLES30.glGetProgramInfoLog(p) }
        return p
    }

    private companion object {
        const val TAG = "Mosque"
        const val SMALL = 256
        const val EMPTIES = 4
        const val PASSES = 4
        /** Ahead first, behind last. */
        val FACES = intArrayOf(4, 2, 3, 0, 1, 5)
        val SHIFT_X = floatArrayOf(0f, 0.25f, -0.25f, 0.4f)
        val SHIFT_Y = floatArrayOf(0f, -0.3f, 0.3f, 0.1f)
        const val VERTEX = "#version 300 es\nvoid main() { vec2 p = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 4.0 - 1.0; gl_Position = vec4(p, 0.0, 1.0); }"
    }
}
