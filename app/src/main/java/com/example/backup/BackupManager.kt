package com.example.backup

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.example.data.local.LocalAdhkarLogEntity
import com.example.data.local.LocalBookmarkEntity
import com.example.data.local.LocalRecitationEntity
import com.example.data.local.NoorLocalDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What the last backup / restore did, for the backup screen. */
data class BackupStatus(
    val lastAutoAt: Long = 0L,
    val lastAutoWhere: String = "",
    val driveUri: String? = null,
    val driveName: String? = null,
    val autoEnabled: Boolean = true,
    val everyDays: Int = 7,
    val includeAiKeys: Boolean = false,
    val lastError: String? = null
)

/** Short summary shown before a restore, so the user knows what the file holds. */
data class BackupSummary(
    val createdAt: Long,
    val appVersion: String,
    val khatmat: Int,
    val bookmarks: Int,
    val highlights: Int,
    val reflections: Int,
    val hifzPages: Int,
    val playlists: Int
)

/**
 * Backs up everything the user built in the app (khatmat, hifz plan, bookmarks and notes, highlights,
 * tadabbur notebook, playlists, stats, settings and alerts) into one JSON file, and restores it.
 *
 * Automatic backups: every [BackupStatus.everyDays] days a copy goes to Downloads/NoorAlMurattil (it
 * survives uninstalling the app) and, if the user picked one, over a file of their choice — for example
 * a file on Google Drive chosen with the system file picker.
 */
