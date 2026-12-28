package com.example.ui.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ai.AiCallException
import com.example.data.ai.AiClient
import com.example.data.ai.AiModel
import com.example.data.ai.AiProvider
import com.example.data.ai.AiSettings
import com.example.data.ai.AiSettingsStore
import com.example.data.ai.AiTurn
import com.example.data.ai.LocalAi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "QuranAiCompanionVM"

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    /** Model that wrote this answer, e.g. "Google Gemini • gemini-2.5-pro". */
    val modelLabel: String? = null,
    /** Numbered sources the answer was grounded in (ayat, tafsir, asbab, hadith). */
    val sources: List<com.example.deep.AiSource> = emptyList(),
    /** Quotes in the answer that are not in the mushaf text. */
    val unverified: List<String> = emptyList(),
    /** What the assistant offers to do; nothing is changed until the user agrees. */
    val actions: List<com.example.agent.AgentAction> = emptyList(),
    val actionsState: ActionsState = ActionsState.WAITING,
    /** The user reported this answer: it is hidden, and later questions no longer carry it. */
    val reported: Boolean = false
)

enum class ActionsState { WAITING, DONE, DECLINED }

data class StructuredAyahInsight(
    val ayahReference: String,
    val coreMeaning: String,
    val tajweedRules: List<String>,
    val practicalAction: String,
    val memorizationTip: String,
    val relatedAyat: List<String> = emptyList(),
    val modelLabel: String? = null
)

sealed interface AiInsightState {
    data object Idle : AiInsightState
    data object Loading : AiInsightState
    data class Success(val insight: StructuredAyahInsight) : AiInsightState
    data class Error(val message: String) : AiInsightState
}

/**
 * The Quran companion. Talks to Gemini or Grok directly with the user's own API key, lists every
 * model the key can use, and automatically moves on to the next model when one is blocked,
 * retired or rate-limited.
 */
class QuranAiCompanionViewModel(application: Application) : AndroidViewModel(application) {

    private val store = AiSettingsStore.get(application)
    val aiSettings: StateFlow<AiSettings> = store.settings

    /** The on-device model (works offline and without a key). */
    val localAi: LocalAi = LocalAi.get(application)
    val localStatus: StateFlow<LocalAi.Status> = localAi.status

    private val systemPrompt = """
        أنت "نور المرتل"، معلّم قرآني متمكن في التفسير وعلوم القرآن والتجويد والقراءات وتثبيت الحفظ.
        قواعد إجابتك:
        - اكتب بعربية فصيحة واضحة ودافئة، ونظّم الإجابة بعناوين قصيرة ونقاط عند الحاجة (Markdown).
        - عند الاستشهاد بآية اكتبها بين قوسين ﴿ ﴾ واذكر اسم السورة ورقم الآية، ولا تنسب إلى القرآن ما ليس فيه أبداً.
        - انسب التفسير إلى مصدره (الطبري، ابن كثير، السعدي، الميسر…) والحديث إلى مخرّجه مع درجته إن عُرفت.
        - في التجويد اذكر الحكم وسببه ومثالاً من الآية نفسها.
        - إذا لم تكن متأكداً فقل ذلك صراحة، وفي الفتاوى والمسائل الخلافية اعرض الأقوال باختصار وانصح بالرجوع لأهل العلم.
        - إذا أُرفق "سياق القراءة الحالية" فاعتمد عليه في الإجابة إن كان السؤال متعلقاً به.
        - كن عملياً: اختم الإجابات الطويلة بخطوة تطبيقية واحدة.
    """.trimIndent()

    private val welcome = AiChatMessage(
        id = "welcome",
        isUser = false,
        text = "السلام عليكم ورحمة الله وبركاته! أنا رفيقك القرآني في **نور المرتل**.\n\nاسألني عن:\n• **تفسير وتدبر** أي آية أو سورة.\n• **أحكام التجويد** وكيفية النطق.\n• **نفّذ عني**: «سجّل إني صليت العصر جماعة»، «صحيني للقيام»، «كل يوم بعد الفجر شغّل سورة يس»، «فاضلي إيه النهارده».\n• **البحث الموضوعي** عن آيات الصبر والرزق والسكينة وغيرها."
    )

    private val _messages = MutableStateFlow(listOf(welcome))
    val messages: StateFlow<List<AiChatMessage>> = _messages.asStateFlow()

