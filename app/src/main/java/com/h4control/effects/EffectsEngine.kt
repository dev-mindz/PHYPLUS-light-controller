package com.h4control.effects

import com.h4control.audio.MusicFrame
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.yield
import kotlin.random.Random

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

    /** Seed for an effect's random numbers, asked for on every start; tests fix it to replay a run. */
    internal var randomSeed: () -> Int = { Random.nextInt() }

    /** Flashes per burst for #x STROBE and STACK. */
    val flashCount = MutableStateFlow(3)

    /** Effects: on ⇄ off swapped (lamps normally on, the effect "flashes" them off). */
    val invert = MutableStateFlow(false)

    /**
     * Background: between flashes a lamp glows in the opposite colour of its last flash instead of
     * going dark, at [backgroundLevel] % of its own brightness (see [emit]).
     */
    val background = MutableStateFlow(false)
    val backgroundLevel = MutableStateFlow(DEFAULT_BACKGROUND)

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
     * Music mode has its own Multicolor / Alternate / Invert / Background, independent of the effects tab
     * (like the pads): switching Invert for effects must not change music mode and back.
     */
    val musicMulticolor = MutableStateFlow(false)
    val musicAlternate = MutableStateFlow(false)
    val musicInvert = MutableStateFlow(false)
    val musicBackground = MutableStateFlow(false)
    val musicBackgroundLevel = MutableStateFlow(DEFAULT_BACKGROUND)

    /** The Effects tab's colour toggle bar (with locks), see [ColorToggleBar]. */
    val effectToggles = ColorToggleBar(multicolor, alternate, invert, background)

    /** The Music tab's own colour toggle bar. */
    val musicToggles = ColorToggleBar(musicMulticolor, musicAlternate, musicInvert, musicBackground)

    private val inMusic get() = _running.value == Effect.MUSIC

    /** The colour toggles that apply to what runs now: pads, music or the effects. */
    private fun multiOn() = when {
        _padMode.value -> padsMulticolor.value
        inMusic -> musicMulticolor.value
        else -> multicolor.value
    }
    private fun alternateOn() = !_padMode.value && if (inMusic) musicAlternate.value else alternate.value
    private fun invertOn() = if (inMusic) musicInvert.value else invert.value

    /** Brightness of the background glow of lamp [i] in what runs now, 0 = none (never for Pads, Morse and HW flash). */
    private fun glowOf(i: Int): Float {
        val running = _running.value
        val percent = when {
            _padMode.value || running == Effect.MORSE || running?.spec?.firmware == true -> 0
            inMusic -> if (musicBackground.value) musicBackgroundLevel.value else 0
            else -> if (background.value) backgroundLevel.value else 0
        }
        return if (percent <= 0) 0f else (percent * brightnessOf(i) / 100f).coerceAtLeast(1f)
    }

    /** Music mode: which reaction, and where the sound comes from (set by the controller). */
    val musicMode = MutableStateFlow(MusicMode.BASS_FLASH)

    /** How long a bass hit keeps the lights on (decay time of the flash, ms). */
    val musicHitMs = MutableStateFlow(DEFAULT_HIT_MS)
    @Volatile internal var musicFeed: (() -> MusicFrame)? = null
        private set

    fun startMusic(feed: () -> MusicFrame, targets: List<EffectTarget>, rows: Int, cols: Int, handOver: Boolean = false) {
        musicFeed = feed
        start(Effect.MUSIC, targets, rows, cols, handOver = handOver)
    }

    private val _musicPlaying = MutableStateFlow<MusicMode?>(null)
    /** The music effect AUTO MIX is playing now, null while AUTO MIX does not run. */
    val musicPlaying: StateFlow<MusicMode?> = _musicPlaying

    internal fun musicTitle() = "MUSIC · ${musicMode.value.title}"

    /** Music mode plays [mode], picked by AUTO MIX when [auto]: the name on every screen follows. */
    internal fun showMusicMode(mode: MusicMode, auto: Boolean) {
        _musicPlaying.value = mode.takeIf { auto }
        _runningTitle.value = if (auto) "${MusicMode.AUTO_MIX.title} · ${mode.title}" else musicTitle()
    }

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

    private val _morseSos = MutableStateFlow(false)
    /** True when the Morse text is the SOS button's, false when it is the user's own text (which may say SOS too). */
    val morseSos: StateFlow<Boolean> = _morseSos

    /** @param typed the user's own text, so not the SOS button, whatever it says. */
    fun startMorse(
        text: String, targets: List<EffectTarget>, rows: Int, cols: Int, handOver: Boolean = false, typed: Boolean = false,
    ) {
        _morseText.value = Morse.sanitize(text)
        _morseSos.value = !typed && _morseText.value == "SOS"
        start(Effect.MORSE, targets, rows, cols, handOver = handOver)
    }

    private fun morseTitle(): String {
        val text = _morseText.value
        return MORSE_TITLE + if (text.length <= 16) text else text.take(15).trimEnd() + "…"
    }

    internal suspend fun runMorse(t: List<EffectTarget>) {
        val segments = Morse.timeline(_morseText.value)
        // All lamps send the same text together, in their own colour. The Effects tab's toggles do
        // not touch Morse: inverted, it would light the pauses instead of the signs.
        fun all(on: Boolean) =
            t.forEach { emit(it, it.color, if (on) 100f else 0f, allowMulti = false, invertible = false) }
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

    internal val _runningTitle = MutableStateFlow<String?>(null)
    /** Name of what is running, e.g. "5x STROBE" or a custom effect's name. */
    val runningTitle: StateFlow<String?> = _runningTitle

    private val _runningCustomId = MutableStateFlow<String?>(null)
    /** Id of the custom effect that is running (names need not be unique), null = none. */
    val runningCustomId: StateFlow<String?> = _runningCustomId

    private val _preview = MutableStateFlow<Map<Int, PreviewFrame>>(emptyMap())
    val preview: StateFlow<Map<Int, PreviewFrame>> = _preview

    /** While HW FLASH runs: the solid light under the blink that only the preview shows. */
    @Volatile private var firmwareLight: Map<Int, PreviewFrame> = emptyMap()

    private var job: Job? = null
    private val lock = Mutex()
    private var padTargets: List<EffectTarget> = emptyList()

    // Multicolor bookkeeping, per light.
    private val lastLevel = HashMap<Int, Float>()
    private val flip = HashMap<Int, Boolean>()

    // Background bookkeeping, per light: the colour of its last flash, whether the effect ever
    // switches it off (an effect that never goes dark has no background), and its last frame.
    private val flashColor = HashMap<Int, Float>()
    private val wentDark = HashSet<Int>()
    private val lastCall = HashMap<Int, Emitted>()
    private class Emitted(
        val t: EffectTarget, val color: Float, val level: Float, val allowMulti: Boolean, val invertible: Boolean,
    )

    // DEMO mode overrides the lamps' own colour / brightness while it runs.
    @Volatile internal var demoColor: Float? = null
    @Volatile internal var demoBright: Float? = null
    private fun colorOf(i: Int) = demoColor ?: out.colorOf(i)
    private fun brightnessOf(i: Int) = demoBright ?: out.brightnessOf(i)

    internal val EffectTarget.color: Float get() = colorOf(index)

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

    fun startCustom(custom: CustomEffect, targets: List<EffectTarget>, rows: Int, cols: Int, handOver: Boolean = false) =
        start(Effect.CUSTOM, targets, rows, cols, custom, handOver)

    /** What this engine was last told to run (set at once, before the start coroutine runs). */
    data class Plan(val effect: Effect, val targets: List<EffectTarget>, val rows: Int, val cols: Int, val custom: CustomEffect?)

    @Volatile var plan: Plan? = null
        private set

    private val _startsWaiting = MutableStateFlow(0)
    /** Starts that were called but do not run yet: they wait for an earlier stop or start. */
    val startsWaiting: StateFlow<Int> = _startsWaiting

    /** Copy every effect setting from [o] (a lamp that leaves the selection keeps its effect as it was). */
    fun copySettingsFrom(o: EffectsEngine) {
        speed.value = o.speed.value
        mode.value = o.mode.value
        multicolor.value = o.multicolor.value
        alternate.value = o.alternate.value
        flashCount.value = o.flashCount.value
        invert.value = o.invert.value
        background.value = o.background.value
        backgroundLevel.value = o.backgroundLevel.value
        musicMulticolor.value = o.musicMulticolor.value
        musicAlternate.value = o.musicAlternate.value
        musicInvert.value = o.musicInvert.value
        musicBackground.value = o.musicBackground.value
        musicBackgroundLevel.value = o.musicBackgroundLevel.value
        musicMode.value = o.musicMode.value
        musicHitMs.value = o.musicHitMs.value
        musicFeed = o.musicFeed
        morseWpm.value = o.morseWpm.value
        morseRepeat.value = o.morseRepeat.value
        _morseText.value = o._morseText.value
        _morseSos.value = o._morseSos.value
    }

    /** Run the same effect again on other lamps (see [start] for [handOver]). */
    fun retarget(targets: List<EffectTarget>, handOver: Boolean) {
        val p = plan ?: return
        start(p.effect, targets, p.rows, p.cols, p.custom, handOver)
    }

    /**
     * @param handOver lamps that this engine drove but [targets] leaves out are left exactly as
     *   they are (another engine takes them over); otherwise they go back to their own light.
     *
     * Starts run in the order they were called, so the last one always wins: each call takes its
     * place in the (fair) lock queue before it returns.
     */
    @Synchronized
    fun start(
        effect: Effect,
        targets: List<EffectTarget>,
        rows: Int,
        cols: Int,
        custom: CustomEffect? = null,
        handOver: Boolean = false,
    ) {
        val mine = if (targets.isEmpty()) null else Plan(effect, targets, rows, cols, custom)
        plan = mine
        _startsWaiting.update { it + 1 }
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            lock.withLock {
                yield() // in the queue: the work itself runs on the scope's dispatcher
                // Start from whatever the lamps show now (solid light or the previous effect).
                val shown = _preview.value + firmwareLight
                baseline = targets.associate { t ->
                    t.index to (shown[t.index] ?: PreviewFrame(out.colorOf(t.index), out.brightnessOf(t.index)))
                }
                // Lamps the previous effect drove but this one does not: back to their own light.
                val dropped = activeTargets.filter { old -> targets.none { it.index == old.index } }
                // Switching effects: the fade-in below covers the change.
                stopLocked(fade = false, keepPlan = true, untouched = if (handOver) dropped.map { it.index }.toSet() else emptySet())
                if (!handOver) dropped.forEach { out.frame(it.index, out.colorOf(it.index), out.restBrightnessOf(it.index)) }
                if (targets.isEmpty()) return@withLock
                // A stop that was still waiting for the lock at our call has cleared the plan since.
                if (plan == null) plan = mine
                activeTargets = targets
                blendMs = effect.spec.blendInMs // smooth effects glide in; strobes start hard
                blendStart = clock()
                _runningCustomId.value = custom?.id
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
        }.invokeOnCompletion { _startsWaiting.update { it - 1 } } // only now: [running] already shows this effect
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
        if (was?.spec?.firmware == true) {
            out.hwFlash(activeTargets.map { it.index } - untouched, false)
            delay(150)
        }
        // The screen shows "stopped" at once; only the lamps take the soft fade below (buttons and
        // preset tiles must not wait ~0.7 s for it).
        _running.value = null
        _runningTitle.value = null
        _musicPlaying.value = null
        _runningCustomId.value = null
        _morseCursor.value = -1
        // Morse is on / off signalling: a fade back up would look like one extra flash, so it
        // goes straight back to the normal light (or stays dark when power is off).
        // A start that waits takes over in the middle of the fade: it finds the lamps as they are now,
        // glides on from there and gives the lamps it does not use their own light.
        if (fade && !fadeOut(steps = if (was == Effect.MORSE) 1 else 14)) return
        demoColor = null
        demoBright = null
        _padMode.value = false
        activeTargets = emptyList()
        blendMs = 0
        resetFrames()
    }

    /**
     * ~0.7 s ease ([steps] x 50 ms; 1 = a hard switch) from the last shown frame to each lamp's solid colour / brightness.
     * @return false when it ended early because a new effect waits to start.
     */
    private suspend fun fadeOut(steps: Int = 14): Boolean {
        val from = _preview.value
        if (from.isEmpty() || activeTargets.isEmpty()) return true
        for (i in 1..steps) {
            if (_startsWaiting.value > 0) return false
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
        return true
    }

    @Synchronized
    private fun resetFrames() {
        _preview.value = emptyMap()
        round = 0
        lastLevel.clear()
        flip.clear()
        flashColor.clear()
        wentDark.clear()
        lastCall.clear()
    }

    /** Another effect goes on in the same run (DEMO, Auto mix): that one may never go dark. */
    @Synchronized
    internal fun forgetDark() = wentDark.clear()

    /** The Background toggle or its level changed: lamps that are dark now show it at once. */
    @Synchronized
    fun refreshBackground() {
        if (_running.value == null) return
        lastCall.values.filter { it.t.index in wentDark }.forEach { emit(it.t, it.color, it.level, it.allowMulti, it.invertible) }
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
     *
     * With Background on, a lamp that the effect switches off glows instead. The light never drops
     * below that glow and its colour runs over from one into the other, so fades have no jump.
     */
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
            // A fresh "off → on" edge picks the other colour: white, yellow, white, …
            if ((lastLevel[t.index] ?: 0f) <= 0f) flip[t.index] = !(flip[t.index] ?: true)
            c = if (flip[t.index] == true) YELLOW else WHITE
        } else if (allowMulti && alternateOn()) {
            c = if (round % 2 == 0) YELLOW else WHITE
        }
        lastLevel[t.index] = brightness
        lastCall[t.index] = Emitted(t, color, levelIn, allowMulti, invertible)
        var outB = brightness
        val glow = glowOf(t.index)
        if (level < DARK_LEVEL) wentDark += t.index
        if (brightness > 0f && brightness >= glow) {
            flashColor[t.index] = c
        } else if (glow > 0f && t.index in wentDark) {
            val back = WHITE - (flashColor[t.index] ?: c) // 0 … 100: the opposite end of the scale
            c = back + (c - back) * (brightness / glow)
            outB = glow
        }
        if (blendMs > 0) {
            val k = ((clock() - blendStart) / blendMs.toFloat()).coerceIn(0f, 1f)
            if (k < 1f) {
                val e = smoothstep(k)
                baseline[t.index]?.let { b0 ->
                    c = b0.color + (c - b0.color) * e
                    outB = b0.brightness + (outB - b0.brightness) * e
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

    /** Plays [effect] (see its [EffectSpec.play]) on [t] until cancelled. */
    internal suspend fun run(effect: Effect, t: List<EffectTarget>, rows: Int, cols: Int) =
        with(effect.spec) { play(EffectRun(this@EffectsEngine, t, rows, cols)) }

    /** HW FLASH: the firmware flashes the lamp's current light, so first make sure that is the solid light. */
    internal suspend fun holdFirmwareFlash(t: List<EffectTarget>): Nothing {
        t.forEach { emit(it, it.color, 100f, allowMulti = false, invertible = false) }
        out.hwFlash(t.map { it.index }, true)
        // The lamps blink by themselves; the app cannot see that, so the preview plays its own blink.
        val solid = t.associate { it.index to PreviewFrame(it.color, out.brightnessOf(it.index)) }
        val dark = solid.mapValues { (_, f) -> f.copy(brightness = 0f) }
        firmwareLight = solid
        try {
            while (true) {
                _preview.value = _preview.value + solid
                delay(FIRMWARE_BLINK_MS)
                _preview.value = _preview.value + dark
                delay(FIRMWARE_BLINK_MS)
            }
        } finally {
            // The fade that follows starts from the light the lamps really have, not from a dark blink.
            _preview.value = _preview.value + solid
            firmwareLight = emptyMap()
        }
    }

    // ------------------------------------------------------------------- lamp order

    /** Every lamp once, in sweep order (see [sweepOrder]). */
    fun sweepPath(t: List<EffectTarget>, rows: Int, cols: Int): List<EffectTarget> = sweepOrder(t, rows, cols)

    /** Phase offset per lamp for wave effects (see [waveOffsetsOf]). */
    fun waveOffsets(t: List<EffectTarget>, rows: Int, cols: Int, sync: Boolean): Map<Int, Double> =
        waveOffsetsOf(t, rows, cols, sync)

    /** The earlier effect [e] looks exactly like on this grid and mode, or null (see [duplicateEffectOf]). */
    fun duplicateOf(e: Effect, rows: Int, cols: Int, m: EffectMode = mode.value): Effect? = duplicateEffectOf(e, rows, cols, m)
}
