package com.h4control

import com.h4control.data.ThemeMode
import android.content.Context
import com.h4control.audio.MusicFrame
import com.h4control.audio.MusicInput
import com.h4control.ble.BleLog
import com.h4control.ble.BulbDiagnoser
import com.h4control.ble.ColorCmd
import com.h4control.ble.LightBus
import com.h4control.data.AppConfig
import com.h4control.data.SettingsRepository
import com.h4control.data.SlotState
import com.h4control.effects.CustomEffect
import com.h4control.effects.Effect
import com.h4control.effects.BACKGROUND_RANGE
import com.h4control.effects.EffectOutput
import com.h4control.effects.EffectTarget
import com.h4control.effects.LampEffects
import com.h4control.effects.Morse
import com.h4control.effects.MusicMode
import com.h4control.effects.PreviewFrame
import com.h4control.effects.SolidFade
import com.h4control.service.LightService
import com.h4control.util.enumOrNull
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** App-wide owner of lamp state. Lives as long as the process (kept alive by LightService during effects). */
class LightController(context: Context) {
    private val app = context.applicationContext
    val appContext: Context get() = app
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    internal val repo = SettingsRepository(app)

    val config: StateFlow<AppConfig> = repo.config.stateIn(scope, SharingStarted.Eagerly, AppConfig())

    /** Unsaved values while the user drags the brightness slider. */
    private val _live = MutableStateFlow<Map<Int, SlotState>>(emptyMap())
    val live: StateFlow<Map<Int, SlotState>> = _live

    val bus = LightBus(
        app, scope,
        onMax = { mac, max -> scope.launch { repo.setMax(mac, max) } },
        onReady = { mac -> onLampReady(mac) },
        onName = { mac, name ->
            if (config.value.deviceNames[mac] != name) scope.launch { repo.setDeviceName(mac, name) }
        },
    )

    /**
     * Lamps switched off with "Lights off" on the Morse tab, so the flashes can be counted. They
     * stay dark after Stop Morse and only come back with the red Stop effects button (or the
     * same button again). Declared early: the effect output and sendStates read it.
     */
    private val dark = MutableStateFlow<Set<Int>>(emptySet())
    val darkLamps: StateFlow<Set<Int>> = dark

    /** Last (colour, brightness) sent to each lamp: where a main-screen fade starts from. */
    private val lastSent = ConcurrentHashMap<Int, Pair<Float, Float>>()
    private val fades = ConcurrentHashMap<Int, Job>()

    /** Lamps gliding to a new main-screen colour / brightness right now: the previews draw these frames. */
    private val _fading = MutableStateFlow<Map<Int, PreviewFrame>>(emptyMap())
    val fading: StateFlow<Map<Int, PreviewFrame>> = _fading

    /** Send one frame to lamp [index] (no fade bookkeeping). */
    private fun sendRaw(index: Int, color: Float, brightness: Float) {
        // Recorded for unassigned lamps too, so their tile and preview glide as well.
        lastSent[index] = color to brightness
        val cfg = config.value
        val mac = cfg.slots.getOrNull(index)?.mac ?: return
        bus.sendColor(mac, ColorCmd(color, brightness, cfg.offByte))
    }

    /** Anything else that sends to lamp [index] wins over a running main-screen fade. */
    private fun cancelFade(index: Int) {
        fades.remove(index)?.cancel()
    }

    private val output = object : EffectOutput {
        override fun frame(index: Int, color: Float, brightness: Float) {
            cancelFade(index)
            sendRaw(index, color, brightness)
        }

        override suspend fun hwFlash(indices: List<Int>, on: Boolean) {
            val slots = config.value.slots
            bus.hwFlashSynced(indices.mapNotNull { slots.getOrNull(it)?.mac }.toSet(), on)
        }

        // Effects read the lamp's colour live, so changing colour on the main screen
        // re-colours a running effect on its next frame.
        override fun colorOf(index: Int): Float = stateOf(index).color
        override fun brightnessOf(index: Int): Float = stateOf(index).brightness
        // Lamps switched off on the Morse tab (Lights off) rest at 0: Stop Morse leaves them dark.
        override fun restBrightnessOf(index: Int): Float =
            if (config.value.isOn(index) && index !in dark.value) stateOf(index).brightness else 0f
    }