    private val _isGeneratingChat = MutableStateFlow(false)
    val isGeneratingChat: StateFlow<Boolean> = _isGeneratingChat.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _insightState = MutableStateFlow<AiInsightState>(AiInsightState.Idle)
    val insightState: StateFlow<AiInsightState> = _insightState.asStateFlow()

    private val _keyCheck = MutableStateFlow<String?>(null)
    /** Progress / result text while a key is being verified. */
    val keyCheckMessage: StateFlow<String?> = _keyCheck.asStateFlow()

    private val _isCheckingKey = MutableStateFlow(false)
    val isCheckingKey: StateFlow<Boolean> = _isCheckingKey.asStateFlow()

    /** Opens pages and plays recitations for the assistant. */
    var agentHost: com.example.agent.AgentHost? = null

    private val agentPrefs = application.getSharedPreferences("noor_agent", android.content.Context.MODE_PRIVATE)
    private val _knowsMyDay = MutableStateFlow(agentPrefs.getBoolean("knows_day", false))
    /** Off until the user turns it on: his prayers, wird and fasts are then sent with each question. */
    val knowsMyDay: StateFlow<Boolean> = _knowsMyDay.asStateFlow()
    fun setKnowsMyDay(on: Boolean) { _knowsMyDay.value = on; agentPrefs.edit().putBoolean("knows_day", on).apply() }

    fun confirmActions(messageId: String) {
        val m = _messages.value.firstOrNull { it.id == messageId && it.actionsState == ActionsState.WAITING } ?: return
        updateMessage(messageId) { it.copy(actionsState = ActionsState.DONE) }
        m.actions.filter { it.needsYes }.forEach { com.example.agent.AgentExecutor.run(getApplication(), it, agentHost) }
    }

    fun declineActions(messageId: String) = updateMessage(messageId) { it.copy(actionsState = ActionsState.DECLINED) }

    /** Shows the actions; the ones that change nothing are done at once. */
    private fun offer(messageId: String, actions: List<com.example.agent.AgentAction>) {
        val waits = actions.any { it.needsYes }
        updateMessage(messageId) {
            it.copy(
                text = it.text.ifBlank { if (waits) "أعمل كده؟" else "تمام 👍" }, isStreaming = false, actions = actions,
                actionsState = if (waits) ActionsState.WAITING else ActionsState.DONE
            )
        }
        actions.filter { !it.needsYes }.forEach { com.example.agent.AgentExecutor.run(getApplication(), it, agentHost) }
    }

    private var chatJob: Job? = null
    private var insightJob: Job? = null

    init {
        // Refresh model lists in the background so newly released models appear automatically.
        AiProvider.entries.forEach { p -> if (store.current.keyFor(p) != null) refreshModels(p, quiet = true) }
    }

    // ------------------------------------------------------------------ keys & models

