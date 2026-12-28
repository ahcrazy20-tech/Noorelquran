package com.example.stories

import android.content.Context
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.util.Log
import java.nio.ByteBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/** Draws the reel with OpenGL ES 3, on whatever surface is current. All calls come from one GL thread. */
class StoryPainter(private val context: Context) {
    private class Program(val id: Int) { val at = HashMap<String, Int>() }

    private val programs = HashMap<World, Program>()
    private val common by lazy { asset("common.glsl") }
    private var empty = 0
    private val pixel = ByteBuffer.allocateDirect(4)

    /** Forgets what belonged to a lost context. */
    fun begin() {
        programs.clear()
        val id = IntArray(1)
        GLES30.glGenVertexArrays(1, id, 0); empty = id[0]
    }

    /** Draws the reel as it is now over the whole viewport. */
    fun draw(reel: FilmReel, width: Int, height: Int) {
        val look = reel.look ?: return
        val p = programOf(look.world)
        val n = reel.now
        GLES30.glUseProgram(p.id)
        GLES30.glViewport(0, 0, width, height)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glDisable(GLES30.GL_DEPTH_TEST)
        val inside = look.world.file == "cave" || look.world == World.FORGE
        val yaw = reel.sway() * RAD * if (inside) 1.4f else 1f
        val tilt = (n[13] + .5f * sin(reel.time * .17f)) * RAD
        val f = floatArrayOf(sin(yaw) * cos(tilt), sin(tilt), cos(yaw) * cos(tilt))
        val r = floatArrayOf(cos(yaw), 0f, -sin(yaw))
        val u = floatArrayOf(f[1] * r[2] - f[2] * r[1], f[2] * r[0] - f[0] * r[2], f[0] * r[1] - f[1] * r[0])
        GLES30.glUniformMatrix3fv(at(p, "uLook"), 1, false, r + u + f, 0)
        GLES30.glUniform2f(at(p, "uScreen"), width.toFloat(), height.toFloat())
        GLES30.glUniform1f(at(p, "uZoom"), n[14])
        GLES30.glUniform1f(at(p, "uTime"), reel.time % 3600f)
        GLES30.glUniform1f(at(p, "uSeed"), reel.seed % 97f)
        GLES30.glUniform1f(at(p, "uFade"), reel.fade * reel.fade * (3 - 2 * reel.fade))
        GLES30.glUniform3f(at(p, "uEye"), 0f, n[11], n[12] + look.world.push * (1f - exp(-reel.here / 40f)))
        toward(p, "uSun", n[0], n[1]); toward(p, "uMoon", n[2], n[3])
        GLES30.glUniform4f(at(p, "uAir"), n[4], n[5], n[6], reel.flash())
        GLES30.glUniform4f(at(p, "uP"), n[7], n[8], n[9], n[10])
        GLES30.glBindVertexArray(empty)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3)
        GLES30.glBindVertexArray(0)
    }

    /** Waits until everything asked for is drawn. */
    fun settle() { pixel.clear(); GLES30.glReadPixels(0, 0, 1, 1, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, pixel) }

    fun prepare(world: World) { programOf(world) }

    private fun toward(p: Program, name: String, height: Float, side: Float) =
        GLES30.glUniform3f(at(p, name), sin(side * RAD) * cos(height * RAD), sin(height * RAD), cos(side * RAD) * cos(height * RAD))

    private fun at(p: Program, name: String): Int = p.at.getOrPut(name) { GLES30.glGetUniformLocation(p.id, name) }
    private fun asset(name: String) = context.assets.open("story/$name").bufferedReader().use { it.readText() }

    private fun programOf(world: World): Program = programs.getOrPut(world) {
        val from = SystemClock.elapsedRealtime()
        val id = GLES30.glCreateProgram()
        val ok = IntArray(1)
        val fragment = "#version 300 es\n" + common + "const int KIND = ${world.kind};\n" + asset("${world.file}.glsl")
        for ((type, source) in listOf(GLES30.GL_VERTEX_SHADER to VERTEX, GLES30.GL_FRAGMENT_SHADER to fragment)) {
            val s = GLES30.glCreateShader(type)
            GLES30.glShaderSource(s, source)
            GLES30.glCompileShader(s)
            GLES30.glGetShaderiv(s, GLES30.GL_COMPILE_STATUS, ok, 0)
            check(ok[0] != 0) { "$world: " + GLES30.glGetShaderInfoLog(s) }
            GLES30.glAttachShader(id, s)
            GLES30.glDeleteShader(s)
        }
        GLES30.glLinkProgram(id)
        GLES30.glGetProgramiv(id, GLES30.GL_LINK_STATUS, ok, 0)
        check(ok[0] != 0) { "$world: " + GLES30.glGetProgramInfoLog(id) }
        Log.i(TAG, "World $world built in ${SystemClock.elapsedRealtime() - from} ms")
        Program(id)
    }

    companion object {
        const val TAG = "Story"
        private const val RAD = (Math.PI / 180).toFloat()
        private const val VERTEX = "#version 300 es\nvoid main() { vec2 p = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 4.0 - 1.0; gl_Position = vec4(p, 0.0, 1.0); }"
    }
}

