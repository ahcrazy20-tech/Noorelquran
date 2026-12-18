package com.example.library

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

data class Radio(val id: Int, val name: String, val url: String)
data class LiveChannel(val id: Int, val name: String, val url: String)
data class AudioTafsirPart(val id: Int, val surah: Int, val name: String, val url: String)
data class TadabburClip(val id: Int, val title: String, val surahName: String, val surah: Int, val videoUrl: String?, val audioUrl: String?, val imageUrl: String?)
data class RecitationVideo(val id: Int, val reciter: String, val type: Int, val url: String, val thumb: String?)
data class VideoType(val id: Int, val name: String)
data class Riwaya(val id: Int, val name: String)
data class ReciterMoshaf(val reciterId: Int, val reciter: String, val moshafName: String, val rewayaId: Int, val server: String, val surahs: Set<Int>) {
    fun surahUrl(surah: Int) = server.trimEnd('/') + "/" + surah.toString().padStart(3, '0') + ".mp3"
}

/**
 * Client for the free mp3quran.net API v3: Quran radios, live channels (Makkah / Madinah), audio tafsir,
 * tadabbur clips, recitation videos and reciters of every riwayah. Answers are cached on the phone so
 * the lists still show offline.
 */
class Mp3Quran private constructor(private val context: Context) {
    private val http by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build() }
    private val dir get() = File(context.filesDir, "mp3quran").apply { mkdirs() }

    private suspend fun fetch(path: String, maxAgeHours: Int = 72, force: Boolean = false): JSONObject? = withContext(Dispatchers.IO) {
        val file = File(dir, path.replace(Regex("[^a-zA-Z0-9]"), "_") + ".json")
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < maxAgeHours * 3_600_000L
        if (fresh && !force) runCatching { return@withContext JSONObject(file.readText()) }
        val body = runCatching {
            http.newCall(Request.Builder().url("$BASE/$path").header("Accept", "application/json").get().build()).execute().use { r ->
                if (r.isSuccessful) r.body?.string() else null
            }
        }.getOrNull()
        val parsed = body?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (parsed != null) {
            runCatching { file.writeText(body) }
            parsed
        } else if (file.exists()) runCatching { JSONObject(file.readText()) }.getOrNull() else null
    }

    suspend fun radios(force: Boolean = false): List<Radio> {
        val arr = fetch("radios?language=ar", force = force)?.optJSONArray("radios") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            Radio(o.optInt("id"), o.optString("name").trim(), o.optString("url")).takeIf { it.url.startsWith("http") }
        }
    }

    suspend fun liveChannels(): List<LiveChannel> {
        val arr = fetch("live-tv?language=ar", maxAgeHours = 24)?.optJSONArray("livetv") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i ->
            val o = arr.optJSONObject(i) ?: return@mapNotNull null
            LiveChannel(o.optInt("id"), o.optString("name").trim(), o.optString("url")).takeIf { it.url.startsWith("http") }
        }
    }

    /** The audio tafsir works available (today: «الخلاصة من تفسير الطبري»). */
    suspend fun audioTafsirBooks(): List<Pair<Int, String>> {
        val arr = fetch("tafasir?language=ar")?.optJSONArray("tafasir") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { it.optInt("id") to it.optString("name") } }
    }

    suspend fun audioTafsir(tafsirId: Int): List<AudioTafsirPart> {
        val soar = fetch("tafsir?tafsir=$tafsirId&language=ar", maxAgeHours = 24 * 14)?.optJSONObject("tafasir")?.optJSONObject("soar") ?: return emptyList()
        val out = ArrayList<AudioTafsirPart>()
        soar.keys().forEach { k ->
            val arr = soar.optJSONArray(k) ?: return@forEach
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                out += AudioTafsirPart(o.optInt("id"), o.optInt("sura_id", k.toIntOrNull() ?: 0), o.optString("name"), o.optString("url"))
            }
        }
        return out.filter { it.url.startsWith("http") }.sortedWith(compareBy({ it.surah }, { it.id }))
    }

    suspend fun tadabbur(): List<TadabburClip> {
        val root = fetch("tadabor?language=ar", maxAgeHours = 24 * 7)?.optJSONObject("tadabor") ?: return emptyList()
        val out = ArrayList<TadabburClip>()
        root.keys().forEach { k ->
            val arr = root.optJSONArray(k) ?: return@forEach
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                fun str(n: String) = o.optString(n).takeIf { it.isNotBlank() && it != "null" }
                out += TadabburClip(
                    id = o.optInt("id"), title = o.optString("title").trim(), surahName = str("sora_name").orEmpty(),
                    surah = k.toIntOrNull() ?: 0, videoUrl = str("video_url"), audioUrl = str("audio_url"), imageUrl = str("image_url")
                )
            }
        }
        return out.filter { it.videoUrl != null || it.audioUrl != null }.sortedWith(compareBy({ it.surah }, { it.id }))
    }

    suspend fun videoTypes(): List<VideoType> {
        val arr = fetch("video_types?language=ar", maxAgeHours = 24 * 7)?.optJSONArray("video_types") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { VideoType(it.optInt("id"), it.optString("video_type")) } }
    }

    suspend fun videos(): List<RecitationVideo> {
        val arr = fetch("videos?language=ar", maxAgeHours = 24 * 7)?.optJSONArray("videos") ?: return emptyList()
        val out = ArrayList<RecitationVideo>()
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val vids = r.optJSONArray("videos") ?: continue
            for (j in 0 until vids.length()) {
                val v = vids.optJSONObject(j) ?: continue
                out += RecitationVideo(v.optInt("id"), r.optString("reciter_name"), v.optInt("video_type"), v.optString("video_url"), v.optString("video_thumb_url").takeIf { it.startsWith("http") })
            }
        }
        return out.filter { it.url.startsWith("http") }
    }

    suspend fun riwayat(): List<Riwaya> {
        val arr = fetch("riwayat?language=ar", maxAgeHours = 24 * 14)?.optJSONArray("riwayat") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let { Riwaya(it.optInt("id"), it.optString("name").trim()) } }
    }

    /** Every recording (moshaf) of every reciter, with its riwayah. */
    suspend fun recordings(): List<ReciterMoshaf> {
        val arr = fetch("reciters?language=ar", maxAgeHours = 24 * 7)?.optJSONArray("reciters") ?: return emptyList()
        val out = ArrayList<ReciterMoshaf>()
        for (i in 0 until arr.length()) {
            val r = arr.optJSONObject(i) ?: continue
            val ms = r.optJSONArray("moshaf") ?: continue
            for (j in 0 until ms.length()) {
                val m = ms.optJSONObject(j) ?: continue
                val list = m.optString("surah_list").split(',').mapNotNull { it.trim().toIntOrNull() }.toSet()
                val server = m.optString("server")
                if (!server.startsWith("http") || list.isEmpty()) continue
                out += ReciterMoshaf(r.optInt("id"), r.optString("name").trim(), m.optString("name").trim(), m.optInt("rewaya_id"), server, list)
            }
        }
        return out
    }

    companion object {
        private const val BASE = "https://www.mp3quran.net/api/v3"
        @Volatile private var instance: Mp3Quran? = null
        fun get(context: Context): Mp3Quran = instance ?: synchronized(this) {
            instance ?: Mp3Quran(context.applicationContext).also { instance = it }
        }
    }
}
