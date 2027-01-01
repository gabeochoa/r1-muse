package dev.cameronpak.muser1

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.k2fsa.sherpa.onnx.FeatureConfig
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig

/**
 * Listens for the Muse's name. All of it happens on the device: sound is matched in memory, never stored or sent.
 * The R1 has no low-power listening hardware, so this keeps the processor awake for as long as it runs.
 */
internal class WakeWord(private val context: Context, private val onHeard: () -> Unit) {
    companion object {
        /** Calls and recordings using the microphone now; listening stands aside for them. */
        val micUsers = java.util.concurrent.atomic.AtomicInteger(0)
        /** Test aid, debug builds: 16 kHz mono WAV matched in place of the microphone. */
        @Volatile var testClip: java.io.File? = null
    }
    @Volatile private var open = false
    private var thread: Thread? = null

    fun start() {
        if (open) return
        open = true
        thread = Thread({ runCatching { listen() }.onFailure { android.util.Log.w("MuseR1", "wake word stopped", it) }; open = false }, "muse-wake-word").also { it.start() }
    }
    fun stop() { open = false; thread = null }

    @SuppressLint("MissingPermission")
    private fun listen() {
        val rate = 16000
        val spotter = KeywordSpotter(context.assets, KeywordSpotterConfig(
            featConfig = FeatureConfig(sampleRate = rate, featureDim = 80),
            modelConfig = OnlineModelConfig(
                transducer = OnlineTransducerModelConfig(encoder = "kws/encoder.onnx", decoder = "kws/decoder.onnx", joiner = "kws/joiner.onnx"),
                tokens = "kws/tokens.txt", numThreads = 1),
            keywordsFile = "kws/keywords.txt"))
        val stream = spotter.createStream()
        val size = maxOf(AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), rate)
        val record = AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size)
        var quietUntil = 0L
        fun match(sound: FloatArray) {
            stream.acceptWaveform(sound, rate)
            while (spotter.isReady(stream)) {
                spotter.decode(stream)
                if (spotter.getResult(stream).keyword.isBlank()) continue
                spotter.reset(stream)
                val now = android.os.SystemClock.elapsedRealtime()
                if (now < quietUntil) continue
                quietUntil = now + 4000
                android.util.Log.i("MuseR1", "wake word: heard"); onHeard()
            }
        }
        try {
            check(record.state == AudioRecord.STATE_INITIALIZED) { "microphone unavailable" }
            val pcm = ShortArray(rate / 10)
            var recording = false
            while (open) {
                if (micUsers.get() > 0) {
                    if (recording) { record.stop(); recording = false; spotter.reset(stream) }
                    Thread.sleep(200); continue
                }
                testClip?.let { clip ->
                    testClip = null
                    val raw = java.nio.ByteBuffer.wrap(clip.readBytes()).order(java.nio.ByteOrder.LITTLE_ENDIAN).apply { position(44) }.asShortBuffer()
                    match(FloatArray(raw.remaining()) { raw.get() / 32768f })
                }
                if (!recording) { record.startRecording(); recording = true; android.util.Log.i("MuseR1", "wake word: listening") }
                val n = record.read(pcm, 0, pcm.size)
                if (n <= 0) break
                match(FloatArray(n) { pcm[it] / 32768f })
            }
        } finally {
            runCatching { record.stop() }; record.release(); stream.release(); spotter.release()
            android.util.Log.i("MuseR1", "wake word: off")
        }
    }
}