    fun saveKey(provider: AiProvider, rawKey: String) {
        val key = rawKey.trim()
        if (key.isEmpty()) return
        viewModelScope.launch {
            _isCheckingKey.value = true
            _keyCheck.value = "جارٍ التحقق من المفتاح وجلب الموديلات…"
            try {
                val models = AiClient.listModels(provider, key)
                store.update { it.copy(keys = it.keys + (provider to key), models = it.models + (provider to models)) }
                _keyCheck.value = "تم ✓ ${provider.arabicName}: ${models.size} موديل متاح"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "key check failed", e)
                if (e is AiCallException && e.skipProvider) {
                    _keyCheck.value = e.message
                } else {
                    // Network trouble: keep the key and use the built-in model list.
                    store.update { it.copy(keys = it.keys + (provider to key)) }
                    _keyCheck.value = "تم حفظ المفتاح، وتعذر جلب قائمة الموديلات الآن (${e.message ?: "لا يوجد اتصال"})"
                }
            } finally {
                _isCheckingKey.value = false
            }
        }
    }

    fun removeKey(provider: AiProvider) {
        store.update { s ->
            s.copy(
                keys = s.keys - provider,
                models = s.models - provider,
                preferredModelKey = s.preferredModelKey?.takeUnless { it.startsWith("${provider.name}:") }
            )
        }
        _keyCheck.value = null
    }

    fun refreshModels(provider: AiProvider, quiet: Boolean = false) {
        val key = store.current.keyFor(provider) ?: return
        viewModelScope.launch {
            try {
                val models = AiClient.listModels(provider, key)
                if (models.isNotEmpty()) store.update { it.copy(models = it.models + (provider to models)) }
                if (!quiet) _keyCheck.value = "تم تحديث قائمة ${provider.arabicName}: ${models.size} موديل"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!quiet) _keyCheck.value = e.message ?: "تعذر تحديث القائمة"
            }
        }
    }

    /** null = automatic (best available model). */
    fun selectModel(model: AiModel?) = store.update { it.copy(preferredModelKey = model?.key) }

    fun setAutoFallback(enabled: Boolean) = store.update { it.copy(autoFallback = enabled) }

    fun clearKeyMessage() {
        _keyCheck.value = null
    }

    // ------------------------------------------------------------------ chat

    fun clearChat() {
        chatJob?.cancel()
        _messages.value = listOf(welcome)
        _chatError.value = null
        _isGeneratingChat.value = false
    }

    fun stopGenerating() {
        chatJob?.cancel()
    }

    /**
     * Sends a question. [readingContext] (current ayah and its tafsir) is attached invisibly so the
     * answer is grounded in what the user is reading.
     */
    fun sendChatMessage(userPrompt: String, readingContext: String? = null, readingSurah: Int? = null, readingAyah: Int? = null) {
        val cleanPrompt = userPrompt.trim()
        if (cleanPrompt.isEmpty() || _isGeneratingChat.value) return
        val attempts = store.current.attemptOrder()
        val localUsable = localAi.isReady
        val localFirst = localUsable && (localAi.preferLocal.value || attempts.isEmpty() || !LocalAi.isOnline(getApplication()))
        _chatError.value = null
        val history = _messages.value.filter { it.id != "welcome" && it.text.isNotBlank() && !it.reported }.takeLast(24)
            .map { AiTurn(it.isUser, it.text) }

        val now = System.currentTimeMillis()
        val assistantId = "a_$now"
        _messages.value = _messages.value + AiChatMessage("u_$now", true, cleanPrompt) +
            AiChatMessage(assistantId, false, "", isStreaming = true, modelLabel = "بيدوّر في المصادر…")

        // Everyday requests and "what is left today" are answered on the phone, without a model.
        val ramadan = com.example.ramadan.RamadanCalendar.info(com.example.data.prefs.NoorPreferences.get(getApplication()).current).inside
        val asked = com.example.agent.AgentParser.parse(cleanPrompt, ramadan)
        if (asked.isNotEmpty()) {
            updateMessage(assistantId) { it.copy(modelLabel = "على موبايلك • من غير إنترنت") }
            offer(assistantId, asked)
            return
        }
        if (com.example.agent.DayBrief.isAsked(cleanPrompt)) {
            updateMessage(assistantId) { it.copy(text = com.example.agent.DayBrief.text(getApplication()), isStreaming = false, modelLabel = "من بياناتك على موبايلك") }
            return
        }
        _isGeneratingChat.value = true

        chatJob = viewModelScope.launch {
            // Ground the answer first: verified data from the phone, or numbered sources to cite.
            val grounding = try {
                com.example.deep.GroundedAssistant.prepare(getApplication(), cleanPrompt, readingSurah, readingAyah)
            } catch (e: CancellationException) {
                _messages.value = _messages.value.filterNot { it.id == assistantId }
                _isGeneratingChat.value = false
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "grounding failed", e)
                null
            }
            val direct = grounding?.directAnswer
            if (direct != null) {
                updateMessage(assistantId) {
                    it.copy(text = direct, isStreaming = false, modelLabel = "من نص المصحف على جهازك • بدون تخمين", sources = grounding?.sources.orEmpty())
                }
                _isGeneratingChat.value = false
                return@launch
            }
            if (attempts.isEmpty() && !localUsable) {
                _messages.value = _messages.value.filterNot { it.id == assistantId }
                _chatError.value = NO_KEY_MESSAGE
                _isGeneratingChat.value = false
                return@launch
            }
            val sourcesBlock = grounding?.contextBlock.orEmpty()
            val sources = grounding?.sources.orEmpty()
            updateMessage(assistantId) { it.copy(sources = sources) }
            val promptForModel = buildString {
                if (sourcesBlock.isNotBlank()) append(sourcesBlock).append("\n\n")
                if (_knowsMyDay.value) append("يوم المستخدم (من سجلاته، للاستعانة به عند الحاجة فقط):\n").append(com.example.agent.DayBrief.text(getApplication())).append("\n\n")
                if (!readingContext.isNullOrBlank()) append("سياق القراءة الحالية:\n").append(readingContext).append("\n\nسؤالي: ").append(cleanPrompt)
                else append("سؤالي: ").append(cleanPrompt)
            }
            runChat(assistantId, attempts, localUsable, localFirst, history, promptForModel)
            // Check every quoted ayah against the mushaf.
            val answer = _messages.value.firstOrNull { it.id == assistantId }?.text.orEmpty()
            if (answer.isNotBlank()) {
                val bad = runCatching { com.example.deep.GroundedAssistant.unverifiedQuotes(getApplication(), answer) }.getOrDefault(emptyList())
                if (bad.isNotEmpty()) updateMessage(assistantId) { it.copy(unverified = bad) }
            }
        }
    }

    private suspend fun runChat(
        assistantId: String,
        attempts: List<AiModel>,
        localUsable: Boolean,
        localFirst: Boolean,
        history: List<AiTurn>,
        promptForModel: String
    ) {
        val grounded = promptForModel.startsWith("المصادر")
        val sys = (if (grounded) systemPrompt + com.example.deep.GroundedAssistant.CITE_RULES else systemPrompt) + com.example.agent.AgentTools.RULES + com.example.data.ai.AiTasks.languageRule()
        val localSys = if (grounded) localSystemPrompt + com.example.deep.GroundedAssistant.CITE_RULES else localSystemPrompt
        run {
            val failures = mutableListOf<String>()
            val skippedProviders = mutableSetOf<AiProvider>()
            var answered = false

            suspend fun tryLocal(): Boolean {
                updateMessage(assistantId) { it.copy(text = "", isStreaming = true, modelLabel = localAi.label) }
                var latest = ""
                return try {
                    val text = withTimeout(LOCAL_CHAT_TIMEOUT_MS) {
                        localAi.generate(localSys, localPrompt(history, promptForModel)) { t ->
                            latest = t
                            updateMessage(assistantId) { it.copy(text = t) }
                        }
                    }.trim()
                    if (text.isBlank()) { failures += "الموديل المحلي: إجابة فاضية"; false }
                    else { updateMessage(assistantId) { it.copy(text = text, isStreaming = false) }; true }
                } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                    if (latest.isNotBlank()) { updateMessage(assistantId) { it.copy(text = latest.trim(), isStreaming = false) }; true }
                    else { failures += "الموديل المحلي: انتهت المهلة"; false }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "local model failed", e)
                    failures += "الموديل المحلي: ${e.message}"
                    false
                }
            }

            try {
                if (localFirst) answered = tryLocal()
                if (!answered) for (model in attempts) {
                    if (model.provider in skippedProviders) continue
                    val key = store.current.keyFor(model.provider) ?: continue
                    val label = "${model.provider.arabicName} • ${model.id}"
                    val buffer = StringBuilder()
                    val actions = ArrayList<com.example.agent.AgentAction>()
                    updateMessage(assistantId) { it.copy(text = "", isStreaming = true, modelLabel = label) }
                    try {
                        withTimeout(150_000L) {
                            suspend fun ask(tools: org.json.JSONArray?) = AiClient.streamChat(
                                model, key, sys, history + AiTurn(true, promptForModel), tools,
                                onCall = { name, args -> com.example.agent.AgentTools.fromCall(name, args)?.let { actions += it } }
                            ) { delta ->
                                buffer.append(delta)
                                val text = buffer.toString()
                                updateMessage(assistantId) { it.copy(text = text) }
                            }
                            try {
                                ask(com.example.agent.AgentTools.declarations())
                            } catch (e: AiCallException) {
                                // Some models take no functions: ask again as a plain question.
                                if (e.httpCode != 400 || e.skipProvider || buffer.isNotEmpty()) throw e
                                ask(null)
                            }
                        }
                        if (buffer.isBlank() && actions.isEmpty()) throw AiCallException("طلب غير مفهوم من الموديل", 200, false)
                        updateMessage(assistantId) { it.copy(text = buffer.toString().trim(), isStreaming = false) }
                        if (actions.isNotEmpty()) offer(assistantId, actions.distinct())
                        answered = true
                        break
                    } catch (e: CancellationException) {
                        if (e is kotlinx.coroutines.TimeoutCancellationException && buffer.isEmpty()) {
                            failures += "${model.id}: انتهت المهلة"
                            continue
                        }
                        throw e
                    } catch (e: Exception) {
                        Log.w(TAG, "model ${model.key} failed", e)
                        if (buffer.isNotEmpty()) {
                            // Partial answer already shown: keep it instead of switching mid-way.
                            updateMessage(assistantId) { it.copy(text = buffer.toString().trim() + "\n\n_(انقطع الاتصال قبل اكتمال الإجابة)_", isStreaming = false) }
                            answered = true
                            break
                        }
                        failures += "${model.id}: ${e.message}"
                        if (e is AiCallException && e.skipProvider) skippedProviders += model.provider
                    }
                }
                if (!answered && localUsable && !localFirst) answered = tryLocal()
                if (!answered) {
                    _messages.value = _messages.value.filterNot { it.id == assistantId }
                    _chatError.value = "تعذر الحصول على إجابة من كل الموديلات المتاحة:\n" + failures.take(4).joinToString("\n")
                } else if (failures.isNotEmpty()) {
                    _chatError.value = null
                }
            } catch (e: CancellationException) {
                val partial = _messages.value.firstOrNull { it.id == assistantId }?.text.orEmpty()
                if (partial.isBlank()) _messages.value = _messages.value.filterNot { it.id == assistantId }
                else updateMessage(assistantId) { it.copy(isStreaming = false) }
                throw e
            } finally {
                _isGeneratingChat.value = false
            }
        }
    }

    private val localSystemPrompt: String
        get() = systemPrompt + "\n- أجب عن \"سؤال المستخدم\" مباشرة وبالعربية.\n- أنت تعمل الآن على هاتف المستخدم بدون إنترنت: أجب باختصار ووضوح، ولا تذكر آية إلا إذا كنت متأكداً من نصها."

    private fun localPrompt(history: List<AiTurn>, prompt: String): String {
        // The on-device model has a small context: keep the reading context and history short and
        // put the question last, clearly labelled.
        val q = prompt.substringAfterLast("سؤالي:", prompt).trim()
        val ctx = prompt.substringBeforeLast("سؤالي:", "").trim().take(1500)
        val shortPrompt = if (ctx.isBlank()) "سؤال المستخدم: $q" else "$ctx\n\nسؤال المستخدم: $q"
        val recent = history.takeLast(4)
        if (recent.isEmpty()) return shortPrompt
        val past = recent.joinToString("\n") { (if (it.isUser) "المستخدم: " else "المساعد: ") + it.text.take(300) }
        return "المحادثة السابقة باختصار:\n$past\n\n$shortPrompt"
    }

    fun downloadLocalModel() = localAi.startDownload()
    fun pauseLocalDownload() = localAi.pauseDownload()
    fun deleteLocalModel() = localAi.deleteModel()
    fun setPreferLocal(value: Boolean) = localAi.setPreferLocal(value)
    fun setLocalGpu(value: Boolean) = localAi.setUseGpu(value)
    fun importLocalModel(uri: android.net.Uri, onDone: (String?) -> Unit) {
        viewModelScope.launch { onDone(localAi.importModel(uri).exceptionOrNull()?.message) }
    }

    /** Asks the same question again (for example with another model). */
    fun regenerateLast(readingContext: String? = null, readingSurah: Int? = null, readingAyah: Int? = null) {
        if (_isGeneratingChat.value) return
        val lastUser = _messages.value.lastOrNull { it.isUser } ?: return
        val index = _messages.value.indexOf(lastUser)
        _messages.value = _messages.value.take(index)
        sendChatMessage(lastUser.text, readingContext, readingSurah, readingAyah)
    }

    /** Hides an answer the user reported. */
    fun hideReported(messageId: String) = updateMessage(messageId) { it.copy(reported = true) }

    private fun updateMessage(id: String, transform: (AiChatMessage) -> AiChatMessage) {
        _messages.value = _messages.value.map { if (it.id == id) transform(it) else it }
    }

    // ------------------------------------------------------------------ structured ayah insight

    fun analyzeAyahStructured(surahName: String, ayahNumber: Int, ayahText: String, tafsir: String? = null) {
        val attempts = store.current.attemptOrder()
        if (attempts.isEmpty() && !localAi.isReady) {
            _insightState.value = AiInsightState.Error(NO_KEY_MESSAGE)
            return
        }
        insightJob?.cancel()
        insightJob = viewModelScope.launch {
            _insightState.value = AiInsightState.Loading
            val prompt = """
                حلّل هذه الآية الكريمة:
                سورة $surahName - الآية ($ayahNumber): ﴿$ayahText﴾
                ${if (!tafsir.isNullOrBlank()) "التفسير الميسر المرفق للاستئناس: $tafsir" else ""}

                أعد كائن JSON فقط بهذه المفاتيح:
                "ayahReference": اسم السورة ورقم الآية،
                "coreMeaning": المعنى الإجمالي والتدبر في فقرة أو فقرتين،
                "tajweedRules": مصفوفة نصوص لأهم أحكام التجويد في كلمات الآية مع موضع كل حكم،
                "practicalAction": تطبيق عملي واحد في الحياة اليومية،
                "memorizationTip": نصيحة لتثبيت حفظ الآية وربطها بما قبلها،
                "relatedAyat": مصفوفة من آيتين أو ثلاث ذات صلة بالموضوع مع اسم السورة ورقم الآية.
            """.trimIndent()
            val failures = mutableListOf<String>()
            val skipped = mutableSetOf<AiProvider>()
            for (model in attempts) {
                if (model.provider in skipped) continue
                val key = store.current.keyFor(model.provider) ?: continue
                try {
                    val json = withTimeout(120_000L) { AiClient.generateJson(model, key, systemPrompt, prompt) }
                    _insightState.value = AiInsightState.Success(json.toInsight(surahName, ayahNumber, "${model.provider.arabicName} • ${model.id}"))
                    return@launch
                } catch (e: CancellationException) {
                    if (e is kotlinx.coroutines.TimeoutCancellationException) { failures += "${model.id}: انتهت المهلة"; continue }
                    throw e
                } catch (e: Exception) {
                    failures += "${model.id}: ${e.message}"
                    if (e is AiCallException && e.skipProvider) skipped += model.provider
                }
            }
            if (localAi.isReady) {
                try {
                    val json = withTimeout(LOCAL_CHAT_TIMEOUT_MS) { localAi.generateJson(systemPrompt, prompt) }
                    _insightState.value = AiInsightState.Success(json.toInsight(surahName, ayahNumber, localAi.label))
                    return@launch
                } catch (e: CancellationException) {
                    if (e !is kotlinx.coroutines.TimeoutCancellationException) throw e
                    failures += "الموديل المحلي: انتهت المهلة"
                } catch (e: Exception) {
                    failures += "الموديل المحلي: ${e.message}"
                }
            }
            _insightState.value = AiInsightState.Error("تعذر تحليل الآية:\n" + failures.take(4).joinToString("\n"))
        }
    }

    private fun JSONObject.toInsight(surahName: String, ayahNumber: Int, label: String): StructuredAyahInsight {
        fun list(name: String) = optJSONArray(name)?.let { arr -> (0 until arr.length()).map { arr.optString(it) }.filter { it.isNotBlank() } } ?: emptyList()
        return StructuredAyahInsight(
            ayahReference = optString("ayahReference").ifBlank { "سورة $surahName - آية $ayahNumber" },
            coreMeaning = optString("coreMeaning"),
            tajweedRules = list("tajweedRules"),
            practicalAction = optString("practicalAction"),
            memorizationTip = optString("memorizationTip"),
            relatedAyat = list("relatedAyat"),
            modelLabel = label
        )
    }

    fun clearInsight() {
        insightJob?.cancel()
        _insightState.value = AiInsightState.Idle
    }

    companion object {
        const val NO_KEY_MESSAGE = "أضف مفتاح Gemini أو Grok من إعدادات المساعد، أو نزّل الموديل المحلي ليعمل بدون نت وبدون مفتاح."
        private const val LOCAL_CHAT_TIMEOUT_MS = 240_000L
    }
}
