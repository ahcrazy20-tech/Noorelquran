package com.example.data.remote

import android.content.Context
import com.example.data.model.DownloadedSurahAudio
import com.example.data.model.ReciterInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

/**
 * Downloads a surah ayah-by-ayah into app storage so it plays offline (with ayah highlighting).
 * Files: filesDir/quran_audio/{reciterId}/{surah}/{ayah}.mp3
 */
class AudioDownloadManager(private val context: Context) {

    companion object {
        const val SURAH_FILE = "surah.full"
    }

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val baseDir: File get() = File(context.filesDir, "quran_audio")

    fun ayahFile(reciterId: String, surah: Int, ayah: Int): File =
        File(File(File(baseDir, reciterId), surah.toString()), "$ayah.mp3")

    /** Full-surah recording (continuous playback) saved next to the ayah files of the same surah. */
    fun surahFile(reciterId: String, surah: Int): File =
        File(File(File(baseDir, reciterId), surah.toString()), SURAH_FILE)

    fun ayahUrl(reciter: ReciterInfo, globalAyahNumber: Int): String =
        "${reciter.ayahAudioBaseUrl}/$globalAyahNumber.mp3"

    fun listDownloads(ayahCounts: (Int) -> Int): List<DownloadedSurahAudio> {
        val result = mutableListOf<DownloadedSurahAudio>()
        baseDir.listFiles()?.filter { it.isDirectory }?.forEach { reciterDir ->
            reciterDir.listFiles()?.filter { it.isDirectory }?.forEach { surahDir ->
                val surah = surahDir.name.toIntOrNull() ?: return@forEach
                val files = surahDir.listFiles()?.filter { it.name.endsWith(".mp3") && it.length() > 0 }.orEmpty()
                val whole = File(surahDir, SURAH_FILE).takeIf { it.exists() && it.length() > 10_000 }
                if (whole != null) {
                    result.add(
                        DownloadedSurahAudio(
                            reciterId = reciterDir.name,
                            surahNumber = surah,
                            ayahFiles = ayahCounts(surah),
                            fileSizeBytes = whole.length() + files.sumOf { it.length() },
                            isComplete = true
                        )
                    )
                } else if (files.isNotEmpty()) {
                    result.add(
                        DownloadedSurahAudio(
                            reciterId = reciterDir.name,
                            surahNumber = surah,
                            ayahFiles = files.size,
                            fileSizeBytes = files.sumOf { it.length() },
                            isComplete = files.size >= ayahCounts(surah)
                        )
                    )
                }
            }
        }
        return result.sortedWith(compareBy({ it.reciterId }, { it.surahNumber }))
    }

    /**
     * @param ayahs pairs of (ayahNumberInSurah, globalAyahNumber)
     */
    suspend fun downloadSurah(
        reciter: ReciterInfo,
        surah: Int,
        ayahs: List<Pair<Int, Int>>,
        onProgress: (Int) -> Unit
    ): Result<Int> = withContext(Dispatchers.IO) {
        // Reciters with a full-surah recording: one continuous file + its ayah/word timings.
        val qdc = reciter.qdcId
        if (qdc != null) {
            val timings = RecitationTimings.get(context, qdc, surah)
            if (timings != null) return@withContext runCatching {
                downloadFile(timings.audioUrl, surahFile(reciter.id, surah), onProgress)
                ayahs.size
            }
            if (!reciter.hasAyahFiles) return@withContext Result.failure(IllegalStateException("تعذر الوصول لتلاوة السورة — تأكد من الإنترنت"))
        }
        runCatching {
            var done = 0
            ayahs.forEach { (ayah, global) ->
                coroutineContext.ensureActive()
                val target = ayahFile(reciter.id, surah, ayah)
                if (!(target.exists() && target.length() > 1_000)) {
                    target.parentFile?.mkdirs()
                    val request = Request.Builder().url(ayahUrl(reciter, global)).get().build()
                    httpClient.newCall(request).execute().use { response ->
                        if (!response.isSuccessful) {
                            throw IllegalStateException("تعذر تحميل الآية $ayah (HTTP ${response.code})")
                        }
                        val body = response.body ?: throw IllegalStateException("ملف صوتي فارغ")
                        val tmp = File(target.parentFile, "${target.name}.tmp")
                        try {
                            body.byteStream().use { input ->
                                FileOutputStream(tmp).use { output -> input.copyTo(output, 16 * 1024) }
                            }
                            if (!tmp.renameTo(target)) {
                                tmp.copyTo(target, overwrite = true)
                                tmp.delete()
                            }
                        } finally {
                            if (tmp.exists()) tmp.delete()
                        }
                    }
                }
                done++
                onProgress((done * 100) / ayahs.size)
            }
            done
        }
    }

    private suspend fun downloadFile(url: String, target: File, onProgress: (Int) -> Unit) {
        if (target.exists() && target.length() > 10_000) { onProgress(100); return }
        target.parentFile?.mkdirs()
        val tmp = File(target.parentFile, "${target.name}.tmp")
        try {
            httpClient.newCall(Request.Builder().url(url).get().build()).execute().use { response ->
                if (!response.isSuccessful) throw IllegalStateException("تعذر تحميل السورة (HTTP ${response.code})")
                val body = response.body ?: throw IllegalStateException("ملف صوتي فارغ")
                val total = body.contentLength().takeIf { it > 0 }
                body.byteStream().use { input ->
                    FileOutputStream(tmp).use { output ->
                        val buf = ByteArray(64 * 1024)
                        var read = 0L
                        var lastPct = -1
                        while (true) {
                            coroutineContext.ensureActive()
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            read += n
                            if (total != null) {
                                val pct = ((read * 100) / total).toInt().coerceIn(0, 99)
                                if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                            }
                        }
                    }
                }
                if (total != null && tmp.length() < total) throw IllegalStateException("انقطع التحميل، حاول تاني")
            }
            if (!tmp.renameTo(target)) {
                tmp.copyTo(target, overwrite = true)
            }
            onProgress(100)
        } finally {
            if (tmp.exists()) tmp.delete()
        }
    }

    fun deleteSurah(reciterId: String, surah: Int): Boolean =
        File(File(baseDir, reciterId), surah.toString()).deleteRecursively()

    /** Removes files of the old single-file format (surah_N.mp3) from earlier versions. */
    fun cleanupLegacyFiles() {
        baseDir.listFiles()?.forEach { reciterDir ->
            reciterDir.listFiles()?.filter { it.isFile && it.name.startsWith("surah_") }?.forEach { it.delete() }
        }
    }
}
