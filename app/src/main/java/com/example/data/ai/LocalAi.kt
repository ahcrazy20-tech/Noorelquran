package com.example.data.ai

import android.app.ActivityManager
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.StatFs
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.ExperimentalApi
import com.google.ai.edge.litertlm.InputData
import com.google.ai.edge.litertlm.Message
import com.google.ai.edge.litertlm.SessionConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

/** A model that runs fully on the phone through LiteRT-LM (no key, no internet after download). */
data class LocalModelSpec(
    val id: String,
    val title: String,
    val description: String,
    val fileName: String,
    val url: String,
    val approxBytes: Long,
    /** Minimum total RAM (bytes) we recommend for this model. */
    val minRamBytes: Long,
    /** Hugging Face repo to look the file up in when [url] is blank (the file name changes between releases). */
    val repo: String? = null
)

object LocalModels {
    val QWEN_1_5B = LocalModelSpec(
        id = "qwen2.5-1.5b",
        title = "Qwen 2.5 (1.5B) • موصى به",
        description = "أفضل توازن بين الفهم بالعربي والسرعة. حوالي ١٫٦ جيجا، يحتاج موبايل رامات ٦ جيجا أو أكثر.",
        fileName = "Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm",
        url = "https://huggingface.co/litert-community/Qwen2.5-1.5B-Instruct/resolve/main/Qwen2.5-1.5B-Instruct_multi-prefill-seq_q8_ekv4096.litertlm?download=true",
        approxBytes = 1_600_000_000L,
        minRamBytes = 5_000_000_000L
    )
    /** Qwen 3 (1.7B): newer and noticeably better at Arabic and reasoning; same LiteRT-LM runtime. */
    val QWEN3_1_7B = LocalModelSpec(
        id = "qwen3-1.7b",
        title = "Qwen 3 (1.7B) • أقوى في العربي",
        description = "أحدث وأذكى في الفهم بالعربي والاستدلال. حوالي ٢ جيجا، يحتاج موبايل رامات ٨ جيجا أو أكثر.",
        fileName = "Qwen3-1.7B.litertlm",
        url = "",
        approxBytes = 1_900_000_000L,
        minRamBytes = 7_000_000_000L,
        repo = "litert-community/Qwen3-1.7B"
    )
    val all = listOf(QWEN_1_5B, QWEN3_1_7B)
}

/**
 * On-device AI: downloads one model file, loads it lazily with LiteRT-LM and answers prompts
 * without a key or internet. Used automatically when there is no cloud key, no internet, or
 * the cloud models all fail (and always, if the user prefers it).
 */
class LocalAi private constructor(context: Context) {

    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("local_ai", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dir = File(app.filesDir, "models").apply { mkdirs() }

    sealed interface Status {
        data object NotDownloaded : Status
        data class Downloading(val downloaded: Long, val total: Long) : Status {
            val percent: Int get() = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 100) else 0
        }
        data class Paused(val downloaded: Long, val total: Long, val error: String?) : Status
        data class Ready(val file: File) : Status
    }

    enum class EngineState { Idle, Loading, Loaded, Failed }

    private val _status = MutableStateFlow<Status>(Status.NotDownloaded)
    val status: StateFlow<Status> = _status.asStateFlow()

    private val _engineState = MutableStateFlow(EngineState.Idle)
    val engineState: StateFlow<EngineState> = _engineState.asStateFlow()

    private val _preferLocal = MutableStateFlow(prefs.getBoolean(KEY_PREFER_LOCAL, false))
    /** Use the phone model first even when a cloud key and internet are available. */
    val preferLocal: StateFlow<Boolean> = _preferLocal.asStateFlow()

    private val _useGpu = MutableStateFlow(prefs.getBoolean(KEY_GPU, false))
    val useGpu: StateFlow<Boolean> = _useGpu.asStateFlow()

    private var downloadJob: Job? = null
    private var idleJob: Job? = null
    private val engineLock = Mutex()
    private var engine: Engine? = null
    @Volatile private var lastError: String? = null

