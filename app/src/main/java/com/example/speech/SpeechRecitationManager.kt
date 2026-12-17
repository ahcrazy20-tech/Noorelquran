package com.example.speech

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/** Thin wrapper around Android's on-device Arabic speech recognition for recitation practice. */
class SpeechRecitationManager(private val context: Context) {

    private var speechRecognizer: SpeechRecognizer? = null

    fun isAvailable(): Boolean = SpeechRecognizer.isRecognitionAvailable(context)

    fun start(
        onPartial: (String) -> Unit,
        onFinal: (String) -> Unit,
        onError: (String) -> Unit,
        onLevel: (Float) -> Unit = {},
        /** Return true to handle an error code silently (e.g. restart in continuous mode). */
        onErrorCode: (Int) -> Boolean = { false }
    ) {
        stop()
        if (!isAvailable()) {
            onError("خدمة التعرف على الصوت غير متوفرة على هذا الجهاز. ثبّت تطبيق Google أو فعّل الكتابة بالصوت.")
            return
        }
        try {
            val offline = !com.example.data.ai.LocalAi.isOnline(context)
            val onDevice = offline && Build.VERSION.SDK_INT >= 31 &&
                runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)
            val recognizer = if (onDevice) SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
            else SpeechRecognizer.createSpeechRecognizer(context)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {}
                override fun onBeginningOfSpeech() {}
                override fun onRmsChanged(rmsdB: Float) = onLevel(rmsdB)
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onError(error: Int) {
                    if (onErrorCode(error)) return
                    onError(
                        when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT ->
                                "لم أسمع تلاوة واضحة، اقترب من الميكروفون وحاول مرة أخرى"
                            SpeechRecognizer.ERROR_AUDIO -> "تعذر الوصول إلى الميكروفون"
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "يرجى السماح بصلاحية الميكروفون للتسميع"
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, 12, 13 ->
                                if (offline) "مفيش نت: نزّل حزمة الكلام العربي بدون نت من الإعدادات ← الذكاء الاصطناعي على الجهاز"
                                else "التعرف على الصوت يحتاج اتصالاً بالإنترنت على هذا الجهاز"
                            else -> "تعذر التعرف على الصوت (رمز $error)، حاول مرة أخرى"
                        }
                    )
                }

                override fun onResults(results: Bundle?) {
                    onFinal(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty())
                }

                override fun onPartialResults(partialResults: Bundle?) {
                    val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (text.isNotBlank()) onPartial(text)
                }

                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 2500L)
                if (offline) putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            }
            recognizer.startListening(intent)
        } catch (e: Exception) {
            Log.e("Speech", "SpeechRecognizer error", e)
            onError(e.localizedMessage ?: "تعذر بدء التعرف الصوتي")
        }
    }

    fun stop() {
        try {
            speechRecognizer?.stopListening()
            speechRecognizer?.destroy()
        } catch (_: Exception) {
        }
        speechRecognizer = null
    }

    companion object {
        /**
         * Starts the download of the offline Arabic speech pack (Android 13+), or opens the
         * system voice settings where the user can download it. Returns a hint to show.
         */
        fun openOfflineSpeechSetup(context: Context): String {
            if (Build.VERSION.SDK_INT >= 33 && runCatching { SpeechRecognizer.isOnDeviceRecognitionAvailable(context) }.getOrDefault(false)) {
                val ok = runCatching {
                    val recognizer = SpeechRecognizer.createOnDeviceSpeechRecognizer(context)
                    recognizer.triggerModelDownload(
                        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-SA")
                    )
                    recognizer.destroy()
                }.isSuccess
                if (ok) return "طلبنا من الجهاز تنزيل حزمة العربية، هتلاقي إشعار بالتقدم. لو ما ظهرش، نزّلها من إعدادات Google ← الكتابة بالصوت ← التعرف بلا إنترنت."
            }
            val intents = listOf(
                Intent("com.google.android.voicesearch.action.OFFLINE_LANGUAGES"),
                Intent().setClassName("com.google.android.googlequicksearchbox", "com.google.android.voicesearch.greco3.languagepack.InstallActivity"),
                Intent(android.provider.Settings.ACTION_VOICE_INPUT_SETTINGS),
                Intent(android.provider.Settings.ACTION_SETTINGS)
            )
            for (intent in intents) {
                val opened = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
                if (opened) return "اختار العربية ونزّلها للاستخدام بدون إنترنت (من Google ← الكتابة بالصوت ← التعرف بلا إنترنت)."
            }
            return "افتح إعدادات Google ← الكتابة بالصوت ← التعرف بلا إنترنت، ونزّل العربية."
        }
    }
}
