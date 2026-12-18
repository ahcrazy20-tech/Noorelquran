package com.example.library

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class Recording(val file: File, val title: String, val at: Long, val bytes: Long)
data class RecordingState(val radioName: String, val startedAt: Long, val bytes: Long)

/**
 * Records a Quran radio to the phone (the stream is MP3, so the bytes are saved as they arrive).
 * Recordings live in the app and can be played, added to a playlist or shared.
 */
class RadioRecorder private constructor(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val http by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).build() }
    private var job: Job? = null

    private val _state = MutableStateFlow<RecordingState?>(null)
    val state: StateFlow<RecordingState?> = _state.asStateFlow()

    private val _recordings = MutableStateFlow(list())
    val recordings: StateFlow<List<Recording>> = _recordings.asStateFlow()

    private val dir get() = File(context.filesDir, "radio_recordings").apply { mkdirs() }

    fun start(radio: Radio, maxMinutes: Int = 120) {
        stop()
        val now = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(Date(now))
        val safe = radio.name.replace(Regex("[\\\\/:*?\"<>|]"), " ").trim().take(40)
        val file = File(dir, "$safe — $stamp.mp3")
        _state.value = RecordingState(radio.name, now, 0)
        job = scope.launch {
            runCatching {
                http.newCall(Request.Builder().url(radio.url).get().build()).execute().use { r ->
                    val input = r.body?.byteStream() ?: return@use
                    file.outputStream().use { out ->
                        val buf = ByteArray(16 * 1024)
                        var total = 0L
                        val end = now + maxMinutes * 60_000L
                        while (isActive && System.currentTimeMillis() < end) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            total += n
                            if (total % (256 * 1024) < n) _state.value = RecordingState(radio.name, now, total)
                        }
                    }
                }
            }
            if (file.length() < 20_000) file.delete()
            _state.value = null
            _recordings.value = list()
        }
    }

    fun stop() {
        job?.cancel()
        job = null
        _state.value = null
        scope.launch { kotlinx.coroutines.delay(400); _recordings.value = list() }
    }

    fun delete(rec: Recording) {
        rec.file.delete()
        _recordings.value = list()
    }

    private fun list(): List<Recording> = dir.listFiles()?.filter { it.name.endsWith(".mp3") && it.length() > 0 }
        ?.map { Recording(it, it.nameWithoutExtension, it.lastModified(), it.length()) }
        ?.sortedByDescending { it.at }.orEmpty()

    companion object {
        @Volatile private var instance: RadioRecorder? = null
        fun get(context: Context): RadioRecorder = instance ?: synchronized(this) {
            instance ?: RadioRecorder(context.applicationContext).also { instance = it }
        }
    }
}
