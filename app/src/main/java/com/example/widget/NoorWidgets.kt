package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.data.local.QuranStaticCatalog
import com.example.data.prefs.NoorPreferences
import com.example.data.quran.QuranTextStore
import com.example.domain.ArabicText
import com.example.domain.Prayer
import com.example.domain.PrayerTimesCalculator
import com.example.i18n.Tongue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

/** Home-screen widgets: next prayer with a live countdown, and the ayah of the day. */
object NoorWidgets {

    const val EXTRA_OPEN_SURAH = "open_surah"
    const val EXTRA_OPEN_AYAH = "open_ayah"
    const val EXTRA_OPEN_TAB = "open_tab"

    fun updateAll(context: Context) {
        val app = context.applicationContext
        val manager = AppWidgetManager.getInstance(app)
        val prayerIds = manager.getAppWidgetIds(ComponentName(app, PrayerWidgetProvider::class.java))
        if (prayerIds.isNotEmpty()) updatePrayer(app, manager, prayerIds)
        val ayahIds = manager.getAppWidgetIds(ComponentName(app, AyahWidgetProvider::class.java))
        val wirdIds = manager.getAppWidgetIds(ComponentName(app, WirdWidgetProvider::class.java))
        if (wirdIds.isNotEmpty()) updateWird(app, manager, wirdIds)
        if (ayahIds.isNotEmpty()) CoroutineScope(Dispatchers.IO).launch { updateAyah(app, manager, ayahIds) }
    }