    /** Per-lamp effects: the selection's effect ([engine]) plus effects deselected lamps kept. */
    val fx = LampEffects(scope, output) { BleLog.info(it) }

    /** The effect of the selected lamps: the Effects sheet and its settings control this one. */
    val engine = fx.lead

    /** Live preview of every lamp. */
    val preview: StateFlow<Map<Int, PreviewFrame>> = fx.preview

    /** The effect (and its title) the app names as running, on the selection or on other lamps. */
    val shown = fx.shown

    /** What the notification names as running: the shown effect, else the pads. */
    fun notificationTitle(): String? =
        shown.value?.let { it.title ?: it.effect.title } ?: if (engine.padMode.value) "PADS" else null

    /** Every effect that runs on some lamp. */
    val runningAll: StateFlow<Set<Effect>> = fx.runningAll

    /** True while some effect or the pads drive lamp [index]. */
    fun ownsLamp(index: Int): Boolean = fx.owns(index) || index in dark.value

    private val liveSignal = Channel<Unit>(Channel.CONFLATED)

    // ------------------------------------------------------------ music mode

    val music = MusicInput()
    internal val prefs = EffectPrefs(app)

    // ------------------------------------------------------------ morse

    /** Text in the MORSE tab (kept between app starts). */
    val morseText = MutableStateFlow(prefs.morseText)

    fun setMorseText(text: String) {
        morseText.value = text.take(Morse.MAX_LENGTH * 2)
        prefs.morseText = morseText.value
    }

    fun setMorseWpm(wpm: Int) {
        engine.morseWpm.value = wpm.coerceIn(Morse.MIN_WPM, Morse.MAX_WPM)
        prefs.morseWpm = engine.morseWpm.value
    }

    fun setMorseRepeat(on: Boolean) {
        engine.morseRepeat.value = on
        prefs.morseRepeat = on
    }

    /**
     * Flash [text] in Morse code on [lamps] (null = the selection). [typed]: sent with Flash text
     * (see [EffectsEngine.morseSos]).
     * @return false when nothing in it can be sent.
     */
    fun startMorse(text: String = morseText.value, lamps: Set<Int>? = null, typed: Boolean = false): Boolean {
        val clean = Morse.sanitize(text)
        if (clean.isEmpty()) return false
        val cfg = config.value
        val t = startTargets(lamps)
        engine.startMorse(clean, t, cfg.rows, cfg.cols, handOver = prepareLead(t), typed = typed)
        return true
    }

    /** Source chosen in the MUSIC tab. */
    val musicSource = MutableStateFlow(
        enumOrNull<MusicInput.Source>(prefs.musicSource) ?: MusicInput.Source.PHONE,
    )

    /** Lights lag the sound by this much (Bluetooth speakers / car radios play ~150–300 ms late). */
    val musicDelayMs = MutableStateFlow(prefs.musicDelayMs)
    val musicSensitivity = MutableStateFlow(prefs.musicSensitivity)

    fun setMusicSource(s: MusicInput.Source) {
        musicSource.value = s
        prefs.musicSource = s.name
    }

    fun setMusicMode(m: MusicMode) {
        engine.musicMode.value = m
        prefs.musicMode = m.name
    }

    fun setMusicDelay(ms: Int) {
        musicDelayMs.value = ms.coerceIn(0, 500)
        prefs.musicDelayMs = musicDelayMs.value
    }

    fun setMusicHitMs(ms: Float) {
        engine.musicHitMs.value = ms.coerceIn(60f, 800f)
        prefs.musicHitMs = engine.musicHitMs.value
    }

    fun setMusicSensitivity(v: Float) {
        musicSensitivity.value = v.coerceIn(0f, 1f)
        music.analyzer.sensitivity = musicSensitivity.value
        prefs.musicSensitivity = musicSensitivity.value
    }

