package com.example.sky

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import androidx.annotation.RequiresApi

/**
 * The sky of the user's city as the phone's wallpaper. It is drawn once a minute while it can be
 * seen, and for one second when the phone is opened, so it costs next to nothing.
 */
class SkyWallpaper : WallpaperService() {
    override fun onCreateEngine(): Engine = SkyEngine()

    private inner class SkyEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private var painter: SkyPainter? = null
        private var painterSouth = false
        private var width = 0
        private var height = 0
        private var shownAt = 0L
        private var lastColors = 0
        private val frame = object : Runnable { override fun run() = drawFrame() }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {
            super.onSurfaceChanged(holder, format, w, h)
            width = w
            height = h
            painter = null
            drawFrame()
        }

        override fun onVisibilityChanged(visible: Boolean) {
            handler.removeCallbacks(frame)
            if (visible) { shownAt = SystemClock.uptimeMillis(); drawFrame() }
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            handler.removeCallbacks(frame)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            handler.removeCallbacks(frame)
            super.onDestroy()
        }

        private fun drawFrame() {
            handler.removeCallbacks(frame)
            if (width <= 0 || height <= 0) return
            val place = SkyPlace.of(this@SkyWallpaper)
            val south = place.latitude < 0
            val p = painter?.takeIf { painterSouth == south } ?: SkyPainter(width, height, south, horizonAt = 0.86f).also { painter = it; painterSouth = south }
            // Opening the phone lets the last hour of the sky pass by.
            val k = ((SystemClock.uptimeMillis() - shownAt) / OPENING_MS).coerceIn(0f, 1f)
            val back = (1 - k) * (1 - k) * (1 - k) * 60 * SkyMath.MINUTE
            val now = System.currentTimeMillis()
            val sky = SkyMath.at(now - back.toLong(), place.latitude, place.longitude)
            val holder = surfaceHolder
            var c: Canvas? = null
            try {
                c = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) holder.lockHardwareCanvas() else holder.lockCanvas()
                if (c != null) p.draw(c, sky)
            } catch (e: IllegalStateException) {
                // The surface went away between the check and the drawing.
            } finally {
                if (c != null) runCatching { holder.unlockCanvasAndPost(c) }
            }
            if (k >= 1f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                val mid = SkyPainter.colorsAt(sky.sun.altitude)[1]
                if (mid != lastColors) { lastColors = mid; notifyColorsChanged() }
            }
            if (isVisible) handler.postDelayed(frame, if (k < 1f) 16L else SkyMath.MINUTE - now % SkyMath.MINUTE)
        }

        /** The phone's own colours follow the sky. */
        @RequiresApi(Build.VERSION_CODES.O_MR1)
        override fun onComputeColors(): WallpaperColors {
            val c = SkyPainter.colorsAt(SkyPlace.now(this@SkyWallpaper).sun.altitude)
            return WallpaperColors(Color.valueOf(c[1]), Color.valueOf(c[0]), Color.valueOf(c[2]))
        }
    }

    companion object {
        private const val OPENING_MS = 1100f

        /** Android's own page that shows the wallpaper and asks where to put it. */
        fun chooser(context: Context): Intent = Intent(WallpaperManager.ACTION_CHANGE_LIVE_WALLPAPER)
            .putExtra(WallpaperManager.EXTRA_LIVE_WALLPAPER_COMPONENT, ComponentName(context, SkyWallpaper::class.java))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        fun isOn(context: Context): Boolean = runCatching { WallpaperManager.getInstance(context).wallpaperInfo?.component == ComponentName(context, SkyWallpaper::class.java) }.getOrDefault(false)
    }
}
