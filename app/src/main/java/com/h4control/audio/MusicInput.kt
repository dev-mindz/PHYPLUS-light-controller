package com.h4control.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.audiofx.Visualizer
import com.h4control.ble.BleLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlin.math.sqrt

/**
 * Listens to music and runs it through [AudioAnalyzer] on its own thread.
 *  - PHONE: the phone's own output mix through the system Visualizer (session 0), the way
 *    music-visualiser apps do it. Hears every app, Spotify included, whether the sound goes
 *    out over Bluetooth, aux or the speaker. No screen-capture prompt.
 *  - MIC: the microphone, for any other source (the car radio itself).
 */
class MusicInput {
    enum class Source { PHONE, MIC }

    private val sampleRate = 44_100
    val analyzer = AudioAnalyzer(sampleRate)

    private val _frame = MutableStateFlow(MusicFrame())
    val frame: StateFlow<MusicFrame> = _frame

    private val _source = MutableStateFlow<Source?>(null)
    val source: StateFlow<Source?> = _source

    /** Human-readable problem, e.g. "no sound captured". */
    val status = MutableStateFlow<String?>(null)

    /** Called when capture ends by itself (error). */
    var onStopped: (() -> Unit)? = null

    @Volatile private var running = false
    private var thread: Thread? = null

    // Short history so the lights can be delayed to match Bluetooth audio latency.
    private val history = ArrayDeque<Pair<Long, MusicFrame>>()

    @Synchronized
    private fun push(f: MusicFrame) {
        val now = System.currentTimeMillis()
        history.addLast(now to f)
        while (history.isNotEmpty() && now - history.first().first > 1_000) history.removeFirst()
    }

    /** The frame from [delayMs] ago (hit counters included, so delayed beats are still caught). */
    @Synchronized
    fun frameAt(delayMs: Int): MusicFrame {
        if (delayMs <= 0 || history.isEmpty()) return history.lastOrNull()?.second ?: MusicFrame()
        val t = System.currentTimeMillis() - delayMs
        return history.lastOrNull { it.first <= t }?.second ?: history.first().second
    }

    /** Demo mode (screenshots): show these meter values. */
    fun demoFrame(f: MusicFrame) {
        _frame.value = f
    }

    private fun publish(f: MusicFrame) {
        _frame.value = f
        push(f)
    }

    // ------------------------------------------------------------------ microphone

    @SuppressLint("MissingPermission")
    fun startMic(): Boolean {
        stop()
        val min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = try {
            AudioRecord(
                MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 8192),
            )
        } catch (e: Exception) {
            status.value = "Microphone not available: ${e.message}"
            return false
        }
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            status.value = "Microphone could not start"
            r.release()
            return false
        }
        begin(Source.MIC) { micLoop(r) }
        return true
    }

    private fun micLoop(r: AudioRecord) {
        val pcm = ShortArray(512)
        val mono = FloatArray(512)
        val silence = SilenceWatch("Microphone hears nothing.")
        try {
            r.startRecording()
            while (running) {
                val n = r.read(pcm, 0, pcm.size)
                if (n <= 0) continue
                val m = AudioAnalyzer.toMono(pcm, n, 1, mono)
                publish(analyzer.process(mono, m))
                silence.update(AudioAnalyzer.rms(mono, m) > 0.0005f)
            }
        } catch (e: Exception) {
            status.value = "Microphone stopped: ${e.message}"
        } finally {
            try { r.stop() } catch (_: Exception) {}
            r.release()
        }
    }

    // ------------------------------------------------------------------ phone output (Visualizer)

    fun startPhone(): Boolean {
        stop()
        val v = try {
            Visualizer(0).apply {
                enabled = false
                captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(2048)
                scalingMode = Visualizer.SCALING_MODE_NORMALIZED // independent of the volume knob
                enabled = true
            }
        } catch (e: Throwable) {
            status.value = "Phone audio not available on this phone (${e.message}). Use MIC."
            BleLog.err(null, "music: Visualizer failed: $e")
            return false
        }
        begin(Source.PHONE) { phoneLoop(v) }
        return true
    }

    private fun phoneLoop(v: Visualizer) {
        val fft = ByteArray(v.captureSize)
        val binHz = v.samplingRate / 1000f / v.captureSize // samplingRate is in mHz
        val bins = v.captureSize / 2
        fun bin(hz: Float) = (hz / binHz).toInt().coerceIn(1, bins - 1)
        val bassLo = bin(35f)
        val bassHi = maxOf(bassLo, bin(160f))
        val hatLo = bin(5_000f)
        val hatHi = maxOf(hatLo, bin(15_000f))
        val silence = SilenceWatch("No sound. Is music playing? Volume above 0?")
        var prev = System.currentTimeMillis()
        try {
            while (running) {
                if (v.getFft(fft) != Visualizer.SUCCESS) {
                    Thread.sleep(20)
                    continue
                }
                // Layout: [R0, R(n/2), R1, I1, R2, I2, …], signed bytes.
                var bass = 0f
                var hats = 0f
                var all = 0f
                for (k in 1 until bins) {
                    val re = fft[2 * k].toFloat()
                    val im = fft[2 * k + 1].toFloat()
                    val e = re * re + im * im
                    all += e
                    if (k in bassLo..bassHi) bass += e
                    if (k in hatLo..hatHi) hats += e
                }
                val now = System.currentTimeMillis()
                val dt = (now - prev).coerceIn(5, 200).toFloat()
                prev = now
                publish(analyzer.processBands(sqrt(bass) / 128f, sqrt(hats) / 128f, sqrt(all) / 128f, dt, now))
                silence.update(all > 0f)
                Thread.sleep(20) // the Visualizer refreshes about every 20–25 ms
            }
        } catch (_: InterruptedException) {
        } catch (e: Exception) {
            status.value = "Phone audio stopped: ${e.message}"
        } finally {
            try { v.enabled = false } catch (_: Exception) {}
            v.release()
        }
    }

    /** Sets [status] when nothing comes in for 4 s, clears it when sound returns. */
    private inner class SilenceWatch(private val message: String) {
        private var since = System.currentTimeMillis()
        fun update(sound: Boolean) {
            if (sound) {
                since = System.currentTimeMillis()
                if (status.value != null) status.value = null
            } else if (System.currentTimeMillis() - since > 4_000 && status.value == null) {
                status.value = message
            }
        }
    }

    // ------------------------------------------------------------------ lifecycle

    private fun begin(src: Source, body: () -> Unit) {
        running = true
        _source.value = src
        status.value = null
        BleLog.info("music: capture started (${src.name})")
        thread = Thread({ body() }, "h4-music").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun stop() {
        if (!running) return
        running = false
        thread?.let { it.interrupt(); it.join(500) }
        thread = null
        _source.value = null
        _frame.value = MusicFrame()
        synchronized(this) { history.clear() }
        BleLog.info("music: capture stopped")
    }
}