    val spec: LocalModelSpec get() = LocalModels.all.firstOrNull { it.id == prefs.getString(KEY_MODEL, null) } ?: LocalModels.QWEN_1_5B

    /**
     * True when the last attempt to load the model killed the app (a native crash or the system
     * running out of memory can't be caught). The model is then kept off until the user retries,
     * so the app never crashes again on launch.
     */
    private val _blocked = MutableStateFlow(false)
    val blocked: StateFlow<Boolean> = _blocked.asStateFlow()

    val isReady: Boolean get() = _status.value is Status.Ready && !_blocked.value
    val lastEngineError: String? get() = lastError
    val label: String get() = "على الجهاز • " + (modelFile()?.name?.substringBefore('_')?.substringBefore(".litertlm") ?: spec.title)

    init {
        if (prefs.getBoolean(KEY_INIT_PENDING, false)) {
            // We were loading the model when the process died: don't try again on our own.
            prefs.edit().putBoolean(KEY_INIT_PENDING, false).putBoolean(KEY_BLOCKED, true).putBoolean(KEY_GPU, false).commit()
            _useGpu.value = false
        }
        _blocked.value = prefs.getBoolean(KEY_BLOCKED, false)
        if (_blocked.value) {
            lastError = "الموديل قفل التطبيق آخر مرة وهو بيتحمّل (غالباً الرامات مش كفاية). اتوقف تلقائياً عشان التطبيق يفضل شغال."
            _engineState.value = EngineState.Failed
        }
        refreshStatus()
    }

    /** The user asks to try the phone model again after it crashed (on the processor, never the GPU). */
    fun unblock() {
        prefs.edit().putBoolean(KEY_BLOCKED, false).apply()
        _blocked.value = false
        lastError = null
        _engineState.value = EngineState.Idle
    }

    private fun partFile() = File(dir, spec.fileName + ".part")