/** Shows the film on screen. */
class StoryRenderer(context: Context) : GLSurfaceView.Renderer {
    /** Written by the screen on every frame. */
    @Volatile var look: Look? = null
    var onReady: (Boolean) -> Unit = {}
    /** Asks for a picture of another size, with its short side this long. */
    var onSize: (Int) -> Unit = {}

    private val painter = StoryPainter(context)
    private val reel = FilmReel()
    private var width = 1
    private var height = 1
    private var last = 0L
    private var broken = false
    private var told = false
    private var frames = 0
    private var spent = 0L
    private var changes = 0

    /** The short side of the picture asked for. What one film learns, the next starts from. */
    val size: Int get() = known

    /** When the next picture may be asked for: a phone that is slow at them gets time for everything else. */
    @Volatile var due = 0L
        private set
    private var cost = 0L

    /** Empty frames still to be shown: the app's main thread waits for the first one, and building a world takes a while. */
    private var blank = 0
    private var waited = 0

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) { painter.begin(); blank = 3; broken = false; told = false; frames = 0; changes = 0 }

    override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) { width = w; height = h; frames = 0 }

    override fun onDrawFrame(gl: GL10?) {
        com.example.check.SceneBeat.drawn()
        val now = SystemClock.uptimeMillis()
        val dt = (now - last).coerceIn(0L, 500L) / 1000f
        last = now
        // The surface may still be at full size, which a slow phone could spend seconds on.
        if (blank == 1 && min(width, height) > size + 2 && waited++ < 30) blank++
        if (blank > 0) { blank--; GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        look?.let(reel::aim)
        if (reel.step(dt)) { frames = 0; changes = 0; Log.i(StoryPainter.TAG, "On screen: ${reel.look?.world}") }
        if (broken || reel.look == null) { GLES30.glClearColor(0f, 0f, 0f, 1f); GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT); return }
        try {
            painter.prepare(reel.look!!.world)
            val from = SystemClock.elapsedRealtimeNanos()
            painter.draw(reel, width, height)
            measure(from)
            due = if (cost > 40) SystemClock.uptimeMillis() + min(cost * 2, 1500L) else 0L
        } catch (e: Exception) {
            Log.w(StoryPainter.TAG, "This phone cannot draw the story", e)
            broken = true
            onReady(false)
            return
        }
        // Building a world takes a moment; that moment is not part of the film.
        last = SystemClock.uptimeMillis().let { if (frames <= 1) it else last }
        if (!told && frames >= 2) { told = true; onReady(true) }
    }

    /**
     * Times a few frames of every world and asks for the size this phone can draw in [BUDGET]. It starts
     * small, so that no phone is ever stuck on one huge picture.
     */
    private fun measure(from: Long) {
        frames++
        if (frames > 6) return
        painter.settle()
        val ns = SystemClock.elapsedRealtimeNanos() - from
        // The first frames of a world are slower than the rest, unless the phone is far too slow for this size.
        spent = if (frames <= 3) ns else min(spent, ns)
        if (frames == 6 || (frames == 2 && ns > 150_000_000L)) {
            frames = 6
            val ms = spent / 1e6f
            cost = ms.toLong()
            Log.i(StoryPainter.TAG, "${reel.look?.world}: ${width}x$height in ${ms.toInt()} ms")
            val now = min(size, min(width, height))
            val fit = fit(now, ms)
            if (fit != now && changes < 4) { changes++; known = fit; onSize(fit) }
        }
    }

    companion object {
        const val FULL = 900
        private const val START = 300
        private const val SMALLEST = 160
        @Volatile private var known = START
        /** Thirty pictures a second, with time left for the phone to stay cool. */
        private const val BUDGET = 16f

        /** The size to go to from [now], where a picture takes [ms]. The same one when it is right already. */
        internal fun fit(now: Int, ms: Float): Int =
            if (ms in BUDGET * .4f..BUDGET) now else (now * sqrt(BUDGET * .8f / ms.coerceAtLeast(.1f))).toInt().coerceIn(SMALLEST, FULL)
    }
}

