package com.example.studio

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File

/** Where the made videos go. */
object VideoFiles {
    /** A new file to write to; the shared copies of earlier videos are removed. */
    fun fresh(context: Context, name: String): File {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        dir.listFiles { f -> f.name.startsWith("noor_") }?.forEach { it.delete() }
        return File(dir, "noor_${name}_${System.currentTimeMillis() / 1000}.mp4")
    }

    /** Copies a finished video to the phone's gallery. */
    fun saveToGallery(context: Context, file: File): Boolean = Build.VERSION.SDK_INT >= 29 && runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Video.Media.DISPLAY_NAME, file.name)
            put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
            put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/NoorAlMurattil")
            put(MediaStore.Video.Media.IS_PENDING, 1)
        }
        val uri = context.contentResolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), values)!!
        context.contentResolver.openOutputStream(uri)!!.use { out -> file.inputStream().use { it.copyTo(out) } }
        context.contentResolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        true
    }.getOrDefault(false)

    /** Why a video was not made, for the user. */
    fun explain(e: Throwable): String = when (e) {
        is java.net.UnknownHostException, is java.net.SocketTimeoutException, is java.net.ConnectException -> "مفيش إنترنت. وصّل النت وجرّب تاني، أو حمّل السورة الأول من شاشة القراء."
        is OutOfMemoryError -> "الموبايل محتاج ذاكرة فاضية أكتر. اقفل برامج تانية وجرّب."
        else -> "الفيديو متعملش: ${e.localizedMessage ?: e.javaClass.simpleName}"
    }
}
