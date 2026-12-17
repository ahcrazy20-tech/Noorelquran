package com.example.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.FileProvider
import com.example.BuildConfig
import com.example.R
import com.example.notifications.NoorNotifications
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val sizeBytes: Long
)

/**
 * In-app updates from the project's GitHub Releases: checks for a newer build, downloads the APK
 * and hands it to Android's installer, which updates the app in place (same signing key), so the
 * user never has to uninstall.
 */
object AppUpdater {
    private const val TAG = "AppUpdater"
    private const val LATEST = "https://api.github.com/repos/ahcrazy20-tech/Noorelquran/releases/latest"
    private const val NOTIFICATION_ID = 7600
    private val APK_NAME = Regex("""NoorAlMurattil-([\w.]+)-(\d+)\.apk""")

    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    /** Returns the newest release if it is newer than the installed app, else null. */
    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(LATEST).header("Accept", "application/vnd.github+json").build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("تعذر الاتصال بخادم التحديثات (${r.code})")
            val json = JSONObject(r.body?.string().orEmpty())
            val assets = json.optJSONArray("assets") ?: return@withContext null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                val m = APK_NAME.matchEntire(a.optString("name")) ?: continue
                val code = m.groupValues[2].toIntOrNull() ?: continue
                if (code <= BuildConfig.VERSION_CODE) return@withContext null
                return@withContext UpdateInfo(
                    versionCode = code,
                    versionName = m.groupValues[1],
                    notes = json.optString("body").lines()
                        .filterNot { it.startsWith("Co-Authored-By") || it.startsWith("Claude-Session") }
                        .joinToString("\n").trim(),
                    apkUrl = a.optString("browser_download_url"),
                    sizeBytes = a.optLong("size")
                )
            }
            null
        }
    }

    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Int) -> Unit): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        dir.listFiles()?.forEach { if (!it.name.endsWith("-${info.versionCode}.apk")) it.delete() }
        val target = File(dir, "noor-${info.versionCode}.apk")
        if (target.exists() && info.sizeBytes > 0 && target.length() == info.sizeBytes) return@withContext target
        val tmp = File(dir, target.name + ".part")
        http.newCall(Request.Builder().url(info.apkUrl).build()).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("فشل تنزيل التحديث (${r.code})")
            val body = r.body ?: throw IllegalStateException("فشل تنزيل التحديث")
            val total = body.contentLength().takeIf { it > 0 } ?: info.sizeBytes
            body.byteStream().use { input ->
                tmp.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var read: Int
                    var done = 0L
                    var lastPct = -1
                    while (input.read(buf).also { read = it } >= 0) {
                        coroutineContext.ensureActive()
                        out.write(buf, 0, read)
                        done += read
                        val pct = if (total > 0) ((done * 100) / total).toInt() else 0
                        if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                    }
                }
            }
        }
        if (info.sizeBytes > 0 && tmp.length() != info.sizeBytes) {
            tmp.delete()
            throw IllegalStateException("الملف لم يكتمل، حاول مرة أخرى")
        }
        tmp.renameTo(target)
        target
    }

    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the "allow installs from this app" screen (needed once). */
    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** Background check: posts a notification when a new version exists (once per version). */
    suspend fun checkAndNotify(context: Context) {
        val info = runCatching { check() }.onFailure { Log.w(TAG, "update check failed", it) }.getOrNull() ?: return
        val prefs = context.getSharedPreferences("noor_updates", Context.MODE_PRIVATE)
        if (prefs.getInt("notified", 0) >= info.versionCode) return
        NoorNotifications.ensureChannels(context)
        if (!NoorNotifications.canPost(context)) return
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
            ?: Intent().setClassName(context, "com.example.MainActivity")
        val n = NotificationCompat.Builder(context, NoorNotifications.CHANNEL_UPDATES)
            .setSmallIcon(R.drawable.ic_stat_noor)
            .setColor(0xFFD4AF37.toInt())
            .setContentTitle("تحديث جديد لنور المرتل (${info.versionName})")
            .setContentText("افتح التطبيق واضغط «تحديث الآن» — بدون حذف أو فقدان بياناتك")
            .setContentIntent(PendingIntent.getActivity(context, NOTIFICATION_ID, launch, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            .setAutoCancel(true)
            .build()
        runCatching {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n)
            prefs.edit().putInt("notified", info.versionCode).apply()
        }
    }
}