    /** The ready model file: the downloaded one or one the user imported. */
    fun modelFile(): File? = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".litertlm") && it.length() > 50_000_000L }
        ?.maxByOrNull { it.lastModified() }

    fun refreshStatus() {
        if (downloadJob?.isActive == true) return
        val ready = modelFile()
        _status.value = when {
            ready != null -> Status.Ready(ready)
            partFile().exists() -> Status.Paused(partFile().length(), prefs.getLong(KEY_TOTAL, spec.approxBytes), null)
            else -> Status.NotDownloaded
        }
    }

    fun freeSpaceBytes(): Long = runCatching { StatFs(dir.path).availableBytes }.getOrDefault(-1L)

    fun totalRamBytes(): Long = runCatching {
        val info = ActivityManager.MemoryInfo()
        (app.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(info)
        info.totalMem
    }.getOrDefault(-1L)

    fun setPreferLocal(value: Boolean) {
        prefs.edit().putBoolean(KEY_PREFER_LOCAL, value).apply()
        _preferLocal.value = value
    }

    fun setUseGpu(value: Boolean) {
        prefs.edit().putBoolean(KEY_GPU, value).apply()
        _useGpu.value = value
        scope.launch { unload() }
    }

    // ------------------------------------------------------------------ download

    fun startDownload() {
        if (downloadJob?.isActive == true || isReady) return
        downloadJob = scope.launch {
            val part = partFile()
            var total = prefs.getLong(KEY_TOTAL, spec.approxBytes)
            try {
                val have = if (part.exists()) part.length() else 0L
                val need = (total - have).coerceAtLeast(0L) + 200_000_000L
                val free = freeSpaceBytes()
                if (free in 0 until need) {
                    _status.value = Status.Paused(have, total, "المساحة الفاضية مش كفاية: محتاج حوالي ${gb(need)} جيجا")
                    return@launch
                }
                _status.value = Status.Downloading(have, total)
                val url = spec.url.ifBlank { resolveUrl(spec) }
                val request = Request.Builder().url(url).apply { if (have > 0) header("Range", "bytes=$have-") }.build()
                http.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) throw IllegalStateException("الخادم رد بـ ${resp.code}")
                    val body = resp.body ?: throw IllegalStateException("رد فاضي من الخادم")
                    val append = resp.code == 206 && have > 0
                    val start = if (append) have else 0L
                    val len = body.contentLength()
                    if (len > 0) {
                        total = start + len
                        prefs.edit().putLong(KEY_TOTAL, total).apply()
                    }
                    var done = start
                    var lastEmit = 0L
                    FileOutputStream(part, append).use { out ->
                        body.byteStream().use { input ->
                            val buf = ByteArray(256 * 1024)
                            while (isActive) {
                                val n = input.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                done += n
                                val now = System.currentTimeMillis()
                                if (now - lastEmit > 400) {
                                    lastEmit = now
                                    _status.value = Status.Downloading(done, total)
                                }
                            }
                        }
                    }
                    if (!isActive) return@launch
                    if (total > 0 && done < total) throw IllegalStateException("التنزيل اتقطع، اضغط استكمال")
                    // A cut download must never be loaded (a broken model file crashes the native loader).
                    val expected = if (total > 0) total else spec.approxBytes
                    if (done < expected * 9 / 10) throw IllegalStateException("الملف المتنزّل ناقص، اضغط استكمال")
                }
                val target = File(dir, spec.fileName)
                if (!part.renameTo(target)) throw IllegalStateException("تعذر حفظ ملف الموديل")
                prefs.edit().putString(KEY_MODEL, spec.id).apply()
                _status.value = Status.Ready(target)
            } catch (e: kotlinx.coroutines.CancellationException) {
                _status.value = Status.Paused(part.length(), total, null)
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "download failed", e)
                _status.value = Status.Paused(part.length(), total, e.message ?: "تعذر التنزيل")
            }
        }
    }

    /** Finds the .litertlm file of [spec] in its Hugging Face repo (prefers the 4096-token, 8-bit build). */
    private fun resolveUrl(spec: LocalModelSpec): String {
        val repo = spec.repo ?: throw IllegalStateException("لا يوجد رابط للموديل")
        val body = http.newCall(Request.Builder().url("https://huggingface.co/api/models/$repo").build()).execute().use { r ->
            if (!r.isSuccessful) throw IllegalStateException("تعذر الوصول لصفحة الموديل (${r.code})")
            r.body?.string().orEmpty()
        }
        val siblings = JSONObject(body).optJSONArray("siblings") ?: throw IllegalStateException("صفحة الموديل فاضية")
        val files = (0 until siblings.length()).mapNotNull { siblings.optJSONObject(it)?.optString("rfilename") }
            .filter { it.endsWith(".litertlm") && !it.contains('/') }
        val pick = files.sortedByDescending { f ->
            (if (f.contains("ekv4096")) 4 else 0) + (if (f.contains("q8")) 2 else 0) + (if (f.contains("multi-prefill")) 1 else 0) -
                (if (f.contains("web", true) || f.contains("ekv1280")) 5 else 0)
        }.firstOrNull() ?: throw IllegalStateException("مفيش ملف ‎.litertlm‎ في صفحة الموديل")
        return "https://huggingface.co/$repo/resolve/main/$pick?download=true"
    }

    /** Switches the phone model: the old file is deleted and the new one downloads. */
    fun chooseModel(next: LocalModelSpec) {
        if (next.id == spec.id && (isReady || _status.value is Status.Downloading)) return
        downloadJob?.cancel()
        scope.launch {
            unload()
            dir.listFiles()?.forEach { it.delete() }
            prefs.edit().putString(KEY_MODEL, next.id).remove(KEY_TOTAL).apply()
            _status.value = Status.NotDownloaded
            startDownload()
        }
    }

    fun pauseDownload() {
        downloadJob?.cancel()
        downloadJob = null
        _status.value = Status.Paused(partFile().length(), prefs.getLong(KEY_TOTAL, spec.approxBytes), null)
    }

    /** Copies a .litertlm file the user picked (e.g. downloaded on a computer) into the app. */
    suspend fun importModel(uri: Uri): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val name = uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.endsWith(".litertlm") } ?: "imported.litertlm"
            val tmp = File(dir, "$name.import")
            app.contentResolver.openInputStream(uri)?.use { input -> FileOutputStream(tmp).use { input.copyTo(it, 1024 * 1024) } }
                ?: throw IllegalStateException("تعذر فتح الملف")
            if (tmp.length() < 50_000_000L) { tmp.delete(); throw IllegalStateException("الملف صغير جداً، اختار ملف موديل ‎.litertlm") }
            unload()
            dir.listFiles()?.filter { it.name.endsWith(".litertlm") }?.forEach { it.delete() }
            val target = File(dir, name)
            tmp.renameTo(target)
            _status.value = Status.Ready(target)
            target
        }
    }

    fun deleteModel() {
        downloadJob?.cancel()
        scope.launch {
            unload()
            dir.listFiles()?.forEach { it.delete() }
            prefs.edit().remove(KEY_TOTAL).apply()
            _status.value = Status.NotDownloaded
        }
    }

    // ------------------------------------------------------------------ inference

    private suspend fun engine(): Engine = engineLock.withLock {
        engine?.let { return@withLock it }
        if (_blocked.value) throw IllegalStateException(lastError ?: "الموديل المحلي متوقف")
        val file = modelFile() ?: throw IllegalStateException("الموديل المحلي مش متنزّل")
        val ram = totalRamBytes()
        if (ram in 1 until MIN_RAM_TO_LOAD) {
            throw IllegalStateException("رامات الموبايل (${gb(ram)} جيجا) أقل من اللازم لتشغيل الموديل على الجهاز")
        }
        _engineState.value = EngineState.Loading
        // Written synchronously: if the native load kills the process, the next launch knows.
        prefs.edit().putBoolean(KEY_INIT_PENDING, true).commit()
        try {
            val created = withContext(Dispatchers.IO) {
                fun build(gpu: Boolean) = Engine(
                    EngineConfig(
                        modelPath = file.absolutePath,
                        backend = if (gpu) Backend.GPU() else Backend.CPU(),
                        cacheDir = app.cacheDir.path
                    )
                ).also { it.initialize() }
                if (_useGpu.value) runCatching { build(true) }.getOrElse {
                    Log.w(TAG, "GPU init failed, falling back to CPU", it)
                    build(false)
                } else build(false)
            }
            prefs.edit().putBoolean(KEY_INIT_PENDING, false).commit()
            engine = created
            _engineState.value = EngineState.Loaded
            lastError = null
            created
        } catch (e: Throwable) {
            prefs.edit().putBoolean(KEY_INIT_PENDING, false).commit()
            _engineState.value = EngineState.Failed
            lastError = e.message
            throw IllegalStateException("تعذر تشغيل الموديل على الجهاز: ${e.message}", e)
        }
    }

    private fun scheduleIdleUnload() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_UNLOAD_MS)
            unload()
        }
    }

    suspend fun unload() {
        engineLock.withLock {
            runCatching { engine?.close() }
            engine = null
            if (_engineState.value != EngineState.Failed) _engineState.value = EngineState.Idle
        }
    }

    /** Warm the engine up in the background so the first answer is faster. */
    fun warmUp() {
        if (!isReady) return
        scope.launch { runCatching { engine() }; scheduleIdleUnload() }
    }

    /**
     * Generates an answer. [onDelta] receives the text as it grows (full text so far).
     * Runs one generation at a time.
     */
    suspend fun generate(system: String, prompt: String, temperature: Double = 0.4, onText: (String) -> Unit = {}): String {
        idleJob?.cancel()
        val eng = engine()
        return try {
            generationLock.withLock {
                val first = runOnce(eng, buildPrompt(system, prompt), temperature, onText)
                // Small on-device models sometimes miss a long Arabic prompt and answer with a stock
                // English "I'm not sure what you're asking". Ask again with only the question.
                if (wantsArabic(prompt) && looksLikeStockEnglish(first)) {
                    Log.w(TAG, "local model gave a stock English reply, retrying with a short prompt")
                    onText("")
                    val retry = runOnce(eng, shortPrompt(system, prompt), temperature, onText)
                    if (retry.isNotBlank() && !looksLikeStockEnglish(retry)) retry
                    else {
                        // Last try: bypass the bundled chat template and write Qwen's ChatML ourselves.
                        val raw = runCatching { runChatMl(eng, system, prompt, temperature) }
                            .onFailure { Log.w(TAG, "raw ChatML attempt failed", it) }.getOrDefault("")
                        if (raw.isNotBlank() && !looksLikeStockEnglish(raw)) raw.also(onText) else first
                    }
                } else first
            }
        } finally {
            scheduleIdleUnload()
        }
    }

    private suspend fun runOnce(eng: Engine, text: String, temperature: Double, onText: (String) -> Unit): String =
        withContext(Dispatchers.IO) {
            // The instructions travel inside the user turn: not every bundled chat template renders
            // a system turn, and a dropped system turn left the model with no idea what was asked.
            eng.createConversation(
                ConversationConfig(samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperature))
            ).use { conversation ->
                val sb = StringBuilder()
                conversation.sendMessageAsync(text).collect { msg ->
                    sb.append(msg.toString()) // each message is a new chunk
                    onText(cleanOutput(sb.toString()))
                }
                cleanOutput(sb.toString())
            }
        }

    private suspend fun runChatMl(eng: Engine, system: String, prompt: String, temperature: Double): String =
        withContext(Dispatchers.IO) {
            val text = "<|im_start|>system\n" + system.trim().take(MAX_SYSTEM_CHARS) + "\nأجب باللغة العربية.<|im_end|>\n" +
                "<|im_start|>user\n" + prompt.trim().takeLast(MAX_PROMPT_CHARS) + "<|im_end|>\n<|im_start|>assistant\n"
            eng.createSession(SessionConfig(samplerConfig = SamplerConfig(topK = 40, topP = 0.95, temperature = temperature))).use { ss ->
                cleanOutput(ss.generateContent(listOf(InputData.Text(text))))
            }
        }

    suspend fun generateJson(system: String, prompt: String): JSONObject {
        val text = generate(system + "\nأجب بكائن JSON صالح فقط بدون أي شرح قبله أو بعده.", prompt, temperature = 0.2)
        return AiClient.parseJsonLoosely(text)
            ?: throw IllegalStateException("الموديل المحلي لم يرجع JSON صالح. رده كان: «${text.trim().take(160)}»")
    }

    private val generationLock = Mutex()

    /**
     * Runs a few tiny probes and reports exactly what the model sees and says, so a wrong answer
     * on a user's phone can be traced (template, Arabic tokens, or the conversation layer).
     */
    @OptIn(ExperimentalApi::class)
    suspend fun diagnose(): String {
        idleJob?.cancel()
        val eng = engine()
        val out = StringBuilder()
        fun line(label: String, value: () -> String) {
            val v = runCatching(value).getOrElse { "خطأ: ${it.javaClass.simpleName}: ${it.message}" }
            out.append("■ ").append(label).append(":\n").append(v.replace("\n", "⏎").take(400)).append("\n\n")
        }
        val sampler = SamplerConfig(topK = 1, topP = 1.0, temperature = 0.0)
        try {
            generationLock.withLock {
                withContext(Dispatchers.IO) {
                    out.append("الموديل: ").append(modelFile()?.name).append(" • GPU: ").append(_useGpu.value).append("\n\n")
                    eng.createConversation(ConversationConfig(samplerConfig = sampler)).use { c ->
                        line("القالب (preface)") { c.renderPrefaceIntoString() }
                        line("القالب (رسالة)") { c.renderMessageIntoString(Message.user("مرحبا")) }
                    }
                    fun conv(text: String): String = eng.createConversation(ConversationConfig(samplerConfig = sampler)).use { c ->
                        c.sendMessage(text).toString()
                    }
                    line("محادثة بالإنجليزي") { conv("Reply with exactly one word: hello") }
                    line("محادثة بالعربي") { conv("اكتب كلمة واحدة فقط: السلام عليكم") }
                    fun raw(text: String): String = eng.createSession(SessionConfig(samplerConfig = sampler)).use { ss ->
                        ss.generateContent(listOf(InputData.Text(text)))
                    }
                    line("جلسة خام بالعربي") { raw("اكتب كلمة واحدة فقط: السلام عليكم") }
                    line("جلسة خام بقالب ChatML") {
                        raw("<|im_start|>user\nاكتب كلمة واحدة فقط: السلام عليكم<|im_end|>\n<|im_start|>assistant\n")
                    }
                }
            }
        } finally {
            scheduleIdleUnload()
        }
        return out.toString().trim()
    }

    /** One user turn: instructions first, then the request, kept inside the model's small context. */
    private fun buildPrompt(system: String, prompt: String): String {
        val sys = system.trim()
        // Keep the last lines too: callers append format rules (e.g. "JSON only") at the end.
        val head = if (sys.length <= MAX_SYSTEM_CHARS) sys else sys.take(MAX_SYSTEM_CHARS - 400) + "\n" + sys.takeLast(400)
        var body = prompt.trim()
        if (body.length > MAX_PROMPT_CHARS) {
            // Keep the start (context header) and the end (the actual question).
            body = body.take(MAX_PROMPT_CHARS / 3) + "\n…\n" + body.takeLast(MAX_PROMPT_CHARS * 2 / 3)
        }
        val lang = if (wantsArabic(prompt)) "\n- أجب باللغة العربية دائماً." else ""
        return "التعليمات:\n$head$lang\n\n$body" + noThink()
    }

    private fun shortPrompt(system: String, prompt: String): String {
        val question = prompt.substringAfterLast("سؤالي:", prompt.substringAfterLast("سؤال المستخدم:", prompt)).trim().takeLast(800)
        val json = if (system.contains("JSON")) " وأرجع كائن JSON صالحاً فقط" else ""
        return "أنت معلم قرآني. أجب بالعربية الفصحى باختصار ووضوح$json عن الطلب التالي:\n$question" + noThink()
    }

    /** Qwen 3 thinks aloud by default; this switch asks it to answer directly. */
    private fun noThink(): String = if (modelFile()?.name?.contains("qwen3", ignoreCase = true) == true) "\n/no_think" else ""

    private fun wantsArabic(s: String): Boolean = s.any { it in '\u0600'..'\u06FF' }

    private fun looksLikeStockEnglish(s: String): Boolean {
        val t = s.trim()
        if (t.isEmpty()) return false
        if (t.trimStart().startsWith("{")) return false
        val letters = t.filter { it.isLetter() }
        if (letters.isEmpty()) return false
        val arabic = letters.count { it in '\u0600'..'\u06FF' }
        return arabic * 5 < letters.length
    }

    private fun cleanOutput(s: String): String =
        s.replace(Regex("<think>[\\s\\S]*?</think>"), "").replace("<|im_end|>", "").replace("<end_of_turn>", "").trimStart()

    companion object {
        private const val TAG = "LocalAi"
        private const val KEY_PREFER_LOCAL = "prefer_local"
        private const val KEY_GPU = "use_gpu"
        private const val KEY_MODEL = "model_id"
        private const val KEY_TOTAL = "total_bytes"
        private const val KEY_INIT_PENDING = "init_pending"
        private const val KEY_BLOCKED = "blocked_after_crash"
        private const val MIN_RAM_TO_LOAD = 3_500_000_000L
        private const val IDLE_UNLOAD_MS = 4 * 60_000L
        private const val MAX_SYSTEM_CHARS = 1_200
        // Arabic costs ~1 token per 2–3 characters; the model's whole context is 4096 tokens.
        private const val MAX_PROMPT_CHARS = 3_000

        private val http by lazy {
            OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(60, TimeUnit.SECONDS)
                .followRedirects(true)
                .build()
        }

        fun gb(bytes: Long): String = String.format(java.util.Locale.US, "%.1f", bytes / 1_000_000_000.0)

        @Volatile private var instance: LocalAi? = null
        fun get(context: Context): LocalAi = instance ?: synchronized(this) {
            instance ?: LocalAi(context).also { instance = it }
        }

        fun isOnline(context: Context): Boolean = runCatching {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) && caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }.getOrDefault(true)
    }
}
