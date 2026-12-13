package com.h4control.effects

import com.h4control.audio.MusicFrame
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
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
import kotlinx.coroutines.withTimeoutOrNull

/** In title/subtitle, "#" is replaced by the flash count set on the effects page. */
enum class Effect(val title: String, val subtitle: String, val builtIn: Boolean = true) {
    WIG_WAG("WIG-WAG", "Left / right flash"),
    TRIPLE_STROBE("#x STROBE", "#x left, #x right"),
    STACK("STACK", "#x on, then #x off"),
    GRID_SWEEP("SWEEP", "Knight Rider"),
    CHECKERBOARD("CHECKER", "Diagonal flash"),
    PULSE("PULSE", "Breathing"),
    COLOR_SHIFT("COLOR SHIFT", "White to yellow fade"),
    RAPID_STROBE("RAPID STROBE", "All lights"),
    HW_FLASH("HW FLASH", "Built-in firmware"),
    DEMO("DEMO", "Showcase of everything"),
    CUSTOM("CUSTOM", "Your own blocks", builtIn = false),
    MUSIC("MUSIC", "Follows the beat", builtIn = false),
    MORSE("MORSE", "Flashes a text in Morse code", builtIn = false);

    fun title(count: Int) = title.replace("#", count.toString())
    fun subtitle(count: Int) = subtitle.replace("#", count.toString())
}

enum class EffectMode { INDEPENDENT, SYNCHRONIZED }

/** What music mode does with the sound. */
enum class MusicMode(val title: String, val subtitle: String) {
    BASS_FLASH("BASS FLASH", "All flash on the kick"),
    BASS_PULSE("BASS PULSE", "Brightness = bass"),
    BOUNCE("BOUNCE", "Kick: left, right, …"),
    BASS_HATS("BASS + HATS", "Kick yellow, hi-hat white"),
    SPLIT("SPLIT", "Left bass, right hi-hats"),
    METER("LEVEL METER", "More volume, more lights"),
}

data class EffectTarget(val index: Int, val row: Int, val col: Int)

/** What the engine drives. Brightness 0 means "off". */
interface EffectOutput {
    fun frame(index: Int, color: Float, brightness: Float)
    /** Firmware flash on / off for the lamps at these slot indices. */
    suspend fun hwFlash(indices: List<Int>, on: Boolean)

    /** The lamp's current solid colour (read every frame, so it can change mid-effect). */
    fun colorOf(index: Int): Float

    /** The lamp's own brightness setting: effects never go brighter than this. */
    fun brightnessOf(index: Int): Float

    /** What the lamp shows without an effect (0 when the lights are switched off on the main screen). */
    fun restBrightnessOf(index: Int): Float = brightnessOf(index)
}

data class PreviewFrame(val color: Float, val brightness: Float)

const val DEFAULT_HIT_MS = 180f

private const val WHITE = 100f
private const val YELLOW = 0f

/** Effect speed at start: 0.625 = 240 ms per on/off cycle. */
const val DEFAULT_SPEED = 0.625f

/**
 * @param clock wall-clock time in ms; tests pass a virtual clock so recorded frames are exact.
 */
