package com.example.speech

import android.content.Context
import android.media.AudioAttributes
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import java.util.Locale

/** Arabic text-to-speech kept alive for the voice assistant and the morning briefing. */
class VoiceSpeaker private constructor(context: Context) {

    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var arabicOk = false
    private val pending = mutableListOf<Pair<String, () -> Unit>>()
    private val callbacks = HashMap<String, () -> Unit>()
    private var counter = 0

    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        main.post {
            ready = true
            if (status == TextToSpeech.SUCCESS) {
                val arabic = Locale.forLanguageTag("ar")
                arabicOk = runCatching { engine().isLanguageAvailable(arabic) >= TextToSpeech.LANG_AVAILABLE }.getOrDefault(false)
                if (arabicOk) {
                    engine().language = arabic
                    engine().setSpeechRate(0.95f)
                    engine().setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANT)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build()
                    )
                }
            }
            val queued = pending.toList()
            pending.clear()
            queued.forEach { (t, done) -> speak(t, done) }
        }
    }.also { engine ->
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {}
            override fun onDone(utteranceId: String?) { finish(utteranceId) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { finish(utteranceId) }
        })
    }

    private fun engine() = tts

    private fun finish(id: String?) {
        main.post { id?.let { callbacks.remove(it)?.invoke() } }
    }

    val isArabicAvailable: Boolean get() = arabicOk

    /** Speaks [text]; [onDone] runs on the main thread when finished (or at once if TTS is unavailable). */
    fun speak(text: String, onDone: () -> Unit = {}) {
        if (!ready) {
            pending += text to onDone
            return
        }
        if (!arabicOk || text.isBlank()) {
            main.post(onDone)
            return
        }
        val id = "noor_${counter++}"
        callbacks[id] = onDone
        // Long answers are cut so the assistant stays snappy.
        tts.speak(text.take(3_500), TextToSpeech.QUEUE_FLUSH, null, id)
    }

    fun stop() {
        runCatching { tts.stop() }
        val waiting = callbacks.values.toList()
        callbacks.clear()
        waiting.forEach { main.post(it) }
    }

    companion object {
        @Volatile private var instance: VoiceSpeaker? = null
        fun get(context: Context): VoiceSpeaker = instance ?: synchronized(this) {
            instance ?: VoiceSpeaker(context.applicationContext).also { instance = it }
        }
    }
}