/**
 * The film inside a video that is being saved: it is drawn at a size the phone can manage and
 * stretched to the frame. The words are written over it at full size.
 */
class StoryShot(private val context: Context, private val lookAt: (Long) -> Look, private val lengthMs: Long) {
    private val painter = StoryPainter(context)
    private val reel = FilmReel()
    private var w = 0
    private var h = 0
    private var buffer = 0
    private var last = 0L

    fun begin(width: Int, height: Int) {
        painter.begin()
        val looks = (0..lengthMs step 500).map(lookAt).distinctBy { it.world }
        val id = IntArray(1)
        fun canvas(short: Int) {
            val k = short / min(width, height).toFloat()
            w = (width * k).toInt(); h = (height * k).toInt()
            if (buffer != 0) { id[0] = buffer; GLES30.glDeleteFramebuffers(1, id, 0) }
            GLES30.glGenFramebuffers(1, id, 0); buffer = id[0]
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, buffer)
            GLES30.glGenRenderbuffers(1, id, 0)
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, id[0])
            GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_RGBA8, w, h)
            GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_RENDERBUFFER, id[0])
            check(GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER) == GLES30.GL_FRAMEBUFFER_COMPLETE) { "framebuffer" }
        }
        // The slowest world decides the size.
        canvas(TRIAL)
        val worst = looks.maxOfOrNull { l ->
            val test = FilmReel().apply { aim(l); step(0f) }
            painter.prepare(l.world)
            (0 until 3).minOf { val t = SystemClock.elapsedRealtimeNanos(); painter.draw(test, w, h); painter.settle(); SystemClock.elapsedRealtimeNanos() - t }
        } ?: 0L
        val short = (TRIAL * sqrt(PER_FRAME / (worst / 1e6f).coerceAtLeast(.1f))).toInt().coerceIn(160, 1080)
        Log.i(StoryPainter.TAG, "Saving at $short: ${looks.size} worlds, the slowest ${worst / 1_000_000} ms at $TRIAL")
        canvas(short)
        reel.aim(lookAt(0)); reel.step(0f)
        last = 0L
    }

    /** Draws the moment [ms] into the frame that is current. Moments come in order. */
    fun draw(ms: Long, width: Int, height: Int) {
        reel.aim(lookAt(ms))
        reel.step((ms - last) / 1000f)
        last = ms
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, buffer)
        painter.draw(reel, w, h)
        GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, buffer)
        GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, 0)
        GLES30.glBlitFramebuffer(0, 0, w, h, 0, 0, width, height, GLES30.GL_COLOR_BUFFER_BIT, GLES30.GL_LINEAR)
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
        GLES30.glViewport(0, 0, width, height)
    }

    companion object { private const val TRIAL = 360; private const val PER_FRAME = 24f }
}
