package com.example.live

import android.content.Context
import android.util.Log
import com.example.agent.AgentAction
import com.example.data.ai.AiProvider
import com.example.data.ai.AiSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import org.json.JSONObject
import java.util.concurrent.TimeUnit

enum class LivePhase { IDLE, CONNECTING, LISTENING, THINKING, SPEAKING, RECITING }

data class LiveLine(val mine: Boolean, val text: String)

data class LiveState(
    val phase: LivePhase = LivePhase.IDLE,
    val muted: Boolean = false,
    val lines: List<LiveLine> = emptyList(),
    val cards: List<LiveCard> = emptyList(),
    /** Why the call ended, when it was not the user's choice. */
    val problem: String? = null,
    /** The key itself was refused. */
    val badKey: Boolean = false
) { val open: Boolean get() = phase != LivePhase.IDLE }

/**
 * A spoken conversation with Gemini Live. Runs on the main thread; only the microphone, the
 * loudspeaker and the socket have their own. The microphone is closed while a sheikh recites,
 * so the recitation is never sent anywhere and never taken for the user's words.
 */
class LiveCall(
    private val context: Context,
    private val scope: CoroutineScope,
    private val host: LiveHost,
    private val audioOf: () -> LiveAudio = { PhoneAudio(context) },
    private val url: String = LiveProtocol.URL,
    private val modelsUrl: String = "https://generativelanguage.googleapis.com/v1beta/models?pageSize=1000"
) {
    private val prefs = context.getSharedPreferences("noor_live", Context.MODE_PRIVATE)
    private val agentPrefs = context.getSharedPreferences("noor_agent", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(LiveState())
    val state: StateFlow<LiveState> = _state.asStateFlow()
    /** 0..1, the louder of the user and the assistant, for the drawing. */
    @Volatile var level = 0f
        private set

    var voice: String
        get() = prefs.getString("voice", null) ?: VOICES.first().first
        set(v) { prefs.edit().putString("voice", v).apply() }

    private val http by lazy { OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(0, TimeUnit.SECONDS).pingInterval(20, TimeUnit.SECONDS).build() }
    private var socket: WebSocket? = null
    private var audio: LiveAudio? = null
    private var watch: Job? = null
    private var models: List<String> = emptyList()
    private var modelAt = 0
    private var handle: String? = null
    private var retries = 0
    @Volatile private var ready = false
    @Volatile private var micOpen = false
    private var turnDone = true
    private var newLine = true
    private var after: AgentAction? = null
    private var hangUp = false
    /** When something began to wait for the end of the assistant's sentence. */
    private var waitingSince = 0L
    private var lastWord = 0L
    private val cancelled = HashSet<String>()

    private inline fun change(f: (LiveState) -> LiveState) { _state.value = f(_state.value) }

    fun start() {
        if (_state.value.open) return
        val key = AiSettingsStore.get(context).current.keyFor(AiProvider.GEMINI)
        if (key == null) { change { LiveState(problem = "المكالمة محتاجة مفتاح Gemini", badKey = true) }; return }
        host.livePause()
        _state.value = LiveState(LivePhase.CONNECTING)
        handle = null; retries = 0; modelAt = 0; after = null; hangUp = false; turnDone = true; newLine = true; cancelled.clear(); lastWord = now()
        watch = scope.launch {
            if (models.isEmpty()) models = withContext(Dispatchers.IO) { listModels(key) }
            connect(key)
            while (isActive) { tick(); delay(60) }
        }
    }

    /** The key's own list, so that a new or retired model needs no update of the app. */
    private fun listModels(key: String): List<String> = runCatching {
        http.newBuilder().callTimeout(8, TimeUnit.SECONDS).build().newCall(Request.Builder().url(modelsUrl).header("x-goog-api-key", key).build()).execute()
            .use { r -> if (r.isSuccessful) LiveProtocol.liveModels(JSONObject(r.body?.string().orEmpty())) else emptyList() }
    }.getOrDefault(emptyList()).ifEmpty { LiveProtocol.MODELS }

    private fun connect(key: String) {
        ready = false
        val model = models.getOrNull(modelAt) ?: return end("مفيش موديل مكالمات متاح للمفتاح ده دلوقتي")
        Log.i(TAG, "Calling $model${if (handle != null) " again" else ""}")
        val request = Request.Builder().url("$url?key=$key").build()
        socket = http.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                webSocket.send(LiveProtocol.setup(model, voice, LiveTools.RULES, LiveTools.declarations(), handle).toString())
            }
            override fun onMessage(webSocket: WebSocket, text: String) = arrived(webSocket, text)
            override fun onMessage(webSocket: WebSocket, bytes: ByteString) = arrived(webSocket, bytes.utf8())
            override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null); lost(webSocket, key, code, reason) }
            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) = lost(webSocket, key, response?.code ?: 0, t.message.orEmpty())
        })
    }

    private fun arrived(from: WebSocket, message: String) {
        val events = LiveProtocol.parse(message)
        scope.launch { if (from === socket) events.forEach(::on) }
    }

    private fun lost(from: WebSocket, key: String, code: Int, reason: String) {
        scope.launch {
            if (from !== socket || !_state.value.open) return@launch
            // The key is part of the address: it must never reach the log.
            Log.w(TAG, "The line dropped: $code ${reason.replace(key, "***").take(160)}")
            socket = null
            val wasReady = ready
            ready = false
            val low = reason.lowercase()
            when {
                "api key" in low || code == 401 || code == 403 -> end("مفتاح Gemini مش شغال، راجعه في إعدادات المساعد", badKey = true)
                "quota" in low || "exhausted" in low || code == 429 -> {
                    if (++modelAt < models.size) connect(key) else end("خلّصت الحد المجاني للمكالمات عند جوجل. جرّب بعد شوية")
                }
                // Refused before the call began: this model or its settings; the next one may do.
                !wasReady && code in listOf(1007, 1008, 1011, 400, 404) && handle == null && ++modelAt < models.size -> connect(key)
                ++retries <= 4 -> {
                    if (code in listOf(1007, 1008)) handle = null
                    change { it.copy(phase = LivePhase.CONNECTING) }
                    delay(400L * retries * retries)
                    if (_state.value.open) connect(key)
                }
                else -> end("الخط اتقطع. اتأكد من النت وجرّب تاني")
            }
        }
    }

    private fun on(e: LiveEvent) {
        when (e) {
            LiveEvent.Ready -> {
                ready = true
                Log.i(TAG, "The call is open")
                change { it.copy(phase = LivePhase.LISTENING) }
                if (audio == null) audio = audioOf().also { a -> a.open(::heard) { scope.launch { end("الميكروفون مشغول أو مقفول") } } }
                if (handle == null) socket?.send(LiveProtocol.text("(المكالمة بدأت الآن. رحّب بالمستخدم بجملة قصيرة واحدة.)"))
            }
            is LiveEvent.Audio -> { retries = 0; turnDone = false; if (!host.liveReciting) audio?.say(e.pcm) }
            is LiveEvent.Heard -> { word(true, e.text); lastWord = now() }
            is LiveEvent.Said -> { turnDone = false; word(false, e.text); lastWord = now() }
            LiveEvent.Interrupted -> { audio?.hush(); after = null; turnDone = true; newLine = true }
            LiveEvent.TurnDone -> { turnDone = true; newLine = true }
            is LiveEvent.Call -> answer(e)
            is LiveEvent.CallsCancelled -> cancelled += e.ids
            is LiveEvent.Resume -> handle = e.handle
            // The server is about to drop the line; it is picked up again with the handle.
            LiveEvent.GoingAway -> Log.i(TAG, "The line will be renewed")
        }
    }

    private fun answer(call: LiveEvent.Call) {
        Log.i(TAG, "It asks for ${call.name}")
        turnDone = false; lastWord = now()
        change { it.copy(phase = LivePhase.THINKING) }
        scope.launch {
            val r = runCatching { LiveTools.run(context, host, call.name, call.args, agentPrefs.getBoolean("knows_day", false)) }
                .getOrElse { Log.w(TAG, "${call.name} failed", it); LiveResult(JSONObject().put("error", "It did not work")) }
            if (call.id in cancelled || !_state.value.open) return@launch
            if (r.cards.isNotEmpty()) change { s ->
                // New ayat take the place of the old ones; a question stays until it is answered.
                s.copy(cards = s.cards.filter { it is LiveCard.Ask } + r.cards)
            }
            r.after?.let { after = it; waitingSince = now() }
            if (r.hangUp) { hangUp = true; waitingSince = now() }
            socket?.send(LiveProtocol.answer(call.id, call.name, r.answer))
        }
    }

    private fun word(mine: Boolean, text: String) = change { s ->
        val last = s.lines.lastOrNull()
        val same = last != null && last.mine == mine && !(newLine && !mine)
        if (!mine) newLine = false
        s.copy(lines = if (same) s.lines.dropLast(1) + last!!.copy(text = last.text + text) else (s.lines + LiveLine(mine, text.trimStart())).takeLast(30))
    }

    /** From the microphone's own thread. */
    private fun heard(pcm: ByteArray, loud: Float) {
        if (!micOpen) return
        level = maxOf(level * 0.7f, loud)
        socket?.send(LiveProtocol.audio(pcm))
    }

    private var wasReciting = false

    private fun tick() {
        val s = _state.value
        val a = audio ?: return
        val reciting = host.liveReciting
        if (reciting != wasReciting) {
            wasReciting = reciting
            a.reciting(reciting)
            if (reciting) { a.hush(); if (ready) socket?.send(LiveProtocol.audioPaused()) } else lastWord = now()
        }
        micOpen = ready && !s.muted && !reciting
        val speaking = a.speaking
        if (speaking) level = a.voiceLevel else if (!micOpen) level *= 0.85f
        // The end of the turn may get lost: silence for a while is an end too.
        val quiet = !speaking && (turnDone || now() - waitingSince > 6000)
        if (quiet && hangUp) return end(null)
        after?.takeIf { quiet }?.let { action ->
            after = null
            if (action !is AgentAction.Play) { end(null) }
            host.liveRun(action)
            if (action !is AgentAction.Play) return
        }
        if (reciting) lastWord = now()
        // Nobody is there: do not keep a microphone open and use up the user's allowance.
        if (now() - lastWord > SILENCE_MS) return end("قفلت المكالمة عشان مفيش كلام بقاله شوية")
        val phase = when {
            !ready -> LivePhase.CONNECTING
            reciting -> LivePhase.RECITING
            speaking -> LivePhase.SPEAKING
            s.phase == LivePhase.THINKING && !turnDone -> LivePhase.THINKING
            else -> LivePhase.LISTENING
        }
        if (phase != s.phase) change { it.copy(phase = phase) }
    }

    fun mute(on: Boolean) {
        change { it.copy(muted = on) }
        if (on && ready) socket?.send(LiveProtocol.audioPaused())
    }

    /** A tap during the recitation or the assistant's words: stop, the user wants to talk. */
    fun interrupt() {
        if (host.liveReciting) host.livePause()
        audio?.hush()
    }

    fun agree(ask: LiveCard.Ask) {
        host.liveRun(ask.action)
        change { s -> s.copy(cards = s.cards.map { if (it === ask) LiveCard.Done(ask.action) else it }) }
        if (ready) socket?.send(LiveProtocol.text("(المستخدم لمس «نفّذ» واتنفّذ: ${ask.action.summary})"))
    }

    fun decline(ask: LiveCard.Ask) {
        change { s -> s.copy(cards = s.cards.filter { it !== ask }) }
        if (ready) socket?.send(LiveProtocol.text("(المستخدم رفض: ${ask.action.summary})"))
    }

    fun end() = end(null)

    private fun end(problem: String?, badKey: Boolean = false) {
        if (!_state.value.open) return
        Log.i(TAG, "The call is over${if (problem != null) ": $problem" else ""}")
        val s = socket
        socket = null; ready = false; micOpen = false; wasReciting = false; level = 0f
        s?.close(1000, null)
        audio?.close(); audio = null
        watch?.cancel(); watch = null
        change { LiveState(lines = it.lines, problem = problem, badKey = badKey) }
    }

    private fun now() = android.os.SystemClock.elapsedRealtime()

    companion object {
        private const val TAG = "NoorLive"
        private const val SILENCE_MS = 150_000L
        /** Gemini's voices, in the order they are offered. */
        val VOICES = listOf("Kore" to "صوت نسائي هادي", "Charon" to "صوت رجالي هادي", "Aoede" to "صوت نسائي خفيف", "Orus" to "صوت رجالي حازم")
    }
}
