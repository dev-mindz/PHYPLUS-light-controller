package com.h4control.effects

import com.h4control.audio.MusicFrame
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * @param clock wall-clock time in ms; tests pass a virtual clock so recorded frames are exact.
 */
class EffectsEngine(
    private val scope: CoroutineScope,
    private val out: EffectOutput,
    internal val clock: () -> Long = System::currentTimeMillis,
) {
    private val _running = MutableStateFlow<Effect?>(null)
    val running: StateFlow<Effect?> = _running

    /** True while the drum-pad view owns the lamps. */
    private val _padMode = MutableStateFlow(false)
    val padMode: StateFlow<Boolean> = _padMode

    /** 0 = slow … 1 = fast ("rave"); the default 0.625 gives a 240 ms cycle (see [periodMs]). */
    val speed = MutableStateFlow(DEFAULT_SPEED)
    val mode = MutableStateFlow(EffectMode.INDEPENDENT)

    /** Every new flash alternates white / yellow instead of using the lamp's own colour. */
    val multicolor = MutableStateFlow(false)

    /**
     * Alternate colour: every round of the effect switches the colour of *all* flashes,
     * e.g. 3× yellow left, 3× yellow right, 3× white left, 3× white right.
     */
    val alternate = MutableStateFlow(false)
    @Volatile internal var round = 0
        private set
    internal fun nextRound() { round++ }

    /** Flashes per burst for #x STROBE and STACK. */
    val flashCount = MutableStateFlow(3)

    /** Effects: on ⇄ off swapped (lamps normally on, the effect "flashes" them off). */
    val invert = MutableStateFlow(false)

    val padsInvert = MutableStateFlow(false)
    val padsMulticolor = MutableStateFlow(false)

    val musicMulticolor = MutableStateFlow(false)
    val musicAlternate = MutableStateFlow(false)
    val musicInvert = MutableStateFlow(false)

    private val inMusic get() = _running.value == Effect.MUSIC

    private fun multiOn() = when {
        _padMode.value -> padsMulticolor.value
        inMusic -> musicMulticolor.value
        else -> multicolor.value
    }
    private fun alternateOn() = !_padMode.value && if (inMusic) musicAlternate.value else alternate.value
    private fun invertOn() = if (inMusic) musicInvert.value else invert.value

    val musicMode = MutableStateFlow(MusicMode.BASS_FLASH)
    val musicHitMs = MutableStateFlow(DEFAULT_HIT_MS)
    @Volatile internal var musicFeed: (() -> MusicFrame)? = null
        private set

    fun startMusic(feed: () -> MusicFrame, targets: List<EffectTarget>, rows: Int, cols: Int, handOver: Boolean = false) {
        musicFeed = feed
        start(Effect.MUSIC, targets, rows, cols, handOver = handOver)
    }

    internal fun musicTitle() = "MUSIC · ${musicMode.value.title}"

    // ------------------------------------------------------------------- morse

    val morseWpm = MutableStateFlow(Morse.DEFAULT_WPM)
    val morseRepeat = MutableStateFlow(true)
    private val _morseText = MutableStateFlow("")
    val morseText: StateFlow<String> = _morseText
    private val _morseCursor = MutableStateFlow(-1)
    val morseCursor: StateFlow<Int> = _morseCursor

    fun startMorse(text: String, targets: List<EffectTarget>, rows: Int, cols: Int, handOver: Boolean = false) {
        _morseText.value = Morse.sanitize(text)
        start(Effect.MORSE, targets, rows, cols, handOver = handOver)
    }

    private fun morseTitle() = "MORSE · ${_morseText.value.take(16)}"

    private suspend fun runMorse(t: List<EffectTarget>) {
        val segments = Morse.timeline(_morseText.value)
        fun all(on: Boolean) = t.forEach { emit(it, it.color, if (on) 100f else 0f, allowMulti = false) }
        all(false)
        if (segments.isEmpty()) awaitCancellation()
        delay(Morse.unitMs(morseWpm.value) * 3)
        while (true) {
            for (s in segments) {
                _morseCursor.value = s.charIndex
                all(s.on)
                delay(Morse.unitMs(morseWpm.value) * s.units)
            }
            all(false)
            _morseCursor.value = -1
            if (!morseRepeat.value) {
                scope.launch { stop() }
                awaitCancellation()
            }
            delay(Morse.unitMs(morseWpm.value) * 7)
        }
    }

    internal val _runningTitle = MutableStateFlow<String?>(null)
    val runningTitle: StateFlow<String?> = _runningTitle

    private val _preview = MutableStateFlow<Map<Int, PreviewFrame>>(emptyMap())
    val preview: StateFlow<Map<Int, PreviewFrame>> = _preview

    private var job: Job? = null
    private val lock = Mutex()
    private var padTargets: List<EffectTarget> = emptyList()

    private val lastLevel = HashMap<Int, Float>()
    private val flip = HashMap<Int, Boolean>()

    @Volatile internal var demoColor: Float? = null
    @Volatile internal var demoBright: Float? = null
    private fun colorOf(i: Int) = demoColor ?: out.colorOf(i)
    private fun brightnessOf(i: Int) = demoBright ?: out.brightnessOf(i)

    internal val EffectTarget.color: Float get() = colorOf(index)

    /** Full on/off cycle length in ms for the current speed (1500 ms … 80 ms, exponential). */
    fun periodMs(s: Float = speed.value): Long = (1500.0 * (80.0 / 1500.0).pow(s.toDouble())).toLong()

    /** On (and off) time of one strobe flash: Rapid strobe and the pads strobe share it. */
    fun strobeFlashMs(s: Float = speed.value): Long = (periodMs(s) / 4).coerceIn(30, 400)

    @Volatile private var activeTargets: List<EffectTarget> = emptyList()

    fun owns(index: Int): Boolean = activeTargets.any { it.index == index }

    @Volatile private var blendStart = 0L
    @Volatile private var blendMs = 0L
    @Volatile private var baseline: Map<Int, PreviewFrame> = emptyMap()

    private fun blendFor(effect: Effect): Long = when (effect) {
        Effect.PULSE, Effect.COLOR_SHIFT, Effect.HALOGEN_GLOW -> 700L
        else -> 0L
    }

    fun startCustom(custom: CustomEffect, targets: List<EffectTarget>, rows: Int, cols: Int, handOver: Boolean = false) =
        start(Effect.CUSTOM, targets, rows, cols, custom, handOver)

    data class Plan(val effect: Effect, val targets: List<EffectTarget>, val rows: Int, val cols: Int, val custom: CustomEffect?)

    @Volatile var plan: Plan? = null
        private set

    fun copySettingsFrom(o: EffectsEngine) {
        speed.value = o.speed.value
        mode.value = o.mode.value
        multicolor.value = o.multicolor.value
        alternate.value = o.alternate.value
        flashCount.value = o.flashCount.value
        invert.value = o.invert.value
        musicMulticolor.value = o.musicMulticolor.value
        musicAlternate.value = o.musicAlternate.value
        musicInvert.value = o.musicInvert.value
        musicMode.value = o.musicMode.value
        musicHitMs.value = o.musicHitMs.value
        musicFeed = o.musicFeed
        morseWpm.value = o.morseWpm.value
        morseRepeat.value = o.morseRepeat.value
        _morseText.value = o._morseText.value
    }

    fun retarget(targets: List<EffectTarget>, handOver: Boolean) {
        val p = plan ?: return
        start(p.effect, targets, p.rows, p.cols, p.custom, handOver)
    }

    fun start(
        effect: Effect,
        targets: List<EffectTarget>,
        rows: Int,
        cols: Int,
        custom: CustomEffect? = null,
        handOver: Boolean = false,
    ) {
        plan = if (targets.isEmpty()) null else Plan(effect, targets, rows, cols, custom)
        scope.launch {
            lock.withLock {
                val shown = _preview.value
                baseline = targets.associate { t ->
                    t.index to (shown[t.index] ?: PreviewFrame(out.colorOf(t.index), out.brightnessOf(t.index)))
                }
                val dropped = activeTargets.filter { old -> targets.none { it.index == old.index } }
                stopLocked(fade = false, keepPlan = true, untouched = if (handOver) dropped.map { it.index }.toSet() else emptySet())
                if (!handOver) dropped.forEach { out.frame(it.index, out.colorOf(it.index), out.restBrightnessOf(it.index)) }
                if (targets.isEmpty()) return@withLock
                activeTargets = targets
                blendMs = blendFor(effect)
                blendStart = clock()
                _running.value = effect
                _runningTitle.value = custom?.name
                    ?: when (effect) {
                        Effect.MUSIC -> musicTitle()
                        Effect.MORSE -> morseTitle()
                        else -> effect.title(flashCount.value)
                    }
                job = scope.launch {
                    if (custom != null) runCustom(custom, targets, rows, cols) else run(effect, targets, rows, cols)
                }
            }
        }
    }

    suspend fun stopHandOver() = lock.withLock {
        stopLocked(fade = false, untouched = activeTargets.map { it.index }.toSet())
    }

    suspend fun stop(fade: Boolean = true) = lock.withLock { stopLocked(fade) }

    private suspend fun stopLocked(fade: Boolean, keepPlan: Boolean = false, untouched: Set<Int> = emptySet()) {
        val was = _running.value
        if (!keepPlan) plan = null
        job?.cancelAndJoin()
        job = null
        stopPadStrobes()
        if (was == Effect.HW_FLASH) {
            out.hwFlash(activeTargets.map { it.index } - untouched, false)
            delay(150)
        }
        val fadeNeeded = fade && (was != null || _padMode.value)
        _running.value = null
        _runningTitle.value = null
        _morseCursor.value = -1
        if (fadeNeeded) fadeOut(steps = if (was == Effect.MORSE) 1 else 14)
        demoColor = null
        demoBright = null
        _padMode.value = false
        activeTargets = emptyList()
        blendMs = 0
        resetFrames()
    }

    private suspend fun fadeOut(steps: Int = 14) {
        val from = _preview.value
        if (from.isEmpty() || activeTargets.isEmpty()) return
        for (i in 1..steps) {
            val k = i / steps.toFloat()
            val e = smoothstep(k)
            activeTargets.forEach { t ->
                val f = from[t.index] ?: PreviewFrame(out.colorOf(t.index), 0f)
                val c = f.color + (out.colorOf(t.index) - f.color) * e
                val rest = out.restBrightnessOf(t.index)
                val b = f.brightness + (rest - f.brightness) * e
                _preview.value = _preview.value + (t.index to PreviewFrame(c, b))
                out.frame(t.index, c, if (i == steps) rest else b)
            }
            delay(50)
        }
    }

    @Synchronized
    private fun resetFrames() {
        _preview.value = emptyMap()
        round = 0
        lastLevel.clear()
        flip.clear()
    }

    // ------------------------------------------------------------------- pads

    suspend fun startPads(targets: List<EffectTarget>) = lock.withLock {
        stopLocked(fade = false)
        padTargets = targets
        activeTargets = targets
        _padMode.value = true
        held.clear()
        refreshPads()
    }

    private val held = HashSet<Int>()
    val padsStrobe = MutableStateFlow(false)
    private val padStrobeJobs = ConcurrentHashMap<Int, Job>()

    private fun startPadStrobe(t: EffectTarget) {
        padStrobeJobs.remove(t.index)?.cancel()
        padStrobeJobs[t.index] = scope.launch {
            var lit = true
            while (true) {
                emit(t, t.color, if (lit) 100f else 0f, invertible = false)
                lit = !lit
                delay(strobeFlashMs())
            }
        }
    }

    private fun stopPadStrobes() {
        padStrobeJobs.values.forEach { it.cancel() }
        padStrobeJobs.clear()
    }

    private fun padLevelOn(pressed: Boolean) = if (padsInvert.value) (if (pressed) 100f else 0f) else (if (pressed) 0f else 100f)

    fun refreshPads() {
        if (!_padMode.value) return
        stopPadStrobes()
        padTargets.forEach {
            if (padsStrobe.value && it.index in held) startPadStrobe(it)
            else emit(it, it.color, padLevelOn(it.index in held), allowMulti = true, invertible = false)
        }
    }

    fun pad(index: Int, on: Boolean) {
        if (!_padMode.value) return
        val t = padTargets.firstOrNull { it.index == index } ?: return
        if (on) held += index else held -= index
        if (padsStrobe.value) {
            padStrobeJobs.remove(index)?.cancel()
            if (on) { startPadStrobe(t); return }
            emit(t, t.color, padLevelOn(false), invertible = false)
            return
        }
        emit(t, t.color, padLevelOn(on), invertible = false)
    }

    suspend fun stopPads(fade: Boolean = true) = lock.withLock {
        if (_padMode.value) stopLocked(fade)
    }

    // ------------------------------------------------------------------- frames

    @Synchronized
    internal fun emit(
        t: EffectTarget,
        color: Float,
        levelIn: Float,
        allowMulti: Boolean = true,
        invertible: Boolean = true,
    ) {
        val level = if (invertible && invertOn()) 100f - levelIn.coerceIn(0f, 100f) else levelIn
        val brightness = if (level <= 0f) 0f else (level / 100f * brightnessOf(t.index)).coerceAtLeast(1f)
        var c = color
        val multi = multiOn()
        if (allowMulti && multi && brightness > 0f) {
            if ((lastLevel[t.index] ?: 0f) <= 0f) flip[t.index] = !(flip[t.index] ?: true)
            c = if (flip[t.index] == true) YELLOW else WHITE
        } else if (allowMulti && alternateOn()) {
            c = if (round % 2 == 0) YELLOW else WHITE
        }
        lastLevel[t.index] = brightness
        var outB = brightness
        if (blendMs > 0) {
            val k = ((clock() - blendStart) / blendMs.toFloat()).coerceIn(0f, 1f)
            if (k < 1f) {
                val e = smoothstep(k)
                baseline[t.index]?.let { b0 ->
                    c = b0.color + (c - b0.color) * e
                    outB = b0.brightness + (brightness - b0.brightness) * e
                }
            } else {
                blendMs = 0
            }
        }
        _preview.value = _preview.value + (t.index to PreviewFrame(c, outB))
        out.frame(t.index, c, outB)
    }

    internal fun show(list: List<EffectTarget>, on: Boolean, color: Float? = null, brightness: Float = 100f) =
        list.forEach { emit(it, color ?: it.color, if (on) brightness else 0f) }

    internal suspend fun run(effect: Effect, t: List<EffectTarget>, rows: Int, cols: Int) {
        val sync = mode.value == EffectMode.SYNCHRONIZED
        fun side(x: EffectTarget): Int = if (sync) 0 else physicalSide(x.row, x.col, rows, cols)
        val a = t.filter { side(it) == 0 }
        val b = t.filter { side(it) == 1 }
        val half = { (periodMs() / 2).coerceAtLeast(30) }

        when (effect) {
            Effect.WIG_WAG -> while (true) {
                show(a, true); show(b, false); delay(half())
                show(a, false); show(b, true); delay(half())
                nextRound()
            }

            Effect.CHECKERBOARD -> {
                val even = if (sync) t else t.filter { (it.row + it.col) % 2 == 0 }
                val odd = if (sync) emptyList() else t.filter { (it.row + it.col) % 2 != 0 }
                while (true) {
                    show(even, true); show(odd, false); delay(half())
                    show(even, false); show(odd, true); delay(half())
                    nextRound()
                }
            }

            Effect.CENTER_OUT -> {
                val rings = centerOutRings(t, cols, sync)
                val n = rings.size
                val seq = bounceOrder(n)
                while (true) {
                    for (step in seq) {
                        rings.forEachIndexed { idx, group -> show(group, idx == step) }
                        delay(half())
                        if (n <= 1) {
                            show(t, false)
                            delay(half())
                        }
                    }
                    nextRound()
                }
            }

            Effect.ROW_ALTERNATE -> {
                val top = if (sync) t else t.filter { it.row % 2 == 0 }
                val bottom = if (sync) emptyList() else t.filter { it.row % 2 != 0 }
                while (true) {
                    show(top, true); show(bottom, false); delay(half())
                    show(top, false); show(bottom, true); delay(half())
                    nextRound()
                }
            }

            Effect.CROSSFIRE -> {
                val crossA = if (sync) t else if (rows > 1 && cols > 1) {
                    t.filter { (it.row + it.col) % 2 == 0 }
                } else {
                    t.filterIndexed { idx, _ -> idx % 2 == 0 }
                }
                val crossB = if (sync) emptyList() else t - crossA.toSet()
                while (true) {
                    show(crossA, true); show(crossB, false); delay(half())
                    show(crossA, false); show(crossB, true); delay(half())
                    nextRound()
                }
            }

            Effect.DOUBLE_TAP -> {
                val groups = if (sync || b.isEmpty()) listOf(t) else listOf(a, b)
                show(t, false)
                while (true) {
                    for (g in groups) {
                        val tap = (periodMs() / 6).coerceIn(30, 85)
                        val pause = (periodMs() * 0.75).toLong().coerceAtLeast(120)
                        show(t - g.toSet(), false)
                        repeat(2) {
                            show(g, true); delay(tap)
                            show(g, false); delay(tap)
                        }
                        delay(pause)
                    }
                    nextRound()
                }
            }

            Effect.CRUISE_STROBE -> {
                // Constant 20% marker glow in the lamp's own color, flashing 100% in the contrasting color (Yellow <-> White).
                val path = if (sync) listOf(t) else sweepPath(t, rows, cols).map { listOf(it) }
                val baseGlow = 20f
                fun flashColor(lamp: EffectTarget): Float =
                    if (multicolor.value || alternate.value) lamp.color
                    else if (lamp.color < 50f) WHITE else YELLOW

                while (true) {
                    for (activeGroup in path) {
                        val flashDur = (periodMs() / 5).coerceIn(35, 110)
                        path.forEach { g ->
                            if (g == activeGroup) {
                                g.forEach { emit(it, flashColor(it), 100f) }
                            } else {
                                g.forEach { emit(it, it.color, baseGlow) }
                            }
                        }
                        delay(flashDur)
                        t.forEach { emit(it, it.color, baseGlow) }
                        delay((periodMs() / 3).coerceAtLeast(40))
                    }
                    nextRound()
                }
            }

            Effect.HALOGEN_GLOW -> {
                val groups = if (sync || b.isEmpty()) listOf(t) else listOf(a, b)
                val tick = 30L
                val level = HashMap<Int, Float>()
                var activeIdx = 0
                while (true) {
                    val g = groups[activeIdx % groups.size]
                    g.forEach { level[it.index] = 100f }
                    val stepDuration = (periodMs() * 1.4).toLong().coerceAtLeast(220)
                    val tau = (stepDuration * 0.42f).coerceAtLeast(80f)
                    val steps = (stepDuration / tick).toInt().coerceAtLeast(1)
                    repeat(steps) {
                        t.forEach { lamp ->
                            val cur = level[lamp.index] ?: 0f
                            val next = if (cur < 2f) 0f else cur * exp(-tick / tau)
                            level[lamp.index] = next
                            val filamentColor = if (multicolor.value || alternate.value) lamp.color else next.coerceIn(0f, 100f)
                            emit(lamp, filamentColor, next)
                        }
                        delay(tick)
                    }
                    activeIdx++
                    if (activeIdx % groups.size == 0) nextRound()
                }
            }

            Effect.DUAL_TONE -> while (true) {
                val swap = round % 2 == 1
                val leftCol = if (swap) YELLOW else WHITE
                val rightCol = if (swap) WHITE else YELLOW
                if (sync) {
                    show(t, true, color = leftCol, brightness = 100f)
                } else {
                    show(a, true, color = leftCol, brightness = 100f)
                    show(b, true, color = rightCol, brightness = 100f)
                }
                delay(half())
                nextRound()
            }

            Effect.TURBO_RAMP -> {
                val totalSteps = 18
                while (true) {
                    for (step in 0 until totalSteps) {
                        val progress = step / (totalSteps - 1).toFloat()
                        val stepDelay = (360.0 * (32.0 / 360.0).pow(progress.toDouble())).toLong()
                        if (sync || step >= totalSteps - 6) {
                            show(t, step % 2 == 0)
                        } else {
                            val leftOn = step % 2 == 0
                            show(a, leftOn)
                            show(b, !leftOn)
                        }
                        delay(stepDelay)
                    }
                    show(t, false)
                    delay(280)
                    nextRound()
                }
            }

            Effect.TRIPLE_STROBE -> {
                show(t, false)
                while (true) {
                    for (g in listOf(a, b).filter { it.isNotEmpty() }) {
                        val f = (periodMs() / 8).coerceIn(35, 120)
                        show(t - g.toSet(), false)
                        repeat(flashCount.value) {
                            show(g, true); delay(f)
                            show(g, false); delay(f)
                        }
                        delay(half())
                    }
                    nextRound()
                }
            }

            Effect.STACK -> {
                val groups = if (sync) listOf(t) else t.sortedBy { it.index }.map { listOf(it) }
                show(t, false)
                while (true) {
                    for (stayOn in listOf(true, false)) {
                        for (g in groups) {
                            val f = (periodMs() / 8).coerceIn(35, 120)
                            repeat(flashCount.value) {
                                show(g, !stayOn); delay(f)
                                show(g, stayOn); delay(f)
                            }
                            show(g, stayOn)
                            delay(half())
                        }
                    }
                    nextRound()
                }
            }

            Effect.GRID_SWEEP -> {
                val path = sweepPath(t, rows, cols).map { listOf(it) }
                val n = path.size
                val seq = bounceOrder(n)
                while (true) {
                    for (p in seq) {
                        path.forEachIndexed { k, g -> show(g, k == p) }
                        delay(half())
                        if (n <= 1) { show(t, false); delay(half()) }
                    }
                    nextRound()
                }
            }

            Effect.PULSE -> {
                var phase = PI
                val tick = 40L
                fun level(ph: Double) = (100.0 * (0.5 - 0.5 * cos(ph))).toFloat()
                fun colorAt(x: EffectTarget, ph: Double): Float =
                    if (!multicolor.value && !alternate.value) x.color
                    else if (floor(ph / (2 * PI)).toLong() % 2 == 0L) WHITE else YELLOW
                val offs = waveOffsets(t, rows, cols, sync)
                while (true) {
                    val periodT = (periodMs() * 4).coerceAtLeast(600)
                    t.forEach { val ph = phase + offs.getValue(it.index); emit(it, colorAt(it, ph), level(ph), allowMulti = false) }
                    phase += 2 * PI * tick / periodT
                    delay(tick)
                }
            }

            Effect.COLOR_SHIFT -> {
                val tick = 40L
                fun mix(ph: Double) = (50.0 + 50.0 * cos(ph)).toFloat()
                var phase = acos(((t.firstOrNull()?.color ?: 100f) - 50.0) / 50.0)
                val offs = waveOffsets(t, rows, cols, sync)
                while (true) {
                    val periodT = (periodMs() * 3).coerceAtLeast(500)
                    t.forEach { emit(it, mix(phase + offs.getValue(it.index)), 100f, allowMulti = false, invertible = false) }
                    phase += 2 * PI * tick / periodT
                    delay(tick)
                }
            }

            Effect.RAPID_STROBE -> while (true) {
                repeat(flashCount.value) {
                    val f = strobeFlashMs()
                    show(t, true); delay(f)
                    show(t, false); delay(f)
                }
                nextRound()
            }

            Effect.CUSTOM -> awaitCancellation()
            Effect.MUSIC -> runMusic(t, rows, cols)
            Effect.DEMO -> runDemo(t, rows, cols)
            Effect.MORSE -> runMorse(t)

            Effect.HW_FLASH -> {
                t.forEach { emit(it, it.color, 100f, allowMulti = false, invertible = false) }
                out.hwFlash(t.map { it.index }, true)
                t.forEach { _preview.value = _preview.value + (it.index to PreviewFrame(it.color, out.brightnessOf(it.index))) }
                awaitCancellation()
            }
        }
    }

    /** Every lamp once, in sweep order (see [sweepOrder]). */
    fun sweepPath(t: List<EffectTarget>, rows: Int, cols: Int): List<EffectTarget> = sweepOrder(t, rows, cols)

    /** Phase offset per lamp for wave effects (see [waveOffsetsOf]). */
    fun waveOffsets(t: List<EffectTarget>, rows: Int, cols: Int, sync: Boolean): Map<Int, Double> =
        waveOffsetsOf(t, rows, cols, sync)

    /** The earlier effect [e] looks exactly like on this grid and mode, or null (see [duplicateEffectOf]). */
    fun duplicateOf(e: Effect, rows: Int, cols: Int, m: EffectMode = mode.value): Effect? = duplicateEffectOf(e, rows, cols, m)
}