class EffectsEngine(
    private val scope: CoroutineScope,
    private val out: EffectOutput,
    private val clock: () -> Long = System::currentTimeMillis,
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
    @Volatile private var round = 0
    private fun nextRound() { round++ }

    /** Flashes per burst for #x STROBE and STACK. */
    val flashCount = MutableStateFlow(3)

    /** Effects: on ⇄ off swapped (lamps normally on, the effect "flashes" them off). */
    val invert = MutableStateFlow(false)

    /**
     * Pads: false (default) = lamps on, holding a pad switches that lamp OFF.
     * true = lamps off, holding a pad switches it ON.
     */
    val padsInvert = MutableStateFlow(false)

    /**
     * Multicolor for the pads only, off by default: the pads start from the colours set on the
     * main screen, whatever MULTICOLOR / ALTERNATE the effects were using.
     */
    val padsMulticolor = MutableStateFlow(false)

    /**
     * Music mode has its own Multicolor / Alternate / Invert, independent of the effects tab
     * (like the pads): switching Invert for effects must not change music mode and back.
     */
    val musicMulticolor = MutableStateFlow(false)
    val musicAlternate = MutableStateFlow(false)
    val musicInvert = MutableStateFlow(false)

    private val inMusic get() = _running.value == Effect.MUSIC

    /** The colour toggles that apply to what runs now: pads, music or the effects. */
    private fun multiOn() = when {
        _padMode.value -> padsMulticolor.value
        inMusic -> musicMulticolor.value
        else -> multicolor.value
    }
    private fun alternateOn() = !_padMode.value && if (inMusic) musicAlternate.value else alternate.value
    private fun invertOn() = if (inMusic) musicInvert.value else invert.value

    /** Music mode: which reaction, and where the sound comes from (set by the controller). */
    val musicMode = MutableStateFlow(MusicMode.BASS_FLASH)

    /** How long a bass hit keeps the lights on (decay time of the flash, ms). */
    val musicHitMs = MutableStateFlow(DEFAULT_HIT_MS)
    @Volatile private var musicFeed: (() -> MusicFrame)? = null

    fun startMusic(feed: () -> MusicFrame, targets: List<EffectTarget>, rows: Int, cols: Int, handOver: Boolean = false) {
        musicFeed = feed
        start(Effect.MUSIC, targets, rows, cols, handOver = handOver)
    }

    private fun musicTitle() = "MUSIC · ${musicMode.value.title}"

    // ------------------------------------------------------------------- morse

    /** Morse speed in words per minute; read live, so the slider works while sending. */
    val morseWpm = MutableStateFlow(Morse.DEFAULT_WPM)
    /** true = send the text again and again; false = send once, then back to normal light. */
    val morseRepeat = MutableStateFlow(true)
    private val _morseText = MutableStateFlow("")
    /** The text MORSE is sending (sanitized). */
    val morseText: StateFlow<String> = _morseText
    private val _morseCursor = MutableStateFlow(-1)
    /** Position in the text that is being flashed now, -1 = none. */
    val morseCursor: StateFlow<Int> = _morseCursor

    fun startMorse(text: String, targets: List<EffectTarget>, rows: Int, cols: Int, handOver: Boolean = false) {
        _morseText.value = Morse.sanitize(text)
        start(Effect.MORSE, targets, rows, cols, handOver = handOver)
    }

    private fun morseTitle() = "MORSE · ${_morseText.value.take(16)}"

    private suspend fun runMorse(t: List<EffectTarget>) {
        val segments = Morse.timeline(_morseText.value)
        // All lamps send the same text together, in their own colour.
        fun all(on: Boolean) = t.forEach { emit(it, it.color, if (on) 100f else 0f, allowMulti = false) }
        all(false)
        if (segments.isEmpty()) awaitCancellation()
        delay(Morse.unitMs(morseWpm.value) * 3) // a short dark moment before the first letter
        while (true) {
            for (s in segments) {
                _morseCursor.value = s.charIndex
                all(s.on)
                delay(Morse.unitMs(morseWpm.value) * s.units)
            }
            all(false)
            _morseCursor.value = -1
            if (!morseRepeat.value) {
                scope.launch { stop() } // done: fade back to the normal light
                awaitCancellation()
            }
            delay(Morse.unitMs(morseWpm.value) * 7) // word gap before the next round
        }
    }

    private val _runningTitle = MutableStateFlow<String?>(null)
    /** Name of what is running, e.g. "5x STROBE" or a custom effect's name. */
    val runningTitle: StateFlow<String?> = _runningTitle

    private val _preview = MutableStateFlow<Map<Int, PreviewFrame>>(emptyMap())
    val preview: StateFlow<Map<Int, PreviewFrame>> = _preview

    private var job: Job? = null
    private val lock = Mutex()
    private var padTargets: List<EffectTarget> = emptyList()

    // Multicolor bookkeeping, per light.
    private val lastLevel = HashMap<Int, Float>()
    private val flip = HashMap<Int, Boolean>()

    // DEMO mode overrides the lamps' own colour / brightness while it runs.
    @Volatile private var demoColor: Float? = null
    @Volatile private var demoBright: Float? = null
    private fun colorOf(i: Int) = demoColor ?: out.colorOf(i)
    private fun brightnessOf(i: Int) = demoBright ?: out.brightnessOf(i)

    private val EffectTarget.color: Float get() = colorOf(index)

    /** Full on/off cycle length in ms for the current speed (1500 ms … 80 ms, exponential). */
    fun periodMs(s: Float = speed.value): Long = (1500.0 * (80.0 / 1500.0).pow(s.toDouble())).toLong()

    /** On (and off) time of one strobe flash: Rapid strobe and the pads strobe share it. */
    fun strobeFlashMs(s: Float = speed.value): Long = (periodMs(s) / 4).coerceIn(30, 400)

    /** Targets of the effect / pads that is running, for the fade-out. */
    @Volatile private var activeTargets: List<EffectTarget> = emptyList()

    /** True while a running effect or the pads drive lamp [index] (others take solid light commands). */
    fun owns(index: Int): Boolean = activeTargets.any { it.index == index }

    // Fade-in: for the first [blendMs] each frame is mixed with what the lamp showed before.
    @Volatile private var blendStart = 0L
    @Volatile private var blendMs = 0L
    @Volatile private var baseline: Map<Int, PreviewFrame> = emptyMap()

    private fun blendFor(effect: Effect): Long = when (effect) {
        Effect.PULSE, Effect.COLOR_SHIFT -> 700L // smooth effects: glide in
        // Strobes start hard: their first frame switches the other lamps off, and a blend
        // would keep those lamps on (that was the "right lamp stays on" bug).
        else -> 0L
    }

    fun startCustom(custom: CustomEffect, targets: List<EffectTarget>, rows: Int, cols: Int, handOver: Boolean = false) =
        start(Effect.CUSTOM, targets, rows, cols, custom, handOver)

    /** What this engine was last told to run (set at once, before the start coroutine runs). */
    data class Plan(val effect: Effect, val targets: List<EffectTarget>, val rows: Int, val cols: Int, val custom: CustomEffect?)

    @Volatile var plan: Plan? = null
        private set

    /** Copy every effect setting from [o] (a lamp that leaves the selection keeps its effect as it was). */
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

    /** Run the same effect again on other lamps (see [start] for [handOver]). */
    fun retarget(targets: List<EffectTarget>, handOver: Boolean) {
        val p = plan ?: return
        start(p.effect, targets, p.rows, p.cols, p.custom, handOver)
    }

    /**
     * @param handOver lamps that this engine drove but [targets] leaves out are left exactly as
     *   they are (another engine takes them over); otherwise they go back to their own light.
     */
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
                // Start from whatever the lamps show now (solid light or the previous effect).
                val shown = _preview.value
                baseline = targets.associate { t ->
                    t.index to (shown[t.index] ?: PreviewFrame(out.colorOf(t.index), out.brightnessOf(t.index)))
                }
                // Lamps the previous effect drove but this one does not: back to their own light.
                val dropped = activeTargets.filter { old -> targets.none { it.index == old.index } }
                // Switching effects: the fade-in below covers the change.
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

    /** Stop without touching the lamps: another engine takes them over. */
    suspend fun stopHandOver() = lock.withLock {
        stopLocked(fade = false, untouched = activeTargets.map { it.index }.toSet())
    }

    /** @param fade smoothly blend from the last effect frame back to the normal light. */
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
        // The screen shows "stopped" at once; only the lamps take the soft fade below (buttons and
        // preset tiles must not wait ~0.7 s for it).
        val fadeNeeded = fade && (was != null || _padMode.value)
        _running.value = null
        _runningTitle.value = null
        _morseCursor.value = -1
        // Morse is on / off signalling: a fade back up would look like one extra flash, so it
        // goes straight back to the normal light (or stays dark when power is off).
        if (fadeNeeded) fadeOut(steps = if (was == Effect.MORSE) 1 else 14)
        demoColor = null
        demoBright = null
        _padMode.value = false
        activeTargets = emptyList()
        blendMs = 0
        resetFrames()
    }

    /** ~0.7 s ease ([steps] x 50 ms; 1 = a hard switch) from the last shown frame to each lamp's solid colour / brightness. */
    private suspend fun fadeOut(steps: Int = 14) {
        val from = _preview.value
        if (from.isEmpty() || activeTargets.isEmpty()) return
        for (i in 1..steps) {
            val k = i / steps.toFloat()
            val e = k * k * (3 - 2 * k) // smoothstep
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

    /** All lamps go dark; each pad then lights its lamp only while held. */
    suspend fun startPads(targets: List<EffectTarget>) = lock.withLock {
        stopLocked(fade = false)
        padTargets = targets
        activeTargets = targets
        _padMode.value = true
        held.clear()
        refreshPads()
    }

    private val held = HashSet<Int>()

    /** Pads: holding a pad strobes that lamp (at the effect speed) instead of switching it. */
    val padsStrobe = MutableStateFlow(false)
    private val padStrobeJobs = ConcurrentHashMap<Int, Job>()

    private fun startPadStrobe(t: EffectTarget) {
        padStrobeJobs.remove(t.index)?.cancel()
        padStrobeJobs[t.index] = scope.launch {
            // Same rhythm as Rapid strobe on the Effects tab (same speed slider).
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

    /** Lamp level for a pad: lamps on by default, a held pad switches it off (inverted: the other way). */
    private fun padLevelOn(pressed: Boolean) = if (padsInvert.value) (if (pressed) 100f else 0f) else (if (pressed) 0f else 100f)

    /** Re-apply all pads (after entering pad mode or flipping the invert toggle). */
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
            emit(t, t.color, padLevelOn(false), invertible = false) // released: back to rest
            return
        }
        emit(t, t.color, padLevelOn(on), invertible = false)
    }

    suspend fun stopPads(fade: Boolean = true) = lock.withLock {
        if (_padMode.value) stopLocked(fade)
    }

    // ------------------------------------------------------------------- frames

    /**
     * @param level 0–100 % *of the lamp's own brightness* (50 % lamp + level 100 = 50 % out).
     */
    @Synchronized
    private fun emit(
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
            // A fresh "off → on" edge picks the other colour: white, yellow, white, …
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
                val e = k * k * (3 - 2 * k)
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

    private fun show(list: List<EffectTarget>, on: Boolean, color: Float? = null, brightness: Float = 100f) =
        list.forEach { emit(it, color ?: it.color, if (on) brightness else 0f) }

    private suspend fun run(effect: Effect, t: List<EffectTarget>, rows: Int, cols: Int) {
        val sync = mode.value == EffectMode.SYNCHRONIZED
        // Left/right split: by column when there are several columns, else by row.
        fun side(x: EffectTarget): Int = when {
            sync -> 0
            cols > 1 -> if (x.col < (cols + 1) / 2) 0 else 1
            else -> if (x.row < (rows + 1) / 2) 0 else 1
        }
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

            Effect.TRIPLE_STROBE -> {
                show(t, false) // everything starts dark (the other side used to stay on)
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
                // One lamp after the other (grid order): N flashes and stay on … then N flashes and off.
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
                // Knight Rider over every single lamp (snake order through the grid), not per column.
                val path = sweepPath(t, rows, cols).map { listOf(it) }
                val n = path.size
                val seq = if (n <= 1) listOf(0) else (0 until n).toList() + (n - 2 downTo 1).toList()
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
                var phase = PI // start at full brightness (the light is on) and breathe down; darkest at 2πk
                val tick = 40L
                // 0 → lamp brightness → 0 (emit scales the level by the lamp's own brightness).
                fun level(ph: Double) = (100.0 * (0.5 - 0.5 * cos(ph))).toFloat()
                fun colorAt(x: EffectTarget, ph: Double): Float =
                    if (!multicolor.value && !alternate.value) x.color
                    else if (floor(ph / (2 * PI)).toLong() % 2 == 0L) WHITE else YELLOW // swaps while darkest
                // A wave that flows over every lamp in sweep order (2 lamps: counter-phase, as before).
                val offs = waveOffsets(t, rows, cols, sync)
                while (true) {
                    val periodT = (periodMs() * 4).coerceAtLeast(600)
                    t.forEach { val ph = phase + offs.getValue(it.index); emit(it, colorAt(it, ph), level(ph), allowMulti = false) }
                    phase += 2 * PI * tick / periodT
                    delay(tick)
                }
            }

            Effect.COLOR_SHIFT -> {
                // Smooth gradient white ⇝ yellow ⇝ white. Group B runs in counter-phase.
                val tick = 40L
                fun mix(ph: Double) = (50.0 + 50.0 * cos(ph)).toFloat()
                // Start the gradient at the lamp's current colour so there is no jump.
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

            Effect.CUSTOM -> awaitCancellation() // started through startCustom

            Effect.MUSIC -> runMusic(t, rows, cols)

            Effect.DEMO -> runDemo(t, rows, cols)
            Effect.MORSE -> runMorse(t)

            Effect.HW_FLASH -> {
                // The firmware flashes the lamp's current light: make sure that is the solid light.
                t.forEach { emit(it, it.color, 100f, allowMulti = false, invertible = false) }
                out.hwFlash(t.map { it.index }, true)
                t.forEach { _preview.value = _preview.value + (it.index to PreviewFrame(it.color, out.brightnessOf(it.index))) }
                awaitCancellation()
            }
        }
    }

    // ------------------------------------------------------------------- lamp order

    /**
     * Every lamp once, in a path through the grid that moves left to right: column by column,
     * down the first column, up the next (snake). 1xN and Nx1 grids are simply left to right.
     */
    fun sweepPath(t: List<EffectTarget>, rows: Int, cols: Int): List<EffectTarget> =
        if (cols <= 1) t.sortedBy { it.row }
        else t.sortedWith(compareBy<EffectTarget> { it.col }.thenBy { if (it.col % 2 == 0) it.row else -it.row })

    /** Phase offset per lamp for wave effects: spread evenly over one cycle along [sweepPath]. */
    fun waveOffsets(t: List<EffectTarget>, rows: Int, cols: Int, sync: Boolean): Map<Int, Double> {
        val path = sweepPath(t, rows, cols)
        return path.withIndex().associate { (k, x) ->
            x.index to if (sync || path.size <= 1) 0.0 else 2 * PI * k / path.size
        }
    }

    // ------------------------------------------------------------------- duplicates

    /**
     * On small grids some effects produce exactly the same on/off pattern (e.g. on 1x2 SWEEP and
     * CHECKER are both "left, right, left, …" like WIG-WAG). Returns the earlier effect this one
     * duplicates for this grid and mode, or null when it looks different.
     */
    fun duplicateOf(e: Effect, rows: Int, cols: Int, m: EffectMode = mode.value): Effect? {
        val candidates = listOf(Effect.WIG_WAG, Effect.GRID_SWEEP, Effect.CHECKERBOARD)
        if (e !in candidates) return null
        val mine = pattern(e, rows, cols, m) ?: return null
        return candidates.takeWhile { it != e }.firstOrNull { other -> pattern(other, rows, cols, m)?.let { sameCycle(it, mine) } == true }
    }

    /** One cycle of lit-lamp sets, one entry per half-period step (as run() plays them). */
    private fun pattern(e: Effect, rows: Int, cols: Int, m: EffectMode): List<Set<Int>>? {
        val sync = m == EffectMode.SYNCHRONIZED
        val all = (0 until rows * cols).toSet()
        fun row(i: Int) = i / cols
        fun col(i: Int) = i % cols
        fun side(i: Int) = when {
            sync -> 0
            cols > 1 -> if (col(i) < (cols + 1) / 2) 0 else 1
            else -> if (row(i) < (rows + 1) / 2) 0 else 1
        }
        return when (e) {
            Effect.WIG_WAG -> listOf(all.filter { side(it) == 0 }.toSet(), all.filter { side(it) == 1 }.toSet())
            Effect.CHECKERBOARD ->
                if (sync) listOf(all, emptySet())
                else listOf(all.filter { (row(it) + col(it)) % 2 == 0 }.toSet(), all.filter { (row(it) + col(it)) % 2 != 0 }.toSet())
            Effect.GRID_SWEEP -> {
                val path = sweepPath(all.map { EffectTarget(it, row(it), col(it)) }, rows, cols).map { setOf(it.index) }
                val n = path.size
                if (n <= 1) listOf(path.firstOrNull() ?: all, emptySet())
                else ((0 until n).toList() + (n - 2 downTo 1).toList()).map { path[it] }
            }
            else -> null
        }
    }

    /** Same sequence, possibly starting at another step. */
    private fun sameCycle(a: List<Set<Int>>, b: List<Set<Int>>): Boolean =
        a.size == b.size && a.indices.any { k -> a.indices.all { i -> a[(i + k) % a.size] == b[i] } }

    // ------------------------------------------------------------------- demo

    /**
     * Showcase: a smooth sweep through every colour and brightness, then each effect for a few
     * seconds, each in another colour / brightness. Loops until stopped.
     */
    private suspend fun runDemo(t: List<EffectTarget>, rows: Int, cols: Int) {
        val looks = listOf(WHITE to 100f, 50f to 70f, YELLOW to 100f, WHITE to 45f, YELLOW to 60f, 50f to 100f)
        val order = listOf(
            Effect.WIG_WAG, Effect.TRIPLE_STROBE, Effect.STACK, Effect.GRID_SWEEP,
            Effect.CHECKERBOARD, Effect.PULSE, Effect.COLOR_SHIFT, Effect.RAPID_STROBE,
        )
        try {
            while (true) {
                // 1) colours and brightness, smoothly: white → yellow while fading 100 → 20 → 100 %.
                _runningTitle.value = "DEMO · COLORS"
                val sweepMs = 6_000L
                val start = clock()
                while (true) {
                    val k = ((clock() - start) / sweepMs.toFloat()).coerceAtMost(1f)
                    demoColor = 100f - 100f * k
                    demoBright = 100f
                    val level = (60.0 + 40.0 * cos(2 * PI * k)).toFloat() // 100 → 20 → 100 %
                    t.forEach { emit(it, it.color, level, allowMulti = false, invertible = false) }
                    if (k >= 1f) break
                    delay(40)
                }
                // 2) every effect for a few seconds, each with its own look.
                order.filter { duplicateOf(it, rows, cols) == null }.forEachIndexed { i, e ->
                    val (c, b) = looks[i % looks.size]
                    demoColor = c
                    demoBright = b
                    _runningTitle.value = "DEMO · ${e.title(flashCount.value)}"
                    show(t, false)
                    withTimeoutOrNull(if (e == Effect.PULSE || e == Effect.COLOR_SHIFT) 7_000L else 5_000L) {
                        run(e, t, rows, cols)
                    }
                }
            }
        } finally {
            demoColor = null
            demoBright = null
        }
    }

    // ------------------------------------------------------------------- music

    private suspend fun runMusic(t: List<EffectTarget>, rows: Int, cols: Int) {
        val feed = musicFeed ?: awaitCancellation()
        // Physical left / right, like custom effects.
        fun sideOf(x: EffectTarget): Int = when {
            cols > 1 -> if (x.col < (cols + 1) / 2) 0 else 1
            else -> if (x.row < (rows + 1) / 2) 0 else 1
        }
        val left = t.filter { sideOf(it) == 0 }
        val right = t.filter { sideOf(it) == 1 }.ifEmpty { left }
        val meterOrder = t.sortedWith(compareBy({ it.col }, { it.row }))

        val env = HashMap<Int, Float>()       // flash level 0…1 per lamp
        val tau = HashMap<Int, Float>()       // its decay time in ms
        val hitColor = HashMap<Int, Float>()  // colour of the current flash
        val sent = HashMap<Int, Pair<Float, Float>>()
        val flipM = HashMap<Int, Boolean>()
        var bounce = 0
        val first = feed()
        var lastBass = first.bassHits
        var lastHat = first.hatHits
        var mode = musicMode.value
        var prev = clock()

        fun colourFor(x: EffectTarget, fixed: Float? = null): Float = when {
            fixed != null -> fixed
            musicMulticolor.value -> {
                val f = !(flipM[x.index] ?: true); flipM[x.index] = f
                if (f) YELLOW else WHITE
            }
            musicAlternate.value -> if (round % 2 == 0) YELLOW else WHITE
            else -> x.color
        }
        fun hit(list: List<EffectTarget>, strength: Float, decayMs: Float, fixed: Float? = null) = list.forEach {
            env[it.index] = strength
            tau[it.index] = decayMs
            hitColor[it.index] = colourFor(it, fixed)
        }
        // Steady colour for the continuous modes: swaps on the kick with MULTICOLOR / ALTERNATE.
        val steady = HashMap<Int, Float>()
        fun put(x: EffectTarget, color: Float, level: Float) {
            val l = if (level < 3f) 0f else level.coerceAtMost(100f)
            val p = sent[x.index]
            if (p != null && abs(p.first - color) < 0.5f && abs(p.second - l) < 2f &&
                !(l == 0f && p.second != 0f)
            ) return
            sent[x.index] = color to l
            emit(x, color, l, allowMulti = false)
        }

        t.forEach { put(it, it.color, 0f) }
        while (true) {
            val f = feed()
            val now = clock()
            val dt = (now - prev).coerceIn(1, 200).toFloat()
            prev = now
            if (musicMode.value != mode) {
                mode = musicMode.value
                env.clear(); steady.clear()
                _runningTitle.value = musicTitle()
            }
            val bassHit = f.bassHits != lastBass
            val hatHit = f.hatHits != lastHat
            lastBass = f.bassHits
            lastHat = f.hatHits
            if (bassHit) nextRound()

            when (mode) {
                // Hit length slider: scales every bass flash (the defaults were 170 / 220 / 200 ms).
                MusicMode.BASS_FLASH -> if (bassHit) hit(t, 1f, musicHitMs.value * 0.95f)
                MusicMode.BOUNCE -> if (bassHit) {
                    hit(if (bounce % 2 == 0) left else right, 1f, musicHitMs.value * 1.2f)
                    bounce++
                }
                MusicMode.BASS_HATS -> {
                    if (bassHit) hit(t, 1f, musicHitMs.value * 1.1f, YELLOW)
                    else if (hatHit) t.filter { (env[it.index] ?: 0f) < 0.35f }.let { hit(it, 0.8f, 60f, WHITE) }
                }
                else -> if (bassHit && (musicMulticolor.value || musicAlternate.value)) t.forEach { steady[it.index] = colourFor(it) }
            }

            // Decay the flashes.
            env.keys.toList().forEach { k ->
                env[k] = env.getValue(k) * exp(-dt / (tau[k] ?: 150f))
            }

            when (mode) {
                MusicMode.BASS_FLASH, MusicMode.BOUNCE, MusicMode.BASS_HATS -> t.forEach {
                    put(it, hitColor[it.index] ?: it.color, (env[it.index] ?: 0f) * 100f)
                }
                MusicMode.BASS_PULSE -> {
                    val lvl = (f.bass.coerceIn(0f, 1f)).pow(1.4f) * 100f
                    t.forEach { put(it, steady[it.index] ?: it.color, lvl) }
                }
                MusicMode.SPLIT -> {
                    val bl = f.bass.coerceIn(0f, 1f).pow(1.3f) * 100f
                    val hl = f.hats.coerceIn(0f, 1f).pow(1.3f) * 100f
                    val sameLamp = left == right
                    t.forEach {
                        val isLeft = sideOf(it) == 0
                        val lvl = if (sameLamp) maxOf(bl, hl) else if (isLeft) bl else hl
                        val c = steady[it.index] ?: if (musicMulticolor.value) (if (isLeft) YELLOW else WHITE) else it.color
                        put(it, c, lvl)
                    }
                }
                MusicMode.METER -> {
                    val n = meterOrder.size
                    val v = f.level.coerceIn(0f, 1f) * n
                    meterOrder.forEachIndexed { i, x -> put(x, steady[x.index] ?: x.color, (v - i).coerceIn(0f, 1f) * 100f) }
                }
            }
            delay(25)
        }
    }

    // ------------------------------------------------------------------- custom effects

    private suspend fun runCustom(ce: CustomEffect, t: List<EffectTarget>, rows: Int, cols: Int) {
        // LEFT / RIGHT are physical sides here, independent of PER LIGHT / SYNCED.
        fun sideOf(x: EffectTarget): Int = when {
            cols > 1 -> if (x.col < (cols + 1) / 2) 0 else 1
            else -> if (x.row < (rows + 1) / 2) 0 else 1
        }
        fun sel(tg: Target): List<EffectTarget> = when (tg) {
            Target.All -> t
            Target.Left -> t.filter { sideOf(it) == 0 }
            Target.Right -> t.filter { sideOf(it) == 1 }
            is Target.Slot -> t.filter { it.index == tg.index }
        }
        val colour = HashMap<Int, Float>()
        val on = HashMap<Int, Boolean>()
        fun put(list: List<EffectTarget>, state: Boolean) = list.forEach {
            on[it.index] = state
            emit(it, colour[it.index] ?: it.color, if (state) 100f else 0f)
        }
        val half = { (periodMs() / 2).coerceAtLeast(30) }

        put(t, false)
        if (ce.steps.isEmpty()) awaitCancellation()
        while (true) {
            var spent = 0L
            for (s in ce.steps) {
                val g = sel(s.target)
                when (s.type) {
                    StepType.FLASH -> repeat(s.value.coerceIn(1, 50)) {
                        val h = half()
                        put(g, true); delay(h)
                        put(g, false); delay(h)
                        spent += 2 * h
                    }
                    StepType.ON -> put(g, true)
                    StepType.OFF -> put(g, false)
                    StepType.WAIT -> {
                        val ms = s.value.coerceIn(10, 60_000).toLong()
                        delay(ms)
                        spent += ms
                    }
                    StepType.COLOR -> g.forEach {
                        if (s.value < 0) colour.remove(it.index) else colour[it.index] = s.value.toFloat()
                        if (on[it.index] == true) emit(it, colour[it.index] ?: it.color, 100f)
                    }
                }
            }
            nextRound()
            if (spent < 50) delay(100) // a loop without flashes or waits must not spin
        }
    }
}
