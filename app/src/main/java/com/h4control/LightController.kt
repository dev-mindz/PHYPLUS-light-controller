package com.h4control

import android.content.Context
import com.h4control.audio.MusicInput
import com.h4control.ble.BleLog
import com.h4control.ble.ColorCmd
import com.h4control.ble.LightBus
import com.h4control.ble.Protocol
import com.h4control.data.AppConfig
import com.h4control.data.EffectSettings
import com.h4control.data.Preset
import com.h4control.data.SettingsRepository
import com.h4control.data.SlotState
import com.h4control.effects.CustomEffect
import com.h4control.effects.DEFAULT_SPEED
import com.h4control.effects.Effect
import com.h4control.effects.EffectMode
import com.h4control.effects.EffectOutput
import com.h4control.effects.EffectTarget
import com.h4control.effects.EffectsEngine
import com.h4control.effects.Morse
import com.h4control.effects.MusicMode
import com.h4control.service.LightService
import com.h4control.effects.LampEffects
import com.h4control.effects.PreviewFrame
import com.h4control.effects.SolidFade
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.StateFlow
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
    private val repo = SettingsRepository(app)

    val config: StateFlow<AppConfig> = repo.config.stateIn(scope, SharingStarted.Eagerly, AppConfig())

    /** Unsaved values while the user drags the brightness slider. */
    private val _live = MutableStateFlow<Map<Int, SlotState>>(emptyMap())
    val live: StateFlow<Map<Int, SlotState>> = _live

    val bus = LightBus(
        app, scope,
        onMaxDetected = { mac -> scope.launch { repo.markMax(mac) } },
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
    private val lastSent = java.util.concurrent.ConcurrentHashMap<Int, Pair<Float, Float>>()
    private val fades = java.util.concurrent.ConcurrentHashMap<Int, Job>()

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
        shown.value?.let { (e, t) -> t ?: e.title } ?: if (engine.padMode.value) "PADS" else null

    /** Every effect that runs on some lamp. */
    val runningAll: StateFlow<Set<Effect>> = fx.runningAll

    /** True while some effect or the pads drive lamp [index]. */
    fun ownsLamp(index: Int): Boolean = fx.owns(index) || index in dark.value

    private val liveSignal = Channel<Unit>(Channel.CONFLATED)

    // ------------------------------------------------------------ music mode

    val music = MusicInput()
    private val musicPrefs = app.getSharedPreferences("music", Context.MODE_PRIVATE)
    private val effectPrefs = app.getSharedPreferences("effects", Context.MODE_PRIVATE)
    private val morsePrefs = app.getSharedPreferences("morse", Context.MODE_PRIVATE)

    // ------------------------------------------------------------ morse

    /** Text in the MORSE tab (kept between app starts). */
    val morseText = MutableStateFlow(morsePrefs.getString("text", "SOS") ?: "SOS")

    fun setMorseText(text: String) {
        morseText.value = text.take(Morse.MAX_LENGTH * 2)
        morsePrefs.edit().putString("text", morseText.value).apply()
    }

    fun setMorseWpm(wpm: Int) {
        engine.morseWpm.value = wpm.coerceIn(Morse.MIN_WPM, Morse.MAX_WPM)
        morsePrefs.edit().putInt("wpm", engine.morseWpm.value).apply()
    }

    fun setMorseRepeat(on: Boolean) {
        engine.morseRepeat.value = on
        morsePrefs.edit().putBoolean("repeat", on).apply()
    }

    /** Text that MORSE is sending (for presets). */
    private var lastMorse: String? = null

    /** Flash [text] in Morse code on all lamps. @return false when nothing in it can be sent. */
    fun startMorse(text: String = morseText.value): Boolean {
        val clean = Morse.sanitize(text)
        if (clean.isEmpty()) return false
        val cfg = config.value
        lastMorse = clean
        val t = effectTargets()
        engine.startMorse(clean, t, cfg.rows, cfg.cols, handOver = prepareLead(t))
        return true
    }

    /** Source chosen in the MUSIC tab. */
    val musicSource = MutableStateFlow(
        runCatching { MusicInput.Source.valueOf(musicPrefs.getString("source", "PHONE")!!) }.getOrDefault(MusicInput.Source.PHONE),
    )

    /** Lights lag the sound by this much (Bluetooth speakers / car radios play ~150–300 ms late). */
    val musicDelayMs = MutableStateFlow(musicPrefs.getInt("delay", 0))
    val musicSensitivity = MutableStateFlow(musicPrefs.getFloat("sensitivity", 0.5f))

    fun setMusicSource(s: MusicInput.Source) {
        musicSource.value = s
        musicPrefs.edit().putString("source", s.name).apply()
    }

    fun setMusicMode(m: MusicMode) {
        engine.musicMode.value = m
        musicPrefs.edit().putString("mode", m.name).apply()
    }

    fun setMusicDelay(ms: Int) {
        musicDelayMs.value = ms.coerceIn(0, 500)
        musicPrefs.edit().putInt("delay", musicDelayMs.value).apply()
    }

    fun setMusicHitMs(ms: Float) {
        engine.musicHitMs.value = ms.coerceIn(60f, 800f)
        musicPrefs.edit().putFloat("hit_ms", engine.musicHitMs.value).apply()
    }

    fun setMusicSensitivity(v: Float) {
        musicSensitivity.value = v.coerceIn(0f, 1f)
        music.analyzer.sensitivity = musicSensitivity.value
        musicPrefs.edit().putFloat("sensitivity", musicSensitivity.value).apply()
    }

    /** Capture is running: hand the beat to the engine. */
    private fun startMusicEffect() {
        val cfg = config.value
        val t = effectTargets()
        engine.startMusic({ music.frameAt(musicDelayMs.value) }, t, cfg.rows, cfg.cols, handOver = prepareLead(t))
    }

    /** Mic: needs RECORD_AUDIO (asked by the activity). */
    fun startMusicMic(): Boolean {
        if (!music.startMic()) return false
        startMusicEffect()
        return true
    }

    /** Phone output (system Visualizer): needs RECORD_AUDIO too. */
    fun startMusicPhone(): Boolean {
        if (!music.startPhone()) return false
        startMusicEffect()
        return true
    }

    fun stopMusic() = stopEffect()

    init {
        engine.musicMode.value = runCatching { MusicMode.valueOf(musicPrefs.getString("mode", "")!!) }
            .getOrDefault(MusicMode.BASS_FLASH)
        music.analyzer.sensitivity = musicSensitivity.value
        engine.musicHitMs.value = musicPrefs.getFloat("hit_ms", com.h4control.effects.DEFAULT_HIT_MS)
        music.onStopped = { stopEffect() }
        // Capture runs only while music mode owns the lamps: any other effect, pads or stop ends it.
        scope.launch {
            runningAll.collect { r ->
                if (Effect.MUSIC !in r && music.source.value != null) {
                    delay(300) // a restart of music itself briefly passes through null
                    if (Effect.MUSIC !in runningAll.value) music.stop()
                }
            }
        }
        scope.launch { config.map { it.debug }.distinctUntilChanged().collect { BleLog.verbose = it } }
        engine.morseWpm.value = morsePrefs.getInt("wpm", Morse.DEFAULT_WPM).coerceIn(Morse.MIN_WPM, Morse.MAX_WPM)
        engine.morseRepeat.value = morsePrefs.getBoolean("repeat", true)
        // Effect speed survives an app restart: start where it was left.
        engine.speed.value = effectPrefs.getFloat("speed", DEFAULT_SPEED).coerceIn(0f, 1f)
        scope.launch {
            engine.speed.collectLatest { s ->
                delay(400) // the slider sends many values while dragging: store the last one
                effectPrefs.edit().putFloat("speed", s).apply()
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
    fun setColor(indices: Collection<Int>, color: Float, final: Boolean = true, base: Int? = null) {
        val states = indices.associateWith { (base?.let(::stateOf) ?: stateOf(it)).copy(color = color.coerceIn(0f, 100f)) }
        if (final) {
            commit(states)
        } else {
            _live.update { it + states }
            liveSignal.trySend(Unit)
        }
    }

    /**
     * @param final false while dragging (throttled, not persisted), true on release/tap.
     * @param base lamp whose other values (colour) every lamp takes over; null = each keeps its own.
     */
    fun setBrightness(indices: Collection<Int>, brightness: Float, final: Boolean, base: Int? = null) {
        val states = indices.associateWith { (base?.let(::stateOf) ?: stateOf(it)).copy(brightness = brightness.coerceIn(1f, 100f)) }
        if (final) {
            commit(states)
        } else {
            _live.update { it + states }
            liveSignal.trySend(Unit)
        }
    }

    private fun commit(states: Map<Int, SlotState>) {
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
     * Save the whole current state as preset [n]: power, the solid colour + brightness of every
     * slot, what runs (effect, custom effect or music mode) and the effect settings.
     * Drum pads are a live instrument, not a state: while they are open nothing "runs".
     */
    fun savePreset(n: Int) = scope.launch {
        val cfg = config.value
        val running = engine.running.value?.takeIf { cfg.powerOn && !engine.padMode.value }
        val p = Preset(
            states = cfg.slots.associate { it.index to stateOf(it.index) },
            power = cfg.powerOn,
            effect = running?.name,
            customId = if (running == Effect.CUSTOM) lastCustom?.id else null,
            musicMode = if (running == Effect.MUSIC) engine.musicMode.value.name else null,
            musicSource = if (running == Effect.MUSIC) (music.source.value ?: musicSource.value).name else null,
            morseText = if (running == Effect.MORSE) lastMorse else null,
            morseRepeat = engine.morseRepeat.value,
            morseWpm = if (running == Effect.MORSE) engine.morseWpm.value else null,
            settings = EffectSettings(
                speed = engine.speed.value,
                mode = engine.mode.value.name,
                // Music mode has its own colour toggles: a music preset keeps those.
                multicolor = if (running == Effect.MUSIC) engine.musicMulticolor.value else engine.multicolor.value,
                alternate = if (running == Effect.MUSIC) engine.musicAlternate.value else engine.alternate.value,
                invert = if (running == Effect.MUSIC) engine.musicInvert.value else engine.invert.value,
                flashCount = engine.flashCount.value,
            ),
        )
        repo.savePreset(n, p)
        BleLog.info("preset ${n + 1} saved: ${presetLabel(p) ?: "solid"}")
    }

    /** What applying a preset still needs from the screen. */
    data class PresetResult(
        /** Music mode must be started by the activity (it may have to ask for the audio permission). */
        val startMusic: MusicInput.Source? = null,
        /** Something to tell the user (e.g. the saved custom effect was deleted). */
        val message: String? = null,
    )

    /** Bring back everything preset [n] holds. */
    fun applyPreset(n: Int): PresetResult {
        val cfg = config.value
        val p = cfg.presets.getOrNull(n) ?: return PresetResult()
        val states = p.states.filterKeys { it < cfg.slots.size }

        // 1. Effect settings first: effects read some of them only when they start.
        p.settings?.let { st ->
            engine.speed.value = st.speed
            engine.mode.value = runCatching { EffectMode.valueOf(st.mode) }.getOrDefault(EffectMode.INDEPENDENT)
            if (p.effect == Effect.MUSIC.name) {
                engine.musicMulticolor.value = st.multicolor
                engine.musicAlternate.value = st.alternate && !st.multicolor
                engine.musicInvert.value = st.invert
            } else {
                engine.multicolor.value = st.multicolor
                engine.alternate.value = st.alternate && !st.multicolor
                engine.invert.value = st.invert
            }
            engine.flashCount.value = st.flashCount
        }
        // 2. Solid colour + brightness (sent now only if no effect owns the lamps).
        if (states.isNotEmpty()) commit(states)

        // 3. Power and what runs.
        if (!p.power) {
            setPower(false)
            return PresetResult()
        }
        val fx = p.effect?.let { name -> runCatching { Effect.valueOf(name) }.getOrNull() }
        val custom = if (fx == Effect.CUSTOM) cfg.customEffects.firstOrNull { it.id == p.customId } else null
        if (fx == Effect.CUSTOM && custom == null) {
            backToSolid()
            return PresetResult(message = "The custom effect of P${n + 1} was deleted: solid light only")
        }
        if (fx != null && cfg.offLamps.isNotEmpty()) scope.launch { repo.setOffLamps(emptySet()) } // the effect takes over the lamps
        return when (fx) {
            null -> { backToSolid(); PresetResult() }
            Effect.CUSTOM -> { startCustom(custom!!); PresetResult() }
            Effect.MORSE -> {
                p.morseWpm?.let(::setMorseWpm)
                setMorseRepeat(p.morseRepeat)
                if (startMorse(p.morseText ?: "SOS")) PresetResult()
                else { backToSolid(); PresetResult(message = "P${n + 1} has no Morse text: solid light only") }
            }
            Effect.MUSIC -> {
                p.musicMode?.let { m -> runCatching { MusicMode.valueOf(m) }.getOrNull() }?.let(::setMusicMode)
                val src = p.musicSource?.let { s -> runCatching { MusicInput.Source.valueOf(s) }.getOrNull() }
                    ?: musicSource.value
                setMusicSource(src)
                if (engine.running.value == Effect.MUSIC && music.source.value == src) {
                    PresetResult() // already listening: the new music mode applies live
                } else {
                    if (music.source.value != null) music.stop()
                    PresetResult(startMusic = src)
                }
            }
            else -> { startEffect(fx); PresetResult() }
        }
    }

    /** Preset without effect: stop what runs (pads stay the pads' business) and show the solid light. */
    private fun backToSolid() {
        if (engine.running.value != null) {
            stopEffect()
        } else if (dark.value.isNotEmpty()) {
            setLightsOff(false)
        } else if (config.value.offLamps.isNotEmpty()) {
            setPower(true)
        }
    }

    /** Short name of what a preset runs, or null for solid light. */
    fun presetLabel(p: Preset, cfg: AppConfig = config.value): String? {
        val fx = p.effect?.let { runCatching { Effect.valueOf(it) }.getOrNull() } ?: return null
        val count = p.settings?.flashCount ?: engine.flashCount.value
        return when (fx) {
            Effect.CUSTOM -> cfg.customEffects.firstOrNull { it.id == p.customId }?.name ?: "deleted effect"
            Effect.MUSIC -> "MUSIC · " + (p.musicMode?.let { m -> runCatching { MusicMode.valueOf(m).title }.getOrNull() } ?: "MUSIC")
            Effect.MORSE -> "MORSE " + (p.morseText ?: "")
            else -> fx.title(count)
        }
    }

    /** True when the app shows exactly what preset [p] holds (for the highlight on its tile). */
    fun presetActive(p: Preset): Boolean {
        val cfg = config.value
        val states = p.states.filterKeys { it < cfg.slots.size }
        if (states.isEmpty() || p.power != cfg.powerOn) return false
        val statesMatch = states.all { (i, s) ->
            val c = stateOf(i)
            kotlin.math.abs(c.color - s.color) < 0.5f && kotlin.math.abs(c.brightness - s.brightness) < 0.5f
        }
        if (!statesMatch) return false
        if (!p.power) return true
        val running = engine.running.value?.takeIf { !engine.padMode.value }
        if (running?.name != p.effect) return false
        return when (running) {
            Effect.CUSTOM -> lastCustom?.id == p.customId
            Effect.MUSIC -> p.musicMode == null || engine.musicMode.value.name == p.musicMode
            Effect.MORSE -> lastMorse == p.morseText
            else -> true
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
    private val padPresses = kotlinx.coroutines.channels.Channel<Pair<Int, Boolean>>(kotlinx.coroutines.channels.Channel.UNLIMITED)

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

    fun startEffect(effect: Effect) {
        val cfg = config.value
        val t = effectTargets()
        engine.start(effect, t, cfg.rows, cfg.cols, handOver = prepareLead(t))
    }

    private var lastCustom: CustomEffect? = null

    fun startCustom(e: CustomEffect) {
        val cfg = config.value
        lastCustom = e
        val t = effectTargets()
        engine.startCustom(e, t, cfg.rows, cfg.cols, handOver = prepareLead(t))
    }

    /** Restart whatever runs (after a setting that is read only at start changed). */
    fun restartCurrent() {
        when (val r = engine.running.value) {
            null -> Unit
            Effect.CUSTOM -> lastCustom?.let { startCustom(config.value.customEffects.firstOrNull { c -> c.id == it.id } ?: it) }
            else -> startEffect(r)
        }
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
     * lamp ends and the lamps go back to the main screen's state from before the effect, power
     * included (power off before the effect = lamps off again).
     */
    /**
     * The red Stop effects button: every effect stops and the lamps switched off on the Morse tab
     * get their light back. [keepDark] (Stop Morse) leaves those lamps dark.
     */
    fun stopEffect(keepDark: Boolean = false) {
        // Cleared before the stop, so the fade goes back to the light instead of to dark.
        val wasDark = if (keepDark) emptySet() else dark.value.also { dark.value = emptySet() }
        scope.launch {
            // Only the lamps an effect drove get commands; the others already show their light.
            val driven = config.value.slots.map { it.index }.filter { fx.owns(it) }
            launch { stopDetached(fade = true) }
            engine.stop()
            sendStates((driven + wasDark.filterNot { fx.owns(it) }).distinct().associateWith { stateOf(it) })
        }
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
     * light (off when power is off). The Effects sheet preview shows this.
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

    fun setTipsSeen() = scope.launch { repo.setTipsSeen() }

    // ------------------------------------------------------------ debug tools

    /** Send exact bytes to one lamp (or every assigned lamp when mac is null). */
    fun sendRaw(mac: String?, bytes: ByteArray) {
        BleLog.info("console → ${mac ?: "ALL"}: ${Protocol.hex(bytes)}")
        val targets = mac?.let { listOf(it) } ?: config.value.assignedMacs.toList()
        targets.forEach { bus.sendRaw(it, bytes) }
    }

    val rateTest = MutableStateFlow<String?>(null)

    data class RateResult(val mac: String, val framesPerSec: Float, val failed: Long, val noAck: Long, val avgAckMs: Double)

    /**
     * Write-rate test: toggles the lamps on/off as fast as the link accepts for [seconds] and
     * measures how many frames per second actually went out (and how many failed).
     */
    suspend fun measureRate(seconds: Int, macs: Set<String> = config.value.assignedMacs): List<RateResult> {
        val before = macs.associateWith { m -> BleLog.stats(m).let { Triple(it.tx.get(), it.txFail.get(), it.noCallback.get()) } }
        val lat0 = macs.associateWith { m -> BleLog.stats(m).let { it.latencySumMs.get() to it.latencyCount.get() } }
        BleLog.info("rate test start (${seconds}s, ${macs.size} lamps)")
        val end = System.currentTimeMillis() + seconds * 1000L
        var on = true
        val offByte = config.value.offByte
        while (System.currentTimeMillis() < end) {
            macs.forEach { bus.sendColor(it, ColorCmd(100f, if (on) 100f else 0f, offByte)) }
            on = !on
            delay(2) // the writer drops superseded frames, so this just keeps it saturated
        }
        delay(300)
        return macs.map { m ->
            val s = BleLog.stats(m)
            val (tx0, f0, n0) = before.getValue(m)
            val (ls, lc) = lat0.getValue(m)
            val dc = s.latencyCount.get() - lc
            RateResult(
                m, (s.tx.get() - tx0) / seconds.toFloat(), s.txFail.get() - f0, s.noCallback.get() - n0,
                if (dc > 0) (s.latencySumMs.get() - ls).toDouble() / dc else 0.0,
            )
        }.also { r -> BleLog.info("rate test result: " + r.joinToString(" | ") { it.line() }) }
    }

    fun RateResult.line() =
        "…${mac.takeLast(5)}: ${"%.0f".format(framesPerSec)} frames/s, $failed failed, $noAck no-ack, avg ack ${"%.1f".format(avgAckMs)}ms"

    fun runRateTest(seconds: Int = 5) {
        if (rateTest.value == "running…") return
        scope.launch {
            engine.stop()
            if (config.value.assignedMacs.isEmpty()) { rateTest.value = "No lamps assigned"; return@launch }
            rateTest.value = "running…"
            rateTest.value = measureRate(seconds).joinToString("\n") { it.line() }
            restoreSolid()
        }
    }

    val tests by lazy { TestRunner(this) }

    /** Debug → DIAGNOSE: read-only scan + GATT dump of any BLE device. */
    val diagnoser by lazy { com.h4control.ble.BulbDiagnoser(app, scope) { exportHeader() } }

    fun exportHeader(): String = buildString {
        val cfg = config.value
        appendLine("${BuildConfig.APP_NAME} v${BuildConfig.VERSION_NAME} (build ${BuildConfig.VERSION_CODE})")
        appendLine("Android ${android.os.Build.VERSION.RELEASE} (SDK ${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}")
        appendLine("Exported ${java.util.Date()}")
        appendLine("Grid ${cfg.rows}x${cfg.cols}, power=${cfg.powerOn}, offByte=0x%02X, effect=${engine.running.value}, pads=${engine.padMode.value}".format(cfg.offByte))
        cfg.slots.forEach { s ->
            val l = s.mac?.let { bus.links.value[it] }
            appendLine("slot ${s.index} '${s.name}' mac=${s.mac} state=${l?.state} max=${l?.isMax} highlight=${l?.supportsHighLight} color=${s.state.color} bright=${s.state.brightness}")
        }
    }
}
