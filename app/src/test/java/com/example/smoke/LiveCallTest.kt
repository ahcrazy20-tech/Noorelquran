package com.example.smoke

import android.app.Application
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.agent.AgentAction
import com.example.data.ai.AiProvider
import com.example.data.ai.AiSettingsStore
import com.example.live.LiveAudio
import com.example.live.LiveCall
import com.example.live.LiveCard
import com.example.live.LiveEvent
import com.example.live.LiveHost
import com.example.live.LivePhase
import com.example.live.LiveProtocol
import com.example.live.LiveTools
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import okio.ByteString.Companion.encodeUtf8
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.util.Base64
import java.util.concurrent.CopyOnWriteArrayList

/** The call, against a server that speaks the Live API's own messages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiveCallTest {
    private val app: Application = ApplicationProvider.getApplicationContext()
    private val server = MockWebServer()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val got = CopyOnWriteArrayList<JSONObject>()
    private val lines = CopyOnWriteArrayList<WebSocket>()
    /** What the server does with the first message of each connection. */
    @Volatile private var greet: (WebSocket, JSONObject) -> Unit = { s, _ -> s.send("{\"setupComplete\":{}}".encodeUtf8()) }

    private val sound = object : LiveAudio {
        val said = CopyOnWriteArrayList<ByteArray>()
        var hushed = 0
        var closed = false
        lateinit var ear: (ByteArray, Float) -> Unit
        override fun open(onSound: (ByteArray, Float) -> Unit, onFailed: () -> Unit) { ear = onSound }
        override fun say(pcm: ByteArray) { said += pcm }
        override fun hush() { hushed++ }
        override val speaking = false
        override val voiceLevel = 0f
        override fun reciting(on: Boolean) {}
        override fun close() { closed = true }
    }
    private val host = object : LiveHost {
        val done = CopyOnWriteArrayList<AgentAction>()
        override var liveReciting = false
        override fun livePause() { liveReciting = false }
        override fun liveResume() { liveReciting = true }
        override fun liveStop() { liveReciting = false }
        override fun liveRun(action: AgentAction) { done += action; if (action is AgentAction.Play) liveReciting = true }
        override suspend fun liveTafsir(surah: Int, ayah: Int) = "التفسير الميسر" to "معنى الآية"
        override fun livePrayers() = "العصر ٣:٠٠ م"
    }

    @Before
    fun open() {
        AiSettingsStore.get(app).update { it.copy(keys = mapOf(AiProvider.GEMINI to "secret-key")) }
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse =
                if (request.path!!.startsWith("/models")) MockResponse().setBody(
                    """{"models":[{"name":"models/gemini-flash-latest","supportedGenerationMethods":["generateContent"]},
                        {"name":"models/gemini-3.1-flash-live-preview","supportedGenerationMethods":["bidiGenerateContent"]},
                        {"name":"models/gemini-3.8-live","supportedGenerationMethods":["bidiGenerateContent"]},
                        {"name":"models/gemini-3.8-live-extended-thinking","supportedGenerationMethods":["bidiGenerateContent"]}]}"""
                ) else MockResponse().withWebSocketUpgrade(object : WebSocketListener() {
                    var first = true
                    override fun onOpen(webSocket: WebSocket, response: Response) { lines += webSocket }
                    override fun onMessage(webSocket: WebSocket, text: String) {
                        val m = JSONObject(text); got += m
                        if (first) { first = false; greet(webSocket, m) }
                    }
                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) { webSocket.close(1000, null) }
                })
        }
        server.start()
    }

    @After
    fun shut() {
        // The settings are one for all the tests of this process.
        AiSettingsStore.get(app).update { it.copy(keys = emptyMap()) }
        scope.cancel(); runCatching { server.shutdown() }
    }

    private fun until(what: String, ok: () -> Boolean) {
        val end = System.nanoTime() + 20_000_000_000L
        while (!ok()) {
            assertTrue("never: $what; got ${got.takeLast(3)}", System.nanoTime() < end)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(5)
        }
    }

    private fun call() = LiveCall(app, scope, host, { sound }, server.url("/ws").toString(), server.url("/models?pageSize=1000").toString())
    private fun answers() = got.mapNotNull { it.optJSONObject("toolResponse")?.getJSONArray("functionResponses")?.getJSONObject(0) }

    @Test
    fun aWholeConversation() {
        val call = call()
        call.start()
        until("the call opens") { call.state.value.phase == LivePhase.LISTENING }
        val setup = got[0].getJSONObject("setup")
        assertEquals("models/gemini-3.8-live", setup.getString("model"))
        assertEquals("AUDIO", setup.getJSONObject("generationConfig").getJSONArray("responseModalities").getString(0))
        val functions = setup.getJSONArray("tools").getJSONObject(0).getJSONArray("functionDeclarations")
        val names = (0 until functions.length()).map { functions.getJSONObject(it).getString("name") }
        assertTrue(names.containsAll(listOf("play_surah", "show_ayah", "find_ayat", "get_tafsir", "prayer_times", "my_day", "end_call")))
        assertEquals(names.size, names.toSet().size)
        assertEquals("OBJECT", functions.getJSONObject(0).getJSONObject("parameters").getString("type"))

        // The microphone reaches the server as 16 kHz PCM.
        until("the microphone opens") { sound.ear(ByteArray(1280) { 7 }, 0.4f); got.any { it.optJSONObject("realtimeInput")?.has("audio") == true } }
        val heard = got.first { it.optJSONObject("realtimeInput")?.has("audio") == true }.getJSONObject("realtimeInput").getJSONObject("audio")
        assertEquals("audio/pcm;rate=16000", heard.getString("mimeType"))
        assertEquals(1280, Base64.getDecoder().decode(heard.getString("data")).size)

        // Words and voice of both sides.
        val line = lines[0]
        line.send("""{"serverContent":{"inputTranscription":{"text":"هات آية "}}}""")
        line.send("""{"serverContent":{"inputTranscription":{"text":"الكرسي"}}}""")
        line.send("""{"toolCall":{"functionCalls":[{"id":"1","name":"show_ayah","args":{"surah":2,"ayah":255}}]}}""")
        until("the ayah is shown") { call.state.value.cards.any { it is LiveCard.Ayah && it.surah == 2 && it.ayah == 255 } }
        until("the function answers") { answers().any { it.getString("id") == "1" && it.getJSONObject("response").getString("result") == "ok" } }
        line.send("""{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"${Base64.getEncoder().encodeToString(ByteArray(480) { 3 })}"}}]},"outputTranscription":{"text":"اتفضل"}}}""")
        until("the voice arrives") { sound.said.size == 1 && call.state.value.lines.lastOrNull()?.text == "اتفضل" }
        assertEquals("هات آية الكرسي", call.state.value.lines.first { it.mine }.text)
        val hushed = sound.hushed
        line.send("""{"serverContent":{"interrupted":true}}""")
        until("an interruption silences it") { sound.hushed > hushed }

        // Something that changes data waits for a tap.
        line.send("""{"toolCall":{"functionCalls":[{"id":"2","name":"log_prayer","args":{"prayer":"ASR","status":"JAMAAH"}}]}}""")
        until("it asks first") { answers().any { it.getString("id") == "2" && it.getJSONObject("response").getString("result") == "waiting_for_tap" } }
        assertTrue(host.done.isEmpty())
        call.agree(call.state.value.cards.filterIsInstance<LiveCard.Ask>().single())
        assertTrue(host.done.single() is AgentAction.LogPrayer)

        // The day stays private until the user allows it.
        line.send("""{"toolCall":{"functionCalls":[{"id":"3","name":"my_day","args":{}}]}}""")
        until("my day is refused") { answers().any { it.getString("id") == "3" && it.getJSONObject("response").has("error") } }

        // A recitation starts after the sentence, and is never sent through the microphone.
        line.send("""{"toolCall":{"functionCalls":[{"id":"4","name":"play_surah","args":{"surah":18}}]}}""")
        until("the function answers") { answers().any { it.getString("id") == "4" } }
        assertFalse(host.liveReciting)
        line.send("""{"serverContent":{"turnComplete":true}}""")
        until("the sheikh recites") { call.state.value.phase == LivePhase.RECITING }
        until("the server knows the microphone is closed") { got.any { it.optJSONObject("realtimeInput")?.optBoolean("audioStreamEnd") == true } }
        val sent = got.count { it.optJSONObject("realtimeInput")?.has("audio") == true }
        repeat(20) { sound.ear(ByteArray(1280), 0.9f) }
        Thread.sleep(200)
        assertEquals(sent, got.count { it.optJSONObject("realtimeInput")?.has("audio") == true })
        call.interrupt()
        until("it listens again") { call.state.value.phase == LivePhase.LISTENING }

        line.send("""{"toolCall":{"functionCalls":[{"id":"5","name":"end_call","args":{}}]}}""")
        line.send("""{"serverContent":{"turnComplete":true}}""")
        until("goodbye") { !call.state.value.open }
        assertTrue(sound.closed)
        assertNull(call.state.value.problem)
    }

    @Test
    fun aLostLineIsPickedUpAgain() {
        val call = call()
        call.start()
        until("the call opens") { call.state.value.phase == LivePhase.LISTENING }
        lines[0].send("""{"sessionResumptionUpdate":{"newHandle":"h1","resumable":true}}""")
        lines[0].send("""{"goAway":{"timeLeft":"5s"}}""")
        lines[0].close(1001, "going away")
        until("the same talk goes on") { got.count { it.has("setup") } == 2 && call.state.value.phase == LivePhase.LISTENING }
        assertEquals("h1", got.last { it.has("setup") }.getJSONObject("setup").getJSONObject("sessionResumption").getString("handle"))
        call.end()
    }

    @Test
    fun aRefusedModelGivesWayToTheNextAndABadKeyIsSaid() {
        greet = { s, m -> if ("3.8" in m.getJSONObject("setup").getString("model")) s.close(1008, "model is not found for API version") else s.send("""{"setupComplete":{}}""") }
        val call = call()
        call.start()
        until("the older model answers") { call.state.value.phase == LivePhase.LISTENING }
        assertEquals("models/gemini-3.1-flash-live-preview", got.last { it.has("setup") }.getJSONObject("setup").getString("model"))
        call.end()
        greet = { s, _ -> s.close(1007, "API key not valid. Please pass a valid API key.") }
        val second = call()
        second.start()
        until("the key is refused") { !second.state.value.open }
        assertTrue(second.state.value.badKey)
        assertFalse("secret-key" in second.state.value.problem!!)
    }

    @Test
    fun severalThingsInOneMessageAreAllRead() {
        val e = LiveProtocol.parse("""{"serverContent":{"modelTurn":{"parts":[{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"AAE="}},{"text":"x"},{"inlineData":{"mimeType":"audio/pcm;rate=24000","data":"AgM="}}]},"outputTranscription":{"text":"أهلاً"},"turnComplete":true}}""")
        assertEquals(2, e.filterIsInstance<LiveEvent.Audio>().size)
        assertEquals(LiveEvent.Said("أهلاً"), e[2])
        assertEquals(LiveEvent.TurnDone, e[3])
        assertTrue(LiveProtocol.parse("not json").isEmpty())
        // The rules say it plainly: no recitation in a made-up voice.
        assertTrue("ممنوع تتلو القرآن بصوتك" in LiveTools.RULES)
    }
}