    /** The sound as the effects see it, [musicDelayMs] late. */
    internal val musicFeed: () -> MusicFrame = { music.frameAt(musicDelayMs.value) }

    /** Capture is running: hand the beat to the engine. [lamps]: null = the selection. */
    internal fun startMusicEffect(lamps: Set<Int>? = null) {
        val cfg = config.value
        val t = startTargets(lamps)
        engine.startMusic(musicFeed, t, cfg.rows, cfg.cols, handOver = prepareLead(t))
    }

    /** Mic: needs RECORD_AUDIO (asked by the activity). @return false = music mode is off, see [MusicInput.status]. */
    fun startMusicMic(lamps: Set<Int>? = null): Boolean = startMusic(music.startMic(), lamps)

    /** Phone output (system Visualizer): needs RECORD_AUDIO too. */
    fun startMusicPhone(lamps: Set<Int>? = null): Boolean = startMusic(music.startPhone(), lamps)

    private fun startMusic(listening: Boolean, lamps: Set<Int>?): Boolean {
        if (listening) startMusicEffect(lamps)
        // Switching source failed: the old one is closed, so music mode must not seem to go on.
        else if (musicOn || engine.startsWaiting.value > 0) stopEffect()
        return listening
    }

    /** Some lamp runs music mode, or was told to. */
    internal val musicOn: Boolean get() = fx.engines().any { it.plan?.effect == Effect.MUSIC }

    init {
        engine.musicMode.value = MusicMode.ofName(prefs.musicMode) ?: MusicMode.BASS_FLASH
        music.analyzer.sensitivity = musicSensitivity.value
        engine.musicHitMs.value = prefs.musicHitMs
        // Capture runs only while music mode owns the lamps: any other effect, pads or stop ends it.
        // An effect that still waits to start may be music mode, switched off and on again quickly.
        scope.launch {
            combine(runningAll, engine.startsWaiting, music.capture) { r, waiting, capture ->
                capture.takeIf { Effect.MUSIC !in r && waiting == 0 }
            }.collectLatest { unused ->
                if (unused != null) {
                    delay(300) // the capture starts just before music mode does
                    music.stop(unused)
                }
            }
        }
        scope.launch { config.map { it.debug }.distinctUntilChanged().collect { BleLog.verbose = it } }
        engine.morseWpm.value = prefs.morseWpm.coerceIn(Morse.MIN_WPM, Morse.MAX_WPM)
        engine.morseRepeat.value = prefs.morseRepeat
        // Effect speed survives an app restart: start where it was left.
        engine.speed.value = prefs.speed.coerceIn(0f, 1f)
        scope.launch {
            engine.speed.collectLatest { s ->
                delay(400) // the slider sends many values while dragging: store the last one
                prefs.speed = s
            }
        }
        engine.backgroundLevel.value = prefs.backgroundLevel.coerceIn(BACKGROUND_RANGE)
        engine.musicBackgroundLevel.value = prefs.musicBackgroundLevel.coerceIn(BACKGROUND_RANGE)
        scope.launch {
            combine(engine.backgroundLevel, engine.musicBackgroundLevel) { fx, music -> fx to music }.collectLatest { (fx, music) ->
                delay(400)
                prefs.backgroundLevel = fx
                prefs.musicBackgroundLevel = music
            }
        }
        BleLog.info("app start v${BuildConfig.VERSION_NAME}")
        scope.launch { config.map { it.kingtoPins }.distinctUntilChanged().collect { bus.kingtoPins = it } }
        // Keep connections in step with the saved MAC → slot mapping.
        scope.launch {
            config.map { it.loaded to it.assignedMacs }.distinctUntilChanged().collect { (loaded, macs) ->
                if (loaded) bus.sync(macs, config.value.maxMacs)
            }
        }
        // Keep the foreground service running exactly while an effect or the pads run, and its
        // notification naming what runs now (start() again re-posts it with the new name).
        scope.launch {
            combine(runningAll, engine.padMode, shown) { all, pads, _ -> (all.isNotEmpty() || pads) to notificationTitle() }
                .distinctUntilChanged().collectLatest { (running, _) ->
                if (running) {
                    LightService.start(app)
                } else {
                    // Give a just-started service time to reach startForeground() before stopping it.
                    delay(1_500)
                    LightService.stop(app)
                }
            }
        }
        // Slider stream: at most one write per 50 ms.
        scope.launch {
            for (u in liveSignal) {
                sendStates(_live.value.filterKeys { !ownsLamp(it) })
                delay(50)
            }
        }
    }

