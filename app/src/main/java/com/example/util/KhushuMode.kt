package com.example.util

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Khushu mode: silences every notification while reading (alarms, and so the adhan, still sound)
 * and restores the user's previous Do Not Disturb setting afterwards.
 */
object KhushuMode {
    private const val PREFS = "noor_khushu"

    fun hasAccess(context: Context): Boolean =
        context.getSystemService(NotificationManager::class.java)?.isNotificationPolicyAccessGranted == true

    fun requestAccess(context: Context) {
        runCatching {
            context.startActivity(Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** Returns true when notifications were actually silenced. */
    fun apply(context: Context, on: Boolean): Boolean {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!nm.isNotificationPolicyAccessGranted) return false
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return runCatching {
            if (on) {
                if (!prefs.contains("previous")) prefs.edit().putInt("previous", nm.currentInterruptionFilter).apply()
                nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALARMS)
            } else {
                val previous = prefs.getInt("previous", NotificationManager.INTERRUPTION_FILTER_ALL)
                nm.setInterruptionFilter(previous)
                prefs.edit().remove("previous").apply()
            }
            true
        }.getOrDefault(false)
    }
}
