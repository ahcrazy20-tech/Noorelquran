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

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    private val baseDir: File get() = File(context.filesDir, "quran_audio")

    fun ayahFile(reciterId: String, surah: Int, ayah: Int): File =
        File(File(File(baseDir, reciterId), surah.toString()), "$ayah.mp3")

    fun ayahUrl(reciter: ReciterInfo, globalAyahNumber: Int): String =
        "${reciter.ayahAudioBaseUrl}/$globalAyahNumber.mp3"

    fun listDownloads(ayahCounts: (Int) -> Int): List<DownloadedSurahAudio> {
        val result = mutableListOf<DownloadedSurahAudio>()
        baseDir.listFiles()?.filter { it.isDirectory }?.forEach { reciterDir ->
            reciterDir.listFiles()?.filter { it.isDirectory }?.forEach { surahDir ->
                val surah = surahDir.name.toIntOrNull() ?: return@forEach
                val files = surahDir.listFiles()?.filter { it.name.endsWith(".mp3") && it.length() > 0 }.orEmpty()
                if (files.isNotEmpty()) {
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

    fun deleteSurah(reciterId: String, surah: Int): Boolean =
        File(File(baseDir, reciterId), surah.toString()).deleteRecursively()

    /** Removes files of the old single-file format (surah_N.mp3) from earlier versions. */
    fun cleanupLegacyFiles() {
        baseDir.listFiles()?.forEach { reciterDir ->
            reciterDir.listFiles()?.filter { it.isFile && it.name.startsWith("surah_") }?.forEach { it.delete() }
        }
    }
}
