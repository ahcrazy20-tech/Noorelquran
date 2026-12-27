package com.example.live

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import android.util.Log
import java.util.concurrent.LinkedBlockingDeque
import java.util.concurrent.TimeUnit
import kotlin.math.sqrt

/** The sound of a call; the test puts a silent one in its place. */
interface LiveAudio {
    /** Opens the microphone and the loudspeaker. [onSound] gets 40 ms of 16 kHz mono PCM and its loudness (0..1). */
    fun open(onSound: (ByteArray, Float) -> Unit, onFailed: () -> Unit)
    /** Queues the assistant's voice (24 kHz mono PCM). */
    fun say(pcm: ByteArray)
    /** Drops everything that has not been heard yet. */
    fun hush()
    /** True until the last queued sound has left the loudspeaker. */
    val speaking: Boolean
    /** Loudness of what is being heard now, 0..1. */
    val voiceLevel: Float
    /** While a sheikh recites, the phone plays music quality instead of call quality. */
    fun reciting(on: Boolean)
    fun close()
}

internal fun loudness(pcm: ByteArray, length: Int = pcm.size): Float {
    if (length < 2) return 0f
    var sum = 0.0
    for (i in 0 until length / 2) { val s = ((pcm[2 * i + 1].toInt() shl 8) or (pcm[2 * i].toInt() and 0xFF)) / 32768.0; sum += s * s }
    return (sqrt(sum / (length / 2)) * 5).coerceIn(0.0, 1.0).toFloat()
}

class PhoneAudio(private val context: Context) : LiveAudio {
    private val manager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val queue = LinkedBlockingDeque<ByteArray>()
    @Volatile private var running = false
    @Volatile private var track: AudioTrack? = null
    @Volatile private var written = 0L
    @Volatile override var voiceLevel = 0f
        private set
    private var oldMode = AudioManager.MODE_NORMAL
    private var ears: Thread? = null
    private var mouth: Thread? = null

    @SuppressLint("MissingPermission") // The call screen asks before it opens a call.
    override fun open(onSound: (ByteArray, Float) -> Unit, onFailed: () -> Unit) {
        running = true
        oldMode = manager.mode
        callMode(true)
        ears = Thread({
            val size = LiveProtocol.MIC_RATE * 2 / 25
            var record: AudioRecord? = null
            var echo: AcousticEchoCanceler? = null
            var noise: NoiseSuppressor? = null
            try {
                val min = AudioRecord.getMinBufferSize(LiveProtocol.MIC_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val r = AudioRecord(MediaRecorder.AudioSource.VOICE_COMMUNICATION, LiveProtocol.MIC_RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, size * 8))
                record = r
                check(r.state == AudioRecord.STATE_INITIALIZED) { "no microphone" }
                // Without this the assistant would hear itself and stop at its own words.
                if (AcousticEchoCanceler.isAvailable()) echo = AcousticEchoCanceler.create(r.audioSessionId)?.apply { enabled = true }
                if (NoiseSuppressor.isAvailable()) noise = NoiseSuppressor.create(r.audioSessionId)?.apply { enabled = true }
                r.startRecording()
                Log.i(TAG, "The microphone is open, echo canceller: ${echo?.enabled}")
                while (running) {
                    val buffer = ByteArray(size)
                    var got = 0
                    while (got < size && running) { val n = r.read(buffer, got, size - got); check(n >= 0) { "microphone error $n" }; got += n }
                    if (got == size) onSound(buffer, loudness(buffer))
                }
            } catch (e: Exception) {
                Log.w(TAG, "The microphone failed", e)
                if (running) onFailed()
            } finally {
                echo?.release(); noise?.release()
                runCatching { record?.stop() }; record?.release()
            }
        }, "noor-ears").apply { start() }
        mouth = Thread({
            val min = AudioTrack.getMinBufferSize(LiveProtocol.VOICE_RATE, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val t = runCatching {
                AudioTrack.Builder()
                    .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
                    .setAudioFormat(AudioFormat.Builder().setSampleRate(LiveProtocol.VOICE_RATE).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).setEncoding(AudioFormat.ENCODING_PCM_16BIT).build())
                    .setBufferSizeInBytes(maxOf(min, LiveProtocol.VOICE_RATE / 5 * 2)).build()
            }.getOrElse { Log.w(TAG, "No loudspeaker", it); if (running) onFailed(); return@Thread }
            track = t
            t.play()
            try {
                while (running) {
                    val pcm = queue.poll(100, TimeUnit.MILLISECONDS)
                    if (pcm == null) { voiceLevel = 0f; continue }
                    // Small pieces, so that an interruption is heard at once.
                    var at = 0
                    while (at < pcm.size && running) {
                        val n = t.write(pcm, at, minOf(1920, pcm.size - at))
                        if (n <= 0) break
                        voiceLevel = loudness(pcm.copyOfRange(at, at + n))
                        at += n; written += n / 2
                        if (dropped) { dropped = false; break }
                    }
                }
            } finally {
                track = null
                runCatching { t.pause(); t.flush() }; t.release()
            }
        }, "noor-mouth").apply { start() }
    }

    @Volatile private var dropped = false

    override fun say(pcm: ByteArray) { dropped = false; queue.add(pcm) }

    override fun hush() {
        queue.clear(); dropped = true; voiceLevel = 0f
        track?.let { t -> runCatching { t.pause(); t.flush(); written = 0; t.play() } }
    }

    override val speaking: Boolean
        get() {
            if (queue.isNotEmpty()) return true
            val t = track ?: return false
            return written - (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL) > LiveProtocol.VOICE_RATE / 50
        }

    override fun reciting(on: Boolean) = callMode(!on)

    /** Call mode lets the phone remove its own voice from the microphone; the sound stays on the loudspeaker. */
    private fun callMode(on: Boolean) {
        runCatching {
            manager.mode = if (on) AudioManager.MODE_IN_COMMUNICATION else oldMode
            val out = manager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            val private = out.any { it.type in HEADSETS }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (on && !private) manager.availableCommunicationDevices.firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }?.let { manager.setCommunicationDevice(it) }
                else if (!on) manager.clearCommunicationDevice()
            } else {
                @Suppress("DEPRECATION")
                manager.isSpeakerphoneOn = on && !private
            }
        }.onFailure { Log.w(TAG, "The sound route could not be changed", it) }
    }

    override fun close() {
        running = false
        queue.clear()
        callMode(false)
    }

    private companion object {
        const val TAG = "NoorLive"
        val HEADSETS = setOf(AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_USB_HEADSET, AudioDeviceInfo.TYPE_BLUETOOTH_SCO, AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, 26 /* BLE headset */)
    }
}