class BackupManager private constructor(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _status = MutableStateFlow(readStatus())
    val status: StateFlow<BackupStatus> = _status.asStateFlow()

    private fun readStatus() = BackupStatus(
        lastAutoAt = prefs.getLong("last_auto", 0L),
        lastAutoWhere = prefs.getString("last_where", "").orEmpty(),
        driveUri = prefs.getString("drive_uri", null),
        driveName = prefs.getString("drive_name", null),
        autoEnabled = prefs.getBoolean("auto", true),
        everyDays = prefs.getInt("every", 7),
        includeAiKeys = prefs.getBoolean("ai_keys", false),
        lastError = prefs.getString("last_error", null)
    )

    fun update(transform: (BackupStatus) -> BackupStatus) {
        val s = transform(_status.value)
        prefs.edit()
            .putBoolean("auto", s.autoEnabled).putInt("every", s.everyDays.coerceIn(1, 30))
            .putBoolean("ai_keys", s.includeAiKeys)
            .putString("drive_uri", s.driveUri).putString("drive_name", s.driveName)
            .apply()
        _status.value = s
    }

    /** Remembers a file picked with ACTION_CREATE_DOCUMENT (Drive, another cloud, SD card…) for automatic backups. */
    fun setAutoTarget(uri: Uri?, name: String?) {
        if (uri != null) runCatching {
            context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        }
        update { it.copy(driveUri = uri?.toString(), driveName = name) }
    }

    // ------------------------------------------------------------------ export

    suspend fun buildJson(): JSONObject = withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("format", FORMAT)
        root.put("createdAt", System.currentTimeMillis())
        root.put("appVersion", runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "")
        val p = JSONObject()
        val files = PREF_FILES + if (_status.value.includeAiKeys) listOf("noor_ai") else emptyList()
        files.forEach { name -> p.put(name, dumpPrefs(name)) }
        root.put("prefs", p)
        val dao = NoorLocalDatabase.getInstance(context).noorDao()
        root.put("bookmarks", JSONArray().apply {
            dao.snapshotBookmarks().forEach { b ->
                put(JSONObject().put("id", b.id).put("s", b.surahNumber).put("sn", b.surahName).put("a", b.ayahNumber)
                    .put("p", b.pageNumber).put("t", b.ayahSnippet).put("n", b.note).put("c", b.createdAtMillis))
            }
        })
        root.put("recitations", JSONArray().apply {
            runCatching { dao.observeRecitationSessions().first() }.getOrDefault(emptyList()).forEach { r ->
                put(JSONObject().put("id", r.id).put("s", r.surahNumber).put("sn", r.surahName).put("f", r.fromAyah).put("t", r.toAyah)
                    .put("acc", r.accuracyScore).put("m", r.mode).put("r", r.reciterName).put("c", r.createdAtMillis))
            }
        })
        root.put("adhkar", JSONArray().apply {
            runCatching { dao.observeAdhkarLogs().first() }.getOrDefault(emptyList()).takeLast(2000).forEach { l ->
                put(JSONObject().put("id", l.id).put("cat", l.category).put("z", l.zekrTitle).put("d", l.completedCount).put("tg", l.targetCount).put("c", l.createdAtMillis))
            }
        })
        // AI surah journeys are small and took a key + time to make: keep them too.
        root.put("journeys", JSONObject().apply {
            File(context.filesDir, "journeys").listFiles()?.filter { it.name.endsWith(".json") && it.length() < 200_000 }?.forEach { f ->
                runCatching { put(f.nameWithoutExtension, f.readText()) }
            }
        })
        root
    }

    private fun dumpPrefs(name: String): JSONObject {
        val sp = context.getSharedPreferences(name, Context.MODE_PRIVATE)
        val out = JSONObject()
        sp.all.forEach { (k, v) ->
            val e = when (v) {
                is String -> JSONObject().put("t", "s").put("v", v)
                is Int -> JSONObject().put("t", "i").put("v", v)
                is Long -> JSONObject().put("t", "l").put("v", v)
                is Float -> JSONObject().put("t", "f").put("v", v.toDouble())
                is Boolean -> JSONObject().put("t", "b").put("v", v)
                is Set<*> -> JSONObject().put("t", "set").put("v", JSONArray(v.map { it.toString() }))
                else -> null
            }
            if (e != null) out.put(k, e)
        }
        return out
    }

    fun summarize(root: JSONObject): BackupSummary {
        val p = root.optJSONObject("prefs") ?: JSONObject()
        fun prefString(file: String, key: String) = p.optJSONObject(file)?.optJSONObject(key)?.optString("v").orEmpty()
        val khatmat = runCatching { JSONArray(prefString("noor_khatmat", "list")).length() }.getOrDefault(0)
        val highlights = prefString("noor_highlights", "h").split(',').count { it.contains(':') }
        val reflections = runCatching { JSONArray(prefString("noor_journal", "list")).length() }.getOrDefault(0)
        val playlists = runCatching { JSONArray(prefString("noor_playlists", "lists")).length() }.getOrDefault(0)
        val hifz = p.optJSONObject("noor_hifz")?.let { h ->
            val raw = h.keys().asSequence().map { h.optJSONObject(it)?.optString("v").orEmpty() }.maxByOrNull { it.length }.orEmpty()
            runCatching { JSONArray(raw).length() }.getOrElse { runCatching { JSONObject(raw).length() }.getOrDefault(0) }
        } ?: 0
        return BackupSummary(
            createdAt = root.optLong("createdAt"), appVersion = root.optString("appVersion"),
            khatmat = khatmat, bookmarks = root.optJSONArray("bookmarks")?.length() ?: 0,
            highlights = highlights, reflections = reflections, hifzPages = hifz, playlists = playlists
        )
    }

    suspend fun exportTo(uri: Uri): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = buildJson().toString().toByteArray(Charsets.UTF_8)
            context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(bytes) } ?: error("تعذر فتح الملف للكتابة")
        }
    }

    /** A copy in the app cache, for sharing (WhatsApp to yourself, email, Drive app…). */
    suspend fun exportToCache(): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        File(dir, fileName()).also { it.writeText(buildJson().toString()) }
    }

    fun fileName(at: Long = System.currentTimeMillis()): String =
        "NoorAlMurattil-backup-" + SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(at)) + ".json"

    // ------------------------------------------------------------------ automatic

    /** Runs an automatic backup if one is due. Safe to call on every launch. */
    suspend fun autoBackupIfDue(now: Long = System.currentTimeMillis()): Boolean {
        val s = _status.value
        if (!s.autoEnabled) return false
        if (now - s.lastAutoAt < s.everyDays * 86_400_000L) return false
        return autoBackupNow(now)
    }

    suspend fun autoBackupNow(now: Long = System.currentTimeMillis()): Boolean = withContext(Dispatchers.IO) {
        val json = runCatching { buildJson().toString() }.getOrElse { return@withContext false }
        val places = ArrayList<String>()
        var error: String? = null
        runCatching { writeToDownloads(json, now); places += "التنزيلات/NoorAlMurattil" }.onFailure { error = it.message }
        _status.value.driveUri?.let { u ->
            runCatching {
                context.contentResolver.openOutputStream(Uri.parse(u), "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) } ?: error("")
                places += (_status.value.driveName ?: "الملف المختار")
            }.onFailure { error = "تعذر الكتابة في «${_status.value.driveName ?: "الملف المختار"}» — اختاره من جديد" }
        }
        if (places.isEmpty()) {
            // Last resort: inside the app's own folder (lost if the app is removed, but better than nothing).
            runCatching {
                val dir = context.getExternalFilesDir("backups") ?: File(context.filesDir, "backups")
                dir.mkdirs()
                File(dir, "latest.json").writeText(json)
                places += "مجلد التطبيق"
            }
        }
        prefs.edit().putLong("last_auto", now).putString("last_where", places.joinToString(" و ")).putString("last_error", error).apply()
        _status.value = readStatus()
        places.isNotEmpty()
    }

    private fun writeToDownloads(json: String, now: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            val dir = context.getExternalFilesDir("backups") ?: error("no storage")
            dir.mkdirs()
            File(dir, fileName(now)).writeText(json)
            return
        }
        val resolver = context.contentResolver
        val collection = MediaStore.Downloads.EXTERNAL_CONTENT_URI
        val relPath = Environment.DIRECTORY_DOWNLOADS + "/NoorAlMurattil/"
        // One file per day: replace today's copy, keep the last few.
        val name = fileName(now)
        val existing = ArrayList<Pair<Uri, String>>()
        resolver.query(
            collection, arrayOf(MediaStore.Downloads._ID, MediaStore.Downloads.DISPLAY_NAME),
            "${MediaStore.Downloads.RELATIVE_PATH}=?", arrayOf(relPath), "${MediaStore.Downloads.DATE_ADDED} DESC"
        )?.use { c ->
            while (c.moveToNext()) {
                existing += android.content.ContentUris.withAppendedId(collection, c.getLong(0)) to c.getString(1).orEmpty()
            }
        }
        existing.filter { it.second == name }.forEach { runCatching { resolver.delete(it.first, null, null) } }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "application/json")
            put(MediaStore.Downloads.RELATIVE_PATH, relPath)
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val uri = resolver.insert(collection, values) ?: error("تعذر إنشاء ملف في التنزيلات")
        resolver.openOutputStream(uri, "wt")?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
        values.clear()
        values.put(MediaStore.Downloads.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        existing.filter { it.second != name && it.second.startsWith("NoorAlMurattil-backup-") }.drop(KEEP - 1)
            .forEach { runCatching { resolver.delete(it.first, null, null) } }
    }

    // ------------------------------------------------------------------ restore

    suspend fun read(uri: Uri): Result<JSONObject> = withContext(Dispatchers.IO) {
        runCatching {
            val text = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("تعذر فتح الملف")
            val root = JSONObject(text)
            require(root.optString("format") == FORMAT) { "الملف ده مش نسخة احتياطية من نور المرتل" }
            root
        }
    }

    /**
     * Replaces the app's data with the backup. Bookmarks are merged (nothing is lost); everything else
     * takes the backup's value. The app must restart afterwards ([restartApp]).
     */
    suspend fun restore(root: JSONObject): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val p = root.optJSONObject("prefs") ?: JSONObject()
            p.keys().forEach { name ->
                if (name !in PREF_FILES && name != "noor_ai") return@forEach
                val data = p.optJSONObject(name) ?: return@forEach
                val ed = context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear()
                data.keys().forEach { k ->
                    val e = data.optJSONObject(k) ?: return@forEach
                    when (e.optString("t")) {
                        "s" -> ed.putString(k, e.optString("v"))
                        "i" -> ed.putInt(k, e.optInt("v"))
                        "l" -> ed.putLong(k, e.optLong("v"))
                        "f" -> ed.putFloat(k, e.optDouble("v").toFloat())
                        "b" -> ed.putBoolean(k, e.optBoolean("v"))
                        "set" -> ed.putStringSet(k, e.optJSONArray("v")?.let { a -> (0 until a.length()).map { a.getString(it) }.toSet() } ?: emptySet())
                    }
                }
                ed.commit()
            }
            val dao = NoorLocalDatabase.getInstance(context).noorDao()
            root.optJSONArray("bookmarks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.upsertBookmark(LocalBookmarkEntity(o.getString("id"), o.optLong("s"), o.optString("sn"), o.optLong("a"), o.optLong("p"), o.optString("t"), o.optString("n"), o.optLong("c")))
                }
            }
            root.optJSONArray("recitations")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.insertRecitationSession(LocalRecitationEntity(o.getString("id"), o.optLong("s"), o.optString("sn"), o.optLong("f"), o.optLong("t"), o.optLong("acc"), o.optString("m"), o.optString("r"), o.optLong("c")))
                }
            }
            root.optJSONArray("adhkar")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    dao.insertAdhkarLog(LocalAdhkarLogEntity(o.getString("id"), o.optString("cat"), o.optString("z"), o.optLong("d"), o.optLong("tg"), o.optLong("c")))
                }
            }
            root.optJSONObject("journeys")?.let { j ->
                val dir = File(context.filesDir, "journeys").apply { mkdirs() }
                j.keys().forEach { k -> if (k.all { it.isDigit() }) runCatching { File(dir, "$k.json").writeText(j.getString(k)) } }
            }
            Unit
        }
    }

    /** Restarts the app so every screen reads the restored data. */
    fun restartApp() {
        val launch = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(launch)
        Runtime.getRuntime().exit(0)
    }

    companion object {
        const val FORMAT = "noor-almurattil-backup-v1"
        private const val PREFS = "noor_backup"
        private const val KEEP = 4
        /** Every SharedPreferences file that holds the user's own data. AI keys ("noor_ai") only on request. */
        val PREF_FILES = listOf(
            "noor_settings", "noor_hub", "noor_khatmat", "noor_khatmah_track", "noor_stats", "noor_highlights", "noor_hifz",
            "noor_alerts", "noor_player", "noor_word_meanings", "noor_journal", "noor_playlists", "noor_library",
            "noor_deep", "noor_weak_words", "noor_confusions",
            "noor_daily", "noor_salah", "noor_hifz_plan", "noor_qiyam",
            "noor_fasting", "noor_ramadan", "noor_zakat", "noor_reciters", "noor_hisn", "noor_umrah", "noor_kids", "noor_home", "noor_routines", "noor_hajj", "noor_stories", "noor_mosque", "noor_haram", "noor_live", "noor_teacher", "noor_seerah", "noor_language", "noor_listening"
        )
        @Volatile private var instance: BackupManager? = null
        fun get(context: Context): BackupManager = instance ?: synchronized(this) {
            instance ?: BackupManager(context.applicationContext).also { instance = it }
        }
    }
}