    fun stateOf(index: Int): SlotState =
        _live.value[index] ?: config.value.slots.getOrNull(index)?.state ?: SlotState()

    /**
     * @param off lamps that are switched off (pass the new set right after changing it: [config]
     *   follows DataStore a moment later).
     */
    private fun sendStates(states: Map<Int, SlotState>, off: Set<Int> = config.value.offLamps) {
        states.forEach { (i, s) ->
            // Lamps switched off on the Morse tab stay dark until Stop effects.
            val b = if (i !in off && i !in dark.value) s.brightness else 0f
            cancelFade(i)
            sendRaw(i, s.color, b)
        }
    }

    /** Like [sendStates], but each lamp glides there in 0.2 s (colour / brightness set on the main screen). */
    private fun fadeStates(states: Map<Int, SlotState>, before: Map<Int, SlotState> = emptyMap()) {
        val off = config.value.offLamps
        fun shown(i: Int, s: SlotState) = s.color to if (i !in off && i !in dark.value) s.brightness else 0f
        states.forEach { (i, s) ->
            val to = shown(i, s)
            // Nothing sent yet (e.g. right after start): glide from what the screen showed.
            val from = lastSent[i] ?: before[i]?.let { shown(i, it) }
            cancelFade(i)
            if (from == null || from == to) {
                sendRaw(i, to.first, to.second)
                return@forEach
            }
            // Lazy: the job is in [fades] before its first frame, so a replaced glide never wipes it.
            val job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    for (f in SolidFade.frames(from, to)) {
                        sendRaw(i, f.first, f.second)
                        _fading.update { it + (i to PreviewFrame(f.first, f.second)) }
                        delay(SolidFade.STEP_MS)
                    }
                } finally {
                    val me = coroutineContext[Job]
                    if (fades[i].let { it == null || it === me }) {
                        me?.let { fades.remove(i, it) }
                        _fading.update { it - i }
                    }
                }
            }
            fades[i] = job
            job.start()
        }
    }

    private fun onLampReady(mac: String) {
        val cfg = config.value
        val idx = cfg.slots.filter { it.mac == mac }.map { it.index }.filterNot { ownsLamp(it) }
        sendStates(idx.associateWith { stateOf(it) })
    }

    /** Re-send the solid (non-effect) state to every lamp. */
    fun restoreSolid(off: Set<Int> = config.value.offLamps) =
        sendStates(config.value.slots.associate { it.index to stateOf(it.index) }, off)

    // ------------------------------------------------------------ user actions

    /**
     * @param final false while dragging (throttled, not persisted), true on release/tap.
     * @param base lamp whose other values (brightness) every lamp takes over; null = each keeps its own.
     */
    fun setColor(indices: Collection<Int>, color: Float, final: Boolean = true, base: Int? = null) =
        setStates(indices, final, base) { it.copy(color = color.coerceIn(0f, 100f)) }

    /**
     * @param final false while dragging (throttled, not persisted), true on release/tap.
     * @param base lamp whose other values (colour) every lamp takes over; null = each keeps its own.
     */
    fun setBrightness(indices: Collection<Int>, brightness: Float, final: Boolean, base: Int? = null) =
        setStates(indices, final, base) { it.copy(brightness = brightness.coerceIn(1f, 100f)) }

    /** [change] applied to each lamp's state (or to lamp [base]'s); saved when [final], else live only. */
    private inline fun setStates(indices: Collection<Int>, final: Boolean, base: Int?, change: (SlotState) -> SlotState) {
        val states = indices.associateWith { change(base?.let(::stateOf) ?: stateOf(it)) }
        if (final) {
            commit(states)
        } else {
            _live.update { it + states }
            liveSignal.trySend(Unit)
        }
    }

    internal fun commit(states: Map<Int, SlotState>) {
        val before = states.keys.associateWith { stateOf(it) }
        _live.update { it + states }
        // Lamps that a running effect does not drive glide to the new light (0.2 s).
        fadeStates(states.filterKeys { !ownsLamp(it) }, before)
        scope.launch {
            repo.saveStates(states)
            // Wait until the stored config reflects the save, then drop only untouched live values.
            withTimeoutOrNull(1_000) {
                config.first { cfg -> states.all { (i, s) -> i >= cfg.slots.size || cfg.slots[i].state == s } }
            }
            _live.update { cur -> cur.filterNot { (i, s) -> states[i] == s } }
        }
    }

    /**
     * Power button: switch lamps [indices] (null = every lamp) on or off. Lamps switched off leave
     * their effect; the other lamps keep doing what they do.
     */
    fun setPower(on: Boolean, indices: Collection<Int>? = null) {
        scope.launch {
            val cfg = config.value
            val all = cfg.slots.map { it.index }.toSet()
            val idx = indices?.toSet()?.intersect(all) ?: all
            if (idx.isEmpty()) return@launch
            if (!on) {
                if (idx == all) {
                    stopDetached(fade = false)
                    engine.stop(fade = false)
                } else {
                    fx.release(idx)
                }
            }
            val off = if (on) cfg.offLamps - idx else cfg.offLamps + idx
            BleLog.info("power ${if (on) "on" else "off"}: lamps ${idx.sorted().map { it + 1 }}")
            repo.setOffLamps(off)
            // Lamps an effect still drives keep it; the rest show their light (or go dark).
            sendStates(idx.filterNot { fx.owns(it) }.associateWith { stateOf(it) }, off)
        }
    }


    private fun allTargets(): List<EffectTarget> =
        config.value.slots.map { EffectTarget(it.index, it.row, it.col) }

    /**
     * Lamps selected on the main screen (null = all). Effects, music and Morse start on these only;
     * the other lamps keep doing what they did (their own effect, or their solid light).
     */
    val selection = MutableStateFlow<Set<Int>?>(null)

    /** Targets for an effect: the selected lamps, or every lamp when the selection is empty. */
    private fun effectTargets(): List<EffectTarget> {
        val sel = selection.value
        val all = allTargets()
        return if (sel == null) all else all.filter { it.index in sel }.ifEmpty { all }
    }

    /**
     * Targets for an effect that starts now, on [lamps] (null = the selection). Starting an effect
     * switches its lamps on, so the power button shows "On" and one press makes everything dark.
     */
    private fun startTargets(lamps: Set<Int>?): List<EffectTarget> {
        val t = if (lamps == null) effectTargets() else allTargets().filter { it.index in lamps }
        val idx = t.map { it.index }.toSet()
        if (config.value.offLamps.any { it in idx }) scope.launch { repo.switchOn(idx) }
        return t
    }

    /**
     * Selection changed on the main screen. A lamp that is deselected keeps the selection's
     * effect as it is (own engine). A lamp that is selected keeps doing what it does too: nothing
     * is sent until the next action in the app (an effect, a colour, …) or the Sync chip.
     */
    fun selectionChanged(sel: Set<Int>?) {
        if (selection.value == sel) return
        selection.value = sel
        // Nothing selected (a step on the way to another choice): the effect keeps its lamps.
        if (sel?.isEmpty() == true) return
        fx.deselect(effectTargets().map { it.index }.toSet())
    }

    /** Which effect drives lamp [index]: 0 = none (solid light), otherwise one id per running effect. */
    fun effectGroupOf(index: Int): Int = fx.groupOf(index)

    /**
     * Sync chip: lamps [others] take over the light (colour, brightness) and the effect of lamp
     * [ref]. The synced group becomes the selection's effect, so the Effects sheet controls it.
     */
    fun syncTo(ref: Int, others: Set<Int>) {
        if (others.isEmpty() || engine.padMode.value) return
        // Colour and brightness in one go (two separate writes could undo each other).
        val st = stateOf(ref)
        commit(others.associateWith { st })
        val p = fx.syncTo(ref, allTargets().filter { it.index in others })
        if (p == null) {
            // The first lamp shows solid light: the others left their effects and show it too.
            scope.launch {
                delay(200) // the stopped effects have let go of the lamps by now
                sendStates(others.filterNot { ownsLamp(it) }.associateWith { stateOf(it) })
            }
        } else if (p.effect == Effect.CUSTOM) {
            lastCustom = p.custom
        }
    }

    private fun prepareLead(targets: List<EffectTarget>): Boolean = fx.prepareLead(targets)

    private suspend fun stopDetached(fade: Boolean) = fx.stopDetached(fade)

    /**
     * Pad presses in order. The first press takes the lamps over (what ran before stops); opening
     * the Pads tab or its toggles (Strobe, Multicolor, Invert) only set things up.
     */
    private val padPresses = Channel<Pair<Int, Boolean>>(Channel.UNLIMITED)

    init {
        scope.launch {
            for ((index, on) in padPresses) {
                if (on && !engine.padMode.value) {
                    BleLog.info("pads take over")
                    music.stop()
                    stopDetached(fade = false)
                    engine.startPads(allTargets())
                }
                engine.pad(index, on)
            }
        }
    }

    fun pad(index: Int, on: Boolean) {
        padPresses.trySend(index to on)
    }

    /** Stop button on the Pads tab: back to the normal light; the next pad press takes over again. */
    fun resetPads() {
        music.stop()
        scope.launch {
            stopDetached(fade = false)
            engine.stop()
            restoreSolid() // back to the main screen's state (lamps stay off when power is off)
        }
    }

    fun exitPads() {
        scope.launch {
            if (engine.padMode.value) {
                engine.stopPads()
                restoreSolid()
            }
        }
    }

    /** @param lamps null = the selection. */
    fun startEffect(effect: Effect, lamps: Set<Int>? = null) {
        val cfg = config.value
        val t = startTargets(lamps)
        engine.start(effect, t, cfg.rows, cfg.cols, handOver = prepareLead(t))
    }

    internal var lastCustom: CustomEffect? = null
        private set

    fun startCustom(e: CustomEffect, lamps: Set<Int>? = null) {
        val cfg = config.value
        lastCustom = e
        val t = startTargets(lamps)
        engine.startCustom(e, t, cfg.rows, cfg.cols, handOver = prepareLead(t))
    }

    /** Restart whatever runs (after a setting that is read only at start changed). */
    fun restartCurrent() {
        // The plan, not [EffectsEngine.running]: right after a tap that is still the previous effect.
        val p = engine.plan ?: return
        if (p.custom == null) startEffect(p.effect)
        else startCustom(config.value.customEffects.firstOrNull { it.id == p.custom.id } ?: p.custom)
    }

    fun saveCustom(e: CustomEffect) = scope.launch {
        val list = config.value.customEffects
        val i = list.indexOfFirst { it.id == e.id }
        repo.saveCustomEffects(if (i >= 0) list.toMutableList().also { it[i] = e } else list + e)
        BleLog.info("custom effect saved: ${e.name} (${e.steps.size} blocks)")
    }

    fun deleteCustom(id: String) = scope.launch {
        if (engine.running.value == Effect.CUSTOM && lastCustom?.id == id) engine.stop()
        repo.saveCustomEffects(config.value.customEffects.filterNot { it.id == id })
    }

    /**
     * Stop button, tapping the running effect again and notification "Stop": every effect on every
     * lamp ends and the lamps go back to the light set on the main screen (starting an effect switched
     * them on, see [startTargets]). The lamps switched off on the
     * Morse tab get their light back; [keepDark] (Stop Morse) leaves those lamps dark.
     */
    fun stopEffect(keepDark: Boolean = false) {
        // Cleared before the stop, so the fade goes back to the light instead of to dark.
        val wasDark = if (keepDark) emptySet() else dark.value.also { dark.value = emptySet() }
        // Undispatched: takes its place in the engine's queue now, so it can never stop an effect started after it.
        scope.launch(start = CoroutineStart.UNDISPATCHED) {
            // Only the lamps an effect drove get commands; the others already show their light.
            val driven = config.value.slots.map { it.index }.filter { fx.owns(it) }
            launch(start = CoroutineStart.UNDISPATCHED) { stopDetached(fade = true) }
            engine.stop()
            // Not the lamps a new effect already took over.
            sendStates((driven + wasDark).distinct().filterNot { fx.owns(it) }.associateWith { stateOf(it) })
        }
    }

    /**
     * For the debug tests: every effect on every lamp ends at once (also those that deselected
     * lamps kept, and the pads), so nothing else sends frames while a test measures.
     */
    internal suspend fun stopAllForTest() {
        stopDetached(fade = false)
        engine.stop(fade = false)
    }

    /**
     * For presets: power, colour and brightness of lamps [states] become exactly this, and they leave
     * their effect, except lamps [keep] of the selection's effect (the next effect takes those over).
     * Lamps outside [states] keep doing what they do.
     * @return the lamps an effect or the pads drove: they still need [showSolid] unless a new effect starts on them.
     */
    internal suspend fun takeOver(states: Map<Int, SlotState>, off: Set<Int>, keep: Set<Int>): Set<Int> {
        val idx = states.keys
        val driven = idx.filter { fx.owns(it) }.toSet()
        dark.value = dark.value - idx
        val newOff = config.value.offLamps - idx + off
        if (newOff != config.value.offLamps) {
            repo.setOffLamps(newOff)
            // Everything that sends light reads the power state from the config.
            withTimeoutOrNull(1_000) { config.first { it.offLamps == newOff } }
        }
        if (engine.padMode.value) engine.stopPads(fade = false)
        commit(states)
        val blinking = idx.filter { fx.effectOf(it)?.spec?.firmware == true }
        fx.release(idx - keep)
        if (blinking.isNotEmpty()) {
            // The lamp flashes by itself: leaving the effect is not enough, it has to be told to stop.
            output.hwFlash(blinking, false)
            delay(150)
        }
        return driven
    }

    /** Lamps [idx] run nothing (any more): once their effect has let go, they show their light. */
    internal suspend fun showSolid(idx: Set<Int>) {
        withTimeoutOrNull(1_000) { while (idx.any { fx.owns(it) }) delay(10) }
        fadeStates(idx.filterNot { ownsLamp(it) }.associateWith { stateOf(it) })
    }

    /** Stop Morse (next to Repeat): lamps switched off with Lights off stay dark. */
    fun stopMorse() = stopEffect(keepDark = true)

    // ------------------------------------------------------------ what each lamp shows


    /**
     * Lights off on the Morse tab: the selected lamps stop what they run and go dark, so the Morse
     * flashes can be counted. They stay dark (also after Stop Morse) until [setLightsOff] false
     * or the red Stop effects button.
     */
    fun setLightsOff(off: Boolean) {
        if (off) {
            val idx = effectTargets().map { it.index }.toSet()
            dark.value = dark.value + idx
            scope.launch {
                // A running Morse keeps sending (it rests dark now); anything else stops at once.
                if (engine.padMode.value || (engine.running.value != null && engine.running.value != Effect.MORSE)) {
                    engine.stop(fade = false)
                }
                if (engine.running.value != Effect.MORSE) fx.release(idx)
                sendStates(idx.filterNot { fx.owns(it) }.associateWith { stateOf(it) })
            }
        } else {
            val d = dark.value
            dark.value = emptySet()
            sendStates(d.filterNot { fx.owns(it) }.associateWith { stateOf(it) })
        }
    }

    /**
     * What every lamp shows right now: the effect frame, else dark (Morse Lights off), else its solid
     * light (off when power is off). The Effects sheet preview shows this. Positions without a lamp play
     * along: everything can be tried and previewed, whatever is connected (owner's rule).
     */
    val lampView: StateFlow<Map<Int, PreviewFrame>> =
        combine(fx.preview, config, _live, dark, _fading) { pv, cfg, live, d, fade ->
            cfg.slots.associate { slot ->
                val st = live[slot.index] ?: slot.state
                slot.index to (pv[slot.index] ?: fade[slot.index] ?: PreviewFrame(st.color, if (cfg.isOn(slot.index) && slot.index !in d) st.brightness else 0f))
            }
        }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /**
     * Panic reset (triple-tap on the main screen): always back to normal. Every effect, the pads,
     * music and Morse stop at once, power goes on and every lamp gets its solid light again,
     * whether or not the app thinks something was running.
     */
    fun panic() {
        BleLog.info("panic reset")
        music.stop()
        scope.launch {
            stopDetached(fade = false)
            engine.stop(fade = false)
            dark.value = emptySet()
            if (config.value.offLamps.isNotEmpty()) repo.setOffLamps(emptySet())
            restoreSolid(emptySet())
        }
    }

    fun setGrid(rows: Int, cols: Int) = scope.launch { repo.setGrid(rows, cols) }
    fun assign(index: Int, mac: String?, deviceName: String? = null) = scope.launch { repo.assign(index, mac, deviceName) }
    fun swap(a: Int, b: Int) = scope.launch {
        if (a != b) {
            BleLog.info("swap slot $a <-> slot $b")
            repo.swap(a, b)
        }
    }

    /** mac → "connecting" / "blinking" / "failed" while a BLINK is in progress. */
    val identifying = MutableStateFlow<Map<String, String>>(emptyMap())

    /** Blink a lamp twice so you can see which one it is. Works for unassigned lamps too. */
    fun identify(mac: String) {
        if (mac in identifying.value) return
        scope.launch {
            val cfg = config.value
            val idx = cfg.slots.firstOrNull { it.mac == mac }?.index
            val restore = idx?.let { stateOf(it) }?.let { ColorCmd(it.color, if (cfg.isOn(idx)) it.brightness else 0f, cfg.offByte) }
            identifying.update { it + (mac to "connecting") }
            val ok = bus.identify(mac, mac in cfg.maxMacs, cfg.offByte, restore) {
                identifying.update { m -> m + (mac to "blinking") }
            }
            if (!ok) {
                identifying.update { it + (mac to "failed") }
                delay(2_500)
            }
            identifying.update { it - mac }
        }
    }
    fun rename(index: Int, name: String?) = scope.launch { repo.rename(index, name) }

    /** Save the PIN of a Kingto lamp and send it straight away (blank = back to "1234"). */
    fun setKingtoPin(mac: String, pin: String?) = scope.launch {
        val p = pin?.trim()?.takeIf { it.isNotEmpty() }
        repo.setKingtoPin(mac, p)
        bus.kingtoPins = if (p == null) bus.kingtoPins - mac else bus.kingtoPins + (mac to p)
        BleLog.info("Kingto PIN for $mac ${if (p == null) "reset to default" else "changed"}")
        bus.resendKingtoPin(mac)
    }
    fun setOffByte(v: Int) = scope.launch { repo.setOffByte(v) }
    fun setDebug(on: Boolean) = scope.launch { repo.setDebug(on) }
    fun setAccent(argb: Int?) = scope.launch { repo.setAccent(argb) }
    fun setTheme(mode: ThemeMode) = scope.launch { repo.setTheme(mode) }

    fun setTipsSeen() = scope.launch { repo.setTipsSeen() }

    // ------------------------------------------------------------ presets and debug tools

    /** Save / apply / name the presets on the main screen. */
    val presets = PresetManager(this)

    /** Debug → TOOLS: raw console, write-rate test, log header. */
    val debugTools = DebugTools(this)

    val tests by lazy { TestRunner(this) }

    /** Debug → DIAGNOSE: read-only scan + GATT dump of any BLE device. */
    val diagnoser by lazy { BulbDiagnoser(app, scope) { debugTools.exportHeader() } }
}
