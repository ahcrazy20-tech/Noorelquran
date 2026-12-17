package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.R

object NoorNotifications {

    const val CHANNEL_PRAYER = "noor_prayer_adhan"
    const val CHANNEL_ADHKAR = "noor_adhkar_alerts"
    const val CHANNEL_QUIET = "noor_quiet_info"
    const val CHANNEL_SALAWAT = "noor_salawat"
    const val CHANNEL_UPDATES = "noor_updates"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_PRAYER, "الأذان ومواقيت الصلاة", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "تنبيه عند دخول وقت كل صلاة"
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 400, 200, 400)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ADHKAR, "الأذكار والورد اليومي", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "تذكير بأذكار الصباح والمساء وورد الختمة"
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_QUIET, "دعاء ما بعد الأذان", NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_SALAWAT, "الصلاة على النبي ﷺ", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "تذكير دوري بالصلاة على النبي ﷺ (الصوت يشغّله التطبيق نفسه)"
                setSound(null, null)
                enableVibration(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_UPDATES, "تحديثات التطبيق", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "إشعار عند توفر نسخة جديدة من نور المرتل"
            }
        )
    }

    fun canPost(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun post(context: Context, id: Int, title: String, body: String, isPrayer: Boolean, openTab: String? = null): Boolean {
        ensureChannels(context)
        if (!canPost(context)) return false
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setClassName(context, "com.example.MainActivity")
        if (openTab != null) {
            launch.putExtra(com.example.widget.NoorWidgets.EXTRA_OPEN_TAB, openTab)
            launch.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            id,
            launch,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val notification = NotificationCompat.Builder(context, if (isPrayer) CHANNEL_PRAYER else CHANNEL_ADHKAR)
            .setSmallIcon(R.drawable.ic_stat_noor)
            .setColor(0xFFD4AF37.toInt())
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(if (isPrayer) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setCategory(if (isPrayer) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_REMINDER)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .build()
        return try {
            NotificationManagerCompat.from(context).notify(id, notification)
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
