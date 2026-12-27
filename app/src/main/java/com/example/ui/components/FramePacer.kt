package com.example.ui.components

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.Build
import android.os.PowerManager
import android.view.Choreographer

/**
 * Asks a 3D view for its pictures: sixty a second, however fast the screen is, because a 120 Hz phone
 * would draw twice as much for a slow walk. Thirty when the phone is hot or saving its battery.
 */
class FramePacer(private val view: GLSurfaceView) : Choreographer.FrameCallback {
    private val power = view.context.getSystemService(Context.POWER_SERVICE) as? PowerManager
    private var running = false
    private var last = 0L
    private var looked = 0L
    private var gap = FULL

    fun start() {
        if (running) return
        running = true; last = 0L; looked = 0L
        Choreographer.getInstance().postFrameCallback(this)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(this)
    }

    override fun doFrame(now: Long) {
        if (!running) return
        Choreographer.getInstance().postFrameCallback(this)
        if (now - looked > 2_000_000_000L) { looked = now; gap = if (tired()) HALF else FULL }
        if (now - last >= gap) { last = now; view.requestRender() }
    }

    private fun tired(): Boolean {
        val p = power ?: return false
        return p.isPowerSaveMode || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && p.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE)
    }

    internal companion object {
        /** A little under a sixtieth and a thirtieth of a second, because the screen's beats are never exact. */
        const val FULL = 15_000_000L
        const val HALF = 31_000_000L
    }
}
