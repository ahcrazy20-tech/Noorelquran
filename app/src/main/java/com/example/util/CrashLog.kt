package com.example.util

import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.BuildConfig
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Keeps the last crash on the device so the next launch can explain it and the user can send it.
 * Only Kotlin/Java crashes can be caught here; native crashes are guarded where they can happen.
 */
object CrashLog {
    private const val FILE = "last_crash.txt"

    fun install(context: Context) {
        val app = context.applicationContext
        runCatching { noteSystemExit(app) }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        if (previous is Handler) return
        Thread.setDefaultUncaughtExceptionHandler(Handler(app, previous))
    }

    /**
     * Endings no Java handler can catch: native crashes (the on-device AI), freezes, and Android 17
     * stopping an app that went over its memory limit. Android tells us the reason on the next start.
     */
    private fun noteSystemExit(app: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val prefs = app.getSharedPreferences("noor_exit", Context.MODE_PRIVATE)
        val am = app.getSystemService(android.app.ActivityManager::class.java) ?: return
        val last = am.getHistoricalProcessExitReasons(app.packageName, 0, 1).firstOrNull() ?: return
        val seen = prefs.getLong("seen", -1L)
        prefs.edit().putLong("seen", last.timestamp).apply()
        // The first run after installing this version only remembers where to start from.
        if (seen < 0L || last.timestamp <= seen || File(app.filesDir, FILE).exists()) return
        val description = last.description.orEmpty()
        val why = when {
            last.reason == android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "كراش في مكتبة داخلية (native)"
            last.reason == android.app.ApplicationExitInfo.REASON_ANR -> "التطبيق علّق ومبقاش يستجيب (ANR)"
            last.reason == 17 || description.contains("MemoryLimiter") -> "أندرويد قفل التطبيق لأنه استهلك ذاكرة كتير (غالباً الموديل المحلي)"
            else -> return
        }
        File(app.filesDir, FILE).writeText(
            "نور المرتل ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE}\n" +
                "$why\n$description\nPSS ${last.pss / 1024} MB\n" + waitingFor(last)
        )
    }

    /** For a freeze: what the main thread was doing, which is all that is needed to find the cause. */
    private fun waitingFor(exit: android.app.ApplicationExitInfo): String {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || exit.reason != android.app.ApplicationExitInfo.REASON_ANR) return ""
        return runCatching {
            exit.traceInputStream?.bufferedReader()?.useLines { lines ->
                lines.dropWhile { !it.startsWith("\"main\"") }.takeWhile { it.isNotBlank() }.take(45).joinToString("\n", prefix = "\n")
            }
        }.getOrNull().orEmpty()
    }

    private class Handler(val app: Context, val previous: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(t: Thread, e: Throwable) {
            runCatching {
                val sw = StringWriter()
                e.printStackTrace(PrintWriter(sw))
                File(app.filesDir, FILE).writeText(
                    "نور المرتل ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\n" +
                        "${Build.MANUFACTURER} ${Build.MODEL} • Android ${Build.VERSION.RELEASE}\n" +
                        "Thread: ${t.name}\n\n" + sw.toString().take(12_000)
                )
            }
            previous?.uncaughtException(t, e)
        }
    }

    /** The crash report from the previous run, if any. */
    fun pending(context: Context): String? = File(context.filesDir, FILE).takeIf { it.exists() }?.readText()

    fun clear(context: Context) {
        File(context.filesDir, FILE).delete()
    }

    fun share(context: Context, report: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "تقرير خطأ نور المرتل")
            putExtra(Intent.EXTRA_TEXT, report)
        }
        context.startActivity(Intent.createChooser(send, "إرسال تقرير الخطأ").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
