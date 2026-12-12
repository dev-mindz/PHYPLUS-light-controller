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
import com.h4control.effects.PreviewFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.collectLatest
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

    private val output = object : EffectOutput {
        override fun frame(index: Int, color: Float, brightness: Float) {
            val cfg = config.value
            val mac = cfg.slots.getOrNull(index)?.mac ?: return
            bus.sendColor(mac, ColorCmd(color, brightness, cfg.offByte))
        }

        override suspend fun hwFlash(indices: List<Int>, on: Boolean) {
            val slots = config.value.slots
            bus.hwFlashSynced(indices.mapNotNull { slots.getOrNull(it)?.mac }.toSet(), on)
        }

        // Effects read the lamp's colour live, so changing colour on the main screen
        // re-colours a running effect on its next frame.
        override fun colorOf(index: Int): Float = stateOf(index).color
        override fun brightnessOf(index: Int): Float = stateOf(index).brightness
    }

    /** The effect of the selected lamps: the Effects sheet and its settings control this one. */
    val engine = EffectsEngine(scope, output)

    /**
     * Lamps that were deselected while an effect ran keep running it, each group in its own engine
     * with the settings it had. Selecting such a lamp again moves it to [engine]'s effect.
     */
    private val detached = MutableStateFlow<List<EffectsEngine>>(emptyList())

    /** Live preview of every lamp: the selection's effect plus the effects other lamps kept. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val preview: StateFlow<Map<Int, PreviewFrame>> = detached.flatMapLatest { list ->
        combine((list + engine).map { it.preview }) { maps -> maps.fold(emptyMap<Int, PreviewFrame>()) { acc, m -> acc + m } }
    }.stateIn(scope, SharingStarted.Eagerly, emptyMap())

    /** Every effect that runs on some lamp. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val runningAll: StateFlow<Set<Effect>> = detached.flatMapLatest { list ->
        combine((list + engine).map { it.running }) { r -> r.filterNotNull().toSet() }
    }.stateIn(scope, SharingStarted.Eagerly, emptySet())

    /** True while some effect or the pads drive lamp [index]. */
    fun ownsLamp(index: Int): Boolean = engine.owns(index) || detached.value.any { it.owns(index) }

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
        if (!config.value.powerOn) scope.launch { repo.setPower(true) }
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
        // Keep the foreground service running exactly while an effect runs.
        scope.launch {
            runningAll.map { it.isNotEmpty() }.distinctUntilChanged().collectLatest { running ->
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

    private fun sendStates(states: Map<Int, SlotState>, powerOn: Boolean = config.value.powerOn) {
        val cfg = config.value
        states.forEach { (i, s) ->
            val mac = cfg.slots.getOrNull(i)?.mac ?: return@forEach
            val b = if (powerOn) s.brightness else 0f
            bus.sendColor(mac, ColorCmd(s.color, b, cfg.offByte))
        }
    }

    private fun onLampReady(mac: String) {
        val cfg = config.value
        val idx = cfg.slots.filter { it.mac == mac }.map { it.index }.filterNot { ownsLamp(it) }
        sendStates(idx.associateWith { stateOf(it) })
    }

    /** Re-send the solid (non-effect) state to every lamp. */
    fun restoreSolid(powerOn: Boolean = config.value.powerOn) =
        sendStates(config.value.slots.associate { it.index to stateOf(it.index) }, powerOn)

    // ------------------------------------------------------------ user actions

    /** @param final false while dragging (throttled, not persisted), true on release/tap. */
    fun setColor(indices: Collection<Int>, color: Float, final: Boolean = true) {
        val states = indices.associateWith { stateOf(it).copy(color = color.coerceIn(0f, 100f)) }
        if (final) {
            commit(states)
        } else {
            _live.update { it + states }
            liveSignal.trySend(Unit)
        }
    }

    /** @param final false while dragging (throttled, not persisted), true on release/tap. */
    fun setBrightness(indices: Collection<Int>, brightness: Float, final: Boolean) {
        val states = indices.associateWith { stateOf(it).copy(brightness = brightness.coerceIn(1f, 100f)) }
        if (final) {
            commit(states)
        } else {
            _live.update { it + states }
            liveSignal.trySend(Unit)
        }
    }

    private fun commit(states: Map<Int, SlotState>) {
        _live.update { it + states }
        // Lamps that a running effect does not drive show the new light right away.
        sendStates(states.filterKeys { !ownsLamp(it) })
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
                multicolor = engine.multicolor.value,
                alternate = engine.alternate.value,
                invert = engine.invert.value,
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
            engine.multicolor.value = st.multicolor
            engine.alternate.value = st.alternate && !st.multicolor
            engine.invert.value = st.invert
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
        if (fx != null && !cfg.powerOn) scope.launch { repo.setPower(true) } // the effect takes over the lamps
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
        } else if (!config.value.powerOn) {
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

    fun setPower(on: Boolean) {
        scope.launch {
            if (!on) {
                stopDetached(fade = false)
                engine.stop(fade = false)
            }
            repo.setPower(on)
            restoreSolid(on)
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
        if (engine.padMode.value || sel?.isEmpty() == true) return
        val p = engine.plan ?: return
        val chosen = effectTargets().map { it.index }.toSet()
        val leaving = p.targets.filter { it.index !in chosen }
        if (leaving.isEmpty()) return
        val stay = p.targets - leaving.toSet()
        val handOver = detach(leaving)
        if (stay.isEmpty()) {
            scope.launch { if (handOver) engine.stopHandOver() else engine.stop() }
        } else {
            engine.retarget(stay, handOver)
        }
    }

    /** Which effect drives lamp [index]: 0 = none (solid light), otherwise one id per running effect. */
    fun effectGroupOf(index: Int): Int =
        (listOf(engine) + detached.value).firstOrNull { e -> e.plan?.targets?.any { it.index == index } == true }
            ?.let { System.identityHashCode(it) } ?: 0

    /**
     * Sync chip: lamps [others] take over the light (colour, brightness) and the effect of lamp
     * [ref]. The synced group becomes the selection's effect, so the Effects sheet controls it.
     */
    fun syncTo(ref: Int, others: Set<Int>) {
        if (others.isEmpty() || engine.padMode.value) return
        val st = stateOf(ref)
        val all = allTargets()
        val refEngine = (listOf(engine) + detached.value).firstOrNull { e -> e.plan?.targets?.any { it.index == ref } == true }
        val p = refEngine?.plan
        if (refEngine == null || p == null) {
            // The first lamp shows solid light: the others stop their effects and show it too.
            claim(others)
            engine.plan?.let { lp ->
                val rest = lp.targets.filter { it.index !in others }
                if (rest.isEmpty()) scope.launch { engine.stop(fade = false) } else engine.retarget(rest, handOver = false)
            }
            setColor(others, st.color)
            setBrightness(others, st.brightness, true)
            scope.launch {
                delay(200) // the stopped effects have let go of the lamps by now
                sendStates(others.filterNot { ownsLamp(it) }.associateWith { stateOf(it) })
            }
            return
        }
        setColor(others, st.color)
        setBrightness(others, st.brightness, true)
        val t = (p.targets + all.filter { it.index in others }).distinctBy { it.index }
        val handOver = prepareLead(t)
        if (refEngine !== engine) engine.copySettingsFrom(refEngine)
        engine.start(p.effect, t, p.rows, p.cols, p.custom, handOver)
        if (p.effect == Effect.CUSTOM) lastCustom = p.custom
        BleLog.info("sync: lamps ${others.map { it + 1 }} follow lamp ${ref + 1} (${p.effect})")
    }

    /**
     * Before the selection's effect (re)starts on [targets]: lamps that leave it keep the old
     * effect in a detached engine, lamps that join it leave their detached engine.
     * @return true when the leaving lamps were handed over (the lead must not touch them).
     */
    private fun prepareLead(targets: List<EffectTarget>): Boolean {
        val idx = targets.map { it.index }.toSet()
        claim(idx)
        val leaving = engine.plan?.targets.orEmpty().filter { it.index !in idx }
        return detach(leaving)
    }

    private fun detach(leaving: List<EffectTarget>): Boolean {
        val p = engine.plan ?: return false
        if (leaving.isEmpty() || engine.padMode.value) return false
        val e = EffectsEngine(scope, output)
        e.copySettingsFrom(engine)
        e.start(p.effect, leaving, p.rows, p.cols, p.custom)
        detached.update { it + e }
        // A detached effect that ends by itself (Morse sent once) drops out of the list.
        scope.launch {
            e.running.first { it != null }
            e.running.first { it == null }
            detached.update { it - e }
        }
        BleLog.info("lamps ${leaving.map { it.index + 1 }} keep ${p.effect} on their own")
        return true
    }

    /** Lamps [idx] leave whatever detached effect they run (another effect takes them over). */
    private fun claim(idx: Set<Int>) {
        detached.value.forEach { e ->
            val p = e.plan ?: return@forEach
            val rest = p.targets.filter { it.index !in idx }
            if (rest.size == p.targets.size) return@forEach
            if (rest.isEmpty()) scope.launch { e.stopHandOver() } else e.retarget(rest, handOver = true)
        }
    }

    /** Stop every detached effect (the lamps fade back to their own light when [fade]). */
    private suspend fun stopDetached(fade: Boolean) {
        val list = detached.value
        detached.value = emptyList()
        list.map { e -> scope.launch { e.stop(fade) } }.joinAll()
    }

    fun enterPads() {
        music.stop()
        scope.launch {
            stopDetached(fade = false)
            engine.startPads(allTargets())
        }
    }

    fun pad(index: Int, on: Boolean) = engine.pad(index, on)

    /** Stop button on the Pads tab: back to the normal light, and the pads stay ready. */
    fun resetPads() {
        music.stop()
        scope.launch {
            stopDetached(fade = false)
            engine.stop()
            if (!config.value.powerOn) repo.setPower(true)
            restoreSolid(true)
            engine.startPads(allTargets())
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

    /** Stop button and notification "Stop": every effect on every lamp ends. */
    fun stopEffect() {
        scope.launch {
            // Only the lamps an effect drove get commands; the others already show their light.
            val driven = config.value.slots.map { it.index }.filter { ownsLamp(it) }
            launch { stopDetached(fade = true) }
            engine.stop()
            if (!config.value.powerOn) {
                repo.setPower(true)
                restoreSolid(true)
            } else {
                sendStates(driven.associateWith { stateOf(it) }, true)
            }
        }
    }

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
            if (!config.value.powerOn) repo.setPower(true)
            restoreSolid(true)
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
            val restore = idx?.let { stateOf(it) }?.let { ColorCmd(it.color, if (cfg.powerOn) it.brightness else 0f, cfg.offByte) }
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
