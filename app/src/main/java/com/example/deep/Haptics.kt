package com.example.deep

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Small, meaningful vibrations (sajdah ayah, page turn, a found ayah, a milestone). */
object Haptics {
    enum class Kind { TICK, SAJDAH, FOUND, MILESTONE, WRONG }

    fun play(context: Context, kind: Kind) {
        if (!DeepSettingsStore.get(context).current.haptics) return
        val vibrator: Vibrator = runCatching {
            if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java).defaultVibrator
            else @Suppress("DEPRECATION") context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }.getOrNull() ?: return
        if (!vibrator.hasVibrator()) return
        runCatching {
            if (Build.VERSION.SDK_INT >= 29) {
                val effect = when (kind) {
                    Kind.TICK -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                    Kind.FOUND -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_DOUBLE_CLICK)
                    Kind.WRONG -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                    // A slow, gentle "bow": two soft swells.
                    Kind.SAJDAH -> VibrationEffect.createWaveform(longArrayOf(0, 120, 180, 260), intArrayOf(0, 70, 0, 120), -1)
                    Kind.MILESTONE -> VibrationEffect.createWaveform(longArrayOf(0, 60, 80, 60, 80, 220), intArrayOf(0, 120, 0, 160, 0, 255), -1)
                }
                vibrator.vibrate(effect)
            } else if (Build.VERSION.SDK_INT >= 26) {
                val ms = when (kind) { Kind.TICK -> 15L; Kind.FOUND -> 40L; Kind.WRONG -> 60L; Kind.SAJDAH -> 300L; Kind.MILESTONE -> 400L }
                vibrator.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION") vibrator.vibrate(30L)
            }
        }
    }
}
