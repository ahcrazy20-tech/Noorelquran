package com.example.seerah

import android.content.Context
import android.graphics.BitmapFactory
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The heights of a [Land], in kilometres above the sea, and what the light makes of them. Row 0 is the north. */
class LandHeights(val land: Land, val columns: Int, val rows: Int, private val km: FloatArray) {
    private fun at(x: Int, y: Int) = max(0f, km[y.coerceIn(0, rows - 1) * columns + x.coerceIn(0, columns - 1)])

    /** The ground as it is drawn, at a place in kilometres from the middle. */
    fun ground(x: Float, z: Float): Float {
        val a = ((x / land.wide + 0.5f) * (columns - 1)).coerceIn(0f, columns - 1.01f)
        val b = ((z / land.long + 0.5f) * (rows - 1)).coerceIn(0f, rows - 1.01f)
        val i = a.toInt(); val j = b.toInt(); val p = a - i; val q = b - j
        return ((at(i, j) * (1 - p) + at(i + 1, j) * p) * (1 - q) + (at(i, j + 1) * (1 - p) + at(i + 1, j + 1) * p) * q) * land.tall
    }

    fun inside(x: Float, z: Float) = abs(x) < land.wide / 2 && abs(z) < land.long / 2

    val heights: FloatBuffer get() = ByteBuffer.allocateDirect(km.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(km); position(0) }

    /** For every point: the way it faces in the first three bytes, and in the last how much of the sun reaches it past the mountains. */
    val relief: ByteBuffer by lazy {
        val sun = land.light.sun
        val cx = land.wide / (columns - 1); val cz = land.long / (rows - 1)
        val m = max(abs(sun[0]) / cx, abs(sun[2]) / cz)
        val dx = sun[0] / cx / m; val dz = sun[2] / cz / m; val rise = sun[1] / m / land.tall
        val out = ByteArray(columns * rows * 4)
        fun byte(v: Float) = (v.coerceIn(0f, 1f) * 255f + 0.5f).toInt().toByte()
        for (y in 0 until rows) for (x in 0 until columns) {
            val nx = -(at(x + 1, y) - at(x - 1, y)) / (2 * cx)
            val nz = -(at(x, y + 1) - at(x, y - 1)) / (2 * cz)
            val l = sqrt(nx * nx + 1 + nz * nz)
            val here = at(x, y)
            var lit = 1f
            var i = 1.5f
            while (i < 70f && lit > 0f) {
                val over = at((x + dx * i + 0.5f).toInt(), (y + dz * i + 0.5f).toInt()) - here - rise * i
                lit = min(lit, 0.5f - over / (rise * i * 0.35f + 1e-4f))
                i *= 1.12f
            }
            val k = (y * columns + x) * 4
            out[k] = byte(nx / l * 0.5f + 0.5f); out[k + 1] = byte(1 / l); out[k + 2] = byte(nz / l * 0.5f + 0.5f); out[k + 3] = byte(lit)
        }
        ByteBuffer.allocateDirect(out.size).put(out).apply { position(0) }
    }

    companion object {
        /** The file keeps a height in two bytes, red and green, counted from 20 metres below the sea. */
        fun read(context: Context, land: Land): LandHeights {
            val options = BitmapFactory.Options().apply { inScaled = false; inPremultiplied = false }
            val b = context.assets.open("seerah/${land.file}.webp").use { BitmapFactory.decodeStream(it, null, options) } ?: error("The heights of ${land.file} cannot be read")
            val px = IntArray(b.width * b.height)
            b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
            val h = LandHeights(land, b.width, b.height, FloatArray(px.size) { ((px[it] shr 8 and 0xFFFF) * land.step - 20f) / 1000f })
            b.recycle()
            return h
        }
    }
}
