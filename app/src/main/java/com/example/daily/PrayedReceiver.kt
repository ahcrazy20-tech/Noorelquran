package com.example.daily

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import com.example.domain.Prayer

/** "صلّيتها ✓" on the prayer notification: logs the prayer without opening the app. */
class PrayedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prayer = Prayer.entries.firstOrNull { it.name == intent.getStringExtra("prayer") } ?: return
        SalahLog.get(context).set(SalahLog.dayFor(prayer), prayer, SalahStatus.ON_TIME)
        NotificationManagerCompat.from(context).apply { cancel(7002); cancel(7003) }
        com.example.widget.NoorWidgets.updateAll(context)
        Toast.makeText(context, com.example.i18n.Tongue.say(context, "تقبّل الله — اتسجلت صلاة ${prayer.arabicName} ✓"), Toast.LENGTH_SHORT).show()
    }
}