    private fun openApp(context: Context, code: Int, configure: Intent.() -> Unit = {}): PendingIntent {
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .apply(configure)
        return PendingIntent.getActivity(context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun openPageIntent(context: Context, code: Int, page: String): PendingIntent = openApp(context, code) { putExtra(EXTRA_OPEN_TAB, page) }

    fun openSurahIntent(context: Context, code: Int, surah: Int, ayah: Int = 1): PendingIntent =
        openApp(context, code) { putExtra(EXTRA_OPEN_SURAH, surah); putExtra(EXTRA_OPEN_AYAH, ayah) }

    fun updatePrayer(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_prayer)
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, 8100) { putExtra(EXTRA_OPEN_TAB, "prayer") })
        val s = NoorPreferences.get(context).current
        val place = s.place
        if (place == null) {
            views.setTextViewText(R.id.widget_place, Tongue.say(context, "نور المرتل"))
            views.setTextViewText(R.id.widget_prayer_name, Tongue.say(context, "حدّد موقعك"))
            views.setTextViewText(R.id.widget_prayer_time, Tongue.say(context, "افتح التطبيق لحساب المواقيت"))
            views.setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime(), "", false)
        } else {
            val tz = TimeZone.getTimeZone(place.timeZoneId)
            val now = System.currentTimeMillis()
            val today = PrayerTimesCalculator.calculateFor(place.latitude, place.longitude, now, tz, s.effectiveMethod, s.asrSchool)
            val tomorrow = PrayerTimesCalculator.calculateFor(place.latitude, place.longitude, now + 86_400_000L, tz, s.effectiveMethod, s.asrSchool)
            val next = Prayer.entries.firstOrNull { today.epochMillis(it) > now }
            val (prayer, at, times) = if (next != null) Triple(next, today.epochMillis(next), today) else Triple(Prayer.FAJR, tomorrow.epochMillis(Prayer.FAJR), tomorrow)
            views.setTextViewText(R.id.widget_place, Tongue.say(context, "${place.nameArabic} • ${hijriToday(tz, s.hijriAdjustment)}"))
            views.setTextViewText(R.id.widget_prayer_name, Tongue.say(context, prayer.arabicName))
            views.setTextViewText(R.id.widget_prayer_time, Tongue.say(context, "الأذان ${ArabicText.toArabicDigits(times.formatted(prayer))}"))
            views.setChronometer(R.id.widget_countdown, SystemClock.elapsedRealtime() + (at - now), null, true)
            views.setChronometerCountDown(R.id.widget_countdown, true)
        }
        manager.updateAppWidget(ids, views)
    }

    fun updateWird(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val views = RemoteViews(context.packageName, R.layout.widget_wird)
        val today = com.example.data.khatmah.epochDayOf(System.currentTimeMillis())
        fun ar(n: Int) = ArabicText.toArabicDigits(n.toString())
        val k = com.example.data.khatmah.KhatmahStore.get(context).all.value.filter { !it.isFinished }.maxByOrNull { it.resumeAt }
        if (k != null) {
            val done = k.doneToday(today)
            val target = k.todayTarget(today).coerceAtLeast(1)
            views.setTextViewText(R.id.wird_title, Tongue.say(context, if (done >= target) "وردك خلص النهارده ✓" else "فاضل ${ar(target - done)} من ${ar(target)} صفحة"))
            views.setTextViewText(R.id.wird_sub, Tongue.say(context, "${k.title} • ${ar(k.done * 100 / com.example.data.khatmah.MUSHAF_PAGES)}٪"))
            views.setProgressBar(R.id.wird_progress, target, done.coerceAtMost(target), false)
        } else {
            val s = NoorPreferences.get(context).current
            val name = QuranStaticCatalog.allSurahs.firstOrNull { it.number == s.lastSurah }?.nameArabic.orEmpty()
            views.setTextViewText(R.id.wird_title, Tongue.say(context, "كمّل سورة $name"))
            views.setTextViewText(R.id.wird_sub, Tongue.say(context, "صفحة ${ar(s.lastPage)}"))
            views.setProgressBar(R.id.wird_progress, 604, s.lastPage, false)
        }
        val plan = com.example.daily.HifzPlanStore.get(context).apply { refresh() }.state.value.today
        views.setTextViewText(R.id.wird_hifz, Tongue.say(context, if (plan == null || plan.tasks.isEmpty()) "الحفظ: —" else "الحفظ: ${ar(plan.done)}/${ar(plan.tasks.size)}"))
        views.setTextViewText(R.id.wird_salah, Tongue.say(context, "الصلوات: ${ar(com.example.daily.SalahLog.get(context).state.value.day(today).prayedCount)}/٥"))
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, 8300) { putExtra(EXTRA_OPEN_TAB, "today") })
        val s = NoorPreferences.get(context).current
        views.setOnClickPendingIntent(
            R.id.wird_continue,
            if (k != null && k.resumeSurah > 0) openSurahIntent(context, 8301, k.resumeSurah, k.resumeAyah.coerceAtLeast(1))
            else openSurahIntent(context, 8301, s.lastSurah, s.lastAyah)
        )
        manager.updateAppWidget(ids, views)
    }

    private fun hijriToday(tz: TimeZone, adjustment: Int): String = runCatching {
        val cal = Calendar.getInstance(tz)
        cal.add(Calendar.DAY_OF_YEAR, adjustment)
        val icu = android.icu.util.Calendar.getInstance(android.icu.util.ULocale("ar@calendar=islamic-umalqura"))
        icu.timeZone = android.icu.util.TimeZone.getTimeZone(tz.id)
        icu.timeInMillis = cal.timeInMillis
        com.example.domain.HijriDate(
            icu.get(android.icu.util.Calendar.YEAR),
            icu.get(android.icu.util.Calendar.MONTH) + 1,
            icu.get(android.icu.util.Calendar.DAY_OF_MONTH)
        ).formatArabic()
    }.getOrDefault("")

    /** Same ayah for everyone on a given day; prefers ayat of a comfortable length. */
    fun ayahOfTheDayNumber(store: QuranTextStore, cal: Calendar = Calendar.getInstance()): Int {
        val total = store.totalVerses.coerceAtLeast(1)
        val seed = cal.get(Calendar.YEAR) * 400 + cal.get(Calendar.DAY_OF_YEAR)
        var n = ((seed.toLong() * 2654435761L) % total).toInt().let { if (it < 0) -it else it } + 1
        repeat(40) {
            val len = store.verseByGlobal(n)?.text?.length ?: 0
            if (len in 40..230) return n
            n = n % total + 1
        }
        return n
    }

    suspend fun updateAyah(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val store = QuranTextStore.get(context)
        store.ensureLoaded()
        val v = store.verseByGlobal(ayahOfTheDayNumber(store)) ?: return
        val surahName = QuranStaticCatalog.allSurahs.firstOrNull { it.number == v.surah }?.nameArabic.orEmpty()
        val views = RemoteViews(context.packageName, R.layout.widget_ayah)
        views.setTextViewText(R.id.widget_ayah_text, "﴿${v.text}﴾")
        views.setTextViewText(R.id.widget_ayah_ref, Tongue.say(context, "سورة $surahName • ${ArabicText.toArabicDigits(v.ayah.toString())}"))
        views.setOnClickPendingIntent(R.id.widget_root, openApp(context, 8200) {
            putExtra(EXTRA_OPEN_SURAH, v.surah)
            putExtra(EXTRA_OPEN_AYAH, v.ayah)
        })
        manager.updateAppWidget(ids, views)
    }
}

/** "My day" widget: today's khatmah pages, the hifz plan and the five prayers, with a button to continue. */
class WirdWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        NoorWidgets.updateWird(context.applicationContext, appWidgetManager, appWidgetIds)
    }
}

class PrayerWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        NoorWidgets.updatePrayer(context, appWidgetManager, appWidgetIds)
    }
}

class AyahWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NoorWidgets.updateAyah(context.applicationContext, appWidgetManager, appWidgetIds)
            } finally {
                pending.finish()
            }
        }
    }
}
