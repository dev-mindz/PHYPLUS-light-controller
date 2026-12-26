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

    /** The capture thread; null = stopped. A thread that is no longer this one ends by itself. */
    private val _capture = MutableStateFlow<Thread?>(null)

    /** The capture that runs now, a new one for every start; null = stopped. */
    internal val capture: StateFlow<Thread?> = _capture

    /** Held while a capture starts or stops, so the two never mix. The capture thread never takes it. */
    private val gate = Any()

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

    /** From the capture thread only; one that was stopped can no longer change anything. */
    private fun publish(f: MusicFrame) {
        if (_capture.value !== Thread.currentThread()) return
        _frame.value = f
        push(f)
    }

    // ------------------------------------------------------------------ microphone

    fun startMic(): Boolean = synchronized(gate) {
        stop()
        val s = try {
            openMic()
        } catch (e: Exception) {
            status.value = "Microphone not available: ${e.message}"
            return false
        }
        begin(Source.MIC, "Microphone", s, ::openMic)
        true
    }

    @SuppressLint("MissingPermission")
    private fun openMic(): CaptureSession {
        val min = AudioRecord.getMinBufferSize(sampleRate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        val r = AudioRecord(
            MediaRecorder.AudioSource.MIC, sampleRate, AudioFormat.CHANNEL_IN_MONO,
            AudioFormat.ENCODING_PCM_16BIT, maxOf(min, 8192),
        )
        if (r.state != AudioRecord.STATE_INITIALIZED) {
            r.release()
            error("could not start")
        }
        return MicSession(r)
    }

    private inner class MicSession(private val r: AudioRecord) : CaptureSession {
        override fun run(alive: () -> Boolean, onData: () -> Unit) {
            val pcm = ShortArray(512)
            val mono = FloatArray(512)
            val silence = SilenceWatch("Microphone hears nothing.")
            r.startRecording()
            while (alive()) {
                val n = r.read(pcm, 0, pcm.size)
                if (n < 0) error("read error $n") // e.g. the system's audio service restarted
                if (n == 0) continue
                onData()
                val m = AudioAnalyzer.toMono(pcm, n, 1, mono)
                publish(analyzer.process(mono, m))
                silence.update(AudioAnalyzer.rms(mono, m) > 0.0005f)
            }
        }

        override fun close() {
            try { r.stop() } catch (_: Exception) {}
            r.release()
        }
    }

    // ------------------------------------------------------------------ phone output (Visualizer)

    fun startPhone(): Boolean = synchronized(gate) {
        stop()
        val s = try {
            openPhone()
        } catch (e: Throwable) {
            status.value = "Phone audio not available on this phone (${e.message}). Use MIC."
            BleLog.err(null, "music: Visualizer failed: $e")
            return false
        }
        begin(Source.PHONE, "Phone audio", s, ::openPhone)
        true
    }

    private fun openPhone(): CaptureSession {
        val v = Visualizer(0)
        try {
            v.enabled = false
            v.captureSize = Visualizer.getCaptureSizeRange()[1].coerceAtMost(2048)
            v.scalingMode = Visualizer.SCALING_MODE_NORMALIZED // independent of the volume knob
            v.enabled = true
        } catch (e: Throwable) {
            v.release()
            throw e
        }
        return PhoneSession(v)
    }

    private inner class PhoneSession(private val v: Visualizer) : CaptureSession {
        override fun close() {
            try { v.enabled = false } catch (_: Exception) {}
            v.release()
        }

        override fun run(alive: () -> Boolean, onData: () -> Unit) {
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
            var failed = 0
            while (alive()) {
                if (v.getFft(fft) != Visualizer.SUCCESS) {
                    // A hiccup now and then is normal; nothing but errors means the capture is dead.
                    if (++failed >= MAX_FAILED_READS) error("no data")
                    Thread.sleep(20)
                    continue
                }
                failed = 0
                onData()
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

    /** Runs [first] on the capture thread; a capture that breaks is reopened (see [keepCapturing]). */
    private fun begin(src: Source, name: String, first: CaptureSession, reopen: () -> CaptureSession) {
        _source.value = src
        status.value = null
        BleLog.info("music: capture started (${src.name})")
        val t = Thread({
            val me = Thread.currentThread()
            keepCapturing(
                first, reopen,
                alive = { _capture.value === me },
                onLost = { e ->
                    BleLog.err(null, "music: capture lost (${src.name}): $e")
                    status.value = "$name stopped: restarting…"
                    // Music mode stays on, but the lamps must not freeze on the last loud frame.
                    publish(_frame.value.copy(bass = 0f, hats = 0f, level = 0f, breakMs = 0))
                },
                onBack = {
                    BleLog.info("music: capture is back (${src.name})")
                    status.value = null
                },
            )
        }, "h4-music").apply { priority = Thread.MAX_PRIORITY }
        _capture.value = t
        t.start()
    }

    /** @param only stop just this capture: nothing happens when a newer one runs by now. */
    fun stop(only: Thread? = null): Unit = synchronized(gate) {
        val t = _capture.value ?: return
        if (only != null && only !== t) return
        _capture.value = null
        t.interrupt()
        t.join(500)
        _source.value = null
        _frame.value = MusicFrame()
        synchronized(this) { history.clear() }
        BleLog.info("music: capture stopped")
    }

    private companion object {
        /** Failed Visualizer reads in a row (one per 20 ms) before the capture counts as dead: 2 s. */
        const val MAX_FAILED_READS = 100
    }
}
